"""Exercise an isolated debug emulator. Save visual evidence outside the checkout."""
import argparse
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
PACKAGE = "gr.myrights.app.debug"
WINDOWS = (
    (320, 568, 1.0), (360, 740, 1.3), (412, 915, 1.0), (320, 640, 2.0),
    (540, 720, 1.5), (673, 841, 1.0), (842, 673, 1.2), (915, 412, 1.0), (1280, 800, 1.0),
)
LANGUAGES = {"en": "English", "sq": "Shqip", "ro": "Română", "bg": "Български",
             "sr": "Српски", "tr": "Türkçe", "el": "Ελληνικά"}


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def texts(language):
    path = ROOT / f"apps/android/app/src/main/res/values-{language}/navigation.xml"
    return {item.attrib["name"]: item.text for item in ET.parse(path).findall("string")}


def find(tree, label):
    return next((node for node in tree.iter("node") if label in
                 (node.get("text"), node.get("content-desc"))), None)


class Device:
    def __init__(self, serial, avd, output):
        require(re.fullmatch(r"emulator-[0-9]+", serial), "Use an Android emulator")
        self.serial = serial
        self.output = output.resolve()
        require(not self.output.is_relative_to(ROOT), "Keep QA captures outside version control")
        require(avd.startswith("MyRightsQA") and self.adb("emu", "avd", "name").decode().splitlines()[0] == avd,
                "Use the specified dedicated MyRightsQA emulator")
        require(self.shell("getprop", "ro.kernel.qemu") == "1", "Expected an emulator")
        self.output.mkdir(parents=True, exist_ok=False)

    def adb(self, *args):
        # A shared ADB server can restart during a long review. Never replay a tap or Back.
        retryable = args[:2] in {("shell", "uiautomator"), ("exec-out", "cat"),
                                 ("exec-out", "screencap"), ("shell", "rm")}
        attempts = 3 if retryable else 1
        for attempt in range(attempts):
            try:
                return subprocess.check_output(["adb", "-s", self.serial, *args],
                                               stderr=subprocess.PIPE, timeout=35)
            except (subprocess.CalledProcessError, subprocess.TimeoutExpired):
                if attempt + 1 == attempts:
                    raise
                time.sleep(2)

    def shell(self, *args):
        return self.adb("shell", *args).decode().strip()

    def screen(self, name=None):
        remote = "/data/local/tmp/myrights-visual.xml"
        try:
            self.shell("uiautomator", "dump", remote)
            tree = ET.fromstring(self.adb("exec-out", "cat", remote))
        finally:
            self.shell("rm", "-f", remote)
        require(any(node.get("package") == PACKAGE for node in tree.iter("node")), "Debug app not in front")
        if name:
            data = self.adb("exec-out", "screencap", "-p")
            require(data.startswith(bytes.fromhex("89504e470d0a1a0a")), "Screenshot failed")
            (self.output / (name + ".png")).write_bytes(data)
            print(name, flush=True)
        return tree

    def tap(self, node):
        require(node is not None, "Missing control")
        x, y, right, bottom = map(int, re.findall(r"[0-9]+", node.get("bounds")))
        require(right > x and bottom > y, "Empty control")
        self.shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
        time.sleep(0.55)

    def back(self):
        self.shell("input", "keyevent", "4")
        time.sleep(0.55)

    def launch(self):
        self.shell("am", "start", "-W", "-n", PACKAGE + "/gr.myrights.app.MainActivity")
        time.sleep(1)

    def set_language(self, tree, code):
        button = next((node for node in tree.iter("node") if node.get("text", "").endswith(
            tuple(" " + k.upper() for k in LANGUAGES))), None)
        self.tap(button)
        menu = self.screen("menu-" + code)
        labels = [node.get("text") for node in menu.iter("node") if len(node.get("text", "")) > 4
                  and node.get("package") == PACKAGE]
        require(sorted(labels) == sorted(LANGUAGES.values()), "Missing, duplicated or additional language text")
        self.tap(find(menu, LANGUAGES[code]))
        time.sleep(1.3)

    def languages(self):
        for code in LANGUAGES:
            self.set_language(self.screen(), code)
            labels = texts(code)
            home = self.screen(code + "-home")
            for key in ("home_title", "ask", "topic_courier", "home", "services"):
                require(find(home, labels[key]) is not None, f"{code} home missing {key}")
            if code == "tr":
                self.shell("am", "force-stop", PACKAGE)
                self.launch()
                home = self.screen(code + "-restart")
                require(find(home, labels["home_title"]) is not None, "Language lost on restart")
            self.tap(find(home, labels["topic_courier"]))
            guide = self.screen(code + "-guide")
            require(find(guide, labels["unknown_answer"]) is not None, f"{code} answer missing")
            require(all("{0}" not in n.get("text", "") for n in guide.iter("node")), "Unfilled question")
            self.back()
            if code in ("tr", "el"):
                self.tap(find(self.screen(), labels["services"]))
                directory = self.screen(code + "-directory")
                source = "Πηγές" if code == "el" else "Kaynaklar"
                self.tap(next(n for n in directory.iter("node") if n.get("text", "").startswith(source + " · ")))
                library = self.screen(code + "-sources")
                require(any(".gr" in n.get("text", "") for n in library.iter("node")), "Missing source link")
                self.back()
                self.tap(find(self.screen(), labels["home"]))

    def windows(self):
        for x, y, scale in WINDOWS:
            key = f"{x}x{y}-{scale}"
            self.shell("wm", "size", f"{x}x{y}")
            self.shell("settings", "put", "system", "font_scale", str(scale))
            time.sleep(1.5)
            home = self.screen(key + "-home")
            require(find(home, "112") is not None, f"{key} emergency shortcut missing")
            if x not in (360, 412, 673, 915, 1280) and scale != 2:
                continue
            tree = home
            for tab in ("settings", "services", "cases", "home"):
                label = texts("el")[tab]
                node = find(tree, label)
                if node is None and x > y:
                    self.shell("input", "swipe", "50", str(y - 95), "50", "88", "350")
                    node = find(self.screen(), label)
                require(node is not None, f"{key} missing {tab}")
                self.tap(node)
                tree = self.screen(key + "-" + tab if tab != "home" else None)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--avd", required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--disposable-empty-debug-app", action="store_true", required=True)
    parser.add_argument("--suite", choices=["all", "windows", "languages"], default="all")
    args = parser.parse_args()
    device = Device(args.serial, args.avd, args.output)
    scale = device.shell("settings", "get", "system", "font_scale")
    restore = {}
    for prop in ("size", "density"):
        current = device.shell("wm", prop)
        match = re.search(r"Override (?:size|density): ([0-9x]+)", current)
        restore[prop] = match[1] if match else "reset"
    try:
        device.shell("wm", "size", "720x1600")
        device.shell("wm", "density", "280")
        device.shell("settings", "put", "system", "font_scale", "1.0")
        device.launch()
        require(find(device.screen(), texts("el")["home_title"]) is not None,
                "Start on Greek Home with default display settings")
        if args.suite != "windows":
            device.languages()
        if args.suite != "languages":
            device.shell("wm", "density", "160")
            device.windows()
    finally:
        for prop, original in restore.items():
            device.shell("wm", prop, original)
        if scale == "null":
            device.shell("settings", "delete", "system", "font_scale")
        else:
            device.shell("settings", "put", "system", "font_scale", scale)


if __name__ == "__main__":
    main()
