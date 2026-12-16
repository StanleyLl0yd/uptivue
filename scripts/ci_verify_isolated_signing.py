#!/usr/bin/env python3
"""Exercise the fixed signer with fresh disposable material and real unsigned release outputs."""
import hashlib
import os
from pathlib import Path
import secrets
import sys
import tempfile

from acceptance_artifacts import (SECRET_NAMES, inspect_packages, recover_prepared, require,
                                  run_tool, stage_unsigned, tool_environment, toolchain)
from sign_for_device_acceptance import KEY, STORE, deliver, sign_packages


def main():
    require(os.environ.get("GITHUB_ACTIONS") == "true" and
            os.environ.get("RUNNER_ENVIRONMENT") == "github-hosted", "Isolated disposable CI only")
    require(not any(os.environ.get(name) for name in (*SECRET_NAMES, STORE, KEY)), "Inherited signing configuration refused")
    java_home, sdk, tools = toolchain()
    with tempfile.TemporaryDirectory(prefix="uptivue-disposable-signing-", dir=os.environ["RUNNER_TEMP"]) as directory:
        private = Path(directory)
        env = tool_environment(java_home, sdk, private)
        apk = Path("app/build/outputs/apk/release/app-release-unsigned.apk")
        aab = Path("app/build/outputs/bundle/release/app-release.aab")
        mapping = Path("app/build/outputs/mapping/release/mapping.txt")
        identity = inspect_packages(apk, aab, tools, env, unsigned=True)
        prepared = private / "prepared"
        digest = stage_unsigned((apk, aab, mapping), prepared, os.environ["GITHUB_SHA"], identity)
        work = private / "sign"
        work.mkdir(mode=0o700)
        receipt = recover_prepared(prepared, work, os.environ["GITHUB_SHA"], digest)
        password = secrets.token_hex(16)
        key = private / "disposable.p12"
        key_env = dict(env, **{STORE: password})
        try:
            run_tool([tools["keytool"], "-genkeypair", "-keystore", key, "-storetype", "PKCS12",
                      "-alias", "ci", "-keyalg", "RSA", "-keysize", "2048", "-validity", "1",
                      "-dname", "CN=Uptivue isolated signing fixture", "-storepass:env", STORE,
                      "-keypass:env", STORE], key_env)
            certificate = run_tool([tools["keytool"], "-exportcert", "-keystore", key,
                                    "-alias", "ci", "-storepass:env", STORE], key_env, binary=True).stdout
        finally:
            key_env.clear()
        fingerprint = hashlib.sha256(certificate).hexdigest()
        signed = sign_packages(work, receipt, tools, env, key, "ci", fingerprint, password, password)
        delivered = private / "delivered"
        deliver(work, receipt, delivered, signed, fingerprint, digest)
        require((delivered / "acceptance.json").is_file(), "Missing signing receipt")
        print("PASS: real unsigned release APK/AAB signed by fixed tools, identity and package policy verified")
    return 0


if __name__ == "__main__":
    try:
        os.umask(0o077)
        sys.exit(main())
    except Exception as error:
        print("Disposable signing fixture failed:", type(error).__name__, file=sys.stderr)
        sys.exit(1)
