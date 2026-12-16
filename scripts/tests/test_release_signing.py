import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from acceptance_artifacts import FILES, recover_prepared, stage_unsigned, sha256
from sign_for_device_acceptance import KEY, STORE, sign_packages


class IsolatedSigningTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.commit = "a" * 40
        self.sources = []
        for name in FILES:
            path = self.root / ("source-" + name)
            path.write_bytes(name.encode())
            self.sources.append(path)
        self.prepared = self.root / "prepared"
        self.digest = stage_unsigned(self.sources, self.prepared, self.commit, (1, "0.1.0"))
        self.private = self.root / "private"
        self.private.mkdir()
        self.key = self.root / "test.key"
        self.key.write_bytes(b"synthetic")
        self.certificate = b"fixture-certificate"
        self.fingerprint = hashlib.sha256(self.certificate).hexdigest()
        self.tools = {name: Path("/trusted") / name for name in ("zipalign", "keytool", "apksigner", "jarsigner", "java")}
        self.env = {"PATH": "/trusted:/usr/bin:/bin"}
        self.receipt = recover_prepared(self.prepared, self.private, self.commit, self.digest)

    def test_receipt_and_artifact_binding(self):
        self.assertEqual(self.receipt["artifacts"], {name: sha256(self.private / name) for name in FILES})
        for commit, digest in (("b" * 40, self.digest), (self.commit, "b" * 64)):
            with self.assertRaises(ValueError):
                recover_prepared(self.prepared, self.private, commit, digest)
        (self.prepared / FILES[0]).write_bytes(b"tampered")
        with self.assertRaises(ValueError):
            recover_prepared(self.prepared, self.private, self.commit, self.digest)

    def test_linked_input_refused(self):
        path = self.prepared / FILES[0]
        path.unlink()
        path.symlink_to(self.sources[0])
        with self.assertRaises(ValueError):
            recover_prepared(self.prepared, self.private, self.commit, self.digest)

    def sign(self, fingerprint=None):
        return sign_packages(self.private, self.receipt, self.tools, self.env, self.key,
                             "fixture", fingerprint or self.fingerprint, "store-secret", "key-secret")

    def test_certificate_mismatch_stops_before_signing(self):
        with patch("sign_for_device_acceptance.inspect_packages", return_value=(1, "0.1.0")), \
                patch("sign_for_device_acceptance.run_tool") as run:
            run.return_value = subprocess.CompletedProcess([], 0, stdout=self.certificate)
            with self.assertRaises(ValueError):
                self.sign("b" * 64)
            self.assertEqual(["zipalign", "keytool"], [call.args[0][0].name for call in run.call_args_list])

    def test_only_fixed_tools_receive_signing_inputs(self):
        seen = []
        def execute(args, env, **kwargs):
            name = args[0].name
            seen.append((name, args[1]))
            self.assertNotIn("store-secret", args)
            self.assertNotIn("key-secret", args)
            if name == "keytool":
                self.assertEqual(env[STORE], "store-secret")
                self.assertNotIn(KEY, env)
                return subprocess.CompletedProcess(args, 0, stdout=self.certificate)
            if (name, args[1]) in (("apksigner", "sign"), ("jarsigner", "-keystore")):
                self.assertEqual(env[STORE], "store-secret")
                self.assertEqual(env[KEY], "key-secret")
            else:
                self.assertNotIn(STORE, env)
                self.assertNotIn(KEY, env)
            return subprocess.CompletedProcess(args, 0, stdout="report")
        with patch("sign_for_device_acceptance.inspect_packages", return_value=(1, "0.1.0")), \
                patch("sign_for_device_acceptance.run_tool", side_effect=execute), \
                patch("sign_for_device_acceptance.verify_apk_signer") as verify:
            self.sign()
            verify.assert_called_once_with("report", self.fingerprint)
        self.assertEqual([("zipalign", "-P"), ("keytool", "-exportcert"), ("apksigner", "sign"),
                          ("jarsigner", "-keystore"), ("apksigner", "verify"), ("zipalign", "-c")],
                         seen[:-1])
        self.assertEqual("java", seen[-1][0])
        self.assertNotIn(STORE, self.env)
        self.assertNotIn(KEY, self.env)

    def test_failed_signing_does_not_continue_to_verification(self):
        with patch("sign_for_device_acceptance.inspect_packages", return_value=(1, "0.1.0")), \
                patch("sign_for_device_acceptance.run_tool") as run:
            run.side_effect = [subprocess.CompletedProcess([], 0, stdout=""),
                               subprocess.CompletedProcess([], 0, stdout=self.certificate),
                               subprocess.CalledProcessError(1, ["apksigner"])]
            with self.assertRaises(subprocess.CalledProcessError):
                self.sign()
            self.assertEqual(3, run.call_count)
