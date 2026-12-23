#!/usr/bin/env python3
"""Compare genuine Emoji Kitchen pair tables extracted from the reference APKs."""

import argparse, csv, json, re, zipfile
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RUN_ID = "51190307957"

def norm(value):
    out = []
    for token in str(value).split("-"):
        token = token.lower().removeprefix("u")
        if token:
            cp = int(token, 16)
            if cp not in (0xFE0E, 0xFE0F):
                out.append(f"{cp:x}")
    return "-".join(out)

def emoji_key(value):
    return norm("-".join(f"{ord(ch):x}" for ch in value))

def as_emoji(value):
    return "".join(chr(int(cp, 16)) for cp in norm(value).split("-") if cp)

def pair(a, b):
    return tuple(sorted((norm(a), norm(b))))

def file_ending(names, suffix):
    found = [n for n in names if n.endswith(suffix)]
    if len(found) != 1:
        raise RuntimeError(f"Expected one file ending {suffix!r}, got {len(found)}")
    return found[0]

def json_from_zip(zf, names, suffix):
    return json.loads(zf.read(file_ending(names, suffix)).decode("utf-8-sig"))

def parse_fun(zf, names):
    data = json_from_zip(zf, names, "/resources/assets/supported_emoji_mixes.json")
    pairs, dates, records = set(), set(), 0
    for anchor, partners in data.items():
        if not isinstance(partners, dict): continue
        for partner, url in partners.items():
            if not isinstance(url, str) or "gstatic.com/android/keyboard/emojikitchen/" not in url: continue
            records += 1
            pairs.add(pair(anchor, partner))
            m = re.search(r"/emojikitchen/(\d{8})/", url)
            if m: dates.add(m.group(1))
    return pairs, records, dates

def parse_match(zf, names):
    data = json_from_zip(zf, names, "/resources/assets/flutter_assets/assets/emoji-metadata.json")
    pairs, dates, records = set(), set(), 0
    for item in data.get("data", {}).values():
        for row in item.get("combinations", []):
            a, b, url = row.get("lEC"), row.get("rEC"), row.get("gSU", "")
            if not a or not b or not url: continue
            records += 1
            pairs.add(pair(a, b))
            date = row.get("date") or re.match(r"^(\d{8})/", url).group(1)
            dates.add(str(date))
    return pairs, records, dates

def parse_game(zf, names):
    combo = json_from_zip(zf, names, "/resources/res/raw/lite_combo_model.json")
    finding = json_from_zip(zf, names, "/resources/res/raw/lite_finding_model.json")
    out = {}
    sources = [
        ("Emoji Game 1.0.9 — combo model", combo.get("data", []), "combinations"),
        ("Emoji Game 1.0.9 — level/finding model", finding if isinstance(finding, list) else [], "listEmojiGenerate"),
    ]
    for name, items, list_key in sources:
        pairs, dates, records = set(), set(), 0
        for item in items:
            for row in item.get(list_key, []):
                a, b, url = row.get("leftEmojiCodepoint"), row.get("rightEmojiCodepoint"), row.get("gStaticUrl", "")
                if not a or not b or "gstatic.com/android/keyboard/emojikitchen/" not in url: continue
                records += 1
                pairs.add(pair(a, b))
                date = row.get("date") or re.search(r"/emojikitchen/(\d{8})/", url).group(1)
                dates.add(str(date))
        out[name] = (pairs, records, dates)
    return out

def main_db():
    assets = ROOT / "app/src/main/assets"
    db = json.loads((assets / "emoji-kitchen-compatibility.json").read_text(encoding="utf-8"))
    catalog = json.loads((assets / "emojis.json").read_text(encoding="utf-8"))
    alias_json = json.loads((assets / "emoji-kitchen-equivalences.json").read_text(encoding="utf-8"))
    table = db["$e"]
    direct = {norm(k) for k, v in db.items() if not k.startswith("$") and isinstance(v, list) and v}
    pairs = set()
    for anchor, records in db.items():
        if anchor.startswith("$") or not isinstance(records, list): continue
        a = norm(anchor)
        for rec in records:
            encoded = int(rec[0])
            idx = encoded if encoded >= 0 else ~encoded
            if not 0 <= idx < len(table): continue
            partner = table[idx]
            if isinstance(partner, int): partner = f"{partner:x}"
            pairs.add(pair(a, str(partner)))
    aliases = {norm(k): norm(v) for k, v in alias_json.items()}
    catalog_keys = {emoji_key(row[0]) for row in catalog}
    return pairs, direct, aliases, catalog_keys, catalog

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--analysis-zip", required=True, type=Path)
    p.add_argument("--output-dir", type=Path, default=ROOT / "analysis")
    args = p.parse_args()
    args.output_dir.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(args.analysis_zip) as zf:
        names = zf.namelist()
        sources = {
            "Fun Emoji Merge 1.0.2": parse_fun(zf, names),
            "Emoji Mix Match 1.0.1": parse_match(zf, names),
        }
        sources.update(parse_game(zf, names))
        quiz = json_from_zip(zf, names, "/resources/assets/flutter_assets/assets/emoji-matchdata.json")
        quiz_pairs = {pair(q["correctLEC"], q["correctREC"]) for q in quiz.get("matchData", []) if q.get("correctLEC") and q.get("correctREC")}

    existing, direct, aliases, catalog, catalog_rows = main_db()
    def canonical(x):
        x = norm(x)
        return aliases.get(x, x)

    canonical_union, raw_union = set(), set()
    pair_sources = defaultdict(set)
    stats = []
    for name, (pairs, records, dates) in sources.items():
        raw_union.update(pairs)
        cpairs = {pair(canonical(a), canonical(b)) for a, b in pairs}
        canonical_union.update(cpairs)
        for a, b in pairs:
            pair_sources[pair(canonical(a), canonical(b))].add(name)
        stats.append((name, records, len(pairs), len(cpairs & existing), len(cpairs - existing), max(dates) if dates else "N/D"))

    missing = sorted(canonical_union - existing)
    selectable = [(a, b) for a, b in missing if a in catalog and b in catalog]
    catalog_omissions = sorted({cp for ab in missing for cp in ab if cp not in catalog})
    direct_omissions = sorted({cp for ab in missing for cp in ab if cp not in direct})

    csv_path = args.output_dir / "reference-emoji-pairs-missing-from-v1.4.csv"
    with csv_path.open("w", newline="", encoding="utf-8-sig") as f:
        w = csv.writer(f)
        w.writerow(["emoji_1", "emoji_2", "codepoints_1", "codepoints_2", "reference_apps"])
        for a, b in selectable:
            w.writerow([as_emoji(a), as_emoji(b), a, b, "; ".join(sorted(pair_sources[(a, b)]))])

    report = [
        "# Comparação dos pares dos APKs de referência com Emoji Fusion Mix 1.4", "",
        f"- Execução da descompilação: GitHub Actions run {RUN_ID}.",
        f"- Catálogo atual: {len(catalog_rows)} emojis.",
        f"- Pares únicos no banco principal v1.4: {len(existing):,}.",
        f"- Pares únicos nos bancos locais dos APKs: {len(raw_union):,}.",
        f"- Pares após resolver aliases conhecidos da v1.4: {len(canonical_union):,}.",
        f"- Pares de referência já cobertos: {len(canonical_union & existing):,}.",
        f"- Pares de referência ausentes do banco: {len(missing):,}.",
        f"- Pares ausentes, mas com os dois emojis já selecionáveis no catálogo: {len(selectable):,}.",
        f"- Emojis dos pares ausentes fora do catálogo: {len(catalog_omissions):,}.",
        f"- Emojis dos pares ausentes sem registro direto: {len(direct_omissions):,}.", "",
        "## Bases de pares com URL Gstatic explícita", "",
        "| Aplicativo | Registros | Pares únicos | Já cobertos | Ausentes | Última data |",
        "|---|---:|---:|---:|---:|---|",
    ]
    for name, records, unique, covered, missing_n, latest in stats:
        report.append(f"| {name} | {records:,} | {unique:,} | {covered:,} | {missing_n:,} | {latest} |")
    match_pairs = sources["Emoji Mix Match 1.0.1"][0]
    report += [
        "", "## Quiz e bases que não entraram na contagem", "",
        f"- Emoji Mix Match tem {len(quiz_pairs)} pares de resposta no quiz; {len(quiz_pairs & match_pairs)} deles também estão na tabela completa do mesmo APK.",
        "- Taymay Emoji Merge descarrega lite_merge_emojis.zip de servidor remoto; esse banco não está dentro do APK enviado e não foi contado.",
        "- Imagens de usuário, combinações de IA e mistura de personagens sem URL oficial Gstatic foram excluídas.",
        "- Os pares foram tratados sem ordem (A+B = B+A), para corresponder ao comportamento do Emoji Fusion Mix.", "",
        "## Emojis fora do catálogo atual", "",
    ]
    report += [f"- {cp} — {as_emoji(cp)}" for cp in catalog_omissions]
    report_path = args.output_dir / "reference-emoji-pair-comparison.md"
    report_path.write_text("\n".join(report) + "\n", encoding="utf-8")

    print(json.dumps({
        "main_pairs": len(existing), "reference_unique_pairs": len(raw_union),
        "reference_after_alias_resolution": len(canonical_union),
        "already_covered": len(canonical_union & existing),
        "missing": len(missing), "missing_selectable": len(selectable),
        "catalog_omissions": len(catalog_omissions),
        "quiz_pairs": len(quiz_pairs), "quiz_pairs_in_full_match_table": len(quiz_pairs & match_pairs),
        "sources": stats, "report": str(report_path), "csv": str(csv_path)
    }, ensure_ascii=False, indent=2))

if __name__ == "__main__":
    main()
