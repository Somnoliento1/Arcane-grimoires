"""Builds the plants of the corrupted scribe: the briar that bursts out of the ground and the thorn that she throws.

Their clips come from blender/briar.py, which reads the shape of every cane from here. Usage:
  python scripts/briar_assets.py
"""
import json
import pathlib

import numpy as np
from PIL import Image

ASSETS = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
# cane: degrees around the middle, pixels from it, length of each link, thickness of the first one, whether it ends in a bud
CANES = [(8, 5, 7.6, 5, True), (68, 9, 6.4, 4, False), (127, 4, 7.8, 5, False), (186, 8, 6.6, 4, True), (247, 5, 7.4, 5, False), (305, 9, 6.8, 4, False)]
LINKS = 7
ROOTS = [(38, 1), (98, -1), (158, 1), (217, -1), (276, 1), (335, -1)]
PETALS = 5
# Where each thing is in the sheet.
BARK, OLD, THORN, LEAF, DRY, PETAL, CORE, BUD = (0, 0), (16, 0), (32, 0), (40, 0), (48, 0), (32, 8), (40, 8), (48, 8)


def cube(origin, size, uv, pivot=None, turn=None, tall=None):
    """A box whose six faces show the same corner of the sheet, as tall as each one is."""
    w, h, d = size
    clip = lambda v: max(1, min(16, round(v)))
    face = lambda a, b: {"uv": list(uv), "uv_size": [clip(a), clip(tall or b)]}
    made = {"origin": [round(v, 3) for v in origin], "size": [round(v, 3) for v in size],
            "uv": {"north": face(w, h), "south": face(w, h), "east": face(d, h), "west": face(d, h), "up": face(w, d), "down": face(w, d)}}
    if turn:
        made |= {"pivot": [round(v, 3) for v in pivot], "rotation": [round(v, 2) for v in turn]}
    return made


def plane(origin, size, uv, pivot, turn, texels=(8, 8)):
    """A leaf: a sheet with no thickness, seen from both sides."""
    w, h = size
    face = {"uv": list(uv), "uv_size": list(texels)}
    return {"origin": [round(v, 3) for v in origin], "size": [w, h, 0], "pivot": [round(v, 3) for v in pivot], "rotation": list(turn), "uv": {"north": face, "south": face}}


def briar():
    bones = [{"name": "root", "pivot": [0, 0, 0]}]
    for i, (angle, away, tall, thick, bud) in enumerate(CANES):
        bones.append({"name": f"c{i}", "parent": "root", "pivot": [0, 0, 0], "rotation": [0, angle, 0]})
        z, before = -away, f"c{i}"
        for k in range(LINKS):
            wide, y = max(1.2, thick * (1 - k / LINKS) ** .75), k * tall
            skin = BARK if (i + k) % 3 else OLD
            parts = [cube((-wide / 2, y - .6, z - wide / 2), (wide, tall + 1.2, wide), (skin[0] + (i * 3 + k) % 6, skin[1] + k % 4), tall=tall)]
            if k < LINKS - 1:
                for n in range(2 if k else 1):           # Thorns go round the cane as it grows, and look back to the floor.
                    turn, high = (k * 137 + n * 180 + i * 50) % 360, y + tall * (.35 + .4 * n)
                    long = 3.6 - k * .3
                    parts.append(cube((-.6, high - .6, z - wide / 2 - long * .55), (1.2, 1.2, long * .55 + .3), (THORN[0], THORN[1] + 4), (0, high, z), (0, turn, 0)))
                    parts.append(cube((-.35, high - .35 - .3, z - wide / 2 - long), (.7, .7, long * .5), THORN, (0, high, z), (-7, turn, 0)))
            else:
                parts.append(cube((-.4, y + tall * .8, z - .4), (.8, tall * .7, .8), THORN))
            bones.append({"name": f"c{i}_{k}", "parent": before, "pivot": [0, round(y, 3), z], "cubes": parts})
            before = f"c{i}_{k}"
            if k in (2, 3, 4, 5) and (i + k) % 2 == 0 or k == 1 and i % 2:
                high, size = y + tall * .7, 6.5 - k * .4
                bones.append({"name": f"h{i}_{k}", "parent": before, "pivot": [0, round(high, 3), z], "cubes": [
                    plane((-size / 2, high, z), (size, size), LEAF if (i + k) % 4 else DRY, (0, high, z), (0, 0, side * 62)) for side in (-1, 1)]})
        if bud:
            high = LINKS * tall
            bones.append({"name": f"b{i}", "parent": before, "pivot": [0, round(high, 3), z], "cubes": [
                cube((-2, high - 1, z - 2), (4, 4, 4), BUD), cube((-1.3, high + 2.6, z - 1.3), (2.6, 2, 2.6), (PETAL[0] + 2, PETAL[1]))]})
    for i, (angle, hand) in enumerate(ROOTS):            # Roots that crawl over the floor as far as the thorns reach.
        bones.append({"name": f"r{i}", "parent": "root", "pivot": [0, 0, 0], "rotation": [0, angle, 0]})
        before, z = f"r{i}", -2
        for k in range(4):
            wide, long = 3.4 - k * .75, 7.8
            parts = [cube((-wide / 2, -.9 - .1 * k, z - long - .4), (wide, 2.4 - k * .35, long + .8), (OLD[0] + k * 2, OLD[1] + i % 4), tall=7)]
            parts.append(cube((-.5, .6, z - long * .6), (1, 3 - k * .4, 1), (THORN[0], THORN[1]), (0, .6, z - long * .6), (18, 0, hand * 24 * (-1) ** k)))
            bones.append({"name": f"r{i}_{k}", "parent": before, "pivot": [0, 0, z], "rotation": [0, hand * (24 if k % 2 else -30), 0], "cubes": parts})
            before, z = f"r{i}_{k}", z - long
    # The rose in the middle, which opens when the canes are out.
    bones.append({"name": "rosa", "parent": "root", "pivot": [0, 0, 0], "cubes": [cube((-1.2, -1, -1.2), (2.4, 9, 2.4), BARK, tall=9), cube((-2.6, 7, -2.6), (5.2, 2, 5.2), BUD)]})
    bones.append({"name": "centro", "parent": "rosa", "pivot": [0, 9, 0], "cubes": [cube((-2.1, 9, -2.1), (4.2, 3.6, 4.2), CORE)]})
    for ring, (size, low) in enumerate(((10, 8.8), (7.5, 9.2))):
        for i in range(PETALS):
            bones.append({"name": f"v{ring}_{i}", "parent": "rosa", "pivot": [0, low, 0], "rotation": [0, round(360 * (i + ring * .5) / PETALS, 2), 0]})
            bones.append({"name": f"p{ring}_{i}", "parent": f"v{ring}_{i}", "pivot": [0, low, -1.5], "cubes": [
                {"origin": [-size / 2, low, -1.5], "size": [size, size, 0], "uv": {side: {"uv": list(PETAL), "uv_size": [8, 8]} for side in ("north", "south")}}]})
    return geometry("briar", bones, 6)


def thorn():
    """It points upwards, and its middle is at the origin."""
    bones = [{"name": "root", "pivot": [0, 0, 0]}, {"name": "espina", "parent": "root", "pivot": [0, 0, 0], "cubes": [
        cube((-1.1, -8, -1.1), (2.2, 5, 2.2), BARK, tall=5), cube((-1.7, -4, -1.7), (3.4, 5, 3.4), OLD, tall=5), cube((-1.2, .5, -1.2), (2.4, 4, 2.4), (THORN[0], THORN[1] + 4), tall=4),
        cube((-.75, 4, -.75), (1.5, 3.6, 1.5), THORN, tall=4), cube((-.35, 7.2, -.35), (.7, 2.6, .7), THORN, tall=2)]}]
    for i in range(4):
        y, turn = (-1, 90 * i) if i % 2 else (-3, 90 * i)
        bones[1]["cubes"] += [cube((-.5, y, -4.2), (1, 1, 3), (THORN[0], THORN[1] + 4), (0, y, 0), (-28, turn, 0))]
    for i in range(3):
        bones.append({"name": f"hoja{i}", "parent": "espina", "pivot": [0, -6.5, 0], "rotation": [0, 120 * i, 0], "cubes": [
            {"origin": [-2.5, -6.5, -1], "size": [5, 6, 0], "pivot": [0, -6.5, -1], "rotation": [150, 0, 0], "uv": {side: {"uv": list(LEAF), "uv_size": [8, 8]} for side in ("north", "south")}}]})
    return geometry("briar_thorn", bones, 2)


def geometry(name, bones, bounds):
    return {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": "geometry." + name, "texture_width": 64, "texture_height": 32,
            "visible_bounds_width": bounds, "visible_bounds_height": bounds, "visible_bounds_offset": [0, 1, 0]}, "bones": bones}]}


LEAF_SHAPE = ["...##...", "..####..", ".######.", ".#######", "#######.", ".######.", "..###...", "...#...."]
PETAL_SHAPE = [".##..##.", "########", "########", "########", ".######.", ".######.", "..####..", "...##..."]


def sheet():
    rng = np.random.default_rng(4)
    color, glow = np.zeros((32, 64, 4)), np.zeros((32, 64, 4))
    hexa = lambda h: np.array([h >> 16 & 255, h >> 8 & 255, h & 255]) / 255

    def put(x, y, tone, light=0.):
        color[y, x] = (*np.clip(tone, 0, 1), 1)
        if light:
            glow[y, x] = (*np.clip(tone * light, 0, 1), 1)

    bark = [hexa(h) for h in (0x21160F, 0x33221A, 0x473024, 0x5B4030)]
    moss = [hexa(h) for h in (0x2C4A1C, 0x446B25)]
    for (left, top), green in ((BARK, .10), (OLD, .34)):
        grain = rng.integers(0, 4, 16)
        for x in range(16):
            for y in range(16):
                grain[x] = np.clip(grain[x] + rng.integers(-1, 2) * (rng.random() < .35), 0, 3)
                tone = bark[grain[x]]
                if rng.random() < green * (1.4 if y % 7 < 3 else .6):
                    tone = moss[rng.integers(2)]
                put(left + x, top + y, tone * (.94 + .12 * rng.random()))
        for x, y in ((3, 2), (11, 10), (7, 13)):      # Sap in the cracks.
            put(left + x, top + y, hexa(0x7FB83C), .45)
    ivory = [hexa(h) for h in (0xF6EBC4, 0xE8D6A0, 0xC9A76C, 0x8E6A42)]
    for y in range(8):
        for x in range(8):
            put(THORN[0] + x, THORN[1] + y, ivory[min(3, y // 2)] * (.95 + .08 * rng.random()))
    for (left, top), tones in ((LEAF, (0x2F5A1B, 0x4C8A26, 0x7CC23A)), (DRY, (0x3C2148, 0x5C2F72, 0x9A54C4))):
        for y, row in enumerate(LEAF_SHAPE):
            for x, mark in enumerate(row):
                if mark == "#":
                    vein = x in (3, 4) and y > 0 or (x + y) % 4 == 0
                    put(left + x, top + y, hexa(tones[2 if x in (3, 4) else 1 if vein or rng.random() < .5 else 0]), .5 if left == DRY[0] and x in (3, 4) else 0)
    for y, row in enumerate(PETAL_SHAPE):
        for x, mark in enumerate(row):
            if mark == "#":
                put(PETAL[0] + x, PETAL[1] + y, hexa(0xF58AC4 if y < 2 else 0xC93C8C if y < 5 else 0x7A1F66) * (.93 + .12 * rng.random()), .55 if y < 2 else 0)
    for y in range(8):
        for x in range(8):
            put(CORE[0] + x, CORE[1] + y, hexa(0xFFE38A if (x + y) % 2 else 0xFFB84E), 1)
            put(BUD[0] + x, BUD[1] + y, hexa((0x2F5A1B, 0x4C8A26)[(x // 2 + y) % 2]) * (.95 + .1 * rng.random()))
    return [Image.fromarray((a * 255).round().astype(np.uint8), "RGBA") for a in (color, glow)]


def main():
    for name, made in (("briar", briar()), ("briar_thorn", thorn())):
        (ASSETS / f"geo/{name}.geo.json").write_text(json.dumps(made, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
    color, glow = sheet()
    color.save(ASSETS / "textures/entity/briar.png", optimize=True)
    glow.save(ASSETS / "textures/entity/briar_glowmask.png", optimize=True)


if __name__ == "__main__":
    main()
