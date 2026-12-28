#!/usr/bin/env python3
"""Verify Ed25519 signature & integrity of a bundled or exported catalog package."""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import re
import sys
from pathlib import Path


def verify(catalog_path: Path, manifest_path: Path, public_key_path: Path, *,
           write_pin: bool = False, require_pin: bool = False) -> bool:
    from cryptography.hazmat.primitives import serialization
    pub = serialization.load_pem_public_key(public_key_path.read_bytes())
    return verify_key(catalog_path, manifest_path, pub, write_pin=write_pin, require_pin=require_pin)


def verify_packaged(assets: Path) -> bool:
    """Check internal consistency. Production separately checks the owner's public key."""
    from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey
    encoded = (assets / "catalog_public.b64").read_bytes()
    pub = Ed25519PublicKey.from_public_bytes(base64.b64decode(encoded.rstrip(b"\n"), validate=True))
    return verify_key(assets / "catalog.json", assets / "catalog_manifest.json", pub, require_pin=True)


def verify_key(catalog_path: Path, manifest_path: Path, pub, *,
               write_pin: bool = False, require_pin: bool = False) -> bool:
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

    if not isinstance(pub, Ed25519PublicKey):
        print("Public key is not Ed25519")
        return False

    catalog = json.loads(catalog_bytes)
    for field in ("catalog_version", "schema_version", "created_at", "expires_at"):
        if catalog[field] != manifest[field]:
            return False
    if (manifest["key_id"] == "unsigned-draft" or
            not re.fullmatch(r"[a-zA-Z0-9_.-]{1,80}", manifest["key_id"])):
        return False
    signing_input = (
        f"{manifest['schema_version']}|{manifest['catalog_version']}|{digest}|{len(catalog_bytes)}"
        f"|{manifest['min_app_version']}|{manifest['key_id']}"
    ).encode("utf-8")
    sig = base64.b64decode(manifest["signature"], validate=True)
    pub.verify(sig, signing_input)
    pin = catalog_path.with_name("catalog_public.b64")
    encoded = base64.b64encode(pub.public_bytes_raw()) + b"\n"
    if write_pin:
        # Never replace an existing trust anchor, even on a key change.
        with pin.open("xb") as target:
            target.write(encoded)
    if require_pin and (not pin.is_file() or pin.read_bytes() != encoded):
        print("Packaged verification key does not match the offline public key")
        return False
    print(f"Signature VALID for catalog {manifest['catalog_version']} (key_id={manifest['key_id']})")
    return True


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--public-key", type=Path, required=True)
    parser.add_argument("--write-pin", action="store_true", help="Create catalog_public.b64 beside the verified catalog")
    parser.add_argument("--require-pin", action="store_true", help="Check the packaged key against the owner's public key")
    args = parser.parse_args()
    try:
        return 0 if verify(args.catalog, args.manifest, args.public_key,
                           write_pin=args.write_pin, require_pin=args.require_pin) else 1
    except Exception as exc:
        print(f"Verification FAILED: {exc}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
