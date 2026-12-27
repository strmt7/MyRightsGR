"""Exercise release checks with synthetic manifests and Android Gradle Plugin metadata."""
import unittest
from xml.etree import ElementTree as ET

if __package__:
    from . import check_release_bundle as check
else:
    import check_release_bundle as check


def repository(revision):
    return b'repositories { system: GIT local_root_path: "$PROJECT_DIR" revision: "' + revision + b'" }'


def manifest(permissions):
    key = check.ANDROID
    root = ET.Element("manifest", package="gr.myrights.app")
    ET.SubElement(root, "uses-sdk", {key + "minSdkVersion": "26", key + "targetSdkVersion": "37"})
    ET.SubElement(root, "application", {key + "allowBackup": "false"})
    for permission in permissions:
        ET.SubElement(root, "uses-permission", {key + "name": permission})
    return root


class ReleaseBundleTest(unittest.TestCase):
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

    def test_exact_permission_inventory(self):
        check.verify_manifest(ET.tostring(manifest(check.PERMISSIONS)))
        for permissions in (check.PERMISSIONS - {"com.android.vending.BILLING"},
                            check.PERMISSIONS | {check.INTERNET_PERMISSION},
                            check.PERMISSIONS | {"android.permission.CAMERA"}):
            with self.assertRaises(SystemExit):
                check.verify_manifest(ET.tostring(manifest(permissions)))
        extra = manifest(check.PERMISSIONS)
        ET.SubElement(extra, "uses-permission-sdk-23", {check.ANDROID + "name": "android.permission.RECORD_AUDIO"})
        with self.assertRaises(SystemExit):
            check.verify_manifest(ET.tostring(extra))


if __name__ == "__main__":
    unittest.main()
