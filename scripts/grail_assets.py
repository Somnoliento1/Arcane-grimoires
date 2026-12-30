#!/usr/bin/env python3
"""Draws the Holy Grail: a golden chalice with blue enamel. Only needs the standard library."""
import json
import math
import random
import struct
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
MID = 8
GOLD = [(112, 66, 16), (168, 108, 26), (214, 156, 46), (243, 200, 84), (255, 235, 158)]
BLUE = [(18, 34, 104), (32, 66, 168), (74, 124, 226), (170, 208, 255)]
LIGHT = [(255, 214, 104), (255, 236, 164), (255, 250, 222)]


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel + (255,)) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, separators=(",", ":")), encoding="utf-8", newline="\n")


def gold():
    """Polished metal: a bright streak off the middle, and a darker edge below."""
    rng = random.Random(3)
    return [[GOLD[max(0, min(4, round(2.1 + 1.5 * math.cos((x - 5) / 16 * math.tau) - (y > 13) + rng.uniform(-.45, .45))))] for x in range(16)] for y in range(16)]


def enamel():
    """A band of blue drops framed in gold."""
    rows = []
    for y in range(16):
        row = []
        for x in range(16):
            dx, dy = abs(x % 8 - 3.5), abs(y - 7.5)
            inside = dx / 3.4 + dy / 6.4
            row.append(GOLD[3 if (x + y) % 3 else 4] if inside > 1 else GOLD[1] if inside > .78 else BLUE[3] if x % 8 == 2 and y in (4, 5) else BLUE[2 if y < 6 else 1 if y < 11 else 0])
        rows.append(row)
    return rows


def light(palette):
    rng = random.Random(5)
    return [[palette[max(0, min(2, round(2.4 - math.hypot(x - 7.5, y - 7.5) / 4.2 + rng.uniform(-.4, .4))))] for x in range(16)] for y in range(16)]


def box(x0, y0, z0, x1, y1, z1, texture, turn=0, only=None, bright=False):
    def uv(side):
        w = x1 - x0 if side in ("north", "south", "up", "down") else z1 - z0
        h = z1 - z0 if side in ("up", "down") else y1 - y0
        return [8 - min(16, w) / 2, 8 - min(16, h) / 2, 8 + min(16, w) / 2, 8 + min(16, h) / 2]
    element = {"from": [x0, y0, z0], "to": [x1, y1, z1],
               "faces": {side: {"uv": [round(v, 3) for v in uv(side)], "texture": "#" + texture} for side in only or ("north", "south", "east", "west", "up", "down")}}
    if turn:
        element["rotation"] = {"origin": [MID, MID, MID], "axis": "y", "angle": turn}
    if bright:
        element["shade"] = False
    return element


def disc(r, y0, y1, texture, only=None, bright=False):
    """A regular octagon: four crossed boxes. A hair of height apart, so that their tops do not flicker."""
    half = r * math.tan(math.pi / 8)
    out = []
    for i, (a, b, turn) in enumerate(((r, half, 0), (half, r, 0), (r, half, 45), (half, r, 45))):
        out.append(box(round(MID - a, 3), y0, round(MID - b, 3), round(MID + a, 3), round(y1 - i * .006, 3), round(MID + b, 3), texture, turn, only, bright))
    return out


def ring(r, thick, y0, y1, texture):
    """The same octagon, hollow."""
    half = r * math.tan(math.pi / 8)
    out = []
    for i, turn in enumerate((0, 45)):
        top = round(y1 - i * .006, 3)
        for sign in (-1, 1):
            near, far = sorted((MID + sign * r, MID + sign * (r - thick)))
            out.append(box(round(MID - half, 3), y0, round(near, 3), round(MID + half, 3), top, round(far, 3), texture, turn))
            out.append(box(round(near, 3), y0, round(MID - half, 3), round(far, 3), round(top - .003, 3), round(MID + half, 3), texture, turn))
    return out


def grail(full):
    # Foot, stem and knot. All of it fits in one block, because the cup could not be touched above it.
    parts = disc(4.4, 0, 1, "gold") + disc(3.1, 1, 1.9, "gold") + disc(1.2, 1.9, 7, "gold") + disc(2.1, 3.6, 5.3, "enamel")
    # The bowl opens as it goes up.
    parts += disc(2.6, 7, 8, "gold") + disc(4.1, 8, 9.3, "gold")
    parts += ring(5.2, 1, 9.3, 13.5, "enamel") + ring(5.7, 1.2, 13.5, 15, "gold")
    parts += disc(4.5, 9.3, 14.1 if full else 10.1, "light", ("up",), full)
    for turn in (0, 45):
        for sign in (-1, 1):
            x = MID + sign * 5.35
            parts.append(box(round(x - .55, 3), 10.3, 7.2, round(x + .55, 3), 12.3, 8.8, "gem", turn))
    return {"parent": "minecraft:block/block", "textures": {
        "particle": "minecraft:block/gold_block", "gold": "arcane_grimoires:block/grail_gold", "enamel": "arcane_grimoires:block/grail_enamel", "gem": "minecraft:block/lapis_block",
        "light": "arcane_grimoires:block/grail_light" if full else "arcane_grimoires:block/grail_gold"}, "elements": parts,
        "display": {"gui": {"rotation": [18, 225, 0], "scale": [.82, .82, .82]}, "ground": {"translation": [0, 3, 0], "scale": [.4, .4, .4]},
                    "fixed": {"scale": [.8, .8, .8]}, "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [.45, .45, .45]},
                    "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [.5, .5, .5]}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [.5, .5, .5]}}}


write_png(ASSETS / "textures/block/grail_gold.png", gold())
write_png(ASSETS / "textures/block/grail_enamel.png", enamel())
write_png(ASSETS / "textures/block/grail_light.png", light(LIGHT))
write_json(ASSETS / "models/block/holy_grail.json", grail(True))
write_json(ASSETS / "models/block/holy_grail_empty.json", grail(False))
write_json(ASSETS / "models/item/holy_grail.json", {"parent": "arcane_grimoires:block/holy_grail"})
turns = {"south": 0, "west": 90, "north": 180, "east": 270}
write_json(ASSETS / "blockstates/holy_grail.json", {"variants": {
    f"facing={side},lit={lit}": {"model": "arcane_grimoires:block/holy_grail" + ("" if lit == "true" else "_empty")} | ({"y": y} if y else {})
    for side, y in turns.items() for lit in ("true", "false")}})
