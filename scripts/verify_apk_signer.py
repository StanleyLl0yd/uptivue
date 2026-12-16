import re
import sys
from pathlib import Path


def verify(report, expected):
    if not re.fullmatch(r"[a-fA-F0-9]{64}", expected):
        raise ValueError("Invalid expected SHA-256 fingerprint")
    counts = re.findall(r"^Number of signers: ([0-9]+)$", report, re.MULTILINE)
    if counts != ["1"]:
        raise ValueError("Expected exactly one APK signer")
    digests = re.findall(
        r"^(?:Signer #[0-9]+|V[0-9]+(?:\.[0-9]+)? Signer(?: #[0-9]+)?):? certificate SHA-256 digest: ([a-fA-F0-9]{64})$",
        report, re.MULTILINE,
    )
    reported = [line for line in report.splitlines() if "certificate SHA-256 digest:" in line]
    if not digests or len(digests) != len(reported):
        raise ValueError("Missing or unrecognized APK certificate fingerprint")
    if any(value.lower() != expected.lower() for value in digests):
        raise ValueError("Unexpected APK signing identity")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: verify_apk_signer.py <apksigner-report> <expected-sha256>")
    verify(Path(sys.argv[1]).read_text(encoding="utf-8"), sys.argv[2])
    print("APK signer matches expected SHA-256")
