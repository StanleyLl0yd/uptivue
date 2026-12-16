"""Shared release artifact checks; no build execution or signing credentials."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import stat
import subprocess
import zipfile

from verify_native_alignment import verify as verify_native
from verify_release_manifest import verify_manifest

FILES = ("app-unsigned.apk", "app-unsigned.aab", "mapping.txt")
SECRET_NAMES = (
    "ANDROID_KEYSTORE_BASE64", "ANDROID_KEYSTORE_PASSWORD",
    "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD", "ANDROID_APP_SIGNING_CERT_SHA256",
    "UPTIVUE_RELEASE_SIGNING_PROPERTIES", "UPTIVUE_CI_KEYSTORE", "UPTIVUE_CI_BLACKBOX",
)
FINGERPRINT = re.compile(r"[0-9a-f]{64}")
COMMIT = re.compile(r"[0-9a-f]{40}")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def inspect_badging(report):
    identity = re.search(
        r"^package: name='com\.sl\.uptivue' versionCode='([1-9][0-9]*)' versionName='((?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*))'",
        report, re.MULTILINE,
    )
    require(identity is not None, "Unexpected application identity or version")
    require("sdkVersion:'33'" in report.splitlines(), "Unexpected minSdk")
    require("targetSdkVersion:'37'" in report.splitlines(), "Unexpected targetSdk")
    require("application-debuggable" not in report, "Debuggable package refused")
    return int(identity.group(1)), identity.group(2)


def run_tool(args, env, *, binary=False, check=True):
    return subprocess.run(
        [str(arg) for arg in args], env=env, check=check, timeout=120,
        stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=not binary,
    )


def toolchain():
    java_home_value = os.environ.get("JAVA_HOME")
    sdk_value = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    require(java_home_value and sdk_value, "Set JAVA_HOME and ANDROID_HOME")
    java_home = Path(java_home_value).resolve()
    sdk = Path(sdk_value).resolve()
    require((sdk / "platforms/android-37.0/android.jar").is_file(), "Stable Android SDK 37.0 required")
    tools = {name: java_home / "bin" / name for name in ("java", "keytool", "jarsigner")}
    tools.update({name: sdk / "build-tools/37.0.0" / name for name in ("apksigner", "aapt", "zipalign")})
    tools["apkanalyzer"] = sdk / "cmdline-tools/latest/bin/apkanalyzer"
    require(all(path.is_file() and os.access(path, os.X_OK) for path in tools.values()), "Trusted JDK/SDK tools required")
    return java_home, sdk, tools


def tool_environment(java_home, sdk, private):
    env = {
        "JAVA_HOME": str(java_home), "ANDROID_HOME": str(sdk), "ANDROID_SDK_ROOT": str(sdk),
        "PATH": str(java_home / "bin") + ":/usr/bin:/bin",
        "HOME": str(private), "TMPDIR": str(private), "LC_ALL": "C",
    }
    version = run_tool([java_home / "bin/java", "-XshowSettings:properties", "-version"], env)
    require(re.search(r"^\s*java\.specification\.version = 21\s*$", version.stderr, re.MULTILINE), "JDK 21 required")
    return env


def regular(path):
    return path.is_file() and not path.is_symlink() and path.stat().st_size > 0


def check_archive(path, required, unsigned=False):
    require(regular(path), "Missing or linked package")
    with zipfile.ZipFile(path) as archive:
        entries = archive.infolist()
        names = {entry.filename for entry in entries}
        require(len(names) == len(entries), "Duplicate archive entries")
        require(required <= names, "Missing mandatory package entries")
        for entry in entries:
            name = entry.filename
            parts = name.rstrip("/").split("/")
            require(not name.startswith("/") and "\\" not in name and
                    all(part not in ("", ".", "..") for part in parts), "Unsafe archive entry")
            require(not stat.S_ISLNK(entry.external_attr >> 16), "Linked archive entry")
            require(not entry.flag_bits & 1, "Encrypted archive entry")
            upper = name.upper()
            top_meta = upper.startswith("META-INF/") and "/" not in upper[len("META-INF/"):]
            if unsigned and top_meta:
                require(not upper.endswith((".SF", ".RSA", ".DSA", ".EC")) and
                        not upper.startswith("META-INF/SIG-"), "Unexpected existing JAR signer")
    verify_native(path)


def inspect_packages(apk, aab, tools, env, unsigned):
    check_archive(apk, {"AndroidManifest.xml", "classes.dex"}, unsigned=unsigned)
    check_archive(aab, {"BundleConfig.pb", "base/manifest/AndroidManifest.xml", "base/dex/classes.dex"}, unsigned=unsigned)
    identity = inspect_badging(run_tool([tools["aapt"], "dump", "badging", apk], env).stdout)
    verify_manifest(run_tool([tools["apkanalyzer"], "manifest", "print", apk], env).stdout)
    if unsigned:
        require(run_tool([tools["apksigner"], "verify", apk], env, check=False).returncode != 0,
                "Expected unsigned APK")
    return identity


def stage_unsigned(sources, output, commit, identity):
    require(COMMIT.fullmatch(commit), "Expected full commit SHA")
    require(not output.exists() and output.parent.is_dir(), "Use new private output directory")
    require(len(sources) == len(FILES) and all(regular(path) for path in sources), "Missing unsigned artifacts")
    output.mkdir(mode=0o700)
    try:
        hashes = {}
        for source, name in zip(sources, FILES):
            destination = output / name
            shutil.copyfile(source, destination)
            destination.chmod(0o600)
            hashes[name] = sha256(destination)
        receipt = {"schema": 1, "commit": commit, "applicationId": "com.sl.uptivue",
                   "versionCode": identity[0], "versionName": identity[1], "artifacts": hashes,
                   "purpose": "unsigned release inputs for private acceptance"}
        receipt_path = output / "unsigned.json"
        receipt_path.write_text(json.dumps(receipt, indent=2) + "\n", encoding="utf-8")
        receipt_path.chmod(0o600)
        return sha256(receipt_path)
    except BaseException:
        shutil.rmtree(output)
        raise


def recover_prepared(source, private, commit, receipt_hash):
    require(COMMIT.fullmatch(commit) and FINGERPRINT.fullmatch(receipt_hash), "Expected trusted commit and receipt SHA-256")
    receipt_path = source / "unsigned.json"
    require(regular(receipt_path) and receipt_path.stat().st_size <= 8192, "Invalid unsigned receipt")
    raw = receipt_path.read_bytes()
    require(hashlib.sha256(raw).hexdigest() == receipt_hash, "Unsigned receipt digest mismatch")
    receipt = json.loads(raw)
    require(set(receipt) == {"schema", "commit", "applicationId", "versionCode", "versionName", "artifacts", "purpose"} and
            receipt["schema"] == 1 and receipt["commit"] == commit and receipt["applicationId"] == "com.sl.uptivue" and
            receipt["purpose"] == "unsigned release inputs for private acceptance", "Unexpected unsigned receipt")
    require(type(receipt["versionCode"]) is int and receipt["versionCode"] > 0 and
            isinstance(receipt["versionName"], str) and
            re.fullmatch(r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)", receipt["versionName"]),
            "Unexpected receipt version")
    hashes = receipt["artifacts"]
    require(isinstance(hashes, dict) and set(hashes) == set(FILES), "Unexpected unsigned input set")
    for name in FILES:
        expected = hashes[name]
        require(isinstance(expected, str) and FINGERPRINT.fullmatch(expected), "Invalid artifact digest")
        path = source / name
        require(regular(path), "Missing or linked prepared input")
        target = private / name
        shutil.copyfile(path, target)
        target.chmod(0o600)
        require(sha256(target) == expected, "Prepared artifact digest mismatch")
    return receipt
