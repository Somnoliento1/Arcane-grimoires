"""Builds the grimoire mimic: its model, its clips and one texture for each of the twelve grimoires.

It passes for a real grimoire: violet leather, gold, and in the middle of the cover the color of the gem that
the one it copies would have awake. It has no ring of gems, which is what gives it away. The book uses the
upper half of the sheet, whose outline is scripts/mimic_sheet.png, and the teeth, tongue, eyes and legs the
lower one. Usage:
  python scripts/mimic_assets.py
"""
import json
import math
import random
import re
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/arcane_grimoires"
RING = ROOT / "src/main/java/com/arcanegrimoires/client/vfx/GemRing.java"
LEATHER, METAL, PAPER = 0x482A8E, 0xE4A034, 0xF0E2CE
BOOKS = ("ash_flame", "cutting_gale", "primordial_stone", "abyssal_tides", "crimson_lightning", "thornwood",
         "eternal_winter", "phantom_steel", "shadow_eclipse", "stellar_void", "eternal_clock", "sovereign_gravity")
SIZE, EXTRAS = 128, 64
CLEAR = (0, 0, 0, 0)


def read_png(path):
    """Reads the 8-bit RGB and RGBA sheets of the grimoires."""
    data = path.read_bytes()
    pos, idat = 8, b""
    while pos < len(data):
        size, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + size]
        pos += size + 12
        if kind == b"IHDR":
            width, height, depth, color, _, _, lace = struct.unpack(">IIBBBBB", body)
        elif kind == b"IDAT":
            idat += body
    assert depth == 8 and lace == 0 and color in (2, 6), f"{path.name}: unsupported PNG"
    step = 3 if color == 2 else 4
    raw, stride = zlib.decompress(idat), width * step
    rows, last = [], bytearray(stride)
    for y in range(height):
        mode, line = raw[y * (stride + 1)], bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a = line[i - step] if i >= step else 0
            b, c = last[i], last[i - step] if i >= step else 0
            p = a + b - c
            pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
            line[i] = (line[i] + (0, a, b, (a + b) // 2, a if pa <= pb and pa <= pc else b if pb <= pc else c)[mode]) & 255
        last = line
        rows.append([tuple(line[x:x + step]) + ((255,) if step == 3 else ()) for x in range(0, stride, step)])
    return rows


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")


# ---------- the extras: every face takes a patch of the empty half, one pixel for each unit ----------
shelf = [0, EXTRAS, 0]
patches = []


def patch(style, w, h):
    pw, ph = max(1, math.ceil(w)), max(1, math.ceil(h))
    if shelf[0] + pw > SIZE:
        shelf[:] = [0, shelf[1] + shelf[2], 0]
    x0, y0 = shelf[0], shelf[1]
    shelf[0] += pw
    shelf[2] = max(shelf[2], ph)
    assert y0 + ph <= SIZE, "texture full"
    patches.append((style, x0, y0, pw, ph))
    return [x0, y0]


def cube(style, origin, size, faces=None, **more):
    w, h, d = size
    uv = {}
    for side, (a, b) in {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}.items():
        uv[side] = {"uv": patch((faces or {}).get(side, style), a, b), "uv_size": [a, b]}
    return {"origin": origin, "size": size, "uv": uv, **more}


def book(u, v, x, y, z, w, h, d):
    """A box of the upright book, given in its own coordinates, moved to the middle of the lying book."""
    return {"origin": [round(-(x + w), 3), round(-(y + h) - 8 + MIDDLE, 3), z], "size": [w, h, d], "uv": [u, v]}


# The book lies on its back cover, spine to the south, and floats LIFT over the ground on its legs.
LIFT = 6
MIDDLE = LIFT + 2.5
HINGE = [0, LIFT + 4.4, 4.6]


def lying(name, parent, cubes):
    """The book is modelled upright: one turn lays it down and another points its pages to the front."""
    return [{"name": name + "_turn", "parent": parent, "pivot": [0, MIDDLE, 0], "rotation": [0, 180, 0]},
            {"name": name, "parent": name + "_turn", "pivot": [0, MIDDLE, 0], "rotation": [0, 0, 90], "cubes": cubes}]


def fang(x, z, base, length, down):
    """A tooth of two steps, hanging from the upper cover or standing on the lower one."""
    root, tip = length * .55, length * .45
    y = base - root if down else base
    return [cube("tooth", [x - .75, y, z - .5], [1.5, root, 1]),
            cube("tooth", [x - .4, y - tip if down else y + root, z - .3], [.8, tip, .6])]


def eye(x, z, size, style):
    return cube("lid", [x - size / 2, LIFT + 2.3, z - size / 2], [size, .7, size], {"down": style})


spine = [book(48, 0, -2, -16, -6, 4, 16, 2), book(48, 18, -2.5, -14, -6.3, 5, 1, 2),
         book(48, 21, -2.5, -9, -6.3, 5, 1, 2), book(48, 24, -2.5, -4, -6.3, 5, 1, 2)]
front = [book(0, 0, 1.5, -16, -5, 1, 16, 11), book(12, 51, 1.7, -16.2, 3.2, 1, 3, 3), book(20, 51, 1.7, -2.8, -5.2, 1, 3, 3),
         book(28, 51, 1.7, -2.8, 3.2, 1, 3, 3), book(0, 51, 1.8, -10.5, -2.5, 1, 5, 5), book(36, 51, 2, -9.5, -1.5, 1, 3, 3),
         book(28, 57, .7, -9, 5, 2, 2, 2), book(0, 27, .5, -15, -5, 1, 14, 10)]
back = [book(24, 0, -2.5, -16, -5, 1, 16, 11), book(44, 51, -2.7, -16.2, -5.2, 1, 3, 3), book(52, 51, -2.7, -16.2, 3.2, 1, 3, 3),
        book(12, 57, -2.7, -2.8, -5.2, 1, 3, 3), book(20, 57, -2.7, -2.8, 3.2, 1, 3, 3),
        book(44, 27, -.5, -15, -5, 1, 14, 10), book(22, 27, -1.5, -15, -5, 1, 14, 10)]

upper, lower = [], []
for x, length in ((-7, 3.4), (-4.2, 2.4), (-1.4, 2.8), (1.4, 2.8), (4.2, 2.4), (7, 3.4)):
    upper += fang(x, -5.5, LIFT + 4, length, True)
for x, length in ((-5.6, 2.8), (-2.8, 2.2), (0, 2.5), (2.8, 2.2), (5.6, 2.8)):
    lower += fang(x, -5.5, LIFT + 1, length, False)
for side in (-7.4, 7.4):
    for z in (-3, 0):
        upper += fang(side, z, LIFT + 4, 2.2, True)
    lower += fang(side, -1.5, LIFT + 1, 2, False)

bones = [
    {"name": "root", "pivot": [0, 0, 0]},
    {"name": "body", "parent": "root", "pivot": [0, LIFT + 1, 0]},
    *lying("lower", "body", spine + back),
    {"name": "teeth_lower", "parent": "body", "pivot": [0, LIFT + 1, -5.5], "cubes": lower},
    {"name": "tongue", "parent": "body", "pivot": [0, LIFT + 3.2, 2], "cubes": [cube("tongue", [-2.2, LIFT + 2.8, -2.4], [4.4, 1, 4.6])]},
    {"name": "tongue_middle", "parent": "tongue", "pivot": [0, LIFT + 3.2, -2.2], "cubes": [cube("tongue", [-1.9, LIFT + 2.9, -6.4], [3.8, .9, 4.4])]},
    {"name": "tongue_tip", "parent": "tongue_middle", "pivot": [0, LIFT + 3.2, -6.2], "cubes": [
        cube("tongue", [-1.6, LIFT + 3, -9], [3.2, .8, 3]), cube("tongue", [-1.6, LIFT + 3, -11], [1.2, .8, 2]), cube("tongue", [.4, LIFT + 3, -11], [1.2, .8, 2])]},
    {"name": "jaw", "parent": "body", "pivot": HINGE},
    *lying("upper", "jaw", front),
    {"name": "teeth_upper", "parent": "jaw", "pivot": [0, LIFT + 4, -5.5], "cubes": upper},
    {"name": "eye", "parent": "jaw", "pivot": [0, LIFT + 3, -.6], "cubes": [eye(0, -.6, 6, "eye")]},
    {"name": "eyes", "parent": "jaw", "pivot": [0, LIFT + 3, -1], "cubes": [
        eye(-5.2, -2.4, 2, "bead"), eye(5.2, -2.4, 2, "bead"), eye(-5, 1.4, 2, "bead"), eye(5, 1.4, 2, "bead")]},
]
LEGS = {"leg_fl": (-1, -1), "leg_fr": (1, -1), "leg_bl": (-1, 1), "leg_br": (1, 1)}
for name, (sx, sz) in LEGS.items():
    hip = [sx * 5.4, LIFT + .4, sz * 3.6]
    knee = [hip[0] + sx * 6.4, hip[1], hip[2]]
    reach = lambda x, length: x if sx > 0 else x - length
    bones += [
        {"name": name, "parent": "body", "pivot": hip, "rotation": [0, sx * sz * 24, -sx * 34],
         "cubes": [cube("leg", [reach(hip[0], 6.6), hip[1] - .8, hip[2] - .8], [6.6, 1.6, 1.6])]},
        {"name": name + "_shin", "parent": name, "pivot": knee, "rotation": [0, 0, sx * 26],
         "cubes": [cube("leg", [knee[0] - .65, knee[1] - 5.4, knee[2] - .65], [1.3, 5.8, 1.3]),
                   cube("claw", [knee[0] - .4, knee[1] - 9.6, knee[2] - .4], [.8, 4.4, .8])]},
    ]
write_json(ASSETS / "geo/grimoire_mimic.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [{
    "description": {"identifier": "geometry.grimoire_mimic", "texture_width": SIZE, "texture_height": SIZE,
                    "visible_bounds_width": 3, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1, 0]},
    "bones": bones}]})


# ---------- textures ----------
def mix(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


def rgb(value):
    return (value >> 16 & 255, value >> 8 & 255, value & 255)


def paint(style, x, y, w, h, theme, rng):
    """The color of one pixel, and whether it shines in the dark."""
    edge = x in (0, w - 1) or y in (0, h - 1)
    if style == "tooth":
        return mix((238, 226, 190), (178, 146, 96), y / max(1, h - 1) * .5 + rng.random() * .15), False
    if style == "tongue":
        middle = abs(x - (w - 1) / 2) < .8 and w > 2
        return mix((178, 38, 72), (92, 14, 48), .75 if middle else rng.random() * .4), False
    if style == "leg":
        return mix((40, 27, 48), theme["leather"], .35 + rng.random() * .35), False
    if style == "claw":
        return mix((26, 18, 30), theme["metal"], y / max(1, h - 1)), False
    if style == "lid":
        return mix((30, 14, 34), theme["leather"], .3), False
    dx, dy = abs(x - (w - 1) / 2), abs(y - (h - 1) / 2)
    if style == "bead":
        return mix(theme["emblem"], theme["gem"], .4 + .6 * (x == 0 and y == 0)), True
    if dx > 2 and dy > 2:
        return (30, 14, 34), False
    if dx < 1 and dy < 2:
        return (12, 4, 14), False
    return mix(theme["emblem"], theme["gem"], .2 if edge else .8), True


def book_sheet(theme):
    """The upper half: the closed book. Returns the texture and what shines of it in the dark."""
    outline = read_png(ROOT / "scripts/mimic_sheet.png")
    sheet = [[CLEAR] * SIZE for _ in range(SIZE)]
    glow = [[CLEAR] * SIZE for _ in range(SIZE)]
    for y in range(EXTRAS):
        for x in range(68):
            alpha = outline[y][x][3]
            if not alpha:
                continue
            noise, shines = (x * 13 + y * 17 + x * y * 7) % 13 - 6, False
            if y < 27 and x < 48:  # covers
                color, delta, u, v = theme["leather"], noise * 2, x % 24 % 12, y - 11
                if v >= 0 and x % 24 != 11 and x % 24 != 23:
                    corner = min(u, 10 - u) + min(v, 15 - v)
                    ring = abs(u - 5) / 4 + abs(v - 7.5) / 5.5
                    if corner < 4 or .72 < ring < 1.02:
                        color, delta = theme["metal"], noise * 3
            elif y < 27:  # spine and its clasps
                color, delta = (theme["leather"], noise) if y < 18 else (theme["metal"], noise * 3)
            elif y < 51:  # pages
                u, v = x % 22, y - 37
                color, delta = theme["paper"], noise - 4
                if v < 0:
                    delta = -15 if (y - 27) % 3 == 0 else noise
                elif u in (10, 21):
                    delta = -29 if v % 2 else -8
                elif v in (3, 5, 7, 9, 11) and 2 <= u % 11 <= 7:
                    delta = -60
            else:  # emblem, heart and corner plates
                color, delta = theme["metal"], noise * 3
                if x < 12 and y < 61:
                    color, delta, shines = theme["emblem"], noise * 2, True
                elif 36 <= x < 44 and y < 57:
                    color, delta, shines = theme["gem"], noise, True
            color = tuple(max(0, min(255, c + delta)) for c in color)
            sheet[y][x] = color + (alpha,)
            if shines:
                glow[y][x] = color + (225,)
    return sheet, glow


gems = re.findall(r"^\s+0x([0-9A-F]{6}),? *// ", RING.read_text(encoding="utf-8"), re.M)
assert len(gems) == 12, "GemRing changed its layout"
for name, color in zip(BOOKS, gems):
    stone = rgb(int(color, 16))
    theme = {"leather": rgb(LEATHER), "metal": rgb(METAL), "paper": rgb(PAPER), "emblem": stone, "gem": mix(stone, (255, 250, 224), .6)}
    sheet, glow = book_sheet(theme)
    rng = random.Random(4)
    for style, x0, y0, w, h in patches:
        for y in range(h):
            for x in range(w):
                color, shines = paint(style, x, y, w, h, theme, rng)
                sheet[y0 + y][x0 + x] = color + (255,)
                if shines:
                    glow[y0 + y][x0 + x] = color + (255,)
    write_png(ASSETS / f"textures/entity/grimoire_mimic/{name}.png", sheet)
    write_png(ASSETS / f"textures/entity/grimoire_mimic/{name}_glowmask.png", glow)


# ---------- clips: the rest pose of the model is the mimic awake, with the mouth shut ----------
def track(*keys):
    return {f"{t:g}": {"vector": list(v) if isinstance(v, (tuple, list)) else [v, v, v], "easing": "easeInOutSine"} for t, v in keys}


def jaw(*keys):
    """Degrees the mouth is open."""
    return {"rotation": track(*((t, (-angle, 0, 0)) for t, angle in keys))}


GONE = .001
SMALL, LARGE = .72, 1.1
PEEK = (.8, 1, .42)
EXTRA_BONES = ["teeth_lower", "teeth_upper", "tongue", "eyes", *LEGS]


def clip(length, loop, bones):
    return {"animation_length": length, **({"loop": True} if loop else {}), "bones": bones}


# Closed on the ground, like any other book. Every eight seconds it opens a crack and an eye looks around.
disguise = clip(8, True, {
    "root": {"scale": track((0, SMALL))}, "body": {"position": track((0, (0, -LIFT, 0)))},
    **{name: {"scale": track((0, GONE))} for name in EXTRA_BONES},
    "eye": {"scale": track((0, GONE), (5.6, GONE), (5.8, PEEK), (7.25, PEEK), (7.4, GONE), (8, GONE)),
            "rotation": track((0, (-90, 0, 0))),
            "position": track((0, (0, -1.4, -4)), (6, (0, -1.4, -4)), (6.3, (-3, -1.4, -4)), (6.7, (3, -1.4, -4)), (7.1, (0, -1.4, -4)))},
    "jaw": jaw((0, 0), (5.6, 0), (5.9, 19), (7.1, 17), (7.4, 0), (8, 0))})
shown = {name: {"scale": track((0, GONE), (.12, GONE), (.3, 1.2), (.45, 1))} for name in EXTRA_BONES + ["eye"]}
reveal = clip(.7, False, {
    "root": {"scale": track((0, SMALL), (.15, SMALL * .85), (.35, LARGE * 1.12), (.5, LARGE)),
             "rotation": track((0, (0, 0, 0)), (.35, (0, 0, -7)), (.48, (0, 0, 7)), (.6, (0, 0, -3)), (.7, (0, 0, 0)))},
    "body": {"position": track((0, (0, -LIFT, 0)), (.12, (0, -LIFT, 0)), (.32, (0, 5, 0)), (.5, (0, -1.5, 0)), (.7, (0, 0, 0)))},
    **shown, "jaw": jaw((0, 0), (.12, 0), (.32, 88), (.5, 70), (.7, 38))})
settle = clip(.8, False, {
    "root": {"scale": track((0, LARGE), (.3, LARGE), (.7, SMALL))},
    "body": {"position": track((0, (0, 0, 0)), (.2, (0, 1, 0)), (.6, (0, -LIFT, 0)))},
    **{name: {"scale": track((0, 1), (.25, 1), (.55, GONE))} for name in EXTRA_BONES + ["eye"]},
    "jaw": jaw((0, 38), (.2, 48), (.5, 0))})


def gait(length, swing, lift, open_mouth, bounce):
    """Opposite legs move together, like a spider's."""
    half, bones = length / 2, {"root": {"scale": track((0, LARGE))}}
    for name, (sx, sz) in LEGS.items():
        lead = 1 if sx * sz > 0 else -1
        bones[name] = {"rotation": track((0, (0, lead * swing * sx, 0)), (half / 2, (0, 0, -sx * lift * (lead > 0))), (half, (0, -lead * swing * sx, 0)),
                                         (half * 1.5, (0, 0, -sx * lift * (lead < 0))), (length, (0, lead * swing * sx, 0)))}
    bones["body"] = {"position": track((0, (0, 0, 0)), (half / 2, (0, bounce, 0)), (half, (0, 0, 0)), (half * 1.5, (0, bounce, 0)), (length, (0, 0, 0))),
                     "rotation": track((0, (0, 0, bounce * 2)), (half, (0, 0, -bounce * 2)), (length, (0, 0, bounce * 2)))}
    bones["jaw"] = jaw((0, open_mouth), (half, open_mouth + 10), (length, open_mouth))
    bones["tongue"] = {"rotation": track((0, (0, -9, 0)), (half, (6, 9, 0)), (length, (0, -9, 0)))}
    bones["tongue_middle"] = {"rotation": track((0, (10, 9, 0)), (half, (16, -9, 0)), (length, (10, 9, 0)))}
    bones["tongue_tip"] = {"rotation": track((0, (16, 9, 0)), (half, (24, -9, 0)), (length, (16, 9, 0)))}
    return bones


idle = clip(2.4, True, {**gait(2.4, 0, 0, 38, .5),
    "eye": {"scale": track((0, 1), (1.9, 1), (1.97, (1, 1, .08)), (2.05, 1), (2.4, 1))}})
walk = clip(.4, True, gait(.4, 26, 26, 44, .8))
bite = clip(.6, False, {
    "body": {"position": track((0, (0, 0, 0)), (.15, (0, 2, 3)), (.27, (0, 1, -7)), (.38, (0, 0, -6)), (.6, (0, 0, 0))),
             "rotation": track((0, (0, 0, 0)), (.15, (-14, 0, 0)), (.27, (8, 0, 0)), (.36, (8, 9, 0)), (.44, (6, -9, 0)), (.6, (0, 0, 0)))},
    "jaw": jaw((0, 38), (.15, 92), (.25, 0), (.42, 0), (.6, 38)),
    "tongue": {"scale": track((0, 1), (.15, 1), (.22, GONE), (.45, GONE), (.6, 1))}})
death = clip(1.4, False, {
    "root": {"scale": track((0, LARGE), (.9, LARGE), (1.4, SMALL))},
    "body": {"position": track((0, (0, 0, 0)), (.2, (0, 5, 0)), (.55, (0, -LIFT, 0))),
             "rotation": track((0, (0, 0, 0)), (.2, (-12, 0, 10)), (.55, (0, 0, 0)))},
    "jaw": jaw((0, 38), (.2, 95), (.55, 150), (.75, 176)),
    **{name: {"scale": track((0, 1), (.5, 1), (.9, GONE))} for name in ("teeth_lower", "teeth_upper", "tongue", "eyes")},
    "eye": {"scale": track((0, 1), (.45, 1.1), (.8, (1, 1, .08)), (1, GONE))},
    **{name: {"rotation": track((0, (0, 0, 0)), (.25, (0, 0, -sx * 35)), (.55, (0, 0, -sx * 70))), "scale": track((0, 1), (.5, 1), (.85, GONE))}
       for name, (sx, _) in LEGS.items()}})
write_json(ASSETS / "animations/grimoire_mimic.animation.json", {"format_version": "1.8.0", "animations": {
    f"animation.grimoire_mimic.{name}": value for name, value in
    dict(disguise=disguise, reveal=reveal, settle=settle, idle=idle, walk=walk, bite=bite, death=death).items()}})
write_json(ASSETS / "models/item/grimoire_mimic_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})
print(f"ok: {len(bones)} bones, {len(patches)} patches, down to row {shelf[1] + shelf[2]}")
