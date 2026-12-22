#!/usr/bin/env python3
"""Refresh the pinned Emoji Kitchen compatibility database."""

import json
import urllib.request
from pathlib import Path

SOURCE_REVISION = "b816d37a267dbbfe3bac52ecae01911a15bd09ba"
SOURCE_URL = (
    "https://raw.githubusercontent.com/MattFor/emoji-mixer/"
    f"{SOURCE_REVISION}/compatibility.json"
)
OUTPUT_PATH = (
    Path(__file__).resolve().parents[1]
    / "app/src/main/assets/emoji-kitchen-compatibility.json"
)


def main():
    request = urllib.request.Request(
        SOURCE_URL, headers={"User-Agent": "EmojiFusionMix-data-updater"}
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        data = json.loads(response.read().decode("utf-8"))

    if not isinstance(data.get("$e"), list) or not isinstance(data.get("$d"), list):
        raise SystemExit("Invalid Emoji Kitchen compatibility database.")
    count = sum(
        len(value) for key, value in data.items()
        if not key.startswith("$") and isinstance(value, list)
    )
    if count < 1000:
        raise SystemExit("Compatibility database unexpectedly small; refusing update.")

    OUTPUT_PATH.write_text(
        json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )
    print(f"Updated {count:,} records from {SOURCE_REVISION}.")


if __name__ == "__main__":
    main()
