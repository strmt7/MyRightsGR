"""Check a locally built release AAB against the selected checkout. No upload or signing."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET
import zipfile

if __package__:
    from .check_all import INTERNET_PERMISSION
    from .native_layout import verify_archive, verify_config
else:
    from check_all import INTERNET_PERMISSION
    from native_layout import verify_archive, verify_config

ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "apps/android/app"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(message)


# Includes WorkManager, Billing and the app's AndroidX receiver protection.
# Require deliberate review when the merged manifest changes, even via a library.
PERMISSIONS = {
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.RECORD_AUDIO",
    "android.permission.WAKE_LOCK",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.FOREGROUND_SERVICE",
    "com.android.vending.BILLING",
    "gr.myrights.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}


def verify_no_gazette(bundle: zipfile.ZipFile) -> None:
    """The source tree and the bundle could both contain a private index."""
    for name in bundle.namelist():
        leaf = name.rsplit("/", 1)[-1].casefold()
        require(not (leaf.endswith(".mrg") or leaf == "verifiedlaws.csv" or leaf.startswith("lawsgr.sqlite3")),
                "Private archive file in release")
        if leaf and ("/assets/" in name or "/res/raw" in name):
            with bundle.open(name) as stream:
                require(stream.read(6) != b"MRGFEK", "Private Gazette index in release")


def verify_revision(metadata: bytes, head: bytes) -> None:
    require(re.fullmatch(rb"(?:[a-f0-9]{40}|[a-f0-9]{64})", head) is not None, "Invalid source revision")
    expected = (b'repositories { system: GIT local_root_path: "$PROJECT_DIR" revision: "' + head + b'" }')
    require(b" ".join(metadata.split()) == expected, "Artifact must identify only the current Git revision")


def clean_revision() -> bytes:
    require(not subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT),
            "Check the artifact from a clean working tree")
    return subprocess.check_output(["git", "rev-parse", "--verify", "HEAD"], cwd=ROOT).strip()


def verify_build_source(archive: zipfile.ZipFile, head: bytes, *, apk: bool) -> None:
    marker = "META-INF/version-control-info.textproto"
    path = marker if apk else "base/root/" + marker
    matches = [name for name in archive.namelist() if name.endswith(marker)]
    require(matches == [path], "Missing or ambiguous source revision")
    require(archive.getinfo(path).file_size <= 1024, "Unexpected source revision record")
    verify_revision(archive.read(path), head)


def verify_assistant_content(archive: zipfile.ZipFile, assets: Path) -> None:
    # The assistant has its own license overlay, checked against its dependency graph.
    files = [assets / name for name in ("catalog.json", "catalog_manifest.json")]
    files.extend(sorted((assets / "languages").glob("*.json")))
    expected = {"assets/" + p.relative_to(assets).as_posix(): p for p in files}
    names = archive.namelist()
    require(len(names) == len(set(names)), "Duplicate assistant entries")
    actual = {name for name in names if name.startswith(("assets/catalog", "assets/languages/"))
              and not name.endswith("/")}
    require(len(files) > 2 and actual == expected.keys(), "Unexpected assistant catalog or language inventory")
    for name, file in expected.items():
        require(archive.getinfo(name).file_size == file.stat().st_size and archive.read(name) == file.read_bytes(),
                f"Assistant content differs from checkout: {name}")


PRIVACY_FLAGS = {
    "firebase_crashlytics_collection_enabled": "false",
    "firebase_data_collection_default_enabled": "false",
    "firebase_sessions_enabled": "false",
    "firebase_analytics_collection_deactivated": "true",
}


def verify_manifest(document: bytes, reporting: bool = False) -> None:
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
    for flag, value in PRIVACY_FLAGS.items():
        values = [tag.get(ANDROID + "value") for tag in application.findall("meta-data")
                  if tag.get(ANDROID + "name") == flag]
        require(values == [value], "Missing or unsafe reporting default: " + flag)
    if not reporting:
        for element in application.iter():
            name = element.get(ANDROID + "name", "")
            require(not name.startswith("com.google.firebase."), "Firebase component in offline build")
    for provider in application.iter("provider"):
        require(provider.get(ANDROID + "name") != "com.google.firebase.provider.FirebaseInitProvider",
                "Firebase cannot start before consent")
    for element in application.iter("meta-data"):
        require(element.get(ANDROID + "name") not in {"com.google.android.geo.API_KEY",
                                                     "com.google.android.maps.v2.API_KEY"},
                "Review Google Maps billing before configuring a key")
    microphones = [feature for feature in root.findall("uses-feature")
                   if feature.get(ANDROID + "name") == "android.hardware.microphone"]
    require(len(microphones) == 1 and microphones[0].get(ANDROID + "required") == "false",
            "Dictation must remain optional on devices without microphones")
    expected = PERMISSIONS | ({INTERNET_PERMISSION} if reporting else set())
    permissions = set()
    for item in root:
        if item.tag.startswith("uses-permission"):
            name = item.get(ANDROID + "name")
            require(name in expected, "Review unexpected permission")
            permissions.add(name)
    require(permissions == expected, "Expected release permissions changed")


def verify_notices(bundle, records: dict, prefix: str = "base/assets/notices/") -> set[str]:
    """Bind the on-device document menu and the complete notice bytes to publisher evidence."""
    index = "".join(f"{coordinate}\t{item['notice_sha256']}.txt\n"
                    for coordinate, item in sorted(records.items()))
    paths = {f"{item['notice_sha256']}.txt" for item in records.values()}
    require(bool(paths), "Publisher notices missing")
    names = {path.removeprefix(prefix) for path in bundle.namelist() if path.startswith(prefix)}
    require(names == paths | {"index.tsv"}, "Missing or unexpected publisher notices")
    require(bundle.read(prefix + "index.tsv") == index.encode(), "Notice menu differs from inventory")
    for path in paths:
        require(hashlib.sha256(bundle.read(prefix + path)).hexdigest() == path[:-4],
                "Publisher notice text changed")
    return {"notices/" + path for path in names}


PLAY_MAPPING = "BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map"


def verify_play_mapping(bundle: zipfile.ZipFile) -> None:
    """Check the R8 mapping format produced by the pinned Android Gradle plugin."""
    require(PLAY_MAPPING in bundle.namelist(), "Missing Google Play crash mapping")
    with bundle.open(PLAY_MAPPING) as stream:
        require(stream.readline(256).strip() == b"# compiler: R8", "Expected an R8 mapping")
        # R8 hashes the body following the hash line. Stream it rather than
        # materializing tens of megabytes of internal symbols in CI.
        for _ in range(32):
            line = stream.readline(4096)
            if not line.startswith(b"# "):
                break
            match = re.fullmatch(rb"# pg_map_hash: SHA-256 ([0-9a-f]{64})", line.strip())
            if match:
                first = stream.read(256 * 1024)
                require(bool(first), "Empty R8 mapping")
                digest = hashlib.sha256(first)
                while chunk := stream.read(256 * 1024):
                    digest.update(chunk)
                require(digest.hexdigest().encode() == match[1], "Play crash mapping hash mismatch")
                return
    raise SystemExit("Missing R8 mapping hash. Check the build tools and mapping format.")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bundletool", required=True, type=Path, help="Local verified bundletool JAR")
    parser.add_argument("--bundle", type=Path, default=APP / "build/outputs/bundle/release/app-release.aab")
    parser.add_argument("--firebase", action="store_true", help="Expect the separately configured reporting build")
    parser.add_argument("--production", action="store_true", help="Require additional launch evidence")
    parser.add_argument("--upload-certificate-sha256", help="Expected Play upload certificate fingerprint")
    parser.add_argument("--catalog-public-key", type=Path, help="Independent Ed25519 public key (PEM)")
    args = parser.parse_args()
    if not args.production and (args.upload_certificate_sha256 or args.catalog_public_key):
        parser.error("Use --production to check launch evidence")
    head = clean_revision()
    base = ["java", "-Xmx384m", "-jar", str(args.bundletool)]
    target = "--bundle=" + str(args.bundle)
    subprocess.run(base + ["validate", target], check=True, stdout=subprocess.DEVNULL)
    manifest = subprocess.check_output(base + ["dump", "manifest", target, "--module=base"])
    verify_manifest(manifest, reporting=args.firebase)
    verify_config(subprocess.check_output(base + ["dump", "config", target]))
    with zipfile.ZipFile(args.bundle) as bundle:
        names = bundle.namelist()
        require(len(names) == len(set(names)), "Duplicate bundle entries")
        require([name for name in names if name.endswith("/manifest/AndroidManifest.xml")] ==
                ["base/manifest/AndroidManifest.xml"], "Review every module before accepting a multi-module app")
        verify_no_gazette(bundle)
        verify_play_mapping(bundle)
        print(f"Checked {verify_archive(bundle, assistant=False)} release libraries for 16 KiB pages")
        verify_build_source(bundle, head, apk=False)
        expected = {p.relative_to(APP / "src/main/assets").as_posix()
                    for p in (APP / "src/main/assets").rglob("*") if p.is_file()}
        packaged = {name.removeprefix("base/assets/") for name in names
                    if name.startswith("base/assets/") and not name.endswith("/")}
        lock = APP / ("reporting.lockfile" if args.firebase else "gradle.lockfile")
        graph = {line.partition("=")[0] for line in lock.read_text().splitlines()
                 if "releaseRuntimeClasspath" in line.partition("=")[2].split(",")}
        records = json.loads((ROOT / "licenses/embedded-notices.json").read_bytes())
        notices = verify_notices(bundle, {key: item for key, item in records.items() if key in graph})
        require(packaged == expected | notices, "Review missing or unexpected release assets")
        for filename in sorted(expected):
            data = bundle.read("base/assets/" + filename)
            source = "reporting" if args.firebase and filename == "open_source_licenses.txt" else "main"
            require(data == (APP / "src" / source / "assets" / filename).read_bytes(), "Asset differs: " + filename)
        catalog = bundle.read("base/assets/catalog.json")
        meta = json.loads(bundle.read("base/assets/catalog_manifest.json"))
        require(meta["size"] == len(catalog) and meta["sha256"] == hashlib.sha256(catalog).hexdigest(),
                "Catalog manifest mismatch")
        require(meta["catalog_version"] == json.loads(catalog)["catalog_version"], "Catalog version mismatch")
    with args.bundle.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    if args.production:
        if __package__:
            from .production import check_production
        else:
            from production import check_production
        issues = check_production(args, manifest, json.loads(catalog), meta)
        if issues:
            raise SystemExit("Production blocked\n" + "\n".join(f"- {item}" for item in issues))
    print(f"Bundle checks passed for {head.decode()}. SHA-256 {digest}")
    print(f"Catalog {meta['catalog_version']} ({json.loads(catalog)['status']}). Signing and legal approval are separate.")


if __name__ == "__main__":
    main()
