import subprocess
import sys
from pathlib import Path
import unittest
from unittest.mock import Mock, patch
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from release_blackbox import Emulator, actionable_target, find_nodes, selected, tap_bounds


class ReleaseBlackBoxTest(unittest.TestCase):
    def tree(self, content):
        return ET.fromstring("<hierarchy>" + content + "</hierarchy>")

    def test_select_clickable_ancestor_not_duplicate_heading(self):
        root = self.tree(
            '<node package="com.sl.uptivue" text="History" clickable="false"/>'
            '<node package="com.sl.uptivue" clickable="true" enabled="true" bounds="[10,20][50,80]">'
            '<node package="com.sl.uptivue" text="History"/></node>'
            '<node package="com.other.app" text="History" clickable="true" enabled="true" bounds="[0,0][100,100]"/>'
        )
        self.assertEqual(len(find_nodes(root, "History")), 2)
        self.assertEqual(tap_bounds(root, "History"), (30, 50))

    def test_disabled_and_ambiguous_controls(self):
        node = '<node package="com.sl.uptivue" text="Record" clickable="true" enabled="%s" bounds="%s"/>'
        self.assertIsNone(tap_bounds(self.tree(node % ("false", "[0,0][20,20]")), "Record"))
        with self.assertRaises(ValueError):
            tap_bounds(self.tree(node % ("true", "[0,0][20,20]") + node % ("true", "[40,40][60,60]")), "Record")

    def test_enabled_checkable_control(self):
        root = self.tree(
            '<node package="com.sl.uptivue" text="Dark" clickable="false" '
            'checkable="true" checked="false" enabled="true" bounds="[10,20][50,80]"/>'
        )
        self.assertEqual(tap_bounds(root, "Dark"), (30, 50))
        self.assertFalse(selected(root, "Dark"))

    def test_clipped_controls_are_not_safe_tap_targets(self):
        for rect, direction in (("[10,20][50,30]", -1), ("[10,90][50,100]", 1)):
            root = self.tree(
                '<node package="com.sl.uptivue" scrollable="true" bounds="[0,20][100,100]">'
                f'<node package="com.sl.uptivue" text="Delete" clickable="true" enabled="true" bounds="{rect}"/>'
                '</node>'
            )
            self.assertIsNotNone(tap_bounds(root, "Delete"))
            self.assertIsNone(tap_bounds(root, "Delete", clear_edges=True))
            self.assertEqual(actionable_target(root, "Delete")[1], direction)

    def test_fully_visible_control_inside_viewport(self):
        root = self.tree(
            '<node package="com.sl.uptivue" scrollable="true" bounds="[0,20][100,100]">'
            '<node package="com.sl.uptivue" text="Delete" clickable="true" enabled="true" bounds="[10,40][50,80]"/>'
            '</node>'
        )
        self.assertEqual(tap_bounds(root, "Delete", clear_edges=True), (30, 60))

    def test_reveal_custom_predicate_scrolls_to_matching_result(self):
        emulator = object.__new__(Emulator)
        empty = self.tree("")
        result = self.tree('<node package="com.sl.uptivue" text="Comparison ready"/>')
        emulator.snapshot = Mock(side_effect=[empty, result])
        emulator.adb = Mock(return_value="Physical size: 1080x1920")
        with patch("release_blackbox.time.sleep"):
            self.assertTrue(emulator.reveal(
                "comparison", predicate=lambda root: bool(find_nodes(root, "Comparison ready"))))
        self.assertEqual(emulator.snapshot.call_count, 2)
        self.assertTrue(any("swipe" in call.args for call in emulator.adb.call_args_list))
        with self.assertRaises(ValueError):
            emulator.reveal("comparison", clickable=True, predicate=lambda root: True)

    def test_theme_selection_semantics(self):
        root = self.tree(
            '<node package="com.sl.uptivue" clickable="true" checked="true">'
            '<node package="com.sl.uptivue" text="Dark"/></node>'
            '<node package="com.sl.uptivue" clickable="true" checked="false">'
            '<node package="com.sl.uptivue" text="Light"/></node>'
        )
        self.assertTrue(selected(root, "Dark"))
        self.assertFalse(selected(root, "Light"))

    def test_launch_requires_visible_app_evidence(self):
        emulator = object.__new__(Emulator)
        emulator.adb = Mock(return_value="Status: ok\n")
        emulator.wait = Mock(side_effect=ValueError("UI unavailable"))
        with self.assertRaises(ValueError), patch("builtins.print"):
            emulator.launch()
        predicate, label = emulator.wait.call_args.args
        self.assertEqual(label, "Monitoring coverage: unknown")
        self.assertFalse(predicate(self.tree(
            '<node package="com.other.app" text="Monitoring coverage: unknown"/>')))
        self.assertTrue(predicate(self.tree(
            '<node package="com.sl.uptivue" text="Monitoring coverage: unknown"/>')))
        self.assertEqual(emulator.wait.call_args.kwargs["timeout"], 60)

    def test_wait_reports_failed_snapshots_without_accepting_stale_state(self):
        emulator = object.__new__(Emulator)
        emulator.last_snapshot = self.tree(
            '<node package="com.sl.uptivue" text="old"/>')
        emulator.snapshot = Mock(side_effect=subprocess.TimeoutExpired("dump", 15))
        with patch("release_blackbox.time.monotonic", side_effect=[0, 0, 31]), \
                patch("release_blackbox.time.sleep"), patch("builtins.print") as report:
            with self.assertRaises(ValueError):
                emulator.wait(lambda root: True, "fresh evidence")
        self.assertIsNone(emulator.last_snapshot)
        self.assertEqual(report.call_args.args[1]["snapshot_failures"], 1)
        self.assertEqual(report.call_args.args[1]["valid_snapshots"], 0)

    def test_never_operates_on_physical_device_or_local_session(self):
        with patch.dict("os.environ", {"GITHUB_ACTIONS": "true"}, clear=True):
            with self.assertRaises(ValueError):
                Emulator("physical-serial")
        with patch.dict("os.environ", {}, clear=True):
            with self.assertRaises(ValueError):
                Emulator("emulator-5554")
