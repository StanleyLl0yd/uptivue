import hashlib
import json
from pathlib import Path
import sys
import zipfile

archive, report = map(Path, sys.argv[1:])
assert hashlib.sha256(archive.read_bytes()).hexdigest() == "8ad7bdd33335cc555dde2a220534239e17d17163c97586ba388170d500ef246f"
with zipfile.ZipFile(archive) as z:
    raw = z.read("_temp/guava-root/guava-root-graph.json")
assert hashlib.sha256(raw).hexdigest() == "f038c373beec20019ae4ec3a19b77193df70ea286efddf1cbfe9a5be0bfd2093"
prior = json.loads(raw)
current = json.loads(report.read_text())
def coordinates(rows):
    return {":".join(row) for row in rows}

assert coordinates(current["runtime"]) == coordinates(prior["runtime"]), "Runtime graph changed"
assert set(current["processors"]) == set(prior["processors"]), "Processor scope set changed"
for name, rows in current["processors"].items():
    assert coordinates(rows) == coordinates(prior["processors"][name]), f"Processor graph changed: {name}"
patches = [["org.apache.commons:commons-lang3","3.16.0","3.18.0"],["org.bouncycastle:bcpkix-jdk18on","1.80.2","1.85"],["org.bouncycastle:bcprov-jdk18on","1.80.2","1.85"],["org.bouncycastle:bcutil-jdk18on","1.80.2","1.85"],["org.apache.httpcomponents:httpclient","4.5.6","4.5.14"],["org.apache.httpcomponents:httpmime","4.5.6","4.5.14"],["org.bitbucket.b_c:jose4j","0.9.5","0.9.6"],["org.jdom:jdom2","2.0.6","2.0.6.1"]]
for scope in ("root", "lint"):
    expected = coordinates(prior[scope])
    relevant = patches if scope == "root" else patches[:6]
    for name, old, new in relevant:
        previous = name + ":" + old
        fixed = name + ":" + new
        if scope == "root" and name == "org.apache.httpcomponents:httpclient":
            assert fixed in expected
            continue
        assert previous in expected, (scope, previous)
        expected.remove(previous)
        expected.add(fixed)
    actual = coordinates(current[scope])
    print(scope, json.dumps({"removed": sorted(coordinates(prior[scope]) - actual), "added": sorted(actual - coordinates(prior[scope]))}))
    assert actual == expected, f"Unexpected {scope} delta: removed={sorted(expected - actual)}, added={sorted(actual - expected)}"
print("PASS: exact scoped host graph changes; runtime and all five processor graphs unchanged")
