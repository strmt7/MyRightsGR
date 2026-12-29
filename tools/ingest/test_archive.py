"""Offline fixtures. No official files or private paths enter CI."""
import hashlib
import sqlite3
import tempfile
import unittest
from contextlib import closing
from pathlib import Path

from check_sources import check_archive, matching_titles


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
        self.record = {"id": "fixture", "url": "https://api.et.gr/apiLAW/1/2020/1234/pdf#page=2",
                           "content_hash": "sha256:" + digest}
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

    def test_direct_gazette_matches_the_printed_series_year_issue_and_page(self):
        for series in (1, 2):
            issue = self.issue.replace("FEK/1/", f"FEK/{series}/")
            record = dict(self.record, url=issue + "#page=2")
            with closing(sqlite3.connect(self.db)) as db:
                db.execute("UPDATE timeline SET url=?,status='in-range'", (issue,))
                db.execute("UPDATE headings SET url=?,series=?,year=2020,issue=80,printed=80", (issue, series))
                db.commit()
                self.assertEqual([], check_archive(self.root, [record]))
                for change in ("printed=NULL", "printed=88", "issue=81", "year=2021", "series=3"):
                    db.execute("UPDATE headings SET " + change)
                    db.commit()
                    self.assertTrue(check_archive(self.root, [record]), change)
                    db.execute("UPDATE headings SET series=?,year=2020,issue=80,printed=80", (series,))
                db.commit()
                for url in (issue + "#page=3", issue.replace(f"/apiFEK/{series}/", "/apiLAW/2/"),
                            issue.replace(f"FEK/{series}", "FEK/3")):
                    self.assertTrue(check_archive(self.root, [dict(record, url=url)]))
                db.execute("UPDATE timeline SET status='unknown'")
                db.commit()
                self.assertTrue(check_archive(self.root, [record]))

    def test_eu_file_needs_the_same_celex_part_date_page_and_digest(self):
        base = "https://publications.europa.eu/resource/cellar/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.0001.01/DOC_1"
        fixture = dict(self.record, celex="32020R0999", url=base + "#page=2")
        with closing(sqlite3.connect(self.db)) as db:
            db.executescript("""
                CREATE TABLE eu_files(celex,publication,url);
                ALTER TABLE timeline ADD COLUMN source_date;
                ALTER TABLE timeline ADD COLUMN basis;
            """)
            db.execute("INSERT INTO eu_files VALUES(?,'2020-05-01',?)", (fixture["celex"], base))
            db.execute("UPDATE timeline SET url=?,source_date='2020-05-01',basis='official-journal'", (base,))
            db.commit()
        self.assertEqual([], check_archive(self.root, [fixture]))
        for change in ({"celex": "32020R0998"}, {"celex": ""}, {"url": base + "#page=3"},
                       {"url": base.replace("DOC_1", "DOC_2") + "#page=2"},
                       {"url": base + "?other#page=2"}, {"url": self.record["url"]}):
            self.assertTrue(check_archive(self.root, [dict(fixture, **change)]))
        with closing(sqlite3.connect(self.db)) as db:
            db.execute("UPDATE eu_files SET publication='2020-05-02'")
            db.commit()
        self.assertTrue(check_archive(self.root, [fixture]))

    def test_consolidation_date_and_status_cannot_be_borrowed_from_a_journal(self):
        base = "https://publications.europa.eu/resource/cellar/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.0001.01/DOC_2"
        edition = dict(self.record, celex="02020R0999-20210131", url=base + "#page=2")
        with closing(sqlite3.connect(self.db)) as db:
            db.executescript("""
                CREATE TABLE eu_files(celex,publication,url);
                ALTER TABLE timeline ADD COLUMN source_date;
                ALTER TABLE timeline ADD COLUMN basis;
            """)
            db.execute("INSERT INTO eu_files VALUES(?,'2021-01-31',?)", (edition["celex"], base))
            db.execute("UPDATE timeline SET url=?,source_date='2021-01-31',basis='official-journal'", (base,))
            db.commit()
            self.assertTrue(check_archive(self.root, [edition]))
            db.execute("UPDATE timeline SET basis='eu-consolidation'")
            db.commit()
            self.assertFalse(check_archive(self.root, [edition]))
            for invalid in ("02020R0999-20210130", "02020R0999-20210229", "32020R0999", "02020R0999"):
                db.execute("UPDATE eu_files SET celex=?", (invalid,))
                db.commit()
                self.assertTrue(check_archive(self.root, [dict(edition, celex=invalid)]))

    def test_consolidation_titles_distinguish_the_version_in_both_languages(self):
        entry = {"celex": "02011L0083-20260927",
                 "title_el": "Οδηγία 2011/83 · Ενοποιημένο κείμενο 27.09.2026",
                 "title_en": "Directive 2011/83 · Consolidated text 27.09.2026"}
        self.assertTrue(matching_titles(entry))
        self.assertFalse(matching_titles(dict(entry, title_el="Οδηγία 2011/83 · 27.09.2026")))
        self.assertFalse(matching_titles(dict(entry, celex="02011L0083-20220528")))

    def test_celex_has_to_match_both_displayed_acts(self):
        entry = {"celex": "31993L0013", "title_el": "Οδηγία 93/13", "title_en": "Directive 93/13"}
        self.assertTrue(matching_titles(entry))
        self.assertFalse(matching_titles(dict(entry, title_en="Regulation 93/13")))
        self.assertFalse(matching_titles(dict(entry, title_el="Οδηγία 93/130")))
        self.assertFalse(matching_titles(dict(entry, celex="31994L0013")))
        self.assertTrue(matching_titles({"celex": "32020R0017", "title_el": "Κανονισμός 17/2020",
                                             "title_en": "Regulation 17/2020"}))


if __name__ == "__main__":
    unittest.main()
