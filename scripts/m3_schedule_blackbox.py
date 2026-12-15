#!/usr/bin/env python3
"""Exercise own ordinary scheduled work on the guarded optimized CI release."""
import argparse
import os
from pathlib import Path
import subprocess
import sys

from ci_device_guard import preflight
from release_blackbox import APP, DUMP, Emulator, find_nodes, tap_bounds

PENDING = "Job accepted; execution not observed yet."
CANCELLED = "Cancellation requested; no matching execution recorded."
OBSERVED = "Scheduled-work callback observed."
UNKNOWN = "No scheduled-work observation in this process."


def exercise(emulator, apk):
    emulator.adb("install", "-r", str(apk), timeout=90)
    if emulator.adb("shell", "pm", "clear", APP).strip() != "Success":
        raise ValueError("Unable to initialize clean fixture")
    emulator.launch()
    emulator.tap("Diagnostics")
    emulator.reveal(UNKNOWN)
    emulator.tap_revealed("Schedule a test job")
    # Require the pending status and enabled cancel action in the same snapshot.
    # A naturally completed callback must never satisfy the cancellation assertion.
    x, y = emulator.wait(
        lambda root: tap_bounds(root, "Cancel test job") if find_nodes(root, PENDING) else None,
        "pending job with enabled cancellation",
        timeout=15,
    )
    emulator.adb("shell", "input", "tap", str(x), str(y))
    emulator.reveal(CANCELLED)
    emulator.tap_revealed("Schedule a test job")
    emulator.expect(PENDING)
    emulator.wait(lambda root: bool(find_nodes(root, OBSERVED)),
                  "natural scheduled callback", timeout=90)
    emulator.tap_revealed("Save callback evidence")
    emulator.reveal("Callback evidence saved.")
    emulator.stop()
    emulator.launch()
    emulator.tap("Diagnostics")
    emulator.reveal(UNKNOWN)
    print("PASS: explicit schedule, cancel, natural matching callback and process-loss unknown")
    emulator.tap("History")
    emulator.tap_revealed("Load saved callbacks")
    emulator.reveal("Saved callbacks: 1")
    emulator.reveal("Own scheduled-work callback")
    emulator.tap_revealed("Delete saved callbacks")
    emulator.tap("Cancel")
    emulator.reveal("Saved callbacks: 1")
    emulator.tap_revealed("Delete saved callbacks")
    emulator.tap("Delete")
    emulator.reveal("Saved callbacks: 0")
    emulator.stop()
    emulator.launch()
    emulator.tap("History")
    emulator.tap_revealed("Load saved callbacks")
    emulator.reveal("Saved callbacks: 0")
    print("PASS: explicitly saved schedule callback retained after restart, cancelled and confirmed deletion")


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
        exercise(emulator, args.apk)
        return 0
    except (ValueError, KeyError, OSError, subprocess.SubprocessError) as error:
        print(f"M3 scheduling journey failed: {error}", file=sys.stderr)
        return 1
    finally:
        if emulator:
            try:
                emulator.adb("shell", "rm", "-f", DUMP)
            except (OSError, subprocess.SubprocessError):
                pass


if __name__ == "__main__":
    sys.exit(main())
