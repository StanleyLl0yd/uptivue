#!/usr/bin/env python3
"""Read-only artifact provenance and advisory inventory; never accept or rewrite hashes."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
META = ("gradle/verification-metadata.xml", "tools/static-analysis/gradle/verification-metadata.xml")
LOCKS = ("app/gradle.lockfile", "core/gradle.lockfile", "tools/static-analysis/gradle.lockfile")
NS = {"g": "https://schema.gradle.org/dependency-verification"}
CENTRAL = "https://repo.maven.apache.org/maven2/"
GOOGLE = "https://dl.google.com/dl/android/maven2/"
PORTAL = "https://plugins.gradle.org/m2/"
HOSTS = {"repo.maven.apache.org", "repo1.maven.org", "dl.google.com", "maven.google.com",
         "plugins.gradle.org", "plugins-artifacts.gradle.org", "api.osv.dev"}
SEGMENT = re.compile(r"[A-Za-z0-9_][A-Za-z0-9_.+\-]*")
DIGEST = re.compile(r"[0-9a-f]{64}")
MAX_ARTIFACT = 256 * 1024 * 1024
MAX_JSON = 16 * 1024 * 1024


def safe_segment(value):
    if not SEGMENT.fullmatch(value) or ".." in value or value.endswith("."):
        raise ValueError(f"Unexpected Maven coordinate segment: {value}")
    return value


def inventory(root=ROOT):
    components = {}
    artifacts = []
    for path in META:
        doc = ET.parse(root / path).getroot()
        for component in doc.findall("g:components/g:component", NS):
            coordinate = tuple(safe_segment(component.attrib[k]) for k in ("group", "name", "version"))
            entry = components.setdefault(coordinate, {"metadata": [], "configurations": []})
            entry["metadata"].append(path)
            for artifact in component.findall("g:artifact", NS):
                filename = safe_segment(artifact.attrib["name"])
                hashes = sorted({x.attrib["value"] for x in artifact.findall("g:sha256", NS)})
                if not hashes or not all(DIGEST.fullmatch(h) for h in hashes):
                    raise ValueError(f"Invalid digest for {coordinate}/{filename}")
                artifacts.append({"metadata": path, "coordinate": coordinate, "artifact": filename, "expected": hashes})
    for path in LOCKS:
        for line in (root / path).read_text(encoding="utf-8").splitlines():
            if not line or line.startswith("#") or line.startswith("empty="):
                continue
            key, configurations = line.split("=", 1)
            coordinate = tuple(safe_segment(s) for s in key.split(":"))
            if len(coordinate) != 3:
                raise ValueError("Malformed lock coordinate")
            entry = components.setdefault(coordinate, {"metadata": [], "configurations": []})
            entry["configurations"].extend(path + ":" + c for c in configurations.split(","))
    rows = []
    for coordinate, info in sorted(components.items()):
        configurations = sorted(set(info["configurations"]))
        rows.append({"coordinate": coordinate, "metadata": sorted(info["metadata"]), "configurations": configurations,
                     "runtime": any(x == "app/gradle.lockfile:releaseRuntimeClasspath" for x in configurations),
                     "metadata_only": not configurations})
    return rows, artifacts


def validate_url(url):
    parsed = urllib.parse.urlsplit(url)
    if parsed.scheme != "https" or parsed.hostname not in HOSTS or parsed.username or parsed.password or parsed.port:
        raise ValueError("Unexpected upstream URL")


class Redirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        validate_url(newurl)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


OPENER = urllib.request.build_opener(Redirect())


def open_source(url, data=None):
    validate_url(url)
    headers = {"User-Agent": "Uptivue-dependency-evidence/1"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    response = OPENER.open(urllib.request.Request(url, data=data, headers=headers), timeout=30)
    validate_url(response.geturl())
    return response


def roots(group):
    if group == "androidx" or group.startswith(("androidx.", "com.android.", "com.google.testing.platform", "com.google.android.")) or group == "com.android":
        return (GOOGLE,)
    return (CENTRAL, GOOGLE, PORTAL)


def source_path(coordinate, filename):
    group, name, version = coordinate
    return group.replace(".", "/") + "/" + name + "/" + version + "/" + filename


def published_checksum(url):
    try:
        with open_source(url + ".sha256") as response:
            data = response.read(1025).decode("ascii").strip()
            match = re.fullmatch(r"([a-fA-F0-9]{64})(?:[ \t]+[^\r\n]+)?", data)
            if not match:
                raise ValueError("Invalid publisher checksum format")
            return match.group(1).lower(), response.geturl()
    except urllib.error.HTTPError as error:
        if error.code not in (404, 410):
            raise
        return None


def reacquire(url):
    with open_source(url) as response:
        digest = hashlib.sha256()
        size = 0
        while chunk := response.read(1024 * 1024):
            size += len(chunk)
            if size > MAX_ARTIFACT:
                raise ValueError("Artifact exceeds evidence acquisition bound")
            digest.update(chunk)
        return digest.hexdigest(), response.geturl(), size


def resolve_module_filename(row, artifacts):
    coordinate = row["coordinate"]
    module_name = coordinate[1] + "-" + coordinate[2] + ".module"
    expected = [entry["expected"] for entry in artifacts if
                entry["metadata"] == row["metadata"] and entry["coordinate"] == coordinate
                and entry["artifact"] == module_name]
    if len(expected) != 1 or len(expected[0]) != 1:
        raise ValueError("No unique frozen module metadata hash")
    for root in roots(coordinate[0]):
        url = root + source_path(coordinate, module_name)
        try:
            with open_source(url) as response:
                raw = response.read(MAX_JSON + 1)
            if len(raw) > MAX_JSON or hashlib.sha256(raw).hexdigest() != expected[0][0]:
                raise ValueError("Module metadata does not match frozen baseline")
            module = json.loads(raw)
            matches = set()
            for variant in module.get("variants", []):
                for file in variant.get("files", []):
                    if file.get("name") != row["artifact"]:
                        continue
                    filename = safe_segment(file["url"])
                    if file.get("sha256") and file["sha256"] not in row["expected"]:
                        raise ValueError("Module artifact digest disagrees with baseline")
                    matches.add(filename)
            if len(matches) != 1:
                raise ValueError("No unique module file mapping")
            return matches.pop(), url, expected[0][0]
        except urllib.error.HTTPError as error:
            if error.code not in (404, 410):
                raise
    raise ValueError("Module metadata unavailable")


def inspect_artifact(row, artifacts=(), resolve_name=False):
    result = dict(row)
    filename = row["artifact"]
    if resolve_name and filename.endswith(".aar"):
        try:
            filename, module_url, module_hash = resolve_module_filename(row, artifacts)
            result.update({"resolved_filename": filename, "module_source": module_url, "module_sha256": module_hash})
        except (OSError, ValueError, KeyError) as error:
            return result | {"status": "unavailable", "reason": "Module mapping: " + type(error).__name__}
    relative = source_path(row["coordinate"], filename)
    for root in roots(row["coordinate"][0]):
        url = root + relative
        try:
            try:
                checksum = published_checksum(url)
            except ValueError:
                checksum = None
                result["checksum_note"] = "Invalid sidecar format; require independently downloaded bytes"
            if checksum is not None:
                actual, source = checksum
                method = "publisher-repository-sha256"
                size = None
            else:
                actual, source, size = reacquire(url)
                method = "fresh-authoritative-repository-bytes"
            return result | {"source": source, "actual": actual, "method": method, "bytes": size,
                             "status": "match" if row["expected"] == [actual] else "mismatch"}
        except urllib.error.HTTPError as error:
            if error.code in (404, 410):
                continue
            return result | {"source": url, "status": "unavailable", "reason": "HTTP " + str(error.code)}
        except (OSError, ValueError, UnicodeError) as error:
            return result | {"source": url, "status": "unavailable", "reason": type(error).__name__}
    return result | {"status": "unavailable", "reason": "Not found in configured authoritative repositories"}


def query_json(url, payload=None):
    with open_source(url, None if payload is None else json.dumps(payload).encode("utf-8")) as response:
        data = response.read(MAX_JSON + 1)
        if len(data) > MAX_JSON:
            raise ValueError("Oversized advisory response")
        return json.loads(data)


def scan_advisories(components, output):
    matches = []
    missing = []
    ids = set()
    for start in range(0, len(components), 100):
        batch = components[start:start + 100]
        queries = []
        for row in batch:
            group, name, version = row["coordinate"]
            queries.append({"package": {"ecosystem": "Maven", "name": group + ":" + name}, "version": version})
        try:
            results = query_json("https://api.osv.dev/v1/querybatch", {"queries": queries})["results"]
            if len(results) != len(batch):
                raise ValueError("Advisory response length mismatch")
            for row, result in zip(batch, results):
                vulnerabilities = result.get("vulns", [])
                ids.update(v["id"] for v in vulnerabilities)
                matches.append(row | {"matches": vulnerabilities})
                if result.get("next_page_token"):
                    missing.append(row["coordinate"])
        except (OSError, ValueError, KeyError) as error:
            print("Advisory batch unavailable:", start, type(error).__name__, flush=True)
            missing.extend(row["coordinate"] for row in batch)
    details = {}
    missing_details = []
    for identifier in sorted(ids):
        try:
            safe_segment(identifier)
            details[identifier] = query_json("https://api.osv.dev/v1/vulns/" + identifier)
        except (OSError, ValueError, KeyError):
            missing_details.append(identifier)
    report = {"generated": datetime.now(timezone.utc).isoformat(), "inventory_count": len(components),
              "queried": matches, "unresolved": missing, "advisory_details": details,
              "unresolved_details": missing_details,
              "scope": "Version matches only; reachability and risk disposition require review."}
    (output / "advisories.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print("Advisory inventory:", len(components), "queried:", len(matches), "unique matches:", len(ids),
          "unresolved:", len(missing), "unresolved details:", len(missing_details))
    return not missing and not missing_details


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("inventory", "provenance", "advisories"))
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--prior", type=Path)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    components, artifacts = inventory()
    (args.output / "inventory.json").write_text(
        json.dumps({"components": components, "artifacts": artifacts}, indent=2) + "\n", encoding="utf-8"
    )
    print("Inventory:", len(components), "coordinates,", len(artifacts), "artifact rows")
    if args.mode == "advisories":
        return 0 if scan_advisories(components, args.output) else 1
    if args.mode == "provenance":
        counts = {}
        prior = {}
        if args.prior:
            raw = args.prior.read_bytes()
            if hashlib.sha256(raw).hexdigest() != "0cbeb7a0260f25ab488df48843b5ec112621683fc21245fc3f218e15a69cc3b3":
                raise ValueError("Unexpected prior evidence SHA-256")
            previous = [json.loads(line) for line in raw.splitlines()]
            if len(previous) != len(artifacts):
                raise ValueError("Prior evidence inventory length mismatch")
            for row, record in zip(artifacts, previous):
                canonical = json.loads(json.dumps(row))
                if any(record.get(key) != value for key, value in canonical.items()):
                    raise ValueError("Prior evidence differs from frozen inventory")
                if record["status"] == "match" and record["expected"] == [record["actual"]]:
                    prior[(row["metadata"], tuple(row["coordinate"]), row["artifact"])] = record
            print("Reusing verified artifact comparisons:", len(prior), flush=True)

        def evaluate(row):
            key = (row["metadata"], tuple(row["coordinate"]), row["artifact"])
            return prior[key] if key in prior else inspect_artifact(row, artifacts, resolve_name=bool(args.prior))

        with (args.output / "provenance.jsonl").open("w", encoding="utf-8") as stream:
            with ThreadPoolExecutor(max_workers=4) as pool:
                for index, result in enumerate(pool.map(evaluate, artifacts), 1):
                    stream.write(json.dumps(result) + "\n")
                    stream.flush()
                    status = result["status"]
                    counts[status] = counts.get(status, 0) + 1
                    if index % 50 == 0:
                        print("Artifact evidence:", index, counts, flush=True)
        print("Artifact evidence totals:", counts, flush=True)
        return 0 if counts == {"match": len(artifacts)} else 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
