"""Private data stays in a disposable directory. No model or Play account is needed."""
import hashlib
import io
import json
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile
from unittest.mock import patch

import stage_delivery as packs
import check_delivery as verify
from gazette_scope import Reference


def index(records):
    head = struct.pack(">8sII", b"MRGFEK2\n", 20261227, len(records))
    lines = b"".join(struct.pack(">IIHHH", 5300 + 2 * i, *row) for i, row in enumerate(records))
    body = head + lines + hashlib.sha256(bytes(len(records) * 32)).digest()
    return body + hashlib.sha256(body).digest()


class DeliveryTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name).resolve()
        self.out = self.root / "staging"
        self.path = self.root / "personal-file-name.mrg"
        ref = Reference(2026, "0" * 64, 111, None, "src_test", ("proc_test",))
        scoped = patch("gazette_scope.selection", return_value={5300: [ref], 5302: [ref]})
        scoped.start()
        self.addCleanup(scoped.stop)
        self.valid = index([(20261222, 111, 1, 3), (20261222, 111, 2, 3)])
        self.path.write_bytes(self.valid)

    def test_only_the_manifest_and_the_index_are_staged(self):
        key = packs.stage(self.path, [], self.out)
        self.assertEqual(key, packs.stage(self.path, [], self.out))
        directory = self.out / key
        raw = (directory / "index/delivery.json").read_bytes()
        self.assertEqual(key, hashlib.sha256(raw).hexdigest())
        self.assertNotIn(self.path.name.encode(), raw)
        entry = json.loads(raw)["content"][0]
        self.assertEqual("laws", entry["id"])
        self.assertEqual(["mr_laws_1"], [part["pack"] for part in entry["parts"]])
        staged = directory / "mr_laws_1/src/main/assets/mr_laws_1.bin"
        self.assertEqual(self.valid, staged.read_bytes())
        self.assertEqual(2, sum(p.is_file() for p in directory.rglob("*")))
        staged.write_bytes(b"X" + self.valid[1:])
        with self.assertRaises(ValueError):
            packs.stage(self.path, [], self.out)

    def test_damaged_and_inconsistent_indices_never_activate(self):
        for raw in (self.valid[:-1], self.valid + b"X", self.valid[:-32] + bytes(32), index([]),
                    index([(20261228, 1, 1, 1)]), index([(20261222, 1, 2, 1)]),
                    index([(20261220, 1, 1, 2), (20261221, 1, 2, 2)]),
                    index([(20261220, 1, 1, 2), (20261220, 1, 1, 2)])):
            self.path.write_bytes(raw)
            with self.assertRaises(ValueError):
                packs.stage(self.path, [], self.out)
            self.assertFalse(self.out.exists())

    def test_staged_laws_must_still_match_at_bundle_verification(self):
        manifest = self.out / packs.stage(self.path, [], self.out) / "index/delivery.json"
        rows = verify.validate_index(manifest.read_bytes())
        payload = io.BytesIO()
        with zipfile.ZipFile(payload, "w") as archive:
            archive.writestr("mr_laws_1/assets/mr_laws_1.bin", self.valid)
            archive.writestr("mr_laws_1/assets.pb", b"")
            archive.writestr("mr_laws_1/manifest/AndroidManifest.xml", b"")
        with patch("gazette_scope.selection", return_value={}), zipfile.ZipFile(payload) as archive:
            with self.assertRaises(ValueError):
                verify.verify_data(archive, rows)
            with self.assertRaises(ValueError):
                packs.stage(self.path, [], self.out)

    def test_unknown_models_and_duplicate_entries_are_rejected(self):
        with self.assertRaises(ValueError):
            packs.stage(None, [self.path], self.out)
        with patch.object(packs, "known_models", return_value={len(self.valid): ("e2b", "0" * 64)}):
            with self.assertRaises(ValueError):
                packs.stage(None, [self.path] * 2, self.out)
            with self.assertRaises(ValueError):
                packs.stage(None, [self.path], self.out)
        self.assertFalse(list(self.out.iterdir()))

    def test_delivery_inspection_binds_order_bytes_and_member_list(self):
        manifest = self.out / packs.stage(self.path, [], self.out) / "index/delivery.json"
        rows = verify.validate_index(manifest.read_bytes())
        name = "mr_laws_1"
        for data, extra in ((self.valid, False), (self.valid, True), (self.valid[::-1], False)):
            output = io.BytesIO()
            with zipfile.ZipFile(output, "w") as archive:
                archive.writestr(f"{name}/assets/{name}.bin", data)
                archive.writestr(f"{name}/assets.pb", b"")
                archive.writestr(f"{name}/manifest/AndroidManifest.xml", b"")
                if extra:
                    archive.writestr(f"{name}/dex/classes.dex", b"")
            with zipfile.ZipFile(output) as archive:
                if extra or data != self.valid:
                    with self.assertRaises(ValueError):
                        verify.verify_data(archive, rows)
                else:
                    self.assertEqual({name}, verify.verify_data(archive, rows))
        changed = json.loads(manifest.read_bytes())
        changed["content"][0]["parts"][0]["pack"] = "../asset"
        with self.assertRaises(ValueError):
            verify.validate_index(json.dumps(changed).encode())

    def test_wrong_delivery_modes_and_extra_permissions_are_rejected(self):
        head = ('<manifest package="app" split="mr_laws_1" '
                'xmlns:dist="http://schemas.android.com/apk/distribution" '
                'xmlns:android="http://schemas.android.com/apk/res/android">')
        body = ('<dist:module dist:type="asset-pack"><dist:delivery>'
                '<dist:on-demand/></dist:delivery></dist:module></manifest>')
        verify.verify_delivery((head + body).encode(), "mr_laws_1", "app")
        for changed in (
            head + body.replace("on-demand", "install-time"),
            head + body.replace("on-demand", "fast-follow"),
            head + body.replace("asset-pack", "something"),
            head + '<uses-permission android:name="android.permission.CAMERA"/>' + body,
        ):
            with self.assertRaises(ValueError):
                verify.verify_delivery(changed.encode(), "mr_laws_1", "app")

    def test_chunks_are_ordered_complete_and_individually_bound(self):
        raw = b"abc123456"
        digest = hashlib.sha256(raw).hexdigest()
        with patch.object(packs, "PART_SIZE", 4):
            record = packs.put_parts(io.BytesIO(raw), len(raw), digest, "e4b", self.out)
            self.assertEqual([4, 4, 1], [part["bytes"] for part in record["parts"]])
            joined = bytearray()
            for part in record["parts"]:
                pack = part["pack"]
                chunk = (self.out / pack / "src/main/assets" / (pack + ".bin")).read_bytes()
                self.assertEqual(part["sha256"], hashlib.sha256(chunk).hexdigest())
                joined.extend(chunk)
            self.assertEqual(raw, joined)
            for i, bad in enumerate((raw[:-1], raw + b"X", raw[::-1])):
                with self.assertRaises(ValueError):
                    packs.put_parts(io.BytesIO(bad), len(raw), digest, "e4b", self.out / str(i))


if __name__ == "__main__":
    unittest.main()
