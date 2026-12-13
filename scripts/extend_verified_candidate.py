#!/usr/bin/env python3
"""Reuse verified release inputs and verify the exact new detached build tool."""
import hashlib
import json
from pathlib import Path
import sys
import time
import urllib.error
import xml.etree.ElementTree as ET
import zipfile

from prepare_toolchain_candidate import META, NS, TAG, inventory, require
from dependency_evidence import CENTRAL, source_path, reacquire, published_checksum

ZIP_DIGEST = "2297d24e228e4b57efd870890a01f473bb394f3fb67cbce201ad844abc3a4445"
FILES = {
    "verification-metadata.xml": "1c98f3a25a1dedcdfbd3efa237a45f93890e6e748470398af4e61f0f9b255828",
    "added-artifacts.json": "a024eb1116527c809d585a53ff60530a9d52d9c5da42461509b8f0efe4272169",
    "release-inputs.json": "1cdc74231aef99c98aac9a12330e7faa98a6c5dcb733ada94b65c3ec3bbba247",
}
INPUTS = (
    (("org.jetbrains.kotlinx", "kotlinx-coroutines-bom", "1.10.2"), "kotlinx-coroutines-bom-1.10.2.pom"),
    (("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.10.2"), "kotlinx-coroutines-core-jvm-1.10.2.jar"),
    (("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.10.2"), "kotlinx-coroutines-core-jvm-1.10.2.module"),
    (("com.google.devtools.ksp", "symbol-processing-aa-embeddable", "2.3.15"), "symbol-processing-aa-embeddable-2.3.15.jar"),
    (("com.google.devtools.ksp", "symbol-processing-aa-embeddable", "2.3.15"), "symbol-processing-aa-embeddable-2.3.15.pom"),
)


def retry(operation):
    for attempt in range(3):
        try:
            return operation()
        except urllib.error.HTTPError as error:
            if error.code not in (429, 502, 503, 504) or attempt == 2:
                raise
            delay = error.headers.get("Retry-After", "")
            seconds = int(delay) if delay.isdigit() else 5 * (2 ** attempt)
            if seconds > 60:
                raise
            time.sleep(max(seconds, 1))
    raise AssertionError("Unreachable retry state")


def verify(url):
    actual, source, size = retry(lambda: reacquire(url))
    checksum = retry(lambda: published_checksum(url))
    if checksum is not None:
        digest, second_source = checksum
        method = "authoritative checksum and fresh bytes"
    else:
        digest, second_source, second_size = retry(lambda: reacquire(url))
        require(second_size == size, "Reacquisition length mismatch")
        method = "two fresh authoritative acquisitions"
    require(actual == digest and size > 0, "Artifact digest mismatch")
    return actual, source, second_source, method, size


def policy(root):
    node = root.find("g:configuration", NS)
    require(node is not None, "Missing verification policy")
    return ET.canonicalize(ET.tostring(node), strip_text=True)


def main():
    require(len(sys.argv) == 3, "Pinned archive and output directory required")
    archive, output = map(Path, sys.argv[1:])
    require(archive.stat().st_size <= 2 * 1024 * 1024, "Oversized prior evidence")
    require(hashlib.sha256(archive.read_bytes()).hexdigest() == ZIP_DIGEST, "Prior ZIP digest mismatch")
    with zipfile.ZipFile(archive) as z:
        data = {}
        for filename, digest in FILES.items():
            member = "_temp/candidate-evidence/" + filename
            require(z.namelist().count(member) == 1 and z.getinfo(member).file_size <= 2 * 1024 * 1024,
                    "Unexpected evidence member")
            raw = z.read(member)
            require(hashlib.sha256(raw).hexdigest() == digest, "Prior evidence digest mismatch")
            data[filename] = raw
    root = ET.parse(META).getroot()
    _, frozen = inventory(root)
    previous = ET.fromstring(data["verification-metadata.xml"])
    components, retained = inventory(previous)
    require(policy(previous) == policy(root), "Verification policy mismatch")
    require(all(retained.get(key) == value for key, value in frozen.items()), "Frozen artifact changed")
    old_additions = json.loads(data["added-artifacts.json"])
    expected = {(tuple(row["coordinate"]), row["artifact"]): (row["sha256"],) for row in old_additions}
    require(len(old_additions) == len(expected) == 192 and retained == frozen | expected,
            "Unexpected retained additions")
    release = json.loads(data["release-inputs.json"])
    require(len(release) == 47 and all(not row["failures"] for row in release),
            "Prior grouped resolution incomplete")
    output.mkdir(parents=True, exist_ok=True)
    proof = []
    for coord, filename in INPUTS:
        key = (coord, filename)
        require(key not in retained, "Artifact already verified; do not repeat")
        url = CENTRAL + source_path(coord, filename)
        actual, source, second_source, method, size = verify(url)
        component = components.get(coord)
        if component is None:
            component = ET.SubElement(previous.find("g:components", NS), TAG + "component",
                                      dict(zip(("group", "name", "version"), coord)))
            components[coord] = component
        artifact = ET.SubElement(component, TAG + "artifact", {"name": filename})
        ET.SubElement(artifact, TAG + "sha256", {"value": actual, "origin": "Exact authoritative artifact proof"})
        retained[key] = (actual,)
        proof.append({"coordinate": coord, "artifact": filename, "sha256": actual, "source": source,
                      "second_source": second_source, "method": method, "bytes": size})
        (output / "new-tool-proof.json").write_text(json.dumps(proof, indent=2) + "\n")
        print(":".join(coord), filename, "verified", flush=True)
    _, actual = inventory(previous)
    require(policy(previous) == policy(root) and actual == retained, "Unexpected metadata mutation")
    ET.register_namespace("", NS["g"])
    ET.register_namespace("xsi", "http://www.w3.org/2001/XMLSchema-instance")
    ET.indent(previous, space="   ")
    ET.ElementTree(previous).write(output / "verification-metadata.xml", encoding="UTF-8", xml_declaration=True)
    (output / "added-artifacts.json").write_text(json.dumps(old_additions + [
        {key: row[key] for key in ("coordinate", "artifact", "sha256")} for row in proof
    ], indent=2) + "\n")
    print("Retained verified additions: 192; new verified rows:", len(proof))


if __name__ == "__main__":
    main()
