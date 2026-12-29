#!/usr/bin/env python3
"""Stage private data-only inputs for local Play delivery evaluation. Never upload."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import stat
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "ingest"))
from gazette_scope import MAX_INDEX, validate

ROOT = Path(__file__).resolve().parents[2]
STAGING = ROOT / "apps/android/playpacks/build/inputs"
# Below the Play limit even for incompressible bytes and container overhead.
PART_SIZE = 1_250_000_000
MODEL_BYTES = {"e2b": 2_481_831_936, "e4b": 3_486_040_064}


def checked_file(path: Path) -> Path:
    source = path.resolve(strict=True)
    if source.is_relative_to(ROOT) or not source.is_file():
        raise ValueError("Choose a regular file outside this checkout")
    return source


def index_bytes(path: Path) -> bytes:
    with path.open("rb") as stream:
        raw = stream.read(MAX_INDEX + 1)
    validate(raw)
    return raw


def put_parts(stream, size: int, expected: str, kind: str, directory: Path) -> dict:
    parts, total, digest = [], 0, hashlib.sha256()
    while total < size:
        number = len(parts) + 1
        name = f"mr_{kind}_{number}"
        target = directory / name / "src/main/assets" / f"{name}.bin"
        target.parent.mkdir(parents=True)
        chunk_digest = hashlib.sha256()
        length = min(PART_SIZE, size - total)
        left = length
        with target.open("xb") as output:
            while left:
                chunk = stream.read(min(left, 1024 * 1024))
                if not chunk:
                    raise ValueError("Incomplete source")
                digest.update(chunk)
                chunk_digest.update(chunk)
                output.write(chunk)
                left -= len(chunk)
            output.flush()
            os.fsync(output.fileno())
        parts.append({"pack": name, "bytes": length, "sha256": chunk_digest.hexdigest()})
        total += length
    if not parts or stream.read(1) or digest.hexdigest() != expected:
        raise ValueError("Contents do not match the registered input fingerprint")
    return {"id": kind, "bytes": size, "sha256": expected, "parts": parts}


def known_models() -> dict[int, tuple[str, str]]:
    registry = json.loads((ROOT / "data/model_registry.json").read_bytes())
    return {
        size: (name, next(row["weights_sha256"] for row in registry["candidates"]
                          if row["id"] == f"gemma-4-{name}-it-litert"))
        for name, size in MODEL_BYTES.items()
    }


def stage(gazette: Path | None, models: list[Path], destination: Path = STAGING) -> str:
    inputs = {}
    if gazette is not None:
        source = checked_file(gazette)
        raw = index_bytes(source)
        inputs["laws"] = source, len(raw), hashlib.sha256(raw).hexdigest()
    known = known_models()
    for path in models:
        source = checked_file(path)
        size = source.stat().st_size
        if size not in known:
            raise ValueError("Unsupported model length")
        kind, expected = known[size]
        if kind in inputs:
            raise ValueError("Duplicate model")
        inputs[kind] = source, size, expected
    if not inputs:
        raise ValueError("Choose a publication index or a supported model")
    destination.mkdir(parents=True, exist_ok=True)
    if (destination == STAGING and destination.resolve() != destination) or not stat.S_ISDIR(destination.stat().st_mode):
        raise ValueError("Invalid staging directory")
    # Keep one private staging area. A partial write has no selectable manifest.
    with tempfile.TemporaryDirectory(prefix="staging-", dir=destination) as tmp:
        base = Path(tmp) / "set"
        rows = []
        for kind, (source, size, expected) in sorted(inputs.items()):
            with source.open("rb") as stream:
                rows.append(put_parts(stream, size, expected, kind, base))
        encoded = (json.dumps({"version": 1, "content": rows}, sort_keys=True, separators=(",", ":")) + "\n").encode()
        key = hashlib.sha256(encoded).hexdigest()
        manifest = base / "index" / "delivery.json"
        manifest.parent.mkdir()
        manifest.write_bytes(encoded)
        final = destination / key
        if final.exists():
            if final.resolve() != final or (final / "index/delivery.json").read_bytes() != encoded:
                raise ValueError("Conflicting staged content")
            for row in rows:
                for part in row["parts"]:
                    name = part["pack"]
                    file = final / name / "src/main/assets" / f"{name}.bin"
                    if file.resolve() != file or file.stat().st_size != part["bytes"]:
                        raise ValueError("Staged part changed")
                    with file.open("rb") as stream:
                        if hashlib.file_digest(stream, "sha256").hexdigest() != part["sha256"]:
                            raise ValueError("Staged part changed")
        else:
            base.rename(final)
    return key


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gazette", type=Path, help="Local output from export_gazette.py")
    parser.add_argument("--model", type=Path, action="append", default=[], help="Local registered Gemma model")
    args = parser.parse_args()
    try:
        key = stage(args.gazette, args.model)
    except (ValueError, OSError) as exc:
        # Filesystem exception messages can contain personal paths.
        parser.error(str(exc) if isinstance(exc, ValueError) else "Could not read or stage private inputs")
    print(f"-PmyrightsPlayDelivery={key}")


if __name__ == "__main__":
    main()
