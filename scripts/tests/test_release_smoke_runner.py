import sys
from pathlib import Path
import unittest
from unittest.mock import Mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from release_smoke import APP, run_cases


class ReleaseSmokeRunnerTest(unittest.TestCase):
    def test_failed_case_does_not_hide_independent_result_or_pass_gate(self):
        emulator = Mock()
        emulator.adb.side_effect = ["FAILURES!!!\n", "OK (1 test)\n"]
        with self.assertRaisesRegex(ValueError, "First"):
            run_cases(emulator, [("First", 1, 120), ("Second", 1, 180)])
        self.assertEqual(2, emulator.adb.call_count)
        self.assertIn(f"{APP}.Second", emulator.adb.call_args.args)
        self.assertEqual(2, emulator.stop.call_count)

    def test_exact_count_and_no_failure_marker_required(self):
        for output in ("OK (1 test)\n", "OK (2 tests)\nFAILURES!!!"):
            emulator = Mock()
            emulator.adb.return_value = output
            with self.assertRaises(ValueError):
                run_cases(emulator, [("Fixture", 2, 120)])
        emulator = Mock()
        emulator.adb.return_value = "OK (2 tests)\n"
        run_cases(emulator, [("Fixture", 2, 120)])
