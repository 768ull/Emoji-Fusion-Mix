#!/usr/bin/env python3
"""Ensure the app catalog contains exactly the emojis with Emoji Kitchen records."""

import json
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG_PATH = ROOT / "app/src/main/assets/emojis.json"
COMPATIBILITY_PATH = ROOT / "app/src/main/assets/emoji-kitchen-compatibility.json"


def normalize(sequence: str) -> str:
    result = []
    for token in sequence.split("-"):
        token = token.removeprefix("u").removeprefix("U").lower()
        try:
            codepoint = int(token, 16)
        except ValueError as error:
            raise SystemExit(f"Invalid code point in compatibility key: {token}") from error
        if codepoint not in (0xFE0E, 0xFE0F):
            result.append(f"{codepoint:x}")
    return "-".join(result)


def emoji_key(emoji: str) -> str:
    return normalize("-".join(f"{ord(char):x}" for char in emoji))


def main() -> None:
    catalog = json.loads(CATALOG_PATH.read_text(encoding="utf-8"))
    compatibility = json.loads(COMPATIBILITY_PATH.read_text(encoding="utf-8"))

    supported = {
        normalize(key)
        for key, records in compatibility.items()
        if not key.startswith("$") and isinstance(records, list) and records
    }
    catalog_keys = [emoji_key(entry[0]) for entry in catalog]

    if len(catalog_keys) != len(set(catalog_keys)):
        raise SystemExit("Catalog contains duplicated emoji entries.")

    catalog_set = set(catalog_keys)
    unsupported = catalog_set - supported
    missing = supported - catalog_set

    if unsupported:
        raise SystemExit(
            "Catalog contains emojis without an Emoji Kitchen fusion record: "
            + ", ".join(sorted(unsupported)[:20])
        )
    if missing:
        raise SystemExit(
            "Catalog is missing emojis that have Emoji Kitchen fusion records: "
            + ", ".join(sorted(missing)[:20])
        )

    if len(catalog) != 619:
        raise SystemExit(
            f"Expected 619 registered fusion emojis for this pinned database, found {len(catalog)}."
        )

    categories = Counter(entry[2] for entry in catalog)
    print(
        f"Emoji catalog valid: {len(catalog)} supported emojis, "
        f"{len(categories)} non-empty categories, "
        "all entries have Emoji Kitchen fusion records."
    )


if __name__ == "__main__":
    main()
