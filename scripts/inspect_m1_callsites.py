#!/usr/bin/env python3
"""Read only strictly resolved, hash-verified JAR class-file method references."""
import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path
import struct
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import zipfile

NS = {"v": "https://schema.gradle.org/dependency-verification"}
ROOT = Path(__file__).resolve().parents[1]
MAX_CLASS = 8 * 1024 * 1024
MAX_JAR = 256 * 1024 * 1024
MAX_TOTAL_CLASS_BYTES = 4 * 1024 * 1024 * 1024


def references(data):
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("Invalid class magic")
    count = struct.unpack_from(">H", data, 8)[0]
    pool = [None] * count
    pos = 10
    index = 1

    def take(fmt):
        nonlocal pos
        value = struct.unpack_from(fmt, data, pos)
        pos += struct.calcsize(fmt)
        return value

    while index < count:
        tag, = take(">B")
        if tag == 1:
            length, = take(">H")
            if pos + length > len(data):
                raise ValueError("Truncated UTF8 constant")
            pool[index] = (tag, data[pos:pos + length].decode("utf-8", errors="replace"))
            pos += length
        elif tag in (3, 4):
            take(">I")
        elif tag in (5, 6):
            take(">Q")
            index += 1
        elif tag in (7, 8, 16, 19, 20):
            pool[index] = (tag, *take(">H"))
        elif tag in (9, 10, 11, 12, 17, 18):
            pool[index] = (tag, *take(">HH"))
        elif tag == 15:
            pool[index] = (tag, *take(">BH"))
        else:
            raise ValueError(f"Unknown constant pool tag {tag}")
        index += 1

    def utf8(i):
        if pool[i][0] != 1:
            raise ValueError("Invalid UTF8 reference")
        return pool[i][1]

    def class_name(i):
        if pool[i][0] != 7:
            raise ValueError("Invalid class reference")
        return utf8(pool[i][1])

    _, this_class = take(">HH")
    owner = class_name(this_class)
    methods = set()
    for entry in pool:
        if entry is not None and entry[0] in (10, 11):
            _, target, name_type = entry
            tag, name, descriptor = pool[name_type]
            if tag != 12:
                raise ValueError("Invalid method name and type")
            methods.add((class_name(target), utf8(name), utf8(descriptor)))
    return owner, methods


def category(coordinate, owner, method):
    group = coordinate.split(":")[0]
    if owner.startswith("org/jdom2/") and group != "org.jdom":
        return "jdom"
    if owner.startswith("org/jose4j/") and group != "org.bitbucket.b_c":
        return "jose4j"
    if owner.startswith("org/bouncycastle/") and group != "org.bouncycastle":
        return "bouncycastle"
    if owner == "org/apache/commons/lang3/ClassUtils" and method == "getClass" and group != "org.apache.commons":
        return "commons-classutils"
    if owner.startswith("org/apache/http/") and group != "org.apache.httpcomponents":
        return "apache-httpclient"
    if owner.startswith("io/netty/") and group != "io.netty":
        return "netty"
    if owner == "java/io/ObjectInputStream" and group != "com.google.guava":
        return "java-object-deserialization"
    return None


def frozen_hashes():
    result = defaultdict(set)
    for metadata in (ROOT / "gradle/verification-metadata.xml",
                     ROOT / "tools/static-analysis/gradle/verification-metadata.xml"):
        for component in ET.parse(metadata).getroot().findall("v:components/v:component", NS):
            coordinate = ":".join(component.attrib[key] for key in ("group", "name", "version"))
            for artifact in component.findall("v:artifact", NS):
                result[(coordinate, artifact.attrib["name"])].update(
                    item.attrib["value"] for item in artifact.findall("v:sha256", NS))
    return result


def self_test():
    with tempfile.TemporaryDirectory() as directory:
        path = Path(directory)
        source = path / "Fixture.java"
        source.write_text(
            "import java.io.ObjectInputStream; "
            "class Fixture { Object read(ObjectInputStream s) throws Exception { return s.readObject(); } }",
            encoding="utf-8",
        )
        subprocess.run(["javac", "-d", str(path), str(source)], check=True)
        owner, methods = references((path / "Fixture.class").read_bytes())
        assert owner == "Fixture"
        assert ("java/io/ObjectInputStream", "readObject", "()Ljava/lang/Object;") in methods
        assert category("example:fixture:1", "java/io/ObjectInputStream", "readObject") == "java-object-deserialization"
        for data in (b"", b"\xca\xfe\xba\xbe"):
            try:
                references(data)
            except (ValueError, struct.error):
                pass
            else:
                raise AssertionError("Truncated class accepted")
    print("Class reference parser fixture passed")


def collect(directory):
    inputs = json.loads((directory / "inputs.json").read_text())
    hashes = frozen_hashes()
    by_artifact = {}
    issues = list(inputs["failures"])
    non_jar = set()
    for row in inputs["rows"]:
        path = Path(row["path"])
        key = (row["coordinate"], row["filename"])
        if path.suffix != ".jar":
            non_jar.add(key)
            continue
        entry = by_artifact.setdefault(key, {"paths": set(), "configurations": set()})
        entry["paths"].add(path)
        entry["configurations"].add(row["configuration"])

    reports = []
    calls = defaultdict(list)
    summaries = Counter()
    total_bytes = 0
    for (coordinate, filename), item in sorted(by_artifact.items()):
        entry = {"coordinate": coordinate, "artifact": filename, "configurations": sorted(item["configurations"]),
                 "classes": 0}
        reports.append(entry)
        try:
            if len(item["paths"]) != 1:
                raise ValueError("Multiple distinct paths for one selected artifact")
            path = next(iter(item["paths"]))
            if not path.is_file() or path.name != filename or path.stat().st_size > MAX_JAR:
                raise ValueError("Unexpected selected artifact")
            with path.open("rb") as stream:
                digest = hashlib.file_digest(stream, "sha256").hexdigest()
            entry["sha256"] = digest
            if digest not in hashes[(coordinate, filename)]:
                raise ValueError("Selected artifact not matched to frozen SHA-256")
            with zipfile.ZipFile(path) as archive:
                names = set()
                for member in archive.infolist():
                    if not member.filename.endswith(".class"):
                        continue
                    if member.filename in names or member.file_size > MAX_CLASS:
                        raise ValueError("Duplicate or oversized class")
                    names.add(member.filename)
                    total_bytes += member.file_size
                    if total_bytes > MAX_TOTAL_CLASS_BYTES:
                        raise ValueError("Total class inspection bound exceeded")
                    caller, methods = references(archive.read(member))
                    entry["classes"] += 1
                    for owner, method, descriptor in sorted(methods):
                        label = category(coordinate, owner, method)
                        if label:
                            calls[label].append([coordinate, member.filename, caller, owner, method, descriptor])
                            summaries[label] += 1
            entry["status"] = "inspected"
        except (OSError, ValueError, IndexError, TypeError, struct.error, zipfile.BadZipFile) as error:
            entry["status"] = "unresolved"
            issues.append({"coordinate": coordinate, "artifact": filename, "failure": str(error)})
    report = {
        "scope": "External direct constant-pool method references only; not call-graph reachability or proof of non-use",
        "configurations": sorted({row["configuration"] for row in inputs["rows"]}),
        "artifacts": reports,
        "non_jar_not_inspected": sorted(non_jar),
        "method_reference_counts": dict(sorted(summaries.items())),
        "classes_inspected": sum(row["classes"] for row in reports),
        "unresolved": issues,
        "references": dict(sorted(calls.items())),
    }
    (directory / "callsite-report.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps({key: value for key, value in report.items() if key not in ("artifacts", "references")}))
    if issues or not reports:
        raise SystemExit("Incomplete callsite evidence")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--self-test", action="store_true")
    parser.add_argument("directory", nargs="?", type=Path)
    args = parser.parse_args()
    if args.self_test:
        self_test()
    elif args.directory:
        collect(args.directory)
    else:
        parser.error("Evidence directory required")
