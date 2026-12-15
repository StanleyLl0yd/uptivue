import importlib.util
import tempfile
from pathlib import Path
import unittest

SCRIPT = Path(__file__).resolve().parents[1] / "summarize_utp_trace.py"
SPEC = importlib.util.spec_from_file_location("summarize_utp_trace", SCRIPT)
TRACE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(TRACE)


class UtpTraceTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.traces = self.root / "traces"
        self.traces.mkdir()
        self.lock = self.root / "app.lock"
        self.lock.write_text("\n".join(
            c + "=_internal-unified-test-platform-core" for c in sorted(TRACE.AFFECTED)),
            encoding="utf-8")
        self.build = self.root / "build.log"
        self.build.write_text("> Task :app:assembleReleaseAndroidTest\n", encoding="utf-8")

    def test_exact_name_and_unattributed_sources(self):
        (self.traces / "jvm-123.log").write_text(
            "[0.1s][info][class,load] io.netty.Fixture source: file:/tmp/instrumented-netty-handler-4.1.93.Final.jar\n"
            "[0.2s][info][class,load] io.netty.Other source: file:/tmp/shaded.jar\n",
            encoding="utf-8")
        report = TRACE.summarize(self.traces, self.lock, self.build)
        self.assertEqual(report["class_loads_from_matching_jar_basenames"][
            "io.netty:netty-handler:4.1.93.Final"], 1)
        self.assertEqual(report["class_loads_in_affected_namespaces"]["unattributed"], 1)
        self.assertEqual(report["observed_utp_task_names"], [])
        self.assertEqual(len(report["observed_jvm_traces"]), 1)

    def test_reject_rotation_or_missing_events(self):
        trace = self.traces / "jvm-123.log"
        trace.write_text("not a class-load event\n", encoding="utf-8")
        with self.assertRaises(ValueError):
            TRACE.summarize(self.traces, self.lock, self.build)
        (self.traces / "jvm-123.log.0").write_text("rotation\n", encoding="utf-8")
        with self.assertRaises(ValueError):
            TRACE.summarize(self.traces, self.lock, self.build)
