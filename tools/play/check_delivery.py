#!/usr/bin/env python3
"""Check an actual private local-testing bundle. This is never release authorization."""
from __future__ import annotations

import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "compliance"))
from check_release_bundle import ANDROID, PERMISSIONS
from check_assistant_inventory import verify as verify_inventory
from native_layout import BASE, GENERATION, RUNTIME, verify_config, verify_elf
from stage_delivery import PART_SIZE, known_models
from gazette_scope import ENTRY, HEADER, MAX_INDEX, validate

DIST = "{http://schemas.android.com/apk/distribution}"
ABIS = {"arm64-v8a", "armeabi-v7a", "x86_64"}


def check(condition, message):
    if not condition:
        raise ValueError(message)


def digest(value: bytes) -> str:
    return hashlib.sha256(value).hexdigest()


def validate_index(raw: bytes) -> list:
    check(0 < len(raw) <= 8192, "Unexpected delivery manifest length")
    index = json.loads(raw)
    check(set(index) == {"version", "content"} and index["version"] == 1, "Unknown delivery manifest")
    rows = index["content"]
    check(isinstance(rows, list) and 1 <= len(rows) <= 3, "Missing content")
    check(len({row["id"] for row in rows}) == len(rows), "Repeated delivery item")
    models = known_models()
    for row in rows:
        kind, size, full, parts = (row[key] for key in ("id", "bytes", "sha256", "parts"))
        check(len(row) == 4 and type(size) is int and re.fullmatch("[a-f0-9]{64}", full), "Invalid row")
        if kind == "laws":
            check(94 <= size <= MAX_INDEX and (size - HEADER.size - 64) % ENTRY.size == 0, "Invalid Gazette size")
        else:
            check(models.get(size) == (kind, full), "Wrong model or runtime")
        check(len(parts) == (size + PART_SIZE - 1) // PART_SIZE, "Unexpected pack count")
        for i, part in enumerate(parts):
            check(len(part) == 3 and part["pack"] == f"mr_{kind}_{i + 1}", "Incorrect pack order")
            check(part["bytes"] == min(PART_SIZE, size - PART_SIZE * i), "Invalid pack size")
            check(re.fullmatch("[a-f0-9]{64}", part["sha256"]), "Invalid part fingerprint")
    return rows


def verify_data(archive: zipfile.ZipFile, rows: list) -> set[str]:
    expected = set()
    for row in rows:
        full = hashlib.sha256()
        for part in row["parts"]:
            name = part["pack"]
            expected.add(name)
            location = f"{name}/assets/{name}.bin"
            check({p for p in archive.namelist() if p.startswith(name + "/")} == {
                location, name + "/manifest/AndroidManifest.xml", name + "/assets.pb"
            }, "Data pack includes something other than its declared payload")
            info = archive.getinfo(location)
            check(info.file_size == part["bytes"] and info.compress_size < 1_500_000_000, "Pack size changed")
            if row["id"] == "laws":
                check(0 < info.file_size <= MAX_INDEX, "Invalid law index size")
                validate(archive.read(info))
            checksum = hashlib.sha256()
            with archive.open(info) as inp:
                while block := inp.read(1024 * 1024):
                    checksum.update(block)
                    full.update(block)
            check(checksum.hexdigest() == part["sha256"], "Pack bytes changed")
        check(full.hexdigest() == row["sha256"], "Joined content differs from manifest")
    return expected


def verify_code(archive: zipfile.ZipFile) -> None:
    native = {f"base/lib/{abi}/{name}" for abi in ABIS for name in BASE}
    native.update(f"conversation/lib/{abi}/{name}" for abi in ABIS for name in RUNTIME | GENERATION
                  if abi != "armeabi-v7a" or name != "liblitertlm_jni.so")
    actual = {name for name in archive.namelist() if name.endswith(".so")}
    check(native == actual, "Native runtime has moved, is missing or changed")
    for path in native:
        with archive.open(path) as stream:
            verify_elf(stream, archive.getinfo(path).file_size, path.split("/")[2])
    check("conversation/dex/classes.dex" in archive.namelist(), "No on-demand conversation code")
    for name in archive.namelist():
        check(not name.lower().endswith((".mrg", ".litertlm", ".gguf")), "Loose evaluation file")
        if name.startswith(("base/", "conversation/")) and ("/assets/" in name or "/res/raw" in name):
            check(archive.getinfo(name).file_size < 32_000_000, "Large file in a code module")
            with archive.open(name) as stream:
                check(stream.read(6) != b"MRGFEK", "Gazette must be on demand")


def verify_delivery(document: bytes, module: str, package: str) -> None:
    root = ET.fromstring(document)
    check(root.get("package") == package, "Wrong application ID")
    permissions = {child.get(ANDROID + "name") for child in root if child.tag.startswith("uses-permission")}
    if module == "base":
        expected = {p.replace("gr.myrights.app.", package + ".") for p in PERMISSIONS}
        check(permissions == expected | {"android.permission.FOREGROUND_SERVICE_DATA_SYNC"},
              "Play base permission inventory changed")
        application = root.find("application")
        check(application.get(ANDROID + "allowBackup") == "false", "Backup unexpectedly enabled")
        check(application.get(ANDROID + "usesCleartextTraffic") != "true", "Cleartext enabled")
        return
    check(not permissions and root.get("split") == module, "Unexpected permission or module name")
    config = root.find(DIST + "module")
    delivery = config.find(DIST + "delivery")
    check([node.tag for node in delivery] == [DIST + "on-demand"], "Module must be on demand")
    if module == "conversation":
        check(root.get(ANDROID + "isFeatureSplit") == "true", "Missing dynamic feature flag")
        check(config.find(DIST + "fusing").get(DIST + "include") == "false", "Engine must stay optional")
    else:
        check(config.get(DIST + "type") == "asset-pack", "Wrong data module type")


def verify_bundle(bundle: Path, tool: Path, profile: str, selection: str) -> None:
    def dump(kind, *args):
        return subprocess.check_output(["java", "-Dfile.encoding=UTF-8", "-Xmx1g", "-XX:ActiveProcessorCount=2", "-jar", str(tool),
                                        "dump", kind, "--bundle=" + str(bundle), *args], timeout=300)

    with zipfile.ZipFile(bundle) as archive:
        names = archive.namelist()
        check(max(Counter(names).values()) == 1, "Duplicate file in bundle")
        index = "base/assets/delivery.json"
        if selection == "true":
            check(index not in names, "Unexpected private data")
            rows = []
        else:
            check(archive.getinfo(index).file_size <= 8192, "Delivery manifest too large")
            raw = archive.read(index)
            check(digest(raw) == selection, "Wrong private delivery selection")
            rows = validate_index(raw)
        expected = verify_data(archive, rows) | {"base", "conversation"}
        modules = {p.split("/")[0] for p in names if "/" in p} - {"BUNDLE-METADATA", "META-INF"}
        check(expected == modules, "Unexpected or missing module")
        verify_code(archive)
        verify_inventory(archive, play=True)
    verify_config(dump("config"))
    package = "gr.myrights.app.debug" if profile == "debug" else "gr.myrights.app"
    for module in sorted(modules):
        verify_delivery(dump("manifest", "--module=" + module), module, package)
    print(f"Checked {len(modules)} modules, {len(rows)} data items, {len(ABIS)} ABIs. Private evaluation only.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bundle", type=Path, required=True)
    parser.add_argument("--bundletool", type=Path, required=True)
    parser.add_argument("--profile", choices=["debug", "assistant"], required=True)
    parser.add_argument("--selection", required=True, help="The exact myrightsPlayDelivery property")
    arguments = parser.parse_args()
    verify_bundle(arguments.bundle, arguments.bundletool, arguments.profile, arguments.selection)
