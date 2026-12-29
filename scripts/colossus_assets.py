"""Builds the colossus of the coliseum: model, texture and glow. Its motion is computed in ColossusPose, so there are no clips.

Lengths are in blocks: x to its right, y up from the sand, z to its back. Usage:
  <blender>/python/bin/python.exe scripts/colossus_assets.py
"""
import json
import math
import random
import struct
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
SIZE = 512
DENSITY = 8          # texture pixels in a block
CLEAR = (0, 0, 0, 0)
RAMPS = {
    "bone": [(92, 72, 54), (150, 126, 94), (204, 183, 142), (233, 217, 178), (250, 241, 214)],
    "old": [(66, 52, 42), (116, 96, 72), (166, 144, 110), (202, 182, 144), (228, 212, 176)],
    "bronze": [(58, 34, 18), (112, 68, 28), (166, 108, 42), (212, 154, 66), (248, 208, 120)],
    "gold": [(110, 66, 18), (178, 118, 32), (226, 172, 56), (250, 212, 100), (255, 240, 176)],
    "cloth": [(44, 8, 16), (82, 14, 24), (124, 22, 30), (164, 36, 38), (204, 66, 56)],
    "leather": [(30, 18, 14), (54, 34, 24), (80, 52, 36), (106, 72, 48), (134, 96, 64)],
    "stone": [(96, 78, 52), (142, 120, 82), (186, 164, 116), (214, 196, 148), (234, 220, 178)],
    "dark": [(8, 6, 10), (12, 9, 14), (18, 13, 20), (26, 18, 26), (34, 24, 32)],
    "glow": [(190, 40, 10), (244, 92, 18), (255, 148, 36), (255, 206, 92), (255, 246, 200)],
}


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


sheet = [[CLEAR] * SIZE for _ in range(SIZE)]
glow = [[CLEAR] * SIZE for _ in range(SIZE)]
rng = random.Random(17)
shelves = []         # y, height, next free x
bottom = 0
cache, turns = {}, {}


def place(w, h):
    global bottom
    for shelf in shelves:
        if shelf[1] >= h and shelf[1] <= h * 1.5 + 2 and shelf[2] + w <= SIZE:
            shelf[2] += w
            return shelf[2] - w, shelf[0]
    assert bottom + h <= SIZE, "texture full"
    shelves.append([bottom, h, w])
    bottom += h
    return 0, bottom - h


def paint(mat, w, h, torn):
    """One face: lit from above, darker at its edges, worn by hand-like noise."""
    x0, y0 = place(w, h)
    ramp = RAMPS[mat]
    tone = [[2.3 - 1.1 * y / max(1, h - 1) + rng.random() * .5 for x in range(w)] for y in range(h)]
    if mat in ("bone", "old", "stone"):
        for _ in range(max(1, w * h // 90)):                       # stains
            cx, cy, r = rng.randrange(w), rng.randrange(h), 1 + rng.random() * 2.4
            shade = rng.choice([-.7, -.5, .7])
            for y in range(h):
                for x in range(w):
                    if math.hypot(x - cx, (y - cy) * .8) < r:
                        tone[y][x] += shade
        for _ in range((w * h) // 110 + (rng.random() < .35)):     # cracks
            x, y = rng.randrange(w), rng.randrange(h)
            for _ in range(rng.randrange(3, 9)):
                if 0 <= x < w and 0 <= y < h:
                    tone[y][x] = .4
                    if x + 1 < w:
                        tone[y][x + 1] += .7
                x, y = x + rng.choice([-1, 0, 1]), y + rng.choice([0, 1, 1])
    elif mat in ("cloth",):
        for x in range(w):
            fold = math.sin(x * .9 + math.sin(x * .37) * 1.4) * 1.3
            for y in range(h):
                tone[y][x] += fold - .2
    elif mat in ("bronze", "gold"):
        for y in range(h):
            for x in range(w):
                tone[y][x] += 1.1 * math.exp(-((x / max(1, w) + y / max(1, h) - .62) / .14) ** 2)
    for y in range(h):
        for x in range(w):
            t = tone[y][x]
            if w > 3 and h > 3 and mat not in ("cloth", "glow", "dark"):
                if y == 0 or x == 0:
                    t += 1.1
                if y == h - 1 or x == w - 1:
                    t -= 1.3
                if mat in ("bronze", "gold") and w > 8 and h > 5 and x in (2, w - 3) and y in (2, h - 3):
                    t = 4
            if mat == "glow":
                t = 4.4 - 3.2 * math.hypot(x - (w - 1) / 2, y - (h - 1) / 2) / max(2, max(w, h) / 1.7) + rng.random() * .4
            color = ramp[max(0, min(4, round(t)))] + (255,)
            if mat == "cloth" and torn:
                edge = torn * (1 + math.sin(x * 1.7) * .4 + math.sin(x * .6 + 2) * .6)
                if y > h - 1 - edge * 2 or rng.random() < .01:
                    color = CLEAR
            sheet[y0 + y][x0 + x] = color
            if mat == "glow":
                glow[y0 + y][x0 + x] = color
    return [x0, y0]


def face(mat, w, h, torn=0):
    pw, ph = max(1, round(w * DENSITY)), max(1, round(h * DENSITY))
    key = (mat, pw, ph, torn)
    have = cache.setdefault(key, [])
    if len(have) < 3:
        have.append(paint(mat, pw, ph, torn))
    turns[key] = turns.get(key, -1) + 1
    return {"uv": have[turns[key] % len(have)], "uv_size": [pw, ph]}


def r(v):
    return round(v, 3)


bones = []


def bone(name, parent=None, pivot=(0, 0, 0)):
    made = {"name": name, "pivot": [r(-pivot[0] * 16), r(pivot[1] * 16), r(pivot[2] * 16)], "cubes": []}
    if parent:
        made["parent"] = parent
    bones.append(made)

    def box(mat, center, size, turn=(0, 0, 0), about=None, torn=0):
        """Turns are in degrees about each axis, as the game applies them."""
        x, y, z = center
        w, h, d = size
        cube = {"origin": [r((-x - w / 2) * 16), r((y - h / 2) * 16), r((z - d / 2) * 16)], "size": [r(w * 16), r(h * 16), r(d * 16)],
                "uv": {side: face(mat, a, b, torn) for side, (a, b) in
                       {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}.items()}}
        if any(turn):
            px, py, pz = about or center
            cube["pivot"] = [r(-px * 16), r(py * 16), r(pz * 16)]
            cube["rotation"] = [-turn[0], -turn[1], turn[2]]
        made["cubes"].append(cube)

    return box


SIDES = (("der", 1), ("izq", -1))
bone("coloso")

# ---------- the broken floor around its waist ----------
box = bone("suelo", "coloso")
for i in range(22):
    a = math.tau * i / 22 + rng.uniform(-.1, .1)
    far = rng.uniform(2.9, 4.3)
    w, h, d = rng.uniform(.8, 1.7), rng.uniform(.5, 1.1), rng.uniform(.7, 1.4)
    box("stone", (math.sin(a) * far, .1 + rng.uniform(0, .25), math.cos(a) * far), (w, h, d), (rng.uniform(-30, 30), rng.uniform(0, 90), rng.uniform(-30, 30)))
box("dark", (0, .06, 0), (6, .1, 6))

# ---------- trunk ----------
box = bone("cuerpo", "coloso")
for i in range(8):
    y = -1 + i * .92
    box("old", (0, y, .55), (1.15, .7, 1.1))
    box("bone", (0, y + .05, 1.35), (.42, .4, .8), (-24, 0, 0))
    if i < 4:
        for _, s in SIDES:
            box("bone", (s * .9, y, .7), (.9, .3, .4), (0, 0, s * 14))
box("bone", (0, -.2, .1), (3.6, 1.1, 1.9))
box("leather", (0, .72, .05), (3.9, .5, 2.2))
box("gold", (0, .74, -1.12), (1.1, .85, .25))
for i in range(-3, 4):
    if i:
        box("leather", (i * .56, .05, -1.12), (.46, 1.1, .16), (rng.uniform(4, 12), 0, 0))
        box("bronze", (i * .56, -.35, -1.24), (.34, .3, .12))
# What is left of its segmented armor.
box("bronze", (-2.05, 2.15, -.1), (.3, .62, 2.6), (0, 0, -8))
box("bronze", (-1.3, 2.1, -1.36), (1.6, .6, .24), (6, 14, 3))
box("bronze", (2.1, 2.7, .25), (.3, .55, 2.0), (0, 0, 10))
box("bronze", (0, 2.5, 1.3), (3.6, .6, .24))
box("bronze", (0, 3.25, 1.4), (4.4, .6, .24))
HALF = [2.15, 2.6, 2.85, 2.9, 2.75, 2.35]
for i, hw in enumerate(HALF):
    y = 3.0 + i * .66
    for _, s in SIDES:
        box("bone", (s * hw * .52, y + .2, 1.1), (hw * .98, .36, .42), (0, s * -12, s * -9))
        box("bone", (s * hw, y, -.1), (.36, .38, 2.3), (7, 0, 0))
for _, s in SIDES:
    box("old", (s * 1.95, 5.6, 1.5), (2.1, 2.5, .3), (0, s * -14, s * 8))
    box("bone", (s * 1.75, 6.85, -.75), (2.9, .42, .48), (0, s * 14, s * 5))
    box("bronze", (s * 2.9, 7.55, .05), (2.5, .42, 3.1), (0, 0, s * -10))
    box("gold", (s * 3.05, 7.42, -1.55), (2.4, .34, .2), (0, 0, s * -10))
    box("bronze", (s * 3.8, 7.15, .05), (1.9, .42, 3.3), (0, 0, s * -30))
    box("bronze", (s * 4.45, 6.55, .05), (1.5, .4, 3.0), (0, 0, s * -54))
    box("gold", (s * 2.5, 7.95, .05), (.8, .5, .8), (0, 45, 0))
for y in (7.0, 7.6):
    box("old", (0, y, .3), (1.05, .5, 1.0))

box = bone("capa", "cuerpo", (0, 7.3, 1.9))
box("cloth", (0, 4.9, 2.05), (5.6, 5.0, .16))
box("cloth", (0, 7.35, 1.7), (5.2, .5, .9), (-12, 0, 0))
box = bone("capa_baja", "capa", (0, 2.5, 2.05))
box("cloth", (0, .7, 2.07), (6.2, 3.7, .14), torn=2)

# The ribs over the heart open like two doors.
for name, s in SIDES:
    box = bone("costillas_" + name, "cuerpo", (s * 2.6, 4.6, -1.2))
    for i, hw in enumerate(HALF):
        y = 2.86 + i * .66
        box("bone", (s * (hw * .5 + .3), y - .04, -1.34), (hw - .5, .36, .38), (0, s * -9, s * 7))
    box("old", (s * .27, 4.55, -1.58), (.5, 3.7, .4))
    box("gold", (s * .3, 6.0, -1.8), (.55, .55, .16))

box = bone("nucleo", "cuerpo", (0, 4.6, -.15))
box("glow", (0, 4.6, -.15), (1.5, 1.5, 1.5), (45, 0, 45))
box("glow", (0, 4.6, -.15), (1.35, 1.35, 1.35), (0, 45, 0))
for i in range(5):
    a = math.tau * i / 5
    box("old", (math.cos(a) * 1.2, 4.6 + math.sin(a) * 1.2, -.15), (.3, .95, .5), (0, 0, math.degrees(a)))

# ---------- head ----------
box = bone("cabeza", "cuerpo", (0, 7.8, .1))
box("bone", (0, 9.5, .1), (3.0, 2.3, 3.2))
box("bone", (0, 8.7, .5), (2.5, 1.1, 2.4))
box("bone", (0, 9.32, -1.6), (2.9, .42, .5))
for _, s in SIDES:
    box("dark", (s * .74, 8.78, -1.5), (.98, .84, .3))
    box("glow", (s * .72, 8.8, -1.68), (.44, .44, .12), (0, 0, 45))
    box("bone", (s * .8, 9.18, -1.72), (1.15, .32, .4), (0, 0, s * 17))
    box("bone", (s * 1.22, 8.25, -1.2), (.62, .5, 1.0), (0, 0, s * -14))
box("bone", (0, 8.85, -1.62), (.36, .8, .3))
box("dark", (0, 8.35, -1.6), (.42, .4, .22))
box("bone", (0, 7.98, -1.15), (1.9, .55, 1.15))
for i in range(6):
    box("bone", ((i - 2.5) * .31, 7.6, -1.6), (.25, .36, .24))
# Helmet.
box("bronze", (0, 10.75, .1), (3.45, 1.0, 3.65))
box("bronze", (0, 11.4, .1), (2.8, .5, 3.0))
box("gold", (0, 10.22, -1.82), (3.6, .36, .3))
box("bronze", (0, 10.08, -2.2), (3.3, .2, .9), (-18, 0, 0))
box("bronze", (0, 9.2, 1.85), (3.3, 2.2, .3))
box("bronze", (0, 8.05, 2.35), (3.9, .24, 1.5), (-20, 0, 0))
for _, s in SIDES:
    box("bronze", (s * 1.66, 9.75, .45), (.28, 1.6, 2.6))
    box("bronze", (s * 1.72, 8.35, -.75), (.22, 1.9, 1.35), (8, 0, s * 4))
    box("gold", (s * 1.83, 8.4, -.75), (.12, .7, .7), (45, 0, 0))
    box("gold", (s * 1.8, 10.2, .1), (.2, .34, 3.4))
box("gold", (0, 11.75, .1), (.5, .36, 3.2))
box = bone("cresta", "cabeza", (0, 11.8, .1))
for i in range(11):
    a = -62 + i * 13.4
    c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
    box("cloth", (0, 10.7 + c * 2.05, .1 + s * 2.35), (.62, 1.55 - abs(i - 4) * .05, .62), (a, 0, 0))
    box("cloth", (0, 10.7 + c * 2.5, .1 + s * 2.85), (.34, 1.1, .5), (a, 0, 0))
box = bone("mandibula", "cabeza", (0, 8.2, .35))
box("bone", (0, 7.12, -.95), (1.9, .46, 1.35))
for _, s in SIDES:
    box("bone", (s * .98, 7.65, .1), (.36, 1.3, .9), (-10, 0, 0))
    box("bone", (s * .98, 7.2, -.5), (.34, .46, 1.3))
for i in range(6):
    box("bone", ((i - 2.5) * .29, 7.45, -1.48), (.23, .32, .22))

# ---------- arms, hanging straight down from the shoulder ----------
SHOULDER, UPPER, FORE = 6.6, 4.2, 4.4
for name, s in SIDES:
    x, elbow, wrist = s * 3.1, SHOULDER - UPPER, SHOULDER - UPPER - FORE
    box = bone("brazo_" + name, "coloso", (x, SHOULDER, 0))
    box("bone", (x, SHOULDER, 0), (1.5, 1.4, 1.5))
    box("bone", (x, SHOULDER - 2.1, 0), (.92, 3.6, .92))
    box("old", (x, SHOULDER - 1.0, 0), (1.16, .9, 1.16))
    box("bronze", (x, SHOULDER - 2.0, 0), (1.34, .5, 1.34))
    box("gold", (x, SHOULDER - 2.0, -.7), (.5, .5, .16), (0, 0, 45))
    box("bone", (x, elbow + .1, 0), (1.35, .95, 1.25))
    box = bone("antebrazo_" + name, "brazo_" + name, (x, elbow, 0))
    for off in (-.36, .36):
        box("bone", (x + off, elbow - 2.0, 0), (.5, 3.9, .62), (0, 0, off * 5))
    box("old", (x, elbow - .5, .1), (1.15, .7, 1.0))
    box("leather", (x, elbow - 2.75, 0), (1.62, 2.1, 1.42))
    box("bronze", (x, elbow - 2.75, -.72), (1.5, 2.2, .22))
    box("bronze", (x + s * .84, elbow - 2.75, 0), (.2, 2.0, 1.2))
    for y in (-1.75, -3.8):
        box("gold", (x, elbow + y, 0), (1.8, .28, 1.62))
    box("gold", (x, elbow - 2.75, -.86), (.6, .6, .12), (0, 0, 45))
    box("bone", (x, wrist + .15, 0), (1.05, .6, .8))
    box = bone("mano_" + name, "antebrazo_" + name, (x, wrist, 0))
    box("bone", (x, wrist - .6, 0), (1.6, 1.2, .62))
    for i in range(4):
        box("old", (x + (i - 1.5) * .42, wrist - .55, -.34), (.24, .95, .16))
        box("bone", (x + (i - 1.5) * .42, wrist - 1.2, 0), (.42, .36, .56))
    for i in range(4):
        fx, ln = x + (i - 1.5) * .42, (.78, .9, .88, .74)[i if s < 0 else 3 - i]
        box = bone(f"dedo{i}_{name}", "mano_" + name, (fx, wrist - 1.25, 0))
        box("bone", (fx, wrist - 1.25 - ln / 2, 0), (.33, ln, .36))
        box = bone(f"punta{i}_{name}", f"dedo{i}_{name}", (fx, wrist - 1.25 - ln, 0))
        box("bone", (fx, wrist - 1.25 - ln, 0), (.38, .3, .4))
        box("bone", (fx, wrist - 1.6 - ln, 0), (.29, .66, .32))
    tx = x - s * .85
    box = bone("pulgar_" + name, "mano_" + name, (tx, wrist - .35, 0))
    box("bone", (tx, wrist - .75, .05), (.4, .85, .42), (0, 0, s * -22))
    box("bone", (tx - s * .24, wrist - 1.35, .05), (.32, .6, .34), (0, 0, s * -8))

for made in bones:
    if not made["cubes"]:
        del made["cubes"]
out = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
    "identifier": "geometry.colossus", "texture_width": SIZE, "texture_height": SIZE, "visible_bounds_width": 26, "visible_bounds_height": 18,
    "visible_bounds_offset": [0, 6, 0]}, "bones": bones}]}
(ASSETS / "geo/colossus.geo.json").write_text(json.dumps(out, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
(ASSETS / "animations/colossus.animation.json").write_text('{"format_version":"1.8.0","animations":{}}\n', encoding="utf-8", newline="\n")
write_png(ASSETS / "textures/entity/colossus.png", sheet)
write_png(ASSETS / "textures/entity/colossus_glowmask.png", glow)
print("cubes", sum(len(b.get("cubes", [])) for b in bones), "texture used", bottom, "of", SIZE)
