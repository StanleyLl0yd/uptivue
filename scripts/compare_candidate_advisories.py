#!/usr/bin/env python3
"""Fresh OSV scan of frozen M2 and both exact candidate discovery inventories."""
from collections import defaultdict
import hashlib
import json
from pathlib import Path
import sys
import zipfile

from dependency_evidence import inventory, safe_segment, scan_advisories

ARCHIVES = {
    "agp941": ("5d5e2fdd856fc5227c79f6ac7de41bc501feb3242f7d3b0c21d1870e2e7f9e91", "49131576137"),
    "agp953": ("97111bc518a9474c548dbff3339f125513f424b27b3742ded1bf3e271db66713", "49131975246"),
}
GROUPS = ("m2-frozen", "m2-runtime", "agp941-plugins", "agp941-processors", "agp953-plugins")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def selected(path, label):
    digest, run = ARCHIVES[label]
    require(path.stat().st_size <= 2 * 1024 * 1024, "Unexpected discovery ZIP size")
    require(hashlib.sha256(path.read_bytes()).hexdigest() == digest, "Discovery ZIP hash mismatch")
    with zipfile.ZipFile(path) as archive:
        name = "candidate-graph.json"
        require(archive.namelist().count(name) == 1 and archive.getinfo(name).file_size <= 16 * 1024 * 1024,
                "Invalid discovery graph member")
        graph = json.loads(archive.read(name))
    expected = {"plugins", "processors"} if label == "agp941" else {"plugins"}
    require(expected <= graph.keys(), "Missing required discovery scope")
    result = {}
    for scope in sorted(expected):
        row = graph[scope]
        require(row["artifacts"] and not row.get("failure") and not row["artifactFailures"] and
                all("selected" in edge and "failure" not in edge for edge in row["edges"]),
                f"Unresolved graph {label}:{scope}")
        coordinates = set()
        for artifact in row["artifacts"]:
            coord = tuple(safe_segment(part) for part in artifact["coordinate"].split(":"))
            require(len(coord) == 3, "Unexpected selected module coordinate")
            coordinates.add(coord)
        result[label + "-" + scope] = coordinates
    return result


def main():
    require(len(sys.argv) == 4, "Two pinned discovery archives and output directory required")
    output = Path(sys.argv[3])
    output.mkdir(parents=True, exist_ok=True)
    frozen, _ = inventory()
    scopes = {
        "m2-frozen": {tuple(row["coordinate"]) for row in frozen},
        "m2-runtime": {tuple(row["coordinate"]) for row in frozen if row["runtime"]},
    }
    scopes.update(selected(Path(sys.argv[1]), "agp941"))
    scopes.update(selected(Path(sys.argv[2]), "agp953"))
    require(set(scopes) == set(GROUPS), "Unexpected comparison scopes")
    reverse = defaultdict(list)
    for scope, coords in scopes.items():
        for coord in coords:
            reverse[coord].append(scope)
    components = [{"coordinate": coord, "scopes": sorted(labels)} for coord, labels in sorted(reverse.items())]
    success = scan_advisories(components, output)
    data = json.loads((output / "advisories.json").read_text())
    summary = {}
    for scope, coordinates in scopes.items():
        hits = [row for row in data["queried"] if scope in row["scopes"] and row["matches"]]
        ids = sorted({match["id"] for row in hits for match in row["matches"]})
        summary[scope] = {"coordinates": len(coordinates),
                          "queried": sum(scope in row["scopes"] for row in data["queried"]),
                          "affected_coordinates": len(hits), "advisory_ids": ids,
                          "affected": [{"coordinate": row["coordinate"],
                                        "ids": sorted(m["id"] for m in row["matches"])} for row in hits]}
    left, right = (set(summary[key]["advisory_ids"]) for key in ("agp941-plugins", "agp953-plugins"))
    report = {"scope": "Frozen M2 inventory and selected candidate plugin/processor graphs only; no candidate app/UTP coverage or reachability inference.",
              "complete": success, "scopes": summary, "agp_comparison": {
                  "only_941": sorted(left - right), "only_953": sorted(right - left), "common": sorted(left & right)}}
    (output / "comparison.json").write_text(json.dumps(report, indent=2) + "\n")
    for scope, row in summary.items():
        print(scope, row["queried"], "/", row["coordinates"], "affected", row["affected_coordinates"],
              "unique advisories", len(row["advisory_ids"]))
    print("AGP advisory differences:", report["agp_comparison"])
    return 0 if success else 1


if __name__ == "__main__":
    sys.exit(main())
