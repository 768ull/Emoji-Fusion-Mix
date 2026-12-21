#!/usr/bin/env python3
"""Build the bundled pair index from the pinned MIT-licensed Emoji Menu table."""

import argparse
import json
import re
import urllib.request
from pathlib import Path


SOURCE_REVISION = "8f9c0982e1d6480c20754e3c0192c3532f98f76a"
SOURCE_URL = (
    "https://raw.githubusercontent.com/GRA0007/emoji-menu/"
    f"{SOURCE_REVISION}/emoji/emoji.js"
)
PAIR_PATTERN = re.compile(
    r"\[\s*'([0-9a-fA-F-]+)'\s*,\s*'([0-9a-fA-F-]+)'\s*\]"
)
OUTPUT_PATH = (
    Path(__file__).resolve().parents[1]
    / "app/src/main/assets/emoji-kitchen-pairs.json"
)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--source",
        type=Path,
        help="Use a local emoji.js copy instead of downloading the pinned source.",
    )
    args = parser.parse_args()

    if args.source:
        contents = args.source.read_text(encoding="utf-8")
    else:
        with urllib.request.urlopen(SOURCE_URL, timeout=30) as response:
            contents = response.read().decode("utf-8")

    pairs = sorted(set(
        (left.lower(), right.lower())
        for left, right in PAIR_PATTERN.findall(contents)
    ))
    if not pairs:
        raise SystemExit("No emoji pair records found; refusing to replace the asset.")

    OUTPUT_PATH.write_text(
        json.dumps(pairs, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )
    print(f"Wrote {len(pairs)} pair records to {OUTPUT_PATH}")


if __name__ == "__main__":
    main()
