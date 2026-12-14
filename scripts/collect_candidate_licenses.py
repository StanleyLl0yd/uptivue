#!/usr/bin/env python3
"""Read license declarations only from exact frozen POM bytes; never infer legal acceptance."""
import argparse
from collections import Counter, defaultdict
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import sys
import time
import urllib.error
import xml.etree.ElementTree as ET
import zipfile

from dependency_evidence import inventory, open_source, published_checksum, reacquire, roots, safe_segment, source_path

GRAPH_ARCHIVE = "7cf42cb303f02c6bed379dcd6486b90e57cd012a32ee2ff1bc6125a535d371e1"
GRAPH_HASH = "f51d85f3f2b81d24a2183d7acb33eebf5a657213d80d3043287c120c23bd049d"
PRIOR_ARCHIVE = "e587561f367d0a7b7ded51c44b9df3bbdd12f83d7ce9ed7c4b1c91996c54a644"
PRIOR_SOURCES = "23555cf6e4134d5f6a0fa6b11f6c2ddea59a215a0371b27847a60aed448673b6"
POM_LIMIT = 1024 * 1024
MAX_DEPTH = 16
POM_NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha(raw):
    return hashlib.sha256(raw).hexdigest()


def frozen_poms(artifacts):
    result = {}
    for row in artifacts:
        coord = tuple(row["coordinate"])
        if row["artifact"] != f"{coord[1]}-{coord[2]}.pom":
            continue
        require(len(row["expected"]) == 1, "Ambiguous POM digest")
        digest = row["expected"][0]
        require(result.setdefault(coord, digest) == digest, "Conflicting frozen POM")
    return result


def read_graph(path):
    require(path.stat().st_size <= 2 * POM_LIMIT, "Oversized graph archive")
    require(sha(path.read_bytes()) == GRAPH_ARCHIVE, "Graph archive digest mismatch")
    with zipfile.ZipFile(path) as archive:
        name = "_temp/graph/resolved-graph.json"
        require(archive.namelist().count(name) == 1 and archive.getinfo(name).file_size <= 8 * POM_LIMIT,
                "Invalid graph member")
        raw = archive.read(name)
    require(sha(raw) == GRAPH_HASH, "Graph member digest mismatch")
    graph = json.loads(raw)
    require(len(graph["configurations"]) == 70 and not graph["failures"], "Incomplete prior graph")
    scopes = defaultdict(list)
    for name, row in graph["configurations"].items():
        for coordinate in row["coordinates"]:
            scopes[tuple(coordinate)].append(name)
    require(len(scopes) == 339, "Unexpected selected inventory")
    return scopes


def parse_pom(raw, coordinate, expected):
    require(len(raw) <= POM_LIMIT and sha(raw) == expected, "Frozen POM digest mismatch")
    text = raw.decode("utf-8-sig")
    require("<!DOCTYPE" not in text.upper() and "<!ENTITY" not in text.upper() and "\0" not in text,
            "Disallowed XML declaration")
    root = ET.fromstring(raw)
    ns = POM_NS if root.tag == "{http://maven.apache.org/POM/4.0.0}project" else {}
    require(root.tag in ("project", "{http://maven.apache.org/POM/4.0.0}project"), "Unexpected POM root")

    def get(node, key):
        return node.find(key, ns) if not ns else node.find("m:" + key, ns)

    def value(node, key):
        field = get(node, key)
        return (field.text or "").strip() if field is not None else ""

    parent = get(root, "parent")
    declared = (value(root, "groupId"), value(root, "artifactId"), value(root, "version"))
    inherited = tuple(value(parent, key) for key in ("groupId", "artifactId", "version")) if parent is not None else None
    effective = (declared[0] or (inherited or ("", "", ""))[0], declared[1],
                 declared[2] or (inherited or ("", "", ""))[2])
    require(effective == coordinate, "Literal POM identity differs or needs interpolation")
    if inherited:
        inherited = tuple(safe_segment(part) for part in inherited)
    licenses = get(root, "licenses")
    records = []
    if licenses is not None:
        for node in list(licenses):
            if node.tag.rsplit("}", 1)[-1] != "license":
                continue
            fields = {key: value(node, key) for key in ("name", "url", "distribution", "comments")}
            require(all(len(text) <= 4096 for text in fields.values()), "Oversized license field")
            records.append(fields)
    return {"declared": records, "parent": inherited, "explicit_licenses": licenses is not None}


class Collector:
    def __init__(self, poms, directory, seconds, allow_license_only=False):
        self.poms = poms
        self.directory = directory
        self.directory.mkdir(parents=True, exist_ok=True)
        self.deadline = time.monotonic() + seconds
        self.blocked = set()
        self.cached = {}
        self.allow_license_only = allow_license_only

    def fetch(self, coordinate):
        if coordinate not in self.cached:
            self.cached[coordinate] = self.acquire(coordinate)
        return self.cached[coordinate]

    def acquire(self, coordinate):
        digest = self.poms.get(coordinate)
        if digest is None and not self.allow_license_only:
            return {"status": "no_frozen_pom"}
        cache = self.directory / (digest + ".pom") if digest else None
        if cache is not None and cache.exists():
            try:
                raw = cache.read_bytes()
                parsed = parse_pom(raw, coordinate, digest)
                return {"status": "verified", "sha256": digest, "source": "retained_verified_bytes",
                        "method": "frozen_sha256", **parsed}
            except (OSError, ValueError, ET.ParseError) as error:
                return {"status": "invalid_retained_pom", "reason": str(error)}
        if time.monotonic() >= self.deadline:
            return {"status": "deferred_time_limit"}
        filename = f"{coordinate[1]}-{coordinate[2]}.pom"
        for root in roots(coordinate[0]):
            if root in self.blocked:
                return {"status": "deferred_rate_limit", "source": root}
            url = root + source_path(coordinate, filename)
            try:
                with open_source(url) as response:
                    raw = response.read(POM_LIMIT + 1)
                    source = response.geturl()
                actual = sha(raw)
                parsed = parse_pom(raw, coordinate, digest or actual)
                method = "frozen_sha256"
                corroboration = None
                if digest is None:
                    # Supplemental license provenance only: never admit a build artifact/hash.
                    try:
                        published = published_checksum(url)
                    except (ValueError, UnicodeError):
                        published = None
                    if published is None:
                        corroborated, corroboration, size = reacquire(url)
                        require(size == len(raw), "Independent POM size mismatch")
                        method = "license_only_two_authoritative_downloads"
                    else:
                        corroborated, corroboration = published
                        method = "license_only_published_checksum"
                    require(actual == corroborated, "Independent POM digest mismatch")
                (self.directory / (actual + ".pom")).write_bytes(raw)
                return {"status": "verified", "sha256": actual, "source": source,
                        "method": method, "corroboration": corroboration, **parsed}
            except urllib.error.HTTPError as error:
                if error.code in (404, 410):
                    continue
                if error.code == 429:
                    self.blocked.add(root)
                return {"status": "unavailable", "source": url, "reason": "HTTP " + str(error.code)}
            except (OSError, ValueError, ET.ParseError) as error:
                return {"status": "unverified", "source": url, "reason": str(error)}
        return {"status": "not_found"}

    def declaration(self, coordinate, chain=()):
        if coordinate in chain or len(chain) >= MAX_DEPTH:
            return {"status": "unresolved_parent_chain", "chain": chain + (coordinate,)}
        pom = self.fetch(coordinate)
        if pom["status"] != "verified":
            return {"status": pom["status"], "chain": chain + (coordinate,)}
        records = pom["declared"]
        if records:
            if any(not entry["name"] or any("$" in value for value in entry.values()) for entry in records):
                return {"status": "unresolved_declaration", "chain": chain + (coordinate,), "licenses": records}
            return {"status": "inherited_declaration" if chain else "direct_declaration",
                    "chain": chain + (coordinate,), "licenses": records}
        if pom["explicit_licenses"]:
            return {"status": "empty_declaration", "chain": chain + (coordinate,)}
        if pom["parent"] is not None:
            return self.declaration(pom["parent"], chain + (coordinate,))
        return {"status": "no_declaration", "chain": chain + (coordinate,)}


def restore_prior(path, collector):
    require(path.stat().st_size <= 2 * POM_LIMIT, "Oversized prior license archive")
    require(sha(path.read_bytes()) == PRIOR_ARCHIVE, "Prior license archive mismatch")
    with zipfile.ZipFile(path) as archive:
        name = "pom-sources.jsonl"
        require(archive.namelist().count(name) == 1 and archive.getinfo(name).file_size <= POM_LIMIT,
                "Invalid prior sources member")
        raw = archive.read(name)
        require(sha(raw) == PRIOR_SOURCES, "Prior source report mismatch")
        rows = [json.loads(line) for line in raw.splitlines()]
        require(len(rows) == 724, "Unexpected prior coordinate count")
        retained = set()
        for row in rows:
            if row["status"] != "verified":
                continue
            coord = tuple(row["coordinate"])
            digest = collector.poms.get(coord)
            require(digest is not None and digest == row["sha256"] and coord not in retained,
                    "Prior POM not uniquely frozen")
            member = "poms/" + digest + ".pom"
            require(archive.namelist().count(member) == 1 and archive.getinfo(member).file_size <= POM_LIMIT,
                    "Invalid retained POM member")
            data = archive.read(member)
            parsed = parse_pom(data, coord, digest)
            require(parsed["declared"] == row["declared"] and
                    list(parsed["parent"] or ()) == (row["parent"] or []) and
                    parsed["explicit_licenses"] == row["explicit_licenses"], "Prior declaration differs")
            (collector.directory / (digest + ".pom")).write_bytes(data)
            collector.cached[coord] = {"status": "verified", "sha256": digest,
                                       "source": row["source"], "method": "frozen_sha256",
                                       "retained_archive": PRIOR_ARCHIVE, **parsed}
            retained.add(coord)
        require(len(retained) == 96, "Incomplete prior verified POM inventory")
    print("Reused verified POM bytes:", len(retained), flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("graph_archive", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--prior", type=Path)
    parser.add_argument("--license-only", action="store_true")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    rows, artifacts = inventory()
    scopes = read_graph(args.graph_archive)
    require(len(rows) == 724 and set(scopes) <= {tuple(row["coordinate"]) for row in rows},
            "Unexpected frozen coordinates")
    collector = Collector(frozen_poms(artifacts), args.output / "poms", 600, args.license_only)
    if args.prior:
        restore_prior(args.prior, collector)
    results = []
    # Runtime first, then actually selected tools, then remaining frozen/locked inventory.
    rows.sort(key=lambda row: (
        0 if ":app:releaseRuntimeClasspath" in scopes[tuple(row["coordinate"])]
        else 1 if scopes[tuple(row["coordinate"])] else 2, tuple(row["coordinate"])))
    with (args.output / "licenses.jsonl").open("w", encoding="utf-8") as stream:
        for index, row in enumerate(rows, 1):
            coordinate = tuple(row["coordinate"])
            declaration = collector.declaration(coordinate)
            record = row | {"resolved_scopes": sorted(scopes[coordinate]), "declaration": declaration}
            results.append(record)
            stream.write(json.dumps(record) + "\n")
            stream.flush()
            if index % 50 == 0:
                print("License inventory processed", index, flush=True)
    (args.output / "pom-sources.jsonl").write_text("".join(
        json.dumps({"coordinate": coord, **record}) + "\n" for coord, record in sorted(collector.cached.items())),
        encoding="utf-8")
    statuses = {"direct_declaration", "inherited_declaration"}
    groups = {
        "frozen": results,
        "runtime": [r for r in results if ":app:releaseRuntimeClasspath" in r["resolved_scopes"]],
        "resolved": [r for r in results if r["resolved_scopes"]],
        "utp_locked": [r for r in results if any(":_internal-unified-test-platform" in c for c in r["configurations"])],
    }
    summary = {name: {"count": len(group),
                      "statuses": dict(Counter(r["declaration"]["status"] for r in group))}
               for name, group in groups.items()}
    complete = all(r["declaration"]["status"] in statuses for r in results)
    report = {"generated": datetime.now(timezone.utc).isoformat(),
              "scope": "Frozen or separately corroborated license-only POM declarations or nearest verified parent; "
                       "license-only evidence never changes build verification. Not effective Maven model, "
                       "license terms, embedded notices, redistribution compatibility or legal acceptance.",
              "pom_methods": dict(Counter(row.get("method", row["status"]) for row in collector.cached.values())),
              "complete_declarations": complete, "blocked_sources": sorted(collector.blocked),
              "scopes": summary}
    (args.output / "license-summary.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    for name, counts in summary.items():
        print(name, counts)
    return int(not complete)


if __name__ == "__main__":
    sys.exit(main())
