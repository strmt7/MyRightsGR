"""Check the offline catalog producer and verifier using an ephemeral synthetic key."""
import json
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

from build_catalog import assemble_catalog, make_manifest, write_canonical_json
from verify_signature import verify


class SigningTest(unittest.TestCase):
    def test_roundtrip_and_app_version_binding(self):
        key = Ed25519PrivateKey.generate()
        with TemporaryDirectory() as temp:
            root = Path(temp)
            catalog = assemble_catalog("2026.12.24.2")
            raw = write_canonical_json(root / "catalog.json", catalog)
            private = root / "ephemeral"
            private.write_bytes(key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                                                  serialization.NoEncryption()))
            public = root / "verification"
            public.write_bytes(key.public_key().public_bytes(serialization.Encoding.PEM,
                                                             serialization.PublicFormat.SubjectPublicKeyInfo))
            manifest = make_manifest(catalog, raw, private, "fixture")
            private.unlink()
            target = root / "manifest.json"
            target.write_text(json.dumps(manifest), encoding="utf-8")
            self.assertTrue(verify(root / "catalog.json", target, public))
            self.assertTrue(verify(root / "catalog.json", target, public, write_pin=True, require_pin=True))
            with self.assertRaises(FileExistsError):
                verify(root / "catalog.json", target, public, write_pin=True)
            (root / "catalog_public.b64").write_bytes(b"wrong")
            self.assertFalse(verify(root / "catalog.json", target, public, require_pin=True))
            self.assertGreaterEqual(manifest["min_app_version"], 5)
            target.write_text(json.dumps({**manifest, "min_app_version": manifest["min_app_version"] - 1}),
                              encoding="utf-8")
            with self.assertRaises(InvalidSignature):
                verify(root / "catalog.json", target, public)


if __name__ == "__main__":
    unittest.main()
