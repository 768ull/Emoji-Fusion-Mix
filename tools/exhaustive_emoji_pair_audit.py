#!/usr/bin/env python3
"""Exhaustively audit every unordered pair in Unicode 18.0 against Emoji Kitchen."""

from __future__ import annotations
import argparse, csv, gzip, json, re, sys, urllib.request
from collections import Counter
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

UNICODE_VERSION = "18.0.0"
UNICODE_URL = "https://www.unicode.org/Public/18.0.0/emoji/emoji-test.txt"
METADATA_REVISION = "b36fc0b871b285c8a2ab503135b7a0933077a65d"
METADATA_URL = (
    "https://raw.githubusercontent.com/xsalazar/emoji-kitchen-backend/"
    f"{METADATA_REVISION}/app/metadata.json"
)
GSTATIC_PREFIX = "https://www.gstatic.com/android/keyboard/emojikitchen/"
MIN_UNICODE_EMOJI = 3500
DEFAULT_SHARD_ROWS = 250_000
STATUS_TEXT = {
    1: "NO_PAIR_BOTH_BASES_REGISTERED",
    2: "NO_PAIR_LEFT_BASE_UNREGISTERED",
    3: "NO_PAIR_RIGHT_BASE_UNREGISTERED",
    4: "NO_PAIR_BOTH_BASES_UNREGISTERED",
}


@dataclass(frozen=True)
class Emoji:
    codepoints: str
    glyph: str
    name: str
    unicode_status: str
    is_known_supported: bool
    has_metadata_entry: bool
    is_unicode_rgi: bool


def normalize(value: str) -> str:
    output = []
    for token in str(value).strip().lower().split("-"):
        token = token.removeprefix("u")
        if token:
            point = int(token, 16)
            if point not in (0xFE0E, 0xFE0F):
                output.append(f"{point:x}")
    return "-".join(output)


def to_emoji(codepoints: str) -> str:
    return "".join(chr(int(part, 16)) for part in codepoints.split("-") if part)


def download(url: str, destination: Path) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_suffix(destination.suffix + ".part")
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": "Emoji-Fusion-Mix-exhaustive-audit/1.0",
            "Accept": "text/plain, application/json",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=240) as response:
            with temporary.open("wb") as output:
                while True:
                    chunk = response.read(1024 * 1024)
                    if not chunk:
                        break
                    output.write(chunk)
        temporary.replace(destination)
    except Exception:
        temporary.unlink(missing_ok=True)
        raise


def parse_unicode_emoji_test(path: Path) -> list[dict[str, str]]:
    found: dict[str, dict[str, str]] = {}
    with path.open("r", encoding="utf-8") as source:
        for line_number, line in enumerate(source, start=1):
            raw = line.split("#", 1)[0].strip()
            if not raw or ";" not in raw:
                continue
            sequence_text, status = (piece.strip() for piece in raw.split(";", 1))
            if status != "fully-qualified":
                continue
            sequence = sequence_text.split()
            if not sequence:
                continue
            key = normalize("-".join(sequence))
            if not key:
                continue
            comment = line.split("#", 1)[1].strip() if "#" in line else ""
            comment_parts = comment.split(" ", 2)
            name = comment_parts[2] if len(comment_parts) >= 3 else f"Unicode emoji line {line_number}"
            glyph = "".join(chr(int(point, 16)) for point in sequence)
            found.setdefault(key, {
                "codepoints": key,
                "glyph": glyph,
                "name": name.strip(),
                "unicode_status": status,
            })
    entries = list(found.values())
    if len(entries) < MIN_UNICODE_EMOJI:
        raise RuntimeError(
            f"Unicode {UNICODE_VERSION} yielded only {len(entries):,} unique "
            "fully-qualified emojis; refusing an incomplete audit."
        )
    return entries


def latest_record(history: Any) -> dict[str, Any] | None:
    if not isinstance(history, list):
        return None
    rows = [row for row in history if isinstance(row, dict)]
    if not rows:
        return None
    latest = [row for row in rows if row.get("isLatest") is True]
    return max(latest or rows, key=lambda row: str(row.get("date") or ""))


def display_name(record: Any, fallback: str) -> str:
    if isinstance(record, dict):
        alt = record.get("alt")
        if isinstance(alt, str) and alt.strip():
            return alt.strip()
    return fallback


def extract_metadata(metadata: dict[str, Any]):
    supported_raw = metadata.get("knownSupportedEmoji")
    data = metadata.get("data")
    if not isinstance(supported_raw, list) or not isinstance(data, dict):
        raise RuntimeError("Metadata is missing knownSupportedEmoji or data.")
    supported = {normalize(str(item)) for item in supported_raw if normalize(str(item))}
    data_keys = {normalize(str(key)) for key in data if normalize(str(key))}
    endpoints = set(supported) | set(data_keys)
    pair_records: dict[tuple[str, str], list[dict[str, Any]]] = {}
    source_rows = 0

    for raw_anchor, anchor_record in data.items():
        if not isinstance(anchor_record, dict):
            continue
        anchor = normalize(str(raw_anchor))
        if not anchor:
            continue
        combinations = anchor_record.get("combinations")
        if not isinstance(combinations, dict):
            continue
        for raw_partner, history in combinations.items():
            partner = normalize(str(raw_partner))
            if not partner:
                continue
            endpoints.add(partner)
            selected = latest_record(history)
            if selected is None:
                continue
            source_rows += 1
            left = normalize(str(selected.get("leftEmojiCodepoint") or anchor))
            right = normalize(str(selected.get("rightEmojiCodepoint") or partner))
            if not left or not right:
                continue
            endpoints.update((left, right))
            date = str(selected.get("date") or "")
            image_url = str(selected.get("gStaticUrl") or "")
            if not date and image_url:
                match = re.search(r"/emojikitchen/(\d{8})/", image_url)
                if match:
                    date = match.group(1)
            generated_url = False
            if not image_url and date:
                left_path = "-".join(f"u{part}" for part in left.split("-"))
                right_path = "-".join(f"u{part}" for part in right.split("-"))
                image_url = (
                    f"{GSTATIC_PREFIX}{date}/{left_path}/"
                    f"{left_path}_{right_path}.png"
                )
                generated_url = True
            valid_url = image_url.startswith(GSTATIC_PREFIX) and bool(date)
            pair_key = tuple(sorted((left, right)))
            pair_records.setdefault(pair_key, []).append({
                "left": left,
                "right": right,
                "date": date,
                "image_url": image_url,
                "valid_url": valid_url,
                "generated_url": generated_url,
                "source_anchor": anchor,
                "source_partner": partner,
            })
    return supported, data_keys, endpoints, pair_records, source_rows


def write_csv(path: Path, header: list[str], rows: list[list[Any]]) -> None:
    with path.open("w", newline="", encoding="utf-8-sig") as output:
        writer = csv.writer(output)
        writer.writerow(header)
        writer.writerows(rows)


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Test every unordered pair in Unicode 18.0 against Emoji Kitchen metadata."
    )
    parser.add_argument("--metadata-file", type=Path)
    parser.add_argument("--unicode-file", type=Path)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--shard-rows", type=int, default=DEFAULT_SHARD_ROWS)
    args = parser.parse_args()
    if args.shard_rows < 10_000:
        raise SystemExit("--shard-rows must be at least 10,000.")

    args.output_dir.mkdir(parents=True, exist_ok=True)
    metadata_path = args.metadata_file or args.output_dir / "metadata.json"
    unicode_path = args.unicode_file or args.output_dir / "emoji-test.txt"
    if args.metadata_file is None:
        print(f"Downloading Emoji Kitchen metadata snapshot {METADATA_REVISION}...", flush=True)
        download(METADATA_URL, metadata_path)
    if args.unicode_file is None:
        print(f"Downloading official Unicode Emoji {UNICODE_VERSION} data...", flush=True)
        download(UNICODE_URL, unicode_path)

    unicode_entries = parse_unicode_emoji_test(unicode_path)
    with metadata_path.open("r", encoding="utf-8") as source:
        metadata = json.load(source)
    if not isinstance(metadata, dict):
        raise RuntimeError("Emoji Kitchen metadata root is not an object.")

    supported, data_keys, endpoints, pair_records, source_rows = extract_metadata(metadata)
    entries_by_key = {entry["codepoints"]: dict(entry) for entry in unicode_entries}
    source_only = sorted(endpoints - set(entries_by_key))
    data_by_normalized = {
        normalize(str(key)): value for key, value in metadata["data"].items()
    }
    for key in source_only:
        record = data_by_normalized.get(key)
        entries_by_key[key] = {
            "codepoints": key,
            "glyph": to_emoji(key),
            "name": display_name(record, "Emoji Kitchen source-only sequence"),
            "unicode_status": "source-only",
        }

    # Preserve the Unicode source order, then append metadata-only sequences.
    ordered_keys = [entry["codepoints"] for entry in unicode_entries] + source_only
    entries: list[Emoji] = []
    for key in ordered_keys:
        raw = entries_by_key[key]
        source_record = data_by_normalized.get(key)
        entries.append(Emoji(
            codepoints=key,
            glyph=raw["glyph"],
            name=display_name(source_record, raw["name"]),
            unicode_status=raw["unicode_status"],
            is_known_supported=key in supported,
            has_metadata_entry=key in data_keys,
            is_unicode_rgi=raw["unicode_status"] == "fully-qualified",
        ))

    index_by_key = {entry.codepoints: i for i, entry in enumerate(entries)}
    compatible_records: dict[tuple[int, int], dict[str, Any]] = {}
    incomplete_records: dict[tuple[int, int], dict[str, Any]] = {}
    metadata_pairs_outside_universe = 0
    for pair_key, candidates in pair_records.items():
        if pair_key[0] not in index_by_key or pair_key[1] not in index_by_key:
            metadata_pairs_outside_universe += 1
            continue
        pair_index = tuple(sorted((index_by_key[pair_key[0]], index_by_key[pair_key[1]])))
        valid = [row for row in candidates if row["valid_url"]]
        selected = max(valid or candidates, key=lambda row: str(row.get("date") or ""))
        if valid:
            compatible_records[pair_index] = {**selected, "record_count": len(candidates)}
        else:
            incomplete_records[pair_index] = {**selected, "record_count": len(candidates)}

    universe_rows, supported_rows, unregistered_rows = [], [], []
    for index, entry in enumerate(entries):
        row = [
            index, entry.glyph, entry.codepoints, entry.name,
            "yes" if entry.is_known_supported else "no",
            "yes" if entry.has_metadata_entry else "no",
            "yes" if entry.is_unicode_rgi else "no",
            entry.unicode_status,
        ]
        universe_rows.append(row)
        (supported_rows if entry.is_known_supported else unregistered_rows).append(row)

    header = [
        "index", "emoji", "codepoints", "name", "known_supported_base",
        "has_metadata_entry", "unicode_rgi", "source_status",
    ]
    write_csv(args.output_dir / "emoji-universe.csv", header, universe_rows)
    write_csv(args.output_dir / "supported-emojis.csv", header, supported_rows)
    write_csv(args.output_dir / "unregistered-emojis.csv", header, unregistered_rows)

    compatible_path = args.output_dir / "compatible-pairs.csv.gz"
    compatible_count = 0
    with gzip.open(compatible_path, "wt", encoding="utf-8", newline="") as output:
        writer = csv.writer(output)
        writer.writerow([
            "left_index", "right_index", "left_emoji", "right_emoji",
            "left_codepoints", "right_codepoints", "source_left_codepoints",
            "source_right_codepoints", "latest_date", "image_url",
            "url_constructed_from_metadata", "metadata_record_count",
        ])
        for (left_index, right_index), record in sorted(compatible_records.items()):
            left, right = entries[left_index], entries[right_index]
            writer.writerow([
                left_index, right_index, left.glyph, right.glyph,
                left.codepoints, right.codepoints, record["left"], record["right"],
                record["date"], record["image_url"],
                "yes" if record["generated_url"] else "no", record["record_count"],
            ])
            compatible_count += 1

    incomplete_rows = []
    for (left_index, right_index), record in sorted(incomplete_records.items()):
        left, right = entries[left_index], entries[right_index]
        incomplete_rows.append([
            left_index, right_index, left.glyph, right.glyph,
            left.codepoints, right.codepoints, record["date"],
            record["image_url"], record["source_anchor"], record["source_partner"],
            record["record_count"],
        ])
    incomplete_path = args.output_dir / "incomplete-metadata-pairs.csv"
    write_csv(
        incomplete_path,
        [
            "left_index", "right_index", "left_emoji", "right_emoji",
            "left_codepoints", "right_codepoints", "date", "image_url",
            "metadata_anchor", "metadata_partner", "metadata_record_count",
        ],
        incomplete_rows,
    )

    negative_count = 0
    status_counts: Counter[str] = Counter()
    shard_paths: list[str] = []
    shard_handle: Any = None
    shard_writer: Any = None
    shard_number = 0
    shard_rows = 0

    def open_shard() -> None:
        nonlocal shard_handle, shard_writer, shard_number, shard_rows
        if shard_handle is not None:
            shard_handle.close()
        path = args.output_dir / f"incompatible-pairs-{shard_number:04d}.csv.gz"
        shard_handle = gzip.open(path, "wt", encoding="utf-8", newline="")
        shard_writer = csv.writer(shard_handle)
        shard_writer.writerow(["left_index", "right_index", "status_code"])
        shard_paths.append(path.name)
        shard_number += 1
        shard_rows = 0

    candidate_count = len(entries) * (len(entries) + 1) // 2
    tested = 0
    if candidate_count:
        open_shard()
    for left_index, left in enumerate(entries):
        for right_index in range(left_index, len(entries)):
            key = (left_index, right_index)
            if key in compatible_records or key in incomplete_records:
                tested += 1
                continue
            right = entries[right_index]
            if left.is_known_supported and right.is_known_supported:
                code = 1
            elif not left.is_known_supported and right.is_known_supported:
                code = 2
            elif left.is_known_supported and not right.is_known_supported:
                code = 3
            else:
                code = 4
            shard_writer.writerow([left_index, right_index, code])
            negative_count += 1
            status_counts[STATUS_TEXT[code]] += 1
            shard_rows += 1
            tested += 1
            if shard_rows >= args.shard_rows:
                open_shard()
        if left_index % 100 == 0:
            print(
                f"Progress: {left_index + 1:,}/{len(entries):,} emoji anchors; "
                f"{tested:,}/{candidate_count:,} pairs checked.",
                flush=True,
            )
    if shard_handle is not None:
        shard_handle.close()

    if tested != candidate_count:
        raise RuntimeError(
            f"Audit incomplete: tested {tested:,} of {candidate_count:,} candidate pairs."
        )
    if compatible_count + negative_count + len(incomplete_records) != candidate_count:
        raise RuntimeError("Result totals do not add up to the exhaustive pair count.")

    generated_at = datetime.now(timezone.utc).isoformat()
    known_count = sum(entry.is_known_supported for entry in entries)
    manifest = {
        "audit": "exhaustive-unordered-pair-lookup",
        "unicode_version": UNICODE_VERSION,
        "unicode_source": UNICODE_URL,
        "emoji_kitchen_repository": "xsalazar/emoji-kitchen-backend",
        "metadata_revision": METADATA_REVISION,
        "metadata_source": METADATA_URL,
        "generated_at_utc": generated_at,
        "unicode_fully_qualified_emoji_count": len(unicode_entries),
        "source_only_sequence_count": len(source_only),
        "tested_emoji_universe_count": len(entries),
        "known_supported_base_count": known_count,
        "unregistered_base_count": len(unregistered_rows),
        "metadata_data_key_count": len(data_keys),
        "metadata_combination_source_rows": source_rows,
        "unique_metadata_pair_keys": len(pair_records),
        "metadata_pairs_outside_universe": metadata_pairs_outside_universe,
        "candidate_pairs_including_self_pairs": candidate_count,
        "compatible_pairs": compatible_count,
        "incompatible_pairs": negative_count,
        "incomplete_metadata_pairs": len(incomplete_records),
        "incompatible_status_codes": dict(status_counts),
        "negative_shard_rows": args.shard_rows,
        "negative_shard_files": shard_paths,
        "positive_file": compatible_path.name,
        "incomplete_file": incomplete_path.name,
        "universe_file": "emoji-universe.csv",
        "supported_file": "supported-emojis.csv",
        "unregistered_file": "unregistered-emojis.csv",
        "semantics": {
            "pair_order": "unordered; A+B and B+A are one pair, matching app lookup",
            "self_pairs": "included",
            "unsupported_emoji_policy": "all Unicode 18.0 fully-qualified RGI emojis are tested even when absent from knownSupportedEmoji",
            "network_policy": "no per-pair HTTP requests; each candidate is checked against one downloaded metadata snapshot",
            "negative_result_policy": "absence from metadata is recorded, not silently dropped",
            "error_policy": "download, parse or validation errors abort the run and never become negative results",
        },
    }
    (args.output_dir / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    report = [
        "# Auditoria exaustiva de combinações Emoji Kitchen",
        "",
        f"- Gerado em UTC: {generated_at}",
        f"- Universo Unicode: Emoji {UNICODE_VERSION} (`fully-qualified` do `emoji-test.txt`).",
        f"- Revisão do banco consultado: `{METADATA_REVISION}`.",
        f"- Emojis Unicode padronizados: **{len(unicode_entries):,}**.",
        f"- Sequências adicionais encontradas somente nos metadados: **{len(source_only):,}**.",
        f"- Total de emojis/sequências testados: **{len(entries):,}**.",
        f"- Bases declaradas em `knownSupportedEmoji`: **{known_count:,}**.",
        f"- Emojis fora de `knownSupportedEmoji`: **{len(unregistered_rows):,}**.",
        f"- Total de pares testados, incluindo emoji + ele mesmo: **{candidate_count:,}**.",
        "",
        "## Resultado",
        "",
        "| Resultado | Quantidade |",
        "|---|---:|",
        f"| Compatíveis — há registro com imagem Gstatic | **{compatible_count:,}** |",
        f"| Incompatíveis — nenhum par no índice | **{negative_count:,}** |",
        f"| Registro incompleto — não classificado como incompatível | **{len(incomplete_records):,}** |",
        "",
        "## Motivos dos pares sem combinação",
        "",
        "| Código | Motivo | Quantidade |",
        "|---:|---|---:|",
    ]
    for code, description in STATUS_TEXT.items():
        report.append(f"| {code} | `{description}` | {status_counts[description]:,} |")
    report += [
        "",
        "## Arquivos com todos os resultados",
        "",
        "- `compatible-pairs.csv.gz`: todas as combinações encontradas, com emojis, codepoints, data e URL.",
        "- `incompatible-pairs-*.csv.gz`: todos os pares sem registro em arquivos comprimidos. Cada linha contém índices dos dois emojis e o código do motivo.",
        "- `emoji-universe.csv`: converte cada índice em emoji, nome, codepoints e situação de registro.",
        "- `supported-emojis.csv`: emojis que constam em `knownSupportedEmoji`.",
        "- `unregistered-emojis.csv`: emojis Unicode examinados que não constam em `knownSupportedEmoji`.",
        "- `incomplete-metadata-pairs.csv`: registros sem URL/data utilizável; ficam separados para revisão, nunca falsamente classificados como incompatíveis.",
        "- `manifest.json`: fontes, revisão, totais e regras da auditoria.",
        "",
        "## Como interpretar a execução",
        "",
        "A auditoria testa todas as duplas sem repetição de ordem (A+B e B+A contam como o mesmo par), incluindo A+A. Isso corresponde à busca do aplicativo, que aceita os dois sentidos e preserva a orientação real da URL de origem.",
        "",
        "O Google Emoji Kitchen é um catálogo pré-computado. O processo baixa uma cópia do índice e executa a consulta local para cada par possível; não envia milhões de requisições à CDN. Uma ausência no índice é registrada como incompatibilidade naquela revisão, não como erro de rede.",
        "",
        "Os pares negativos não são apagados do relatório. Eles ficam em arquivos gzip completos e podem ser relacionados aos emojis pelo índice em `emoji-universe.csv`. A aplicação só deve oferecer fusões classificadas como compatíveis.",
        "",
        "## Fontes",
        "",
        f"- Unicode Consortium: [Emoji {UNICODE_VERSION} emoji-test.txt]({UNICODE_URL}).",
        f"- Emoji Kitchen: [metadata.json na revisão {METADATA_REVISION}]({METADATA_URL}).",
        "",
        "A ausência de um par significa apenas que ele não consta neste snapshot. Não significa que o Unicode proíba a combinação nem que uma atualização futura não possa adicioná-la.",
        "",
    ]
    (args.output_dir / "report.md").write_text("\n".join(report), encoding="utf-8")

    # Source snapshots are temporary inputs and are not committed with the results.
    if args.metadata_file is None:
        metadata_path.unlink(missing_ok=True)
    if args.unicode_file is None:
        unicode_path.unlink(missing_ok=True)

    print(json.dumps({
        "unicode_emoji_count": len(unicode_entries),
        "source_only_sequences": len(source_only),
        "emoji_universe_count": len(entries),
        "candidate_pairs": candidate_count,
        "compatible_pairs": compatible_count,
        "incompatible_pairs": negative_count,
        "incomplete_metadata_pairs": len(incomplete_records),
        "negative_shards": len(shard_paths),
        "output_dir": str(args.output_dir),
    }, ensure_ascii=False, indent=2), flush=True)


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(f"FATAL: {error}", file=sys.stderr, flush=True)
        raise
