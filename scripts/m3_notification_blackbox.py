#!/usr/bin/env python3
"""Exercise consent and one matching notification callback on a guarded CI emulator."""
import argparse
import os
from pathlib import Path
import subprocess
import sys

from ci_device_guard import preflight
from release_blackbox import APP, DUMP, Emulator, find_nodes, tap_bounds

LISTENER = f"{APP}/.data.notification.NotificationObservationService"
SOURCE = "com.android.shell"
IDLE = "No notification observation in this process."
DENIED = "Notification access not granted."
CONNECTED = "Notification listener connected at last check."
WAITING = f"Waiting for a post callback from {SOURCE}."
OBSERVED = f"Matching post callback observed: {SOURCE}"
INTERRUPTED = "Observation interrupted or stopped. Delivery is unknown."


def post(emulator, tag):
    emulator.adb("shell", "cmd", "notification", "post", "-t",
                 "UptivueFixture", tag, "synthetic-only")


def exercise(emulator, apk):
    emulator.adb("install", "-r", str(apk), timeout=90)
    emulator.adb("shell", "cmd", "notification", "disallow_listener", LISTENER)
    if emulator.adb("shell", "pm", "clear", APP).strip() != "Success":
        raise ValueError("Unable to initialize clean fixture")
    emulator.launch()
    emulator.tap("Diagnostics")
    emulator.reveal(DENIED)
    emulator.reveal(IDLE)
    emulator.tap_revealed("Source package ID")
    emulator.adb("shell", "input", "text", SOURCE)
    emulator.adb("shell", "input", "keyevent", "4")
    emulator.reveal("Observe one post")
    if tap_bounds(emulator.snapshot(), "Observe one post") is not None:
        raise ValueError("Denied access exposes an enabled start action")
    try:
        emulator.adb("shell", "cmd", "notification", "allow_listener", LISTENER)
        emulator.reveal(CONNECTED)
        post(emulator, "uptivue-before-consent")
        emulator.reveal(IDLE)
        emulator.tap_revealed("Observe one post")
        emulator.reveal(WAITING)
        post(emulator, "uptivue-matching-callback")
        emulator.reveal(OBSERVED)
        emulator.tap_revealed("Save callback evidence")
        emulator.reveal("Callback evidence saved.")
        if tap_bounds(emulator.snapshot(), "Callback evidence saved.") is not None:
            raise ValueError("Already retained callback exposes another save action")
        emulator.tap_revealed("Clear observation")
        emulator.reveal(IDLE)
        emulator.tap_revealed("Observe one post")
        emulator.reveal(WAITING)
        emulator.adb("shell", "cmd", "notification", "disallow_listener", LISTENER)
        emulator.tap_revealed("Refresh access status")
        emulator.reveal(DENIED)
        emulator.reveal(INTERRUPTED)
        post(emulator, "uptivue-after-revocation")
        emulator.reveal(INTERRUPTED)
        if find_nodes(emulator.snapshot(), OBSERVED):
            raise ValueError("Unexpected observation after revocation")
        print("PASS: denied access, idle before explicit start, matching callback, clear and revoked access")
        emulator.stop()
        emulator.launch()
        emulator.tap("History")
        emulator.tap_revealed("Load saved callbacks")
        emulator.reveal("Saved callbacks: 1")
        emulator.reveal("Matching notification callback (package not retained)")
        if find_nodes(emulator.snapshot(), SOURCE):
            raise ValueError("Selected notification package unexpectedly present in retained history")
        emulator.tap_revealed("Delete saved callbacks")
        emulator.expect("Delete all saved callback evidence? This does not delete network or power history.")
        emulator.tap("Delete")
        emulator.reveal("Saved callbacks: 0")
        emulator.stop()
        emulator.launch()
        emulator.tap("History")
        emulator.tap_revealed("Load saved callbacks")
        emulator.reveal("Saved callbacks: 0")
        print("PASS: explicitly saved redacted notification callback retained after restart and deleted")
    finally:
        emulator.adb("shell", "cmd", "notification", "disallow_listener", LISTENER)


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
        print(f"M3 notification journey failed: {error}", file=sys.stderr)
        return 1
    finally:
        if emulator:
            try:
                emulator.adb("shell", "rm", "-f", DUMP)
            except (OSError, subprocess.SubprocessError):
                pass


if __name__ == "__main__":
    sys.exit(main())
