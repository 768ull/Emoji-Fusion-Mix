#!/usr/bin/env python3
"""Validate direct Emoji Kitchen records and documented equivalent emojis."""

import json
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG_PATH = ROOT / "app/src/main/assets/emojis.json"
COMPATIBILITY_PATH = ROOT / "app/src/main/assets/emoji-kitchen-compatibility.json"
EQUIVALENTS_PATH = ROOT / "app/src/main/assets/emoji-kitchen-equivalences.json"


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
    equivalents_raw = json.loads(EQUIVALENTS_PATH.read_text(encoding="utf-8"))

    direct = {
        normalize(key)
        for key, records in compatibility.items()
        if not key.startswith("$") and isinstance(records, list) and records
    }
    equivalents = {
        normalize(alias): normalize(canonical)
        for alias, canonical in equivalents_raw.items()
    }
    catalog_keys = [emoji_key(entry[0]) for entry in catalog]
    catalog_set = set(catalog_keys)

    if len(catalog_keys) != len(catalog_set):
        raise SystemExit("Catalog contains duplicated emoji entries.")
    if len(equivalents) != len(equivalents_raw):
        raise SystemExit("Equivalent map contains duplicate normalized aliases.")
    if set(equivalents) & direct:
        raise SystemExit("An equivalent alias also has its own direct database record.")

    invalid_targets = {
        alias: canonical
        for alias, canonical in equivalents.items()
        if canonical not in direct
    }
    if invalid_targets:
        raise SystemExit(f"Equivalent aliases point to emojis without direct records: {invalid_targets}")

    allowed = direct | set(equivalents)
    unsupported = catalog_set - allowed
    missing = allowed - catalog_set
    if unsupported:
        raise SystemExit(
            "Catalog contains emojis without a direct record or documented equivalent: "
            + ", ".join(sorted(unsupported)[:20])
        )
    if missing:
        raise SystemExit(
            "Catalog is missing directly supported or documented equivalent emojis: "
            + ", ".join(sorted(missing)[:20])
        )

    if len(direct) != 619:
        raise SystemExit(f"Expected 619 direct Emoji Kitchen records, found {len(direct)}.")
    if len(equivalents) != 129:
        raise SystemExit(f"Expected 129 documented equivalents, found {len(equivalents)}.")
    if len(catalog) != 748:
        raise SystemExit(f"Expected 748 compatible catalog items, found {len(catalog)}.")

    categories = Counter(entry[2] for entry in catalog)
    if "Flags" in categories:
        raise SystemExit("Flags must remain excluded from the Emoji Kitchen catalog.")

    print(
        f"Emoji catalog valid: {len(direct)} direct records + {len(equivalents)} equivalents "
        f"= {len(catalog)} compatible emojis across {len(categories)} categories."
    )


if __name__ == "__main__":
    main()
