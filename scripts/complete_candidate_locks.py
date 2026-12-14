#!/usr/bin/env python3
"""Verify precisely scoped lock changes and reuse the exact already completed OSV scan."""
from collections import defaultdict
import hashlib
import json
from pathlib import Path
import sys
import zipfile

from dependency_evidence import inventory, scan_advisories

ARCHIVE = "95a8c7474c957a33d0281741b9f5dba6a678b67c80b311c49e7fef1511068639"
MEMBERS = {
    "advisories.json": "39f5760850d44a64e32557c408ec6bf6af9e19fb0f54708e906281baf1f8d763",
    "release-inputs.json": "1cdc74231aef99c98aac9a12330e7faa98a6c5dcb733ada94b65c3ec3bbba247",
}
SCOPES = {"hiltAnnotationProcessorReleaseAndroidTest", "hiltAnnotationProcessorReleaseUnitTest",
          "kotlinAbiValidationCompatClasspath"}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def prepare(archive, output):
    require(archive.stat().st_size <= 2 * 1024 * 1024, "Oversized prior archive")
    require(hashlib.sha256(archive.read_bytes()).hexdigest() == ARCHIVE, "Prior archive digest mismatch")
    output.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive) as z:
        for name, digest in MEMBERS.items():
            require(z.namelist().count(name) == 1 and z.getinfo(name).file_size <= 2 * 1024 * 1024,
                    "Unexpected prior member")
            raw = z.read(name)
            require(hashlib.sha256(raw).hexdigest() == digest, "Prior member digest mismatch")
            (output / name).write_bytes(raw)
    prior = json.loads((output / "advisories.json").read_text())
    require(len(prior["queried"]) == prior["inventory_count"] == 724 and
            not prior["unresolved"] and not prior["unresolved_details"], "Prior OSV scan incomplete")


def scope_map(path):
    result = defaultdict(set)
    for line in path.read_text().splitlines():
        if not line or line.startswith("#"):
            continue
        coordinate, names = line.split("=", 1)
        for name in names.split(","):
            if name:
                values = result[name]
                if coordinate != "empty":
                    values.add(coordinate)
    return dict(result)


def validate_locks(before, after, output):
    old, new = scope_map(before), scope_map(after)
    require(set(old) == set(new), "Lock configuration set changed")
    changed = {key for key in old if old[key] != new[key]}
    require(changed == SCOPES, f"Unexpected changed lock scope: {changed}")
    for scope in sorted(SCOPES):
        require(new[scope], f"Empty refreshed scope: {scope}")
        require(not any("room-compiler:2.8.4" in item or "hilt-compiler:2.60.1" in item or
                        "kotlin-build-tools-compat:2.4.20" in item for item in new[scope]),
                f"Stale version remains: {scope}")
    report = {name: {"removed": sorted(old[name] - new[name]), "added": sorted(new[name] - old[name])}
              for name in sorted(SCOPES)}
    (output / "lock-delta.json").write_text(json.dumps(report, indent=2) + "\n")
    print("Exactly three lock scopes updated; all other scope selections unchanged")


def reuse_scan(output):
    prior = json.loads((output / "advisories.json").read_text())
    graph = json.loads((output / "resolved-graph.json").read_text())
    rows, artifacts = inventory()
    previous = {tuple(row["coordinate"]): row for row in prior["queried"]}
    require(len(previous) == 724 and not prior["unresolved"] and not prior["unresolved_details"],
            "Unexpected prior OSV inventory")
    scopes = defaultdict(list)
    for name, config in graph["configurations"].items():
        for coordinate in config.get("coordinates", []):
            scopes[tuple(coordinate)].append(name)
    current = {tuple(row["coordinate"]) for row in rows}
    require(set(scopes) <= current, "Selected coordinate missing from inventory")
    for row in rows:
        row["resolved_scopes"] = sorted(scopes[tuple(row["coordinate"])])
    (output / "inventory.json").write_text(json.dumps({"components": rows, "artifacts": artifacts}, indent=2) + "\n")
    delta = [row for row in rows if tuple(row["coordinate"]) not in previous]
    details = dict(prior["advisory_details"])
    unresolved, unresolved_details = [], []
    if delta:
        target = output / "osv-delta"
        target.mkdir()
        scan_advisories(delta, target)
        data = json.loads((target / "advisories.json").read_text())
        previous.update({tuple(row["coordinate"]): row for row in data["queried"]})
        details.update(data["advisory_details"])
        unresolved, unresolved_details = data["unresolved"], data["unresolved_details"]
    queried = [row | {"matches": previous[tuple(row["coordinate"])]["matches"]} for row in rows
               if tuple(row["coordinate"]) in previous]
    ids = {v["id"] for row in queried for v in row["matches"]}
    summary = {}
    for name, match in {
        "frozen": lambda row: True,
        "resolved": lambda row: bool(row["resolved_scopes"]),
        "runtime": lambda row: ":app:releaseRuntimeClasspath" in row["resolved_scopes"],
        "buildscript": lambda row: any(":buildscript:classpath" in scope for scope in row["resolved_scopes"]),
        "utp_locked": lambda row: any(":_internal-unified-test-platform" in scope for scope in row["configurations"]),
        "utp_resolved": lambda row: any("_internal-unified-test-platform" in scope for scope in row["resolved_scopes"]),
        "processors": lambda row: any("processor" in scope.lower() or "kspclasspath" in scope.lower()
                                     for scope in row["resolved_scopes"]),
    }.items():
        subset = [row for row in queried if match(row)]
        affected = [row for row in subset if row["matches"]]
        summary[name] = {"queried": len(subset), "affected_coordinates": len(affected),
                         "ids": sorted({v["id"] for row in affected for v in row["matches"]}),
                         "affected": [{"coordinate": row["coordinate"], "ids": sorted(v["id"] for v in row["matches"])}
                                      for row in affected]}
    complete = not unresolved and not unresolved_details and len(queried) == len(rows) and not graph["failures"]
    report = {"scope": "Actual resolvable locked non-debug configurations; UTP locked and resolved scopes separate. "
                       "Detached task inputs and all retained metadata remain in frozen scan.",
              "complete": complete, "prior_generated": prior["generated"],
              "reused": len(rows) - len(delta), "new_queries": len(delta),
              "configurations": len(graph["configurations"]), "excluded": graph["excluded"],
              "failures": graph["failures"], "scopes": summary}
    (output / "comparison.json").write_text(json.dumps(report, indent=2) + "\n")
    (output / "combined-advisories.json").write_text(json.dumps({
        "queried": queried, "advisory_details": {key: details[key] for key in sorted(ids) if key in details},
        "unresolved": unresolved, "unresolved_details": unresolved_details,
        "prior_generated": prior["generated"], "reused": len(rows) - len(delta), "new_queries": len(delta),
    }, indent=2) + "\n")
    print("Reused", len(rows) - len(delta), "new OSV queries", len(delta))
    for name, row in summary.items():
        print(name, "queried", row["queried"], "affected", row["affected_coordinates"], "unique IDs", len(row["ids"]))
    return 0 if complete else 1


def main():
    mode = sys.argv[1]
    if mode == "prepare":
        prepare(Path(sys.argv[2]), Path(sys.argv[3]))
        return 0
    if mode == "validate":
        validate_locks(*map(Path, sys.argv[2:]))
        return 0
    if mode == "scan":
        return reuse_scan(Path(sys.argv[2]))
    raise ValueError("Unknown mode")


if __name__ == "__main__":
    sys.exit(main())
