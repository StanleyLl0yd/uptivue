#!/usr/bin/env python3
"""Inventory actual dependency and packaged license bytes; never infer legal clearance."""
import hashlib
import io
import json
import os
from pathlib import Path, PurePosixPath
import re
import sys
import zipfile

MAX_ARCHIVE = 256 * 1024 * 1024
MAX_ENTRY = 64 * 1024 * 1024
MAX_NOTICE = 4 * 1024 * 1024
MAX_SCAN = 256 * 1024 * 1024
MAX_ENTRIES = 100_000
SAFE_COORDINATE = re.compile(r"[A-Za-z0-9_.+~-]+")
NOTICE = re.compile(r"^(LICENSE|LICENCE|NOTICE|COPYING|COPYRIGHT|THIRD[-_ ]?PARTY[-_ ]?(LICENSES?|NOTICES?))([._ -].*)?$", re.I)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def file_digest(path):
    if not path.is_file() or path.stat().st_size > MAX_ARCHIVE:
        raise ValueError(f"Missing or oversized selected archive: {path.name}")
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def safe_name(name):
    parts = PurePosixPath(name).parts
    if not parts or name.startswith("/") or "\\" in name or "\x00" in name or ".." in parts:
        raise ValueError("Unsafe ZIP entry name")
    return parts


def notice_name(name):
    parts = safe_name(name)
    return bool(NOTICE.fullmatch(parts[-1])) or any(
        part.lower() in {"licenses", "licences", "notices"} for part in parts[:-1]
    )


def read_entry(archive, info, limit, budget):
    if info.file_size < 0 or info.file_size > limit or info.file_size > budget[0]:
        raise ValueError(f"Archive entry exceeds evidence budget: {info.filename}")
    with archive.open(info) as stream:
        data = stream.read(info.file_size + 1)
    if len(data) != info.file_size:
        raise ValueError("Archive entry length mismatch")
    budget[0] -= len(data)
    return data


def scan(archive, output, budget, prefix="", depth=0):
    infos = archive.infolist()
    if len(infos) > MAX_ENTRIES or len({info.filename for info in infos}) != len(infos):
        raise ValueError("Oversized or duplicate-entry ZIP inventory")
    records = []
    for info in infos:
        safe_name(info.filename)
        if info.is_dir():
            continue
        name = prefix + info.filename
        if notice_name(info.filename):
            data = read_entry(archive, info, MAX_NOTICE, budget)
            digest = sha(data)
            blob = output / (digest + ".notice")
            if blob.exists() and sha(blob.read_bytes()) != digest:
                raise ValueError("Existing notice evidence differs")
            blob.write_bytes(data)
            records.append({"kind": "notice", "entry": name, "sha256": digest, "bytes": len(data)})
        elif info.filename.lower().endswith(".so"):
            data = read_entry(archive, info, MAX_ENTRY, budget)
            records.append({"kind": "native", "entry": name, "sha256": sha(data), "bytes": len(data)})
        elif info.filename.lower().endswith((".jar", ".aar")):
            if depth >= 2:
                raise ValueError("Nested archive depth exceeds evidence budget")
            data = read_entry(archive, info, MAX_ENTRY, budget)
            with zipfile.ZipFile(io.BytesIO(data)) as nested:
                records.extend(scan(nested, output, budget, name + "!/", depth + 1))
    return records


def inspect(path, output):
    digest = file_digest(path)
    with zipfile.ZipFile(path) as archive:
        records = scan(archive, output, [MAX_SCAN])
    return {"file": path.name, "sha256": digest, "bytes": path.stat().st_size, "entries": records}


def collect(index, graph, apk, aab, output, gradle_home):
    output.mkdir(parents=True, exist_ok=False)
    blobs = output / "notice-by-sha256"
    blobs.mkdir()
    selected = {tuple(row) for row in json.loads(graph.read_text())["runtime"]}
    rows = json.loads(index.read_text())
    if not selected or not rows:
        raise ValueError("Empty runtime inventory")
    artifacts = []
    seen = set()
    for row in rows:
        coord = tuple(row["coordinate"])
        if len(coord) != 3 or any(not SAFE_COORDINATE.fullmatch(part) for part in coord) or coord not in selected:
            raise ValueError("Artifact outside verified runtime graph")
        path = Path(row["file"]).resolve(strict=True)
        if not path.is_relative_to(gradle_home.resolve()) or path.suffix not in {".aar", ".jar"}:
            raise ValueError("Unexpected external runtime artifact location or format")
        key = (coord, path)
        if key in seen:
            raise ValueError("Duplicate artifact inventory row")
        seen.add(key)
        artifacts.append({"coordinate": coord} | inspect(path, blobs))
    packages = {"apk": inspect(apk, blobs), "aab": inspect(aab, blobs)}
    source_notices = {entry["sha256"] for artifact in artifacts for entry in artifact["entries"]
                      if entry["kind"] == "notice"}
    package_notices = {name: {entry["sha256"] for entry in package["entries"] if entry["kind"] == "notice"}
                       for name, package in packages.items()}
    represented = {tuple(artifact["coordinate"]) for artifact in artifacts}
    report = {
        "runtime_coordinates": len(selected),
        "artifacts": artifacts,
        "coordinates_without_external_archive": sorted(selected - represented),
        "artifacts_without_embedded_notice": [
            {"coordinate": artifact["coordinate"], "file": artifact["file"]}
            for artifact in artifacts if not any(entry["kind"] == "notice" for entry in artifact["entries"])
        ],
        "packages": packages,
        "source_notice_digests_not_exactly_present": {
            name: sorted(source_notices - digests) for name, digests in package_notices.items()
        },
        "disposition": "Inventory only. Missing exact byte match is not a legal conclusion; "
                       "merged notices, attribution, native origin and redistribution obligations require review.",
    }
    (output / "packaged-notices.json").write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
    print(f"Runtime: {len(selected)} coordinates, {len(artifacts)} archives; "
          f"{len(source_notices)} distinct source notices; APK/AAB inventory complete")
    return report


if __name__ == "__main__":
    collect(*map(Path, sys.argv[1:]), Path(os.environ["GRADLE_USER_HOME"]))
