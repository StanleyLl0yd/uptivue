#!/usr/bin/env python3
"""Compare discovery metadata against frozen M1 hashes; independently check new rows."""
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

from dependency_evidence import NS, DIGEST, safe_segment, inspect_artifact

ROOT = Path(__file__).resolve().parents[1]


def rows(path):
    result = []
    for component in ET.parse(path).getroot().findall("g:components/g:component", NS):
        coordinate = tuple(safe_segment(component.attrib[k]) for k in ("group", "name", "version"))
        for artifact in component.findall("g:artifact", NS):
            filename = safe_segment(artifact.attrib["name"])
            hashes = sorted({entry.attrib["value"] for entry in artifact.findall("g:sha256", NS)})
            if len(hashes) != 1 or not DIGEST.fullmatch(hashes[0]):
                raise ValueError(f"No unique SHA-256 for {coordinate}/{filename}")
            result.append({"metadata": str(path.relative_to(ROOT)) if path.is_relative_to(ROOT) else path.name,
                           "coordinate": coordinate, "artifact": filename, "expected": hashes})
    if not result:
        raise ValueError("Empty inventory")
    return result


def main():
    directory = Path(sys.argv[1])
    baseline = {}
    paths = [ROOT / "gradle/verification-metadata.xml",
             ROOT / "tools/static-analysis/gradle/verification-metadata.xml"]
    if len(sys.argv) == 3:
        paths.append(Path(sys.argv[2]))
    elif len(sys.argv) != 2:
        raise ValueError("Unexpected arguments")
    for path in paths:
        for row in rows(path):
            key = (row["coordinate"], row["artifact"])
            prior = baseline.setdefault(key, row["expected"])
            if prior != row["expected"]:
                raise ValueError(f"Inconsistent frozen baseline: {key}")
    candidate = rows(directory / "verification-metadata.xml")

    def verify(row):
        key = (row["coordinate"], row["artifact"])
        if key in baseline:
            status = "retained-match" if baseline[key] == row["expected"] else "frozen-mismatch"
            return row | {"status": status, "frozen": baseline[key]}
        return inspect_artifact(row, candidate)

    counts = Counter()
    with (directory / "candidate-provenance.jsonl").open("w") as stream:
        with ThreadPoolExecutor(max_workers=4) as pool:
            for record in pool.map(verify, candidate):
                stream.write(json.dumps(record) + "\n")
                stream.flush()
                counts[record["status"]] += 1
    print("Candidate artifact evidence:", dict(counts))
    (directory / "candidate-provenance-summary.json").write_text(json.dumps(dict(counts), indent=2) + "\n")
    return int(any(status not in ("match", "retained-match") for status in counts))


if __name__ == "__main__":
    sys.exit(main())
