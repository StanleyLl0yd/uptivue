import sys
from pathlib import Path
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from release_blackbox import Emulator, find_nodes, selected, tap_bounds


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

    def test_theme_selection_semantics(self):
        root = self.tree(
            '<node package="com.sl.uptivue" clickable="true" checked="true">'
            '<node package="com.sl.uptivue" text="Dark"/></node>'
            '<node package="com.sl.uptivue" clickable="true" checked="false">'
            '<node package="com.sl.uptivue" text="Light"/></node>'
        )
        self.assertTrue(selected(root, "Dark"))
        self.assertFalse(selected(root, "Light"))

    def test_never_operates_on_physical_device_or_local_session(self):
        with patch.dict("os.environ", {"GITHUB_ACTIONS": "true"}, clear=True):
            with self.assertRaises(ValueError):
                Emulator("physical-serial")
        with patch.dict("os.environ", {}, clear=True):
            with self.assertRaises(ValueError):
                Emulator("emulator-5554")
