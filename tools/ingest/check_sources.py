#!/usr/bin/env python3
"""Local source hygiene checker (NOT a production server or crawler)."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence-dir", type=Path, help="Local Gazette PDFs named fek-NUMBER.pdf")
    args = parser.parse_args()
    sources = json.loads((ROOT / "data" / "sources" / "sources.json").read_text(encoding="utf-8"))
    today = date.today()
    overdue = []
    errors = []

    checked = {}
    for s in sources:
        digest = s.get("content_hash", "")
        if digest.startswith("sha256:"):
            match = re.fullmatch(r"https://api\.et\.gr/api(?:FEK|LAW)/1/\d{4}/(\d+)/pdf(?:#page=\d+)?", s["url"])
            if not match or not re.fullmatch(r"sha256:[a-f0-9]{64}", digest):
                errors.append(f"{s['id']}: invalid Gazette reference or digest")
            elif args.evidence_dir:
                pdf = args.evidence_dir / f"fek-{match[1]}.pdf"
                if pdf not in checked:
                    try:
                        with pdf.open("rb") as stream:
                            if stream.read(5) != b"%PDF-":
                                raise ValueError
                            stream.seek(0)
                            checked[pdf] = "sha256:" + hashlib.file_digest(stream, "sha256").hexdigest()
                    except (ValueError, OSError):
                        errors.append(f"{s['id']}: missing or unreadable local PDF")
                        continue
                if checked[pdf] != digest:
                    errors.append(f"{s['id']}: Gazette PDF changed")
        if not s["url"].startswith("https://"):
            errors.append(f"{s['id']}: non-HTTPS URL {s['url']}")
        if not s.get("legal_reference"):
            errors.append(f"{s['id']}: missing legal_reference")
        nr = s.get("next_review")
        if nr:
            nr_date = date.fromisoformat(nr)
            if nr_date <= today:
                overdue.append(f"{s['id']} (due {nr})")

    print(f"Checked {len(sources)} source records offline.")
    if args.evidence_dir:
        print(f"Read {len(checked)} distinct Gazette PDFs for digest comparison.")
    if overdue:
        print(f"Overdue for human legal review ({len(overdue)}): {', '.join(overdue)}")
    if errors:
        for e in errors:
            print(f"ERROR: {e}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
