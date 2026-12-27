"""Check a locally built release AAB against the selected checkout. No upload or signing."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET
import zipfile

if __package__:
    from .check_all import INTERNET_PERMISSION
else:
    from check_all import INTERNET_PERMISSION

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "apps/android/app"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(message)


def verify_manifest(document: bytes) -> None:
    root = ET.fromstring(document)
    application = root.find("application")
    sdk = root.find("uses-sdk")
    if application is None or sdk is None:
        raise SystemExit("Missing application or SDK declaration")
    require(root.get("package") == "gr.myrights.app", "Unexpected package")
    require(sdk.get(ANDROID + "minSdkVersion") == "26", "Minimum SDK changed")
    require(sdk.get(ANDROID + "targetSdkVersion") == "37", "Target SDK changed")
    require(application.get(ANDROID + "allowBackup") == "false", "Backup must be explicitly disabled")
    require(application.get(ANDROID + "debuggable", "false") == "false", "Debuggable release")
    for item in root:
        if item.tag.startswith("uses-permission"):
            require(item.get(ANDROID + "name") != INTERNET_PERMISSION, "Internet permission present")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bundletool", required=True, type=Path, help="Local verified bundletool JAR")
    parser.add_argument("--bundle", type=Path, default=APP / "build/outputs/bundle/release/app-release.aab")
    args = parser.parse_args()
    base = ["java", "-Xmx384m", "-jar", str(args.bundletool)]
    target = "--bundle=" + str(args.bundle)
    subprocess.run(base + ["validate", target], check=True, stdout=subprocess.DEVNULL)
    manifest = subprocess.check_output(base + ["dump", "manifest", target, "--module=base"])
    verify_manifest(manifest)
    with zipfile.ZipFile(args.bundle) as bundle:
        names = bundle.namelist()
        require(len(names) == len(set(names)), "Duplicate bundle entries")
        require([name for name in names if name.endswith("/manifest/AndroidManifest.xml")] ==
                ["base/manifest/AndroidManifest.xml"], "Review every module before accepting a multi-module app")
        expected = {p.relative_to(APP / "src/main/assets").as_posix()
                    for p in (APP / "src/main/assets").rglob("*") if p.is_file()}
        packaged = {name.removeprefix("base/assets/") for name in names
                    if name.startswith("base/assets/") and not name.endswith("/")}
        require(packaged == expected, "Review missing or unexpected release assets")
        for filename in sorted(expected):
            data = bundle.read("base/assets/" + filename)
            require(data == (APP / "src/main/assets" / filename).read_bytes(), "Asset differs: " + filename)
        catalog = bundle.read("base/assets/catalog.json")
        meta = json.loads(bundle.read("base/assets/catalog_manifest.json"))
        require(meta["size"] == len(catalog) and meta["sha256"] == hashlib.sha256(catalog).hexdigest(),
                "Catalog manifest mismatch")
        require(meta["catalog_version"] == json.loads(catalog)["catalog_version"], "Catalog version mismatch")
    with args.bundle.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    print(f"Bundle checks passed. SHA-256 {digest}")
    print(f"Catalog {meta['catalog_version']} ({json.loads(catalog)['status']}). Signing and legal approval are separate.")


if __name__ == "__main__":
    main()
