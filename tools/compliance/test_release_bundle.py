"""Exercise release checks with synthetic manifests and Android Gradle Plugin metadata."""
from datetime import date, datetime, timezone
import hashlib
import io
from pathlib import Path
from tempfile import TemporaryDirectory
import zipfile
import unittest
from xml.etree import ElementTree as ET

if __package__:
    from . import check_release_bundle as check
    from .production import review_gaps
else:
    import check_release_bundle as check
    from production import review_gaps


def repository(revision):
    return b'repositories { system: GIT local_root_path: "$PROJECT_DIR" revision: "' + revision + b'" }'


def manifest(permissions):
    key = check.ANDROID
    root = ET.Element("manifest", package="gr.myrights.app")
    ET.SubElement(root, "uses-feature", {key + "name": "android.hardware.microphone", key + "required": "false"})
    ET.SubElement(root, "uses-sdk", {key + "minSdkVersion": "26", key + "targetSdkVersion": "37"})
    app = ET.SubElement(root, "application", {key + "allowBackup": "false"})
    for flag, value in check.PRIVACY_FLAGS.items():
        ET.SubElement(app, "meta-data", {key + "name": flag, key + "value": value})
    for permission in permissions:
        ET.SubElement(root, "uses-permission", {key + "name": permission})
    return root


class ReleaseBundleTest(unittest.TestCase):
    def test_release_excludes_private_law_index_even_when_present_in_source_assets(self):
        for name, data in [
            ("base/assets/snapshot.MRG", b"truncated"),
            ("base/assets/readings/renamed.dat", b"MRGFEK1\nexample"),
            ("base/res/raw/law_index", b"MRGFEK2\nexample"),
            ("base/assets/VerifiedLaws.csv", b"example"),
            ("base/assets/LawsGR.sqlite3-wal", b"example"),
        ]:
            with self.subTest(name=name), zipfile.ZipFile(io.BytesIO(), "w") as archive:
                archive.writestr("base/assets/catalog.json", b"{}")
                check.verify_no_gazette(archive)
                archive.writestr(name, data)
                with self.assertRaisesRegex(SystemExit, "Private"):
                    check.verify_no_gazette(archive)

    def test_reporting_requires_explicit_build_and_no_automatic_initialization(self):
        permissions = check.PERMISSIONS | {check.INTERNET_PERMISSION}
        check.verify_manifest(ET.tostring(manifest(permissions)), reporting=True)
        with self.assertRaises(SystemExit):
            check.verify_manifest(ET.tostring(manifest(check.PERMISSIONS)), reporting=True)
        for flag, value in check.PRIVACY_FLAGS.items():
            root = manifest(permissions)
            entry = next(item for item in root.iter("meta-data") if item.get(check.ANDROID + "name") == flag)
            entry.set(check.ANDROID + "value", "false" if value == "true" else "true")
            with self.assertRaises(SystemExit):
                check.verify_manifest(ET.tostring(root), reporting=True)
        root = manifest(permissions)
        ET.SubElement(root.find("application"), "provider",
                      {check.ANDROID + "name": "com.google.firebase.provider.FirebaseInitProvider"})
        with self.assertRaises(SystemExit):
            check.verify_manifest(ET.tostring(root), reporting=True)

    def test_offline_build_rejects_reporting_components_even_without_internet(self):
        for kind in ("service", "provider", "meta-data", "receiver"):
            root = manifest(check.PERMISSIONS)
            ET.SubElement(root.find("application"), kind,
                          {check.ANDROID + "name": "com.google.firebase.sessions.SessionLifecycleService"})
            with self.assertRaisesRegex(SystemExit, "Firebase component"):
                check.verify_manifest(ET.tostring(root))

    def test_play_crash_mapping(self):
        def check_map(data):
            with zipfile.ZipFile(io.BytesIO(), "w") as archive:
                if data is not None:
                    archive.writestr(check.PLAY_MAPPING, data)
                check.verify_play_mapping(archive)

        body = b"example.Screen -> a:\n" * 14000
        prefix = b"# compiler: R8\n# pg_map_hash: SHA-256 "
        header = prefix + hashlib.sha256(body).hexdigest().encode() + b"\n"
        check_map(header + body)
        for invalid in (None, b"", body, header + body[:-1], header + body + b"x",
                        b"# compiler: R8\n" + body,
                        prefix + hashlib.sha256(b"").hexdigest().encode() + b"\n"):
            with self.assertRaises(SystemExit):
                check_map(invalid)

    def test_only_one_matching_checkout(self):
        for size in (40, 64):
            revision = b"a" * size
            metadata = repository(revision)
            check.verify_revision(metadata, revision)
            for stale in (b"", repository(b"b" * size), metadata + metadata,
                          metadata.replace(b"$PROJECT_DIR", b"unrelated")):
                with self.assertRaises(SystemExit):
                    check.verify_revision(stale, revision)
        with self.assertRaises(SystemExit):
            check.verify_revision(repository(b"abc"), b"abc")

    def test_preview_and_release_require_their_own_current_metadata(self):
        head = b"c" * 64
        marker = "META-INF/version-control-info.textproto"
        for apk in (True, False):
            path = marker if apk else "base/root/" + marker
            with zipfile.ZipFile(io.BytesIO(), "w") as archive:
                with self.assertRaises(SystemExit):
                    check.verify_build_source(archive, head, apk=apk)
                archive.writestr(path, repository(head))
                check.verify_build_source(archive, head, apk=apk)
                for other, kind in [(b"d" * 64, apk), (head, not apk)]:
                    with self.assertRaises(SystemExit):
                        check.verify_build_source(archive, other, apk=kind)
                archive.writestr("extra/" + marker, repository(head))
                with self.assertRaises(SystemExit):
                    check.verify_build_source(archive, head, apk=apk)

    def test_assistant_needs_the_current_guide_and_every_language(self):
        with TemporaryDirectory() as root:
            assets = Path(root) / "assets"
            (assets / "languages").mkdir(parents=True)
            data = ("catalog.json", "catalog_manifest.json", "languages/ro.json", "languages/tr.json")
            with zipfile.ZipFile(io.BytesIO(), "w") as archive:
                for name in data:
                    (assets / name).write_bytes(b"v2")
                for name in data:
                    with self.assertRaises(SystemExit):
                        check.verify_assistant_content(archive, assets)
                    archive.writestr("assets/" + name, b"v2")
                check.verify_assistant_content(archive, assets)
                for name in data:
                    (assets / name).write_bytes(b"v3")
                    with self.assertRaises(SystemExit):
                        check.verify_assistant_content(archive, assets)
                    (assets / name).write_bytes(b"v2")
                archive.writestr("assets/languages/old.json", b"v1")
                with self.assertRaises(SystemExit):
                    check.verify_assistant_content(archive, assets)

    def test_publisher_text_and_menu_must_match(self):
        digest = hashlib.sha256(b"example").hexdigest()
        records = {name: {"notice_sha256": digest} for name in ("b", "a")}
        index = f"a\t{digest}.txt\nb\t{digest}.txt\n".encode()

        class Files(dict):
            namelist = dict.keys
            read = dict.__getitem__

        data = Files({"index.tsv": index, digest + ".txt": b"example"})
        self.assertEqual(len(check.verify_notices(data, records, "")), 2)
        for files in (Files(), Files(data, extra=b""), Files(data, **{"index.tsv": index[:-1]}),
                      Files(data, **{digest + ".txt": b"incomplete"})):
            with self.assertRaises(SystemExit):
                check.verify_notices(files, records, "")

    def test_maps_configuration_requires_review(self):
        document = manifest(check.PERMISSIONS)
        ET.SubElement(document.find("application"), "meta-data", {check.ANDROID + "name": "com.google.android.geo.API_KEY"})
        with self.assertRaises(SystemExit):
            check.verify_manifest(ET.tostring(document))

    def test_only_current_reviewed_catalog_passes_production_metadata(self):
        day = date(2026, 12, 27)
        now = datetime(2026, 12, 26, 23, tzinfo=timezone.utc)
        record = dict(id="fixture", review_status="reviewed", next_review="2026-12-28", source_ids=["fixture"])
        catalog = dict(status="reviewed", created_at="2026-12-26T00:00:00Z", expires_at="2027-01-01T00:00:00Z",
                       sources=[record], procedures=[record], templates=[record])
        self.assertEqual(review_gaps(catalog, day, now), [])
        for change in (dict(status="draft"), dict(templates=[dict(record, review_status="draft")]),
                       dict(sources=[dict(record, effective_to=day.isoformat())]),
                       dict(procedures=[dict(record, next_review=day.isoformat())]),
                       dict(sources=[]), dict(expires_at=now.isoformat())):
            with self.subTest(change=change):
                self.assertTrue(review_gaps(catalog | change, day, now))

    def test_exact_permission_inventory(self):
        check.verify_manifest(ET.tostring(manifest(check.PERMISSIONS)))
        for permissions in (check.PERMISSIONS - {"com.android.vending.BILLING"},
                            check.PERMISSIONS | {check.INTERNET_PERMISSION},
                            check.PERMISSIONS | {"android.permission.CAMERA"}):
            with self.assertRaises(SystemExit):
                check.verify_manifest(ET.tostring(manifest(permissions)))
        required = manifest(check.PERMISSIONS)
        required.find("uses-feature").set(check.ANDROID + "required", "true")
        with self.assertRaises(SystemExit):
            check.verify_manifest(ET.tostring(required))
        extra = manifest(check.PERMISSIONS)
        ET.SubElement(extra, "uses-permission-sdk-23", {check.ANDROID + "name": "android.permission.READ_CONTACTS"})
        with self.assertRaises(SystemExit):
            check.verify_manifest(ET.tostring(extra))


if __name__ == "__main__":
    unittest.main()
