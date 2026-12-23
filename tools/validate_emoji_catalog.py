#!/usr/bin/env python3
"""Validate the generated native Emoji Kitchen catalog and SQLite index."""

import json
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
CATALOG = ASSETS / "emojis.json"
DATABASE = ASSETS / "emoji-kitchen.db"
EQUIVALENTS = ASSETS / "emoji-kitchen-equivalences.json"
VERSION = ASSETS / "emoji-kitchen-dataset-version.txt"

GROUPS = {
    "Smileys & Emotion", "People & Body", "Animals & Nature", "Food & Drink",
    "Travel & Places", "Activities", "Objects", "Symbols",
}

def normalize(sequence: str) -> str:
    values = []
    for token in sequence.split("-"):
        token = token.removeprefix("u").removeprefix("U")
        value = int(token, 16)
        if value not in (0xFE0E, 0xFE0F):
            values.append(f"{value:x}")
    return "-".join(values)

def emoji_key(emoji: str) -> str:
    return normalize("-".join(f"{ord(ch):x}" for ch in emoji))

def main() -> None:
    for path in (CATALOG, DATABASE, EQUIVALENTS, VERSION):
        if not path.exists():
            raise SystemExit(f"Missing generated asset: {path}")

    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    equivalents_raw = json.loads(EQUIVALENTS.read_text(encoding="utf-8"))
    catalog_keys = [emoji_key(item[0]) for item in catalog]
    if len(catalog_keys) != len(set(catalog_keys)):
        raise SystemExit("Catalog contains duplicate normalized emoji entries.")
    if any(len(item) < 3 or item[2] not in GROUPS for item in catalog):
        raise SystemExit("Catalog contains an invalid category.")

    connection = sqlite3.connect(f"file:{DATABASE}?mode=ro", uri=True)
    try:
        integrity = connection.execute("PRAGMA integrity_check").fetchone()[0]
        if integrity != "ok":
            raise SystemExit(f"SQLite integrity check failed: {integrity}")
        base_count = connection.execute("SELECT COUNT(*) FROM emojis").fetchone()[0]
        combo_count = connection.execute("SELECT COUNT(*) FROM combinations").fetchone()[0]
        source_revision = dict(connection.execute("SELECT key, value FROM metadata")).get("source_revision")
        if base_count < 600:
            raise SystemExit(f"Only {base_count} supported base emojis were generated.")
        if combo_count < 100_000:
            raise SystemExit(f"Only {combo_count:,} combinations were generated.")
        if not source_revision or source_revision != VERSION.read_text(encoding="utf-8").strip():
            raise SystemExit("Dataset revision does not match the generated version marker.")

        direct = {
            row[0] for row in connection.execute("SELECT codepoint FROM emojis")
        }
        aliases = {
            normalize(alias): normalize(target)
            for alias, target in equivalents_raw.items()
        }
        if len(aliases) != len(equivalents_raw):
            raise SystemExit("Equivalent map has duplicate normalized aliases.")
        if set(aliases) & direct:
            raise SystemExit("An alias overlaps a directly supported base emoji.")
        if any(target not in direct for target in aliases.values()):
            raise SystemExit("An alias points to a base emoji missing from the database.")
        expected_catalog = direct | set(aliases)
        if set(catalog_keys) != expected_catalog:
            raise SystemExit(
                f"Catalog mismatch: {len(catalog_keys)} entries, "
                f"{len(expected_catalog)} expected from direct emojis and aliases."
            )

        invalid_url = connection.execute(
            "SELECT COUNT(*) FROM combinations "
            "WHERE image_url NOT LIKE 'https://www.gstatic.com/android/keyboard/emojikitchen/%'"
        ).fetchone()[0]
        if invalid_url:
            raise SystemExit(f"{invalid_url} combinations contain an invalid image URL.")
        invalid_emoji = connection.execute(
            "SELECT COUNT(*) FROM combinations c "
            "LEFT JOIN emojis l ON l.codepoint=c.left_codepoint "
            "LEFT JOIN emojis r ON r.codepoint=c.right_codepoint "
            "WHERE l.codepoint IS NULL OR r.codepoint IS NULL"
        ).fetchone()[0]
        if invalid_emoji:
            raise SystemExit(f"{invalid_emoji} combinations reference unknown emojis.")
    finally:
        connection.close()

    print(
        f"Native Emoji Kitchen engine valid: {base_count:,} supported base emojis, "
        f"{combo_count:,} combinations, {len(aliases):,} verified equivalents, "
        f"{len(catalog):,} catalog items. SQLite integrity: OK."
    )

if __name__ == "__main__":
    main()
