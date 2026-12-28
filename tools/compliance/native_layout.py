"""Check Android's 16 KiB page requirements on the packaged ELF files.

See https://developer.android.com/guide/practices/page-sizes for the LOAD,
RELRO, zipalign and bundletool checks. Device tests are still necessary.
"""
import argparse
import json
from pathlib import Path
import struct
from typing import BinaryIO
import zipfile

PAGE = 16 * 1024
LOAD, RELRO, WRITE = 1, 0x6474E552, 2
# The app's reviewed Android ABIs, ELF classes and machine IDs.
ABIS = {"arm64-v8a": (2, 183), "x86_64": (2, 62), "armeabi-v7a": (1, 40), "x86": (1, 3)}
BASE = {"libandroidx.graphics.path.so", "libdatastore_shared_counter.so"}
RUNTIME = {"libLiteRt.so", "liblitert_jni.so"}
GENERATION = {"liblitertlm_jni.so", "libLiteRtClGlAccelerator.so"}


def check(condition: bool, message: str) -> None:
    if not condition:
        raise ValueError(message)


def verify_config(raw: bytes) -> None:
    config = json.loads(raw)["optimizations"]["uncompressNativeLibraries"]
    check(config.get("enabled") is True and config.get("alignment") == "PAGE_ALIGNMENT_16K",
          "Bundle does not request 16 KiB native library alignment")


def verify_elf(stream: BinaryIO, file_size: int, abi: str) -> None:
    kind, machine = ABIS[abi]
    wide = kind == 2
    header = stream.read(64 if wide else 52)
    check(len(header) == (64 if wide else 52) and header[:7] == b"\x7fELF" + bytes((kind, 1, 1)),
          "Missing or incompatible ELF header")
    check(struct.unpack_from("<HHI", header, 16) == (3, machine, 1), "Incorrect ELF type or ABI")
    offset, = struct.unpack_from("<Q" if wide else "<I", header, 32 if wide else 28)
    stride, count = struct.unpack_from("<HH", header, 54 if wide else 42)
    layout = struct.Struct("<IIQQQQQQ" if wide else "<IIIIIIII")
    check(stride == layout.size and count > 0 and offset >= len(header)
          and offset + stride * count <= file_size, "Invalid program header table")
    stream.seek(offset)
    writable, protected = [], []
    loads = 0
    for _ in range(count):
        entry = stream.read(stride)
        check(len(entry) == stride, "Truncated program header")
        if wide:
            tag, flags, pos, addr, _, size, mem, align = layout.unpack(entry)
        else:
            tag, pos, addr, _, size, mem, flags, align = layout.unpack(entry)
        if tag == LOAD:
            check(size <= mem and pos + size <= file_size, "Invalid LOAD length")
            check(align >= PAGE and align & (align - 1) == 0 and (addr - pos) % align == 0,
                  "LOAD incompatible with 16 KiB pages")
            loads += 1
            if flags & WRITE:
                writable.append((addr, addr + mem))
        elif tag == RELRO:
            protected.append((addr, addr + mem))
    check(loads > 0, "No LOAD segments")
    for start, end in protected:
        check(end % PAGE == 0 or any(lo <= start and end == hi for lo, hi in writable),
              "Unaligned RELRO leaves writable content in its last page")


def verify_archive(archive: zipfile.ZipFile, *, assistant: bool) -> int:
    prefix = "lib/" if assistant else "base/lib/"
    expected = {prefix + abi + "/" + name for abi in ABIS for name in BASE}
    if assistant:
        for abi in ("arm64-v8a", "x86_64", "armeabi-v7a"):
            expected.update(prefix + abi + "/" + name for name in RUNTIME)
        for abi in ("arm64-v8a", "x86_64"):
            expected.update(prefix + abi + "/" + name for name in GENERATION)
        expected.add(prefix + "armeabi-v7a/libLiteRtClGlAccelerator.so")

    libs = [item for item in archive.infolist() if item.filename.lower().endswith(".so")]
    names = {item.filename for item in libs}
    check(len(libs) == len(names), "Duplicate native library")
    check(names == expected, f"Review native library changes: {sorted(names ^ expected)}")
    for item in libs:
        abi = item.filename.split("/")[-2]
        try:
            with archive.open(item) as stream:
                verify_elf(stream, item.file_size, abi)
        except ValueError as exc:
            raise ValueError(f"{item.filename}: {exc}") from exc
    return len(libs)


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--assistant-apk", type=Path, required=True)
    with zipfile.ZipFile(cli.parse_args().assistant_apk) as apk:
        print(f"Checked {verify_archive(apk, assistant=True)} assistant libraries for 16 KiB pages")
