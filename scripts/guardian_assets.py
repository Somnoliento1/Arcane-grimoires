"""Builds the eleven guardians of the grimoires and their relics: models, clips, textures and item models.

All of them share one skeleton and one set of poses, and each one adds its own clothes, headdress and weapon. The weapon
is drawn once and used twice: in the hand of the guardian and as the relic that it leaves. The length of the clips and the
moment of each blow are the ones of duel/Act.java. Usage:
  python scripts/guardian_assets.py
"""
import bisect
import json
import math
import random
import struct
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
UNIT = 2          # Pixels of the sheet for each unit of the model.
SIDES = {"north": (0, 1), "south": (0, 1), "east": (2, 1), "west": (2, 1), "up": (0, 2), "down": (0, 2)}


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")


def rgb(value):
    return value >> 16 & 255, value >> 8 & 255, value & 255


def mix(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


def shades(value):
    """From a single colour: shadow, dark, base, light."""
    base = rgb(value)
    return [mix(base, (12, 8, 24), .55), mix(base, (12, 8, 24), .28), base, mix(base, (255, 250, 235), .28)]


class Look:
    """The colours of one guardian. Style names are the letters of its wardrobe."""

    def __init__(self, seed, **colors):
        self.rng = random.Random(seed)
        self.tones = {name: shades(value) for name, value in colors.items()}

    def pixel(self, style, x, y, w, h):
        """Returns a colour and whether it glows; None is a hole."""
        kind, _, tone = style.partition(":")
        c = self.tones.get(tone or kind)
        grain, edge = self.rng.random(), x in (0, w - 1) or y in (0, h - 1)
        if kind in ("glow", "core"):
            hot = 1 - max(abs(x - (w - 1) / 2) / max(1, w / 2), abs(y - (h - 1) / 2) / max(1, h / 2))
            return mix(c[2], (255, 255, 245), min(.85, hot * .9 + (grain > .85) * .2)), True
        if kind == "face":                                  # The front of the head: two eyes that burn.
            eye = h * .46 <= y < h * .46 + 2 and (w * .18 <= x < w * .4 or w * .6 <= x < w * .82)
            return (mix(self.tones["glow"][2], (255, 255, 255), .45), True) if eye else self.pixel("skin", x, y, w, h)
        if kind == "void":                                  # The same eyes inside an empty hood.
            eye = h * .46 <= y < h * .46 + 2 and (w * .18 <= x < w * .4 or w * .6 <= x < w * .82)
            return (mix(self.tones["glow"][2], (255, 255, 255), .3), True) if eye else ((9, 6, 14), False)
        if kind == "metal":
            if edge:
                return (c[3] if (x == 0 or y == 0) else c[0]), False
            return mix(c[1], c[3], min(1, max(0, 1 - y / h) * .7 + grain * .22)), False
        if kind == "plate":                                 # Metal with a bright rim and rivets.
            if edge:
                return self.tones["trim"][2 if (x + y) % 5 else 3], False
            return mix(c[1], c[2], max(0, 1 - y / h) * .8 + grain * .2), False
        if kind == "cloth":
            fold = math.sin(x * 1.25 + math.sin(y * .22) * 1.4)
            if h > 8 and y >= h - 2:
                return self.tones["trim"][2 if x % 4 else 3], False
            return (c[1] if fold < -.45 else c[3] if fold > .82 and grain > .4 else c[2] if grain > .12 else c[1]), False
        if kind == "torn":
            if h > 8 and y > h - 1 - (x * 7919 % 7):
                return None
            fold = math.sin(x * 1.1 + y * .1)
            return (c[0] if fold < -.3 else c[1] if grain < .5 else c[2]), False
        if kind == "hair":
            if h > 8 and y > h - 1 - (x * 7919 % 5):
                return None
            return c[(x * 5 + y // 5) % 3 + (grain > .7)], False
        if kind == "lava":                                  # Burnt crust with fire in its cracks.
            vein = abs(math.sin(x * .9 + math.sin(y * .7) * 1.7) + math.cos(y * .62 + x * .3))
            if vein < .2:
                return mix(self.tones["glow"][2], (255, 235, 150), grain * .5), True
            return (c[0] if vein > 1.4 else c[1] if grain < .6 else c[2]), False
        if kind == "rock":
            crack = abs(math.sin(x * .55 + math.sin(y * .5) * 2)) < .09
            if y < 3 and grain < .5 and w > 6:
                return self.tones["moss"][1 + (grain < .25)], False
            return (c[0] if crack else c[1] if grain < .34 else c[2] if grain < .86 else c[3]), False
        if kind == "scale":
            step = (x + (y // 3 % 2) * 2) % 4
            return (c[0] if y % 3 == 2 and step in (0, 3) else c[3] if y % 3 == 0 and step == 1 else c[2] if grain > .25 else c[1]), False
        if kind == "bark":
            return (c[0] if (x * 3 + y // 6) % 5 == 0 else c[1] if grain < .4 else c[2] if grain < .92 else c[3]), False
        if kind == "leaf":
            if h > 6 and y > h - 1 - (x * 7919 % 6):
                return None
            return c[1 + (x + y) % 3 // 2 + (grain > .8)] if x % 6 else c[0], False
        if kind == "ice":
            shine = (x + y) % 9 in (0, 1)
            return mix(c[2], (255, 255, 255), .75 if shine else .15 + .35 * (1 - y / max(1, h)) + grain * .1), shine and grain > .3
        if kind == "stars":
            if grain > .965:
                return (255, 246, 214), True
            haze = .5 + .5 * math.sin(x * .3 + math.sin(y * .21) * 2)
            return mix(c[1], self.tones["glow"][1], haze * .42 + grain * .06), False
        if kind == "dial":                                  # The face of a clock.
            dx, dy = x - (w - 1) / 2, y - (h - 1) / 2
            far = math.hypot(dx, dy) / (min(w, h) / 2)
            if far > 1.02:
                return None
            if far > .84:
                return self.tones["metal"][3 if grain > .5 else 2], False
            mark = abs((math.degrees(math.atan2(dy, dx)) % 30 + 15) % 30 - 15) < 7 and .6 < far
            return ((58, 40, 28) if mark else mix(rgb(0xF3E3BC), rgb(0xD9BE86), far * .7 + grain * .1)), not mark
        if kind == "disc":                                  # An eclipse: nothing in the middle and fire around it.
            far = math.hypot(x - (w - 1) / 2, y - (h - 1) / 2) / (min(w, h) / 2)
            if far > 1.02:
                return None
            return (mix(self.tones["glow"][2], (255, 255, 255), max(0, 1 - abs(far - .84) * 8)), True) if far > .7 else ((6, 4, 10), False)
        return (c[1] if edge and grain < .6 else c[2] if grain < .82 else c[3] if grain > .93 else c[1]), False


class Sheet:
    def __init__(self, look, size):
        self.look, self.size = look, size
        self.shelves, self.used = [], 0
        self.skin = [[(0, 0, 0, 0)] * size for _ in range(size)]
        self.light = [[(0, 0, 0, 0)] * size for _ in range(size)]

    def patch(self, style, w, h):
        pw, ph = max(1, round(w * UNIT)), max(1, round(h * UNIT))
        fits = [shelf for shelf in self.shelves if shelf[0] + pw <= self.size and shelf[2] >= ph + 1]
        shelf = min(fits, key=lambda one: one[2], default=None)
        room = self.used + ph + 1 <= self.size
        if shelf is None or room and shelf[2] > ph * 1.4 + 3:
            assert room, "texture full"
            shelf = [0, self.used, ph + 1]
            self.shelves.append(shelf)
            self.used += ph + 1
        x0, y0 = shelf[0], shelf[1]
        shelf[0] += pw + 1
        for y in range(ph):
            for x in range(pw):
                made = self.look.pixel(style, x, y, pw, ph)
                if made:
                    self.skin[y0 + y][x0 + x] = (*made[0], 255)
                    if made[1]:
                        self.light[y0 + y][x0 + x] = (*made[0], 255)
        return x0, y0, pw, ph

    def cube(self, piece):
        style, origin, size, faces, pivot, rotation = piece
        uv = {}
        for side, (a, b) in SIDES.items():
            x, y, w, h = self.patch(faces.get(side, style), size[a], size[b])
            uv[side] = {"uv": [x, y], "uv_size": [w, h]}
        made = {"origin": [round(v, 3) for v in origin], "size": list(size), "uv": uv}
        if rotation:
            made.update(pivot=list(pivot), rotation=list(rotation))
        return made


def box(style, x, y, z, w, h, d, pivot=None, turn=None, **faces):
    """A piece centred on x and z that stands on y."""
    return style, (x - w / 2, y, z - d / 2), (w, h, d), faces, pivot or (x, y, z), turn


def around(count, make):
    return [make(360 * i / count, math.cos(math.tau * i / count), math.sin(math.tau * i / count)) for i in range(count)]


# ---------- the body that all of them share ----------
PIVOTS = {
    "root": (None, 0, 0, 0), "cuerpo": ("root", 0, 15, 0), "torso": ("cuerpo", 0, 15, 0), "cabeza": ("torso", 0, 27, 0),
    "brazo_d": ("torso", -5.4, 25.6, 0), "antebrazo_d": ("brazo_d", -5.8, 20, 0), "arma": ("antebrazo_d", -5.8, 14.6, 0),
    "brazo_i": ("torso", 5.4, 25.6, 0), "antebrazo_i": ("brazo_i", 5.8, 20, 0),
    "pierna_d": ("cuerpo", -2.1, 15, 0), "espinilla_d": ("pierna_d", -2.1, 8, 0),
    "pierna_i": ("cuerpo", 2.1, 15, 0), "espinilla_i": ("pierna_i", 2.1, 8, 0),
    "falda_f": ("cuerpo", 0, 15.5, -2.2), "falda_t": ("cuerpo", 0, 15.5, 2.2),
    "capa": ("torso", 0, 26.4, 2.4), "capa_baja": ("capa", 0, 15, 2.8), "aura": ("root", 0, 20, 0),
}
GRIP = PIVOTS["arma"][1:]


def body(chest, arm, leg, waist=None, skin="skin", face="face", bulk=1.0, head=7.6):
    waist = waist or chest
    w = 8.4 * bulk
    parts = {
        "torso": [box(chest, 0, 19.5, 0, w, 7, 4.6 * bulk), box(waist, 0, 15, 0, w * .82, 4.7, 4 * bulk)],
        "cabeza": [box(skin, 0, 27.3, 0, head, head, head, north=face), box(skin, 0, 26.3, 0, 3, 1.4, 3)],
    }
    for side, x in (("d", -1), ("i", 1)):
        size = 3.2 * bulk
        parts["brazo_" + side] = [box(arm, x * 5.8, 20, 0, size, 6.4, size)]
        parts["antebrazo_" + side] = [box(arm, x * 5.8, 15.4, 0, size * .94, 4.8, size * .94), box(skin, x * 5.8, 13.4, 0, size * .82, 2.2, size * .82)]
        parts["pierna_" + side] = [box(leg, x * 2.1, 7.8, 0, 3.7, 7.4, 3.8)]
        parts["espinilla_" + side] = [box(leg, x * 2.1, 0, 0, 3.5, 8, 3.6), box(leg, x * 2.1, 0, -.9, 3.7, 2.2, 5)]
    return parts


def add(parts, **extra):
    for bone, pieces in extra.items():
        parts.setdefault(bone, []).extend(pieces)
    return parts


def gown(style, length, flare=1.0):
    """Four panels that hide the legs; the front and the back ones move."""
    low = 15.8 - length
    return {
        "falda_f": [box(style, 0, low, -2.5, 8.2 * flare, length, .5, (0, 15.5, -2.4), (-7 * flare, 0, 0))],
        "falda_t": [box(style, 0, low, 2.6, 8.2 * flare, length, .5, (0, 15.5, 2.4), (9 * flare, 0, 0))],
        "cuerpo": [box(style, side * 3.9, low, 0, .5, length, 5.6 * flare, (side * 3.8, 15.5, 0), (0, 0, side * 7 * flare)) for side in (-1, 1)],
    }


def cape(style, width=8.6, tail=12.0):
    return {"capa": [box(style, 0, 15, 2.8, width, 11.4, .5)], "capa_baja": [box(style, 0, 15 - tail, 2.8, width * 1.08, tail, .4)]}


def pads(style, size=4.6, lift=24.4):
    return {"brazo_" + side: [box(style, x * 6.1, lift, 0, size, 2.6, size + .4, (x * 5.4, lift, 0), (0, 0, x * -12))] for side, x in (("d", -1), ("i", 1))}


def spike(style, x, y, z, w, h, turn):
    return box(style, x, y, z, w, h, w, (x, y, z), turn)


# ---------- the wardrobe of each one, with its weapon: the grip is at zero and it points up ----------
def ignar():
    look = Look(1, skin=0x3A2620, lava=0x3B2A2A, metal=0x57413C, cloth=0x7A1E12, trim=0xE0782A, glow=0xFF7A1E, torn=0x8A2414)
    parts = body("lava", "lava", "lava", "plate:metal", bulk=1.08)
    add(parts, **cape("torn", 9.4, 13), **pads("plate:metal", 5.2))
    add(parts, falda_f=[box("torn", 0, 6.5, -2.5, 5, 9, .5)], falda_t=[box("torn", 0, 5.5, 2.4, 7, 10, .5)],
        torso=[box("core:glow", 0, 21.6, -2.4, 2.6, 2.6, .8, (0, 22.9, -2.4), (0, 0, 45))],
        cabeza=[box("plate:metal", 0, 32.4, 0, 8.4, 2, 8.4)] + around(9, lambda a, c, s: spike("glow", c * 3.7, 34, s * 3.7, 1.3, 3.6 + (a % 80) / 26, (s * 14, 0, -c * 14))),
        brazo_d=[spike("lava", -7.2, 26, 0, 1.4, 4, (0, 0, 28))], brazo_i=[spike("lava", 7.2, 26, 0, 1.4, 4, (0, 0, -28))])
    weapon = [box("cloth", 0, -5, 0, 1.2, 9, 1.2), box("metal", 0, -6.6, 0, 2.2, 1.8, 2.2), box("metal", 0, 3.8, 0, 8.4, 1.6, 2.2), box("core:glow", 0, 3.6, 0, 2.2, 2.2, 2.6),
              box("lava", 0, 5.4, 0, 4, 19, 1), box("glow", 2.15, 6.5, 0, .5, 17, .6), box("glow", -2.15, 6.5, 0, .5, 17, .6),
              box("lava", 0, 22.8, 0, 2.9, 2.9, .98, (0, 24.25, 0), (0, 0, 45))]
    return look, parts, weapon, 28


def cefira():
    look = Look(2, skin=0xE9D9C8, cloth=0x3FA58C, trim=0xE9D68C, metal=0xC9D8D2, hair=0xDDF2EA, glow=0x8CFFD8, leaf=0xF2FBF6)
    parts = body("cloth", "skin", "cloth", "plate:metal", bulk=.9, head=7.2)
    add(parts, **gown("cloth", 12.5, .95))
    add(parts, capa=[box("hair", 0, 17, 3, 6.4, 13, 1.2)], capa_baja=[box("hair", 0, 6, 3, 5, 9.4, .9)],
        cabeza=[box("hair", 0, 31.8, .3, 7.8, 3, 7.8), box("hair", 0, 27.4, 3.5, 7.7, 6, 1.2), box("metal", 0, 31.4, -3.5, 7.9, .8, 1),
                box("core:glow", 0, 31, -3.9, 1.3, 1.6, .5)]
        + [box("leaf", x * (4.2 + i * .5), 30.2 + i * 1.4, .4 + i, .4, 1.4, 5.5 - i, (x * 4.2, 30.5, 0), (24, x * 26, 0)) for x in (-1, 1) for i in range(3)],
        torso=[box("leaf", x * (4 + i * 2.3), 21 - i * 2.2, 3.4, 2.1, 9.5 - i, .4, (x * 3, 24, 3.2), (12, x * -16, x * -(38 + i * 15))) for x in (-1, 1) for i in range(4)],
        brazo_d=[box("metal", -5.8, 24.6, 0, 3.6, 1.8, 3.6)], brazo_i=[box("metal", 5.8, 24.6, 0, 3.6, 1.8, 3.6)])
    blade = lambda y, s: [box("metal", 1, y, 0, 2.6, 9, .6), box("glow", 2.5, y + .5, 0, .6, 8, .4), box("metal", 1, y + (8 if s > 0 else -1), 0, 2, 2, .58, (1, y + (9 if s > 0 else 0), 0), (0, 0, 45))]
    weapon = [box("cloth", 0, -9, 0, 1, 20, 1), box("trim", 0, 10.4, 0, 2, 1.4, 1.6), box("trim", 0, -10, 0, 2, 1.4, 1.6), *blade(11.6, 1), *blade(-14.6, -1)]
    return look, parts, weapon, 10


def tectus():
    look = Look(3, skin=0x7D7467, rock=0x857B6C, moss=0x5E7F3C, metal=0x6A6258, trim=0xC9923E, glow=0xFFB347, cloth=0x6B4A2C)
    parts = body("rock", "rock", "rock", "rock", "rock", bulk=1.32, head=6.6)
    add(parts, torso=[box("rock", 0, 22.4, .6, 13.4, 5, 7.4), box("core:glow", 0, 20.6, -3.1, 3, 3, .9, (0, 22.1, -3.1), (0, 0, 45)), spike("rock", -3, 26.6, 2.4, 3, 4.6, (-22, 0, 14)), spike("rock", 3.4, 26.4, 2.6, 2.6, 3.6, (-26, 0, -18))],
        brazo_d=[box("rock", -7, 23, 0, 6, 5.4, 6.4), spike("glow", -8.2, 28, 0, 1.5, 3, (0, 0, 18))], brazo_i=[box("rock", 7, 23, 0, 6, 5.4, 6.4), spike("glow", 8.2, 28, 0, 1.5, 3, (0, 0, -18))],
        antebrazo_d=[box("rock", -5.9, 14.6, 0, 5, 5, 5)], antebrazo_i=[box("rock", 5.9, 14.6, 0, 5, 5, 5)],
        falda_f=[box("cloth", 0, 7.5, -2.9, 5, 8.4, .5)], falda_t=[box("cloth", 0, 7.5, 2.9, 6, 8.4, .5)],
        cabeza=[box("rock", 0, 32.6, 0, 7.4, 2, 7.4), box("rock", 0, 27, -3.4, 4.6, 2.2, 1.2)])
    weapon = [box("cloth", 0, -10, 0, 1.6, 26, 1.6), box("metal", 0, -11.4, 0, 2.6, 2, 2.6), box("rock", 0, 14, 0, 12, 8.4, 8), box("trim", 4.4, 13.8, 0, 1.4, 8.8, 8.4), box("trim", -4.4, 13.8, 0, 1.4, 8.8, 8.4),
              box("core:glow", 0, 16.6, 0, 3.2, 3.2, 8.6)]
    return look, parts, weapon, 18


def nerea():
    look = Look(4, skin=0x8CC7D6, scale=0x1F7F9C, cloth=0x155A78, trim=0xE6C66E, metal=0xD8B55C, glow=0x5CF2FF, leaf=0x46C9C4, hair=0x174E78)
    parts = body("scale", "skin", "scale", "scale", bulk=.94, head=7.2)
    add(parts, **gown("scale", 14.6, 1.05))
    add(parts, capa=[box("hair", 0, 16, 3, 7, 13.5, 1.3)], capa_baja=[box("hair", 0, 7, 3, 6, 8.4, 1)],
        cabeza=[box("hair", 0, 32, .3, 7.7, 2.4, 7.7), box("hair", 0, 27, 3.5, 7.6, 6, 1.2), box("metal", 0, 32.6, -.2, 8, .9, 8), box("core:glow", 0, 32.4, -4.2, 1.4, 1.6, .5)]
        + [box("leaf", i * 2.1, 33, -.2 + abs(i) * .7, .5, 6.4 - abs(i) * 1.3, 2.4, (i * 2.1, 33, 0), (-10, 0, -i * 12)) for i in range(-2, 3)]
        + [box("leaf", x * 4.5, 28.4, .6, .4, 4, 3.6, (x * 3.8, 29, 0), (0, x * 32, 0)) for x in (-1, 1)],
        antebrazo_d=[box("leaf", -7.6, 15.6, .6, .4, 5, 3)], antebrazo_i=[box("leaf", 7.6, 15.6, .6, .4, 5, 3)],
        torso=[box("metal", 0, 25.4, 0, 8.4, 1, 5)])
    add(parts, **pads("metal", 4.2, 24.6))
    weapon = [box("cloth", 0, -14, 0, 1.1, 30, 1.1), box("metal", 0, -15.4, 0, 1.8, 2, 1.8), box("metal", 0, 15.4, 0, 8.6, 1.4, 1.4), box("core:glow", 0, 14.4, 0, 2.2, 2.2, 1.9),
              box("metal", 0, 16.6, 0, 1.2, 8, 1), box("metal", 3.7, 16.6, 0, 1.1, 6, 1), box("metal", -3.7, 16.6, 0, 1.1, 6, 1),
              box("glow", 0, 24.2, 0, 1.4, 1.4, .8, (0, 24.9, 0), (0, 0, 45)), box("glow", 3.7, 22.2, 0, 1.3, 1.3, .8, (3.7, 22.85, 0), (0, 0, 45)), box("glow", -3.7, 22.2, 0, 1.3, 1.3, .8, (-3.7, 22.85, 0), (0, 0, 45))]
    return look, parts, weapon, 6


def volkar():
    look = Look(5, skin=0x2A1A1E, plate=0x7E1220, metal=0x9C1B2A, cloth=0x26161C, trim=0xE8B34A, glow=0xFF4A5E, torn=0x5A0E18)
    parts = body("plate", "plate", "cloth", "plate", bulk=1.02)
    add(parts, **cape("torn", 8.8, 13), **pads("plate", 5))
    bolt = lambda x: [box("glow", x * 3.6, 34.4, -1, 1, 4, 1, (x * 3.6, 34.4, -1), (0, 0, -x * 34)), box("glow", x * 6.4, 36.4, -1, 1, 4.6, 1, (x * 6.4, 36.6, -1), (0, 0, x * 16)),
                      box("glow", x * 5.4, 40.2, -1, .9, 3.6, .9, (x * 5.4, 40.4, -1), (0, 0, -x * 34))]
    add(parts, cabeza=[box("plate", 0, 32, 0, 8.4, 3.2, 8.4), box("plate", 0, 27, 3.4, 8.4, 6, 1.8), box("metal", 0, 27, -3.7, 5.6, 2.6, 1), *bolt(1), *bolt(-1), box("trim", 0, 33, -4.2, 2, 3.4, .6)],
        torso=[box("core:glow", 0, 21.4, -2.5, 1.2, 4.6, .6, (0, 23, -2.5), (0, 0, 24))],
        falda_f=[box("plate", x * 2.4, 9, -2.6, 3.6, 7, .7, (x * 2.4, 15.6, -2.4), (-6, 0, x * 5)) for x in (-1, 1)], falda_t=[box("plate", 0, 8, 2.6, 8, 8, .7)])
    weapon = [box("cloth", 0, -16, 0, 1.1, 33, 1.1), box("trim", 0, 15.4, 0, 3, 1.4, 1.8), box("metal", 0, 16.8, 0, 2.6, 6, .9), box("metal", 0, 21.4, 0, 1.9, 1.9, .88, (0, 22.8, 0), (0, 0, 45)),
              box("glow", 1.9, 17.6, 0, .7, 6, .5, (1.9, 17.6, 0), (0, 0, -22.5)), box("glow", -1.9, 17.6, 0, .7, 6, .5, (-1.9, 17.6, 0), (0, 0, 22.5)), box("glow", 0, 17.4, 0, .6, 5, 1.1), box("trim", 0, -17, 0, 1.7, 1.6, 1.7)]
    return look, parts, weapon, 4


def sylvara():
    look = Look(6, skin=0x9C7C54, bark=0x5E432B, leaf=0x4F8F33, moss=0x7FB04A, glow=0xB6FF5E, trim=0xE87BA6, cloth=0x3E6B2A, hair=0x3C6E2B, petal=0xE8638F)
    parts = body("bark", "bark", "bark", "leaf", bulk=.94, head=7.2)
    add(parts, **gown("leaf", 13, 1.1), **pads("leaf", 5, 24.2))
    horn = lambda x: [box("bark", x * 2.8, 33.6, 0, 1.2, 5, 1.2, (x * 2.8, 33.6, 0), (0, 0, -x * 26)), box("bark", x * 5, 37.6, 0, 1, 5.4, 1, (x * 5, 37.6, 0), (-12, 0, -x * 8)),
                      box("bark", x * 4.6, 37, -.4, .8, 4, .8, (x * 4.6, 37, 0), (30, 0, x * 34)), box("bark", x * 5.8, 40, 0, .8, 3.4, .8, (x * 5.8, 40, 0), (0, 0, -x * 52)), box("leaf", x * 7.4, 41, 0, 2.6, 2, .5)]
    add(parts, cabeza=[box("hair", 0, 32, .3, 7.8, 2.6, 7.8), box("hair", 0, 26, 3.5, 7.6, 7, 1.3), *horn(1), *horn(-1), box("petal", 2.8, 32.6, -3.6, 2.4, 2.4, .8), box("core:glow", 2.8, 33.3, -4, 1, 1, .5)],
        capa=[box("leaf", 0, 15, 3, 7.4, 12, .8)], capa_baja=[box("leaf", 0, 5, 3, 8.4, 10.4, .6)], torso=[box("petal", 0, 23.6, -2.3, 2.8, 2.4, .6), box("core:glow", 0, 24.2, -2.6, 1.1, 1.1, .5)])
    weapon = [box("bark", 0, -14, 0, 1.3, 27, 1.3), box("bark", 1.4, 11.5, 0, 1, 6, 1, (1.4, 11.5, 0), (0, 0, -22.5)), box("bark", -1.4, 11.5, 0, 1, 6, 1, (-1.4, 11.5, 0), (0, 0, 22.5)),
              box("bark", 3, 16.4, 0, .9, 5, .9, (3, 16.4, 0), (0, 0, 22.5)), box("bark", -3, 16.4, 0, .9, 5, .9, (-3, 16.4, 0), (0, 0, -22.5)), box("core:glow", 0, 16, 0, 2.8, 2.8, 2.8, (0, 17.4, 0), (0, 45, 0)),
              box("petal", 0, 14.6, 0, 4.6, 1, 4.6), box("leaf", 1.6, 6, 0, 2.4, 1.6, .5), box("leaf", -1.6, 1.6, 0, 2.4, 1.6, .5)]
    return look, parts, weapon, 4


def hiela():
    look = Look(7, skin=0xD8E8F4, cloth=0xBFDDF2, ice=0x8ACBF2, trim=0xF4FBFF, metal=0xA9C8E2, glow=0x9BE8FF, hair=0xF1F6FB)
    parts = body("cloth", "cloth", "cloth", "plate:metal", bulk=.9, head=7.2)
    add(parts, **gown("cloth", 15.4, 1.15), **cape("cloth", 8.4, 14))
    add(parts, cabeza=[box("hair", 0, 32, .3, 7.7, 2.4, 7.7), box("hair", 0, 25, 3.5, 7.4, 8, 1.4), box("ice", 0, 32.6, -.1, 8, 1, 8)]
        + [spike("ice", math.sin(math.radians(a)) * 3.8, 33.2, -math.cos(math.radians(a)) * 3.8, 1.2, 7.5 - abs(a) / 24, (math.cos(math.radians(a)) * 9, 0, -math.sin(math.radians(a)) * 16)) for a in (-120, -80, -40, 0, 40, 80, 120)],
        brazo_d=[spike("ice", -6.4 - i, 25.6, i - 1, 1.3, 4.4 - i * .6, (0, 0, 22 + i * 18)) for i in range(3)], brazo_i=[spike("ice", 6.4 + i, 25.6, i - 1, 1.3, 4.4 - i * .6, (0, 0, -22 - i * 18)) for i in range(3)],
        torso=[box("core:glow", 0, 22.2, -2.3, 1.8, 1.8, .6, (0, 23.1, -2.3), (0, 0, 45))],
        aura=around(6, lambda a, c, s: spike("ice", c * 12, 12 + (a % 100) / 12, s * 12, .9, 3, (20, a, 20))))
    weapon = [box("metal", 0, -13, 0, 1, 24, 1), box("trim", 0, 9.8, 0, 2.6, 1.6, 2.6), box("ice", 0, 11, 0, 2.4, 9, 2.4), box("ice", 0, 20, 0, 1.6, 6, 1.6), box("ice", 0, 25.6, 0, .8, 2.8, .8),
              box("ice", 1.6, 10.4, 0, 1, 6, 1, (1.6, 10.4, 0), (0, 0, -22.5)), box("ice", -1.6, 10.4, 0, 1, 6, 1, (-1.6, 10.4, 0), (0, 0, 22.5)), box("ice", 0, -15.4, 0, 1.4, 3, 1.4)]
    return look, parts, weapon, 4


def umbra():
    look = Look(8, skin=0x3A2E4A, cloth=0x231A33, trim=0x7A4FB8, metal=0x514463, glow=0xB46BFF, torn=0x1B1428)
    parts = body("cloth", "cloth", "cloth", "plate:metal", face="void", bulk=.94)
    add(parts, **gown("torn", 15, 1.15), **cape("torn", 9, 14))
    add(parts, cabeza=[box("cloth", 0, 34, .3, 9, 1.4, 9), box("cloth", 4.2, 26.8, .2, 1, 8, 8.8), box("cloth", -4.2, 26.8, .2, 1, 8, 8.8), box("cloth", 0, 26.8, 4.2, 9, 8, 1), box("cloth", 0, 35, 2.4, 5, 1.6, 5, (0, 35, 2.4), (-18, 0, 0)),
                      box("disc", 0, 25.4, 6.4, 13, 13, .4)],
        brazo_d=[box("torn", -5.8, 14, 0, 4.4, 8, 4.4)], brazo_i=[box("torn", 5.8, 14, 0, 4.4, 8, 4.4)])
    weapon = [box("metal", 0, -16, 0, 1.1, 34, 1.1), box("trim", 0, 15.6, 0, 2.2, 2.6, 2), box("metal", -4, 16.6, 0, 8, 2.8, .8), box("metal", -9.4, 16.9, 0, 5, 2.2, .7, (-7.4, 18, 0), (0, 0, 22.5)), box("metal", -13.4, 15.6, 0, 5, 1.6, .6, (-11.3, 16.4, 0), (0, 0, 45)),
              box("glow", -4, 16.2, 0, 8, .5, .5), box("glow", -9.4, 16.5, 0, 5, .5, .5, (-7.4, 18, 0), (0, 0, 22.5)), box("core:glow", 0, 16.2, 0, 1.4, 1.4, 2.4), box("trim", 0, -17, 0, 1.8, 1.6, 1.8)]
    return look, parts, weapon, 8


def astrael():
    look = Look(9, skin=0x2B2450, stars=0x161238, cloth=0x2A2060, trim=0xE8D9A0, metal=0xCFC4F2, glow=0x9C7BFF, core=0xFFE9A8)
    parts = body("stars", "stars", "stars", "plate:metal", face="void", bulk=.94)
    add(parts, **gown("stars", 15.4, 1.1), **cape("stars", 9.2, 14))
    add(parts, cabeza=[box("stars", 0, 34, .2, 8.8, 1.4, 8.8), box("stars", 4.1, 26.8, .2, 1, 8, 8.4), box("stars", -4.1, 26.8, .2, 1, 8, 8.4), box("stars", 0, 26.8, 4, 9, 8, 1), box("metal", 0, 33, -4.2, 9.2, .8, .6), box("core", 0, 34.4, -4.4, 2.2, 2.2, .7, (0, 35.5, -4.4), (0, 0, 45))]
        + [box("metal", math.cos(a) * 7.4, 31 + math.sin(a) * 7.4, 5.4, 1, 3.4, .6, (math.cos(a) * 7.4, 31 + math.sin(a) * 7.4, 5.4), (0, 0, math.degrees(a) - 90 + 90)) for a in [math.tau * i / 12 for i in range(12)]],
        aura=around(7, lambda a, c, s: box("core", c * 11, 16 + (a * 3 % 130) / 11, s * 11, 1.3, 1.3, 1.3, (c * 11, 16 + (a * 3 % 130) / 11 + .65, s * 11), (45, a, 35))),
        brazo_d=[box("stars", -5.8, 14.2, 0, 4.4, 7.6, 4.4)], brazo_i=[box("stars", 5.8, 14.2, 0, 4.4, 7.6, 4.4)])
    star = [box("core", 0, 14.6, 0, 3, 3, 1.4), box("core", 0, 14.6, 0, 3, 3, 1.38, (0, 16.1, 0), (0, 0, 45)), box("core", 0, 18, 0, 1, 4, .8), box("core", 0, 10.4, 0, 1, 3.8, .8), box("core", 3.4, 15.6, 0, 3.8, 1, .8), box("core", -3.4, 15.6, 0, 3.8, 1, .8)]
    weapon = [box("metal", 0, -13, 0, 1.1, 24, 1.1), box("trim", 0, 9.4, 0, 2.4, 1.2, 2.4), *star, box("trim", 0, -14.2, 0, 2, 1.6, 2), box("metal", 5.6, 13, 0, .8, 6.2, .8), box("metal", -5.6, 13, 0, .8, 6.2, .8)]
    return look, parts, weapon, 6


def eon():
    look = Look(10, skin=0xC99A4A, metal=0xC58F3C, cloth=0x4A3220, trim=0xF0CC7A, glow=0xFFE08A, plate=0x8A5E2A, dark=0x2E2018)
    parts = body("cloth", "cloth", "cloth", "plate", bulk=.96, skin="metal", face="metal")
    add(parts, **gown("cloth", 14, 1.0), **cape("cloth", 8.6, 12))
    add(parts, cabeza=[box("dial", 0, 27.6, -4, 7, 7, .3), box("dark", 0, 34.8, 0, 10.4, .9, 10.4), box("dark", 0, 35.6, 0, 7, 6, 7), box("trim", 0, 35.7, 0, 7.3, 1.2, 7.3), box("glow", 0, 31, -4.3, .6, 2.6, .3), box("glow", .9, 30.8, -4.3, 2.2, .6, .3)],
        torso=[box("dial", 0, 20, -2.6, 5, 5, .4), box("dial", 0, 18.5, 5.6, 17, 17, .5), box("glow", 0, 27, 5.2, .8, 7, .3), box("glow", 2.4, 26.6, 5.2, 5, .8, .3)],
        **{"brazo_" + side: [box("metal", x * 6.4, 24, 0, 1.4, 5, 5, (x * 6.4, 26.5, 0), (turn, 0, 0)) for turn in (0, 45)] for side, x in (("d", -1), ("i", 1))},
        aura=around(4, lambda a, c, s: box("metal", c * 12, 14 + (a % 180) / 14, s * 12, 2.8, 2.8, .7, (c * 12, 15.4 + (a % 180) / 14, s * 12), (0, -a + 90, 45))))
    weapon = [box("dark", 0, -5, 0, 1.2, 8, 1.2), box("metal", 0, -6.8, 0, 2.4, 2.4, 1.2), box("metal", 0, 3, 0, 5, 5, 1, (0, 5.5, 0), (0, 0, 45)), box("dial", 0, 3.5, 0, 4, 4, 1.4), box("metal", 0, 8, 0, 1.6, 9, .8), box("metal", 0, 16.4, 0, 3.6, 3.6, .8, (0, 18.2, 0), (0, 0, 45)),
              box("glow", 0, 17.2, 0, 1.6, 1.6, 1.2), box("metal", 0, 20.4, 0, 1.4, 5, .7), box("glow", 0, 25.4, 0, .6, 2.2, .5), box("metal", 2.4, 1.6, 0, 3, 1, 1), box("metal", -2.4, 1.6, 0, 3, 1, 1)]
    return look, parts, weapon, 24


def magna():
    look = Look(11, skin=0x5C4A7E, plate=0x43345F, metal=0x8A6BB8, cloth=0x2C2145, trim=0xD9A566, glow=0xE07BFF, rock=0xB08A6A, moss=0x8F5FC0, stars=0x241A3E)
    parts = body("plate", "plate", "cloth", "plate", bulk=1.06)
    add(parts, **gown("cloth", 14, 1.05), **cape("stars", 9.6, 13), **pads("plate", 5.6))
    ring = lambda y, far, w, tilt: around(12, lambda a, c, s: box("trim", c * far, y + c * tilt, s * far, w, .6, w * 1.3, (c * far, y + c * tilt, s * far), (0, -a, 0)))
    add(parts, cabeza=[box("plate", 0, 32.6, 0, 8.4, 2.2, 8.4), *ring(37, 5, 1.6, 1.4), box("core:glow", 0, 36, 0, 3, 3, 3, (0, 37.5, 0), (45, 0, 35))],
        torso=[box("core:glow", 0, 21.4, -2.6, 2.4, 2.4, .7, (0, 22.6, -2.6), (0, 0, 45))])
    weapon = [box("cloth", 0, -9, 0, 1.4, 22, 1.4), box("trim", 0, -10.4, 0, 2.4, 2, 2.4), box("trim", 0, 12.4, 0, 2.6, 1.4, 2.6), box("rock", 0, 13.6, 0, 7, 7, 7), box("rock", 0, 15, 0, 8.2, 4.2, 4.2), box("rock", 0, 15, 0, 4.2, 4.2, 8.2), box("trim", 0, 16.6, 0, 13, .7, 5, (0, 17, 0), (0, 0, 22.5)),
              box("trim", 0, 16.6, 0, 5, .7, 13, (0, 17, 0), (0, 0, 22.5)), box("glow", 0, 20.4, 0, 2, 1, 2)]
    return look, parts, weapon, 16


MOONS = [("luna1", 0), ("luna2", 120), ("luna3", 240)]      # Only Magna has them; the game hides the ones she has lost.
GUARDIANS = {make.__name__: make for make in (ignar, cefira, tectus, nerea, volkar, sylvara, hiela, umbra, astrael, eon, magna)}


# ---------- clips ----------
def turn(axis, degrees):
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return {"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]], "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis]


def times(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def matrix(rotation):
    """GeckoLib mirrors x, so it turns the other way on the first two axes."""
    x, y, z = rotation
    return times(turn("z", z), times(turn("y", -y), turn("x", -x)))


def angles(m):
    return [-math.degrees(math.atan2(m[2][1], m[2][2])), math.degrees(math.asin(max(-1, min(1, m[2][0])))), math.degrees(math.atan2(m[1][0], m[0][0]))]


def sample(channel, t):
    if not channel:
        return [0, 0, 0]
    keys = sorted(channel, key=float)
    stamps = [float(k) for k in keys]
    i = bisect.bisect_right(stamps, t)
    if i == 0 or i == len(keys):
        return channel[keys[min(i, len(keys) - 1)]]["vector"]
    a, b = channel[keys[i - 1]]["vector"], channel[keys[i]]["vector"]
    k = (t - stamps[i - 1]) / (stamps[i] - stamps[i - 1])
    return [p + (q - p) * k for p, q in zip(a, b)]


def clip(length, loop, lean, **tracks):
    """Tracks are bone or bone__position or bone__scale. Lean is where the weapon points: tilt forwards and yaw, whatever the arm does."""
    moves = {}
    for name, keys in tracks.items():
        bone, _, kind = name.partition("__")
        moves.setdefault(bone, {})[kind or "rotation"] = {f"{t:.4f}": {"vector": list(v)} for t, v in sorted(keys.items())}
    # Cloth behind the body swings backwards, and never higher than the level of the back.
    for bone in ("capa", "capa_baja", "falda_t"):
        for t, key in moves.get(bone, {}).get("rotation", {}).items():
            bend = sample(moves.get("torso", {}).get("rotation"), float(t))[0] if bone == "capa" else 0
            key["vector"][0] = round(max(2 if bone == "capa" else 0, min(-key["vector"][0], 58 - bend)), 2)
    made = {"loop": loop or "hold_on_last_frame", "animation_length": length, "bones": moves}
    if lean:
        path = {str(t): {"vector": [v[0], v[1], 0]} for t, v in lean.items()}
        keys, before, steps = {}, None, max(4, round(length * 20))
        for i in range(steps + 1):
            t = length * i / steps
            hand = [[1, 0, 0], [0, 1, 0], [0, 0, 1]]
            for bone in ("root", "cuerpo", "torso", "brazo_d", "antebrazo_d"):
                hand = times(hand, matrix(sample(moves.get(bone, {}).get("rotation"), t)))
            back = [[hand[b][a] for b in range(3)] for a in range(3)]
            tilt, yaw, _ = sample(path, t)
            now = angles(times(back, matrix([tilt, yaw, 0])))
            if before:
                now = [v + 360 * round((p - v) / 360) for v, p in zip(now, before)]
            keys[f"{t:.4f}"] = {"vector": [round(v, 2) for v in now]}
            before = now
        moves["arma"] = {"rotation": keys}
    return made


def clips(rest, floats):
    """Rest is the tilt of the weapon while nothing happens: a staff stands and a sword points ahead."""
    r = (rest, 0)
    arm, fore = [-14, 0, 5], [-22, 0, 0]                    # Where the arms wait.
    left, lfore = [-6, 0, -7], [-16, 0, 0]
    sway = lambda a, b, end: {0: [a, 0, 0], end / 2: [b, 0, 0], end: [a, 0, 0]}
    lift = lambda y, end: {0: [0, 0, 0], end / 2: [0, y, 0], end: [0, 0, 0]}
    hang = {"pierna_d": {0: [10, 0, 0]}, "espinilla_d": {0: [16, 0, 0]}, "pierna_i": {0: [18, 0, 0]}, "espinilla_i": {0: [24, 0, 0]}} if floats else {}
    bob = {"root__position": {0: [0, 1.6, 0], 1.5: [0, 3, 0], 3: [0, 1.6, 0]}} if floats else {}
    guard = {"pierna_d": {0: [-9, 0, 2]}, "espinilla_d": {0: [12, 0, 0]}, "pierna_i": {0: [9, 0, -2]}, "espinilla_i": {0: [6, 0, 0]}} if not floats else hang
    up = 1.6 if floats else 0
    still = {"root__position": {0: [0, up, 0]}}
    out = {
        "idle": clip(3, True, {0: r, 1.5: (rest + 3, 0), 3: r}, torso=sway(2, 5, 3), cabeza=sway(-2, -5, 3), brazo_d={0: arm, 1.5: [-17, 0, 7], 3: arm}, antebrazo_d={0: fore}, brazo_i={0: left, 1.5: [-8, 0, -9], 3: left},
                     antebrazo_i={0: lfore}, capa=sway(-3, -7, 3), capa_baja=sway(-3, -9, 3), falda_f=sway(0, 2, 3), falda_t=sway(-1, -4, 3), **guard, **bob),
        "walk": clip(.9, True, {0: r, .45: (rest + 4, 0), .9: r}, torso={0: [8, 5, 0], .45: [8, -5, 0], .9: [8, 5, 0]}, cabeza={0: [-7, -4, 0], .45: [-7, 4, 0], .9: [-7, -4, 0]}, cuerpo__position={0: [0, -.4, 0], .22: [0, .5, 0], .45: [0, -.4, 0], .67: [0, .5, 0], .9: [0, -.4, 0]},
                     pierna_d={0: [-32, 0, 0], .45: [28, 0, 0], .9: [-32, 0, 0]}, espinilla_d={0: [8, 0, 0], .22: [6, 0, 0], .45: [20, 0, 0], .67: [52, 0, 0], .9: [8, 0, 0]}, pierna_i={0: [28, 0, 0], .45: [-32, 0, 0], .9: [28, 0, 0]},
                     espinilla_i={0: [20, 0, 0], .22: [52, 0, 0], .45: [8, 0, 0], .67: [6, 0, 0], .9: [20, 0, 0]}, brazo_d={0: [4, 0, 6], .45: [-30, 0, 6], .9: [4, 0, 6]}, antebrazo_d={0: fore}, brazo_i={0: [-28, 0, -7], .45: [20, 0, -7], .9: [-28, 0, -7]},
                     antebrazo_i={0: lfore}, capa=sway(-14, -20, .9), capa_baja=sway(-10, -20, .9), falda_f=sway(-12, -4, .9), falda_t=sway(-8, -16, .9)),
        "glide": clip(1.6, True, {0: (rest + 10, 0), .8: (rest + 15, 0), 1.6: (rest + 10, 0)}, root__position={0: [0, 2.4, 0], .8: [0, 3.4, 0], 1.6: [0, 2.4, 0]}, torso=sway(14, 17, 1.6), cabeza=sway(-12, -14, 1.6), brazo_d={0: [6, 0, 12]}, antebrazo_d={0: fore},
                      brazo_i={0: [16, 0, -16], .8: [20, 0, -20], 1.6: [16, 0, -16]}, antebrazo_i={0: lfore}, pierna_d={0: [26, 0, 0]}, espinilla_d={0: [22, 0, 0]}, pierna_i={0: [34, 0, 0]}, espinilla_i={0: [30, 0, 0]}, capa=sway(-26, -34, 1.6), capa_baja=sway(-12, -24, 1.6), falda_f=sway(14, 20, 1.6), falda_t=sway(-18, -26, 1.6)),
        "aura": clip(9, True, None, aura={0: [0, 0, 0], 9: [0, 360, 0]}),
        "enter": clip(2.2, False, {0: (150, 0), .9: (150, 0), 1.5: (0, 0), 1.9: (0, 0), 2.2: r}, root__scale={0: [.05, .05, .05], .35: [1.06, 1.06, 1.06], .5: [1, 1, 1]}, root__position={0: [0, -5.5, 0], .9: [0, -5.5, 0], 1.3: [0, up, 0], 2.2: [0, up, 0]},
                      torso={0: [38, 0, 0], .9: [36, 0, 0], 1.5: [-12, 0, 0], 1.9: [-10, 0, 0], 2.2: [2, 0, 0]}, cabeza={0: [26, 0, 0], .9: [24, 0, 0], 1.5: [-10, 0, 0], 2.2: [-2, 0, 0]}, brazo_d={0: [-34, 0, 8], .9: [-34, 0, 8], 1.5: [-158, 0, 8], 1.9: [-154, 0, 8], 2.2: arm}, antebrazo_d={0: [-30, 0, 0], 1.5: [-6, 0, 0], 2.2: fore},
                      brazo_i={0: [-22, 0, -8], .9: [-22, 0, -8], 1.5: [10, 0, -32], 2.2: left}, antebrazo_i={0: [-50, 0, 0], 1.5: [-10, 0, 0], 2.2: lfore}, pierna_d={0: [-74, 0, 0], .9: [-74, 0, 0], 1.3: [-6, 0, 2]}, espinilla_d={0: [84, 0, 0], .9: [84, 0, 0], 1.3: [8, 0, 0]},
                      pierna_i={0: [8, 0, 0], .9: [8, 0, 0], 1.3: [6, 0, -2]}, espinilla_i={0: [78, 0, 0], .9: [78, 0, 0], 1.3: [6, 0, 0]}, capa={0: [-4, 0, 0], 1.5: [-26, 0, 0], 2.2: [-3, 0, 0]}, falda_f={0: [-40, 0, 0], .9: [-40, 0, 0], 1.3: [0, 0, 0]}),
        "slash": clip(.9, False, {0: r, .28: (70, 115), .38: (86, 80), .45: (92, 0), .54: (92, -85), .7: (80, -100), .9: r}, **still, torso={0: [2, 0, 0], .28: [4, 44, 0], .45: [14, -8, 0], .54: [12, -40, 0], .7: [8, -40, 0], .9: [2, 0, 0]}, cabeza={0: [0, 0, 0], .28: [0, -36, 0], .54: [-6, 30, 0], .9: [0, 0, 0]},
                      brazo_d={0: arm, .28: [-66, 0, 52], .45: [-84, 0, 6], .54: [-80, 0, -34], .7: [-70, 0, -34], .9: arm}, antebrazo_d={0: fore, .28: [-46, 0, 0], .45: [-6, 0, 0], .7: [-12, 0, 0], .9: fore}, brazo_i={0: left, .28: [-40, 0, -14], .54: [26, 0, -36], .9: left}, antebrazo_i={0: lfore, .28: [-50, 0, 0], .9: lfore},
                      pierna_d={0: [-9, 0, 2], .28: [14, 0, 2], .5: [-28, 0, 2], .9: [-9, 0, 2]}, espinilla_d={0: [12, 0, 0], .5: [26, 0, 0], .9: [12, 0, 0]}, pierna_i={0: [9, 0, -2], .5: [24, 0, -2], .9: [9, 0, -2]}, espinilla_i={0: [6, 0, 0]}, capa={0: [-5, 0, 0], .45: [-26, 0, 0], .9: [-5, 0, 0]}, falda_t={0: [0, 0, 0], .45: [-14, 0, 0], .9: [0, 0, 0]}),
        "backhand": clip(.9, False, {0: (80, -100), .26: (76, -118), .38: (88, -80), .45: (92, 0), .54: (92, 85), .7: (80, 100), .9: r}, **still, torso={0: [8, -40, 0], .26: [6, -50, 0], .45: [12, 6, 0], .54: [10, 38, 0], .7: [8, 38, 0], .9: [2, 0, 0]}, cabeza={0: [-4, 30, 0], .26: [0, 38, 0], .54: [-4, -30, 0], .9: [0, 0, 0]},
                         brazo_d={0: [-70, 0, -34], .26: [-76, 0, -42], .45: [-84, 0, 4], .54: [-78, 0, 44], .7: [-66, 0, 46], .9: arm}, antebrazo_d={0: [-12, 0, 0], .26: [-40, 0, 0], .45: [-6, 0, 0], .9: fore}, brazo_i={0: [26, 0, -36], .54: [-36, 0, -20], .9: left}, antebrazo_i={0: lfore}, pierna_d={0: [-20, 0, 2], .5: [16, 0, 2], .9: [-9, 0, 2]},
                         espinilla_d={0: [20, 0, 0], .9: [12, 0, 0]}, pierna_i={0: [20, 0, -2], .5: [-26, 0, -2], .9: [9, 0, -2]}, espinilla_i={0: [6, 0, 0], .5: [24, 0, 0], .9: [6, 0, 0]}, capa={0: [-10, 0, 0], .45: [-26, 0, 0], .9: [-5, 0, 0]}),
        "slam": clip(1.3, False, {0: r, .42: (-50, 0), .52: (-56, 0), .7: (104, 0), 1.1: (104, 0), 1.3: (100, 0)}, root__position={0: [0, up, 0], .5: [0, up + 2, 0], .7: [0, -2.6, 0], 1.3: [0, -2.6, 0]}, torso={0: [2, 0, 0], .42: [-22, 0, 0], .52: [-24, 0, 0], .7: [46, 0, 0], 1.3: [42, 0, 0]}, cabeza={0: [0, 0, 0], .5: [6, 0, 0], .7: [-28, 0, 0], 1.3: [-24, 0, 0]},
                     brazo_d={0: arm, .42: [-168, 0, 4], .52: [-172, 0, 4], .7: [-62, 0, -6], 1.3: [-58, 0, -6]}, antebrazo_d={0: fore, .42: [-26, 0, 0], .7: [-4, 0, 0]}, brazo_i={0: left, .42: [-164, 0, -4], .52: [-168, 0, -4], .7: [-58, 0, 16], 1.3: [-54, 0, 16]}, antebrazo_i={0: lfore, .42: [-30, 0, 0], .7: [-10, 0, 0]},
                     pierna_d={0: [-9, 0, 0], .5: [4, 0, 0], .7: [-46, 0, 4]}, espinilla_d={0: [12, 0, 0], .7: [48, 0, 0]}, pierna_i={0: [9, 0, 0], .7: [26, 0, -4]}, espinilla_i={0: [6, 0, 0], .7: [22, 0, 0]}, capa={0: [-5, 0, 0], .5: [-2, 0, 0], .7: [-40, 0, 0], 1.3: [-8, 0, 0]}, falda_f={0: [0, 0, 0], .7: [-26, 0, 0]}),
        "thrust": clip(1.0, False, {0: r, .34: (84, 14), .5: (90, 0), .78: (90, 0), 1.0: r}, **still, torso={0: [2, 0, 0], .34: [2, 38, 0], .5: [20, -24, 0], .78: [18, -22, 0], 1.0: [2, 0, 0]}, cabeza={0: [0, 0, 0], .34: [0, -34, 0], .5: [-16, 20, 0], 1.0: [0, 0, 0]}, brazo_d={0: arm, .34: [26, 0, 22], .5: [-88, 0, 0], .78: [-84, 0, 0], 1.0: arm},
                       antebrazo_d={0: fore, .34: [-92, 0, 0], .5: [0, 0, 0], .78: [-4, 0, 0], 1.0: fore}, brazo_i={0: left, .34: [-62, 0, -4], .5: [34, 0, -22], 1.0: left}, antebrazo_i={0: lfore}, pierna_d={0: [-9, 0, 0], .34: [12, 0, 0], .5: [30, 0, 0], .78: [28, 0, 0], 1.0: [-9, 0, 0]}, espinilla_d={0: [12, 0, 0], .5: [10, 0, 0]},
                       pierna_i={0: [9, 0, 0], .5: [-44, 0, 0], .78: [-42, 0, 0], 1.0: [9, 0, 0]}, espinilla_i={0: [6, 0, 0], .5: [40, 0, 0], .78: [38, 0, 0], 1.0: [6, 0, 0]}, capa={0: [-5, 0, 0], .5: [-44, 0, 0], 1.0: [-5, 0, 0]}, falda_t={0: [0, 0, 0], .5: [-26, 0, 0], 1.0: [0, 0, 0]}),
        "cast": clip(1.2, False, {0: r, .4: (-8, 0), .6: (12, 0), .9: (10, 0), 1.2: r}, **still, torso={0: [2, 0, 0], .4: [-8, -26, 0], .6: [12, 24, 0], .9: [10, 22, 0], 1.2: [2, 0, 0]}, cabeza={0: [0, 0, 0], .4: [2, 22, 0], .6: [-10, -20, 0], .9: [-8, -18, 0], 1.2: [0, 0, 0]}, brazo_d={0: arm, .4: [-52, 0, 26], .6: [-34, 0, 30], .9: [-34, 0, 30], 1.2: arm},
                     antebrazo_d={0: fore, .4: [-40, 0, 0], 1.2: fore}, brazo_i={0: left, .4: [-30, 0, -34], .6: [-94, 0, 4], .9: [-90, 0, 4], 1.2: left}, antebrazo_i={0: lfore, .4: [-96, 0, 0], .6: [-2, 0, 0], .9: [-4, 0, 0], 1.2: lfore}, **guard, capa={0: [-5, 0, 0], .6: [-24, 0, 0], 1.2: [-5, 0, 0]}),
        "raise": clip(1.7, False, {0: r, .5: (0, 0), .9: (-4, 0), 1.4: (-4, 0), 1.7: (0, 0)}, root__position={0: [0, up, 0], .5: [0, up - .8, 0], .9: [0, up + 2.4, 0], 1.7: [0, up + 2, 0]}, torso={0: [2, 0, 0], .5: [12, 0, 0], .9: [-14, 0, 0], 1.7: [-12, 0, 0]}, cabeza={0: [0, 0, 0], .5: [6, 0, 0], .9: [-24, 0, 0], 1.7: [-22, 0, 0]},
                      brazo_d={0: arm, .5: [-46, 0, 10], .9: [-164, 0, 14], 1.7: [-160, 0, 14]}, antebrazo_d={0: fore, .5: [-60, 0, 0], .9: [-6, 0, 0]}, brazo_i={0: left, .5: [-46, 0, -10], .9: [-158, 0, -26], 1.7: [-154, 0, -26]}, antebrazo_i={0: lfore, .5: [-60, 0, 0], .9: [-8, 0, 0]}, **guard, capa={0: [-5, 0, 0], .9: [-28, 0, 0], 1.7: [-20, 0, 0]}, capa_baja={0: [-4, 0, 0], .9: [-22, 0, 0]}),
        "channel": clip(2, True, {0: (0, 0), 1: (3, 0), 2: (0, 0)}, root__position={0: [0, up + 1.4, 0], 1: [0, up + 2.8, 0], 2: [0, up + 1.4, 0]}, torso=sway(-7, -10, 2), cabeza=sway(-14, -18, 2), brazo_d={0: [-44, 0, 46], 1: [-50, 0, 54], 2: [-44, 0, 46]}, antebrazo_d={0: [-34, 0, 0]}, brazo_i={0: [-44, 0, -46], 1: [-50, 0, -54], 2: [-44, 0, -46]}, antebrazo_i={0: [-34, 0, 0]},
                        pierna_d={0: [4, 0, 2]}, espinilla_d={0: [18, 0, 0]}, pierna_i={0: [-8, 0, -2]}, espinilla_i={0: [28, 0, 0]}, capa=sway(-22, -30, 2), capa_baja=sway(-14, -26, 2), falda_f=sway(4, 10, 2), falda_t=sway(-8, -14, 2)),
        "leap": clip(1.6, False, {0: r, .28: (60, 0), .6: (-50, 0), 1.02: (-60, 0), 1.2: (108, 0), 1.6: (100, 0)}, root__position={0: [0, up, 0], .28: [0, -5, 0], .4: [0, 0, 0], 1.02: [0, 0, 0], 1.2: [0, -3.4, 0], 1.6: [0, -2, 0]}, torso={0: [2, 0, 0], .28: [36, 0, 0], .5: [-14, 0, 0], 1.02: [-26, 0, 0], 1.2: [50, 0, 0], 1.6: [36, 0, 0]}, cabeza={0: [0, 0, 0], .28: [-20, 0, 0], 1.02: [22, 0, 0], 1.2: [-30, 0, 0], 1.6: [-20, 0, 0]},
                     brazo_d={0: arm, .28: [30, 0, 14], .6: [-150, 0, 6], 1.02: [-174, 0, 4], 1.2: [-58, 0, -6], 1.6: [-50, 0, -4]}, antebrazo_d={0: fore, .6: [-26, 0, 0], 1.2: [-4, 0, 0]}, brazo_i={0: left, .28: [34, 0, -14], .6: [-146, 0, -6], 1.02: [-170, 0, -4], 1.2: [-54, 0, 14], 1.6: [-44, 0, 8]}, antebrazo_i={0: lfore, .6: [-30, 0, 0], 1.2: [-10, 0, 0]},
                     pierna_d={0: [-9, 0, 0], .28: [-70, 0, 0], .45: [10, 0, 0], .8: [-52, 0, 0], 1.2: [-58, 0, 4], 1.6: [-38, 0, 4]}, espinilla_d={0: [12, 0, 0], .28: [92, 0, 0], .45: [14, 0, 0], .8: [84, 0, 0], 1.2: [64, 0, 0], 1.6: [44, 0, 0]}, pierna_i={0: [9, 0, 0], .28: [-60, 0, 0], .45: [16, 0, 0], .8: [-30, 0, 0], 1.2: [24, 0, -4]}, espinilla_i={0: [6, 0, 0], .28: [88, 0, 0], .45: [10, 0, 0], .8: [70, 0, 0], 1.2: [36, 0, 0]},
                     capa={0: [-5, 0, 0], .28: [-10, 0, 0], .5: [-4, 0, 0], .9: [-70, 0, 0], 1.2: [-50, 0, 0], 1.6: [-8, 0, 0]}, falda_f={0: [0, 0, 0], .28: [-34, 0, 0], .45: [0, 0, 0], .8: [-30, 0, 0], 1.6: [-20, 0, 0]}),
        "stagger": clip(2, True, {0: (74, 20), 1: (80, 24), 2: (74, 20)}, root__position={0: [0, -2.6, 0], 1: [0, -3.2, 0], 2: [0, -2.6, 0]}, torso={0: [34, 0, 4], 1: [39, 0, -3], 2: [34, 0, 4]}, cabeza={0: [22, 0, 6], 1: [26, 0, -6], 2: [22, 0, 6]}, brazo_d={0: [-36, 0, 8], 1: [-41, 0, 10], 2: [-36, 0, 8]}, antebrazo_d={0: [-8, 0, 0]}, brazo_i={0: [-52, 0, 18], 1: [-56, 0, 20], 2: [-52, 0, 18]}, antebrazo_i={0: [-64, 0, 0]},
                        pierna_d={0: [-36, 0, 3]}, espinilla_d={0: [48, 0, 0]}, pierna_i={0: [6, 0, -3]}, espinilla_i={0: [30, 0, 0]}, capa=sway(-4, -8, 2), falda_f={0: [-22, 0, 0]}),
        "bow": clip(2.2, False, {0: r, .5: (0, 0), 1.6: (0, 0), 2.2: (0, 0)}, root__scale={0: [1, 1, 1], 1.85: [1, 1, 1], 2.15: [.05, 1.5, .05]}, torso={0: [2, 0, 0], .6: [40, 0, 0], 1.3: [40, 0, 0], 1.8: [0, 0, 0]}, cabeza={0: [0, 0, 0], .6: [16, 0, 0], 1.3: [16, 0, 0], 1.8: [-4, 0, 0]}, brazo_d={0: arm, .6: [-30, 0, 14], 1.3: [-30, 0, 14], 1.8: arm}, antebrazo_d={0: fore},
                    brazo_i={0: left, .6: [-46, 0, 26], 1.3: [-46, 0, 26], 1.8: left}, antebrazo_i={0: lfore, .6: [-78, 0, 0], 1.3: [-78, 0, 0], 1.8: lfore}, **guard, **still),
        "defeat": clip(2.8, False, {0: (40, 0), .7: (0, 0), 2.8: (0, 0)}, root__position={0: [0, 0, 0], .55: [0, -6.6, 0], 2.8: [0, -6.6, 0]}, root__scale={0: [1, 1, 1], 2.25: [1, 1, 1], 2.7: [.05, 1.6, .05]}, torso={0: [16, 0, 0], .55: [26, 0, 0], 1.4: [32, 0, 0], 2.8: [32, 0, 0]}, cabeza={0: [-10, 0, 0], .55: [14, 0, 0], 1.4: [32, 0, 0]},
                       brazo_d={0: arm, .55: [-62, 0, 6], 1.4: [-60, 0, 6]}, antebrazo_d={0: fore, .55: [-34, 0, 0]}, brazo_i={0: left, .55: [-20, 0, -6], 1.4: [-12, 0, -6]}, antebrazo_i={0: lfore, .55: [-10, 0, 0]}, pierna_d={0: [-9, 0, 0], .55: [-80, 0, 0]}, espinilla_d={0: [12, 0, 0], .55: [84, 0, 0]}, pierna_i={0: [9, 0, 0], .55: [4, 0, 0]}, espinilla_i={0: [6, 0, 0], .55: [84, 0, 0]},
                       capa={0: [-5, 0, 0], .4: [-26, 0, 0], .9: [2, 0, 0]}, capa_baja={0: [0, 0, 0], .9: [-26, 0, 0]}, falda_f={0: [0, 0, 0], .55: [-44, 0, 0]}, falda_t={0: [0, 0, 0], .55: [-20, 0, 0]}),
    }
    return {"animation.guardian." + name: made for name, made in out.items()}


# ---------- files ----------
FLOATING = {"cefira", "hiela", "umbra", "astrael", "eon", "magna"}
DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0, 3, .5], "scale": [.9, .9, .9]},
    "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0, 3, .5], "scale": [.9, .9, .9]},
    "firstperson_righthand": {"rotation": [0, 80, 18], "translation": [-.6, 2.2, 0], "scale": [.42, .42, .42]},
    "firstperson_lefthand": {"rotation": [0, 80, 18], "translation": [-.6, 2.2, 0], "scale": [.42, .42, .42]},
    "ground": {"translation": [0, 3, 0], "scale": [.42, .42, .42]},
    "fixed": {"rotation": [0, 0, -45], "translation": [-2.4, -2.4, 0], "scale": [.55, .55, .55]},
}


def relic(name, look, weapon):
    sheet, elements = Sheet(look, 128), []
    bottom, top = min(p[1][1] for p in weapon), max(p[1][1] + p[2][1] for p in weapon)
    # An item model spans 48 units at most: long weapons shrink to fit and slide along the shaft, and the hand follows the grip.
    k = min(1, 46 / (top - bottom))
    slide = -(bottom + top) / 2 * k
    place = lambda v: [round(a * k + 8 + (slide if i == 1 else 0), 3) for i, a in enumerate(v)]
    for piece in weapon:
        style, origin, size, faces, pivot, rotation = piece
        made = {"from": place(origin), "to": place([a + b for a, b in zip(origin, size)]), "faces": {}}
        assert all(-16 <= v <= 32 for v in made["from"] + made["to"]), f"{name}: the weapon does not fit an item: {made}"
        if rotation and any(rotation):
            axis = [i for i, v in enumerate(rotation) if v]
            assert len(axis) == 1 and abs(rotation[axis[0]]) in (22.5, 45), f"{name}: items only turn 22.5 or 45 degrees on one axis, not {rotation}"
            made["rotation"] = {"origin": place(pivot), "axis": "xyz"[axis[0]], "angle": rotation[axis[0]]}
        for side, (a, b) in SIDES.items():
            x, y, w, h = sheet.patch(faces.get(side, style), size[a], size[b])
            made["faces"][side] = {"uv": [round(v * 16 / sheet.size, 4) for v in (x, y, x + w, y + h)], "texture": "#0"}
        elements.append(made)
    low, high = min(e["from"][1] for e in elements), max(e["to"][1] for e in elements)
    display = {}
    for spot, how in DISPLAY.items():
        display[spot] = {**how, "translation": list(how["translation"])}
        if spot.startswith(("third", "first")):
            lean = math.radians(how["rotation"][2])
            short = max(0, 23 - top * k) if spot.startswith("first") else 0             # A short one is held higher, or only its head shows.
            display[spot]["translation"][1] = round(how["translation"][1] + (short - slide) * how["scale"][1] * math.cos(lean), 2)
            if name == "umbra":                                                        # Its blade looks inwards.
                display[spot]["rotation"] = [0, how["rotation"][1] - 180, -how["rotation"][2]]
    # In the inventory it lies on the diagonal and fills the slot.
    zoom, middle = min(1, 22 / (high - low)), 8 - (low + high) / 2
    # Thin shafts get thicker there, or they would be lost at that size.
    broad = max(e["to"][0] for e in elements) - min(e["from"][0] for e in elements)
    wide = max(zoom, min(zoom * 1.7, 13 / broad))
    display["gui"] = {"rotation": [0, 0, -45], "translation": [round(middle * zoom * .7071, 2)] * 2 + [0], "scale": [round(wide, 3), round(zoom, 3), round(wide, 3)]}
    display["fixed"] = {"rotation": [0, 0, -45], "translation": [round(middle * zoom * 1.1 * .7071, 2)] * 2 + [0], "scale": [round(wide * 1.1, 3), round(zoom * 1.1, 3), round(wide * 1.1, 3)]}
    write_json(ASSETS / f"models/item/relic_{name}.json", {"texture_size": [128, 128], "textures": {"0": f"arcane_grimoires:item/relic_{name}", "particle": "#0"},
               "gui_light": "front", "elements": elements, "display": display})
    write_png(ASSETS / f"textures/item/relic_{name}.png", sheet.skin)


def build(name, make):
    look, parts, weapon, rest = make()
    sheet = Sheet(look, 256)
    bones = []
    for bone, (parent, *pivot) in PIVOTS.items():
        pieces = list(parts.get(bone, []))
        if bone == "arma":
            shift = lambda p: tuple(a + b for a, b in zip(p, GRIP))
            pieces = [(style, shift(origin), size, faces, shift(pivot_), rotation) for style, origin, size, faces, pivot_, rotation in weapon]
        made = {"name": bone, "pivot": list(pivot)}
        if parent:
            made["parent"] = parent
        if pieces:
            made["cubes"] = [sheet.cube(piece) for piece in pieces]
        bones.append(made)
    if name == "magna":
        for moon, angle in MOONS:
            x, z = math.cos(math.radians(angle)) * 13, math.sin(math.radians(angle)) * 13
            bones.append({"name": moon, "parent": "aura", "pivot": [round(x, 3), 21, round(z, 3)], "cubes": [sheet.cube(p) for p in (
                box("rock", x, 18.8, z, 4.4, 4.4, 4.4), box("rock", x, 19.6, z, 5.2, 2.8, 2.8), box("glow", x, 20.7, z, 8, .5, 3, (x, 21, z), (16, angle, 12)))]})
    write_json(ASSETS / f"geo/guardian/{name}.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
        "identifier": f"geometry.guardian_{name}", "texture_width": 256, "texture_height": 256, "visible_bounds_width": 6, "visible_bounds_height": 6, "visible_bounds_offset": [0, 1.5, 0]}, "bones": bones}]})
    write_json(ASSETS / f"animations/guardian/{name}.animation.json", {"format_version": "1.8.0", "animations": clips(rest, name in FLOATING)})
    write_png(ASSETS / f"textures/entity/guardian/{name}.png", sheet.skin)
    write_png(ASSETS / f"textures/entity/guardian/{name}_glowmask.png", sheet.light)
    relic(name, look, weapon)
    print(f"{name}: {sum(len(b.get('cubes', [])) for b in bones)} cubes, sheet used to row {sheet.used}")


if __name__ == "__main__":
    for name, make in GUARDIANS.items():
        build(name, make)
