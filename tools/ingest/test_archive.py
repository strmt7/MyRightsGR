"""Offline fixtures. No official files or private paths enter CI."""
import hashlib
import sqlite3
import tempfile
import unittest
from contextlib import closing
from pathlib import Path

from check_sources import check_archive


class ArchiveTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        data = b"%PDF-1.7 synthetic hash fixture"
        digest = hashlib.sha256(data).hexdigest()
        self.file = self.root / "pdf" / (digest + ".pdf")
        self.file.parent.mkdir()
        self.file.write_bytes(data)
        self.record = dict(id="fixture", url="https://api.et.gr/apiLAW/1/2020/1234/pdf#page=2",
                           content_hash="sha256:" + digest)
        self.issue = "https://api.et.gr/apiFEK/1/2020/80/pdf"
        self.db = self.root / "LawsGR.sqlite3"
        with closing(sqlite3.connect(self.db)) as db:
            db.executescript("""
                CREATE TABLE timeline(url,sha,status);
                CREATE TABLE pages(sha,page);
                CREATE TABLE documents(sha,pages);
                CREATE TABLE headings(url,sha,series,kind,year,number,printed,issue);
            """)
            db.execute("INSERT INTO documents VALUES(?,2)", (digest,))
            db.execute("INSERT INTO pages VALUES(?,2)", (digest,))
            db.execute("INSERT INTO timeline VALUES(?,?,'in-range')", (self.issue, digest))
            db.execute("INSERT INTO headings VALUES(?,?,1,'law',2020,1234,80,80)", (self.issue, digest))
            db.commit()

    def test_hash_page_and_law_must_agree(self):
        self.assertEqual([], check_archive(self.root, [self.record, dict(self.record, url=self.issue + "#page=2")]))
        for old, new in (("1234", "1235"), ("2020", "2021"), ("page=2", "page=3"), ("page=2", "page=0")):
            changed = dict(self.record, url=self.record["url"].replace(old, new))
            self.assertTrue(check_archive(self.root, [changed]))
        self.file.write_bytes(b"%PDF-1.7 changed")
        self.assertTrue(check_archive(self.root, [self.record]))
        self.file.unlink()
        self.assertTrue(check_archive(self.root, [self.record]))

    def test_unknown_date_or_mismatched_printed_issue_cannot_pass(self):
        for sql in ("UPDATE timeline SET status='unknown'", "UPDATE headings SET printed=81"):
            with closing(sqlite3.connect(self.db)) as db:
                db.execute("UPDATE timeline SET status='in-range'")
                db.execute(sql)
                db.commit()
            self.assertTrue(check_archive(self.root, [self.record]))


if __name__ == "__main__":
    unittest.main()
