import struct
import sys
import zipfile

PAGE_SIZE = 16384
ABIS = {"arm64-v8a", "x86_64"}


def check_library(name, data):
    if data[:6] != b"\x7fELF\x02\x01" or len(data) < 64:
        raise ValueError(f"{name}: expected little-endian ELF64")
    machine = struct.unpack_from("<H", data, 18)[0]
    abi = name.split("/")[-2]
    if machine != {"arm64-v8a": 183, "x86_64": 62}[abi]:
        raise ValueError(f"{name}: wrong architecture")
    phoff = struct.unpack_from("<Q", data, 32)[0]
    entsize, count = struct.unpack_from("<HH", data, 54)
    if entsize < 56 or phoff + entsize * count > len(data):
        raise ValueError(f"{name}: invalid program headers")
    loads = 0
    for i in range(count):
        kind, _, offset, vaddr, _, filesz, _, align = struct.unpack_from("<IIQQQQQQ", data, phoff + i * entsize)
        if kind != 1:
            continue
        loads += 1
        if align < PAGE_SIZE or align & (align - 1) or offset % PAGE_SIZE != vaddr % PAGE_SIZE or offset + filesz > len(data):
            raise ValueError(f"{name}: invalid 16 KB load alignment")
    if not loads:
        raise ValueError(f"{name}: no loadable segments")


def verify(path):
    with zipfile.ZipFile(path) as archive:
        names = [name for name in archive.namelist() if "/lib/" in "/" + name and name.endswith(".so")]
        if not names:
            print(f"{path}: no packaged native libraries")
            return
        libs = {}
        for name in names:
            abi, library = name.split("/")[-2:]
            if abi not in ABIS:
                raise ValueError(f"{name}: unsupported native ABI")
            module = name.rsplit("/lib/", 1)[0] if "/lib/" in name else ""
            libs.setdefault((module, library), set()).add(abi)
            check_library(name, archive.read(name))
        for name, abis in libs.items():
            if abis != ABIS:
                raise ValueError(f"{name}: missing required ABI")
        print(f"{path}: {len(names)} native entries checked")


if __name__ == "__main__":
    for argument in sys.argv[1:]:
        verify(argument)
