import contextlib
import io
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile

from scripts.verify_native_alignment import check_library, verify


def fixture(machine=183, alignment=16384, offset=0, address=0, size=120, kind=1):
    data = bytearray(120)
    data[:6] = b"\x7fELF\x02\x01"
    struct.pack_into("<H", data, 18, machine)
    struct.pack_into("<Q", data, 32, 64)
    struct.pack_into("<HH", data, 54, 56, 1)
    struct.pack_into("<IIQQQQQQ", data, 64, kind, 5, offset, address, address, size, size, alignment)
    return bytes(data)


class NativeAlignmentTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.package = Path(self.temp.name) / "fixture.zip"

    def verify_entries(self, entries):
        with zipfile.ZipFile(self.package, "w") as archive:
            for name, content in entries.items():
                archive.writestr(name, content)
        with contextlib.redirect_stdout(io.StringIO()):
            verify(self.package)

    def test_managed_dex_without_native_libraries(self):
        self.verify_entries({"classes.dex": b"fixture"})

    def test_arm64_x86_64_in_apk_and_aab(self):
        for prefix in ("", "base/"):
            with self.subTest(prefix=prefix):
                self.verify_entries({
                    prefix + "lib/arm64-v8a/libexample.so": fixture(),
                    prefix + "lib/x86_64/libexample.so": fixture(machine=62),
                })

    def test_missing_or_unapproved_abi_rejected(self):
        for entries in (
            {"lib/arm64-v8a/libexample.so": fixture()},
            {"lib/armeabi-v7a/libexample.so": fixture()},
            {"base/lib/arm64-v8a/libexample.so": fixture(),
             "feature/lib/x86_64/libexample.so": fixture(machine=62)},
        ):
            with self.subTest(entries=list(entries)), self.assertRaises(ValueError):
                self.verify_entries(entries)

    def test_invalid_elf_or_architecture_rejected(self):
        for data in (b"not ELF", fixture(machine=62), fixture()[:80], fixture(kind=0)):
            with self.subTest(data=data[:6]), self.assertRaises(ValueError):
                check_library("lib/arm64-v8a/libexample.so", data)

    def test_bad_segment_alignment_or_bounds_rejected(self):
        for data in (
            fixture(alignment=4096), fixture(alignment=24576),
            fixture(address=4096), fixture(offset=1, address=1), fixture(size=121),
        ):
            with self.subTest(data=data[-8:]), self.assertRaises(ValueError):
                check_library("lib/arm64-v8a/libexample.so", data)

    def test_larger_power_of_two_alignment_accepted(self):
        check_library("lib/arm64-v8a/libexample.so", fixture(alignment=65536))


if __name__ == "__main__":
    unittest.main()
