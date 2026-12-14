import hashlib
import json
from pathlib import Path
import sys
import zipfile

archive, output = map(Path, sys.argv[1:])
assert hashlib.sha256(archive.read_bytes()).hexdigest() == "7cf42cb303f02c6bed379dcd6486b90e57cd012a32ee2ff1bc6125a535d371e1"
with zipfile.ZipFile(archive) as z:
    raw = z.read("_temp/graph/resolved-graph.json")
assert hashlib.sha256(raw).hexdigest() == "f51d85f3f2b81d24a2183d7acb33eebf5a657213d80d3043287c120c23bd049d"
prior = json.loads(raw)["configurations"]
current = json.loads((output / "guava-root-graph.json").read_text())
as_set = lambda values: {tuple(row) for row in values}
assert as_set(current["runtime"]) == as_set(prior[":app:releaseRuntimeClasspath"]["coordinates"]), "Runtime changed"
before = as_set(prior["::buildscript:classpath"]["coordinates"])
after = as_set(current["root"])
report = {"removed": sorted(before - after), "added": sorted(after - before), "runtime_unchanged": True}
(output / "guava-root-delta.json").write_text(json.dumps(report, indent=2) + "\n")
print(json.dumps(report))

lint_before = as_set(prior[":app:androidLintTool"]["coordinates"])
lint_after = as_set(current["lint"])
lint_report = {"removed": sorted(lint_before - lint_after), "added": sorted(lint_after - lint_before)}
(output / "guava-lint-delta.json").write_text(json.dumps(lint_report, indent=2) + "\n")
print(json.dumps(lint_report))

processor_report = {}
for scope, coordinates in current["processors"].items():
    previous = as_set(prior[f":app:{scope}"]["coordinates"])
    selected = as_set(coordinates)
    processor_report[scope] = {"removed": sorted(previous - selected), "added": sorted(selected - previous)}
(output / "guava-processors-delta.json").write_text(json.dumps(processor_report, indent=2) + "\n")
print(json.dumps(processor_report))
