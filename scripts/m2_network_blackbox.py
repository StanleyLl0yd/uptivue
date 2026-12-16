#!/usr/bin/env python3
"""Verify the manual network contract journey against an isolated untrusted TLS endpoint."""
import argparse
from contextlib import contextmanager
import os
from pathlib import Path
import re
import socket
import ssl
import subprocess
import sys
import tempfile
import threading
import time

from release_blackbox import APP, DUMP, Emulator, find_nodes, tap_bounds
from ci_device_guard import preflight

DEVICE_PORT = 18443
ADDRESS = f"https://127.0.0.1:{DEVICE_PORT}/health"


class LocalTlsFixture:
    def __init__(self, directory):
        self.lock = threading.Lock()
        self.attempts = 0
        self.attempt_times = []
        self.completed_handshakes = 0
        self.http_bytes = 0
        self.stop_event = threading.Event()
        certificate = directory / "cert.pem"
        key = directory / "key.pem"
        subprocess.run(
            ["openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "1",
             "-subj", "/CN=Uptivue isolated test fixture", "-addext", "subjectAltName=IP:127.0.0.1",
             "-keyout", str(key), "-out", str(certificate)],
            check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=30,
        )
        self.context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        self.context.load_cert_chain(certificate, key)
        self.listener = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self.listener.bind(("127.0.0.1", 0))
        self.listener.listen(4)
        self.listener.settimeout(0.25)
        self.port = self.listener.getsockname()[1]
        self.thread = threading.Thread(target=self.serve, daemon=True)

    def serve(self):
        while not self.stop_event.is_set():
            try:
                connection, _ = self.listener.accept()
            except TimeoutError:
                continue
            except OSError:
                return
            with connection:
                connection.settimeout(5)
                with self.lock:
                    self.attempts += 1
                    self.attempt_times.append(time.monotonic())
                try:
                    with self.context.wrap_socket(connection, server_side=True) as tls:
                        with self.lock:
                            self.completed_handshakes += 1
                        data = tls.recv(4096)
                        with self.lock:
                            self.http_bytes += len(data)
                        if data:
                            tls.sendall(b"HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n")
                except (ssl.SSLError, OSError):
                    pass

    def counts(self):
        with self.lock:
            return self.attempts, self.completed_handshakes, self.http_bytes

    def timestamps(self):
        with self.lock:
            return tuple(self.attempt_times)

    def __enter__(self):
        self.thread.start()
        return self

    def __exit__(self, *_):
        self.stop_event.set()
        self.listener.close()
        self.thread.join(timeout=6)


class NetworkEmulator(Emulator):
    def scroll_to(self, label, clickable=False):
        for _ in range(7):
            root = self.snapshot()
            if clickable:
                position = tap_bounds(root, label)
                if position:
                    return position
            elif find_nodes(root, label):
                return True
            size = self.adb("shell", "wm", "size")
            matches = re.findall(r"(\d+)x(\d+)", size)
            if not matches:
                raise ValueError("Cannot determine emulator display size")
            width, height = map(int, matches[-1])
            self.adb("shell", "input", "swipe", str(width // 2), str(height * 3 // 4),
                     str(width // 2), str(height // 3), "350")
            time.sleep(0.5)
        if clickable:
            return self.wait(lambda root: tap_bounds(root, label), f"visible enabled control {label}")
        self.expect(label)
        return True

    def tap_visible(self, label):
        x, y = self.scroll_to(label, clickable=True)
        self.adb("shell", "input", "tap", str(x), str(y))

    def input_address(self):
        root = self.snapshot()
        fields = [node for node in root.iter("node")
                  if node.get("package") == APP and node.get("class") == "android.widget.EditText"
                  and node.get("enabled") == "true"]
        if not fields:
            self.scroll_to("HTTPS address")
            root = self.snapshot()
            fields = [node for node in root.iter("node")
                      if node.get("package") == APP and node.get("class") == "android.widget.EditText"
                      and node.get("enabled") == "true"]
        if not fields:
            raise ValueError("Address input field unavailable")
        first = fields[0]
        bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", first.get("bounds", ""))
        if not bounds:
            raise ValueError("Address input bounds unavailable")
        x1, y1, x2, y2 = map(int, bounds.groups())
        if x2 <= x1 or y2 <= y1:
            raise ValueError("Address input is not visible")
        self.adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
        self.adb("shell", "input", "text", ADDRESS)
        self.expect(ADDRESS)
        self.adb("shell", "input", "keyevent", "KEYCODE_BACK")

    def check_rejected(self, fixture, expected_attempts):
        self.tap("Diagnostics")
        self.tap_visible("Check now / retest")
        self.scroll_to("Check observation saved.")
        self.scroll_to("Last check: Observed expectation violation")
        self.scroll_to("Observed request failure: TLS")
        self.scroll_to("TLS handshake: Failure observed")
        self.scroll_to("HTTP exchange: Not observed")
        self.scroll_to("IPv4 connection setup: Failure observed")
        self.scroll_to("IPv6 connection setup: Not observed")
        attempts, handshakes, http_bytes = fixture.counts()
        if (attempts, handshakes, http_bytes) != (expected_attempts, 0, 0):
            raise ValueError(f"Unexpected controlled fixture counts: {fixture.counts()}")
        self.tap("Incidents")
        self.scroll_to("Recovery not confirmed")
        self.scroll_to("First supporting failed check")
        print(f"PASS: TLS refusal #{expected_attempts}, no HTTP request and no confirmed recovery", flush=True)

    def exercise_network(self, apk, fixture):
        self.adb("logcat", "-c", "-b", "crash")
        self.adb("install", "-r", str(apk), timeout=90)
        if self.adb("shell", "pm", "clear", APP).strip() != "Success":
            raise ValueError("Unable to initialize clean fixture")
        self.launch()
        self.tap("Contracts")
        self.scroll_to("Add an availability contract")
        self.input_address()
        self.tap_visible("Save contract")
        self.scroll_to("Contract saved. No network request was made.")
        if fixture.counts() != (0, 0, 0):
            raise ValueError("Saving a contract must not initiate network traffic")
        self.check_rejected(fixture, 1)
        self.check_rejected(fixture, 2)
        self.stop()
        report = self.adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
        if "Status: ok" not in report.splitlines():
            raise ValueError("Restart failed")
        self.tap("History")
        self.scroll_to("Observed request failure: TLS")
        self.scroll_to("TLS handshake: Failure observed")
        self.scroll_to("HTTP exchange: Not observed")
        self.scroll_to("IPv4 connection setup: Failure observed")
        self.scroll_to("IPv6 connection setup: Not observed")
        self.tap("Contracts")
        self.scroll_to(ADDRESS)
        self.tap_visible("Delete selected contract")
        self.expect("Delete this contract and its stored observations and derived incidents? This cannot be undone.")
        self.tap("Delete")
        self.scroll_to("Create a contract in Contracts first.")
        self.tap("History")
        self.scroll_to("No retained check for this contract.")
        if fixture.counts() != (2, 0, 0):
            raise ValueError("Unexpected traffic outside explicit checks")
        print("PASS: save without traffic, two actual TLS refusals, evidence, incident, retained history and deletion")


@contextmanager
def reverse_fixture(emulator, host_port):
    emulator.adb("reverse", "--no-rebind", f"tcp:{DEVICE_PORT}", f"tcp:{host_port}")
    try:
        yield
    finally:
        emulator.adb("reverse", "--remove", f"tcp:{DEVICE_PORT}")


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
        with tempfile.TemporaryDirectory(prefix="uptivue-tls-fixture-") as directory:
            with LocalTlsFixture(Path(directory)) as fixture:
                with reverse_fixture(emulator, fixture.port):
                    emulator.exercise_network(args.apk, fixture)
        return 0
    except (ValueError, KeyError, OSError, subprocess.SubprocessError) as error:
        print(f"M2 network journey failed: {error}", file=sys.stderr)
        if emulator:
            try:
                print(emulator.adb("logcat", "-d", "-b", "crash", "-t", "100"))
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
