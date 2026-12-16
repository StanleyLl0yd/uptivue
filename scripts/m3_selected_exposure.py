import hashlib
import json
from pathlib import Path
import sys
import zipfile
import xml.etree.ElementTree as ET

from dependency_evidence import scan_advisories

SOURCE = "3ef32c488a776a07a7e1ad4f6b30cc407f1fa6b5"
BASE = "8c02e41cb1f8c147e3504303f4247dc2d5ccbd0e"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def recover(path, expected, member):
    raw = path.read_bytes()
    require(len(raw) < 16 * 1024 * 1024 and hashlib.sha256(raw).hexdigest() == expected,
            "Unexpected prior archive")
    with zipfile.ZipFile(path) as archive:
        names = [name for name in archive.namelist() if name.rsplit("/", 1)[-1] == member]
        require(len(names) == 1 and archive.getinfo(names[0]).file_size < 16 * 1024 * 1024,
                "Unexpected prior member")
        return archive.read(names[0])


def prepare(root):
    out = root / "m3-exposure"
    release = recover(root / "graph-input.zip",
                      "c94873f9f10f777631b8397917558d991c160c2902cd9881881f4bc33d3debc3",
                      "release-inputs.json")
    prior = json.loads(release)
    require(len(prior) == 47 and all(not row["failures"] for row in prior),
            "Prior release scopes incomplete")
    (out / "release-inputs.json").write_bytes(release)
    graph = recover(root / "base-graph.zip",
                    "b1a42e6b9c03485f900b18b996264260c98ad844a59db5cca80260a7b9e56376",
                    "resolved-graph.json")
    baseline = json.loads(graph)
    require(not baseline["failures"] and len(baseline["configurations"]) == 75,
            "Prior resolved graph incomplete")
    (root / "base-graph.json").write_bytes(graph)


def scopes(report):
    require(not report["failures"], "Incomplete resolved graph")
    return {key: {tuple(row) for row in value["coordinates"]}
            for key, value in report["configurations"].items()}


def report(root):
    out = root / "m3-exposure"
    current = json.loads((out / "resolved-graph.json").read_text())
    baseline = json.loads((root / "base-graph.json").read_text())
    actual, old = scopes(current), scopes(baseline)
    require(actual.keys() == old.keys(), "Resolved configuration set changed")
    require(current["excluded"] == baseline["excluded"], "Excluded scope set changed")
    selected = set().union(*actual.values())
    metadata = ET.parse("gradle/verification-metadata.xml")
    known = {(row.attrib["group"], row.attrib["name"], row.attrib["version"])
             for row in metadata.findall(".//{*}component")}
    require(selected <= known, "Selected unverified coordinate")
    lock_scopes = {}
    for line in Path("app/gradle.lockfile").read_text().splitlines():
        if not line or line.startswith("#"):
            continue
        coordinate, names = line.split("=", 1)
        for name in names.split(","):
            scope = lock_scopes.setdefault(name, set())
            if coordinate != "empty":
                scope.add(tuple(coordinate.split(":")))
    utp = set().union(*(rows for name, rows in lock_scopes.items()
                        if name.startswith("_internal-unified-test-platform")))
    require(len(utp) == 153, "Historical UTP inventory changed")
    delta = {key: {"added": sorted(actual[key] - old[key]), "removed": sorted(old[key] - actual[key])}
             for key in actual if actual[key] != old[key]}
    # Only the existing app network dependency delta is expected.
    retained = json.loads(Path("docs/evidence/modernized-m1/m3-lock-delta.json").read_text())
    require(set(delta) <= {":app:" + scope for scope in retained}, "Unexpected selected scope delta")
    for key, row in delta.items():
        expected = retained[key.removeprefix(":app:")]
        require({":".join(v) for v in row["added"]} == set(expected["added"])
                and {":".join(v) for v in row["removed"]} == set(expected["removed"]),
                "Selected scope delta differs: " + key)
    runtime = actual[":app:releaseRuntimeClasspath"]
    require(runtime == lock_scopes["releaseRuntimeClasspath"], "Runtime lock differs")
    summary = {"source": SOURCE, "base": BASE, "resolved_scopes": len(actual),
               "selected_coordinates": len(selected), "runtime_coordinates": len(runtime),
               "utp_locked_coordinates": len(utp), "utp_selected_intersection": sorted(utp & selected),
               "delta": delta, "excluded": current["excluded"]}
    (out / "summary.json").write_text(json.dumps(summary, indent=2) + "\n")
    print(json.dumps(summary), flush=True)
    # Current exact versions only; no repository contents or credentials sent.
    queried = [{"coordinate": list(row)} for row in sorted(selected | utp)]
    require(scan_advisories(queried, out), "Incomplete advisory query")
    osv = json.loads((out / "advisories.json").read_text())
    matched = {tuple(row["coordinate"]): sorted(v["id"] for v in row["matches"])
               for row in osv["queried"] if row["matches"]}
    summary["selected_matches"] = [{"coordinate": list(row), "ids": matched[row]}
                                   for row in sorted(selected & matched.keys())]
    summary["runtime_matches"] = [{"coordinate": list(row), "ids": matched[row]}
                                  for row in sorted(runtime & matched.keys())]
    summary["utp_matches"] = [{"coordinate": list(row), "ids": matched[row]}
                              for row in sorted(utp & matched.keys())]
    (out / "summary.json").write_text(json.dumps(summary, indent=2) + "\n")
    print(json.dumps({key: summary[key] for key in ("selected_matches", "runtime_matches", "utp_matches")}),
          flush=True)
    require(not summary["selected_matches"], "Selected dependency advisory match requires review")


if __name__ == "__main__":
    mode, directory = sys.argv[1:]
    if mode == "prepare":
        prepare(Path(directory))
    elif mode == "report":
        report(Path(directory))
    else:
        raise ValueError("Unexpected mode")
