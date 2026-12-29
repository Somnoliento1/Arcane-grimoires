"""Draws the sealed page, the item that opens the forbidden pages, and writes its model.

Usage:
  python scripts/page_assets.py [preview.png]
"""
import json
import struct
import sys
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
INK = (14, 8, 14, 255)
# Letters: p-t are the burnt sheet from dark to light, w is the writing, c the chain, a-d the wax from dark to light.
COLORS = {
    " ": (0, 0, 0, 0), "o": INK,
    "p": (40, 26, 24, 255), "q": (62, 42, 34, 255), "r": (86, 60, 46, 255), "s": (112, 80, 58, 255), "t": (142, 106, 76, 255),
    "w": (176, 22, 40, 255), "e": (255, 122, 74, 255), "c": (84, 84, 100, 255), "C": (150, 150, 168, 255),
    "a": (86, 6, 20, 255), "b": (142, 14, 34, 255), "g": (204, 34, 52, 255), "d": (255, 128, 118, 255),
}
SHEET = [
    "   oo  ooooo    ",
    "  otsootttssoo  ",
    "  ottssttsssrro ",
    " oCstwwswwwsrro ",
    " ocCssssssssrqo ",
    "  ocCwwwswwrCco ",
    "  oscCobboorcoo ",
    "  ossoggbboCqo  ",
    "  otobdgbbaoqo  ",
    "  osobggbbaoqo  ",
    " ossCobbaaocqo  ",
    " orCcroaaorCcpo ",
    " oocrwwrwwqqCco ",
    "  orrrqrrqqqpco ",
    "  oeqqooqqpoeo  ",
    "   oo  ooo oo   ",
]


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


rows = [[COLORS[letter] for letter in line] for line in SHEET]
assert len(rows) == 16 and all(len(row) == 16 for row in rows)
write_png(ASSETS / "textures/item/sealed_page.png", rows)
(ASSETS / "models/item/sealed_page.json").write_text(json.dumps(
    {"parent": "minecraft:item/generated", "textures": {"layer0": "arcane_grimoires:item/sealed_page"}}, indent=2) + "\n",
    encoding="utf-8", newline="\n")

if len(sys.argv) > 1:                                # an enlarged preview, for whoever edits the icon
    zoom = 24
    write_png(Path(sys.argv[1]), [[p if p[3] else (139, 139, 139, 255) for p in rows[y // zoom] for _ in range(zoom)] for y in range(16 * zoom)])
