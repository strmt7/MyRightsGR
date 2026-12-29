#!/usr/bin/env python3
"""Local source hygiene checker (NOT a production server or crawler)."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sqlite3
import sys
from contextlib import closing
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
EU_ROOT = "https://publications.europa.eu/resource/cellar/"
GREEK_PUBLICATION = re.compile(
    r"https://api\.et\.gr/api(LAW/1|FEK/[12])/([0-9]{4})/([1-9][0-9]*)/pdf(?:#page=([1-9][0-9]{0,5}))?"
)
EU_DOCUMENT = re.compile(
    re.escape(EU_ROOT) + r"[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\.[0-9]+\.[0-9]+/"
    r"DOC_([1-9][0-9]{0,3})(?:#page=([1-9][0-9]{0,5}))?"
)


def eu_document(record: dict) -> re.Match | None:
    code = record.get("celex")
    if not isinstance(code, str) or not re.fullmatch(
        r"3[0-9]{4}[RLH][0-9]{4}|0[0-9]{4}[RLH][0-9]{4}-[0-9]{8}", code
    ):
        return None
    if code.startswith("0"):
        try:
            if date.fromisoformat(code[11:]).year < int(code[1:5]):
                return None
        except ValueError:
            return None
    return EU_DOCUMENT.fullmatch(record["url"])


def matching_titles(record: dict) -> bool:
    """Compare both displayed references to an already validated CELEX code."""
    code = record["celex"]
    year, kind, number = code[1:5], code[5], str(int(code[6:10]))
    numbers = {f"{year}/{number}", f"{number}/{year}"}
    if int(year) < 2000:
        numbers.add(f"{year[2:]}/{number}")
    names = {"R": ("Κανονισμός", "Regulation"), "L": ("Οδηγία", "Directive"),
             "H": ("Σύσταση", "Recommendation")}
    for locale, name in zip(("el", "en"), names[kind], strict=True):
        title = record.get(f"title_{locale}") or ""
        if code.startswith("0"):
            day = date.fromisoformat(code[11:]).strftime("%d.%m.%Y")
            kind_label = "ενοποιημένο" if locale == "el" else "consolidated"
            if day not in title or kind_label not in title.casefold():
                return False
        found = re.search(r"(?<!\d)[0-9]+/[0-9]+(?!\d)", title)
        if not found or found[0] not in numbers or name.casefold() not in title.casefold():
            return False
    return True


def check_archive(root: Path, sources: list[dict]) -> list[str]:
    """Bind the pinned bytes and page to a dated entry from the official publisher."""
    problems = []
    verified = {}
    anchors = 0
    uri = (root / "LawsGR.sqlite3").resolve().as_uri() + "?mode=ro"
    with closing(sqlite3.connect(uri, uri=True, timeout=10)) as db:
        db.execute("PRAGMA trusted_schema=OFF")
        db.execute("BEGIN")
        for record in sources:
            url = record["url"]
            eu = url.startswith(EU_ROOT) or "celex" in record
            if not eu and not url.startswith("https://api.et.gr/"):
                continue
            pin = record.get("content_hash") or ""
            digest = pin.removeprefix("sha256:")
            ref = GREEK_PUBLICATION.fullmatch(url)
            office = eu_document(record) if eu else None
            if not (office if eu else ref) or not re.fullmatch(r"sha256:[a-f0-9]{64}", pin):
                problems.append(f"{record['id']}: missing or malformed official publication pin")
                continue
            if digest not in verified:
                try:
                    with (root / "pdf" / (digest + ".pdf")).open("rb") as stream:
                        is_pdf = stream.read(5) == b"%PDF-"
                        stream.seek(0)
                        verified[digest] = is_pdf and hashlib.file_digest(stream, "sha256").hexdigest() == digest
                except OSError:
                    verified[digest] = False
            if not verified[digest]:
                problems.append(f"{record['id']}: missing or altered archive PDF")
                continue
            if office:
                # Different parts of one act can have different URLs and hashes.
                # A CELEX match alone does not identify a PDF, page or language.
                code = record["celex"]
                edition = date.fromisoformat(code[11:]).isoformat() if code.startswith("0") else None
                basis = "eu-consolidation" if edition else "official-journal"
                row = db.execute("""
                    SELECT e.publication FROM eu_files e JOIN timeline t ON t.url=e.url
                    JOIN pages p ON p.sha=t.sha JOIN documents d ON d.sha=t.sha
                    WHERE e.celex=? AND e.url=? AND e.publication=t.source_date
                    AND t.basis=? AND t.status='in-range' AND t.sha=?
                    AND p.page=? AND p.page<=d.pages LIMIT 1
                """, (code, url.partition("#")[0], basis, digest, int(office[2] or 1))).fetchone()
                if row is None or (edition and edition != row[0]):
                    problems.append(f"{record['id']}: no matching EU publication, date and page")
                else:
                    anchors += 1
                continue
            publication, year, number, page = ref.groups()
            kind, series = publication.split("/")
            # A matching download URL is insufficient if the printed issue
            # belongs to another year, number or series in the Gazette.
            if kind == "FEK":
                row = db.execute("""
                    SELECT 1 FROM headings h JOIN timeline t ON t.url=h.url AND t.sha=h.sha
                    JOIN pages p ON p.sha=t.sha JOIN documents d ON d.sha=p.sha
                    WHERE h.url=? AND h.sha=? AND h.series=? AND h.year=?
                    AND h.issue=? AND h.printed=h.issue AND t.status='in-range'
                    AND p.page=? AND p.page<=d.pages LIMIT 1
                """, (url.partition("#")[0], digest, int(series), int(year), int(number), int(page or 1))).fetchone()
                if row is None:
                    problems.append(f"{record['id']}: no matching printed issue, series and page")
                else:
                    anchors += 1
                continue
            # An apiLAW publication can also be archived by its exact Gazette
            # issue. Match the printed header as well as the hash in that case.
            row = db.execute("""
                SELECT 1 FROM timeline t JOIN pages p USING(sha)
                JOIN documents d USING(sha)
                WHERE t.sha=? AND t.status='in-range' AND p.page=? AND p.page<=d.pages
                AND (t.url=? OR EXISTS (
                    SELECT 1 FROM headings h WHERE h.sha=t.sha AND h.url=t.url
                    AND h.series=1 AND h.kind='law' AND h.year=? AND h.number=?
                    AND h.printed=h.issue AND h.url='https://api.et.gr/apiFEK/1/'||h.year||'/'||h.issue||'/pdf'
                )) LIMIT 1
            """, (digest, int(page or 1), url.partition("#")[0], int(year), int(number))).fetchone()
            if row is None:
                problems.append(f"{record['id']}: no matching in-range official publication and page")
            else:
                anchors += 1
    if not verified:
        problems.append("No official publications to verify")
    print(f"Matched {anchors} publication references. Verified {sum(verified.values())} distinct archive PDFs.")
    return problems


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    evidence = parser.add_mutually_exclusive_group()
    evidence.add_argument("--archive", type=Path, help="Local LawsGR directory, opened read-only")
    evidence.add_argument("--evidence-dir", type=Path, help="Local PDFs named fek-NUMBER.pdf, fek-2-YEAR-ISSUE.pdf or CELEX-DOC_N.pdf")
    args = parser.parse_args()
    sources = json.loads((ROOT / "data" / "sources" / "sources.json").read_text(encoding="utf-8"))
    today = date.today()
    overdue = []
    errors = []

    checked = {}
    for s in sources:
        digest = s.get("content_hash") or ""
        eu = s["url"].startswith(EU_ROOT) or "celex" in s
        if eu or digest.startswith("sha256:"):
            match = eu_document(s) if eu else GREEK_PUBLICATION.fullmatch(s["url"])
            if not match or not re.fullmatch(r"sha256:[a-f0-9]{64}", digest):
                errors.append(f"{s['id']}: invalid publication reference or digest")
            elif eu and not matching_titles(s):
                errors.append(f"{s['id']}: CELEX does not match the act in both titles")
            elif args.evidence_dir:
                if eu:
                    name = f"{s['celex']}-DOC_{match[1]}.pdf"
                elif match[1] == "FEK/2":
                    name = f"fek-2-{match[2]}-{match[3]}.pdf"
                else:
                    name = f"fek-{match[3]}.pdf"
                pdf = args.evidence_dir / name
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
                    errors.append(f"{s['id']}: official PDF changed")
        if not s["url"].startswith("https://"):
            errors.append(f"{s['id']}: non-HTTPS URL {s['url']}")
        if not s.get("legal_reference"):
            errors.append(f"{s['id']}: missing legal_reference")
        nr = s.get("next_review")
        if nr:
            nr_date = date.fromisoformat(nr)
            if nr_date <= today:
                overdue.append(f"{s['id']} (due {nr})")

    if args.archive:
        try:
            errors.extend(check_archive(args.archive, sources))
        except sqlite3.Error:
            errors.append("Cannot verify the local archive. Check the directory and database schema.")
    print(f"Checked {len(sources)} source records offline.")
    if args.evidence_dir:
        print(f"Read {len(checked)} distinct official PDFs for digest comparison.")
    if overdue:
        print(f"Overdue for human legal review ({len(overdue)}): {', '.join(overdue)}")
    if errors:
        for e in errors:
            print(f"ERROR: {e}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
