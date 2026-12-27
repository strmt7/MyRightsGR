"""Compare aapt2's assistant permission dump to the reviewed offline inventory."""

from pathlib import Path
import re
import sys

from check_release_bundle import PERMISSIONS, require


def verify(lines: list[str]) -> None:
    package = "gr.myrights.app.assistant"
    require(lines and lines[0] == f"package: {package}", "Unexpected assistant package")
    expected = {value.replace("gr.myrights.app.", package + ".") for value in PERMISSIONS}
    actual = set()
    for line in lines[1:]:
        if line.startswith("uses-permission"):
            match = re.fullmatch(r"uses-permission: name='([^']+)'", line)
            if not match:
                raise SystemExit("Unexpected permission declaration")
            actual.add(match.group(1))
    require(expected == actual, "Assistant permissions differ from the offline inventory")


if __name__ == "__main__":
    verify(Path(sys.argv[1]).read_text(encoding="utf-8").splitlines())
