"""Check the final assistant manifest and its independently extracted permissions."""

from pathlib import Path
import argparse
import re

from check_release_bundle import PERMISSIONS, require, verify_manifest


def verify(lines: list[str]) -> None:
    package = "gr.myrights.app"
    require(lines and lines[0] == f"package: {package}", "Unexpected assistant package")
    actual = set()
    for line in lines[1:]:
        if line.startswith("uses-permission"):
            match = re.fullmatch(r"uses-permission: name='([^']+)'", line)
            if not match:
                raise SystemExit("Unexpected permission declaration")
            actual.add(match.group(1))
    require(PERMISSIONS == actual, "Assistant permissions differ from the offline inventory")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("permissions", type=Path)
    parser.add_argument("manifest", type=Path, help="Output of apkanalyzer manifest print")
    args = parser.parse_args()
    verify(args.permissions.read_text(encoding="utf-8").splitlines())
    verify_manifest(args.manifest.read_bytes())
