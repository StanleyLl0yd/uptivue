#!/usr/bin/env python3
"""Run every guarded optimized-release journey and fail if any journey fails."""
import argparse
from pathlib import Path
import subprocess
import sys

JOURNEYS = (
    "release_blackbox.py",
    "m2_network_blackbox.py",
    "m3_power_history_blackbox.py",
    "m3_notification_blackbox.py",
    "m3_schedule_blackbox.py",
    "m3_resource_blackbox.py",
)


def run_journeys(serial, apk, expected_cert, run=subprocess.run):
    failures = []
    for journey in JOURNEYS:
        print(f"Black-box journey: {journey}", flush=True)
        command = [
            sys.executable, str(Path(__file__).resolve().with_name(journey)),
            "--serial", serial, "--apk", str(apk),
            "--expected-cert", expected_cert,
        ]
        # Each child retains its own disposable-device and certificate preflight.
        try:
            result = run(command, check=False)
            if result.returncode != 0:
                failures.append(journey)
        except OSError as error:
            print(f"Unable to launch {journey}: {error}", file=sys.stderr, flush=True)
            failures.append(journey)
    if failures:
        print("Black-box journeys failed: " + ", ".join(failures), file=sys.stderr, flush=True)
        return 1
    print("All optimized-release journeys passed", flush=True)
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--apk", required=True, type=Path)
    parser.add_argument("--expected-cert", required=True)
    args = parser.parse_args()
    return run_journeys(args.serial, args.apk, args.expected_cert)


if __name__ == "__main__":
    sys.exit(main())
