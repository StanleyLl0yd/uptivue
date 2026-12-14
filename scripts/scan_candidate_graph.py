#!/usr/bin/env python3
"""Scan the candidate frozen inventory and label actual selected graph scopes."""
from collections import Counter, defaultdict
import json
from pathlib import Path
import sys

from dependency_evidence import inventory, scan_advisories

def main():
    output = Path(sys.argv[1])
    rows, artifacts = inventory()
    graph = json.loads((output / "resolved-graph.json").read_text())
    selected = defaultdict(list)
    for name, config in graph["configurations"].items():
        for coordinate in config.get("coordinates", []):
            selected[tuple(coordinate)].append(name)
    frozen = {tuple(row["coordinate"]) for row in rows}
    missing = set(selected) - frozen
    if missing:
        raise ValueError(f"Actual selected coordinates missing from frozen inventory: {sorted(missing)}")
    for row in rows:
        row["resolved_scopes"] = sorted(selected[tuple(row["coordinate"])])
    (output / "inventory.json").write_text(json.dumps({"components": rows, "artifacts": artifacts}, indent=2) + "\n")
    ok = scan_advisories(rows, output)
    data = json.loads((output / "advisories.json").read_text())
    summary = {}
    for name, match in {
        "frozen": lambda row: True,
        "resolved": lambda row: bool(row["resolved_scopes"]),
        "runtime": lambda row: ":app:releaseRuntimeClasspath" in row["resolved_scopes"],
        "buildscript": lambda row: any(":buildscript:classpath" in scope for scope in row["resolved_scopes"]),
        "utp": lambda row: any("_internal-unified-test-platform" in scope for scope in row["resolved_scopes"]),
        "processors": lambda row: any("processor" in scope.lower() or "kspclasspath" in scope.lower()
                                     for scope in row["resolved_scopes"]),
    }.items():
        subset = [row for row in data["queried"] if match(row)]
        affected = [row for row in subset if row["matches"]]
        summary[name] = {"queried": len(subset), "affected_coordinates": len(affected),
                         "ids": sorted({v["id"] for row in affected for v in row["matches"]}),
                         "affected": [{"coordinate": row["coordinate"], "ids": sorted(v["id"] for v in row["matches"])}
                                      for row in affected]}
    report = {"scope": "Frozen candidate, actual resolvable locked non-debug configurations; detached task inputs remain in frozen scan.",
              "complete": ok and not graph["failures"], "configurations": len(graph["configurations"]),
              "excluded": graph["excluded"], "failures": graph["failures"], "scopes": summary}
    (output / "comparison.json").write_text(json.dumps(report, indent=2) + "\n")
    for name, row in summary.items():
        print(name, "queried", row["queried"], "affected", row["affected_coordinates"], "unique IDs", len(row["ids"]))
    return 0 if report["complete"] else 1

if __name__ == "__main__":
    sys.exit(main())
