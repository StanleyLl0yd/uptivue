import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
import zipfile


VERIFIER = Path(__file__).resolve().parents[1] / "VerifyBundle.java"


class BundleSignatureTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.temp.cleanup)
        cls.root = Path(cls.temp.name)
        cls.key = cls.root / "fixture.p12"
        cls.bundle = cls.root / "signed.jar"
        password = "test-fixture-only"
        subprocess.run([
            "keytool", "-genkeypair", "-keystore", str(cls.key), "-storetype", "PKCS12",
            "-storepass", password, "-keypass", password, "-alias", "fixture",
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "1", "-dname", "CN=Bundle Test Fixture",
        ], check=True, capture_output=True)
        cert = subprocess.check_output([
            "keytool", "-exportcert", "-keystore", str(cls.key), "-storepass", password, "-alias", "fixture",
        ])
        cls.fingerprint = hashlib.sha256(cert).hexdigest()
        with zipfile.ZipFile(cls.bundle, "w") as archive:
            archive.writestr("base/root/fixture.txt", b"controlled content")
        subprocess.run([
            "jarsigner", "-keystore", str(cls.key), "-storepass", password,
            str(cls.bundle), "fixture",
        ], check=True, capture_output=True)

    def verify(self, path, fingerprint):
        return subprocess.run(["java", str(VERIFIER), str(path), fingerprint], capture_output=True, text=True)

    def test_signed_content_and_matching_certificate(self):
        result = self.verify(self.bundle, self.fingerprint)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("Verified signed bundle content entries: 1", result.stdout)

    def test_wrong_certificate_rejected(self):
        self.assertNotEqual(self.verify(self.bundle, "0" * 64).returncode, 0)

    def test_unsigned_added_content_rejected(self):
        modified = self.root / "modified.jar"
        shutil.copyfile(self.bundle, modified)
        with zipfile.ZipFile(modified, "a") as archive:
            archive.writestr("base/root/unsigned.txt", b"untrusted")
        self.assertNotEqual(self.verify(modified, self.fingerprint).returncode, 0)

    def test_modified_signed_content_rejected(self):
        modified = self.root / "tampered.jar"
        with zipfile.ZipFile(self.bundle) as original, zipfile.ZipFile(modified, "w") as archive:
            for entry in original.infolist():
                content = original.read(entry)
                if entry.filename == "base/root/fixture.txt":
                    content = b"changed"
                archive.writestr(entry, content)
        self.assertNotEqual(self.verify(modified, self.fingerprint).returncode, 0)


if __name__ == "__main__":
    unittest.main()
