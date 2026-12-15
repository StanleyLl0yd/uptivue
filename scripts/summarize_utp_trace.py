"""Summarize bounded JVM class-load observations, not vulnerability reachability."""

import argparse
from collections import Counter
import json
from pathlib import Path
import re
from urllib.parse import unquote

# Historical UTP coordinate matches, from the retained 49-ID disposition.
NETTY_FAMILIES = ("codec", "codec-http", "codec-http2", "common", "handler", "handler-proxy")
AFFECTED = {
    *(f"io.netty:netty-{family}:{version}"
      for family in NETTY_FAMILIES for version in ("4.1.93.Final", "4.1.110.Final")),
    "com.google.guava:guava:32.0.1-jre",
    "com.google.guava:guava:33.3.1-jre",
    "org.apache.commons:commons-lang3:3.16.0",
    "org.apache.httpcomponents:httpclient:4.5.6",
    "org.bouncycastle:bcpkix-jdk18on:1.79",
    "org.bouncycastle:bcprov-jdk18on:1.79",
}
NAMESPACES = ("io.netty.", "com.google.common.", "org.apache.commons.lang3.",
              "org.apache.http.", "org.bouncycastle.")
TRACE_NAME = re.compile(r"jvm-[0-9]+\.log")
LOAD_LINE = re.compile(r"\[class,load\]\s+([^ ]+) source: (.*)$")
TASK_LINE = re.compile(r"^> Task (\S+)")
MAX_TRACE_BYTES = 64 * 1024 * 1024
MAX_TRACE_FILES = 32


def locked_utp(path):
    rows = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.startswith("#") or "=" not in line:
            continue
        coordinate, configurations = line.split("=", 1)
        scopes = sorted(c for c in configurations.split(",")
                        if c.startswith("_internal-unified-test-platform-"))
        if scopes:
            rows[coordinate] = scopes
    if not AFFECTED.issubset(rows):
        raise ValueError("Historical UTP matches differ from the frozen inventory")
    return rows


def summarize(trace_dir, lockfile, build_log):
    rows = locked_utp(lockfile)
    files = sorted(trace_dir.iterdir())
    if not files or len(files) > MAX_TRACE_FILES:
        raise ValueError("Missing or excessive JVM trace files")
    matches = Counter()
    family_sources = Counter()
    processes = []
    artifact_names = {
        f"{coordinate.split(':')[1]}-{coordinate.split(':')[2]}.jar": coordinate
        for coordinate in AFFECTED
    }
    for path in files:
        if not path.is_file() or not TRACE_NAME.fullmatch(path.name):
            raise ValueError("Unexpected trace file or rotation; evidence incomplete")
        if not 0 < path.stat().st_size < MAX_TRACE_BYTES:
            raise ValueError("Empty or capped trace file; evidence incomplete")
        loads = 0
        with path.open(encoding="utf-8", errors="strict") as source:
            for line in source:
                match = LOAD_LINE.search(line)
                if not match:
                    continue
                loads += 1
                class_name, location = match.groups()
                basename = unquote(location).rsplit("/", 1)[-1].removeprefix("instrumented-")
                coordinate = artifact_names.get(basename)
                if coordinate:
                    matches[coordinate] += 1
                if class_name.startswith(NAMESPACES):
                    # Only known artifact name matches are attributed; other origins
                    # are grouped without exposing local paths or class names.
                    key = coordinate or "unattributed"
                    family_sources[key] += 1
        if not loads:
            raise ValueError("Trace file contains no parsed class-load events")
        processes.append({"loads": loads, "bytes": path.stat().st_size})
    with build_log.open(encoding="utf-8", errors="strict") as source:
        tasks = [match.group(1) for line in source
                 if (match := TASK_LINE.match(line))]
    if not tasks:
        raise ValueError("No Gradle task records")
    utp_tasks = [task for task in tasks if re.search(
        r"utp|unified.test.platform|connected.*AndroidTest|managed.*AndroidTest", task, re.I)]
    return {
        "historical_affected_coordinates": sorted(AFFECTED),
        "locked_utp_coordinates": len(rows),
        "locked_utp_configurations": len({scope for scopes in rows.values() for scope in scopes}),
        "observed_jvm_traces": processes,
        "task_count": len(tasks),
        "observed_utp_task_names": utp_tasks,
        "class_loads_from_matching_jar_basenames": {c: matches[c] for c in sorted(AFFECTED)},
        "class_loads_in_affected_namespaces": dict(sorted(family_sources.items())),
        "limits": [
            "Counts are class-load events from available HotSpot traces, not method invocations.",
            "JAR basename matching does not authenticate origin, and transformed or shaded classes may be unattributed.",
            "Untraced JVMs, native processes, reflection and other execution paths are not excluded.",
            "No observed task or matching source is not proof of non-reachability or independent approval.",
        ],
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--traces", type=Path, required=True)
    parser.add_argument("--lockfile", type=Path, required=True)
    parser.add_argument("--build-log", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = summarize(args.traces, args.lockfile, args.build_log)
    args.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
