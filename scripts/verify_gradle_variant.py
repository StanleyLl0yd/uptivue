#!/usr/bin/env python3
"""Verify specific alternate Kotlin variants against already frozen upstream module metadata."""
import hashlib
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

from dependency_evidence import CENTRAL, DIGEST, MAX_JSON, NS, open_source, reacquire, source_path

ROOT = Path(__file__).resolve().parents[1]
META = ROOT / "gradle/verification-metadata.xml"
TARGETS = ("kotlin-gradle-plugin", "compose-compiler-gradle-plugin", "kotlin-gradle-plugin-api")
GROUP = "org.jetbrains.kotlin"
VERSION = "2.4.20"
API = "9.6"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def frozen_component(root, name):
    matches = [
        item for item in root.findall("g:components/g:component", NS)
        if tuple(item.get(key) for key in ("group", "name", "version")) == (GROUP, name, VERSION)
    ]
    require(len(matches) == 1, f"Expected unique frozen component: {name}")
    return matches[0]


def module_hash(component, filename):
    artifacts = [a for a in component.findall("g:artifact", NS) if a.get("name") == filename]
    require(len(artifacts) == 1, "Expected unique frozen module metadata")
    hashes = [h.get("value", "") for h in artifacts[0].findall("g:sha256", NS)]
    require(len(hashes) == 1 and DIGEST.fullmatch(hashes[0]), "Invalid frozen metadata digest")
    return hashes[0]


def variant_file(module, name):
    coordinate = module["component"]
    require(tuple(coordinate[key] for key in ("group", "module", "version")) == (GROUP, name, VERSION),
            "Unexpected module identity")
    expected = f"{name}-{VERSION}-gradle96.jar"
    matches = set()
    for variant in module["variants"]:
        attrs = variant["attributes"]
        if attrs.get("org.gradle.plugin.api-version") != API or attrs.get("org.gradle.usage") != "java-runtime":
            continue
        if attrs.get("org.gradle.category") != "library":
            continue
        for entry in variant.get("files", []):
            require(entry["url"] == expected, "Unexpected variant artifact URL")
            require(entry["name"] in (expected, f"{name}-{VERSION}.jar"), "Unexpected artifact name")
            require(DIGEST.fullmatch(entry["sha256"]), "Missing valid module SHA-256")
            require(type(entry["size"]) is int and entry["size"] > 0, "Invalid artifact size")
            matches.add((entry["url"], entry["sha256"], entry["size"]))
    require(len(matches) <= 1, "Ambiguous runtime variant")
    return next(iter(matches), None)


def inspect(root, name):
    coordinate = (GROUP, name, VERSION)
    component = frozen_component(root, name)
    filename = f"{name}-{VERSION}.module"
    expected = module_hash(component, filename)
    url = CENTRAL + source_path(coordinate, filename)
    with open_source(url) as response:
        raw = response.read(MAX_JSON + 1)
        source = response.geturl()
    require(len(raw) <= MAX_JSON and hashlib.sha256(raw).hexdigest() == expected,
            "Frozen upstream module bytes mismatch")
    selected = variant_file(json.loads(raw), name)
    report = {"coordinate": ":".join(coordinate), "module_url": source, "module_sha256": expected}
    if selected is None:
        require(name != TARGETS[0], "Known required variant missing from frozen metadata")
        return report | {"status": "no-gradle96-runtime-variant"}
    artifact, declared, expected_size = selected
    actual, artifact_url, size = reacquire(CENTRAL + source_path(coordinate, artifact))
    require(actual == declared and size == expected_size, "Upstream variant bytes mismatch")
    existing = [item for item in component.findall("g:artifact", NS) if item.get("name") == artifact]
    if existing:
        require(len(existing) == 1 and [h.get("value") for h in existing[0].findall("g:sha256", NS)] == [actual],
                "Existing variant metadata mismatch")
    return report | {"status": "verified", "artifact": artifact, "sha256": actual,
                     "artifact_url": artifact_url, "bytes": size, "already_present": bool(existing)}


def prepare(text, reports):
    for row in reports:
        if row["status"] != "verified" or row["already_present"]:
            continue
        group, name, version = row["coordinate"].split(":")
        opening = f'<component group="{group}" name="{name}" version="{version}">'
        require(text.count(opening) == 1, "Unexpected component markup")
        start = text.index(opening)
        end = text.index("</component>", start)
        line_start = text.rfind("\n", start, end) + 1
        require(not text[line_start:end].strip(), "Unexpected closing indentation")
        addition = (
            f'         <artifact name="{row["artifact"]}">\n'
            f'            <sha256 value="{row["sha256"]}" origin="Verified frozen upstream module and fresh bytes"/>\n'
            '         </artifact>\n'
        )
        text = text[:line_start] + addition + text[line_start:]
    # Compare every original artifact, hash and attribute and the exact security configuration.
    parsed = ET.fromstring(text)
    original = ET.parse(META).getroot()
    require(ET.tostring(parsed.find("g:configuration", NS)) == ET.tostring(original.find("g:configuration", NS)),
            "Verification policy changed")
    def inventory(root):
        result = {}
        for component in root.findall("g:components/g:component", NS):
            coordinate = tuple(component.get(key) for key in ("group", "name", "version"))
            for artifact in component.findall("g:artifact", NS):
                key = (coordinate, artifact.get("name"))
                require(key not in result, "Duplicate artifact")
                # Ignore indentation between sibling elements, not artifact content.
                artifact.tail = None
                result[key] = ET.tostring(artifact)
        return result

    before, after = inventory(original), inventory(parsed)
    require(all(after.get(key) == value for key, value in before.items()), "Frozen artifact changed")
    expected_new = {
        (tuple(row["coordinate"].split(":")), row["artifact"]) for row in reports
        if row["status"] == "verified" and not row["already_present"]
    }
    require(after.keys() - before.keys() == expected_new, "Unexpected candidate delta")
    return text


def self_test():
    base = {
        "component": {"group": GROUP, "module": TARGETS[0], "version": VERSION},
        "variants": [{
            "attributes": {"org.gradle.plugin.api-version": API, "org.gradle.usage": "java-runtime",
                           "org.gradle.category": "library"},
            "files": [{"name": f"{TARGETS[0]}-{VERSION}.jar",
                       "url": f"{TARGETS[0]}-{VERSION}-gradle96.jar", "sha256": "a" * 64, "size": 1}],
        }],
    }
    base["variants"].append({
        "attributes": {"org.gradle.plugin.api-version": API, "org.gradle.usage": "java-runtime",
                       "org.gradle.category": "documentation"},
        "files": [{"url": "irrelevant-sources.jar"}],
    })
    assert variant_file(base, TARGETS[0])[1:] == ("a" * 64, 1)
    base["variants"][0]["files"][0]["url"] = "../unexpected.jar"
    try:
        variant_file(base, TARGETS[0])
    except ValueError:
        pass
    else:
        raise AssertionError("Unexpected artifact URL accepted")
    print("Frozen variant mapping fixture passed")


def main():
    if sys.argv[1:] == ["--self-test"]:
        self_test()
        return
    require(len(sys.argv) == 2, "Evidence directory required")
    directory = Path(sys.argv[1])
    directory.mkdir(parents=True, exist_ok=True)
    source = META.read_text()
    root = ET.fromstring(source)
    reports = []
    for name in TARGETS:
        try:
            row = inspect(root, name)
        except (OSError, ValueError, KeyError) as error:
            row = {"coordinate": f"{GROUP}:{name}:{VERSION}", "status": "unresolved", "error": str(error)}
        reports.append(row)
        (directory / "verified-variants.json").write_text(json.dumps(reports, indent=2) + "\n")
        print(row["coordinate"], row["status"], flush=True)
    require(not any(row["status"] == "unresolved" for row in reports), "Incomplete variant provenance")
    require(any(row["status"] == "verified" for row in reports), "No verified candidate variant")
    (directory / "verification-metadata.xml").write_text(prepare(source, reports))


if __name__ == "__main__":
    main()
