#!/usr/bin/env python3
"""Exercise retained point power snapshots only on the guarded optimized CI release."""
import argparse
import os
from pathlib import Path
import re
import subprocess
import sys

from ci_device_guard import preflight
from release_blackbox import APP, DUMP, Emulator, find_nodes

READ = "Read power status"
SAVED = "Power snapshot saved."
LOAD = "Load power snapshot history"
COUNT = "Stored power snapshots: "
UNKNOWN = "No new power snapshot in this session."
COMPARISON = re.compile(r"Latest two snapshots: ([0-4]) different of ([1-4]) comparable flags\. The interval was not observed\.")
NO_COMPARABLE = "No comparable flags in the latest two snapshots. The interval was not observed."


def valid_comparison(root):
    for node in root.iter("node"):
        if node.get("package") != APP:
            continue
        label = node.get("text", "")
        if label == NO_COMPARABLE:
            return True
        match = COMPARISON.fullmatch(label)
        if match and int(match.group(1)) <= int(match.group(2)):
            return True
    return False


def exercise(emulator, apk):
    emulator.adb("install", "-r", str(apk), timeout=90)
    if emulator.adb("shell", "pm", "clear", APP).strip() != "Success":
        raise ValueError("Unable to initialize clean fixture")
    emulator.launch()
    emulator.tap("Diagnostics")
    emulator.reveal(UNKNOWN)
    for count in (1, 2):
        emulator.tap_revealed(READ)
        emulator.reveal(SAVED)
        emulator.reveal(COUNT + str(count))
    emulator.reveal("two point snapshots with explicit unobserved interval", predicate=valid_comparison)
    emulator.stop()
    emulator.launch()
    emulator.tap("Diagnostics")
    emulator.reveal(UNKNOWN)
    emulator.tap_revealed(LOAD)
    emulator.reveal(COUNT + "2")
    emulator.reveal("Power snapshot 2")
    emulator.reveal("Power snapshot 1")
    emulator.tap_revealed("Delete power snapshots")
    emulator.expect("Delete all stored power snapshots? This cannot be undone.")
    emulator.tap("Cancel")
    emulator.reveal(COUNT + "2")
    emulator.tap_revealed("Delete power snapshots")
    emulator.tap("Delete")
    emulator.reveal("Stored power snapshots deleted.")
    emulator.reveal(COUNT + "0")
    emulator.stop()
    emulator.launch()
    emulator.tap("Diagnostics")
    emulator.tap_revealed(LOAD)
    emulator.reveal(COUNT + "0")
    if find_nodes(emulator.snapshot(), "Power snapshot 1"):
        raise ValueError("Deleted snapshot remains visible")
    print("PASS: optimized retained power snapshots, bounded comparison, restart, cancelled and confirmed deletion")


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
        print(f"M3 power history journey failed: {error}", file=sys.stderr)
        return 1
    finally:
        if emulator:
            try:
                emulator.adb("shell", "rm", "-f", DUMP)
            except (OSError, subprocess.SubprocessError):
                pass


if __name__ == "__main__":
    sys.exit(main())
