"""Draws the icons of the rings and amulets, and writes their item models and recipes.

Usage:
  python scripts/charm_assets.py [preview.png]
"""
import json
import struct
import sys
import zlib
from pathlib import Path

RESOURCES = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = RESOURCES / "assets/arcane_grimoires"
RECIPES = RESOURCES / "data/arcane_grimoires/recipe"
CLEAR, INK = (0, 0, 0, 0), (26, 20, 26, 255)
GOLD = [(92, 56, 20), (150, 98, 34), (204, 146, 54), (240, 192, 92), (255, 232, 158)]
SILVER = [(34, 38, 50), (62, 68, 84), (98, 106, 126), (142, 152, 172), (214, 224, 236)]
BONE = [(70, 58, 50), (112, 96, 80), (160, 142, 116), (204, 188, 156), (238, 228, 202)]
COPPER = [(92, 36, 22), (146, 62, 38), (196, 96, 60), (228, 136, 94), (250, 184, 144)]
WATER = [(14, 44, 120), (28, 92, 200), (60, 152, 246), (134, 212, 255), (236, 252, 255)]
AMBER = [(120, 48, 8), (196, 92, 14), (244, 148, 30), (255, 204, 84), (255, 248, 204)]
GREEN = [(10, 66, 40), (20, 116, 62), (46, 176, 88), (124, 226, 134), (228, 255, 214)]
SOUL = [(8, 40, 52), (12, 84, 98), (24, 146, 156), (92, 220, 214), (222, 255, 246)]
VIOLET = [(48, 18, 98), (88, 38, 164), (140, 74, 224), (194, 142, 255), (244, 226, 255)]
RED = [(84, 10, 22), (150, 20, 34), (214, 42, 48), (250, 112, 88), (255, 218, 190)]


class Canvas:
    def __init__(self):
        self.rows = [[CLEAR] * 16 for _ in range(16)]

    def art(self, x0, y0, ramp, lines):
        """One digit per pixel, from 0 (shade) to 4 (light)."""
        for y, line in enumerate(lines):
            for x, tone in enumerate(line):
                if tone != " ":
                    self.rows[y0 + y][x0 + x] = ramp[int(tone)] + (255,)
        return self

    def outline(self):
        old = [row[:] for row in self.rows]
        near = ((1, 0), (-1, 0), (0, 1), (0, -1))
        for y in range(16):
            for x in range(16):
                if not old[y][x][3] and any(0 <= x + a < 16 and 0 <= y + b < 16 and old[y + b][x + a][3] for a, b in near):
                    self.rows[y][x] = INK
        return self


BAND = ["  433332  ", " 43    32 ", "43      21", "33      21", "32      21", " 22    21 ", "  221111  ", "   1110   "]
CHAIN = ["  4      3  ", " 3        2 ", "3          2", "2          1", " 3        2 ", "  2      1  ", "   3    2   ", "    2  1    "]


def ring(metal):
    return Canvas().art(3, 7, metal, BAND)


def amulet(metal):
    return Canvas().art(2, 1, metal, CHAIN)


ICONS = {
    # A drop of water.
    "spring_ring": ring(SILVER).art(5, 6, SILVER, ["3    2", " 3221 "]).art(6, 1, WATER, ["  3 ", " 33 ", "3432", "3322", "2221", " 11 "]),
    # An hourglass.
    "haste_ring": ring(GOLD).art(5, 1, GOLD, ["443332", "      ", "      ", "      ", "      ", "322211"]).art(6, 2, AMBER, ["4432", " 32 ", " 32 ", "4321"]),
    # A cut emerald set low, for whoever wastes nothing.
    "thrift_ring": ring(COPPER).art(4, 6, COPPER, ["43    21", " 322211 "]).art(5, 3, GREEN, [" 4332 ", "433221", "322110"]),
    # A skull with lit eyes.
    "reaper_ring": ring(SILVER).art(4, 2, BONE, [" 443332 ", "44333322", "4  33  2", "3  32  1", " 332221 ", "  3 2 1 "]).art(5, 4, SOUL, ["34  34", "22  22"]),
    # Two stones that touch: one of fire, one of ice.
    "resonance_ring": ring(GOLD).art(4, 6, GOLD, ["43    21", " 322211 "]).art(4, 3, RED, [" 43 ", "4321", " 21 "]).art(8, 3, WATER, [" 43 ", "4321", " 21 "]).art(7, 1, VIOLET, ["43", "32"]),
    # A deep round reservoir.
    "reserve_amulet": amulet(GOLD).art(4, 7, GOLD, ["  4332  ", " 4    2 ", "4      1", "3      1", "3      1", "2      0", " 2    0 ", "  1100  "])
        .art(5, 8, WATER, [" 3332 ", "344322", "343221", "332211", "222110", " 1110 "]),
    # A star of fire.
    "impetus_amulet": amulet(COPPER).art(3, 6, GOLD, ["    43    ", "    32    ", "  4    2  ", "43      21", "32      10", "  2    1  ", "    21    ", "    10    "])
        .art(5, 8, RED, [" 4332 ", "443321", "332211", " 2110 "]),
    # A small shield.
    "aegis_amulet": amulet(SILVER).art(4, 7, SILVER, ["44333322", "4      1", "3      1", "3      1", "2      0", " 2    0 ", "  2  0  ", "   10   "])
        .art(5, 8, VIOLET, ["433221", "344211", "332211", "322110", " 2110 ", "  10  "]),
}

GHOST = [(0, 0, 0), (55, 55, 55), (85, 85, 85), (100, 100, 100), (110, 110, 110)]
GHOSTS = {
    "empty_ring": Canvas().art(3, 7, GHOST, [line.replace("4", "2").replace("3", "2").replace("0", "1") for line in BAND]).art(6, 4, GHOST, [" 22 ", "2222", " 22 "]),
    "empty_amulet": Canvas().art(2, 1, GHOST, [line.replace("4", "2").replace("3", "2").replace("0", "1") for line in CHAIN]).art(5, 9, GHOST, [" 2222 ", "222222", "222222", " 2222 ", "  22  "]),
}

# The heart of each ring that can be crafted.
CRAFTED = {"spring_ring": "arcane_grimoires:mana_essence", "haste_ring": "minecraft:clock", "thrift_ring": "minecraft:lapis_block"}


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write_json(path, value):
    path.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8", newline="\n")


for name, canvas in ICONS.items():
    write_png(ASSETS / f"textures/item/{name}.png", canvas.outline().rows)
    write_json(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"arcane_grimoires:item/{name}"}})
for name, canvas in GHOSTS.items():
    write_png(ASSETS / f"textures/item/{name}.png", canvas.rows)
for name, heart in CRAFTED.items():
    write_json(RECIPES / f"{name}.json", {
        "type": "minecraft:crafting_shaped", "category": "equipment", "pattern": [" M ", "GHG", " G "],
        "key": {"M": {"tag": "arcane_grimoires:magic_stones"}, "G": {"item": "minecraft:gold_ingot"}, "H": {"item": heart}},
        "result": {"id": f"arcane_grimoires:{name}", "count": 1}})

if len(sys.argv) > 1:                                # a preview sheet, for whoever edits the icons
    zoom, shown = 14, [canvas.rows for canvas in (*ICONS.values(), *GHOSTS.values())]
    write_png(Path(sys.argv[1]), [[p if p[3] else (139, 139, 139, 255) for art in shown for p in art[y // zoom] for _ in range(zoom)] for y in range(16 * zoom)])
