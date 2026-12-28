"""Exercise Android's app-data reset on one explicit disposable emulator.

Install the debug and test APKs first. Never run on a personal installation.
An external driver is required because a successful reset stops instrumentation.
"""
import argparse
import hashlib
from pathlib import Path
import re
import secrets
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET

PACKAGE = "gr.myrights.app.debug"
TEST = "gr.myrights.app.ResetDeviceTest#checkAcrossProcessDeath"
PERMISSION = "android.permission.POST_NOTIFICATIONS"


class Device:
    def __init__(self, serial, name):
        if not re.fullmatch(r"emulator-[0-9]+", serial) or not re.fullmatch(r"[a-zA-Z0-9_.-]+", name):
            raise ValueError("An explicit emulator serial and AVD name are required")
        self.target = ["adb", "-s", serial]
        self.name = name
        self.confirm()
        self.api = int(self.shell("getprop", "ro.build.version.sdk"))
        self.run = secrets.token_hex(16)

    def call(self, *args, timeout=30):
        result = subprocess.run([*self.target, *args], capture_output=True, timeout=timeout)
        if result.returncode:
            raise RuntimeError(f"ADB failed during {args[0]}")
        return result.stdout.decode("utf-8", "replace").strip()

    def shell(self, *args):
        return self.call("shell", *args)

    def confirm(self):
        actual = self.call("emu", "avd", "name").splitlines()
        if (not actual or actual[0] != self.name or self.shell("getprop", "ro.kernel.qemu") != "1"
                or self.shell("getprop", "sys.boot_completed") != "1"):
            raise RuntimeError("Not the selected running emulator")
        if not self.shell("run-as", PACKAGE, "pwd").endswith("/" + PACKAGE):
            raise RuntimeError("No matching debug package")

    def instrument(self, stage):
        self.confirm()
        report = self.call(
            "shell", "am", "instrument", "-w", "-r", "-e", "disposableVault", "true",
            "-e", "resetStage", stage, "-e", "resetRun", self.run, "-e", "class", TEST,
            PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner", timeout=90,
        )
        if "OK (1 test)" not in report or "INSTRUMENTATION_STATUS_CODE: -" in report:
            raise RuntimeError(f"Instrumentation failed or skipped during {stage}")
        print(f"Passed {stage}", flush=True)

    def launch(self):
        self.confirm()
        self.shell("am", "start", "-W", "-n", PACKAGE + "/gr.myrights.app.MainActivity")

    def screen(self):
        raw = self.call("exec-out", "uiautomator", "dump", "/dev/tty")
        start, end = raw.find("<hierarchy"), raw.find("</hierarchy>")
        if start < 0 or end < start:
            return []
        hierarchy = ET.fromstring(raw[start:end + len("</hierarchy>")])
        return [n.attrib for n in hierarchy.iter("node") if n.get("package") == PACKAGE]

    def locate(self, labels, scroll=False):
        for _ in range(7):
            nodes = self.screen()
            candidates = [n for n in nodes if n.get("text") in labels or n.get("content-desc") in labels]
            if len(candidates) == 1 and candidates[0].get("enabled") == "true":
                return candidates[0]
            if scroll:
                areas = [n for n in nodes if n.get("scrollable") == "true"]
                if len(areas) == 1:
                    left, top, right, bottom = bounds(areas[0])
                    x = (left + right) // 2
                    gap = (bottom - top) // 5
                    self.shell("input", "swipe", str(x), str(bottom - gap), str(x), str(top + gap), "350")
            time.sleep(0.35)
        raise RuntimeError("Could not uniquely locate " + labels[-1])

    def tap(self, *labels, scroll=False):
        node = self.locate(labels, scroll)
        left, top, right, bottom = bounds(node)
        self.confirm()
        windows = self.shell("dumpsys", "window")
        focus = [line for line in windows.splitlines() if "mCurrentFocus=Window{" in line]
        # Older Android dialogs use the package alone as their title.
        expected = r"mCurrentFocus=Window\{[0-9a-f]+ u\d+ " + re.escape(PACKAGE) + r"(?:/[\w.$]+)?\}"
        if len(focus) != 1 or not re.fullmatch(expected, focus[0].strip()):
            raise RuntimeError("The test app lost focus")
        self.shell("input", "tap", str((left + right) // 2), str((top + bottom) // 2))
        time.sleep(0.5)

    def exercise(self):
        self.instrument("prepare")
        if self.api >= 33:
            self.shell("pm", "grant", PACKAGE, PERMISSION)
        self.instrument("check")
        self.reset_and_verify()

    def reset_and_verify(self):
        # A separate user-owned file lives outside app storage.
        external = f"/sdcard/Download/qa-{self.run}.txt"
        expected = hashlib.sha256(self.run.encode()).hexdigest()

        def matches():
            return self.shell("sha256sum", external).startswith(expected)

        with tempfile.TemporaryDirectory() as tmp:
            src = Path(tmp) / "fixture.txt"
            src.write_bytes(self.run.encode())
            self.shell("test", "!", "-e", external)
            self.call("push", str(src), external)
        try:
            if not matches():
                raise RuntimeError("Missing external fixture")
            self.launch()
            self.tap("Ρυθμίσεις", "Settings")
            self.tap("Διαχείριση δεδομένων", "Backups and deletion", scroll=True)
            self.tap("Διαγραφή δεδομένων από τη συσκευή", "Erase data from this device", scroll=True)
            self.locate(("Να διαγραφούν όλα τα δεδομένα;", "Delete all app data?"))
            self.tap("Διαγραφή", "Delete")
            for _ in range(40):
                running = self.shell("ps", "-A").splitlines()
                if not any(line.split()[-1:] == [PACKAGE] for line in running):
                    break
                time.sleep(0.25)
            else:
                raise RuntimeError("Android did not stop the test process")
            self.instrument("after")
            for _ in range(2):
                self.launch()
                self.locate(("Βρείτε την αρμόδια υπηρεσία", "Who can help?"))
                self.shell("am", "force-stop", PACKAGE)
            if not matches():
                raise RuntimeError("The external fixture changed")
            print("Passed two cold launches and external file check", flush=True)
        finally:
            self.confirm()
            if matches():
                self.shell("rm", "--", external)


def bounds(node):
    rect = re.fullmatch(r"\[(\d+),(\d+)]\[(\d+),(\d+)]", node["bounds"])
    if not rect:
        raise RuntimeError("No usable touch bounds")
    return tuple(map(int, rect.groups()))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--avd", required=True)
    parser.add_argument("--erase-disposable-debug-data", action="store_true", required=True)
    args = parser.parse_args()
    Device(args.serial, args.avd).exercise()


if __name__ == "__main__":
    main()
