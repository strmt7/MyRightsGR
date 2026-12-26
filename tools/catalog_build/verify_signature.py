#!/usr/bin/env python3
"""Verify Ed25519 signature & integrity of a bundled or exported catalog package."""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import sys
from pathlib import Path


def verify(catalog_path: Path, manifest_path: Path, public_key_path: Path) -> bool:
    from cryptography.hazmat.primitives import serialization
    from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey

    catalog_bytes = catalog_path.read_bytes()
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    digest = hashlib.sha256(catalog_bytes).hexdigest()

    if digest != manifest["sha256"]:
        print(f"SHA-256 mismatch: expected {manifest['sha256']}, got {digest}")
        return False
    if len(catalog_bytes) != manifest["size"]:
        print(f"Size mismatch: expected {manifest['size']}, got {len(catalog_bytes)}")
        return False

    pub = serialization.load_pem_public_key(public_key_path.read_bytes())
    if not isinstance(pub, Ed25519PublicKey):
        print("Public key is not Ed25519")
        return False

    catalog = json.loads(catalog_bytes)
    for field in ("catalog_version", "schema_version", "created_at", "expires_at"):
        if catalog[field] != manifest[field]:
            return False
    signing_input = (
        f"{manifest['schema_version']}|{manifest['catalog_version']}|{digest}|{len(catalog_bytes)}"
        f"|{manifest['min_app_version']}|{manifest['key_id']}"
    ).encode("utf-8")
    sig = base64.b64decode(manifest["signature"], validate=True)
    pub.verify(sig, signing_input)
    print(f"Signature VALID for catalog {manifest['catalog_version']} (key_id={manifest['key_id']})")
    return True


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--public-key", type=Path, required=True)
    args = parser.parse_args()
    try:
        return 0 if verify(args.catalog, args.manifest, args.public_key) else 1
    except Exception as exc:
        print(f"Verification FAILED: {exc}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
