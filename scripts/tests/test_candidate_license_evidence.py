import hashlib
from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from collect_candidate_licenses import Collector, parse_pom


def pom(name, suffix=""):
    return ('<project xmlns="http://maven.apache.org/POM/4.0.0">'
            f'<groupId>example</groupId><artifactId>{name}</artifactId><version>1</version>'
            f'{suffix}</project>').encode()


class LicenseEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.directory = Path(self.temp.name)

    def collector(self, entries):
        digests = {}
        for name, raw in entries.items():
            digest = hashlib.sha256(raw).hexdigest()
            digests[("example", name, "1")] = digest
            (self.directory / (digest + ".pom")).write_bytes(raw)
        return Collector(digests, self.directory, 1)

    def test_exact_identity_and_hash_required(self):
        raw = pom("child")
        digest = hashlib.sha256(raw).hexdigest()
        with self.assertRaises(ValueError):
            parse_pom(raw, ("example", "other", "1"), digest)
        with self.assertRaises(ValueError):
            parse_pom(raw, ("example", "child", "1"), "0" * 64)
        with self.assertRaises(ValueError):
            hostile = b'<!DOCTYPE project [<!ENTITY x "x">]>' + raw
            parse_pom(hostile, ("example", "child", "1"), hashlib.sha256(hostile).hexdigest())

    def test_parent_declaration_retains_provenance(self):
        parent = pom("parent", '<licenses><license><name>Apache License 2.0</name></license></licenses>')
        child = pom("child", '<parent><groupId>example</groupId><artifactId>parent</artifactId>'
                             '<version>1</version></parent>')
        reader = self.collector({"child": child, "parent": parent})
        report = reader.declaration(("example", "child", "1"))
        self.assertEqual("inherited_declaration", report["status"])
        self.assertEqual("Apache License 2.0", report["licenses"][0]["name"])
        self.assertEqual((("example", "child", "1"), ("example", "parent", "1")), report["chain"])

    def test_missing_parent_and_interpolation_fail_closed(self):
        child = pom("child", '<parent><groupId>example</groupId><artifactId>missing</artifactId>'
                             '<version>1</version></parent>')
        unknown = pom("unknown", '<licenses><license><name>${license}</name></license></licenses>')
        reader = self.collector({"child": child, "unknown": unknown})
        self.assertEqual("no_frozen_pom", reader.declaration(("example", "child", "1"))["status"])
        self.assertEqual("unresolved_declaration", reader.declaration(("example", "unknown", "1"))["status"])

    def test_cycle_is_not_a_license(self):
        parent = '<parent><groupId>example</groupId><artifactId>cycle</artifactId><version>1</version></parent>'
        reader = self.collector({"cycle": pom("cycle", parent)})
        self.assertEqual("unresolved_parent_chain", reader.declaration(("example", "cycle", "1"))["status"])


if __name__ == "__main__":
    unittest.main()
