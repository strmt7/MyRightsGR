"""Synthetic fixtures only. No private database or network is needed."""
import csv
import hashlib
import sqlite3
import tempfile
import unittest
from contextlib import closing
from datetime import date
from pathlib import Path
from unittest.mock import patch
from zipfile import ZIP_DEFLATED, BadZipFile, ZipFile

import export_gazette as gazette
from gazette_scope import Reference, validate, verify_artifact


class GazetteTest(unittest.TestCase):
    cutoff = date(2003, 12, 31)

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        home = Path(temp.name)
        self.root = home / "archive"
        self.output = home / "private" / "test.mrg"
        self.folder = self.root / "pdf"
        self.folder.mkdir(parents=True)
        self.csv = self.root / "VerifiedLaws.csv"
        self.db = self.root / "LawsGR.sqlite3"
        self.rows = []
        with closing(sqlite3.connect(self.db)) as db:
            db.executescript("""
                CREATE TABLE headings(series,year,issue,printed,kind,number,url,sha);
                CREATE TABLE timeline(url,sha,status,cutoff,source_date);
                CREATE TABLE documents(sha,size,pages);
                CREATE TABLE pages(sha,page);
                CREATE TABLE visual_acts(sha,kind,number,page);
            """)
            for number, day, issue, title in [(1, "2001-02-16", 4, 1),
                                               (2, "2001-02-16", 4, 2),
                                               (3, "2001-02-15", 5, 1)]:
                data = f"%PDF-example-{issue}".encode()
                digest = hashlib.sha256(data).hexdigest()
                url = f"https://api.et.gr/apiFEK/1/2001/{issue}/pdf"
                if title == 1:
                    (self.folder / f"{digest}.pdf").write_bytes(data)
                    db.execute("INSERT INTO documents VALUES (?,?,2)", (digest, len(data)))
                    db.execute("INSERT INTO headings VALUES (1,2001,?,?,'law',?,?,?)",
                               (issue, issue, number, url, digest))
                    db.execute("INSERT INTO timeline VALUES (?,?,'in-range',?,?)",
                               (url, digest, self.cutoff.isoformat(), day))
                else:
                    db.execute("INSERT INTO visual_acts VALUES (?,'law',?,?)", (digest, number, title))
                db.execute("INSERT INTO pages VALUES (?,?)", (digest, title))
                self.rows.append([number, 2001, issue, day, url, digest, len(data),
                                  2, "OK", "2004-01-01T10:00:00+00:00", title])
            db.commit()
        self.save(self.rows)
        self.refs = {row[0]: [Reference(row[1], row[5], row[2], row[-1], "src_test", ("proc_test",))]
                     for row in self.rows}
        for target in ("export_gazette.selection", "gazette_scope.selection"):
            selector = patch(target, return_value=self.refs)
            selector.start()
            self.addCleanup(selector.stop)

    def save(self, rows, columns=gazette.COLUMNS):
        with self.csv.open("w", encoding="utf-8-sig", newline="") as out:
            writer = csv.writer(out)
            writer.writerow(columns)
            writer.writerows(rows)

    def build(self):
        return gazette.build(self.root, self.cutoff)

    def package(self, *files, bundle=False):
        path = self.root / ("app.aab" if bundle else "app.apk")
        with ZipFile(path, "w", ZIP_DEFLATED) as z:
            z.writestr("base/manifest/AndroidManifest.xml" if bundle else "AndroidManifest.xml", b"fixture")
            z.writestr("base/assets/catalog.json" if bundle else "assets/catalog.json", b"{}")
            for name, data in files:
                z.writestr(name, data)
        return path

    def test_artifact_requires_the_selected_index_in_the_expected_build_only(self):
        gazette.export(self.root, self.output, self.cutoff)
        fixture = ("assets/gazette.mrg", self.build())
        apk = self.package(fixture)
        verify_artifact(apk, self.output)
        with self.assertRaises(ValueError):
            verify_artifact(apk)
        verify_artifact(self.package())
        with self.assertRaises(ValueError):
            verify_artifact(apk, self.output)
        verify_artifact(self.package(bundle=True))
        with self.assertRaises(ValueError):
            verify_artifact(self.package(("base/" + fixture[0], fixture[1]), bundle=True))
        with self.assertRaises(ValueError):
            verify_artifact(self.package(fixture, bundle=True), self.output)

    def test_artifact_rejects_replaced_invalid_duplicated_or_renamed_indexes(self):
        gazette.export(self.root, self.output, self.cutoff)
        raw = self.build()
        name = "assets/gazette.mrg"
        body = gazette.HEADER.pack(gazette.MAGIC, 20031230, 3) + raw[gazette.HEADER.size:-32]
        other = body + hashlib.sha256(body).digest()
        validate(other)
        self.assertNotEqual(other, raw)
        with self.assertRaises(ValueError):
            verify_artifact(self.package((name, other)), self.output)
        for alias in ("assets/second.MRG", "assets/../gazette.mrg", "res/raw/gazette",
                      "assets/laws.bin", "assets/subfolder/legacy.db"):
            with self.subTest(alias=alias), self.assertRaises(ValueError):
                verify_artifact(self.package((name, raw), (alias, raw)), self.output)
        with self.assertWarns(UserWarning):
            duplicate = self.package((name, raw), (name, raw))
        with self.assertRaises(ValueError):
            verify_artifact(duplicate, self.output)
        with self.assertRaises(ValueError):
            verify_artifact(self.package(("base/assets/cache", b"MRGFEK1\n"), bundle=True))
        self.output.write_bytes(raw[:-1])
        with self.assertRaises(ValueError):
            verify_artifact(self.package((name, raw[:-1])), self.output)

    def test_artifact_cannot_be_an_empty_or_unreadable_archive(self):
        path = self.root / "app.apk"
        with ZipFile(path, "w"):
            pass
        with self.assertRaises(ValueError):
            verify_artifact(path)
        path.write_bytes(b"fixture")
        with self.assertRaises(BadZipFile):
            verify_artifact(path)

    def test_numeric_only_snapshot_is_deterministic_with_shared_issue_and_reversed_dates(self):
        payload = self.build()
        self.assertEqual(len(payload), 16 + 42 + 64)
        self.assertEqual(gazette.HEADER.unpack_from(payload), (b"MRGFEK2\n", 20031231, 3))
        self.assertEqual(gazette.ENTRY.unpack_from(payload, 30), (2, 20010216, 4, 2, 2))
        self.assertEqual(hashlib.sha256(payload[:-32]).digest(), payload[-32:])
        pins = b"".join(bytes.fromhex(r[5]) for r in self.rows)
        self.assertEqual(hashlib.sha256(pins).digest(), payload[-64:-32])
        self.assertNotIn(b"https:", payload)
        self.assertNotIn(b"PDF", payload)
        gazette.export(self.root, self.output, self.cutoff)
        self.assertEqual(payload, self.output.read_bytes())
        for unsafe in (self.output, self.root / "another.mrg", gazette.ROOT / "private.mrg",
                       self.output.with_suffix(".pdf")):
            with self.subTest(path=unsafe.name), self.assertRaises(ValueError):
                gazette.export(self.root, unsafe, self.cutoff)

    def test_rejects_truncation_ambiguity_or_noncanonical_metadata(self):
        for rows in (self.rows[:-1], self.rows[1:], self.rows[::-1], self.rows + [self.rows[-1]]):
            self.save(rows)
            with self.assertRaises(ValueError):
                self.build()
        for column, bad in [
            (0, "02"), (1, 2002), (2, 0), (3, "2001-02-29"), (3, "2004-11-04"),
            (3, "2001-02-17"), (4, "https://example.invalid"), (5, "a" * 64), (6, -1), (7, 1),
            (8, "UNKNOWN"), (9, "2003-04-04"), (9, "1998-06-07T00:00:00+00:00"), (10, 3), (10, 1),
        ]:
            with self.subTest(column=column, bad=bad), self.assertRaises(ValueError):
                copy = [row.copy() for row in self.rows]
                copy[1][column] = bad
                self.save(copy)
                self.build()

    def test_export_is_sparse_and_fails_closed_on_scope_drift(self):
        del self.refs[2]
        data = self.build()
        self.assertEqual([1, 3], [r[0] for r in gazette.ENTRY.iter_unpack(data[16:-64])])
        validate(data)
        for change in (0, 2, 3, 4):
            altered = bytearray(data[:-32])
            altered[19] = change
            with self.assertRaises(ValueError):
                validate(bytes(altered) + hashlib.sha256(altered).digest())
        self.refs[2] = self.refs[3]
        with self.assertRaises(ValueError):
            validate(data)
        with self.assertRaises(ValueError):
            self.build()

    def test_two_titles_on_one_page_require_distinct_observed_positions(self):
        # The private register covers more laws than the device. Selecting
        # one of two titles must not smuggle the other into the index.
        del self.refs[1]
        self.refs[2] = [Reference(2001, self.rows[1][5], 4, 1, "src_test", ("proc_test",))]
        columns = gazette.COLUMNS + ("Σειρά τίτλου",)
        rows = [r + [1] for r in self.rows]
        rows[1][-2] = 1
        with closing(sqlite3.connect(self.db)) as db:
            db.execute("ALTER TABLE visual_acts ADD COLUMN title_slot INTEGER")
            db.execute("UPDATE visual_acts SET page=1, title_slot=2")
            db.commit()
        for bad in (0, 1, 3, 256, "02"):
            rows[1][-1] = bad
            self.save(rows, columns)
            with self.subTest(slot=bad), self.assertRaises(ValueError):
                self.build()
        rows[1][-1] = 2
        self.save(rows, columns)
        raw = self.build()
        self.assertEqual([(2, 1), (3, 1)], [(r[0], r[3]) for r in gazette.ENTRY.iter_unpack(raw[16:-64])])
        del self.refs[2]
        with closing(sqlite3.connect(self.db)) as db:
            db.execute("UPDATE visual_acts SET title_slot=1")
            db.commit()
        with self.assertRaises(ValueError):
            self.build()

    def test_uncited_original_is_not_read_or_copied(self):
        del self.refs[3]
        (self.folder / f"{self.rows[2][5]}.pdf").unlink()
        validate(self.build())
        self.refs[1] = [Reference(2001, "b" * 64, 4, 1, "src_test", ("proc_test",))]
        with self.assertRaises(ValueError):
            self.build()

    def test_receipt_requires_title_and_timeline_evidence(self):
        for operation in [
            "UPDATE timeline SET status='unknown'",
            "UPDATE timeline SET cutoff='2006-12-01'",
            "UPDATE headings SET printed=0",
            "DELETE FROM visual_acts",
            "DELETE FROM pages WHERE page=2",
            "UPDATE documents SET pages=3",
            "INSERT INTO visual_acts SELECT * FROM visual_acts",
        ]:
            with self.subTest(operation=operation):
                with closing(sqlite3.connect(self.db)) as db:
                    backup = self.db.read_bytes()
                    db.execute(operation)
                    db.commit()
                with self.assertRaises(ValueError):
                    self.build()
                self.db.write_bytes(backup)

    def test_change_during_readback_and_replaced_pdf_do_not_produce_an_asset(self):
        original = gazette._compare

        def modify(*args):
            original(*args)
            with closing(sqlite3.connect(self.db)) as db:
                db.execute("DELETE FROM visual_acts")
                db.commit()

        with patch.object(gazette, "_compare", side_effect=modify), self.assertRaises(ValueError):
            gazette.export(self.root, self.output, self.cutoff)
        self.assertFalse(self.output.exists())

    def test_same_size_replacement_fails_before_publication(self):
        pdf = next(self.folder.glob("*.pdf"))
        pdf.write_bytes(pdf.read_bytes()[:-1] + b"X")
        with self.assertRaises(ValueError):
            gazette.export(self.root, self.output, self.cutoff)
        self.assertFalse(self.output.exists())


if __name__ == "__main__":
    unittest.main()
