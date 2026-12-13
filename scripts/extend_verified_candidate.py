#!/usr/bin/env python3
"""Reuse exact verified candidate rows; add only newly required compiler input proof."""
import hashlib
import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
import zipfile

from prepare_toolchain_candidate import META, NS, TAG, inventory, require
from dependency_evidence import CENTRAL, source_path, reacquire, published_checksum

ZIP_DIGEST = "2c47ef1292efe9f8c17cd04f8785fa004037f3521e8de594b6b4757d31f1572e"
FILES = {
    "verification-metadata.xml": "359d64af98ee773130e6d0b85e687195b9235b27da3f57a2ccfdc3e7fa9405df",
    "added-artifacts.json": "783286d11653c9f203491f80af3452e1ac1bcacf0a584c34c7b8e01c0ec78766",
}
INPUTS = [
    (("org.jetbrains.kotlin", "kotlin-stdlib", "2.5.0"), "kotlin-stdlib-2.5.0.jar"),
    (("org.jetbrains.kotlin", "kotlin-stdlib", "2.5.0"), "kotlin-stdlib-2.5.0.module"),
]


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
    require(len(old_additions) == len(expected) == 149 and retained == frozen | expected,
            "Unexpected retained additions")
    output.mkdir(parents=True, exist_ok=True)
    proof = []
    for coord, filename in INPUTS:
        url = CENTRAL + source_path(coord, filename)
        actual, source, size = reacquire(url)
        checksum = published_checksum(url)
        if checksum is not None:
            digest, second_source = checksum
            method = "authoritative checksum and fresh bytes"
        else:
            digest, second_source, second_size = reacquire(url)
            require(second_size == size, "Reacquisition length mismatch")
            method = "two fresh authoritative acquisitions"
        require(actual == digest and size > 0, "Artifact digest mismatch")
        key = (coord, filename)
        require(key not in retained, "Artifact already verified; do not repeat")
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
        (output / "new-compiler-proof.json").write_text(json.dumps(proof, indent=2) + "\n")
    _, actual = inventory(previous)
    require(policy(previous) == policy(root) and actual == retained, "Unexpected metadata mutation")
    ET.register_namespace("", NS["g"])
    ET.register_namespace("xsi", "http://www.w3.org/2001/XMLSchema-instance")
    ET.indent(previous, space="   ")
    ET.ElementTree(previous).write(output / "verification-metadata.xml", encoding="UTF-8", xml_declaration=True)
    (output / "added-artifacts.json").write_text(json.dumps(old_additions + [
        {key: row[key] for key in ("coordinate", "artifact", "sha256")} for row in proof
    ], indent=2) + "\n")
    print("Retained verified additions: 149; new verified additions:", len(proof))


if __name__ == "__main__":
    main()
