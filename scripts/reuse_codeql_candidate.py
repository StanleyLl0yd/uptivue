"""Resume the exact verified candidate after a confirmed upstream acquisition failure."""

import hashlib
import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
import zipfile

from prepare_codeql_candidate import inventory, affected_modules, META, NS, require

ZIP_SHA = "4e686e59c6b4cafbb65124d5394bfec2f2c34932c501475fa77f33bb8cf4ef44"
PREFIX = "_temp/codeql-candidate/"
MEMBERS = {
    "app.attempt.lockfile": "a30acbf46ee0334cfa5a1a10e65e664b98c5016ac397f43986561fe9c6056a5d",
    "core.attempt.lockfile": "6816b84768abdfe3aa7d5d11a2c07e5e5a7803e91100b36c0819bcbf2045cc60",
    "added-artifacts.json": "3ee2a5e759c998e84db057662ba0b8a130e7913396f429376880444050d15601",
    "advisories.json": "a304077fd0b2d54b5439c7d9b60ecc52488af14cb2c8976a6ddd5d46f98dae67",
    "first-discovery.xml": "e7a4a14b7f89a342a2fb00ccf441c4a1168f74add4a157e59c8d25cfcf36759f",
    "first-provenance.jsonl": "15ee3bd6b6dbfaf37ff490bc08ba3f9357fe0bd8aef688c012824fa4c8c8f922",
    "second-discovery.xml": "e390c37d34e014c2078b3298235109bca43803e91e8485e81bb677596c4ba7b7",
    "second-provenance.jsonl": "f5a8a29d875865fb31ba03eda5ccc08a33a34879c54c4be56f1435e3b339a44d",
    "update-modules.txt": "d9ae10c04a1ca0d93a8d2e14b448db4257946dcac6c4ab678b71788b59927071",
    "verification-metadata.xml": "767d030e47f160ac85c45ecd9cd72df05fa93a5306fc3c870aa5b6e8023468b2",
}


def main():
    require(len(sys.argv) == 3, "Pinned candidate ZIP and output directory required")
    archive, output = map(Path, sys.argv[1:])
    require(archive.stat().st_size <= 1024 * 1024, "Oversized prior archive")
    require(hashlib.sha256(archive.read_bytes()).hexdigest() == ZIP_SHA, "Prior archive digest differs")
    output.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive) as z:
        require(sorted(z.namelist()) == sorted(PREFIX + name for name in MEMBERS), "Unexpected archive members")
        for name, digest in MEMBERS.items():
            member = PREFIX + name
            require(z.getinfo(member).file_size <= 2 * 1024 * 1024, "Oversized member")
            raw = z.read(member)
            require(hashlib.sha256(raw).hexdigest() == digest, "Prior member digest differs")
            (output / name).write_bytes(raw)
    for project in ("app", "core"):
        require(Path(project + "/gradle.lockfile").read_bytes() ==
                (output / (project + ".attempt.lockfile")).read_bytes(), "Prior lock input changed")
    old = inventory(META)
    new = inventory(output / "verification-metadata.xml")
    additions = json.loads((output / "added-artifacts.json").read_text())
    delta = {(tuple(row["coordinate"]), row["artifact"]): [row["sha256"]] for row in additions}
    require(len(additions) == len(delta) == 145 and not old.keys() & delta.keys() and
            new == old | delta, "Prior candidate delta differs")
    policy = lambda path: ET.canonicalize(ET.tostring(ET.parse(path).getroot().find("g:configuration", NS)),
                                         strip_text=True)
    require(policy(META) == policy(output / "verification-metadata.xml"), "Policy changed")
    queried = json.loads((output / "advisories.json").read_text())
    coordinates = {tuple(row["coordinate"]) for row in queried["queried"]}
    require(queried["inventory_count"] == len(coordinates) == 73 and
            not queried["unresolved"] and not queried["unresolved_details"] and
            all(not row["matches"] for row in queried["queried"]) and
            coordinates == {coordinate for coordinate, _ in new} - {coordinate for coordinate, _ in old},
            "Prior advisory delta differs")
    affected_modules(output)
    require(hashlib.sha256((output / "update-modules.txt").read_bytes()).hexdigest() ==
            MEMBERS["update-modules.txt"], "Prior module update scope differs")
    print("Reused 145 exact verified additions and completed 73-coordinate OSV delta; no rescan")


if __name__ == "__main__":
    main()
