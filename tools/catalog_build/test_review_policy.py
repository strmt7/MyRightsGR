"""Independent, entirely fictitious release inputs. Never mark live records as reviewed."""
from contextlib import redirect_stdout, redirect_stderr
from copy import deepcopy
from datetime import datetime, timezone
from io import StringIO
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

import build_catalog as builder
from review_policy import LANGUAGES, athens_day, release_input, review_digest
from verify_signature import verify


def fixture():
    item = dict(review_status="reviewed", next_review="2027-01-03")
    source = dict(item, id="s", title_el="Πηγή", title_en="Source", url="https://example.org/act",
                  legal_reference="Δοκιμή", legal_reference_en="Example", reuse_status="public_domain_statute_reference")
    agency = dict(id="a", official_domain="example.org", official_url="https://example.org/form")
    letter = dict(id="t", title_el="Μήνυμα", title_en="Letter", body_el="Γεια σας.\n{{summary}}",
                  body_en="Hello.\n{{summary}}", review_status="reviewed", source_ids=["s"])
    rule = dict(source_ids=["s"], is_verified=False, unit="calendar_days", amount=None,
                note_el="Ελέγξτε την ημερομηνία.", note_en="Check the date.")
    case = dict(item, id="p", authority_id="a", source_ids=["s"], reading_source_id="s", template_id="t",
                next_step_el="Διαβάστε τη φόρμα.", next_step_en="Read the form.", deadline_rule=rule,
                warnings_en=["Keep a copy."], evidence_checklist_el=["Αντίγραφο"], evidence_checklist_en=["Copy"],
                channel={"official_url": "https://example.org/submit", "channel_type": "web_handoff"})
    return dict(schema_version="1.0.0", status="draft", catalog_version="2026.12.29.1",
                created_at="2026-12-29T00:00:00Z", expires_at="2027-03-29T00:00:00Z",
                procedures=[case], authorities=[agency], templates=[letter], sources=[source], edges=[])


class ReviewInputTest(unittest.TestCase):
    def setUp(self):
        self.cat = fixture()
        self.now = datetime(2026, 12, 30, 12, tzinfo=timezone.utc)
        self.packs = {code: {k: code + " " + k for k in ("Source", "Example", "Letter", "Hello.",
                      "Check the date.", "Keep a copy.", "Read the form.", "Copy")} for code in LANGUAGES}
        self.record = dict(catalog_version=self.cat["catalog_version"], status="reviewed",
                           review_sha256=review_digest(self.cat, self.packs))

    def submit(self, catalog=None, packs=None, record=None):
        data = self.cat if catalog is None else catalog
        digest = review_digest(data, self.packs if packs is None else packs)
        return release_input(data, self.record if record is None else record, digest, self.now.date(), self.now)

    def test_article_notes_need_pinned_sources_pages_and_reviewed_translations(self):
        source = self.cat["sources"][0]
        note = dict(article="12Α", page=2, text_el="Δοκιμή.", text_en="Sample provision.", guide_ids=["p"])
        source["provisions"] = [note]
        self.assertTrue(builder.validate_catalog(self.cat))
        source["content_hash"] = "sha256:" + "0" * 64
        self.assertEqual([], builder.validate_catalog(self.cat))
        with self.assertRaises(ValueError):
            review_digest(self.cat, self.packs)
        for language, pack in self.packs.items():
            pack[note["text_en"]] = language + " example."
        before = review_digest(self.cat, self.packs)
        self.packs["tr"][note["text_en"]] = "Changed."
        self.assertNotEqual(before, review_digest(self.cat, self.packs))
        for bad in ([note, note], [dict(note, guide_ids=[])], [dict(note, guide_ids=["p", "p"])],
                    [dict(note, guide_ids=["p", "other"])], [dict(note, guide_ids="p")],
                    [dict(note, guide_ids=[None])], [dict(note, read_with=[{}])],
                    [dict(note, introduced_by=None)], [dict(note, introduced_by="missing")],
                    [{k: v for k, v in note.items() if k != "guide_ids"}], [dict(note, page=True)], [dict(note, page=0)], [dict(note, text_el=" ")],
                    [dict(note, article="12-14")], [dict(note, url="https://example.org")],
                    [dict(note, read_with=["s"])], [dict(note, read_with=["other"])]):
            source["provisions"] = bad
            self.assertTrue(builder.validate_catalog(self.cat))

    def test_article_link_requires_the_cited_edition_current_guide_and_distinct_page(self):
        p = self.cat["procedures"][0]
        note = dict(article="18", page=9, text_el="Ελέγξτε την επιστροφή.", text_en="Look up refunds.",
                    guide_ids=[p["id"]])
        self.cat["sources"].append(dict(self.cat["sources"][0], id="law", url="https://example.org/law",
                                        content_hash="sha256:" + "1" * 64, provisions=[note, dict(note, article="19")]))
        p["source_ids"].append("law")
        linked = dict(text_el="Επιλέξτε διαδρομή.", text_en="Choose a route.", source_ids=["law"],
                      link_id="law", link_article="18")
        p["walkthrough"] = dict(alternatives=False, items=[
            dict(text_el="Διαβάστε τη φόρμα.", text_en="Read the form.", source_ids=["s"], link_id="s"),
            linked,
        ])
        self.assertEqual([], builder.validate_catalog(self.cat))
        for change in (dict(link_id="s", source_ids=["s"]), dict(link_article="21"),
                       dict(link_article="018"), dict(page=9), dict(link_article="")):
            trial = deepcopy(self.cat)
            trial["procedures"][0]["walkthrough"]["items"][1].update(change)
            self.assertTrue(builder.validate_catalog(trial), change)
        trial = deepcopy(self.cat)
        del trial["procedures"][0]["walkthrough"]["items"][1]["link_id"]
        self.assertTrue(builder.validate_catalog(trial))
        other = deepcopy(p)
        other["id"] = "other"
        del other["walkthrough"]
        self.cat["procedures"].append(other)
        note["guide_ids"] = ["other"]
        self.assertTrue(any("matching article" in e for e in builder.validate_catalog(self.cat)))
        note["guide_ids"] = [p["id"]]
        p["walkthrough"]["items"].append(dict(linked, link_article="19", text_el="Δείτε και την άφιξη.",
                                              text_en="Check arrival as well."))
        self.assertTrue(any("repeats the same article page" in e for e in builder.validate_catalog(self.cat)))

    def test_external_service_requires_the_same_link_in_guide_and_authority(self):
        p = self.cat["procedures"][0]
        address = "https://portal.example.net/apply"
        p["channel"]["official_url"] = address
        self.assertTrue(builder.validate_catalog(self.cat))
        self.cat["authorities"][0]["service_urls"] = [address]
        self.assertTrue(builder.validate_catalog(self.cat))
        p["walkthrough"] = dict(alternatives=False, items=[
            dict(text_el="Διαβάστε τη φόρμα.", text_en="Read the form.", source_ids=["s"], link_id="s"),
            dict(text_el="Κρατήστε αντίγραφο.", text_en="Keep a copy.", source_ids=["s"])
        ])
        self.assertTrue(builder.validate_catalog(self.cat))
        self.cat["sources"][0]["url"] = address
        self.assertEqual([], builder.validate_catalog(self.cat))
        for url in (address + "/again", "https://portal.example.net/", "https://example.org.invalid/"):
            p["channel"]["official_url"] = url
            self.assertTrue(builder.validate_catalog(self.cat))

    def test_walkthrough_binds_each_translation_and_destination(self):
        step = dict(source_ids=["s"], text_el="Ελέγξτε την πράξη.", text_en="Check the decision.", link_id="s")
        walk = dict(alternatives=False, items=[step, dict(source_ids=["s"], text_el="Κρατήστε αντίγραφο.",
                                                         text_en="Keep a copy.")])
        self.cat["procedures"][0]["walkthrough"] = walk
        self.assertEqual([], builder.validate_catalog(self.cat))
        with self.assertRaises(ValueError):
            review_digest(self.cat, self.packs)
        for code, pack in self.packs.items():
            pack[step["text_en"]] = code + " text"
        before = review_digest(self.cat, self.packs)
        self.packs["tr"][step["text_en"]] += " change"
        self.assertNotEqual(before, review_digest(self.cat, self.packs))
        for change in (dict(source_ids=[]), dict(source_ids=["x"]), dict(link_id="x"),
                       dict(text_en="Keep a copy."), dict(text_el="  "), dict(text_en="Unsafe https://example.org"),
                       dict(text_el="Αλλαγή\nγραμμής"), dict(url="https://example.org")):
            candidate = deepcopy(self.cat)
            candidate["procedures"][0]["walkthrough"]["items"][0].update(change)
            self.assertTrue(builder.validate_catalog(candidate), change)
        walk["items"][1]["link_id"] = "s"
        self.assertTrue(builder.validate_catalog(self.cat))

    def test_explanation_must_contradict_its_own_rule_and_bind_all_translations(self):
        p = self.cat["procedures"][0]
        p["predicates"] = [dict(fact_key=key, op="equals", value=value, critical=True)
                           for key, value in (("sector", "parcel"), ("prior", True), ("timely", True))]
        note = dict(fact_key="timely", answer="false", requires=["prior"], source_ids=["s"],
                    headline_el="Προθεσμία", headline_en="Time limit",
                    reason_el="Έληξε.", reason_en="It expired.",
                    next_el="Ελέγξτε την ημερομηνία.", next_en="Check the date.")
        p["explanations"] = [note]
        self.assertEqual([], builder.validate_catalog(self.cat))
        with self.assertRaises(ValueError):
            review_digest(self.cat, self.packs)
        for code, pack in self.packs.items():
            for field in ("headline_en", "reason_en"):
                pack[note[field]] = code + " " + field
        digest = review_digest(self.cat, self.packs)
        for field in ("headline_en", "reason_en", "next_en"):
            modified = deepcopy(self.packs)
            modified["bg"][note[field]] += " change"
            self.assertNotEqual(digest, review_digest(self.cat, modified))
        for change in (
            dict(fact_key="sector"), dict(answer="true"), dict(answer=""), dict(fact_key="missing"),
            dict(requires=["other"]), dict(requires=["timely"]), dict(requires=["prior", "prior"]),
            dict(source_ids=[]), dict(source_ids=["other"]), dict(reason_el=" "), dict(headline_el="Έληξε."),
            dict(headline_en="x" * 161), dict(next_en="It expired."), dict(next_el="https://example.org"),
        ):
            candidate = deepcopy(self.cat)
            candidate["procedures"][0]["explanations"][0].update(change)
            self.assertTrue(builder.validate_catalog(candidate), change)
        p["explanations"].append(deepcopy(note))
        self.assertTrue(builder.validate_catalog(self.cat))
        p["explanations"].pop()
        p["predicates"][1]["critical"] = False
        self.assertTrue(builder.validate_catalog(self.cat))
        p["predicates"][1]["critical"] = True
        p["predicates"][2].update(op="in", value=["fast", "slower"])
        self.assertEqual([], builder.validate_catalog(self.cat))
        note["answer"] = "fast"
        self.assertTrue(builder.validate_catalog(self.cat))

    def test_follow_up_questions_are_reachable_and_cannot_decide_the_route(self):
        p = self.cat["procedures"][0]
        p["predicates"] = [dict(fact_key=key, op="equals", value=value, critical=True)
                           for key, value in (("sector", "parcel"), ("prior", True), ("service", "express"))]
        first = dict(fact_key="receipt", answer="yes", requires=["prior"], given={"service": "express"},
                     source_ids=["s"], headline_el="Απόδειξη", headline_en="Receipt",
                     reason_el="Έχετε απόδειξη.", reason_en="You have the receipt.",
                     next_el="Ελέγξτε την ημερομηνία.", next_en="Check the date.")
        second = dict(first, fact_key="legible", answer="false", given={"service": "express", "receipt": "yes"})
        p["advice"] = [first, second]
        self.assertEqual([], builder.validate_catalog(self.cat))
        with self.assertRaises(ValueError):
            review_digest(self.cat, self.packs)
        for code, pack in self.packs.items():
            for field in ("headline_en", "reason_en", "next_en"):
                pack[first[field]] = code + " " + field
        digest = review_digest(self.cat, self.packs)
        for code in LANGUAGES:
            modified = deepcopy(self.packs)
            modified[code][first["reason_en"]] += "!"
            self.assertNotEqual(digest, review_digest(self.cat, modified))
        for change in (
            dict(given={}), dict(given={"receipt": "yes"}), dict(requires=[]),
            dict(given={"service": "express", "receipt": "missing"}),
            dict(given={"service": "other"}), dict(given={"legible": "false"}),
            dict(given={"sector": "parcel"}), dict(given={"prior": "true"}),
            dict(fact_key="prior"), dict(fact_key="region"), dict(fact_key="event_date"),
            dict(fact_key="receipt", given={"service": "express"}, requires=[]),
            dict(source_ids=["other"]),
        ):
            candidate = deepcopy(self.cat)
            candidate["procedures"][0]["advice"][1].update(change)
            self.assertTrue(builder.validate_catalog(candidate), change)
        p["advice"].reverse()
        self.assertTrue(builder.validate_catalog(self.cat))
        p["advice"] = [first, deepcopy(first)]
        self.assertTrue(builder.validate_catalog(self.cat))
        p["advice"] = [first, second]
        other = dict(p, id="other", advice=[], predicates=[
            dict(fact_key="sector", op="equals", value="parcel", critical=True),
            dict(fact_key="legible", op="equals", value=True, critical=True)
        ])
        self.cat["procedures"].append(other)
        self.assertTrue(any("routing fact" in error for error in builder.validate_catalog(self.cat)))

    def test_summary_limit_is_exclusive_to_the_linked_form(self):
        p = self.cat["procedures"][0]
        self.cat["sources"][0]["url"] = p["channel"]["official_url"]
        p["walkthrough"] = dict(alternatives=False, items=[
            dict(source_ids=["s"], text_el="Ελέγξτε την πράξη.", text_en="Check the decision.", link_id="s"),
            dict(source_ids=["s"], text_el="Κρατήστε αντίγραφο.", text_en="Keep a copy.")])
        p["channel"]["summary_limit"] = 1500
        self.assertEqual([], builder.validate_catalog(self.cat))
        for change in (dict(summary_limit=-1), dict(summary_limit=True), dict(summary_limit="3"),
                       dict(summary_limit=100001), dict(channel_type="email_handoff"),
                       dict(official_url="https://example.org/other")):
            candidate = deepcopy(self.cat)
            candidate["procedures"][0]["channel"].update(change)
            self.assertTrue(builder.validate_catalog(candidate), change)
        del p["walkthrough"]
        self.assertTrue(builder.validate_catalog(self.cat))

    def test_digest_binds_channels_graph_legal_fields_and_translations(self):
        candidate = self.submit()
        self.assertEqual(self.cat["status"], "draft")
        self.assertEqual(candidate, self.cat | {"status": "reviewed"})
        self.assertEqual(review_digest(candidate, self.packs), self.record["review_sha256"])
        for edit in [
            lambda c: c["authorities"][0].update(official_url="https://example.org/other"),
            lambda c: c["procedures"][0]["channel"].update(official_url="https://example.org/other"),
            lambda c: c["procedures"][0]["deadline_rule"].update(amount=5),
            lambda c: c["templates"][0].update(body_el="Αλλαγή"),
            lambda c: c["edges"].append({"relation": "alternative_to"}),
        ]:
            changed = deepcopy(self.cat)
            edit(changed)
            with self.assertRaises(ValueError):
                self.submit(catalog=changed)
        for key in ("Check the date.", "Keep a copy.", "Hello.", "Read the form."):
            for code in LANGUAGES:
                packs = deepcopy(self.packs)
                packs[code][key] = "changed"
                with self.assertRaises(ValueError):
                    self.submit(packs=packs)
                del packs[code][key]
                with self.assertRaises(ValueError):
                    self.submit(packs=packs)
        self.packs["bg"]["Unrelated button"] = "Example"
        self.assertEqual(self.submit(), candidate)

    def test_no_implicit_approval_or_extra_fields(self):
        for record in [{}, self.record | {"person": "unexpected"}, self.record | {"status": "draft"},
                       self.record | {"catalog_version": "2026.12.28.1"}, self.record | {"review_sha256": None}]:
            with self.assertRaises(ValueError):
                self.submit(record=record)
        for section in ("sources", "procedures", "templates"):
            c = deepcopy(self.cat)
            del c[section][0]["review_status"]
            with self.assertRaisesRegex(ValueError, "lack review"):
                self.submit(c, record=self.record | {"review_sha256": review_digest(c, self.packs)})
        with self.assertRaises(ValueError):
            self.submit(packs={})

    def test_review_uses_the_civil_day_in_athens(self):
        for instant, expected in (("2026-12-30T22:00:00Z", "2026-12-31"),
                                  ("2026-06-30T20:59:59Z", "2026-06-30"),
                                  ("2026-06-30T21:00:00Z", "2026-07-01")):
            self.assertEqual(athens_day(datetime.fromisoformat(instant)).isoformat(), expected)

    def test_temporal_limits_are_exclusive(self):
        for now in ("2026-12-28T23:59:59Z", "2027-01-03T00:00:00Z", self.cat["expires_at"]):
            self.now = datetime.fromisoformat(now)
            with self.assertRaises(ValueError):
                self.submit()

    def test_signed_build_verify_and_reject_mismatch(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            out = root / "staging"
            assets = root / "assets"
            languages = assets / "languages"
            languages.mkdir(parents=True)
            revision = root / "catalog_revision.json"
            revision.write_text(json.dumps(self.record))
            for lang, pack in self.packs.items():
                (languages / f"{lang}.json").write_text(json.dumps(pack))
            key = Ed25519PrivateKey.generate()
            private, public = root / "temporary", root / "public"
            private.write_bytes(key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                                                  serialization.NoEncryption()))
            public.write_bytes(key.public_key().public_bytes(serialization.Encoding.PEM,
                                                             serialization.PublicFormat.SubjectPublicKeyInfo))

            def run(*options):
                args = ["build_catalog.py", "--out-dir", str(out), *options]
                with patch("sys.argv", args), patch.object(builder, "DATA_DIR", root), \
                        patch.object(builder, "ANDROID_ASSETS", assets), \
                        patch.object(builder, "assemble_catalog", return_value=self.cat), \
                        patch.object(builder, "datetime") as clock, patch.object(builder, "athens_day", return_value=self.now.date()), \
                        redirect_stdout(StringIO()), redirect_stderr(StringIO()):
                    clock.now.return_value = self.now
                    return builder.main()

            with self.assertRaises(SystemExit):
                run()
            self.assertFalse(out.exists())
            self.assertEqual(run("--sign-key", str(private), "--key-id", "fixture"), 0)
            private.unlink()
            file = out / "catalog.json"
            meta = out / "catalog_manifest.json"
            self.assertEqual(json.loads(file.read_bytes()), self.submit())
            self.assertEqual(run("--verify-only"), 1)  # No pin
            self.assertTrue(verify(file, meta, public, write_pin=True, require_pin=True))
            self.assertEqual(run("--verify-only"), 0)
            (languages / "sq.json").write_text(json.dumps(self.packs["sq"] | {"Keep a copy.": "changed"}))
            self.assertEqual(run("--verify-only"), 1)
            (languages / "sq.json").write_text(json.dumps(self.packs["sq"]))
            meta.write_text(json.dumps(json.loads(meta.read_bytes()) | {"key_id": "different"}))
            self.assertEqual(run("--verify-only"), 1)


if __name__ == "__main__":
    unittest.main()
