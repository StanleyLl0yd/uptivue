"""Reuse only the exact independently checked first discovery evidence."""

import hashlib
import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
import zipfile

from dependency_evidence import NS, DIGEST, validate_url
from verify_toolchain_discovery import rows

ZIP_SHA = "518e3d62956d3b50016fa861b233734259de3e246451319f79899a9a4d6a7de6"
MEMBERS = {
    "candidate-provenance.jsonl": "15ee3bd6b6dbfaf37ff490bc08ba3f9357fe0bd8aef688c012824fa4c8c8f922",
    "candidate-graph.json": "89dcb8bfc0998771a43c8a06a9aa6844b80a11dbbb3036b262185edf9280a1f9",
    "candidate-provenance-summary.json": "5f679c1459ca32e86ee90d5af0bee767c9cc04a3e32fc416a86ef06a213c9e2e",
    "verification-metadata.xml": "e7a4a14b7f89a342a2fb00ccf441c4a1168f74add4a157e59c8d25cfcf36759f",
}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def key(row):
    return tuple(row["coordinate"]), row["artifact"]


def prepare(archive, output):
    require(archive.stat().st_size <= 1024 * 1024, "Unexpected archive size")
    require(hashlib.sha256(archive.read_bytes()).hexdigest() == ZIP_SHA, "Archive digest mismatch")
    with zipfile.ZipFile(archive) as z:
        require(sorted(z.namelist()) == sorted(MEMBERS), "Unexpected members")
        data = {}
        for name, digest in MEMBERS.items():
            require(z.getinfo(name).file_size <= 2 * 1024 * 1024, "Oversized member")
            raw = z.read(name)
            require(hashlib.sha256(raw).hexdigest() == digest, "Member digest mismatch")
            data[name] = raw
    graph = json.loads(data["candidate-graph.json"])
    require(len(graph) == 10 and all(
        v["artifacts"] and not v.get("failure") and not v["artifactFailures"] and
        all("selected" in e and "failure" not in e for e in v["edges"])
        for v in graph.values()), "Incomplete first discovery")
    output.mkdir(parents=True, exist_ok=True)
    metadata = output / "first-discovery.xml"
    metadata.write_bytes(data["verification-metadata.xml"])
    discovered = {key(r): r["expected"] for r in rows(metadata)}
    frozen = {}
    for path in (Path("gradle/verification-metadata.xml"),
                 Path("tools/static-analysis/gradle/verification-metadata.xml")):
        for row in rows(path):
            previous = frozen.setdefault(key(row), row["expected"])
            require(previous == row["expected"], "Inconsistent frozen hashes")
    records = [json.loads(line) for line in data["candidate-provenance.jsonl"].splitlines()]
    checked = {}
    retained = fresh = 0
    for row in records:
        k = key(row)
        require(k not in checked and discovered.get(k) == row["expected"] and
                len(row["expected"]) == 1 and DIGEST.fullmatch(row["expected"][0]), "Invalid proof")
        if row["status"] == "retained-match":
            require(frozen.get(k) == row["expected"] == row["frozen"], "Frozen proof differs")
            retained += 1
        else:
            require(row["status"] == "match" and row["expected"] == [row["actual"]] and
                    row["method"] in ("publisher-repository-sha256", "fresh-authoritative-repository-bytes"),
                    "Unverified proof")
            validate_url(row["source"])
            fresh += 1
        checked[k] = row["expected"]
    require(checked == discovered and (retained, fresh) == (274, 100), "Incomplete proof")
    (output / "first-provenance.jsonl").write_bytes(data["candidate-provenance.jsonl"])
    print("Reused exact first discovery: 274 retained and 100 verified rows")


if __name__ == "__main__":
    require(len(sys.argv) == 3, "Archive and output directory required")
    prepare(Path(sys.argv[1]), Path(sys.argv[2]))
