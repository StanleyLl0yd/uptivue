#!/usr/bin/env python3
"""Run the release instrumentation journey only after safety preflight."""
import argparse
from pathlib import Path
import re
import subprocess
import sys
import time

from ci_device_guard import preflight
from release_blackbox import APP, Emulator

RUNNER = f"{APP}.test/androidx.test.runner.AndroidJUnitRunner"
APK = Path("app/build/outputs/apk/release/app-release.apk")
TEST_APK = Path("app/build/outputs/apk/androidTest/release/app-release-androidTest.apk")


def run_smoke(serial, guard=preflight, emulator_factory=Emulator):
    guard(serial, (APK, TEST_APK))
    emulator = emulator_factory(serial)
    try:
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
        for method in ("recordAndInspect", "verifyRetainedAndDelete", "inspectPowerSnapshot",
                       "retainedPowerHistoryAndDeletion", "notificationAccessDeniedLeavesObservationUnavailable"):
            output = emulator.adb(
                "shell", "am", "instrument", "-w", "-e", "class",
                f"{APP}.ReleaseSmokeTest#{method}", RUNNER, timeout=120,
            )
            print(output, flush=True)
            if not re.search(r"^OK \(1 test\)", output, re.MULTILINE) or re.search(
                r"FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed", output
            ):
                raise ValueError("Release smoke assertions failed")
            emulator.stop()
        for test_class, count in (("EvidenceStorageFailureTest", 3), ("ReleasePolicyTest", 1), ("SettingsStorageFailureTest", 1),
                                  ("PowerSnapshotStorageTest", 3)):
            output = emulator.adb(
                "shell", "am", "instrument", "-w", "-e", "class",
                f"{APP}.{test_class}", RUNNER, timeout=120,
            )
            print(output, flush=True)
            expected = f"OK ({count} test" + ("s)" if count != 1 else ")")
            if expected not in output.splitlines() or re.search(
                r"FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed", output
            ):
                raise ValueError("Release security test assertions failed")
            emulator.stop()
        return 0
    except (ValueError, OSError, subprocess.SubprocessError):
        try:
            print(emulator.adb("logcat", "-d", "-b", "crash", "-t", "200"))
        except (OSError, subprocess.SubprocessError):
            pass
        raise


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    args = parser.parse_args()
    try:
        return run_smoke(args.serial)
    except (ValueError, OSError, subprocess.SubprocessError) as error:
        print(f"Release smoke refused or failed: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
