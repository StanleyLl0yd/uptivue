#!/usr/bin/env python3
"""Read-only M3 dependency delta; reuse retained parent POMs without refreshing old inventory."""
from collections import Counter
import json
from pathlib import Path
import sys
import zipfile

from collect_candidate_licenses import Collector, POM_LIMIT, frozen_poms, parse_pom, require, sha
from dependency_evidence import inventory, scan_advisories

PRIOR_SHA = "83dd8335a3028cbe08dacbfabf532bff6a2e6c6e95cce1e82aeba9ee7d0273e2"
DELTA = {
    ("androidx.annotation", "annotation-jvm", "1.10.0"),
    ("androidx.annotation", "annotation", "1.10.0"),
    ("androidx.startup", "startup-runtime", "1.2.0"),
    ("com.squareup.okhttp3", "mockwebserver3", "5.5.1"),
    ("com.squareup.okhttp3", "mockwebserver", "5.5.1"),
    ("com.squareup.okhttp3", "okhttp-android", "5.5.1"),
    ("com.squareup.okhttp3", "okhttp-tls", "5.5.1"),
    ("com.squareup.okhttp3", "okhttp", "5.5.1"),
    ("com.squareup.okio", "okio-jvm", "3.18.1"),
    ("com.squareup.okio", "okio", "3.18.1"),
}


class DeltaCollector(Collector):
    def __init__(self, poms, directory, archive):
        super().__init__(poms, directory, 180, allow_license_only=True)
        self.archive = archive
        names = archive.namelist()
        require(len(names) <= 2000 and len(set(names)) == len(names), "Unexpected prior archive layout")
        info = archive.getinfo("pom-sources.jsonl")
        require(info.file_size <= 4 * POM_LIMIT, "Oversized prior source inventory")
        records = [json.loads(line) for line in archive.read(info).splitlines()]
        require(len(records) == 724, "Unexpected prior source count")
        self.prior = {tuple(row["coordinate"]): row for row in records}
        require(len(self.prior) == len(records), "Duplicate prior coordinates")
        self.reused = set()

    def acquire(self, coordinate):
        prior = self.prior.get(coordinate)
        if prior is not None and prior["status"] == "verified":
            digest = prior["sha256"]
            frozen = self.poms.get(coordinate)
            require(frozen is None or frozen == digest, "Retained POM differs from current frozen hash")
            require(len(digest) == 64 and all(c in "0123456789abcdef" for c in digest), "Invalid retained digest")
            info = self.archive.getinfo("poms/" + digest + ".pom")
            require(info.file_size <= POM_LIMIT, "Oversized retained POM")
            raw = self.archive.read(info)
            parsed = parse_pom(raw, coordinate, digest)
            require(parsed["declared"] == prior["declared"] and
                    list(parsed["parent"] or ()) == (prior["parent"] or []) and
                    parsed["explicit_licenses"] == prior["explicit_licenses"], "Retained declaration mismatch")
            (self.directory / (digest + ".pom")).write_bytes(raw)
            self.reused.add(coordinate)
            return prior | parsed | {"retained_archive": PRIOR_SHA}
        return super().acquire(coordinate)


def main():
    archive_path, output = map(Path, sys.argv[1:])
    require(archive_path.stat().st_size <= 16 * POM_LIMIT, "Oversized prior archive")
    require(sha(archive_path.read_bytes()) == PRIOR_SHA, "Prior license archive mismatch")
    output.mkdir(parents=True, exist_ok=False)
    rows, artifacts = inventory()
    delta = [row for row in rows if tuple(row["coordinate"]) in DELTA]
    require({tuple(row["coordinate"]) for row in delta} == DELTA, "Incomplete M3 delta")
    require(sum(row["runtime"] for row in delta) == 7, "Unexpected M3 runtime delta")
    # Keep license and advisory evidence independent even if one source is unavailable.
    advisory_complete = scan_advisories(delta, output)
    advisories = json.loads((output / "advisories.json").read_text())
    matches = {":".join(row["coordinate"]): [v["id"] for v in row["matches"]]
               for row in advisories["queried"] if row["matches"]}
    with zipfile.ZipFile(archive_path) as archive:
        collector = DeltaCollector(frozen_poms(artifacts), output / "poms", archive)
        results = [row | {"declaration": collector.declaration(tuple(row["coordinate"]))} for row in delta]
        (output / "pom-sources.jsonl").write_text("".join(
            json.dumps({"coordinate": coord, **record}) + "\n"
            for coord, record in sorted(collector.cached.items())))
        report = {"coordinates": results, "declaration_statuses": dict(Counter(
            row["declaration"]["status"] for row in results)),
            "reused_parent_coordinates": sorted(collector.reused),
            "advisory_complete": advisory_complete, "advisory_matches": matches,
            "scope": "Exact M3 new coordinates only. Not a new full inventory or legal/risk disposition."}
        (output / "delta-summary.json").write_text(json.dumps(report, indent=2) + "\n")
        print("M3 delta:", len(delta), "runtime:", sum(row["runtime"] for row in delta),
              "declarations:", report["declaration_statuses"], "OSV matches:", matches, flush=True)
        complete = all(row["declaration"]["status"] in {"direct_declaration", "inherited_declaration"}
                       for row in results)
    return int(not advisory_complete or bool(matches) or not complete)


if __name__ == "__main__":
    sys.exit(main())
