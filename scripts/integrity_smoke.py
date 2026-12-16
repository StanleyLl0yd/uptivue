#!/usr/bin/env python3
"""Targeted Room integrity evidence, guarded disposable CI emulator only."""
import sys

from ci_device_guard import preflight
from release_blackbox import APP, Emulator
from release_smoke import APK, TEST_APK, RUNNER, run_cases


def main():
    serial = "emulator-5554"
    preflight(serial, (APK, TEST_APK))
    emulator = Emulator(serial)
    for package in (APK, TEST_APK):
        emulator.adb("install", "-r", str(package), timeout=90)
    if emulator.adb("shell", "pm", "clear", APP).strip() != "Success":
        raise ValueError("Unable to initialize clean fixture")
    if RUNNER not in emulator.adb("shell", "pm", "list", "instrumentation"):
        raise ValueError("Expected instrumentation runner missing")
    run_cases(emulator, [("TimelineStorageTest", 5, 120)])
    print("PASS: five targeted timeline Room instrumentation cases")


if __name__ == "__main__":
    sys.exit(main())
