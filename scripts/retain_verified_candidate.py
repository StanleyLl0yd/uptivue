#!/usr/bin/env python3
"""Retain the exact already verified candidate bytes and provenance; never acquire new hashes."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import zipfile
import xml.etree.ElementTree as ET

from prepare_toolchain_candidate import META, NS, inventory, require

FINAL = 16693622118
PREFIX = "_temp/candidate-evidence/"
ARCHIVES = {
    16683771116: "5d5e2fdd856fc5227c79f6ac7de41bc501feb3242f7d3b0c21d1870e2e7f9e91",
    16683433158: "796f8baa49c7c6e7f4ec481106201c33a9cadb7c9503d2c691092725f94a8f4b",
    16686002015: "2c47ef1292efe9f8c17cd04f8785fa004037f3521e8de594b6b4757d31f1572e",
    16686426423: "def0f8bc56882cd5afccec6a16cbed1cb6a89fed274bc6577623a66a012d3fb9",
    16688055726: "fdcd2c52e05c4e6f7b5ce05d93057772ddb06a145225bbde2ba514e7939955e1",
    16690708783: "2297d24e228e4b57efd870890a01f473bb394f3fb67cbce201ad844abc3a4445",
    16689969959: "d63999ef8646fb140c5dcc30cb96ec03de62dae4b0cf0efd2b48f5d0586fafa2",
    16692633315: "5f482b73db6e15a51655848f3958c9f22d176b68269077f8070922c5a555772e",
    FINAL: "6cc4c2ca454c3f0cede42bcc03d9617919c8c665e51fae2e31df8c3e45fcd095",
}
INPUTS = {
    "verification-metadata.xml": "2fa5be613d7f4751fc241009ea1e510cbab5ada8ec60334acd555619585e98ea",
    "app.gradle.lockfile": "4ba691570c15fe13132dc246ef7ace577de500ac21f69a70093e12008b9bfeaf",
    "core.gradle.lockfile": "6816b84768abdfe3aa7d5d11a2c07e5e5a7803e91100b36c0819bcbf2045cc60",
    "added-artifacts.json": "6c60be86d8ca1218280d80eb9b2f072e383f3de6a991e0121668f6a724e3ec5b",
    "release-inputs.json": "1cdc74231aef99c98aac9a12330e7faa98a6c5dcb733ada94b65c3ec3bbba247",
}
PROOFS = (
    (16683771116, "candidate-provenance.jsonl", "929bef567ecbf19fea31f21f0af5dd81292c91a1b643fc96c4b423607def1a12", 142),
    (16683433158, PREFIX + "verified-plugin-markers.json", "439e7aea3217dd25379c861b6f84bf39147f7fad6902f7fe464e66228b49bf6b", 3),
    (16686002015, PREFIX + "verified-gradle-runtime-inputs.json", "cbc9c8abf7f1f6a291089b7cc42ef39f26a11ff46b55dc4d03bd46146a16c528", 4),
    (16686426423, PREFIX + "new-compiler-proof.json", "b750d459bb2494a252f525eebb68aee63bef46a2b5d5559f8af2025bb36eb84d", 2),
    (16688055726, PREFIX + "new-release-proof.json", "b278cc5458115c536f07ef1a9ac4c4cf21c5d93f4c97f341b10e4c77db59d5dc", 39),
    (16690708783, PREFIX + "new-tool-proof.json", "31c396c9df7bd72492252b169e74b4ff293b4f65b1b8c3714cbc82fd0968abd8", 2),
    (16689969959, PREFIX + "new-tool-proof.json", "709ceaf1afdfe794d59cad3c7185a2b4eef3e3ab75eabf1fa9cec1897f106095", 5),
    (16692633315, PREFIX + "new-tool-proof.json", "ceaf2a72afe3302507582b664692a695e15862c8a8cf60871d047f5814c31d2b", 20),
    (FINAL, PREFIX + "new-tool-proof.json", "69b6087f730815d37790b0d38685807c74049998adb0842d18507275ceb4bf9c", 2),
)


def read_member(directory, identifier, name, digest):
    path = directory / f"{identifier}.zip"
    require(path.stat().st_size <= 2 * 1024 * 1024, "Oversized archive")
    require(hashlib.sha256(path.read_bytes()).hexdigest() == ARCHIVES[identifier], "Archive digest mismatch")
    with zipfile.ZipFile(path) as archive:
        require(archive.namelist().count(name) == 1, "Missing or duplicate member")
        require(archive.getinfo(name).file_size <= 1024 * 1024, "Oversized member")
        data = archive.read(name)
    require(hashlib.sha256(data).hexdigest() == digest, "Member digest mismatch")
    return data


def prepare(directory, output):
    output.mkdir(parents=True, exist_ok=True)
    data = {name: read_member(directory, FINAL, PREFIX + name, digest) for name, digest in INPUTS.items()}
    old = ET.parse(META).getroot()
    new = ET.fromstring(data["verification-metadata.xml"])
    policy = lambda root: ET.canonicalize(ET.tostring(root.find("g:configuration", NS)), strip_text=True)
    require(policy(old) == policy(new), "Verification policy changed")
    _, baseline = inventory(old)
    _, actual = inventory(new)
    additions = json.loads(data["added-artifacts.json"])
    expected = {(tuple(row["coordinate"]), row["artifact"]): (row["sha256"],) for row in additions}
    require(len(additions) == len(expected) == 219 and not baseline.keys() & expected.keys() and
            actual == baseline | expected, "Unexpected artifact inventory")
    release = json.loads(data["release-inputs.json"])
    require(len(release) == 47 and all(not row["failures"] for row in release), "Incomplete prior resolution")
    for name, raw in data.items():
        (output / name).write_bytes(raw)
    print("Exact frozen candidate inputs:", len(actual), "retained baseline", len(baseline),
          "verified additions", len(expected))
    return expected


def retain_proof(directory, output, expected):
    records = []
    observed = {}
    for identifier, name, digest, count in PROOFS:
        raw = read_member(directory, identifier, name, digest)
        if name.endswith(".jsonl"):
            rows = [json.loads(line) for line in raw.splitlines()]
            rows = [row for row in rows if row["status"] == "match"]
        else:
            rows = json.loads(raw)
        require(len(rows) == count, "Unexpected proof count")
        for row in rows:
            key = (tuple(row["coordinate"]), row["artifact"])
            actual = row.get("sha256", row.get("actual"))
            require(key not in observed and expected.get(key) == (actual,), "Proof differs from candidate")
            if "expected" in row:
                require(row["expected"] == [actual], "Independent proof mismatch")
            observed[key] = (actual,)
            records.append({"artifact_id": identifier, "archive_sha256": ARCHIVES[identifier],
                            "member": name, "member_sha256": digest, "proof": row})
    require(observed == expected, "Incomplete provenance")
    path = output / "candidate-provenance.jsonl"
    path.write_text("".join(json.dumps(row, separators=(",", ":"), sort_keys=True) + "\n" for row in records))
    print("Retained exact source proof rows:", len(records))


def emit(output):
    # Only pinned dependency inputs and reviewed provenance; never runner environment or arbitrary files.
    for name in ("verification-metadata.xml", "app.gradle.lockfile", "core.gradle.lockfile",
                 "added-artifacts.json", "candidate-provenance.jsonl"):
        raw = (output / name).read_bytes()
        encoded = base64.b64encode(raw).decode("ascii")
        print("FROZEN-START", name, len(raw), hashlib.sha256(raw).hexdigest(), flush=True)
        for index, offset in enumerate(range(0, len(encoded), 2048)):
            print("FROZEN-DATA", name, index, encoded[offset:offset + 2048], flush=True)
        print("FROZEN-END", name, flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archives", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--retain", action="store_true")
    args = parser.parse_args()
    expected = prepare(args.archives, args.output)
    if args.retain:
        retain_proof(args.archives, args.output, expected)
        emit(args.output)


if __name__ == "__main__":
    main()
