"""Offline fixtures. No official files or private paths enter CI."""
import hashlib
import sqlite3
import tempfile
import unittest
import zlib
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

    def test_each_article_needs_a_recorded_page_in_the_pinned_pdf(self):
        source = dict(self.record, provisions=[{"article": "7", "page": 2}])
        self.assertEqual([], check_archive(self.root, [source]))
        for page in (True, 1, 0, 3):
            missing = dict(source, provisions=source["provisions"] + [{"article": "8", "page": page}])
            self.assertTrue(check_archive(self.root, [missing]))
        other = dict(source, url="https://example.org/book")
        self.assertTrue(check_archive(self.root, [self.record, other]))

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

    def test_court_material_keeps_its_language_date_medium_and_review_status(self):
        base = "https://publications.europa.eu/resource/cellar/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.0007.02/DOC_1"
        court = dict(self.record, celex="62012CJ0123", url=base + "#page=2",
                     decision_date="2014-06-02", retrieved_at="2026-12-27",
                     title_el="ΔΕΕ C-123/12 · Απόφαση", title_en="CJEU C-123/12 · Judgment")
        draft = b"<html>fixture</html>"
        sealed = hashlib.sha256(draft).hexdigest()
        text = dict(court, url=base[:-1] + "2", media_type="text/html", content_hash="sha256:" + sealed,
                    title_el="ΔΕΕ C-123/12 · Προσωρινό κείμενο", title_en="CJEU C-123/12 · Provisional text")
        self.assertTrue(matching_titles(court))
        self.assertTrue(matching_titles(text))
        self.assertFalse(matching_titles(dict(text, title_el=court["title_el"])))
        self.assertFalse(matching_titles(dict(court, celex="62013CJ0123")))
        with closing(sqlite3.connect(self.db)) as db:
            db.executescript("""
                CREATE TABLE eu_court_files(celex,language,decision_day,url,media,sha,review);
                CREATE TABLE eu_court_html(sha,bytes,deflated);
                ALTER TABLE timeline ADD COLUMN source_date;
            """)
            for url, mode, digest, mark in ((base, "pdf", self.file.stem, "unreviewed"),
                                              (text["url"], "html", sealed, "provisional")):
                db.execute("INSERT INTO eu_court_files VALUES(?,'ELL',?,?,?,?,?)",
                           (court["celex"], court["decision_date"], url, mode, digest, mark))
            db.execute("INSERT INTO eu_court_html VALUES(?,?,?)", (sealed, len(draft), zlib.compress(draft)))
            db.execute("UPDATE timeline SET url=?,source_date=?", (base, court["decision_date"]))
            db.commit()
            self.assertEqual([], check_archive(self.root, [court, text]))
            for v in (dict(court, decision_date="2014-06-03"), dict(court, retrieved_at="2011-01-01"),
                      dict(text, url=text["url"] + "#page=2"), dict(text, media_type="application/pdf"),
                      dict(court, url=base + "#page=1"), dict(court, decision_date=None)):
                self.assertTrue(check_archive(self.root, [v]))
            for change in (zlib.compress(draft)[:-1], zlib.compress(draft) + b"x",
                           zlib.compress(draft * 100), zlib.compress(b"z" * len(draft)), b""):
                db.execute("UPDATE eu_court_html SET deflated=?", (change,))
                db.commit()
                self.assertTrue(check_archive(self.root, [text]))
            for column, value in (("language", "DEU"), ("review", "translation-conflict")):
                db.execute("UPDATE eu_court_files SET language='ELL',review='unreviewed' WHERE media='pdf'")
                db.execute(f"UPDATE eu_court_files SET {column}=? WHERE media='pdf'", (value,))
                db.commit()
                self.assertTrue(check_archive(self.root, [court]))

    def test_commission_notice_is_not_an_act(self):
        record = {"celex": "52024XC05687", "title_el": "Ανακοίνωση C/2024/5687 · Πτήσεις",
                  "title_en": "Notice C/2024/5687 · Flights"}
        self.assertTrue(matching_titles(record))
        self.assertFalse(matching_titles(dict(record, title_en="Regulation 2024/5687")))
        self.assertFalse(matching_titles(dict(record, celex="52024XC05688")))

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
