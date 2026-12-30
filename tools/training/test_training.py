"""Fast checks. No optional ML packages, network, model or private archive."""
import dataclasses
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import corpus
import epoch_review
import train


class CorpusTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.train, cls.probe, cls.manifest = corpus.prepare()

    def test_validation_is_balanced_and_disjoint(self):
        rows, stamp = corpus.validation_set(self.train, self.probe)
        self.assertEqual(stamp, corpus.fingerprint([dataclasses.asdict(s) for s in rows]))
        self.assertEqual(len(rows), 32)
        for group in epoch_review.CELLS:
            self.assertEqual(sum(f"{s.task}_{s.language}" == group for s in rows), 8)
        bad = dataclasses.replace(rows[0], turns=self.probe[-1].turns)
        with self.assertRaises(ValueError):
            corpus.validate_splits(self.train + self.probe, [bad])

    def test_stop_after_first_plateau_or_increase(self):
        scores = [{"macro": v} for v in (1.2, 1.1)]
        self.assertFalse(epoch_review.settled(scores[:1]))
        self.assertFalse(epoch_review.settled(scores))
        for last in (1.1, 1.3):
            self.assertTrue(epoch_review.settled(scores + [{"macro": last}]))
        for epoch_count in (1, 2, 3):
            order = list(train.epoch_order(17, epoch_count, seed=7))
            self.assertEqual(order, list(train.epoch_order(17, epoch_count, seed=7)))
            self.assertEqual(len(order), epoch_count * 17)
            for i in range(epoch_count):
                self.assertEqual(sorted(order[i * 17:(i + 1) * 17]), list(range(17)))
            if epoch_count > 1:
                self.assertNotEqual(order[:17], order[-17:])

    def test_validation_balances_tokens_within_each_group(self):
        rows, _ = corpus.validation_set(self.train, self.probe)
        first = [next(s for s in rows if s.task + "_" + s.language == c) for c in epoch_review.CELLS]
        short = dataclasses.replace(first[0], name="short")
        samples = [short, *first]
        prepared = {s.name: ([], [], [1, 2, 3]) for s in samples}
        prepared[short.name] = ([], [], [1])
        result = epoch_review.balanced_score(samples, prepared, [2, 0, 1, 1, 1])
        self.assertEqual(result["cells"]["dialogue_el"], 0.5)
        self.assertEqual(result["macro"], 0.875)
        for values in ([2], [0, 0, 0, 0, -1], [True] * 5, [float("inf")] * 5):
            with self.assertRaises(ValueError):
                epoch_review.balanced_score(samples, prepared, values)
        with self.assertRaises(ValueError):
            epoch_review.balanced_score(first[:-1], prepared, [1, 1, 1])

    def test_exact_published_reference_set_and_originals(self):
        refs = corpus.selection()
        citations = {(r.source, r.sha, lang) for group in refs.values() for r in group
                     for lang in ("el", "en")}
        documented = [s for s in self.train if s.task == "locator"]
        self.assertEqual(len(documented), len(citations))
        self.assertEqual({(s.source, s.digest, s.language) for s in documented}, citations)
        self.assertIsNone(self.manifest["index"])
        self.assertGreaterEqual(len(self.probe), 18)
        self.assertTrue(any(len(s.turns) >= 4 for s in self.probe))
        self.assertTrue(any(s.task == "evidence" for s in self.probe))

    def test_each_note_binds_to_both_languages_and_held_out_questions(self):
        rows = corpus.read("provisions.json")
        examples = [s for s in self.train if s.task == "passage"]
        self.assertEqual(self.manifest["provisions"], len(rows))
        self.assertEqual({s.name for s in examples}, {
            corpus.passage_id(row["source"], row["article"], lang)
            for row in rows for lang in ("el", "en")})
        self.assertEqual(len(examples), 2 * len(rows))
        self.assertTrue(all(len(s.evidence) == len(s.digest) == 64 for s in examples))
        probes = [s for s in self.probe if s.task == "passage"]
        self.assertGreaterEqual(len(probes), 8)
        for probe in probes:
            self.assertTrue(any(s.instruction == probe.instruction and s.evidence == probe.evidence
                                and s.source == probe.source and s.turns != probe.turns for s in examples))
        case = next(row for row in corpus.read("challenge.json") if "source" in row)
        for change in ({"article": "0"}, {"source": ""}, {"context": "unverified"}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                list(corpus.challenges([case | change], examples))

    def test_changed_article_inputs_are_not_silently_trained(self):
        rows = corpus.read("provisions.json")
        read = corpus.read
        for wrong in (rows[:-1], [rows[1]] + rows[1:], [rows[0]] + rows,
                      [rows[0] | {"article": "9999"}] + rows[1:],
                      [rows[0] | {"page": rows[0]["page"] + 1}] + rows[1:],
                      [rows[0] | {"en": ["When?", "99999 days"]}] + rows[1:]):
            with patch.object(corpus, "read", side_effect=lambda n: wrong if n == "provisions.json" else read(n)):
                with self.assertRaises(ValueError):
                    corpus.prepare()

    def test_a_later_addition_needs_a_matching_amending_act(self):
        import check_sources

        sources = json.loads((corpus.PROJECT / "data/sources/sources.json").read_bytes())
        records = {s["id"]: s for s in sources}
        source = records["src_eu_2011_83"]
        note = next(n for n in source["provisions"] if n["article"] == "11Α")
        change = note["introduced_by"]
        self.assertTrue(check_sources.valid_insertion(source, note, records))
        for key in ("src_law_5317_2026", "missing", None):
            self.assertFalse(check_sources.valid_insertion(source, note | {"introduced_by": key}, records))
        for code in ("32011L0083", "32027L0001", "32009L0001", ""):
            docs = records | {change: records[change] | {"celex": code}}
            self.assertFalse(check_sources.valid_insertion(source, note, docs))
        original = records["src_rights_2011"]
        conflict = records | {original["id"]: original | {"provisions": [note]}}
        self.assertFalse(check_sources.valid_insertion(source, note, conflict))

    def test_unrelated_or_unverified_companions_are_excluded(self):
        rows = [dict(source="main", article="1", page=2, en=["Why?", "Yes."], el=["Γιατί;", "Ναι."])]
        note = dict(article="1", page=2, read_with=["other"], guide_ids=["p"], text_en="A", text_el="Α")
        ref = dict(url="https://api.et.gr/apiFEK/1/2025/121/pdf#page=2", id="main",
                   reuse_status="public_domain_statute_reference", content_hash="sha256:" + "a" * 64,
                   title_el="Α", title_en="A")
        docs = {"main": ref | {"provisions": [note]}, "other": ref | {"id": "other"}}
        group = {"p": {"source_ids": ["main", "other"]}}
        samples = list(corpus.passages(rows, docs, group))
        self.assertEqual(len(samples), 2)
        docs["other"]["content_hash"] = "sha256:" + "b" * 64
        self.assertNotEqual(samples[0].evidence, next(corpus.passages(rows, docs, group)).evidence)
        with self.assertRaises(ValueError):
            list(corpus.passages(rows, docs, {"p": {"source_ids": ["main"]}, "q": {"source_ids": ["other"]}}))
        for guides in ([], ["unknown"], ["p", "unknown"], ["p", "p"], ["p", "unrelated"], "p", [None]):
            changed = {"main": ref | {"provisions": [dict(note, guide_ids=guides)]}}
            with self.subTest(guides=guides), self.assertRaises(ValueError):
                list(corpus.passages(rows, docs | changed, group | {"unrelated": {"source_ids": ["main"]}}))
        with patch("check_sources.check_archive", return_value=["bad digest"]), self.assertRaises(ValueError):
            list(corpus.passages(rows, docs, group, corpus.HERE))
        for bad in ({"content_hash": ""}, {"media_type": "text/html"}, {"reuse_status": "unknown"},
                    {"url": "https://example.invalid/unrelated.pdf"}):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                list(corpus.passages(rows, docs | {"other": docs["other"] | bad}, group))

    def test_reject_stale_and_unrelated_anchors(self):
        rows = corpus.read("reading.json")
        for field in ({"page": 0}, {"law": "0/2000"}, {"source": "not_in_the_guide"},
                      {"el": ["Τι ισχύει;", "Δεν υπάρχει παραπομπή."]}):
            altered = [rows[0] | field] + rows[1:]
            with self.subTest(field=field), patch.object(corpus, "read", return_value=altered):
                with self.assertRaises(ValueError):
                    corpus.prepare()
        for other in (rows[:-1], [rows[0]] + rows, [rows[1]] + rows[1:]):
            with patch.object(corpus, "read", return_value=other), self.assertRaises(ValueError):
                corpus.prepare()

    def test_reject_independent_input_bypassing_sources(self):
        with self.assertRaises(ValueError):
            list(corpus.conversation([{"lang": "el", "context": "unbound"}]))

    def test_deny_training_case_and_probe_overlap(self):
        sample = self.train[0]
        for turns in ((self.probe[0].turns[-2].upper() + "!", "Answer."),
                      (self.probe[0].turns[0], "Noted.", "Other question?", "No."),
                      ("<turn>", "x"), ("mail@example.invalid", "x"), ("123456789", "x")):
            with self.subTest(turns=turns), self.assertRaises(ValueError):
                corpus.validate_splits([dataclasses.replace(sample, turns=turns)], self.probe)

    def test_readback_detects_unseen_number_and_wrong_focus(self):
        probe = next(s for s in self.probe if s.name == "authority")
        self.assertTrue(corpus.screen(probe, probe.turns[-1])["matches"])
        for bad in ("Law 4368/2016.", "Article 60, Article 33, Law 4368/2016.",
                    "Article 60, Law 4368/2016. File in 999 days.", ""):
            with self.subTest(value=bad):
                self.assertFalse(corpus.screen(probe, bad)["matches"])


class TextOnlyTest(unittest.TestCase):
    def test_exact_evaluation_restart(self):
        sample = corpus.Sample("test", "dialogue", "en", "Instruction", ("Who?", "The store."), required=("store",))
        rows = [sample]
        prepared = {"test": ([], [], [1, 2])}
        record = dict(name="test", task="dialogue", lang="en", terminated=True, tokens=4, generate_ms=15.0,
                      nll=1.0, text="The store.", target_tokens=2, **corpus.screen(sample, "The store."))
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "after.json"
            def resume():
                return train.prior_measurements(path, "experiment", "weights", rows, prepared)
            doc = resume()
            doc["samples"].append(record)
            train.save_json(path, doc)
            self.assertEqual(resume(), doc)
            for change in ({"weights": "other"}, {"id": "other"}, {"samples": [record, record]}):
                train.save_json(path, doc | change)
                with self.assertRaises(ValueError):
                    resume()
            for change in ({"task": "passage"}, {"lang": "el"}, {"name": "other"}, {"nll": -1},
                           {"text": "No."}, {"target_tokens": 0}, {"tokens": 129}, {"terminated": "true"},
                           {"generate_ms": -1}, {"generate_ms": True}, {"terminated": False}):
                train.save_json(path, doc | {"samples": [record | change]})
                with self.assertRaises(ValueError):
                    resume()

    def test_completion_and_stop_only(self):
        class Tokenizer:
            def apply_chat_template(self, messages, *, tokenize, enable_thinking, add_generation_prompt):
                if enable_thinking or not tokenize:
                    raise RuntimeError("Unexpected chat flags")
                return {"input_ids": [2, 9, 8] + ([] if add_generation_prompt else [19, 20, 106, 107])}

        s = corpus.Sample("turn", "dialogue", "en", "Instruction.", ("User", "Reply", "Follow-up", "Target"))
        self.assertEqual(train.encode(s, Tokenizer()), ([2, 9, 8], [2, 9, 8, 19, 20], [19, 20, 106]))

    def test_update_windows_cover_one_epoch_once(self):
        for size in (1, 2, 15, 16, 17, 33, 100, 178, 257, 1024):
            groups = list(train.windows(size))
            self.assertEqual([i for a, b in groups for i in range(a, b)], list(range(size)))
            widths = [b - a for a, b in groups]
            self.assertGreater(min(widths), 0)
            self.assertLessEqual(max(widths) - min(widths), 1)
            self.assertLessEqual(max(widths), train.BATCH)
            rates = [train.rate_at(i, len(groups)) for i in range(1, len(groups) + 1)]
            self.assertGreater(min(rates), 0)
            self.assertEqual(max(rates), train.RATE)
            peak = rates.index(train.RATE)
            self.assertEqual(sorted(rates[:peak]), rates[:peak])
            self.assertEqual(sorted(rates[peak:], reverse=True), rates[peak:])
        with self.assertRaises(ValueError):
            list(train.windows(0))
        with self.assertRaises(ValueError):
            train.rate_at(0, 3)

    def test_base_input_binding(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            model = root / "example.dat"
            model.write_bytes(b"synthetic")
            with patch.object(train, "HASHES", {model.name: train.sha(model)}):
                train.verify_model(root)
                receipt = root / "PROVENANCE.json"
                receipt.write_bytes(b"{}")
                with self.assertRaises(ValueError):
                    train.verify_model(root)
                receipt.unlink()
                extra = root / "extra"
                extra.touch()
                with self.assertRaises(ValueError):
                    train.verify_model(root)
                extra.unlink()
                model.write_bytes(b"alteration")
                with self.assertRaises(ValueError):
                    train.verify_model(root)

    def test_resource_guard(self):
        for available, load, initial in ((22, 30, True), (8, 74, False), (10, 87, False)):
            with patch.object(train, "memory", return_value=(available, load)), patch.object(train, "progress"):
                with self.assertRaises(SystemExit) as exc:
                    train.check_load(initial=initial)
                self.assertEqual(exc.exception.code, 75)
        with patch.object(train, "memory", return_value=(29, 47)):
            train.check_load(initial=True)

    def test_artifacts_stay_out_of_project(self):
        for target in (corpus.PROJECT, corpus.PROJECT.parent, corpus.HERE / "model"):
            with self.assertRaises(ValueError):
                train.outside(target)


if __name__ == "__main__":
    unittest.main()
