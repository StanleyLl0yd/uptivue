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
