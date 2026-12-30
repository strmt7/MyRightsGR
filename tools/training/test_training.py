"""Fast checks. No optional ML packages, network, model or private archive."""
import dataclasses
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import corpus
import train


class CorpusTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.train, cls.probe, cls.manifest = corpus.prepare()

    def test_exact_published_reference_set_and_originals(self):
        refs = corpus.selection()
        citations = {(r.source, r.sha, lang) for group in refs.values() for r in group
                     for lang in ("el", "en")}
        documented = [s for s in self.train if s.source]
        self.assertEqual(len(documented), len(citations))
        self.assertEqual({(s.source, s.digest, s.language) for s in documented}, citations)
        self.assertIsNone(self.manifest["index"])
        self.assertGreaterEqual(len(self.probe), 18)
        self.assertTrue(any(len(s.turns) >= 4 for s in self.probe))
        self.assertTrue(any(s.task == "evidence" for s in self.probe))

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
    def test_completion_and_stop_only(self):
        class Tokenizer:
            def apply_chat_template(self, messages, *, tokenize, enable_thinking, add_generation_prompt):
                if enable_thinking or not tokenize:
                    raise RuntimeError("Unexpected chat flags")
                return {"input_ids": [2, 9, 8] + ([] if add_generation_prompt else [19, 20, 106, 107])}

        s = corpus.Sample("turn", "dialogue", "en", "Instruction.", ("User", "Reply", "Follow-up", "Target"))
        self.assertEqual(train.encode(s, Tokenizer()), ([2, 9, 8], [2, 9, 8, 19, 20], [19, 20, 106]))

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
