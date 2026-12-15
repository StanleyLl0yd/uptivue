"""Prepare strict, isolated candidate inputs from the two pinned discovery reports."""

import hashlib
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET
import zipfile

from dependency_evidence import NS, DIGEST, validate_url, scan_advisories
from verify_toolchain_discovery import rows
from reuse_codeql_discovery import prepare, require, key

SECOND_SHA = "e825ae8d413e8b0720df59de3f2cbb73dbbacf46def9dbad89a2569deb7aaad5"
SECOND_MEMBERS = {
    "candidate-graph.json": "8661966fd856ff41024f027710b9073416a7cc003fbf728c5d22ba90552bb125",
    "candidate-provenance-summary.json": "158269aade2742a4041223e24e76a9c0b9432c9a09e86c2de44179a4be13dc76",
    "candidate-provenance.jsonl": "f5a8a29d875865fb31ba03eda5ccc08a33a34879c54c4be56f1435e3b339a44d",
    "verification-metadata.xml": "e390c37d34e014c2078b3298235109bca43803e91e8485e81bb677596c4ba7b7",
}
TAG = "{" + NS["g"] + "}"
META = Path("gradle/verification-metadata.xml")
STATIC = Path("tools/static-analysis/gradle/verification-metadata.xml")
LOCKS = [Path("app/gradle.lockfile"), Path("core/gradle.lockfile")]


def inventory(path):
    result = {}
    for row in rows(path):
        k = key(row)
        require(k not in result, "Duplicate artifact")
        result[k] = row["expected"]
    return result


def second(archive, output, trusted):
    require(archive.stat().st_size <= 1024 * 1024, "Oversized archive")
    require(hashlib.sha256(archive.read_bytes()).hexdigest() == SECOND_SHA, "Second ZIP mismatch")
    with zipfile.ZipFile(archive) as z:
        require(sorted(z.namelist()) == sorted(SECOND_MEMBERS), "Unexpected second archive members")
        data = {}
        for name, digest in SECOND_MEMBERS.items():
            require(z.getinfo(name).file_size <= 2 * 1024 * 1024, "Oversized member")
            raw = z.read(name)
            require(hashlib.sha256(raw).hexdigest() == digest, "Second member mismatch")
            data[name] = raw
    graph = json.loads(data["candidate-graph.json"])
    require(set(graph) == {"compiler", "compose", "scripting", "commonizer", "mapping", "lint", "aapt2", "agpMarker"}
            and all(v["artifacts"] and not v.get("failure") and not v["artifactFailures"] and
                    all("selected" in e and "failure" not in e for e in v["edges"])
                    for v in graph.values()), "Incomplete detached scope")
    xml = output / "second-discovery.xml"
    xml.write_bytes(data["verification-metadata.xml"])
    expected = inventory(xml)
    observed = {}
    counts = {"match": 0, "retained-match": 0}
    for line in data["candidate-provenance.jsonl"].splitlines():
        row = json.loads(line)
        k = key(row)
        require(k not in observed and expected.get(k) == row["expected"], "Second proof mismatch")
        if row["status"] == "retained-match":
            require(trusted.get(k) == row["expected"] == row["frozen"], "Retained digest mismatch")
        else:
            require(row["status"] == "match" and row["expected"] == [row["actual"]] and
                    row["method"] in ("publisher-repository-sha256", "fresh-authoritative-repository-bytes"),
                    "Unverified second proof")
            validate_url(row["source"])
        counts[row["status"]] += 1
        observed[k] = row["expected"]
    require(observed == expected and counts == {"match": 45, "retained-match": 183}, "Second proof incomplete")
    (output / "second-provenance.jsonl").write_bytes(data["candidate-provenance.jsonl"])
    return observed


def combine(first_zip, second_zip, output):
    prepare(first_zip, output)
    frozen = inventory(META)
    trusted = frozen.copy()
    for path in (STATIC, output / "first-discovery.xml"):
        for k, digest in inventory(path).items():
            require(trusted.setdefault(k, digest) == digest, "Conflicting known hash")
    later = second(second_zip, output, trusted)
    selected = inventory(output / "first-discovery.xml")
    for k, digest in later.items():
        require(selected.setdefault(k, digest) == digest, "Conflicting candidate hash")
    root = ET.parse(META).getroot()
    policy = ET.tostring(root.find("g:configuration", NS))
    components = {tuple(c.attrib[name] for name in ("group", "name", "version")): c
                  for c in root.findall("g:components/g:component", NS)}
    additions = []
    for (coordinate, artifact), digests in sorted(selected.items()):
        if (coordinate, artifact) in frozen:
            require(frozen[(coordinate, artifact)] == digests, "Changed frozen digest")
            continue
        require(len(digests) == 1 and DIGEST.fullmatch(digests[0]), "Invalid candidate digest")
        component = components.get(coordinate)
        if component is None:
            component = ET.SubElement(root.find("g:components", NS), TAG + "component",
                                      dict(zip(("group", "name", "version"), coordinate)))
            components[coordinate] = component
        node = ET.SubElement(component, TAG + "artifact", {"name": artifact})
        ET.SubElement(node, TAG + "sha256", {"value": digests[0], "origin": "Exact verified CodeQL candidate proof"})
        additions.append({"coordinate": coordinate, "artifact": artifact, "sha256": digests[0]})
    require(ET.tostring(root.find("g:configuration", NS)) == policy, "Verification policy changed")
    ET.register_namespace("", NS["g"])
    ET.register_namespace("xsi", "http://www.w3.org/2001/XMLSchema-instance")
    ET.indent(root, space="   ")
    out = output / "verification-metadata.xml"
    ET.ElementTree(root).write(out, encoding="UTF-8", xml_declaration=True)
    require(inventory(out) == frozen | selected, "Unexpected metadata delta")
    (output / "added-artifacts.json").write_text(json.dumps(additions, indent=2) + "\n")
    known_coords = {coordinate for coordinate, _ in frozen}
    new_coords = sorted({coordinate for coordinate, _ in selected} - known_coords)
    require(scan_advisories([{"coordinate": c} for c in new_coords], output), "Incomplete delta OSV query")
    advisory = json.loads((output / "advisories.json").read_text())
    require(not any(r["matches"] for r in advisory["queried"]), "New advisory requires disposition")
    print("Verified candidate additions:", len(additions), "new coordinates:", len(new_coords))


def affected_modules(output):
    modules = set()
    for path in LOCKS:
        for line in path.read_text().splitlines():
            if line.startswith("#") or "=" not in line or line.startswith("empty="):
                continue
            group, name, version = line.split("=", 1)[0].split(":")
            if (group == "org.jetbrains.kotlin" and version == "2.5.0") or (
                (group.startswith("com.android") or group == "androidx.databinding") and
                (version in ("9.4.1", "32.4.1") or version.startswith("9.4.1-"))
            ):
                module = group + ":" + name
                require(re.fullmatch(r"[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+", module), "Invalid module")
                modules.add(module)
    require(bool(modules), "No changed modules in old locks")
    (output / "update-modules.txt").write_text(",".join(sorted(modules)) + "\n")
    print("Scoped lock update modules:", len(modules))


if __name__ == "__main__":
    require(len(sys.argv) == 4, "Two pinned archives and output directory required")
    first_zip, second_zip, output = map(Path, sys.argv[1:])
    combine(first_zip, second_zip, output)
    affected_modules(output)
