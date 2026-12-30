"""Optional numerical and restart checks for the pinned, offline CPU environment."""
import tempfile
import unittest
from pathlib import Path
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
