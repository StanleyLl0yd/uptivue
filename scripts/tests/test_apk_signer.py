import unittest

from scripts.verify_apk_signer import verify


class ApkSignerTest(unittest.TestCase):
    def setUp(self):
        self.expected = "ab" * 32
        self.header = "Verifies\nNumber of signers: 1\n"

    def test_current_and_legacy_output(self):
        for label in ("V2 Signer:", "V3.1 Signer:", "Signer #1"):
            with self.subTest(label=label):
                verify(self.header + f"{label} certificate SHA-256 digest: {self.expected}\n", self.expected)

    def test_multiple_schemes_same_identity(self):
        verify(self.header + f"V2 Signer: certificate SHA-256 digest: {self.expected}\n"
               f"V3 Signer: certificate SHA-256 digest: {self.expected.upper()}\n", self.expected)

    def test_wrong_or_missing_identity_rejected(self):
        for report in (
            self.header,
            self.header + "V2 Signer: certificate SHA-256 digest: " + "cd" * 32,
            self.header + f"V2 Signer: certificate SHA-256 digest: {self.expected}\n"
            + "V3 Signer: certificate SHA-256 digest: " + "cd" * 32,
            self.header + f"V2 Signer: certificate SHA-256 digest: {self.expected}\n"
            + "Unexpected certificate SHA-256 digest: garbage",
        ):
            with self.subTest(report=report), self.assertRaises(ValueError):
                verify(report, self.expected)

    def test_wrong_signer_count_rejected(self):
        for count in ("0", "2", "1\nNumber of signers: 1"):
            with self.subTest(count=count), self.assertRaises(ValueError):
                verify(f"Number of signers: {count}\nV2 Signer: certificate SHA-256 digest: {self.expected}", self.expected)
