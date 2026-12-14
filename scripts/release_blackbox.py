#!/usr/bin/env python3
"""Exercise the ordinary shrunk release APK in an isolated CI emulator."""
import argparse
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from ci_device_guard import preflight

APP = "com.sl.uptivue"
DUMP = "/data/local/tmp/uptivue-ci-window.xml"
BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")


def find_nodes(root, label):
    return [node for node in root.iter("node")
            if node.get("package") == APP and
            label in (node.get("text"), node.get("content-desc"))]


def tap_bounds(root, label):
    parents = {child: parent for parent in root.iter() for child in parent}
    targets = set()
    for node in find_nodes(root, label):
        while node is not None and node.get("package") == APP:
            if (node.get("clickable") == "true" or node.get("checkable") == "true") and node.get("enabled") == "true":
                bounds = BOUNDS.fullmatch(node.get("bounds", ""))
                if bounds:
                    x1, y1, x2, y2 = map(int, bounds.groups())
                    if x2 > x1 and y2 > y1:
                        targets.add(((x1 + x2) // 2, (y1 + y2) // 2))
                break
            node = parents.get(node)
    if len(targets) > 1:
        raise ValueError(f"Ambiguous enabled control: {label}")
    return next(iter(targets), None)


def selected(root, label):
    parents = {child: parent for parent in root.iter() for child in parent}
    for node in find_nodes(root, label):
        while node is not None and node.get("package") == APP:
            if node.get("selected") == "true" or node.get("checked") == "true":
                return True
            if node.get("clickable") == "true" or node.get("checkable") == "true":
                break
            node = parents.get(node)
    return False


class Emulator:
    def __init__(self, serial):
        if os.environ.get("GITHUB_ACTIONS") != "true" or not re.fullmatch(r"emulator-\d+", serial):
            raise ValueError("This destructive smoke test is restricted to a GitHub Actions emulator")
        self.serial = serial
        self.last_snapshot = None
        if self.adb("shell", "getprop", "ro.kernel.qemu").strip() != "1":
            raise ValueError("Emulator property required")

    def adb(self, *args, timeout=30):
        return subprocess.run(
            ["adb", "-s", self.serial, *args], check=True, text=True,
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=timeout,
        ).stdout

    def snapshot(self):
        self.adb("shell", "rm", "-f", DUMP)
        self.adb("shell", "uiautomator", "dump", DUMP, timeout=15)
        self.last_snapshot = ET.fromstring(self.adb("shell", "cat", DUMP))
        return self.last_snapshot

    def wait(self, predicate, description, timeout=30):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            try:
                result = predicate(self.snapshot())
                if result:
                    return result
            except (subprocess.CalledProcessError, subprocess.TimeoutExpired, ET.ParseError):
                pass
            time.sleep(0.5)
        if self.last_snapshot is not None:
            for node in self.last_snapshot.iter("node"):
                if node.get("package") == APP:
                    print("Synthetic UI node:", {key: node.get(key) for key in (
                        "text", "content-desc", "class", "bounds", "clickable", "checkable",
                        "checked", "selected", "enabled",
                    )}, file=sys.stderr)
        raise ValueError(f"UI assertion timed out: {description}")

    def expect(self, label):
        self.wait(lambda root: bool(find_nodes(root, label)), label)

    def tap(self, label):
        x, y = self.wait(lambda root: tap_bounds(root, label), f"enabled control {label}")
        self.adb("shell", "input", "tap", str(x), str(y))

    def reveal(self, label, clickable=False, steps=7):
        for direction in (1, -1):
            for _ in range(steps):
                root = self.snapshot()
                result = tap_bounds(root, label) if clickable else bool(find_nodes(root, label))
                if result:
                    return result
                matches = re.findall(r"(\d+)x(\d+)", self.adb("shell", "wm", "size"))
                if not matches:
                    raise ValueError("Cannot determine emulator display size")
                width, height = map(int, matches[-1])
                start, end = height * 3 // 4, height // 3
                if direction < 0:
                    start, end = end, start
                self.adb("shell", "input", "swipe", str(width // 2), str(start),
                         str(width // 2), str(end), "350")
                time.sleep(0.5)
        return self.wait(lambda root: tap_bounds(root, label) if clickable else bool(find_nodes(root, label)),
                         f"visible {label}")

    def tap_revealed(self, label, steps=7):
        x, y = self.reveal(label, clickable=True, steps=steps)
        self.adb("shell", "input", "tap", str(x), str(y))

    def expect_selected(self, label):
        self.wait(lambda root: selected(root, label), f"selected {label}")

    def launch(self):
        report = self.adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
        if "Status: ok" not in report.splitlines():
            raise ValueError("Activity did not report successful launch")
        self.expect("Monitoring coverage: unknown")
        if not self.adb("shell", "pidof", APP).strip():
            raise ValueError("App process not running")

    def stop(self):
        self.adb("shell", "am", "force-stop", APP)

    def exercise(self, apk):
        self.adb("logcat", "-c", "-b", "crash")
        self.adb("logcat", "-c", "-b", "main")
        self.adb("install", "-r", str(apk), timeout=90)
        if self.adb("shell", "pm", "clear", APP).strip() != "Success":
            raise ValueError("Unable to initialize clean fixture")
        self.launch()
        self.tap("History")
        self.reveal("No test records.")
        self.tap("Diagnostics")
        self.reveal("Test records only. A recorded test does not establish monitoring continuity or reliability.")
        self.tap_revealed("Record a test")
        self.reveal("Test record saved.")
        self.tap("History")
        self.reveal("One test record; no monitoring coverage.")
        print("PASS: synthetic record creation and visible history", flush=True)
        self.tap("Settings")
        self.expect("Appearance")
        self.tap("Dark")
        self.expect_selected("Dark")
        self.stop()
        self.launch()
        self.tap("Settings")
        self.expect("Appearance")
        self.expect_selected("Dark")
        self.tap("Back")
        self.tap("History")
        self.reveal("One test record; no monitoring coverage.")
        self.tap_revealed("Delete test records")
        self.reveal("No test records.")
        self.stop()
        self.launch()
        self.tap("History")
        self.reveal("No test records.")
        print("PASS: optimized release launch, unknown coverage, synthetic record, restart retention, persisted theme and persistent deletion")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--apk", required=True, type=Path)
    parser.add_argument("--expected-cert", required=True)
    args = parser.parse_args()
    emulator = None
    try:
        if os.environ.get("UPTIVUE_CI_BLACKBOX") != "true" or not os.environ.get("UPTIVUE_CI_KEYSTORE"):
            raise ValueError("Disposable black-box CI build required")
        if preflight(args.serial, (args.apk,)) != args.expected_cert.lower():
            raise ValueError("Unexpected disposable certificate fingerprint")
        emulator = Emulator(args.serial)
        emulator.exercise(args.apk)
        return 0
    except (ValueError, KeyError, OSError, subprocess.SubprocessError) as error:
        print(f"Black-box smoke failed: {error}", file=sys.stderr)
        if emulator:
            try:
                print(emulator.adb("logcat", "-d", "-b", "crash", "-t", "100"))
                warnings = emulator.adb("logcat", "-d", "-s", "UptivueSettings:W", "*:S")
                print("\n".join(warnings.splitlines()[-20:]))
            except (OSError, subprocess.SubprocessError):
                pass
        return 1
    finally:
        if emulator:
            try:
                emulator.adb("shell", "rm", "-f", DUMP)
            except (OSError, subprocess.SubprocessError):
                pass


if __name__ == "__main__":
    sys.exit(main())
