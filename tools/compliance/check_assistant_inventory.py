"""Verify the bundled notices against the locked assistant graph inside an APK or AAB."""
from argparse import ArgumentParser
import json
from pathlib import Path
from zipfile import ZipFile

from check_release_bundle import require, verify_notices
from generate_sbom import APP, LICENSES, evaluation, graph


def verify(archive: ZipFile, play: bool, prefix: str = "base/assets/") -> None:
    folder, lock = ("play", APP.parent / "conversation/gradle.lockfile") if play else (
        "bundledEngine", APP / "gradle.lockfile")
    expected = evaluation()[APP / f"src/{folder}/assets/open_source_licenses.txt"].encode()
    require(archive.read(prefix + "open_source_licenses.txt") == expected, "Wrong dependency inventory")
    records = json.loads((LICENSES / "embedded-notices.json").read_bytes())
    runtime = graph(lock, "assistantRuntimeClasspath")
    verify_notices(archive, {k: v for k, v in records.items() if k in runtime}, prefix + "notices/")


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, required=True)
    with ZipFile(parser.parse_args().apk) as artifact:
        verify(artifact, play=False, prefix="assets/")
    print("Verified local assistant license inventory and publisher notices")
