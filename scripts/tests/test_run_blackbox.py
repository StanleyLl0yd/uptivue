import sys
from pathlib import Path
from types import SimpleNamespace
import unittest
from unittest.mock import Mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from run_blackbox import JOURNEYS, run_journeys


class RunBlackBoxTest(unittest.TestCase):
    def assert_all_journeys(self, runner):
        self.assertEqual(len(runner.call_args_list), len(JOURNEYS))
        for call, journey in zip(runner.call_args_list, JOURNEYS):
            command = call.args[0]
            self.assertEqual(command[0], sys.executable)
            self.assertEqual(Path(command[1]).name, journey)
            self.assertEqual(command[2:], [
                "--serial", "emulator-5554", "--apk", "fixture.apk",
                "--expected-cert", "fixture-certificate",
            ])
            self.assertEqual(call.kwargs, {"check": False})

    def test_all_successful(self):
        runner = Mock(return_value=SimpleNamespace(returncode=0))
        self.assertEqual(run_journeys(
            "emulator-5554", Path("fixture.apk"), "fixture-certificate", runner,
        ), 0)
        self.assert_all_journeys(runner)

    def test_failed_journey_does_not_hide_later_results(self):
        runner = Mock(side_effect=[
            SimpleNamespace(returncode=1), OSError("fixture launch error"),
            *[SimpleNamespace(returncode=0) for _ in JOURNEYS[2:]],
        ])
        self.assertEqual(run_journeys(
            "emulator-5554", Path("fixture.apk"), "fixture-certificate", runner,
        ), 1)
        self.assert_all_journeys(runner)
