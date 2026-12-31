"""Textures of the boss dungeons: portals, armour and icons. Run with any Python that has numpy: python scripts/dungeon_assets.py"""
import json
import math
import struct
import zlib
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/arcane_grimoires"
rng = np.random.default_rng(20261231)


def hexa(value):
    return np.array([int(value[i:i + 2], 16) for i in (0, 2, 4)], float)


def save(path, image):
    image = np.clip(np.rint(image), 0, 255).astype(np.uint8)
    height, width, _ = image.shape
    raw = b"".join(b"\0" + image[y].tobytes() for y in range(height))
    chunk = lambda kind, data: struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    path = ROOT / "textures" / path
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def ramp(colors, value):
    stops = np.array([hexa(c) for c in colors])
    at = np.clip(value, 0, 1) * (len(stops) - 1)
    low = np.floor(at).astype(int)
    high = np.minimum(low + 1, len(stops) - 1)
    return stops[low] + (stops[high] - stops[low]) * (at - low)[..., None]


# ---------- portals ----------

PORTALS = {
    "yeti": ["0b3c66", "1f7fb8", "6fd0f2", "e9fcff"],
    "gladiator": ["5c1a06", "b8480f", "f2a92c", "fff2b0"],
    "herald": ["17062e", "5b21a6", "b478ff", "f6e8ff"],
    "catacombs": ["1c2417", "4c6040", "93ad7c", "e6f2d4"],
    "mine": ["2c1a0c", "7a4a1f", "d29a52", "ffe9c0"],
    "warren": ["17240c", "3f6b1c", "86c243", "e8ffba"],
}


def portal(name, colors):
    frames = 32
    y, x = np.mgrid[0:16, 0:16] * math.tau / 16
    strip = np.zeros((16 * frames, 16, 4))
    for f in range(frames):
        t = math.tau * f / frames
        a = np.sin(x + 1.6 * np.sin(y + t)) + np.sin(2 * y - t + np.sin(x - t)) + .6 * np.sin(3 * x + 2 * y + 2 * t)
        b = np.abs(np.sin((x - y) + 1.3 * np.sin(x + y + t)))
        value = .42 + .17 * a + .38 * (1 - b) ** 5
        # Few steps, like the rest of the game.
        value = np.round(np.clip(value, 0, 1) * 9) / 9
        strip[16 * f:16 * f + 16, :, :3] = ramp(colors, value)
        strip[16 * f:16 * f + 16, :, 3] = 150 + 90 * value
    save(f"block/boss_portal_{name}.png", strip)
    (ROOT / f"textures/block/boss_portal_{name}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 2, "interpolate": True}}) + "\n", encoding="utf-8")
    # Asleep: a still, dark film with a crack of its colour.
    still = strip[:16].copy()
    grey = still[..., :3].mean(axis=2, keepdims=True)
    still[..., :3] = (grey * .35 + still[..., :3] * .18)
    still[..., 3] = 205
    save(f"block/boss_portal_{name}_closed.png", still)


# ---------- armour ----------

FUR = ["7fa3bd", "a9c8dc", "d3e6f1", "f5fbff"]
HIDE = ["33404f", "4a5c70", "66809a", "8aa5bd"]
BONE = ["8d7a5c", "b9a581", "ddceaa", "f6eed6"]
GOLD = ["6e3f10", "b1721c", "e6ad36", "ffe58a"]
RED = ["4a0b0d", "7f1417", "b5231f", "dd4a37"]
LEATHER = ["2f1b10", "4f301b", "74492a", "96663d"]
NIGHT = ["0d0a16", "1d1730", "332a4f", "514578"]
CRYSTAL = ["4a1f8f", "8447de", "bd8dff", "f3e4ff"]


def surface(width, height, colors, style):
    y, x = np.mgrid[0:height, 0:width]
    light = 1 - y / max(1, height - 1)
    noise = rng.random((height, width))
    if style == "fur":
        strands = rng.random(width)[None, :] * .5 + .25 * np.sin(y * 1.7 + rng.random(width)[None, :] * 6)
        value = .3 + .28 * light + .5 * strands + .12 * noise
    elif style == "metal":
        value = .42 + .24 * light + .1 * noise + .22 * (((x + y) % 9) == 2)
    elif style == "crystal":
        value = .25 + .6 * (((x * 2 + y) % 7) / 6) + .15 * noise
    else:
        value = .32 + .25 * light + .22 * noise
    return ramp(colors, np.round(value * 8) / 8)


def faces(u, v, w, h, d):
    """Name and rectangle of the faces of a box of a model, as the game unfolds it."""
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


def box(image, u, v, w, h, d, colors, style, trim=None, skip=(), rows=None, bands=()):
    for name, (x, y, fw, fh) in faces(u, v, w, h, d).items():
        if name in skip or name == "bottom" and rows:
            continue
        patch = np.concatenate([surface(fw, fh, colors, style), np.full((fh, fw, 1), 255.)], axis=2)
        side = name not in ("top", "bottom")
        if trim and side:
            patch[0, :, :3] = surface(fw, 1, trim[0], trim[1])
            patch[-1, :, :3] = surface(fw, 1, trim[0], trim[1]) * .85
        for row, band, look in bands:
            if side and row < fh:
                patch[row, :, :3] = surface(fw, 1, band, look)
        # A darker outline tells the pieces apart from the body.
        if side:
            patch[:, 0, :3] *= .86
            patch[:, -1, :3] *= .86
        if rows and side:
            patch[:rows[0], :, 3] = 0
            patch[rows[1]:, :, 3] = 0
        image[y:y + fh, x:x + fw] = patch


def dot(image, x, y, color):
    image[y, x] = [*hexa(color), 255]


def armour(name, kind=None, colors=None):
    """The one of a boss, or that of a beast: the shape of one of them in three ramps of its own: main, trim and second."""
    kind = kind or name
    outer, inner = np.zeros((64, 64, 4)), np.zeros((64, 64, 4))
    if colors:
        main, second = colors[0], colors[2]
        look, other = {"yeti": "fur", "champion": "metal", "rupture": "metal"}[kind], "leather"
        trim = (colors[1], "crystal" if kind == "rupture" else "metal")
        extra, spare = (colors[1], "crystal" if kind == "rupture" else "fur"), (main, look)
    elif kind == "yeti":
        main, look, trim, second, other = FUR, "fur", (HIDE, "metal"), HIDE, "leather"
        extra, spare = (BONE, "fur"), (FUR, "fur")
    elif kind == "champion":
        main, look, trim, second, other = GOLD, "metal", (RED, "metal"), LEATHER, "leather"
        extra, spare = (RED, "fur"), (GOLD, "metal")
    else:
        main, look, trim, second, other = NIGHT, "metal", (CRYSTAL, "crystal"), NIGHT, "leather"
        extra, spare = (CRYSTAL, "crystal"), (NIGHT, "metal")
    # Head, with an open face.
    box(outer, 0, 0, 8, 8, 8, main, look, trim)
    outer[11:16, 10:14, 3] = 0
    if kind == "champion":
        outer[11:16, 9:15, 3] = 0
        for y in range(11, 15):
            outer[y, 11:13] = [*hexa(main[2] if y < 13 else main[1]), 255]
        outer[13:16, 11:13, 3] = 0
    elif kind == "rupture":
        outer[11:13, 9:15] = [*hexa("0b0714"), 255]
        for x in (10, 13):
            dot(outer, x, 11, trim[0][3])
            dot(outer, x, 12, trim[0][2])
        outer[14:16, 10:14, 3] = 255
        outer[13:16, 9:15, :3] = surface(6, 3, main, "metal")
        outer[13:16, 9:15, 3] = 255
    else:
        outer[11:16, 9:15, 3] = 0
        outer[10, 9:15] = [*hexa(trim[0][1]), 255]
    # Chest and arms.
    box(outer, 16, 16, 8, 12, 4, main, look, trim, bands=[(8, second, other), (9, trim[0], trim[1])])
    box(outer, 40, 16, 4, 12, 4, main, look, trim, rows=(0, 7))
    if kind == "champion":
        # The muscles of a parade cuirass, and a sun on the chest.
        for x, y in ((21, 23), (22, 24), (23, 24), (24, 24), (25, 24), (26, 23), (23, 27), (24, 27)):
            dot(outer, x, y, main[1])
        for x, y in ((23, 21), (24, 21), (23, 22), (24, 22)):
            dot(outer, x, y, main[3])
        for x in range(20, 28):
            outer[28:32, x, :3] = hexa(trim[0][2]) if x % 2 else hexa(trim[0][1])
    elif kind == "rupture":
        for x, y in ((23, 21), (24, 22), (23, 23), (22, 24), (23, 25), (24, 26), (25, 27), (21, 25), (25, 23), (26, 22)):
            dot(outer, x, y, trim[0][2] if (x + y) % 3 else trim[0][3])
    # Boots: only the foot.
    box(outer, 0, 16, 4, 12, 4, main, look, trim, rows=(6, 12), bands=[(6, trim[0], trim[1])])
    outer[16:20, 4:8, 3] = 0
    # Legs and belt.
    box(inner, 0, 16, 4, 12, 4, second if kind != "rupture" else main, other if kind != "rupture" else look, None, rows=(0, 10), bands=[(5, trim[0], trim[1])])
    box(inner, 16, 16, 8, 12, 4, second, other, None, rows=(7, 12), bands=[(8, trim[0], trim[1]), (9, main, look)])
    if kind != "yeti":
        for x in (4, 5, 6, 7):
            inner[20:25, x, :3] = surface(1, 5, main, look)[:, 0]
    # Horns, plumes and crystals share the lower half.
    outer[32:, :32] = np.concatenate([surface(32, 32, *extra), np.full((32, 32, 1), 255.)], axis=2)
    outer[32:, 32:] = np.concatenate([surface(32, 32, *spare), np.full((32, 32, 1), 255.)], axis=2)
    save(f"models/armor/dungeon_{name}_outer.png", outer)
    save(f"models/armor/dungeon_{name}_inner.png", inner)
    # For whatever draws the layers of the material by itself.
    name = name + "_set" if colors or name == "yeti" else name
    save(f"models/armor/{name}_layer_1.png", outer[:32])
    save(f"models/armor/{name}_layer_2.png", inner[:32])


# ---------- icons: M main, D its shadow, L its light, T trim, S shadow of the trim, X extra, Y shadow of the extra ----------

ICONS = {
    "helmet": {
        "yeti": ["................", ".XX..........XX.", "XXY..........YXX", "XY..LLLLLLLL..YX", "XYYLMMMMMMMMLYYX", ".YYMMMMMMMMMMYY.", "..LMMMMMMMMMMD..", "..LMMMMMMMMMMD..",
                 "..MTTTTTTTTTTD..", "..MMDD....DDMD..", "..MMD......DMD..", "..MMD......DMD..", "..DMD......DMD..", "...DD......DD...", "................", "................"],
        "champion": ["......XXXX......", "....XXXXXXXX....", "...XXXXXXXXXY...", "...XYYYYYYYXY...", "....LLMMMMMD....", "...LMMMMMMMMD...", "..LMMMMMMMMMMD..", "..LMTTTTTTTTMD..",
                     "..LMMMMMMMMMMD..", "..MMD..LM..DMD..", "..MMD..LM..DMD..", "..MMD..DD..DMD..", "..MMMD....DMMD..", "...MMD....DMD...", "....D......D....", "................"],
        "rupture": [".......X........", "...X...X....X...", "...XX.XXX..XX...", "...YX.XXY..XY...", "...LYMMXMMMYD...", "..LMMMMMMMMMMD..", "..LMMMMMMMMMMD..", "..LTTTTTTTTTTD..",
                    "..MSSSSSSSSSSD..", "..MSXXSSSSXXSD..", "..MMSSSSSSSSMD..", "..MMMMMTTMMMMD..", "..DMMMMTTMMMMD..", "...DMMMMMMMMD...", ".....DDDDDD.....", "................"],
    },
    "chestplate": ["................", "..TTT......TTT..", ".TLMMT....TMMDT.", ".LMMMMT..TMMMMD.", ".LMMMMMTTMMMMMD.", ".LMMMMMXXMMMMMD.", ".MMDMMXXXXMMDMD.", ".DD.LMMXXMMD.DD.",
                   "....LMMMMMMD....", "....LMMMMMMD....", "....TTTTTTTT....", "....SXXXXXXS....", "....MMMMMMMD....", "....DMMMMMDD....", ".....DDDDDD.....", "................"],
    "leggings": ["................", "...TTTTTTTTTT...", "...SXXXXXXXXS...", "...LMMMMMMMMD...", "...LMMMMMMMMD...", "...LMMMDDMMMD...", "...LMMD..LMMD...", "...LMMD..LMMD...",
                 "...TTTT..TTTT...", "...LMMD..LMMD...", "...LMMD..LMMD...", "...LMMD..LMMD...", "...MMMD..MMMD...", "...DDDD..DDDD...", "................", "................"],
    "boots": ["................", "................", "................", "..TTTT....TTTT..", "..XXXS....SXXX..", "..LMMD....LMMD..", "..LMMD....LMMD..", "..LMMD....LMMD..",
              "..LMMD....LMMD..", "..LMMD....LMMD..", ".LMMMD....LMMMD.", "LMMMMD....LMMMMD", "TTTTTS....STTTTT", "DDDDDD....DDDDDD", "................", "................"],
}


def icon(kind, part, main, trim, extra, shape=None):
    rows = ICONS[part][shape or kind] if part == "helmet" else ICONS[part]
    table = {"L": main[3], "M": main[2], "D": main[0], "T": trim[2], "S": trim[0], "X": extra[2], "Y": extra[1]}
    image = np.zeros((16, 16, 4))
    for y, row in enumerate(rows):
        for x, letter in enumerate(row):
            if letter == ".":
                continue
            image[y, x] = [*(hexa(table[letter]) * (1 if rng.random() > .25 or letter in "DSY" else .93)), 255]
    # A dark line around the drawing.
    filled = image[..., 3] > 0
    for y in range(16):
        for x in range(16):
            if filled[y, x] and any(not (0 <= x + dx < 16 and 0 <= y + dy < 16) or not filled[y + dy, x + dx] for dx, dy in ((1, 0), (0, 1))):
                image[y, x, :3] *= .62
    save(f"item/{kind}_{part}.png", image)


def gladius():
    image = np.zeros((32, 32, 4))
    def put(x, y, color):
        if 0 <= x < 32 and 0 <= y < 32:
            image[y, x] = [*hexa(color), 255]
    # Along the diagonal: along grows towards the point, across is the distance to its axis.
    for y in range(32):
        for x in range(32):
            along, across = (x + 31 - y) / 2, (x - (31 - y)) / 2
            wide = 2.6 + .8 * math.sin((along - 12) / 16 * math.pi) if along < 26 else (30.5 - along) * .72
            if 11.5 <= along <= 30.5 and abs(across) <= wide:
                edge = abs(across) > wide - 1
                put(x, y, "8d96a6" if edge and across > 0 else "f4f7fb" if edge else "ffe58a" if abs(across) < .6 and along < 25 else "c3cbd8" if across > 0 else "dde3ec")
            elif 9.5 <= along < 11.5 and abs(across) <= 5.5:
                put(x, y, "e6ad36" if along >= 10.5 else "b1721c")
            elif 4 <= along < 9.5 and abs(across) <= 1.2:
                put(x, y, "7f1417" if int(along) % 2 else "b5231f")
            elif 1 <= along < 4 and math.hypot(along - 2.6, across) <= 1.9:
                put(x, y, "ffe58a" if across < 0 else "e6ad36")
    save("item/champion_gladius.png", image)


for each, palette in PORTALS.items():
    portal(each, palette)
for each in ("yeti", "champion", "rupture"):
    armour(each)
for each, main, trim, extra in (("yeti", FUR, HIDE, BONE), ("champion", GOLD, RED, RED), ("rupture", NIGHT, CRYSTAL, CRYSTAL)):
    for part in ICONS:
        if (each, part) != ("yeti", "chestplate"):
            icon(each, part, main, trim, extra)
gladius()

# ---------- the ten beasts ----------

# Portal, shape of the armour, and its ramps: main, trim and second.
BEASTS = {
    "salamander": (["3a0d06", "a8300a", "ff8a24", "ffe79a"], "yeti", ["2a1512", "5a2418", "9c3d1e", "e07a34"], ["5a1a06", "c24a0e", "ff9a3c", "ffe6a0"], ["1c1414", "33262a", "4d3a3c", "6e5855"]),
    "roc": (["1b5a55", "46b59e", "a6f0dc", "f4fffb"], "champion", ["4d7f86", "8fc4c4", "cfeee6", "fbfffc"], ["1d5b55", "2f8f7e", "59c7a8", "b4f3dc"], ["4a4438", "7a705c", "a89b80", "d4c8ab"]),
    "titan": (["4a2a0c", "a5661a", "f0b048", "fff0b8"], "rupture", ["2f2b27", "544d45", "7d7367", "aaa091"], ["7a4208", "c97a16", "f6b23e", "ffe9a0"], ["2b2118", "4a3826", "6d5438", "93754f"]),
    "leviathan": (["04243f", "0f6d9c", "4cc6e6", "dcfbff"], "champion", ["0d3f52", "1c6d80", "3aa5ae", "93e2dc"], ["0a2a5e", "1a52a8", "3f8ce6", "a8d8ff"], ["10262f", "1e4350", "2f6472", "4d8b96"]),
    "behemoth": (["3a040c", "a3122a", "ff4a5c", "ffd9d2"], "yeti", ["331418", "642229", "9d3338", "d8605a"], ["6b2f12", "b0602a", "e09a56", "ffd9a6"], ["1d1a1e", "343036", "504a53", "736c78"]),
    "hydra": (["122e0c", "3c7a1e", "93d43c", "f0ffb8"], "yeti", ["1b3a18", "356328", "5c933c", "a3cf66"], ["4f5a16", "8c9a2c", "c6d356", "f3f8ac"], ["2a2014", "473822", "695436", "8e7750"]),
    "dragon": (["10365f", "3f8fd0", "a5dcff", "ffffff"], "yeti", ["2c4a6b", "5283ad", "92c3e6", "e2f6ff"], ["1c2c46", "33507a", "5a83b8", "9cc4ee"], ["1b222e", "303b4c", "4a5a70", "6d8098"]),
    "wolf": (["08040f", "3a1266", "8b3fe0", "e6c4ff"], "rupture", ["0c0a12", "1c1826", "322b42", "544a6b"], ["3a1266", "6d2bb5", "a765f0", "e8ccff"], ["15111c", "282133", "3f354f", "5b4e70"]),
    "sphinx": (["3f2606", "b07a16", "ffd75c", "fffbe0"], "champion", ["7a5210", "c4902a", "f2cb58", "fff2ae"], ["0e2355", "1f4699", "3f78d8", "a9cfff"], ["5e5138", "978563", "cdb98f", "f3e6c4"]),
    "sovereign": (["1a0628", "6a1c96", "d868ff", "ffe4ff"], "rupture", ["190f22", "33203f", "553768", "835a9b"], ["6a1470", "b030b4", "ee74ec", "ffd2fb"], ["120c18", "241a2e", "3b2c4a", "58446c"]),
}


def fang(name, light, main, dark, glow, grip):
    """The weapon of a beast, along the diagonal like the gladius."""
    image = np.zeros((32, 32, 4))

    def metal(across, edge):
        return light if edge and across < 0 else dark if edge else main

    for y in range(32):
        for x in range(32):
            a, c = (x + 31 - y) / 2, (x - (31 - y)) / 2
            color = None
            if name in ("salamander", "hydra", "wolf", "dragon"):
                bend = {"salamander": 2.2, "hydra": 3.4, "wolf": 3, "dragon": 0}[name] * math.sin(max(0, a - 11) / 19 * math.pi)
                wide = {"salamander": 2.7, "hydra": 2, "wolf": 2.2, "dragon": 3.5}[name] * min(1, (30.5 - a) / 9) ** .8 if a < 30.5 else 0
                off = c + bend
                if name in ("salamander", "dragon"):
                    wide += .9 * (int(a) % 4 == 1) * (a < 25)
                if 10.5 <= a < 30.5 and abs(off) <= wide:
                    color = glow if abs(off) < .55 and (name != "wolf" or int(a) % 3) else metal(off, abs(off) > wide - 1)
                elif 9 <= a < 10.5 and abs(c) <= 4.5:
                    color = dark if a < 9.8 else main
            elif name == "titan":
                far = math.hypot(a - 23, c)
                if far <= 6.2 + .8 * math.cos(5 * math.atan2(c, a - 23)):
                    color = glow if far < 2.4 else light if c < -2 and far > 3.5 else dark if c > 3 or far > 5.8 else main
            elif name == "leviathan":
                if 17 <= a < 19 and abs(c) <= 5.5:
                    color = main
                for prong in (-4.8, 0, 4.8):
                    top = 30.5 if prong == 0 else 27.5
                    if 18 <= a <= top and abs(c - prong) <= min(1.2, (top - a) * .5 + .3):
                        color = glow if prong == 0 and abs(c) < .6 else light if c < prong else dark
                if color is None and 9 <= a < 18 and abs(c) <= 1:
                    color = main if int(a) % 3 else dark
            elif name == "roc":
                for k, spread in enumerate((-.34, 0, .34)):
                    bend = c - (a - 14) * spread - 2.2 * math.sin(max(0, a - 14) / 15 * math.pi) * (k - 1)
                    top = 30 if k == 1 else 27
                    if 13 <= a <= top and abs(bend) <= 1.5 * min(1, (top - a) / 8) + .25:
                        color = light if bend < -.3 else dark if bend > .6 else main
                if 10 <= a < 14 and abs(c) <= 2.6:
                    color = glow if abs(c) < .8 else main
            elif name == "behemoth":
                bend = c + 4.2 * math.sin(max(0, a - 9) / 22 * math.pi * .9)
                wide = 3.6 * (1 - max(0, a - 9) / 22) ** .8 if 9 <= a <= 31 else 0
                if 9 <= a <= 30.5 and abs(bend) <= wide + .2:
                    color = glow if int(a * 1.1 + bend) % 6 == 0 else metal(bend, abs(bend) > wide - .9)
            elif name == "sphinx":
                ring = abs(math.hypot(a - 14, c) - 4)
                if ring <= .9:
                    color = light if c < 0 else main
                elif math.hypot(a - 14, c) < 1.4:
                    color = glow
                elif 17.5 <= a <= 30.5 and abs(c) <= (1.9 * (a - 17.5) / 5 if a < 22.5 else 1.9 * (30.8 - a) / 8.3) + .3:
                    color = glow if abs(c) < .5 else light if c < 0 else dark
            elif name == "sovereign":
                far = math.hypot(a - 23, c)
                if far <= 3.8:
                    color = glow if far < 1.6 or c < -1.5 and far < 3 else main
                elif abs(math.hypot((a - 23) * 2.1 + c * .5, c) - 6.4) <= .9:
                    color = light
                elif 9 <= a < 19.2 and abs(c) <= (1 if a < 17 else 2.4):
                    color = dark if c > 0 else main
            if color is None and 3 <= a < 13 and abs(c) <= 1.2:
                color = grip[int(a) % 2]
            if color is None and 1 <= a < 3.6 and math.hypot(a - 2.4, c) <= 1.7:
                color = glow
            if color:
                image[y, x] = [*hexa(color), 255]
    save(f"item/fang_{name}.png", image)


for each, (gate, shape, main, trim, second) in BEASTS.items():
    portal(each, gate)
    armour(each, shape, (main, trim, second))
    for part in ICONS:
        icon(each, part, main, trim, trim, shape)
FANGS = {
    "salamander": ("ffb35c", "c24a0e", "4a1810", "ffe79a", ("33262a", "5a2418")), "roc": ("fbfffc", "a9d8cf", "3f7f7c", "5fe0b8", ("7a705c", "a89b80")),
    "titan": ("ffe9a0", "d98c24", "6a4a24", "fff6cc", ("4a3826", "6d5438")), "leviathan": ("a8f4ff", "2f93b8", "0d3f62", "e6ffff", ("1e4350", "2f6472")),
    "behemoth": ("e8c9a8", "94605a", "3b1a22", "ff5a6c", ("504a53", "343036")), "hydra": ("e6f7a0", "7fae3e", "2c5220", "d8ff52", ("473822", "695436")),
    "dragon": ("ffffff", "9bd2f5", "3a6fa5", "e6fbff", ("303b4c", "4a5a70")), "wolf": ("b79ae0", "443a5c", "120c1c", "b45cff", ("282133", "3f354f")),
    "sphinx": ("fff2ae", "e0ac3a", "7a5210", "7ec8ff", ("1f4699", "0e2355")), "sovereign": ("ffd2fb", "8a3fa8", "2c1638", "f59bff", ("3b2c4a", "58446c")),
}
for each, colors in FANGS.items():
    fang(each, *colors)
print("ok")