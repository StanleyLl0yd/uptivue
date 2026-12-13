#!/usr/bin/env python3
"""Verify M2-only artifact additions against the exact already checked M1 inventory."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

from dependency_evidence import NS, DIGEST, inventory, inspect_artifact

ROOT = Path(__file__).resolve().parents[1]
BASE_BLOB = "699a80ca45be22d5680203b80edef3ac9a5534fd"
STATIC_BLOB = "8c502d270ba2e95d8983b53dc804f225f0e95050"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def git_blob(data):
    return hashlib.sha1(f"blob {len(data)}\0".encode() + data, usedforsecurity=False).hexdigest()


def rows(root):
    result = {}
    for component in root.findall("g:components/g:component", NS):
        coordinate = tuple(component.attrib[k] for k in ("group", "name", "version"))
        for artifact in component.findall("g:artifact", NS):
            key = (coordinate, artifact.attrib["name"])
            hashes = sorted({h.attrib["value"] for h in artifact.findall("g:sha256", NS)})
            require(key not in result and len(hashes) == 1 and DIGEST.fullmatch(hashes[0]),
                    "Invalid or duplicate frozen artifact")
            result[key] = hashes
    return result


def main():
    require(len(sys.argv) == 3, "Exact baseline XML and evidence directory required")
    base = Path(sys.argv[1]).read_bytes()
    require(git_blob(base) == BASE_BLOB, "M1 baseline blob mismatch")
    static = (ROOT / "tools/static-analysis/gradle/verification-metadata.xml").read_bytes()
    require(git_blob(static) == STATIC_BLOB, "Static inventory changed")
    old_root = ET.fromstring(base)
    new_root = ET.parse(ROOT / "gradle/verification-metadata.xml").getroot()
    require(ET.tostring(old_root.find("g:configuration", NS)) ==
            ET.tostring(new_root.find("g:configuration", NS)), "Verification policy changed")
    old, new = rows(old_root), rows(new_root)
    require(len(old) == 960 and len(new) == 977 and len(rows(ET.fromstring(static))) == 89,
            "Unexpected inventory size")
    require(all(new.get(key) == value for key, value in old.items()), "Previously verified artifact changed")
    added = new.keys() - old.keys()
    require(len(added) == 17, "Unexpected delta")
    _, artifacts = inventory()
    delta = [row for row in artifacts if row["metadata"] == "gradle/verification-metadata.xml" and
             (tuple(row["coordinate"]), row["artifact"]) in added]
    require(len(delta) == 17, "Incomplete delta")
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    counts = Counter()
    with (output / "m2-new-provenance.jsonl").open("w") as stream:
        for row in delta:
            # Resolve the noncanonical AAR filename using frozen Gradle module metadata.
            result = inspect_artifact(row, artifacts, resolve_name=(row["artifact"] == "okhttp.aar"))
            counts[result["status"]] += 1
            stream.write(json.dumps(result) + "\n")
            stream.flush()
            print(row["coordinate"], row["artifact"], result["status"], flush=True)
    report = {"retained_m1_rows": 1049, "new_rows": 17, "new_results": dict(counts),
              "complete": counts == {"match": 17},
              "scope": "Exact M2 delta; previous M1 evidence and independent acceptance remain required."}
    (output / "summary.json").write_text(json.dumps(report, indent=2) + "\n")
    print(report)
    return 0 if report["complete"] else 1


if __name__ == "__main__":
    sys.exit(main())
