#!/usr/bin/env python3
"""Local source hygiene checker (NOT a production server or crawler)."""
from __future__ import annotations

import json
import sys
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def main() -> int:
    sources = json.loads((ROOT / "data" / "sources" / "sources.json").read_text(encoding="utf-8"))
    today = date.today()
    overdue = []
    errors = []

    for s in sources:
        if not s["url"].startswith("https://"):
            errors.append(f"{s['id']}: non-HTTPS URL {s['url']}")
        if not s.get("legal_reference"):
            errors.append(f"{s['id']}: missing legal_reference")
        nr = s.get("next_review")
        if nr:
            nr_date = date.fromisoformat(nr)
            if nr_date <= today:
                overdue.append(f"{s['id']} (due {nr})")

    print(f"Checked {len(sources)} primary sources.")
    if overdue:
        print(f"Overdue for human legal review ({len(overdue)}): {', '.join(overdue)}")
    if errors:
        for e in errors:
            print(f"ERROR: {e}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
