"""Recompresses PNG files without touching a pixel. Usage: python scripts/squeeze_png.py file.png ..."""
import struct
import sys
import zlib
from pathlib import Path

for name in sys.argv[1:]:
    path = Path(name)
    old = path.read_bytes()
    chunks, at = [], 8
    while at < len(old):
        size = struct.unpack(">I", old[at:at + 4])[0]
        chunks.append((old[at + 4:at + 8], old[at + 8:at + 8 + size]))
        at += size + 12
    raw = zlib.decompress(b"".join(body for kind, body in chunks if kind == b"IDAT"))
    packed = []
    for strategy in (zlib.Z_DEFAULT_STRATEGY, zlib.Z_FILTERED, zlib.Z_RLE):
        coder = zlib.compressobj(9, zlib.DEFLATED, 15, 9, strategy)
        packed.append(coder.compress(raw) + coder.flush())
    best = min(packed, key=len)
    out, placed = old[:8], False
    for kind, body in chunks:
        if kind == b"IDAT":
            if placed:
                continue
            body, placed = best, True
        out += struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    assert zlib.decompress(best) == raw
    if len(out) < len(old):
        path.write_bytes(out)
    print(path.name, len(old), "->", min(len(old), len(out)))
