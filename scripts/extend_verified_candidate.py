#!/usr/bin/env python3
"""Reuse exact candidate proof and verify the missing release inputs as a bounded batch."""
import hashlib
import json
from pathlib import Path
import sys
import re
import time
import urllib.error
import xml.etree.ElementTree as ET
import zipfile

from prepare_toolchain_candidate import META, NS, TAG, inventory, require
from dependency_evidence import (CENTRAL, GOOGLE, DIGEST, MAX_JSON, safe_segment, source_path,
                                 reacquire, published_checksum, open_source)

ZIP_DIGEST = "def0f8bc56882cd5afccec6a16cbed1cb6a89fed274bc6577623a66a012d3fb9"
FILES = {
    "verification-metadata.xml": "59876acee325af5fda17997ee2545cee7a79968e70aadac7fb36a6657f2c6aa6",
    "added-artifacts.json": "366ec140a4311949e699311753f78dfdfcb30a9cacdbe1547fd2af1d3024c815",
    "release-inputs.json": "54e8caeb1210bfb252081c7a82b6786eacbc7c6ad47f1c48e633ce014d1b21fc",
}
MISSING = re.compile(r"^\s*- ([\w.\-+]+) \(([\w.\-+]+:[\w.\-+]+:[\w.\-+]+)\) from repository ([\w.\-]+)", re.M)
SOURCES = {"Google": GOOGLE, "MavenRepo": CENTRAL}
ALIAS = (("androidx.room", "room-runtime-android", "2.8.5"), "room-runtime.aar")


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


def missing_inputs(raw):
    entries = json.loads(raw)
    require(len(entries) == 47 and sum(bool(row["failures"]) for row in entries) == 28,
            "Unexpected diagnostic inventory")
    inputs = {}
    for entry in entries:
        for failure in entry["failures"]:
            require("DependencyVerificationException: Dependency verification failed" in failure,
                    "Unexpected non-verification failure")
            matches = MISSING.findall(failure)
            require(bool(matches), "Missing artifact detail")
            for filename, coordinate, repository in matches:
                coord = tuple(safe_segment(part) for part in coordinate.split(":"))
                key = (coord, safe_segment(filename))
                require(len(coord) == 3 and repository in SOURCES, "Unexpected artifact source")
                previous = inputs.setdefault(key, SOURCES[repository])
                require(previous == SOURCES[repository], "Conflicting artifact sources")
    require(len(inputs) == 39 and ALIAS in inputs, "Unexpected missing-artifact inventory")
    # Resolve module metadata before the sole noncanonical artifact.
    return sorted(inputs.items(), key=lambda row: (row[0] == ALIAS, row[0]))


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


def reuse_partial(path, inputs):
    require(path.stat().st_size <= 1024 * 1024, "Oversized partial archive")
    require(hashlib.sha256(path.read_bytes()).hexdigest() ==
            "a4a84e5a51c49a669f20bc628e7ddfeabe29d2d59f9e838db7119915ef957343", "Partial ZIP digest mismatch")
    with zipfile.ZipFile(path) as archive:
        name = "_temp/candidate-evidence/new-release-proof.json"
        require(archive.namelist().count(name) == 1 and archive.getinfo(name).file_size <= 65536,
                "Invalid partial proof member")
        raw = archive.read(name)
    require(hashlib.sha256(raw).hexdigest() ==
            "2ef135455fd0c961645690b9aea2d35f441b3c46725c2e4df39b205fd066b90c", "Partial proof digest mismatch")
    rows = json.loads(raw)
    result = {}
    for row in rows:
        key = (tuple(row["coordinate"]), row["artifact"])
        require(key in inputs and key != ALIAS and key not in result, "Unexpected partial row")
        url = inputs[key] + source_path(*key)
        method = row["method"]
        require(method in ("authoritative checksum and fresh bytes", "two fresh authoritative acquisitions"),
                "Unexpected proof method")
        second = url + ".sha256" if method == "authoritative checksum and fresh bytes" else url
        require(row["source"] == url and row["second_source"] == second and
                DIGEST.fullmatch(row["sha256"]) and type(row["bytes"]) is int and row["bytes"] > 0,
                "Invalid partial proof row")
        result[key] = row
    require(len(rows) == len(result) == 38 and set(result) == set(inputs) - {ALIAS},
            "Incomplete partial proof")
    return result


def alias_url(coord, filename, repository, retained):
    module_name = f"{coord[1]}-{coord[2]}.module"
    expected = retained[(coord, module_name)]
    module_url = repository + source_path(coord, module_name)

    def download():
        with open_source(module_url) as response:
            return response.read(MAX_JSON + 1)

    raw = retry(download)
    require(len(raw) <= MAX_JSON and expected == (hashlib.sha256(raw).hexdigest(),),
            "Alias module metadata differs from verified bytes")
    module = json.loads(raw)
    identity = tuple(module["component"][k] for k in ("group", "module", "version"))
    if identity != coord:
        parent = ("androidx.room", "room-runtime", "2.8.5")
        parent_filename = "room-runtime-2.8.5.module"
        require(coord == ALIAS[0] and identity == parent and
                module["component"].get("url") == "../../room-runtime/2.8.5/room-runtime-2.8.5.module",
                "Unexpected multiplatform parent identity")
        parent_url = repository + source_path(parent, parent_filename)

        def download_parent():
            with open_source(parent_url) as response:
                return response.read(MAX_JSON + 1)

        parent_raw = retry(download_parent)
        require(len(parent_raw) <= MAX_JSON and retained[(parent, parent_filename)] ==
                (hashlib.sha256(parent_raw).hexdigest(),), "Parent metadata differs from verified bytes")
        parent_module = json.loads(parent_raw)
        require(tuple(parent_module["component"][k] for k in ("group", "module", "version")) == parent,
                "Unexpected parent identity")
        targets = [variant.get("available-at", {}) for variant in parent_module["variants"]]
        require(any(tuple(target.get(k) for k in ("group", "module", "version")) == coord and
                    target.get("url") == "../../room-runtime-android/2.8.5/room-runtime-android-2.8.5.module"
                    for target in targets), "Missing exact parent-to-Android variant link")
    matches = {
        (safe_segment(f["url"]), f["sha256"], f["size"])
        for variant in module["variants"] for f in variant.get("files", [])
        if f.get("name") == filename
    }
    require(len(matches) == 1, "Ambiguous alias mapping")
    resolved, digest, size = matches.pop()
    require(DIGEST.fullmatch(digest) and type(size) is int and size > 0 and resolved.endswith(".aar"),
            "Invalid alias metadata")
    return repository + source_path(coord, resolved), digest, size, module_url


def policy(root):
    node = root.find("g:configuration", NS)
    require(node is not None, "Missing verification policy")
    return ET.canonicalize(ET.tostring(node), strip_text=True)


def main():
    require(len(sys.argv) == 4, "Pinned archive, partial proof and output directory required")
    archive, partial, output = map(Path, sys.argv[1:])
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
    require(len(old_additions) == len(expected) == 151 and retained == frozen | expected,
            "Unexpected retained additions")
    output.mkdir(parents=True, exist_ok=True)
    proof = []
    inputs = dict(missing_inputs(data["release-inputs.json"]))
    reused = reuse_partial(partial, inputs)
    for (coord, filename), repository in inputs.items():
        key = (coord, filename)
        require(key not in retained, "Artifact already verified; do not repeat")
        url = repository + source_path(coord, filename)
        mapping = {}
        if key == ALIAS:
            url, declared, declared_size, module_url = alias_url(coord, filename, repository, retained)
            mapping = {"module_url": module_url, "resolved_url": url}
        if key in reused:
            row = reused[key]
            actual, source, second_source, method, size = (
                row[k] for k in ("sha256", "source", "second_source", "method", "bytes")
            )
        else:
            actual, source, second_source, method, size = verify(url)
        if mapping:
            require(actual == declared and size == declared_size, "Alias bytes differ from module")
        component = components.get(coord)
        if component is None:
            component = ET.SubElement(previous.find("g:components", NS), TAG + "component",
                                      dict(zip(("group", "name", "version"), coord)))
            components[coord] = component
        artifact = ET.SubElement(component, TAG + "artifact", {"name": filename})
        ET.SubElement(artifact, TAG + "sha256", {"value": actual, "origin": "Exact authoritative artifact proof"})
        retained[key] = (actual,)
        proof.append({"coordinate": coord, "artifact": filename, "sha256": actual, "source": source,
                      "second_source": second_source, "method": method, "bytes": size} | mapping)
        (output / "new-release-proof.json").write_text(json.dumps(proof, indent=2) + "\n")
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
    print("Retained verified additions: 151; reused partial rows:", len(reused), "new verified rows:", len(proof) - len(reused))


if __name__ == "__main__":
    main()
