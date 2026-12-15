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


def run_cases(emulator, cases):
    failures = []
    for case, count, timeout in cases:
        output = emulator.adb(
            "shell", "am", "instrument", "-w", "-e", "class",
            f"{APP}.{case}", RUNNER, timeout=timeout,
        )
        print(f"Instrumentation: {case}", flush=True)
        print(output, flush=True)
        expected = f"OK ({count} test" + ("s)" if count != 1 else ")")
        if expected not in output.splitlines() or re.search(
            r"FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed", output
        ):
            failures.append(case)
        emulator.stop()
    if failures:
        raise ValueError(f"Release instrumentation assertions failed: {', '.join(failures)}")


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
        cases = [
            ("ReleaseSmokeTest#cancelScheduledWork", 1, 180),
            ("ReleaseSmokeTest#inspectScheduledWork", 1, 180),
            ("ReleaseSmokeTest#recordAndInspect", 1, 120),
            ("ReleaseSmokeTest#verifyRetainedAndDelete", 1, 120),
            ("ReleaseSmokeTest#inspectPowerSnapshot", 1, 120),
            ("ReleaseSmokeTest#retainedPowerHistoryAndDeletion", 1, 120),
            ("ReleaseSmokeTest#notificationAccessDeniedLeavesObservationUnavailable", 1, 120),
            ("EvidenceStorageFailureTest", 3, 120),
            ("ReleasePolicyTest", 1, 120),
            ("SettingsStorageFailureTest", 1, 120),
            ("PowerSnapshotStorageTest", 3, 120),
            ("CallbackReceiptStorageTest", 4, 120),
            ("TimelineStorageTest", 2, 120),
        ]
        run_cases(emulator, cases)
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
