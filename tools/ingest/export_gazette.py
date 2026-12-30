#!/usr/bin/env python3
"""Build a private, sparse reading index from checked, cited Gazette A publications.

No network, user documents, text extraction, new legal rules or approvals.
The private archive is read-only. Recheck originals once per distinct issue.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import io
import os
import re
import sqlite3
import tempfile
from contextlib import closing
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from gazette_scope import ENTRY, FIRST_YEAR, HEADER, MAGIC, MAX_NUMBER, ROOT, selection, validate

COLUMNS = (
    "Αριθμός", "Έτος", "ΦΕΚ Α΄", "Ημερομηνία", "Πρωτότυπο", "SHA-256",
    "Bytes", "Σελίδες", "Έλεγχος αρχείου", "Έναρξη UTC", "Σελίδα PDF",
)


def _positive(value: str, maximum: int) -> int:
    if not re.fullmatch(r"[1-9][0-9]{0,11}", value) or int(value) > maximum:
        raise ValueError("Invalid integer in Gazette receipt")
    return int(value)


def _records(raw: bytes, cutoff: date, first: int, last: int):
    reader = csv.reader(io.StringIO(raw.decode("utf-8-sig"), newline=""), strict=True)
    columns = tuple(next(reader, ()))
    if columns not in (COLUMNS, COLUMNS + ("Σειρά τίτλου",)):
        raise ValueError("Expected the checked register with a title page column")
    records, issues, identities, locations = [], {}, {}, {}
    for expected, fields in enumerate(reader, first):
        if len(fields) != len(columns) or expected > last or fields[0] != str(expected):
            raise ValueError(f"Missing, duplicate or unexpected law at {expected}")
        # A printed page can carry two actual law headings. A second
        # position must be explicit, backed by an observation of that title.
        slot = _positive(fields.pop(), 255) if len(fields) > len(COLUMNS) else 1
        _, year, issue, day, url, digest, size, pages, ok, stamp, page = fields
        published = date.fromisoformat(day)
        checked = datetime.fromisoformat(stamp)
        number = _positive(issue, 65535)
        length = _positive(size, 2**40 - 1)
        total = _positive(pages, 65535)
        start = _positive(page, total)
        if (ok != "OK" or year != str(published.year) or day != published.isoformat()
                or not FIRST_YEAR <= published.year or published > cutoff
                or checked.utcoffset() != timedelta(0) or checked > datetime.now(timezone.utc)
                or checked.date() < published
                or url != f"https://api.et.gr/apiFEK/1/{year}/{number}/pdf"
                or not re.fullmatch("[a-f0-9]{64}", digest)):
            raise ValueError(f"Unverified or inconsistent receipt for law {expected}")
        identity = (day, digest, length, total)
        if (issues.setdefault(url, identity) != identity or identities.setdefault(digest, url) != url
                or slot in locations.setdefault((url, start), set())):
            raise ValueError(f"Conflicting Gazette or repeated title location for law {expected}")
        locations[url, start].add(slot)
        records.append((expected, published.year, number, day, url, digest, length, total, start, slot))
    if any(max(slots) != len(slots) for slots in locations.values()):
        raise ValueError("Missing law title on a shared page")
    if len(records) != last - first + 1:
        raise ValueError("Incomplete register")
    return records


def _compare(root: Path, cutoff: date, first: int, last: int, records) -> None:
    uri = (root / "LawsGR.sqlite3").resolve(strict=True).as_uri() + "?mode=ro"
    with closing(sqlite3.connect(uri, uri=True, timeout=10)) as db:
        db.execute("PRAGMA trusted_schema=OFF")
        db.execute("BEGIN")
        extra = ""
        if db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='visual_acts'").fetchone():
            slot = "a.title_slot" if any(r[1] == "title_slot" for r in db.execute(
                "PRAGMA table_info(visual_acts)")) else "1"
            extra = f"""
                UNION ALL SELECT a.number,h.year,h.issue,h.url,h.sha,a.page,{slot}
                FROM sheet h JOIN visual_acts a ON a.sha=h.sha
                WHERE a.kind='law' AND a.page>=1 AND (a.page>1 OR {slot}>1)"""
        # An issue can contain more than one law. Each additional title needs
        # its own independently observed record, even if a number is missing.
        rows = db.execute("""
            WITH sheet AS (
                SELECT year,issue,number,url,sha FROM headings
                WHERE series=1 AND kind='law' AND printed=issue AND number>0 AND year>=1975
            ), acts(n,y,i,url,sha,pg,pos) AS (
                SELECT number,year,issue,url,sha,1,1 FROM sheet""" + extra + """
            )
            SELECT a.n,a.y,a.i,t.source_date,a.url,a.sha,d.size,d.pages,a.pg,a.pos
            FROM acts a JOIN documents d USING(sha)
            JOIN timeline t ON t.url=a.url AND t.sha=a.sha
            JOIN pages p ON p.sha=a.sha AND p.page=a.pg
            WHERE t.status='in-range' AND t.cutoff=? AND t.source_date<=?
            AND a.n BETWEEN ? AND ? ORDER BY a.n
        """, (cutoff.isoformat(), cutoff.isoformat(), first, last)).fetchall()
        required = {row[0] for row in records}
        if [row for row in rows if row[0] in required] != records:
            raise ValueError("Gazette dates, title pages or original file records do not agree")


def _ymd(day: date) -> int:
    return day.year * 10000 + day.month * 100 + day.day


def build(root: Path, cutoff: date) -> bytes:
    if not FIRST_YEAR <= cutoff.year <= 2099:
        raise ValueError("Invalid cutoff")
    refs = selection()
    register = root / "VerifiedLaws.csv"
    with register.open("rb") as stream:
        raw = stream.read(MAX_NUMBER * 512 + 1024)
        if stream.read(1):
            raise ValueError("Oversized register")
    numbers = [row[0] for row in csv.reader(io.StringIO(raw.decode("utf-8-sig"), newline=""), strict=True)
               if row][1:]
    if not numbers:
        raise ValueError("Empty law register")
    first = _positive(numbers[0], MAX_NUMBER)
    last = _positive(numbers[-1], MAX_NUMBER)
    # Check the whole register for gaps and conflicts, then retain only the
    # directly cited originals. Never read or package unrelated PDF content.
    register_rows = _records(raw, cutoff, first, last)
    records = [row for row in register_rows if row[0] in refs]
    shared = {(row[5], row[8]) for row in register_rows if row[9] > 1}
    checked = [row for row in register_rows if row[0] in refs or (row[5], row[8]) in shared]
    if len(records) != len(refs):
        raise ValueError("Required laws missing from the checked register")
    _compare(root, cutoff, first, last, checked)
    body = bytearray(HEADER.pack(MAGIC, _ymd(cutoff), len(records)))
    binding = hashlib.sha256()
    verified = set()
    for law, year, issue, day, url, digest, size, pages, page, _ in records:
        if refs[law][0].sha != digest or refs[law][0].year != year:
            raise ValueError(f"Catalog and Gazette disagree for law {law}")
        if digest not in verified:
            path = root / "pdf" / f"{digest}.pdf"
            with path.open("rb") as stream:
                if os.fstat(stream.fileno()).st_size != size or stream.read(5) != b"%PDF-":
                    raise ValueError(f"Invalid original PDF for law {law}")
                stream.seek(0)
                if hashlib.file_digest(stream, "sha256").hexdigest() != digest:
                    raise ValueError(f"PDF bytes differ for law {law}")
            verified.add(digest)
        body += ENTRY.pack(law, _ymd(date.fromisoformat(day)), issue, page, pages)
        binding.update(bytes.fromhex(digest))
    # Do not keep a read transaction open during a large sequential read.
    _compare(root, cutoff, first, last, checked)
    body += binding.digest()
    body += hashlib.sha256(body).digest()
    payload = bytes(body)
    validate(payload)
    return payload


def export(root: Path, output: Path, cutoff: date) -> None:
    root = root.resolve(strict=True)
    target = output.resolve()
    if (target.suffix != ".mrg" or target.is_relative_to(ROOT) or target.is_relative_to(root)
            or target.exists() or output.is_symlink()):
        raise ValueError("Choose a new private .mrg file outside the repository and archive")
    payload = build(root, cutoff)
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=target.parent, delete=False) as handle:
        temp = Path(handle.name)
        try:
            handle.write(payload)
            handle.flush()
            os.fsync(handle.fileno())
            handle.close()
            # Publish the completed file only if no file appeared in the meantime.
            if os.name == "nt":
                temp.rename(target)
            else:
                os.link(temp, target)
        finally:
            handle.close()
            temp.unlink(missing_ok=True)
    print(f"Checked {HEADER.unpack_from(payload)[2]} cited laws. Index size {len(payload)} bytes.")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--cutoff", required=True, type=date.fromisoformat)
    args = parser.parse_args()
    try:
        export(args.archive, args.output, args.cutoff)
    except (csv.Error, OSError, sqlite3.Error, ValueError, OverflowError) as error:
        print(f"Gazette export failed ({type(error).__name__}). Check the date, scope, register and originals.")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
