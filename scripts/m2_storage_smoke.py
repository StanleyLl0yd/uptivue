#!/usr/bin/env python3
"""Exercise M2 storage only on the guarded disposable CI emulator."""
from pathlib import Path
import re
import subprocess
import sys
import time

from ci_device_guard import preflight
from release_blackbox import APP, Emulator

SERIAL = "emulator-5554"
APK = Path("app/build/outputs/apk/release/app-release.apk")
TEST_APK = Path("app/build/outputs/apk/androidTest/release/app-release-androidTest.apk")
RUNNER = f"{APP}.test/androidx.test.runner.AndroidJUnitRunner"


def main():
    emulator = None
    try:
        preflight(SERIAL, (APK, TEST_APK))
        emulator = Emulator(SERIAL)
        emulator.adb("logcat", "-c", "-b", "crash")
        for package in (APK, TEST_APK):
            emulator.adb("install", "-r", str(package), timeout=90)
        if emulator.adb("shell", "pm", "clear", APP).strip() != "Success":
            raise ValueError("Unable to initialize clean fixture")
        emulator.launch()
        time.sleep(3)
        emulator.stop()
        if RUNNER not in emulator.adb("shell", "pm", "list", "instrumentation"):
            raise ValueError("Expected instrumentation runner missing")
        output = emulator.adb("shell", "am", "instrument", "-w", "-e", "class",
                              f"{APP}.AvailabilityStorageTest", RUNNER, timeout=120)
        print(output, flush=True)
        if not re.search(r"^OK \(2 tests\)", output, re.MULTILINE) or re.search(
            r"FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed", output
        ):
            raise ValueError("Storage assertions failed")
        return 0
    except (ValueError, OSError, subprocess.SubprocessError) as error:
        print("M2 storage smoke refused or failed:", type(error).__name__, file=sys.stderr)
        if emulator:
            try:
                print(emulator.adb("logcat", "-d", "-b", "crash", "-t", "200"))
            except (OSError, subprocess.SubprocessError):
                pass
        return 1


if __name__ == "__main__":
    sys.exit(main())
