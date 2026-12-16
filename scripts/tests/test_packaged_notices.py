import io
import json
from pathlib import Path
import tempfile
import unittest
import zipfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from collect_packaged_notices import collect, sha


def archive_bytes(entries):
    stream = io.BytesIO()
    with zipfile.ZipFile(stream, "w") as archive:
        for name, data in entries.items():
            archive.writestr(name, data)
    return stream.getvalue()


class PackagedNoticeTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.home = self.root / "gradle"
        self.home.mkdir()
        self.artifact = self.home / "sample.aar"
        self.apk = self.root / "app.apk"
        self.aab = self.root / "app.aab"
        self.index = self.root / "index.json"
        self.graph = self.root / "graph.json"
        self.output = self.root / "out"
        self.coordinate = ["example", "sample", "1.0"]
        self.index.write_text(json.dumps([{"coordinate": self.coordinate, "file": str(self.artifact)}]))
        self.graph.write_text(json.dumps({"runtime": [self.coordinate, ["example", "bom", "1.0"]]}))
        self.apk.write_bytes(archive_bytes({"META-INF/LICENSE": b"license"}))
        self.aab.write_bytes(archive_bytes({"base/root/META-INF/LICENSE": b"license"}))

    def run_collect(self):
        return collect(self.index, self.graph, self.apk, self.aab, self.output, self.home)

    def test_nested_notice_and_native_inventory_without_legal_claim(self):
        self.artifact.write_bytes(archive_bytes({
            "classes.jar": archive_bytes({"META-INF/LICENSE": b"license", "META-INF/NOTICE": b"notice"}),
            "jni/arm64-v8a/libsample.so": b"synthetic ELF",
        }))
        result = self.run_collect()
        self.assertEqual(2, result["runtime_coordinates"])
        self.assertEqual([("example", "bom", "1.0")], result["coordinates_without_external_archive"])
        self.assertEqual([sha(b"notice")], result["source_notice_digests_not_exactly_present"]["apk"])
        self.assertEqual(3, len(result["artifacts"][0]["entries"]))
        self.assertEqual(b"notice", (self.output / "notice-by-sha256" / (sha(b"notice") + ".notice")).read_bytes())

    def test_unsafe_zip_entry_fails_closed(self):
        self.artifact.write_bytes(archive_bytes({"../LICENSE": b"bad"}))
        with self.assertRaisesRegex(ValueError, "Unsafe ZIP"):
            self.run_collect()

    def test_unselected_artifact_fails_closed(self):
        self.artifact.write_bytes(archive_bytes({"LICENSE": b"license"}))
        self.graph.write_text(json.dumps({"runtime": [["example", "other", "1.0"]]}))
        with self.assertRaisesRegex(ValueError, "outside verified"):
            self.run_collect()

    def test_artifact_outside_gradle_home_refused(self):
        self.index.write_text(json.dumps([{"coordinate": self.coordinate, "file": str(self.apk)}]))
        with self.assertRaisesRegex(ValueError, "Unexpected external"):
            self.run_collect()
