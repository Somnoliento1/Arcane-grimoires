"""Builds the pocket turret (model, texture, clips), the grapple's hook and the icons of the gnome's artifacts.

Usage:
  <blender>/python/bin/python.exe scripts/workshop_assets.py
"""
import json
import math
import random
import struct
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
CLEAR = (0, 0, 0, 0)
RAMPS = {
    "brass": [(92, 56, 20), (150, 98, 34), (204, 146, 54), (240, 192, 92), (255, 232, 158)],
    "steel": [(34, 38, 50), (62, 68, 84), (98, 106, 126), (142, 152, 172), (200, 210, 224)],
    "copper": [(92, 36, 22), (146, 62, 38), (196, 96, 60), (228, 136, 94), (250, 184, 144)],
    "wood": [(46, 28, 18), (72, 45, 28), (100, 66, 40), (128, 88, 54), (158, 116, 76)],
    "teal": [(10, 46, 56), (18, 78, 90), (32, 118, 128), (72, 170, 172), (150, 226, 216)],
    "glow": [(20, 60, 150), (40, 112, 220), (84, 180, 255), (160, 224, 255), (236, 252, 255)],
}


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write_json(path, value, **how):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, **how) + "\n", encoding="utf-8", newline="\n")


# ---------- turret texture: every face gets its own patch, two pixels for each unit of the model ----------
SIZE = 128
sheet = [[CLEAR] * SIZE for _ in range(SIZE)]
rng = random.Random(11)
shelf = [0, 0, 0]


def patch(ramp, w, h, style="plate"):
    pw, ph = max(2, math.ceil(w * 2)), max(2, math.ceil(h * 2))
    if shelf[0] + pw > SIZE:
        shelf[:] = [0, shelf[1] + shelf[2], 0]
    x0, y0 = shelf[0], shelf[1]
    shelf[0] += pw
    shelf[2] = max(shelf[2], ph)
    assert y0 + ph <= SIZE, "texture full"
    tones = RAMPS[ramp]
    for y in range(ph):
        for x in range(pw):
            tone = 2
            if style == "wood":
                tone = 1 + ((x * 3 + rng.randrange(3)) // 3 + y // 5) % 3
            elif rng.random() < .16:
                tone = rng.choice([1, 3])
            if style == "bore":
                far = math.hypot(x - (pw - 1) / 2, y - (ph - 1) / 2) / (pw / 2)
                sheet[y0 + y][x0 + x] = (RAMPS["steel"][0] if far < .62 else tones[3 if y < ph / 2 else 1]) + (255,)
                continue
            if pw > 3 and ph > 3:
                if y == ph - 1 or x == pw - 1:
                    tone = 0
                elif y == 0 or x == 0:
                    tone = 4 if y == 0 else 3
                elif style == "plate" and pw > 7 and ph > 7 and x in (2, pw - 3) and y in (2, ph - 3):
                    tone = 4 if y == 2 else 0
            elif y == 0:
                tone = 3
            sheet[y0 + y][x0 + x] = tones[tone] + (255,)
    return [x0 / 2, y0 / 2], [w, h]


def cube(ramp, origin, size, style="plate", front=None, **more):
    w, h, d = size
    faces = {}
    for side, (a, b) in {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}.items():
        uv, uv_size = patch(ramp, a, b, front if front and side == "north" else style)
        faces[side] = {"uv": uv, "uv_size": uv_size}
    return {"origin": origin, "size": size, "uv": faces, **more}


def wheel(ramp, center, radius, thick, teeth):
    """A gear that turns around the X axis."""
    x, y, z = center
    r = radius
    out = [cube(ramp, [x, y - r * .72, z - r * .72], [thick, r * 1.44, r * 1.44], pivot=center, rotation=[a, 0, 0]) for a in (0, 45)]
    for i in range(teeth):
        out.append(cube(ramp, [x + .1, y + r * .8, z - .5], [thick - .2, r * .42, 1], pivot=center, rotation=[360 * i / teeth + 22.5, 0, 0]))
    return out


legs = []
for turn in (45, 135, 225, 315):
    legs.append(cube("steel", [-.8, .6, -7.6], [1.6, 1.6, 6.4], pivot=[0, 1, 0], rotation=[0, turn, 0]))
    legs.append(cube("copper", [-1.3, 0, -8.4], [2.6, 1.2, 2.4], pivot=[0, 1, 0], rotation=[0, turn, 0]))
bones = [
    {"name": "root", "pivot": [0, 0, 0]},
    {"name": "base", "parent": "root", "pivot": [0, 1, 0], "cubes": legs + [
        cube("steel", [-3, 1, -3], [6, 2, 6]), cube("brass", [-1.6, 3, -1.6], [3.2, 6, 3.2]), cube("copper", [-2.4, 7.6, -2.4], [4.8, 1.2, 4.8])]},
    {"name": "head", "parent": "root", "pivot": [0, 13.4, 0], "cubes": [
        cube("brass", [-3.5, 9.4, -3.6], [7, 7, 8]), cube("teal", [-3.9, 11, -2.4], [7.8, 3.6, 4.4]),
        cube("copper", [-2.6, 16.4, -2], [5.2, 2.6, 5], style="wood"), cube("wood", [-3, 19, -2.4], [6, 1, 5.8], style="wood"),
        cube("glow", [-2.6, 14.4, -3.8], [1.4, 1.4, .4]), cube("glow", [1.2, 14.4, -3.8], [1.4, 1.4, .4])]},
    {"name": "barrel", "parent": "head", "pivot": [0, 13, -3.6], "cubes": [
        cube("steel", [-1.3, 11.4, -10.6], [2.6, 2.6, 7.2], front="bore"), cube("brass", [-1.8, 10.9, -11.6], [3.6, 3.6, 1.8], front="bore"),
        cube("copper", [-1.7, 11, -6], [3.4, 3.4, 1.2])]},
    {"name": "key", "parent": "head", "pivot": [0, 13, 4.4], "cubes": [
        cube("steel", [-.5, 12.5, 4.4], [1, 1, 2.6]), cube("brass", [-3, 11.8, 6.4], [2.4, 2.4, .8]), cube("brass", [.6, 11.8, 6.4], [2.4, 2.4, .8]),
        cube("brass", [-1, 12.5, 6.4], [2, 1, .8])]},
    {"name": "gear", "parent": "head", "pivot": [4, 12.8, -.2], "cubes": wheel("copper", [3.9, 12.8, -.2], 2.4, .8, 8)},
]
write_json(ASSETS / "geo/pocket_turret.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [{
    "description": {"identifier": "geometry.pocket_turret", "texture_width": SIZE // 2, "texture_height": SIZE // 2,
                    "visible_bounds_width": 3, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1, 0]},
    "bones": bones}]}, separators=(",", ":"))
write_png(ASSETS / "textures/entity/pocket_turret.png", sheet)

keys = lambda **at: {k[1:].replace("_", "."): {"vector": v} for k, v in at.items()}
write_json(ASSETS / "animations/pocket_turret.animation.json", {"format_version": "1.8.0", "animations": {
    "animation.pocket_turret.idle": {"loop": True, "animation_length": 4, "bones": {
        "key": {"rotation": keys(t0=[0, 0, 0], t4=[0, 0, -360])}, "gear": {"rotation": keys(t0=[0, 0, 0], t4=[360, 0, 0])}}},
    "animation.pocket_turret.deploy": {"animation_length": .7, "bones": {
        "root": {"scale": keys(t0=[.2, .2, .2], t0_25=[1.12, .8, 1.12], t0_45=[.96, 1.08, .96], t0_7=[1, 1, 1])},
        "barrel": {"position": keys(t0=[0, 0, 7], t0_3=[0, 0, 7], t0_55=[0, 0, -.8], t0_7=[0, 0, 0])},
        "key": {"rotation": keys(t0=[0, 0, 0], t0_7=[0, 0, -360])}, "gear": {"rotation": keys(t0=[0, 0, 0], t0_7=[360, 0, 0])}}},
    "animation.pocket_turret.shoot": {"animation_length": .35, "bones": {
        "barrel": {"position": keys(t0=[0, 0, 0], t0_05=[0, 0, 2.6], t0_35=[0, 0, 0])},
        "gear": {"rotation": keys(t0=[0, 0, 0], t0_35=[90, 0, 0])}}},
}}, separators=(",", ":"))


# ---------- icons, drawn by hand: a letter picks the ramp and a digit follows for the tone ----------
LETTERS = {"b": "brass", "s": "steel", "c": "copper", "w": "wood", "t": "teal", "g": "glow"}


class Canvas:
    def __init__(self, size=16):
        self.rows = [[CLEAR] * size for _ in range(size)]

    def dot(self, x, y, ramp, tone):
        if 0 <= x < len(self.rows) and 0 <= y < len(self.rows):
            self.rows[y][x] = RAMPS[ramp][max(0, min(4, tone))] + (255,)

    def art(self, x0, y0, ramp, lines):
        for y, line in enumerate(lines):
            for x, tone in enumerate(line):
                if tone != " ":
                    self.dot(x0 + x, y0 + y, ramp, int(tone))

    def gear(self, cx, cy, r, ramp, teeth, hole=0):
        for y in range(len(self.rows)):
            for x in range(len(self.rows)):
                dx, dy = x - cx, y - cy
                far = math.hypot(dx, dy)
                reach = r + (.95 if math.cos(teeth * math.atan2(dy, dx)) > .1 else 0)
                if hole <= far <= reach:
                    light = -(dx + dy) / (r * 1.41)
                    self.dot(x, y, ramp, 0 if far > reach - .55 and light < -.2 else round(2 + light * 1.7))

    def outline(self):
        old = [row[:] for row in self.rows]
        for y in range(len(old)):
            for x in range(len(old)):
                if old[y][x][3] == 0 and any(0 <= x + a < len(old) and 0 <= y + b < len(old) and old[y + b][x + a][3] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    self.rows[y][x] = (26, 20, 26, 255)
        return self


def icon(name, canvas):
    write_png(ASSETS / f"textures/item/{name}.png", canvas.rows)


grenade = Canvas()
grenade.gear(7, 9, 4.6, "brass", 8)
grenade.gear(7, 9, 2.4, "copper", 0)
grenade.art(6, 8, "glow", ["34", "23"])
grenade.art(8, 2, "steel", ["343", "121"])
grenade.art(11, 1, "wood", [" 3", "2 "])
grenade.dot(13, 0, "brass", 4)
icon("gear_grenade", grenade.outline())

grapple = Canvas()
for i in range(8):                                   # the barrel, from the stock up to the muzzle
    x, y = 4 + i, 11 - i
    for off, tone in ((-1, 4), (0, 3), (1, 1)):
        grapple.dot(x + (off > 0), y + off + (off > 0) * 0, "brass" if i in (1, 5) else "steel", tone)
grapple.art(1, 11, "wood", [" 32", "321", "21 "])
grapple.art(6, 11, "wood", ["2", "21", " 1"])
grapple.gear(8, 9, 1.6, "copper", 6)
grapple.art(10, 1, "copper", ["344  ", "3 43 ", "  323", "   23", "   2 "])
grapple.dot(13, 5, "copper", 3)
icon("steam_grapple", grapple.outline())

turret = Canvas()
turret.art(4, 1, "wood", ["33332", "22221"])
turret.art(3, 3, "brass", ["4433332", "4333321", "3333221", "3222110"])
turret.art(4, 4, "teal", ["343", "232"])
turret.art(10, 4, "steel", ["4434", "2212"])
turret.dot(14, 4, "brass", 4)
turret.dot(14, 5, "brass", 1)
turret.dot(8, 4, "glow", 3)
turret.art(1, 4, "brass", ["42", "31"])
turret.art(5, 7, "copper", ["321", "210"])
turret.art(6, 9, "steel", ["3", "2"])
turret.art(2, 10, "steel", ["    3    ", "  43 32  ", " 32   21 ", "32     21"])
turret.art(6, 10, "steel", ["3", "2", "2"])
icon("pocket_turret", turret.outline())

condenser = Canvas()
condenser.art(4, 1, "brass", [" 33332 ", "4333321", "3222110"])
for y in range(4, 11):
    for x in range(4, 11):
        far = abs(x - 6)
        condenser.dot(x, y, "glow", 4 if x == 5 and y < 9 else 3 - far // 2 + (y in (5, 8)))
    condenser.dot(3, y, "brass", 3)
    condenser.dot(11, y, "brass", 1)
condenser.art(4, 11, "brass", ["4333321", "3222110", " 21110 "])
for y in (5, 9):                                     # copper coils around the glass
    for x in range(3, 12):
        condenser.dot(x, y, "copper", 4 - (x - 2) // 3)
condenser.art(6, 0, "copper", ["432"])
icon("mana_condenser", condenser.outline())

# The flying hook, seen from the side: three claws that fold back from the tip.
hook = Canvas()
hook.art(5, 0, "steel", ["  34  ", " 3432 ", " 3432 ", " 3321 "])
hook.art(1, 2, "copper", ["     3    3   ", "   343    343 ", "  343      343", " 343        34", " 33          3", " 3           3", "4             "])
hook.rows = [row[:] for row in hook.rows]
for y in range(4, 16):
    for x, tone in ((6, 3), (7, 4), (8, 2), (9, 1)):
        hook.dot(x, y, "brass" if y in (5, 6, 14, 15) else "steel", tone)
for y in range(2, 9):                                # mirror the left claws on the right
    for x in range(1, 6):
        hook.rows[y][15 - x] = hook.rows[y][x]
write_png(ASSETS / "textures/entity/grapple_hook.png", hook.rows)

for name in ("gear_grenade", "steam_grapple", "pocket_turret", "mana_condenser"):
    parent = "minecraft:item/handheld" if name == "steam_grapple" else "minecraft:item/generated"
    write_json(ASSETS / f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": f"arcane_grimoires:item/{name}"}}, indent=2)

if __name__ == "__main__":
    import sys
    if len(sys.argv) > 1:                            # a preview sheet, for whoever edits the icons
        shown = [read.rows for read in (grenade, grapple, turret, condenser, hook)]
        zoom = 16
        rows = [[(p if p[3] else (139, 139, 139, 255)) for art in shown for p in art[y // zoom] for _ in range(zoom)] for y in range(16 * zoom)]
        write_png(Path(sys.argv[1]), rows)
    print("ok")
