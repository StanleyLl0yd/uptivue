#!/usr/bin/env python3
"""Check retained modes and no repeated traffic under a controlled low-battery condition."""
import argparse
from contextlib import contextmanager
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time

from ci_device_guard import preflight
from m2_network_blackbox import ADDRESS, LocalTlsFixture, NetworkEmulator, reverse_fixture
from release_blackbox import APP, DUMP

DEFERRED = "Session stopped by resource policy. Remaining checks were not made."
LOW_BATTERY = "Battery low and not charging."
ZERO = "Eco session: admitted attempts 0; confirmed saved observations 0."


@contextmanager
def low_battery_fixture(emulator):
    # This fixture is reachable only after the disposable CI-device/certificate guard.
    try:
        emulator.adb("shell", "cmd", "battery", "unplug")
        emulator.adb("shell", "cmd", "battery", "set", "level", "10")
        emulator.adb("shell", "cmd", "battery", "set", "status", "3")
        state = emulator.adb("shell", "dumpsys", "battery")
        if not re.search(r"^\s*level: 10\s*$", state, re.MULTILINE):
            raise ValueError("Controlled battery level not observed")
        if not re.search(r"^\s*status: 3\s*$", state, re.MULTILINE):
            raise ValueError("Controlled discharging state not observed")
        yield
    finally:
        emulator.adb("shell", "cmd", "battery", "reset")


def wait_attempts(fixture, expected, timeout):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        actual = fixture.counts()
        if actual[0] > expected or actual[1:] != (0, 0):
            raise ValueError(f"Unexpected TLS fixture counts: {actual}")
        if actual[0] == expected:
            return
        time.sleep(0.25)
    raise ValueError(f"Expected {expected} connections, observed {fixture.counts()}")


def assert_no_more_attempts(fixture, expected, seconds):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        if fixture.counts() != (expected, 0, 0):
            raise ValueError(f"Unexpected extra traffic: {fixture.counts()}")
        time.sleep(0.5)


def exercise_admitted_session(emulator, fixture):
    # No power or network-policy override: ordinary emulator conditions must admit work.
    emulator.tap("Diagnostics")
    emulator.tap_revealed("Start repeated checks", steps=20)
    wait_attempts(fixture, 2, 25)
    wait_attempts(fixture, 3, 100)
    times = fixture.timestamps()
    spacing = times[2] - times[1]
    # Host accepts are not guest monotonic admission timestamps; allow 1 s observation tolerance.
    if spacing < 59:
        raise ValueError(f"Eco fixture connection spacing too short: {spacing:.3f}s")
    emulator.reveal("Eco session: admitted attempts 2; confirmed saved observations 2.", steps=20)
    emulator.reveal("Session ended at its resource budget.", steps=20)
    print(f"PASS: two real Eco connections, host-observed spacing {spacing:.3f}s, two saved observations", flush=True)

    emulator.tap_revealed("Start repeated checks", steps=20)
    wait_attempts(fixture, 4, 25)
    emulator.tap("Overview")
    emulator.tap("Diagnostics")
    emulator.reveal("Session stopped. Unchecked intervals remain unobserved.", steps=20)
    # Observe a full interval after cancellation, not merely an instantaneous count.
    assert_no_more_attempts(fixture, 4, 65)
    print("PASS: leaving Diagnostics cancels remaining Eco checks, no later fixture traffic", flush=True)


def exercise(emulator, apk, fixture):
    emulator.adb("install", "-r", str(apk), timeout=90)
    if emulator.adb("shell", "pm", "clear", APP).strip() != "Success":
        raise ValueError("Unable to initialize clean fixture")
    emulator.launch()
    emulator.tap("Settings")
    emulator.reveal("Balanced")
    emulator.expect_selected("Balanced")
    emulator.tap_revealed("Eco")
    emulator.expect_selected("Eco")
    emulator.stop()
    emulator.launch()
    emulator.tap("Settings")
    emulator.reveal("Eco")
    emulator.expect_selected("Eco")
    emulator.tap("Back")
    print("PASS: default Balanced and retained Eco mode", flush=True)
    emulator.tap("Contracts")
    emulator.scroll_to("Add an availability contract")
    emulator.input_address()
    emulator.tap_visible("Save contract")
    emulator.scroll_to("Contract saved. No network request was made.")
    if fixture.counts() != (0, 0, 0):
        raise ValueError("Traffic without explicit diagnostic action")
    with low_battery_fixture(emulator):
        emulator.tap("Diagnostics")
        emulator.reveal("Repeated network diagnostics", steps=20)
        emulator.reveal("Eco: up to 2 admitted attempts, at least 60 seconds apart, within a 3-minute admission window.",
                        steps=20)
        emulator.tap_revealed("Start repeated checks", steps=20)
        # Reacquire the small result card, rather than scrolling a large dynamic control card.
        try:
            emulator.reveal(ZERO, steps=20)
            emulator.reveal(DEFERRED, steps=20)
            emulator.reveal(LOW_BATTERY, steps=20)
        except ValueError:
            print(f"Controlled fixture counts after attempted session: {fixture.counts()}", flush=True)
            print(emulator.adb("shell", "dumpsys", "battery"), flush=True)
            raise
        if fixture.counts() != (0, 0, 0):
            raise ValueError("Repeated probe transmitted despite low-battery deferral")
        emulator.tap("Contracts")
        emulator.check_rejected(fixture, 1)
    if fixture.counts() != (1, 0, 0):
        raise ValueError("Unexpected traffic outside the single explicit manual check")
    print("PASS: default Balanced, persisted Eco, actual low-battery deferral with zero traffic; manual check retained", flush=True)
    exercise_admitted_session(emulator, fixture)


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
        emulator = NetworkEmulator(args.serial)
        with tempfile.TemporaryDirectory(prefix="uptivue-resource-fixture-") as directory:
            with LocalTlsFixture(Path(directory)) as fixture:
                with reverse_fixture(emulator, fixture.port):
                    exercise(emulator, args.apk, fixture)
        return 0
    except (ValueError, KeyError, OSError, subprocess.SubprocessError) as error:
        print(f"M3 resource journey failed: {error}", file=sys.stderr)
        return 1
    finally:
        if emulator:
            try:
                emulator.adb("shell", "rm", "-f", DUMP)
            except (OSError, subprocess.SubprocessError):
                pass


if __name__ == "__main__":
    sys.exit(main())
