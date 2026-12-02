"""Fails when a 64-bit native library in an APK is not ready for 16 KB memory pages (Google Play, from 2025-11).

Each PT_LOAD segment must be aligned to at least 16384 bytes, and a library stored uncompressed must start at a
16384-byte offset in the zip. Usage: python3 tools/check_16k.py app.apk
"""
import struct
import sys
import zipfile

PAGE = 16384


def check(path):
    bad = 0
    with zipfile.ZipFile(path) as z:
        for info in z.infolist():
            name = info.filename
            if not name.endswith(".so") or not (name.startswith("lib/arm64-v8a/") or name.startswith("lib/x86_64/")):
                continue
            data = z.read(name)
            if data[:4] != b"\x7fELF" or data[4] != 2:
                continue
            phoff, = struct.unpack_from("<Q", data, 0x20)
            phentsize, phnum = struct.unpack_from("<HH", data, 0x36)
            aligns = []
            for k in range(phnum):
                off = phoff + k * phentsize
                if struct.unpack_from("<I", data, off)[0] == 1:
                    aligns.append(struct.unpack_from("<Q", data, off + 48)[0])
            z.fp.seek(info.header_offset)
            local = z.fp.read(30)
            n, e = struct.unpack_from("<HH", local, 26)
            start = info.header_offset + 30 + n + e
            stored_ok = info.compress_type != zipfile.ZIP_STORED or start % PAGE == 0
            ok = bool(aligns) and min(aligns) >= PAGE and stored_ok
            bad += 0 if ok else 1
            print(("OK  " if ok else "BAD ") + name, "align=%d" % (min(aligns) if aligns else 0))
    return bad


if __name__ == "__main__":
    failures = sum(check(p) for p in sys.argv[1:])
    if failures:
        sys.exit("%d native libraries are not ready for 16 KB pages" % failures)
