"""Run a private CPU-only E4B text LoRA experiment. Never creates a phone package."""
from __future__ import annotations

import argparse
import ctypes
import hashlib
import json
import math
import os
import random
import sys
import time
from importlib.metadata import version
from pathlib import Path

import epoch_review
from corpus import HERE, PROJECT, fingerprint, prepare, screen, validation_set

REVISION = "4ecc2ba63bcac23ba4a767fc87025b1450f84c9c"
SOURCE = "google/gemma-4-E4B-it"
HASHES = {
    "chat_template.jinja": "0a2c8073c878ab1da004bee933a998606537bbb62016310352c7285c3f01c5b5",
    "config.json": "33b10c02df3c2e8536cf323d29d53262aaa2f4d11dbe19bc729373fbe90295d4",
    "generation_config.json": "d4226bbe3117d2d253ba4609720ba82c6c4ce4627a9a6ae05387c78983ac03de",
    "model.safetensors": "cfbd3d2f1cd71bd471c37fe2bf8546d5028d41e5736f64e1ca6c6b8893125503",
    "processor_config.json": "32bdf45d2ad4cc29a0822ddd157a182de76644f0419a6228d151495256e9813c",
    "tokenizer_config.json": "9f4fec4b1dc6ecddf8f4a92e9caea5971c0e67d81309f3f9066a2bee8c362633",
    "tokenizer.json": "91d9cf86906f78e197021fda88214d448e5c120665d0243a8e776e046986c6bc",
}
PACKAGES = {
    "torch": "2.16.0+cpu", "safetensors": "0.8.0", "transformers": "5.27.1",
    "peft": "0.22.0", "accelerate": "1.16.0", "tokenizers": "0.23.3",
}
SEED = 194
RATE = 0.0001
BATCH = 16
WARMUP = 0.05
EPOCHS = 3
GENERATION_LIMIT = 128
# The last two full-attention layers plus the local layers in between.
# These blocks reuse earlier keys and values. Only attach to active projections.
TARGETS = r"model\.layers\.(?:3[5-9]|4[01])\.(?:self_attn\.(?:o_proj|q_proj)|mlp\.(?:up_proj|gate_proj|down_proj))"
MAX_NEW = 96
START = time.monotonic()


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def outside(path):
    real = path.resolve()
    if real.is_relative_to(PROJECT) or PROJECT.is_relative_to(real):
        raise ValueError("Keep models, archive and experiment output separate from the checkout")
    return real


def verify_model(root):
    # Reject extra tokenizer/config inputs, including custom Python modules.
    receipt = root / "PROVENANCE.json"
    if receipt.exists():
        if receipt.is_symlink() or not receipt.is_file() or receipt.stat().st_size > 8192:
            raise ValueError("Invalid source receipt")
        proof = json.loads(receipt.read_bytes())
        if (proof.get("sha"), proof.get("id"), proof.get("license")) != (REVISION, SOURCE, "apache-2.0"):
            raise ValueError("Source receipt mismatch")
    if {p.name for p in root.iterdir() if p != receipt} != set(HASHES):
        raise ValueError("Use a private source directory containing exactly the pinned files")
    for name, digest in HASHES.items():
        p = root / name
        if not p.is_file() or p.is_symlink() or p.resolve().parent != root or sha(p) != digest:
            raise ValueError(f"Base artifact mismatch: {name}")


def configure():
    # Keep local settings and other processes untouched.
    for name in ("OMP_NUM_THREADS", "MKL_NUM_THREADS", "OPENBLAS_NUM_THREADS", "HF_HUB_OFFLINE",
                 "HF_HUB_DISABLE_TELEMETRY", "TRANSFORMERS_OFFLINE", "DO_NOT_TRACK"):
        os.environ[name] = "1"
    os.environ["TOKENIZERS_PARALLELISM"] = "false"
    os.environ["CUDA_VISIBLE_DEVICES"] = ""
    if os.name == "nt":
        from ctypes import wintypes
        priority = ctypes.windll.kernel32.SetPriorityClass
        priority.argtypes = (wintypes.HANDLE, wintypes.DWORD)
        if not priority(wintypes.HANDLE(-1), 0x4000):  # BELOW_NORMAL_PRIORITY_CLASS
            raise OSError("Could not lower process priority")
    else:
        os.nice(10)
    for name, pin in PACKAGES.items():
        if version(name) != pin:
            raise ValueError(f"Expected {name}=={pin}")


def memory():
    if os.name == "nt":
        from ctypes import wintypes

        class Status(ctypes.Structure):
            _fields_ = [("length", wintypes.DWORD), ("used", wintypes.DWORD)] + [
                (k, ctypes.c_ulonglong) for k in ("total", "free", "swap", "available", "v", "av", "extra")
            ]

        status = Status()
        status.length = ctypes.sizeof(status)
        if not ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(status)):
            raise OSError("Memory status unavailable")
        return status.free / (1 << 30), status.used
    lines = Path("/proc/meminfo").read_text(encoding="ascii").splitlines()
    values = {s.split(":")[0]: int(s.split()[1]) for s in lines if s.startswith(("MemTotal:", "MemAvailable:"))}
    return values["MemAvailable"] / (1 << 20), 100 * (1 - values["MemAvailable"] / values["MemTotal"])


def progress(*fields):
    print(round(time.monotonic() - START, 1), "s", round(memory()[0], 1), "GiB free", *fields, flush=True)


def check_load(initial=False):
    available, percent = memory()
    if available < (23 if initial else 9) or percent >= 85:
        progress("Yielding under memory pressure. Rerun with the same inputs to resume.")
        raise SystemExit(75)


def encode(sample, tokenizer):
    def tokens(messages, prompt):
        return tokenizer.apply_chat_template(messages, tokenize=True, enable_thinking=False,
                                             add_generation_prompt=prompt)["input_ids"]

    messages = sample.messages()
    head = tokens(messages[:-1], True)
    ids = tokens(messages, False)
    if (ids[:len(head)] != head or ids[-2:] != [106, 107] or len(head) < 1 or len(ids) > 1024
            or not 1 < len(ids) - len(head) - 1 <= MAX_NEW):
        raise ValueError(f"Unmatched template, terminator or token budget: {sample.name}")
    # Input excludes the closing turn and final newline. The targets are
    # precisely the completion and closing turn, never the reader's text.
    return head, ids[:-2], ids[len(head):-1]


def model_for(root):
    import torch
    from peft import get_peft_model, LoraConfig, TaskType
    from safetensors import safe_open
    from transformers import Gemma4ForCausalLM, Gemma4TextConfig

    cfg = Gemma4TextConfig.from_dict(json.loads((root / "config.json").read_bytes())["text_config"])
    cfg.use_cache = False
    with safe_open(root / "model.safetensors", framework="pt", device="cpu") as reader:
        source = {k.replace("model.language_model.", "model."): reader.get_tensor(k)
                  for k in reader.keys() if k.startswith("model.language_model.")}
        if len(source) != 719 or sum(t.numel() for t in source.values()) != 7_518_069_034:
            raise ValueError("Unexpected text backbone")
        base, info = Gemma4ForCausalLM.from_pretrained(
            None, state_dict=source, config=cfg, dtype=torch.bfloat16, attn_implementation="sdpa",
            output_loading_info=True, trust_remote_code=False, local_files_only=True, low_cpu_mem_usage=True)
        if (any(info.values()) or any(p.is_meta for p in base.parameters())
                or base.lm_head.weight.data_ptr() != base.model.embed_tokens.weight.data_ptr()):
            raise ValueError("Incomplete text backbone")
        del source

    config = LoraConfig(r=8, lora_alpha=16, lora_dropout=0, bias="none", task_type=TaskType.CAUSAL_LM,
                        target_modules=TARGETS)
    model = get_peft_model(base, config)
    config.base_model_name_or_path = SOURCE
    config.revision = REVISION
    params = {name: p for name, p in model.named_parameters() if p.requires_grad}
    if (len(params) != 70 or sum(p.numel() for p in params.values()) != 2_732_032
            or not all(".lora_" in n and p.dtype == torch.float32 for n, p in params.items())):
        raise ValueError("Unexpected trainable parameters")
    progress("E4B loaded. 2732032 trainable parameters.")
    return model, params


def loss_for(model, encoded):
    import torch

    head, tokens, targets = encoded
    inputs = torch.tensor([tokens], dtype=torch.long)
    labels = torch.tensor(targets, dtype=torch.long)
    keep = torch.arange(len(head) - 1, len(tokens))
    outputs = model(input_ids=inputs, use_cache=False, logits_to_keep=keep).logits[0].float()
    return torch.nn.functional.cross_entropy(outputs, labels)


def save_json(path, obj):
    tmp = path.with_suffix(".tmp")
    with tmp.open("w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2, allow_nan=False)
        f.write("\n")
        f.flush()
        os.fsync(f.fileno())
    tmp.replace(path)


def windows(size):
    """Balanced contiguous updates after shuffling. Avoid a one-example last step."""
    if size < 1:
        raise ValueError("Empty training sequence")
    count = math.ceil(size / BATCH)
    width, extra = divmod(size, count)
    start = 0
    for i in range(count):
        stop = start + width + int(i < extra)
        yield start, stop
        start = stop


def rate_at(step, count):
    if not 1 <= step <= count:
        raise ValueError("Unexpected optimizer step")
    warm = math.ceil(count * WARMUP)
    if step <= warm:
        return RATE * step / warm
    # Centre each remaining update in its interval. The final batch still
    # contributes, even for the short CPU experiments.
    phase = (step - warm - 0.5) / (count - warm)
    return RATE * (1 + math.cos(math.pi * phase)) / 2


def update(model, params, optimizer, rows, step, count):
    """Average over target tokens, never over padded sequences or prompt tokens."""
    import torch

    total = sum(len(row[2]) for row in rows)
    if not total or any(not row[2] for row in rows):
        raise ValueError("Empty completion")
    optimizer.zero_grad(set_to_none=True)
    optimizer.param_groups[0]["lr"] = rate_at(step, count)
    values = []
    for row in rows:
        check_load()
        loss = loss_for(model, row)
        (loss * (len(row[2]) / total)).backward()
        values.append(loss.item())
        del loss
    if any(p.grad is None for p in params.values()):
        raise ValueError("Adapter has unused parameters")
    torch.nn.utils.clip_grad_norm_(list(params.values()), 1., error_if_nonfinite=True)
    optimizer.step()
    return values


def checkpoint(folder, run_id, step, params, optimizer, training):
    from safetensors.torch import save_file
    content = {}
    for name, p in params.items():
        content[name] = p.detach()
        state = optimizer.state[p]
        for field in ("step", "exp_avg", "exp_avg_sq"):
            content[field + ":" + name] = state[field]
    temp = folder / "next.safetensors"
    save_file(content, temp, metadata={"id": run_id, "step": str(step), "losses": json.dumps(training, allow_nan=False)})
    temp.replace(folder / "checkpoint.safetensors")


def restore(folder, run_id, params, optimizer, size, epochs=1):
    import torch
    from safetensors import safe_open
    state = folder / "checkpoint.safetensors"
    if not state.exists():
        return []
    with safe_open(state, framework="pt", device="cpu") as f, torch.no_grad():
        meta = f.metadata()
        step = int(meta["step"])
        losses = json.loads(meta["losses"])
        bounds = [e * size + end for e in range(epochs) for _, end in windows(size)]
        if (meta["id"] != run_id or len(f.keys()) != 4 * len(params)
                or (step, len(losses)) not in set(enumerate(bounds, 1))
                or not all(type(v) in (float, int) and math.isfinite(v) and v >= 0 for v in losses)):
            raise ValueError("Incompatible checkpoint")
        for name, p in params.items():
            for field in ("", "step", "exp_avg", "exp_avg_sq"):
                value = f.get_tensor(field + ":" + name if field else name)
                shape = () if field == "step" else p.shape
                if (value.shape != shape or value.dtype != torch.float32 or not torch.isfinite(value).all()
                        or (field == "step" and value.item() != step)):
                    raise ValueError("Inconsistent adapter or optimizer state")
                if field:
                    optimizer.state[p][field] = value.clone()
                else:
                    p.copy_(value)
    progress("Resuming at update", step, "after", len(losses), "examples")
    return losses


def prior_measurements(path, run_id, weights, samples, prepared):
    """Do not combine runs, adapters, or revised reference answers when resuming."""
    if not path.exists():
        return {"id": run_id, "weights": weights, "samples": []}
    doc = json.loads(path.read_bytes())
    rows = doc["samples"]
    if (doc["id"] != run_id or doc["weights"] != weights
            or not isinstance(rows, list) or len(rows) > len(samples)):
        raise ValueError("Incompatible evaluation")
    for result, sample in zip(rows, samples):
        if (result["name"] != sample.name or result["task"] != sample.task or result["lang"] != sample.language
                or type(result["terminated"]) is not bool or type(result["tokens"]) is not int
                or not 1 <= result["tokens"] <= GENERATION_LIMIT
                or (not result["terminated"] and result["tokens"] < GENERATION_LIMIT)
                or type(result["generate_ms"]) not in (int, float)
                or not math.isfinite(result["generate_ms"]) or result["generate_ms"] <= 0
                or type(result["nll"]) not in (int, float) or not isinstance(result["text"], str)
                or not math.isfinite(result["nll"]) or result["nll"] < 0
                or result["target_tokens"] != len(prepared[sample.name][2])
                or any(result[k] != v for k, v in screen(sample, result["text"]).items())):
            raise ValueError("Inconsistent evaluation row")
    return doc


def assess(folder, label, model, tokenizer, samples, prepared, run_id, weights):
    import torch
    from transformers import GenerationConfig

    model.eval()
    out = folder / f"{label}.json"
    doc = prior_measurements(out, run_id, weights, samples, prepared)
    results = doc["samples"]
    config = GenerationConfig(bos_token_id=2, eos_token_id=[1, 106, 50], pad_token_id=0,
                              max_new_tokens=GENERATION_LIMIT, do_sample=False, use_cache=True)
    with torch.inference_mode():
        for sample in samples[len(results):]:
            check_load()
            t = time.monotonic()
            encoded = prepared[sample.name]
            head = encoded[0]
            loss = loss_for(model, encoded).item()
            # Generation receives no reference answer or screen patterns.
            ids = torch.tensor([head], dtype=torch.long)
            mask = torch.ones_like(ids)
            start = time.perf_counter_ns()
            reply = model.generate(input_ids=ids, attention_mask=mask,
                                   generation_config=config)[0, len(head):].tolist()
            elapsed_ms = (time.perf_counter_ns() - start) / 1e6
            text = tokenizer.decode(reply, skip_special_tokens=True).strip()
            result = dict(name=sample.name, task=sample.task, lang=sample.language, text=text,
                          terminated=bool(reply and reply[-1] in config.eos_token_id), tokens=len(reply),
                          generate_ms=elapsed_ms, nll=loss, target_tokens=len(encoded[2]), **screen(sample, text))
            results.append(result)
            save_json(out, doc)
            progress(label, len(results), sample.name, round(loss, 4), result["matches"],
                     round(time.monotonic() - t, 1), "s")
    return {
        "responses": len(results),
        "truncated": sum(not r["terminated"] for r in results),
        "generated_tokens": sum(r["tokens"] for r in results),
        "cpu_generate_ms": sum(r["generate_ms"] for r in results),
        "screen_matches": sum(r["matches"] and r["terminated"] for r in results),
        "unsupported_numbers": sum(bool(r["unsupported_numbers"]) for r in results),
        "mean_token_nll": sum(r["nll"] * r["target_tokens"] for r in results) /
                          sum(r["target_tokens"] for r in results),
    }


def epoch_order(size, epochs, seed):
    if size < 1 or epochs < 1:
        raise ValueError("Empty training schedule")
    rng = random.Random(seed)
    for _ in range(epochs):
        order = list(range(size))
        rng.shuffle(order)
        yield from order


def validate_epoch(folder, run_id, epoch, model, params, samples, prepared, at_boundary):
    import torch
    from safetensors.torch import save_file

    # The update checkpoint is written before the epoch receipt. If interrupted
    # here, only a checkpoint exactly at this epoch can reproduce its validation.
    row_path = folder / f"validation-{epoch}.json"
    adapter = folder / f"epoch-{epoch}.safetensors"
    if not row_path.exists():
        if not at_boundary:
            raise ValueError("Missing validation for an earlier checkpoint")
        model.eval()
        losses = []
        with torch.inference_mode():
            for sample in samples:
                check_load()
                losses.append(loss_for(model, prepared[sample.name]).item())
        score = epoch_review.balanced_score(samples, prepared, losses)
        tmp = adapter.with_suffix(".tmp")
        save_file({name: p.detach() for name, p in params.items()}, tmp)
        tmp.replace(adapter)
        save_json(row_path, dict(id=run_id, epoch=epoch, weights=sha(adapter),
                                 examples=[s.name for s in samples], score=score, losses=losses))
    row = epoch_review.review(row_path, run_id, epoch, samples, prepared, sha(adapter))
    if at_boundary:
        epoch_review.check_weights(adapter, row["weights"], params, sha)
    progress("Validation", epoch, row["score"])
    return row, adapter


def fit(folder, run_id, model, params, opt, train, validation, prepared):
    size = len(train)
    order = list(epoch_order(size, EPOCHS, SEED))
    groups = list(windows(size))
    steps = len(groups) * EPOCHS
    losses = restore(folder, run_id, params, opt, size, EPOCHS)
    if any((folder / f"validation-{i}.json").exists() for i in range(len(losses) // size + 1, EPOCHS + 1)):
        raise ValueError("A validation record is ahead of the checkpoint")
    scores = []
    chosen = None
    for epoch in range(1, EPOCHS + 1):
        model.train()
        for i, (start, end) in enumerate(groups, 1):
            lo = (epoch - 1) * size + start
            hi = (epoch - 1) * size + end
            if hi <= len(losses):
                continue
            if lo != len(losses):
                raise ValueError("Partial optimizer step")
            step = (epoch - 1) * len(groups) + i
            rows = [prepared[train[j].name] for j in order[lo:hi]]
            values = update(model, params, opt, rows, step, steps)
            losses.extend(values)
            checkpoint(folder, run_id, step, params, opt, losses)
            progress("Epoch", epoch, "optimized", end, "/", size, "update", step, "/", steps,
                     "mean example NLL", round(sum(values) / len(values), 4))
        row, file = validate_epoch(folder, run_id, epoch, model, params, validation, prepared,
                                   at_boundary=len(losses) == epoch * size)
        scores.append(row["score"])
        if epoch_review.settled(scores):
            if len(losses) != epoch * size:
                raise ValueError("Training continued past the validation stop")
            break
        chosen = row, file
    best, weights = chosen
    epoch_review.check_weights(weights, best["weights"], params, sha, restore=True)
    model.eval()
    return dict(examples=len(losses), unique_examples=size, updates=len(groups) * len(scores),
                mean_train_nll=math.fsum(losses) / len(losses), validation=scores, selected_epoch=best["epoch"])


def run(args):
    configure()
    root, archive, folder = map(outside, (args.model, args.archive, args.output))
    for p in (root, archive):
        if folder.is_relative_to(p) or p.is_relative_to(folder):
            raise ValueError("Use a separate experiment directory")
    check_load(initial=True)
    verify_model(root)
    train, probe, stamp = prepare(archive)
    if not stamp["index"]:
        raise ValueError("Originals have not been verified")
    validation, validation_id = validation_set(train, probe)
    spec = dict(model=SOURCE, revision=REVISION, files=HASHES, libraries=PACKAGES,
                scripts={p.relative_to(HERE.parent).as_posix(): sha(p) for p in (
                    HERE / "corpus.py", HERE / "train.py", HERE / "epoch_review.py",
                    HERE.parent / "ingest/check_sources.py",
                    HERE.parent / "ingest/gazette_scope.py", HERE.parent / "ingest/export_gazette.py")},
                validation_sha256=validation_id, validation_count=len(validation),
                selection="macro_token_nll_first_plateau", epochs=EPOCHS, generation_limit=GENERATION_LIMIT,
                targets=TARGETS, rank=8, alpha=16,
                seed=SEED, learning_rate=RATE, schedule="warmup_cosine", warmup=WARMUP,
                effective_batch_cap=BATCH, weight="target_tokens", corpus=stamp,
                release=False, scope="synthetic text, publication references and authored notes only")
    run_id = fingerprint(spec)
    progress("Verified", run_id, len(train), "training examples,", len(validation), "validation,", len(probe), "probes")
    if folder.exists():
        if not args.resume or json.loads((folder / "manifest.json").read_bytes()) != spec:
            raise ValueError("Use a new directory or explicitly resume this exact experiment")
    else:
        folder.mkdir(parents=True)
        save_json(folder / "manifest.json", spec)

    import torch
    from transformers import AutoTokenizer

    torch.set_num_threads(1)
    torch.set_num_interop_threads(1)
    torch.manual_seed(SEED)
    tok = AutoTokenizer.from_pretrained(root, trust_remote_code=False, local_files_only=True)
    prepared = {s.name: encode(s, tok) for s in train + probe + validation}
    progress("Checked templates. Longest prompt:", max(len(row[0]) for row in prepared.values()))
    check_load(initial=True)
    model, params = model_for(root)
    with model.disable_adapter():
        baseline = assess(folder, "before", model, tok, probe, prepared, run_id, HASHES["model.safetensors"])
    opt = torch.optim.AdamW(list(params.values()), lr=RATE)
    fitting = fit(folder, run_id, model, params, opt, train, validation, prepared)
    model.save_pretrained(folder / "adapter", safe_serialization=True, save_embedding_layers=False)
    adapter = folder / "adapter/adapter_model.safetensors"
    from safetensors import safe_open
    from peft import get_peft_model_state_dict

    state = get_peft_model_state_dict(model, save_embedding_layers=False)
    with safe_open(adapter, framework="pt", device="cpu") as artifact:
        if (len(state) != len(params) or set(artifact.keys()) != set(state)
                or any(not torch.equal(artifact.get_tensor(k), v) for k, v in state.items())):
            raise ValueError("Saved adapter does not match the candidate")
    adapter_sha = sha(adapter)
    candidate = assess(folder, "after", model, tok, probe, prepared, run_id, adapter_sha)
    summary = dict(id=run_id, **fitting,
                   adapter_sha256=adapter_sha, before=baseline, after=candidate, release=False)
    save_json(folder / "comparison.json", summary)
    progress("Private evaluation only", summary)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--resume", action="store_true")
    args = parser.parse_args()
    try:
        run(args)
    except (ValueError, KeyError, OSError, ImportError) as error:
        sys.exit(f"Experiment stopped ({type(error).__name__}): {error}")


if __name__ == "__main__":
    main()
