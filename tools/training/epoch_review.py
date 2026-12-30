"""Private validation between epochs. The development probes never select weights."""
from __future__ import annotations

import math
from collections import defaultdict

CELLS = ("dialogue_el", "dialogue_en", "passage_el", "passage_en")


def balanced_score(samples, prepared, losses):
    """Average per-target-token loss within, then give each language and task equal weight."""
    if len(losses) != len(samples):
        raise ValueError("Incomplete validation")
    totals = defaultdict(float)
    counts = defaultdict(int)
    for sample, loss in zip(samples, losses, strict=True):
        group = sample.task + "_" + sample.language
        width = len(prepared[sample.name][2])
        if (group not in CELLS or not width or type(loss) not in (int, float)
                or not math.isfinite(loss) or loss < 0):
            raise ValueError("Invalid validation record")
        counts[group] += width
        totals[group] += width * loss
    if set(counts) != set(CELLS):
        raise ValueError("Missing validation group")
    means = {group: totals[group] / counts[group] for group in CELLS}
    macro = math.fsum(means.values()) / len(means)
    if not math.isfinite(macro):
        raise ValueError("Invalid validation score")
    return {"macro": macro, "cells": means}


def review(path, run_id, epoch, samples, prepared, weights):
    import json

    row = json.loads(path.read_bytes())
    if (row["id"] != run_id or row["epoch"] != epoch or row["weights"] != weights
            or row["examples"] != [s.name for s in samples]
            or row["score"] != balanced_score(samples, prepared, row["losses"])):
        raise ValueError("Incompatible validation record")
    return row


def settled(scores):
    """Stop at the first plateau or increase. In a tie, prefer the earlier adapter."""
    return len(scores) >= 2 and scores[-1]["macro"] >= scores[-2]["macro"]


def check_weights(path, weights, params, checksum, *, restore=False):
    import torch
    from safetensors import safe_open

    if checksum(path) != weights:
        raise ValueError("The selected adapter changed")
    with safe_open(path, framework="pt", device="cpu") as source, torch.no_grad():
        if set(source.keys()) != set(params):
            raise ValueError("Adapter parameter set changed")
        for key, param in params.items():
            value = source.get_tensor(key)
            if value.shape != param.shape or value.dtype != param.dtype or not torch.isfinite(value).all():
                raise ValueError("Invalid selected adapter")
            if restore:
                param.copy_(value)
            elif not torch.equal(value, param):
                raise ValueError("Adapter differs from the update checkpoint")
