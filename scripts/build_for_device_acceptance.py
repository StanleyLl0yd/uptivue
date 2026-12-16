#!/usr/bin/env python3
"""Prepare unsigned release acceptance inputs without permanent signing material."""
import argparse
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

from acceptance_artifacts import (SECRET_NAMES, inspect_badging, inspect_packages, sha256,
                                  stage_unsigned, tool_environment, toolchain)

ROOT = Path(__file__).resolve().parents[1]
ORIGINS = {
    "https://github.com/StanleyLl0yd/uptivue.git",
    "https://github.com/StanleyLl0yd/uptivue",
    "git@github.com:StanleyLl0yd/uptivue.git",
    "ssh://git@github.com/StanleyLl0yd/uptivue.git",
}
WRAPPER_SHA = "621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def command(*args, env=None, capture=True):
    return subprocess.run(
        args, cwd=ROOT, env=env, check=True, text=True,
        stdout=subprocess.PIPE if capture else None,
        stderr=subprocess.STDOUT if capture else None,
    ).stdout


def git(*args):
    return command("git", *args).strip()


def verify_checkout(expected):
    require(re.fullmatch(r"[a-f0-9]{40}", expected), "Expected a full verified commit SHA")
    require(git("branch", "--show-current") == "main", "Use the protected main branch")
    require(git("rev-parse", "HEAD") == expected, "Unexpected local commit")
    require(not git("status", "--porcelain", "--untracked-files=all"), "Working tree is not clean")
    require(git("remote", "get-url", "origin") in ORIGINS, "Unexpected origin")
    command("git", "fetch", "--no-tags", "origin", "refs/heads/main")
    require(git("rev-parse", "FETCH_HEAD") == expected, "Remote main differs from verified commit")


def build(args):
    require(os.environ.get("GITHUB_ACTIONS") != "true", "Local acceptance preparation only")
    require(not any(os.environ.get(key) for key in SECRET_NAMES), "Remove inherited signing configuration")
    output = args.output.resolve()
    require(not output.exists() and not output.is_relative_to(ROOT), "Use new private output outside repository")
    verify_checkout(args.commit)
    require(sha256(ROOT / "gradle/wrapper/gradle-wrapper.jar") == WRAPPER_SHA, "Gradle wrapper checksum mismatch")
    java_home, sdk, tools = toolchain()
    with tempfile.TemporaryDirectory(prefix="uptivue-unsigned-") as directory:
        private = Path(directory)
        env = tool_environment(java_home, sdk, private)
        env["GRADLE_USER_HOME"] = str(private / "gradle")
        command(str(ROOT / "gradlew"), "--no-daemon", "--no-build-cache", "--no-configuration-cache",
                "--dependency-verification=strict", "--project-cache-dir", str(private / "project-cache"),
                "clean", ":app:bundleRelease", ":app:assembleRelease", env=env, capture=False)
        require(not git("status", "--porcelain", "--untracked-files=all"), "Tracked build baseline changed")
        apk = ROOT / "app/build/outputs/apk/release/app-release-unsigned.apk"
        aab = ROOT / "app/build/outputs/bundle/release/app-release.aab"
        mapping = ROOT / "app/build/outputs/mapping/release/mapping.txt"
        identity = inspect_packages(apk, aab, tools, env, unsigned=True)
        digest = stage_unsigned((apk, aab, mapping), output, args.commit, identity)
    print("Unsigned private acceptance inputs:", output)
    print("Unsigned receipt SHA-256:", digest)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--commit", required=True, help="Independently reviewed and verified protected main SHA")
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    try:
        os.chdir(ROOT)
        os.umask(0o077)
        build(args)
        return 0
    except (ValueError, OSError, subprocess.SubprocessError) as error:
        print("Unsigned preparation failed:", type(error).__name__, file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
