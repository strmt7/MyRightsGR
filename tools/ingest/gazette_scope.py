"""Limit private Gazette inputs to publications explicitly cited by app procedures.

The archive and the app have different scopes. This is a references check, not a
finding that a provision is current or that the catalog has legal approval.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import struct
import sys
from dataclasses import dataclass
from datetime import date
from pathlib import Path
from zipfile import BadZipFile, ZipFile

ROOT = Path(__file__).resolve().parents[2]
MAGIC = b"MRGFEK2\n"
HEADER = struct.Struct(">8sII")  # publication cutoff (YYYYMMDD) and number of selected laws
ENTRY = struct.Struct(">IIHHH")  # law number, date, issue, title page, PDF pages
FIRST_YEAR = 1975
MAX_NUMBER = 99_999
MAX_ENTRIES = 65_535
MAX_INDEX = HEADER.size + MAX_ENTRIES * ENTRY.size + 64
DIRECT = re.compile(r"https://api\.et\.gr/api(LAW|FEK)/1/([0-9]{4})/([1-9][0-9]{0,4})/pdf(?:#page=([1-9][0-9]{0,4}))?")
CITATION = re.compile(r"Ν\. ([1-9][0-9]{0,4})/([0-9]{4})(?![0-9])")


@dataclass(frozen=True)
class Reference:
    year: int
    sha: str
    issue: int | None
    page: int | None
    source: str
    procedures: tuple[str, ...]


def selection(root: Path = ROOT) -> dict[int, list[Reference]]:
    procedures = json.loads((root / "data/procedures/procedures.json").read_bytes())
    sources = json.loads((root / "data/sources/sources.json").read_bytes())
    used = {}
    for procedure in procedures:
        for key in procedure["source_ids"]:
            used.setdefault(key, set()).add(procedure["id"])
    found = {}
    for source in sources:
        name = source["id"]
        if name not in used:
            continue
        url = source["url"]
        direct = DIRECT.fullmatch(url)
        title = CITATION.match(source["title_el"])
        if not direct:
            if url.startswith(("https://api.et.gr/apiLAW/1/", "https://api.et.gr/apiFEK/1/")):
                raise ValueError(f"Unrecognized publication link for {name}")
            continue
        if not title:
            if direct[1] == "LAW":
                raise ValueError(f"Law number missing for {name}")
            # Other acts, e.g. presidential decrees, can also appear in series A.
            continue
        number, year = map(int, title.groups())
        fingerprint = source["content_hash"]
        if (not re.fullmatch("sha256:[0-9a-f]{64}", fingerprint) or year != int(direct[2])
                or (direct[1] == "LAW" and number != int(direct[3]))):
            raise ValueError(f"Publication mismatch for {name}")
        refs = found.setdefault(number, [])
        entry = Reference(year, fingerprint[7:], int(direct[3]) if direct[1] == "FEK" else None,
                          int(direct[4]) if direct[4] else None, name, tuple(sorted(used[name])))
        if refs and (refs[0].year != year or refs[0].sha != entry.sha):
            raise ValueError(f"Inconsistent original for law {number}")
        refs.append(entry)
    if not 1 <= len(found) <= MAX_ENTRIES:
        raise ValueError("Invalid publication selection")
    return dict(sorted(found.items()))


def publication(value: int) -> date:
    result = date(value // 10_000, value // 100 % 100, value % 100)
    if not FIRST_YEAR <= result.year <= 2099:
        raise ValueError("Unrecognized publication year")
    return result


def validate(data: bytes, references: dict[int, list[Reference]] | None = None) -> None:
    if (not HEADER.size + ENTRY.size + 64 <= len(data) <= MAX_INDEX
            or hashlib.sha256(data[:-32]).digest() != data[-32:]):
        raise ValueError("Incomplete or damaged Gazette index")
    magic, cutoff, count = HEADER.unpack_from(data)
    if magic != MAGIC or len(data) != HEADER.size + ENTRY.size * count + 64:
        raise ValueError("Unknown format or legacy whole-register index")
    end = publication(cutoff)
    refs = selection() if references is None else references
    if len(refs) != count:
        raise ValueError("Law count differs from the active catalog")
    sheets, locations = {}, set()
    proof = hashlib.sha256()
    rows = ENTRY.iter_unpack(data[HEADER.size:-64])
    for expected, (number, published, issue, page, pages) in zip(sorted(refs), rows, strict=True):
        when = publication(published)
        key = when.year, issue
        if (number != expected or when > end or not issue or not 1 <= page <= pages
                or sheets.setdefault(key, (when, pages)) != (when, pages)
                or (key, page) in locations):
            raise ValueError("Inconsistent or unrelated Gazette reference")
        locations.add((key, page))
        for ref in refs[number]:
            if (when.year != ref.year or (ref.issue is not None and issue != ref.issue)
                    or (ref.page is not None and not page <= ref.page <= pages)):
                raise ValueError(f"Publication or page mismatch for {ref.source}")
        proof.update(bytes.fromhex(refs[number][0].sha))
    if proof.digest() != data[-64:-32]:
        raise ValueError("Index and cited original fingerprints do not agree")


def verify_artifact(artifact: Path, expected: Path | None = None) -> None:
    """Check a standard APK or AAB. Play packs have their own delivery verifier."""
    suffix = artifact.suffix.lower()
    if suffix not in (".apk", ".aab") or (expected is not None and suffix != ".apk"):
        raise ValueError("Only a local preview APK may contain the private index")
    raw = None
    if expected is not None:
        with expected.open("rb") as stream:
            raw = stream.read(MAX_INDEX + 1)
        validate(raw)
    manifest = "AndroidManifest.xml" if suffix == ".apk" else "base/manifest/AndroidManifest.xml"
    found = False
    with ZipFile(artifact) as package:
        if package.namelist().count(manifest) != 1:
            raise ValueError("Expected one base manifest")
        for entry in package.infolist():
            name = entry.orig_filename
            normalized = name.replace("\\", "/").lower()
            if normalized.endswith(".mrg"):
                if (raw is None or found or name != "assets/gazette.mrg"
                        or entry.file_size != len(raw) or package.read(entry) != raw):
                    raise ValueError("Unexpected or mismatched private Gazette index")
                found = True
            elif not entry.is_dir() and ("assets/" in normalized or "res/raw" in normalized):
                with package.open(entry) as stream:
                    if stream.read(6) == b"MRGFEK":
                        raise ValueError("Unexpected Gazette data under another name")
    if raw is not None and not found:
        raise ValueError("Private Gazette fixture is missing from the preview APK")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    command = parser.add_mutually_exclusive_group()
    command.add_argument("--verify-stdin", action="store_true")
    command.add_argument("--verify-artifact", type=Path, metavar="APK_OR_AAB")
    parser.add_argument("--expect-index", type=Path, metavar="PRIVATE_INDEX")
    args = parser.parse_args()
    if args.expect_index and not args.verify_artifact:
        parser.error("--expect-index requires --verify-artifact")
    if args.verify_artifact:
        verify_artifact(args.verify_artifact, args.expect_index)
        print("Matched the selected private index" if args.expect_index else "No private Gazette index")
    elif args.verify_stdin:
        validate(sys.stdin.buffer.read(MAX_INDEX + 1))
    else:
        scope = selection()
        print(f"{len(scope)} distinct laws across {sum(map(len, scope.values()))} direct references")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError, BadZipFile, RuntimeError) as exc:
        sys.exit(f"Gazette selection failed ({type(exc).__name__})")
