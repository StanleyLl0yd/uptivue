#!/usr/bin/env python3
"""Sign reviewed unsigned acceptance inputs on an isolated trusted signing station."""
import argparse
import getpass
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

from acceptance_artifacts import (FINGERPRINT, SECRET_NAMES, inspect_packages, recover_prepared,
                                  require, run_tool, sha256, tool_environment, toolchain)
from verify_apk_signer import verify as verify_apk_signer

ROOT = Path(__file__).resolve().parents[1]
STORE = "UPTIVUE_SIGN_STORE_PASSWORD"
KEY = "UPTIVUE_SIGN_KEY_PASSWORD"


def sign_packages(private, receipt, tools, env, key_path, alias, fingerprint, store_password, key_password):
    require(FINGERPRINT.fullmatch(fingerprint), "Expected verified certificate SHA-256")
    require(key_path.is_file() and not key_path.is_symlink(), "Expected existing signing keystore")
    require(alias and store_password and key_password, "Missing signing input")
    apk, aab = private / "app-unsigned.apk", private / "app-unsigned.aab"
    aligned = private / "app-aligned.apk"
    signed_apk, signed_aab = private / "app-signed.apk", private / "app-signed.aab"
    require(inspect_packages(apk, aab, tools, env, unsigned=True) ==
            (receipt["versionCode"], receipt["versionName"]), "Unsigned package version mismatch")
    run_tool([tools["zipalign"], "-P", "16", "-f", "4", apk, aligned], env)
    passwords = dict(env)
    passwords[STORE] = store_password
    passwords[KEY] = key_password
    try:
        certificate_env = dict(env, **{STORE: store_password})
        certificate = run_tool([tools["keytool"], "-exportcert", "-keystore", key_path, "-alias", alias,
                                "-storepass:env", STORE], certificate_env, binary=True).stdout
        require(hashlib.sha256(certificate).hexdigest() == fingerprint, "Signing certificate mismatch")
        run_tool([tools["apksigner"], "sign", "--ks", key_path, "--ks-key-alias", alias,
                  "--ks-pass", "env:" + STORE, "--key-pass", "env:" + KEY,
                  "--out", signed_apk, aligned], passwords)
        run_tool([tools["jarsigner"], "-keystore", key_path, "-storepass:env", STORE,
                  "-keypass:env", KEY, "-signedjar", signed_aab, aab, alias], passwords)
    finally:
        passwords.clear()
        if "certificate_env" in locals():
            certificate_env.clear()
    report = run_tool([tools["apksigner"], "verify", "--verbose", "--print-certs", signed_apk], env).stdout
    verify_apk_signer(report, fingerprint)
    run_tool([tools["zipalign"], "-c", "-P", "16", "4", signed_apk], env)
    run_tool([tools["java"], ROOT / "scripts/VerifyBundle.java", signed_aab, fingerprint], env)
    require(inspect_packages(signed_apk, signed_aab, tools, env, unsigned=False) ==
            (receipt["versionCode"], receipt["versionName"]), "Signed package version mismatch")
    return signed_apk, signed_aab


def deliver(private, receipt, output, signed, fingerprint, unsigned_receipt_hash):
    require(not output.exists() and output.parent.is_dir(), "Use new private output directory")
    version = receipt["versionName"]
    output.mkdir(mode=0o700)
    try:
        hashes = {}
        for source, name in ((signed[0], f"uptivue-{version}.apk"), (signed[1], f"uptivue-{version}.aab"),
                             (private / "mapping.txt", "mapping.txt")):
            target = output / name
            shutil.copyfile(source, target)
            target.chmod(0o600)
            hashes[name] = sha256(target)
        record = {"commit": receipt["commit"], "applicationId": receipt["applicationId"],
                  "versionCode": receipt["versionCode"], "versionName": version,
                  "certificateSha256": fingerprint, "unsignedReceiptSha256": unsigned_receipt_hash,
                  "unsignedArtifacts": receipt["artifacts"], "artifacts": hashes,
                  "purpose": "private physical acceptance, not publication or store-upload authorization"}
        path = output / "acceptance.json"
        path.write_text(json.dumps(record, indent=2) + "\n", encoding="utf-8")
        path.chmod(0o600)
    except BaseException:
        shutil.rmtree(output)
        raise


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--commit", required=True)
    parser.add_argument("--prepared", required=True, type=Path)
    parser.add_argument("--receipt-sha256", required=True)
    parser.add_argument("--certificate", required=True)
    parser.add_argument("--keystore", required=True, type=Path)
    parser.add_argument("--alias", required=True)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    try:
        os.umask(0o077)
        require(os.environ.get("GITHUB_ACTIONS") != "true", "Permanent signing is local only")
        require(not any(os.environ.get(name) for name in (*SECRET_NAMES, STORE, KEY)), "Inherited signing configuration refused")
        require(sys.stdin.isatty(), "Interactive trusted terminal required")
        fingerprint = args.certificate.replace(":", "").lower()
        require(FINGERPRINT.fullmatch(fingerprint), "Expected independently verified certificate SHA-256")
        key_path = args.keystore.absolute()
        output, prepared = args.output.resolve(), args.prepared.resolve()
        require(not output.exists() and not output.is_relative_to(ROOT) and not output.is_relative_to(prepared),
                "Use new private output outside repository and prepared inputs")
        require(key_path.is_file() and not key_path.is_symlink() and
                not key_path.resolve().is_relative_to(ROOT) and not key_path.resolve().is_relative_to(prepared),
                "Existing signing key must be outside source and prepared inputs")
        java_home, sdk, tools = toolchain()
        with tempfile.TemporaryDirectory(prefix="uptivue-signing-") as directory:
            private = Path(directory)
            env = tool_environment(java_home, sdk, private)
            receipt = recover_prepared(prepared, private, args.commit, args.receipt_sha256)
            require(inspect_packages(private / "app-unsigned.apk", private / "app-unsigned.aab", tools, env, unsigned=True) ==
                    (receipt["versionCode"], receipt["versionName"]), "Prepared identity mismatch")
            signed = sign_packages(private, receipt, tools, env, key_path, args.alias, fingerprint,
                                   getpass.getpass("Keystore password: "), getpass.getpass("Key password: "))
            deliver(private, receipt, output, signed, fingerprint, args.receipt_sha256)
        print("Verified private signed acceptance artifacts:", output)
        return 0
    except (ValueError, OSError, KeyError, TypeError, subprocess.SubprocessError) as error:
        print("Signing or verification failed:", type(error).__name__, file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
