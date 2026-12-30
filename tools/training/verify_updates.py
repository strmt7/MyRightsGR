"""Optional numerical and restart checks for the pinned, offline CPU environment."""
import json
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

import train


def setUpModule():
    global torch
    train.configure()
    import torch

    torch.set_num_threads(1)
    torch.set_num_interop_threads(1)


def fresh():
    model = torch.nn.Linear(2, 1, bias=False)
    with torch.no_grad():
        model.weight.copy_(torch.tensor([[0.08, -0.02]]))
    return model, dict(model.named_parameters()), torch.optim.AdamW(model.parameters(), lr=train.RATE)


def toy_loss(model, row):
    x, _, y = row
    return (model(torch.tensor(x)).flatten() - torch.tensor(y)).square().mean()


class NumericChecks(unittest.TestCase):
    short = ([[1.0, 0.0]], None, [0.1])
    long = ([[0.2, 0.3], [0.7, 0.4], [0.5, 0.6]], None, [0.0, -0.1, 0.05])

    @patch.object(train, "loss_for", toy_loss)
    @patch.object(train, "progress")
    def test_epoch_validation_restarts_only_from_the_completed_update(self, _progress):
        from safetensors.torch import load_file

        count = train.BATCH + 1
        examples = [SimpleNamespace(name=str(i)) for i in range(count)]
        validation = [SimpleNamespace(name=c, task=c.split("_")[0], language=c.split("_")[1])
                      for c in train.epoch_review.CELLS]
        prepared = {s.name: self.short for s in examples}
        # Training increases the first weight. These targets prefer the opposite.
        prepared.update({s.name: (self.short[0], None, [-0.1]) for s in validation})
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp)

            def resume():
                model, params, opt = fresh()
                report = train.fit(path, "experiment", model, params, opt, examples, validation, prepared)
                return report, params["weight"]

            # Leave a complete optimizer step, but no validation receipt.
            with patch.object(train, "check_load", side_effect=[None] * (count + 1) + [SystemExit(75)]):
                with self.assertRaises(SystemExit):
                    resume()
                self.assertTrue((path / "checkpoint.safetensors").exists())
                self.assertFalse((path / "validation-1.json").exists())
            with patch.object(train, "check_load"):
                result, selected = resume()
                self.assertEqual((result["examples"], result["updates"], result["selected_epoch"]),
                                 (2 * count, 4, 1))
                self.assertFalse((path / "epoch-3.safetensors").exists())
                self.assertTrue(torch.equal(selected, load_file(path / "epoch-1.safetensors")["weight"]))
                self.assertFalse(torch.equal(selected, load_file(path / "epoch-2.safetensors")["weight"]))
                report, again = resume()
                self.assertEqual(report, result)
                self.assertTrue(torch.equal(again, selected))
                # A stale snapshot with its matching receipt must not override the optimizer.
                receipt = path / "validation-2.json"
                orig = receipt.read_bytes()
                other = path / "epoch-2.safetensors"
                raw = other.read_bytes()
                other.write_bytes((path / "epoch-1.safetensors").read_bytes())
                train.save_json(receipt, json.loads(orig) | {"weights": train.sha(other)})
                with self.assertRaisesRegex(ValueError, "differs from"):
                    resume()
                other.write_bytes(raw)
                receipt.write_bytes(orig)
                first = path / "epoch-1.safetensors"
                first.write_bytes(b"damaged")
                with self.assertRaisesRegex(ValueError, "Incompatible validation"):
                    resume()
                (path / "validation-1.json").unlink()
                with self.assertRaisesRegex(ValueError, "Missing validation"):
                    resume()

    @patch.object(train, "loss_for", toy_loss)
    @patch.object(train, "check_load")
    @patch.object(train, "progress")
    def test_every_epoch_can_improve_and_unused_parameters_fail(self, _progress, _guard):
        model, params, opt = fresh()
        examples = [SimpleNamespace(name="training")]
        validation = [SimpleNamespace(name=c, task=c.split("_")[0], language=c.split("_")[1])
                      for c in train.epoch_review.CELLS]
        prepared = {s.name: self.short for s in examples + validation}
        with tempfile.TemporaryDirectory() as temp:
            result = train.fit(Path(temp), "experiment", model, params, opt, examples, validation, prepared)
            self.assertEqual(result["selected_epoch"], train.EPOCHS)
            self.assertEqual(result["updates"], train.EPOCHS)
        params["inactive"] = torch.nn.Parameter(torch.zeros(1))
        with self.assertRaisesRegex(ValueError, "unused parameters"):
            train.update(model, params, opt, [self.short], 1, 2)

    @patch.object(train, "check_load", return_value=None)
    @patch.object(train, "loss_for", toy_loss)
    def test_one_token_mean_across_unequal_lengths(self, _guard):
        model, params, opt = fresh()
        reference, target, _ = fresh()
        joint = (self.short[0] + self.long[0], None, self.short[2] + self.long[2])
        loss = toy_loss(reference, joint)
        loss.backward()
        values = train.update(model, params, opt, [self.short, self.long], 1, 2)
        self.assertAlmostEqual((values[0] + 3 * values[1]) / 4, loss.item(), places=7)
        torch.testing.assert_close(params["weight"].grad, target["weight"].grad, rtol=1e-6, atol=1e-8)
        with self.assertRaises(ValueError):
            train.update(model, params, opt, [self.short, ([], None, [])], 2, 2)

    @patch.object(train, "loss_for", toy_loss)
    def test_interrupted_group_can_be_replayed_exactly(self):
        count = train.BATCH + 1
        (start, middle), (_, end) = train.windows(count)
        first = [self.short] * (middle - start)
        second = [self.long] * (end - middle)
        reference, ref, expected = fresh()
        with patch.object(train, "check_load"):
            train.update(reference, ref, expected, first, 1, 2)
            train.update(reference, ref, expected, second, 2, 2)
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp)
            model, params, opt = fresh()
            with patch.object(train, "check_load"):
                seen = train.update(model, params, opt, first, 1, 2)
            train.checkpoint(path, "experiment", 1, params, opt, seen)
            with patch.object(train, "check_load", side_effect=[None, SystemExit(75)]):
                with self.assertRaises(SystemExit) as exc:
                    train.update(model, params, opt, second, 2, 2)
                self.assertEqual(exc.exception.code, 75)
            restored, state, optimizer = fresh()
            with self.assertRaises(ValueError):
                train.restore(path, "different", state, optimizer, count)
            resumed = train.restore(path, "experiment", state, optimizer, count)
            self.assertEqual(resumed, seen)
            with patch.object(train, "check_load"):
                train.update(restored, state, optimizer, second, 2, 2)
            for name in state:
                self.assertTrue(torch.equal(state[name], ref[name]))
                for field in ("step", "exp_avg", "exp_avg_sq"):
                    self.assertTrue(torch.equal(optimizer.state[state[name]][field], expected.state[ref[name]][field]))
            train.checkpoint(path, "experiment", 1, params, opt, seen + [1.0])
            with self.assertRaises(ValueError):
                train.restore(path, "experiment", state, optimizer, count)


if __name__ == "__main__":
    unittest.main()
