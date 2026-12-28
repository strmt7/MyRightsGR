"""Exercise package coverage, 32/64-bit layouts, alignment and bundle configuration."""
import io
import json
import struct
import unittest
import zipfile

if __package__:
    from . import native_layout as layout
else:
    import native_layout as layout


def library(abi="arm64-v8a", *, alignment=16384, protected=16384, writable=20000,
            start=32768, position=0, flags=2):
    kind, machine = layout.ABIS[abi]
    wide = kind == 2
    table = struct.Struct("<IIQQQQQQ" if wide else "<IIIIIIII")
    head = bytearray(64 if wide else 52)
    head[:7] = b"\x7fELF" + bytes((kind, 1, 1))
    struct.pack_into("<HHI", head, 16, 3, machine, 1)
    struct.pack_into("<Q" if wide else "<I", head, 32 if wide else 28, len(head))
    struct.pack_into("<HH", head, 54 if wide else 42, table.size, 2 if protected else 1)

    def ph(tag, size):
        if wide:
            return table.pack(tag, flags, position, start, 0, 0, size, alignment)
        return table.pack(tag, position, start, 0, 0, size, flags, alignment)

    return bytes(head) + ph(1, writable) + (ph(0x6474E552, protected) if protected else b"")


class NativeLayoutTest(unittest.TestCase):
    def validate(self, data, abi="arm64-v8a"):
        layout.verify_elf(io.BytesIO(data), len(data), abi)

    def test_alignment_and_end_of_segment_exception_for_each_abi(self):
        for abi in layout.ABIS:
            with self.subTest(abi=abi):
                self.validate(library(abi), abi)
                self.validate(library(abi, protected=0), abi)
                self.validate(library(abi, protected=8192, writable=8192), abi)
                for bad in [dict(alignment=4096), dict(alignment=17000), dict(position=1),
                            dict(protected=8192), dict(protected=8192, writable=8192, flags=4)]:
                    with self.assertRaises(ValueError):
                        self.validate(library(abi, **bad), abi)

    def test_architecture_and_complete_table(self):
        for data in [b"", library("x86_64"), library("armeabi-v7a"), library()[:-1]]:
            with self.assertRaises(ValueError):
                self.validate(data)

    def test_release_inventory_is_independent_of_the_assistant(self):
        def bundle(omit=None, add=None):
            data = io.BytesIO()
            with zipfile.ZipFile(data, "w") as archive:
                for abi in layout.ABIS:
                    for name in layout.BASE:
                        if (abi, name) != omit:
                            archive.writestr(f"base/lib/{abi}/{name}", library(abi))
                if add:
                    archive.writestr(add, library())
            return zipfile.ZipFile(data)

        with bundle() as archive:
            self.assertEqual(8, layout.verify_archive(archive, assistant=False))
            with self.assertRaises(ValueError):
                layout.verify_archive(archive, assistant=True)
        for args in [dict(omit=("x86", "libdatastore_shared_counter.so")),
                     dict(add="base/lib/arm64-v8a/liblitertlm_jni.so")]:
            with bundle(**args) as archive, self.assertRaises(ValueError):
                layout.verify_archive(archive, assistant=False)

    def test_alignment_request_must_be_enabled(self):
        def config(enabled, align):
            flags = {"enabled": enabled, "alignment": align}
            return json.dumps({"optimizations": {"uncompressNativeLibraries": flags}}).encode()

        layout.verify_config(config(True, "PAGE_ALIGNMENT_16K"))
        for raw in [config(True, "PAGE_ALIGNMENT_4K"), config(False, "PAGE_ALIGNMENT_16K")]:
            with self.assertRaises(ValueError):
                layout.verify_config(raw)


if __name__ == "__main__":
    unittest.main()
