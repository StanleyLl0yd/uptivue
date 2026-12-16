import sys
from pathlib import Path
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from build_for_device_acceptance import inspect_badging, verify_checkout


class DeviceAcceptanceTest(unittest.TestCase):
    def setUp(self):
        self.commit = "a" * 40
        self.report = ("package: name='com.sl.uptivue' versionCode='1' versionName='0.1.0'\n"
                       "sdkVersion:'33'\ntargetSdkVersion:'37'\n")

    def test_numeric_identity_and_sdk(self):
        self.assertEqual(inspect_badging(self.report), (1, "0.1.0"))

    def test_wrong_identity_sdk_version_or_debuggable_rejected(self):
        for report in (
            self.report.replace("com.sl.uptivue", "com.other.app"),
            self.report.replace("0.1.0", "0.1.0-beta"),
            self.report.replace("0.1.0", "00.1.0"),
            self.report.replace("versionCode='1'", "versionCode='0'"),
            self.report.replace("sdkVersion:'33'", "sdkVersion:'32'"),
            self.report.replace("targetSdkVersion:'37'", "targetSdkVersion:'36'"),
            self.report + "application-debuggable\n",
        ):
            with self.subTest(report=report), self.assertRaises(ValueError):
                inspect_badging(report)

    def test_clean_verified_remote_main(self):
        with patch("build_for_device_acceptance.git", side_effect=[
            "main", self.commit, "", "https://github.com/StanleyLl0yd/uptivue.git", self.commit,
        ]), patch("build_for_device_acceptance.command") as run:
            verify_checkout(self.commit)
            run.assert_called_once_with("git", "fetch", "--no-tags", "origin", "refs/heads/main")

    def test_unverified_main_rejected(self):
        scenarios = [
            ["feature"],
            ["main", "b" * 40],
            ["main", self.commit, " M app/build.gradle.kts"],
            ["main", self.commit, "", "https://github.com/other/repo.git"],
            ["main", self.commit, "", "https://github.com/StanleyLl0yd/uptivue.git", "b" * 40],
        ]
        for results in scenarios:
            with self.subTest(results=results), patch("build_for_device_acceptance.git", side_effect=results), \
                    patch("build_for_device_acceptance.command"), self.assertRaises(ValueError):
                verify_checkout(self.commit)
