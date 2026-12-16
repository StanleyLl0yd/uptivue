#!/usr/bin/env python3
"""Verify the isolated CI device and both APK identities before device mutation."""
import hashlib
import os
from pathlib import Path
import re
import subprocess

from verify_apk_signer import verify


def execute(args, binary=False):
    return subprocess.run(
        args, check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
        text=not binary, timeout=30,
    ).stdout


def preflight(serial, packages, env=None, run=execute):
    env = os.environ if env is None else env
    if env.get("GITHUB_ACTIONS") != "true" or env.get("RUNNER_ENVIRONMENT") != "github-hosted":
        raise ValueError("Isolated GitHub-hosted CI required")
    if serial != "emulator-5554":
        raise ValueError("Unexpected emulator serial")
    if any(env.get(k) for k in (
        "UPTIVUE_RELEASE_SIGNING_PROPERTIES", "ANDROID_KEYSTORE_BASE64",
        "ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD",
    )):
        raise ValueError("Production signing configuration refused")
    runner_temp = env.get("RUNNER_TEMP")
    key = env.get("UPTIVUE_CI_KEYSTORE")
    if not runner_temp or not key or Path(key).resolve() != Path(runner_temp).resolve() / "ci-only.p12":
        raise ValueError("Expected disposable CI keystore")
    if not Path(key).is_file() or Path(key).is_symlink():
        raise ValueError("Disposable CI keystore missing or linked")
    if not packages or any(not p.is_file() for p in packages):
        raise ValueError("Missing APK")
    sdk = env.get("ANDROID_HOME")
    if not sdk or not Path(sdk).is_absolute():
        raise ValueError("Android SDK required")
    apksigner = str(Path(sdk) / "build-tools/37.0.0/apksigner")
    cert = run(["keytool", "-exportcert", "-keystore", key, "-alias", "ci", "-storepass", "ci-only"], binary=True)
    if not cert:
        raise ValueError("Missing disposable signing certificate")
    expected = hashlib.sha256(cert).hexdigest()
    for package in packages:
        report = run([apksigner, "verify", "--verbose", "--print-certs", str(package)])
        verify(report, expected)
    inventory = run(["adb", "devices"]).strip().splitlines()
    if inventory != ["List of devices attached", serial + "\tdevice"]:
        raise ValueError("Exactly one authorized CI emulator must be connected")
    if run(["adb", "-s", serial, "shell", "getprop", "ro.kernel.qemu"]).strip() != "1":
        raise ValueError("Emulator property required")
    return expected
