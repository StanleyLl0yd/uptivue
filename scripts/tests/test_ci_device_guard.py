import hashlib
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import Mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from ci_device_guard import preflight
from release_smoke import run_smoke


class DeviceGuardTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        root = Path(self.temp.name)
        key = root / "ci-only.p12"
        key.touch()
        self.packages = (root / "app.apk", root / "test.apk")
        for package in self.packages:
            package.touch()
        self.env = {
            "GITHUB_ACTIONS": "true", "RUNNER_ENVIRONMENT": "github-hosted",
            "RUNNER_TEMP": str(root), "UPTIVUE_CI_KEYSTORE": str(key),
            "ANDROID_HOME": str(root / "sdk"),
        }
        self.calls = []
        self.cert = b"synthetic cert"
        self.fingerprint = hashlib.sha256(self.cert).hexdigest()
        self.inventory = "List of devices attached\nemulator-5554\tdevice\n"
        self.property = "1\n"
        self.bad_signer = None

    def execute(self, args, binary=False):
        self.calls.append(args)
        if args[0] == "keytool":
            return self.cert
        if args[0].endswith("apksigner"):
            digest = "a" * 64 if args[-1] == self.bad_signer else self.fingerprint
            return f"Number of signers: 1\nV2 Signer: certificate SHA-256 digest: {digest}\n"
        if args == ["adb", "devices"]:
            return self.inventory
        if args == ["adb", "-s", "emulator-5554", "shell", "getprop", "ro.kernel.qemu"]:
            return self.property
        self.fail(f"Unexpected preflight operation: {args}")

    def check(self, serial="emulator-5554"):
        return preflight(serial, self.packages, self.env, self.execute)

    def test_valid_preflight_verifies_both_artifacts(self):
        self.assertEqual(self.fingerprint, self.check())
        self.assertEqual(2, sum(args[0].endswith("apksigner") for args in self.calls))

    def test_local_or_self_hosted_refused(self):
        for key in ("GITHUB_ACTIONS", "RUNNER_ENVIRONMENT"):
            saved = self.env.pop(key)
            with self.assertRaises(ValueError):
                self.check()
            self.env[key] = saved
        self.assertEqual([], self.calls)

    def test_wrong_serial_refused(self):
        for serial in ("physical-serial", "emulator-5556", ""):
            with self.assertRaises(ValueError):
                self.check(serial)
        self.assertEqual([], self.calls)

    def test_missing_or_official_signing_refused(self):
        saved = self.env.pop("UPTIVUE_CI_KEYSTORE")
        with self.assertRaises(ValueError):
            self.check()
        self.env["UPTIVUE_CI_KEYSTORE"] = saved
        self.env["UPTIVUE_RELEASE_SIGNING_PROPERTIES"] = "/private/official.properties"
        with self.assertRaises(ValueError):
            self.check()
        self.assertEqual([], self.calls)

    def test_wrong_signer_on_either_package_refused_before_adb(self):
        for package in self.packages:
            self.bad_signer = str(package)
            with self.assertRaises(ValueError):
                self.check()
        self.assertFalse(any(args[0] == "adb" for args in self.calls))

    def test_additional_device_or_non_emulator_refused(self):
        self.inventory += "physical-device\tdevice\n"
        with self.assertRaises(ValueError):
            self.check()
        self.inventory = "List of devices attached\nemulator-5554\tdevice\n"
        self.property = "0"
        with self.assertRaises(ValueError):
            self.check()

    def test_no_device_operations_after_guard_failure(self):
        factory = Mock()
        guard = Mock(side_effect=ValueError("rejected"))
        with self.assertRaises(ValueError):
            run_smoke("emulator-5554", guard, factory)
        factory.assert_not_called()
