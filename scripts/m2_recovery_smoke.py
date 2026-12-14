#!/usr/bin/env python3
"""Exercise real Android HTTPS checks with a test-only trust anchor and known responses."""
import base64
import os
from pathlib import Path
import re
import ssl
import subprocess
import sys
import tempfile

from m2_network_blackbox import DEVICE_PORT, LocalTlsFixture, reverse_fixture
from ci_device_guard import preflight
from release_blackbox import APP, Emulator

STATUSES = (204, 503, 204)
MAX_HEADERS = 8192


class RecoveryTlsFixture(LocalTlsFixture):
    def __init__(self, directory):
        super().__init__(directory)
        self.certificate = base64.b64encode(
            ssl.PEM_cert_to_DER_cert((directory / "cert.pem").read_text(encoding="ascii"))
        ).decode("ascii")
        self.requests = []
        self.failure = None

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
                try:
                    with self.context.wrap_socket(connection, server_side=True) as tls:
                        with self.lock:
                            self.completed_handshakes += 1
                        data = bytearray()
                        while b"\r\n\r\n" not in data and len(data) < MAX_HEADERS:
                            chunk = tls.recv(min(1024, MAX_HEADERS - len(data)))
                            if not chunk:
                                break
                            data.extend(chunk)
                        header, separator, extra = bytes(data).partition(b"\r\n\r\n")
                        lines = header.split(b"\r\n")
                        if not separator:
                            raise ValueError("Incomplete HTTP headers")
                        if extra:
                            raise ValueError("Unexpected HTTP body")
                        if lines[0] != b"HEAD /health HTTP/1.1":
                            raise ValueError("Unexpected HTTP request line")
                        forbidden = (b"authorization:", b"proxy-authorization:", b"cookie:")
                        if any(line.lower().startswith(forbidden) for line in lines[1:]):
                            raise ValueError("Credential or cookie header received")
                        with self.lock:
                            index = len(self.requests)
                            self.http_bytes += len(data)
                            if index >= len(STATUSES):
                                raise ValueError("Additional HTTP exchange")
                            status = STATUSES[index]
                            self.requests.append(status)
                        reason = "No Content" if status == 204 else "Service Unavailable"
                        retry = "Retry-After: 0\r\n" if status == 503 else ""
                        tls.sendall(
                            f"HTTP/1.1 {status} {reason}\r\n{retry}Connection: close\r\n\r\n".encode("ascii")
                        )
                except (ValueError, ssl.SSLError, OSError) as error:
                    with self.lock:
                        self.failure = str(error) if isinstance(error, ValueError) else type(error).__name__
                    return

    def diagnostics(self):
        with self.lock:
            return {
                "attempts": self.attempts,
                "handshakes": self.completed_handshakes,
                "responses": tuple(self.requests),
                "http_bytes": self.http_bytes,
                "failure_type": self.failure,
            }

    def assert_complete(self):
        with self.lock:
            if self.failure or tuple(self.requests) != STATUSES or (
                self.attempts != len(STATUSES) or self.completed_handshakes != len(STATUSES)
            ):
                raise ValueError("Controlled HTTP response sequence did not complete exactly once per check")


def main():
    try:
        if not os.environ.get("UPTIVUE_CI_KEYSTORE") or os.environ.get("UPTIVUE_CI_BLACKBOX") == "true":
            raise ValueError("Disposable instrumentation CI build required")
        preflight("emulator-5554", (
            Path("app/build/outputs/apk/release/app-release.apk"),
            Path("app/build/outputs/apk/androidTest/release/app-release-androidTest.apk"),
        ))
        emulator = Emulator("emulator-5554")
        with tempfile.TemporaryDirectory(prefix="uptivue-recovery-fixture-") as directory:
            with RecoveryTlsFixture(Path(directory)) as fixture:
                with reverse_fixture(emulator, fixture.port):
                    output = emulator.adb(
                        "shell", "am", "instrument", "-w",
                        "-e", "fixturePort", str(DEVICE_PORT),
                        "-e", "fixtureCertificate", fixture.certificate,
                        "-e", "class", f"{APP}.AvailabilityRecoveryTest",
                        f"{APP}.test/androidx.test.runner.AndroidJUnitRunner",
                        timeout=90,
                    )
                    print(output, flush=True)
                    print("Recovery fixture counters:", fixture.diagnostics(), flush=True)
                    stages = emulator.adb("logcat", "-d", "-s", "UptivueRecoveryFixture:I", "*:S")
                    print("\n".join(stages.splitlines()[-60:]), flush=True)
                    if not re.search(r"^OK \(1 test\)", output, re.MULTILINE) or re.search(
                        r"FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed", output
                    ):
                        raise ValueError("Android recovery fixture assertions failed")
                    fixture.assert_complete()
        print("PASS: three real HEAD exchanges 204/503/204, linked incident and observed recovery")
        return 0
    except (ValueError, OSError, subprocess.SubprocessError) as error:
        print(f"Controlled recovery fixture failed: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
