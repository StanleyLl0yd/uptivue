#!/usr/bin/env python3
"""Prepare an experimental metadata superset using the exact reviewed discovery artifact."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys
import urllib.error
import xml.etree.ElementTree as ET
import zipfile

from dependency_evidence import (NS, DIGEST, CENTRAL, GOOGLE, PORTAL, safe_segment,
                                 validate_url, open_source, reacquire, source_path, published_checksum)

ROOT = Path(__file__).resolve().parents[1]
META = ROOT / "gradle/verification-metadata.xml"
STATIC = ROOT / "tools/static-analysis/gradle/verification-metadata.xml"
ZIP_DIGEST = "5d5e2fdd856fc5227c79f6ac7de41bc501feb3242f7d3b0c21d1870e2e7f9e91"
FILES = {
    "candidate-graph.json": "1032a8b5619fac1a9e8e44b72ec19cd65fd1b125c04ba712f5b63b4d397855c2",
    "verification-metadata.xml": "db39b985245cd6f1a3e65574cdb32e27f5daedcf98b09bbe4d91fe672cb95742",
    "candidate-provenance.jsonl": "929bef567ecbf19fea31f21f0af5dd81292c91a1b643fc96c4b423607def1a12",
    "candidate-provenance-summary.json": "26c686c0e781880720e5c3a62bf948e1958bee10838a70699b4bd8e6140051f1",
}
TAG = "{" + NS["g"] + "}"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def evidence(path):
    require(path.stat().st_size <= 2 * 1024 * 1024, "Unexpected evidence archive size")
    require(hashlib.sha256(path.read_bytes()).hexdigest() == ZIP_DIGEST, "Evidence ZIP digest mismatch")
    with zipfile.ZipFile(path) as archive:
        require(sorted(archive.namelist()) == sorted(FILES), "Unexpected evidence archive members")
        result = {}
        for name, digest in FILES.items():
            require(archive.getinfo(name).file_size <= 16 * 1024 * 1024, "Evidence member too large")
            data = archive.read(name)
            require(hashlib.sha256(data).hexdigest() == digest, f"Evidence digest mismatch: {name}")
            result[name] = data
    return result


def inventory(root):
    components, artifacts = {}, {}
    for component in root.findall("g:components/g:component", NS):
        coord = tuple(safe_segment(component.attrib[key]) for key in ("group", "name", "version"))
        require(coord not in components, "Duplicate component")
        components[coord] = component
        for artifact in component.findall("g:artifact", NS):
            key = (coord, safe_segment(artifact.attrib["name"]))
            require(key not in artifacts, "Duplicate artifact")
            hashes = tuple(sorted(h.attrib["value"] for h in artifact.findall("g:sha256", NS)))
            require(bool(hashes) and all(DIGEST.fullmatch(h) for h in hashes), "Invalid artifact hashes")
            artifacts[key] = hashes
    require(bool(artifacts), "Empty verification inventory")
    return components, artifacts


# Exact changed marker coordinates and their expected implementation dependencies.
MARKERS = (
    (("com.android.application", "com.android.application.gradle.plugin", "9.4.1"),
     ("com.android.tools.build", "gradle", "9.4.1"), (GOOGLE,)),
    (("com.google.devtools.ksp", "com.google.devtools.ksp.gradle.plugin", "2.3.15"),
     ("com.google.devtools.ksp", "symbol-processing-gradle-plugin", "2.3.15"), (CENTRAL, PORTAL)),
    (("com.google.dagger.hilt.android", "com.google.dagger.hilt.android.gradle.plugin", "2.61"),
     ("com.google.dagger", "hilt-android-gradle-plugin", "2.61"), (CENTRAL, PORTAL)),
)


def marker_proof():
    rows = []
    for coord, target, repositories in MARKERS:
        filename = f"{coord[1]}-{coord[2]}.pom"
        for repository in repositories:
            url = repository + source_path(coord, filename)
            try:
                with open_source(url) as response:
                    raw = response.read(1024 * 1024 + 1)
                    source = response.geturl()
            except urllib.error.HTTPError as error:
                if error.code in (404, 410):
                    continue
                raise
            require(len(raw) <= 1024 * 1024, "Oversized marker POM")
            pom = ET.fromstring(raw)
            ns = {"m": "http://maven.apache.org/POM/4.0.0"}
            def identity(node):
                return tuple(node.findtext("m:" + key, namespaces=ns)
                             for key in ("groupId", "artifactId", "version"))
            require(identity(pom) == coord, "Marker identity mismatch")
            require(pom.findtext("m:packaging", namespaces=ns) == "pom", "Unexpected marker packaging")
            dependencies = pom.findall("m:dependencies/m:dependency", ns)
            require(len(dependencies) == 1 and identity(dependencies[0]) == target,
                    "Unexpected marker implementation dependency")
            digest = hashlib.sha256(raw).hexdigest()
            actual, second_source, size = reacquire(url)
            require(actual == digest and size == len(raw), "Marker independent reacquisition mismatch")
            rows.append({"coordinate": coord, "artifact": filename, "sha256": digest,
                         "source": source, "second_source": second_source, "implementation": target})
            break
        else:
            raise ValueError(f"Marker unavailable: {coord}")
    return rows


# Additional exact artifacts observed in both real Gradle 9.9.4 classpaths.
RUNTIME_INPUTS = (
    (("org.jetbrains.kotlin", "kotlin-reflect", "2.4.21"), "kotlin-reflect-2.4.21.jar"),
    (("org.jetbrains.kotlin", "kotlin-reflect", "2.4.21"), "kotlin-reflect-2.4.21.pom"),
    (("org.jetbrains.kotlin", "kotlin-stdlib", "2.4.21"), "kotlin-stdlib-2.4.21.jar"),
    (("org.jetbrains.kotlin", "kotlin-stdlib", "2.4.21"), "kotlin-stdlib-2.4.21.module"),
)


def runtime_proof():
    rows = []
    for coord, filename in RUNTIME_INPUTS:
        url = CENTRAL + source_path(coord, filename)
        actual, source, size = reacquire(url)
        checksum = published_checksum(url)
        if checksum is not None:
            expected, second_source = checksum
            method = "authoritative checksum and fresh bytes"
        else:
            expected, second_source, second_size = reacquire(url)
            require(size == second_size, "Independent artifact length mismatch")
            method = "two fresh authoritative acquisitions"
        require(actual == expected and size > 0, "Independent runtime digest mismatch")
        rows.append({"coordinate": coord, "artifact": filename, "sha256": actual, "bytes": size,
                     "source": source, "second_source": second_source, "method": method})
    return rows


def prepare(files, output):
    graph = json.loads(files["candidate-graph.json"])
    require(set(graph) == {"plugins", "processors", *[f"pluginsDirect{i}" for i in range(6)],
                           *[f"processorsDirect{i}" for i in range(2)]}, "Unexpected discovery scopes")
    for scope, row in graph.items():
        require(row["artifacts"] and not row.get("failure") and not row["artifactFailures"] and
                all("selected" in edge and "failure" not in edge for edge in row["edges"]),
                f"Incomplete evidence scope: {scope}")
    current = ET.parse(META).getroot()
    _, static = inventory(ET.parse(STATIC).getroot())
    components, before = inventory(current)
    _, discovered = inventory(ET.fromstring(files["verification-metadata.xml"]))
    proof = {}
    counts = Counter()
    for line in files["candidate-provenance.jsonl"].splitlines():
        row = json.loads(line)
        key = (tuple(row["coordinate"]), row["artifact"])
        require(key not in proof and tuple(row["expected"]) == discovered.get(key) and
                len(row["expected"]) == 1, "Missing, duplicate or inconsistent provenance row")
        status = row["status"]
        if status == "retained-match":
            frozen = before.get(key, static.get(key))
            require(frozen == tuple(row["expected"]) == tuple(row["frozen"]), "Retained digest differs")
        elif status == "match":
            require(row["expected"] == [row["actual"]] and row["method"] in
                    ("publisher-repository-sha256", "fresh-authoritative-repository-bytes"),
                    "Unverified candidate artifact")
            validate_url(row["source"])
        else:
            raise ValueError("Non-matching candidate evidence")
        proof[key] = row
        counts[status] += 1
    require(proof.keys() == discovered.keys() and counts == {"retained-match": 232, "match": 142},
            "Incomplete discovery inventory")
    markers = marker_proof()
    runtime = runtime_proof()
    for row in markers + runtime:
        key = (tuple(row["coordinate"]), row["artifact"])
        digest = (row["sha256"],)
        require(key not in discovered or discovered[key] == digest, "Conflicting marker digest")
        discovered[key] = digest
    output.mkdir(parents=True, exist_ok=True)
    (output / "verified-plugin-markers.json").write_text(json.dumps(markers, indent=2) + "\n")
    (output / "verified-gradle-runtime-inputs.json").write_text(json.dumps(runtime, indent=2) + "\n")
    # Preserve the old policy and every old hash. Add only exact artifact rows with evidence.
    old_policy = ET.tostring(current.find("g:configuration", NS))
    old_component_root = current.find("g:components", NS)
    added = []
    for (coord, filename), hashes in sorted(discovered.items()):
        key = (coord, filename)
        if key in before:
            require(before[key] == hashes, "Frozen artifact digest changed")
            continue
        component = components.get(coord)
        if component is None:
            component = ET.SubElement(old_component_root, TAG + "component",
                                      dict(zip(("group", "name", "version"), coord)))
            components[coord] = component
        artifact = ET.SubElement(component, TAG + "artifact", {"name": filename})
        ET.SubElement(artifact, TAG + "sha256", {"value": hashes[0], "origin": "Verified discovery or exact authoritative artifact proof"})
        added.append({"coordinate": coord, "artifact": filename, "sha256": hashes[0]})
    require(ET.tostring(current.find("g:configuration", NS)) == old_policy, "Verification policy changed")
    _, after = inventory(current)
    require(after == before | discovered, "Unexpected verification inventory delta")
    ET.register_namespace("", NS["g"])
    ET.register_namespace("xsi", "http://www.w3.org/2001/XMLSchema-instance")
    ET.indent(current, space="   ")
    output.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(current).write(output / "verification-metadata.xml", encoding="UTF-8", xml_declaration=True)
    (output / "added-artifacts.json").write_text(json.dumps(added, indent=2) + "\n")
    print("Independently checked discovery rows:", dict(counts), "candidate additions:", len(added))


if __name__ == "__main__":
    require(len(sys.argv) == 3, "Evidence ZIP and output directory required")
    prepare(evidence(Path(sys.argv[1])), Path(sys.argv[2]))
