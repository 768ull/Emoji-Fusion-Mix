#!/usr/bin/env python3
"""Build a compact, native SQLite Emoji Kitchen index from the public metadata feed.

The upstream JSON is intentionally not copied into the repository or parsed on
Android. CI converts it into a small read-only database and a UI catalog.
"""

from __future__ import annotations

import argparse
import json
import re
import sqlite3
import urllib.request
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
SOURCE_REVISION = "b36fc0b871b285c8a2ab503135b7a0933077a65d"
SOURCE_URL = (
    "https://raw.githubusercontent.com/xsalazar/emoji-kitchen-backend/"
    f"{SOURCE_REVISION}/app/metadata.json"
)
DATABASE_PATH = ASSETS / "emoji-kitchen.db"
CATALOG_PATH = ASSETS / "emojis.json"
EQUIVALENTS_PATH = ASSETS / "emoji-kitchen-equivalences.json"
VERSION_PATH = ASSETS / "emoji-kitchen-dataset-version.txt"
MIN_SUPPORTED = 600
MIN_COMBINATIONS = 100_000

GROUPS = (
    "Smileys & Emotion",
    "People & Body",
    "Animals & Nature",
    "Food & Drink",
    "Travel & Places",
    "Activities",
    "Objects",
    "Symbols",
)

def normalize(sequence: str) -> str:
    parts = []
    for token in str(sequence).lower().split("-"):
        token = token.removeprefix("u")
        if not token:
            continue
        value = int(token, 16)
        if value not in (0xFE0E, 0xFE0F):
            parts.append(f"{value:x}")
    return "-".join(parts)

def to_emoji(sequence: str) -> str:
    points = []
    for token in str(sequence).lower().split("-"):
        token = token.removeprefix("u")
        if token:
            points.append(chr(int(token, 16)))
    return "".join(points)

def classify(alt: str, keywords: list[str]) -> str:
    text = " ".join([alt, *keywords]).casefold()
    if re.search(r"\b(face|smile|smiling|grinning|frowning|crying|kiss|tongue|heart|emotion|angry|happy|sad|laugh|blush|dream|sleepy|dizzy)\b", text):
        return "Smileys & Emotion"
    if re.search(r"\b(person|people|man|woman|boy|girl|child|family|hand|hands|finger|arm|leg|foot|feet|body|eye|ear|nose|brain|hair|baby|adult|worker|student|athlete|skin)\b", text):
        return "People & Body"
    if re.search(r"\b(animal|animals|bird|cat|dog|fish|horse|monkey|bear|fox|frog|snake|whale|shark|bug|insect|plant|flower|tree|leaf|mushroom|nature|earth|moon|sun|cloud|rain|snow|wind|fire|ocean|sea|weather)\b", text):
        return "Animals & Nature"
    if re.search(r"\b(food|drink|fruit|vegetable|meal|bread|meat|rice|cake|cookie|candy|chocolate|coffee|tea|milk|beer|bottle|cooking|dish|snack|pizza|burger|sushi)\b", text):
        return "Food & Drink"
    if re.search(r"\b(car|vehicle|truck|bus|train|railway|airplane|aircraft|helicopter|boat|ship|bicycle|motorcycle|transport|traffic|road|building|house|place|map|globe|mountain|beach|city|hotel|station|compass|time|clock)\b", text):
        return "Travel & Places"
    if re.search(r"\b(sport|sports|game|gaming|ball|trophy|medal|award|music|musical|instrument|art|artist|playing|competition|ticket|event|juggling|performing)\b", text):
        return "Activities"
    if re.search(r"\b(tool|tools|computer|phone|telephone|camera|light bulb|bulb|flashlight|book|books|mail|envelope|key|lock|household|office|medical|science|battery|printer|keyboard|money|clothing|bag|gift|weapon|sword|hammer|microphone|headphone)\b", text):
        return "Objects"
    return "Symbols"

def read_metadata(path: str | None) -> dict[str, Any]:
    if path:
        with open(path, "r", encoding="utf-8") as source:
            return json.load(source)
    request = urllib.request.Request(
        SOURCE_URL,
        headers={
            "User-Agent": "Emoji-Fusion-Mix-native-dataset-builder/1.5",
            "Accept": "application/json",
        },
    )
    with urllib.request.urlopen(request, timeout=180) as response:
        return json.load(response)

def best_latest(records: list[dict[str, Any]]) -> dict[str, Any] | None:
    candidates = [row for row in records if row.get("isLatest") is True]
    if not candidates:
        candidates = records
    if not candidates:
        return None
    return max(candidates, key=lambda row: str(row.get("date", "")))

def write_database(metadata: dict[str, Any], supported: list[str]) -> tuple[int, int]:
    ASSETS.mkdir(parents=True, exist_ok=True)
    temporary = DATABASE_PATH.with_suffix(".db.tmp")
    if temporary.exists():
        temporary.unlink()
    connection = sqlite3.connect(temporary)
    succeeded = False
    try:
        connection.execute("PRAGMA journal_mode=OFF")
        connection.execute("PRAGMA synchronous=OFF")
        connection.execute("PRAGMA temp_store=MEMORY")
        connection.execute("PRAGMA page_size=4096")
        connection.executescript("""
            CREATE TABLE metadata (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            );
            CREATE TABLE emojis (
                codepoint TEXT PRIMARY KEY,
                glyph TEXT NOT NULL,
                alt TEXT NOT NULL,
                keywords TEXT NOT NULL,
                gboard_order INTEGER NOT NULL
            );
            CREATE TABLE combinations (
                left_codepoint TEXT NOT NULL,
                right_codepoint TEXT NOT NULL,
                image_url TEXT NOT NULL,
                alt TEXT NOT NULL,
                date TEXT NOT NULL,
                gboard_order INTEGER NOT NULL,
                PRIMARY KEY (left_codepoint, right_codepoint)
            );
            CREATE INDEX combinations_by_right
                ON combinations (right_codepoint, left_codepoint);
        """)

        source_data = metadata.get("data")
        if not isinstance(source_data, dict):
            raise SystemExit("Upstream metadata has no valid 'data' object.")
        source_by_normalized = {normalize(key): value for key, value in source_data.items()}

        normalized_supported = {normalize(value) for value in supported}
        emoji_rows = []
        for raw_codepoint in supported:
            key = normalize(raw_codepoint)
            record = source_data.get(raw_codepoint) or source_data.get(key) or source_by_normalized.get(key)
            if not isinstance(record, dict):
                raise SystemExit(f"Missing metadata record for supported emoji {raw_codepoint}.")
            alt = str(record.get("alt") or to_emoji(raw_codepoint))
            keywords = record.get("keywords") or []
            if not isinstance(keywords, list):
                keywords = []
            emoji_rows.append((
                key,
                to_emoji(raw_codepoint),
                alt,
                json.dumps([str(item) for item in keywords], ensure_ascii=False, separators=(",", ":")),
                int(record.get("gBoardOrder") or 0),
            ))
        connection.executemany(
            "INSERT OR REPLACE INTO emojis VALUES (?, ?, ?, ?, ?)", emoji_rows
        )

        pair_rows: dict[tuple[str, str], tuple[str, str, str, int]] = {}
        for raw_anchor in supported:
            anchor = normalize(raw_anchor)
            record = source_data.get(raw_anchor) or source_data.get(anchor) or source_by_normalized.get(anchor)
            if not isinstance(record, dict):
                continue
            combinations = record.get("combinations") or {}
            if not isinstance(combinations, dict):
                continue
            for raw_target, history in combinations.items():
                target = normalize(raw_target)
                if target not in normalized_supported or not isinstance(history, list):
                    continue
                latest = best_latest([item for item in history if isinstance(item, dict)])
                if latest is None:
                    continue
                left = normalize(latest.get("leftEmojiCodepoint") or anchor)
                right = normalize(latest.get("rightEmojiCodepoint") or target)
                if left not in normalized_supported or right not in normalized_supported:
                    continue
                date = str(latest.get("date") or "")
                if not date:
                    continue
                image_url = str(latest.get("gStaticUrl") or "")
                if not image_url:
                    left_path = "-".join(f"u{part}" for part in left.split("-"))
                    right_path = "-".join(f"u{part}" for part in right.split("-"))
                    image_url = (
                        "https://www.gstatic.com/android/keyboard/emojikitchen/"
                        f"{date}/{left_path}/{left_path}_{right_path}.png"
                    )
                if not image_url.startswith("https://www.gstatic.com/android/keyboard/emojikitchen/"):
                    continue
                pair = (left, right)
                value = (
                    image_url,
                    str(latest.get("alt") or f"{to_emoji(left)} + {to_emoji(right)}"),
                    date,
                    int(latest.get("gBoardOrder") or 0),
                )
                previous = pair_rows.get(pair)
                if previous is None or date >= previous[2]:
                    pair_rows[pair] = value

        connection.executemany(
            "INSERT OR REPLACE INTO combinations VALUES (?, ?, ?, ?, ?, ?)",
            [
                (left, right, values[0], values[1], values[2], values[3])
                for (left, right), values in pair_rows.items()
            ],
        )
        connection.executemany(
            "INSERT INTO metadata VALUES (?, ?)",
            [
                ("source_repository", "xsalazar/emoji-kitchen-backend"),
                ("source_revision", SOURCE_REVISION),
                ("source_url", SOURCE_URL),
                ("supported_emoji_count", str(len(emoji_rows))),
                ("combination_count", str(len(pair_rows))),
            ],
        )
        connection.commit()
        connection.execute("VACUUM")
        succeeded = True
        return len(emoji_rows), len(pair_rows)
    finally:
        connection.close()
        if succeeded and temporary.exists():
            temporary.replace(DATABASE_PATH)
        elif temporary.exists():
            temporary.unlink()

def build_catalog(metadata: dict[str, Any], supported: list[str]) -> tuple[int, int]:
    old_catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    old_by_key = {}
    for item in old_catalog:
        if isinstance(item, list) and len(item) >= 3:
            old_by_key[normalize("-".join(f"{ord(ch):x}" for ch in item[0]))] = item

    equivalents_raw = json.loads(EQUIVALENTS_PATH.read_text(encoding="utf-8"))
    data = metadata["data"]
    data_by_normalized = {normalize(key): value for key, value in data.items()}
    supported_keys = {normalize(item) for item in supported}
    aliases: dict[str, str] = {}
    for alias_raw, canonical_raw in equivalents_raw.items():
        alias, canonical = normalize(alias_raw), normalize(canonical_raw)
        if alias not in supported_keys and canonical in supported_keys:
            aliases[alias] = canonical

    catalog = []
    for raw_codepoint in supported:
        key = normalize(raw_codepoint)
        old = old_by_key.get(key)
        record = data.get(raw_codepoint) or data.get(key) or data_by_normalized.get(key) or {}
        alt = str(record.get("alt") or (old[1] if old else to_emoji(raw_codepoint)))
        keywords = record.get("keywords") if isinstance(record.get("keywords"), list) else []
        group = old[2] if old and old[2] in GROUPS else classify(alt, keywords)
        catalog.append([to_emoji(raw_codepoint), alt, group, " ".join(str(item) for item in keywords)])

    target_by_key = {
        normalize("-".join(f"{ord(ch):x}" for ch in item[0])): item
        for item in catalog
    }
    for alias, canonical in aliases.items():
        old = old_by_key.get(alias)
        target = target_by_key[canonical]
        glyph = old[0] if old else to_emoji(alias)
        name = old[1] if old else f"{target[1]} (equivalente)"
        group = old[2] if old and old[2] in GROUPS else target[2]
        target_record = data_by_normalized.get(canonical, {})
        target_keywords = target_record.get("keywords") if isinstance(target_record.get("keywords"), list) else []
        catalog.append([glyph, name, group, " ".join(str(item) for item in target_keywords)])

    catalog.sort(key=lambda item: (GROUPS.index(item[2]) if item[2] in GROUPS else len(GROUPS), item[1].casefold(), item[0]))
    CATALOG_PATH.write_text(
        json.dumps(catalog, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )
    EQUIVALENTS_PATH.write_text(
        json.dumps(
            {alias: canonical for alias, canonical in equivalents_raw.items()
             if normalize(alias) in aliases},
            ensure_ascii=False,
            separators=(",", ":"),
        ) + "\n",
        encoding="utf-8",
    )
    return len(catalog), len(aliases)

def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--metadata", help="Use a local metadata.json instead of downloading upstream.")
    parser.add_argument("--force", action="store_true", help="Rebuild even if this dataset revision is already present.")
    args = parser.parse_args()

    if not args.force and DATABASE_PATH.exists() and VERSION_PATH.exists():
        if VERSION_PATH.read_text(encoding="utf-8").strip() == SOURCE_REVISION:
            print("Emoji Kitchen SQLite dataset already matches the pinned source revision.")
            return

    metadata = read_metadata(args.metadata)
    supported = metadata.get("knownSupportedEmoji")
    if not isinstance(supported, list):
        raise SystemExit("Upstream metadata has no valid 'knownSupportedEmoji' list.")
    deduplicated = {}
    for item in supported:
        deduplicated.setdefault(normalize(str(item)), str(item))
    supported = list(deduplicated.values())
    if len(supported) < MIN_SUPPORTED:
        raise SystemExit(f"Supported emoji catalog unexpectedly small: {len(supported)}.")
    if not isinstance(metadata.get("data"), dict):
        raise SystemExit("Upstream metadata is missing its data map.")

    unique_count, combination_count = write_database(metadata, supported)
    catalog_count, alias_count = build_catalog(metadata, supported)
    if combination_count < MIN_COMBINATIONS:
        raise SystemExit(
            f"Combination index unexpectedly small: {combination_count:,}; "
            "refusing to publish an incomplete database."
        )
    VERSION_PATH.write_text(SOURCE_REVISION + "\n", encoding="utf-8")
    print(
        f"Native Emoji Kitchen dataset ready: {unique_count:,} supported base emojis, "
        f"{combination_count:,} latest directed combination records, "
        f"{alias_count:,} verified aliases, {catalog_count:,} catalog entries."
    )
    print(f"SQLite database: {DATABASE_PATH.stat().st_size:,} bytes")

if __name__ == "__main__":
    main()
