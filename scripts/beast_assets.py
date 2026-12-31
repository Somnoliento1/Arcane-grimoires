"""Builds the ten beasts of the grimoires: models, clips and textures.

The guardians share one human skeleton; the beasts have a body each. Five walk on four legs, one flies, two are made of chains
of segments, one stands like a guardian and one floats. The length of the clips and the moment of each blow are the ones of
duel/Act.java, as in guardian_assets.py, whose brushes and boxes are used here too. Usage:
  python scripts/beast_assets.py [name ...]
"""
import math
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import guardian_assets as kit                                                   # noqa: E402
from guardian_assets import ASSETS, Sheet, add, around, body, box, mix, rgb, write_json, write_png   # noqa: E402

R, L = ("d", -1), ("i", 1)
SIDES = (R, L)


class Look(kit.Look):
    """The styles of the guardians, and those that only an animal needs."""

    def pixel(self, style, x, y, w, h):
        kind, _, tone = style.partition(":")
        c = self.tones.get(tone or kind)
        grain = self.rng.random()
        if kind == "fur":
            lock = (x * 5 + (y + x * 3 % 4) // 3) % 4
            return mix(c[lock and 1 + lock % 2], c[3], max(0, .55 * (1 - y / max(1, h)) - .2) + (grain > .88) * .3), False
        if kind == "feather":                               # Rows of quills with a darker tip.
            if h > 8 and y >= h - 1 - (x * 7919 % 3):
                return None
            row, shaft = y % 5, x % 4 == 0
            return (c[0] if row == 4 else c[3] if shaft and grain > .3 else c[2] if row < 3 else c[1]), False
        if kind == "belly":                                 # Wide plates, one over the other.
            return (c[0] if y % 4 == 3 else mix(c[2], c[3], .8 - (y % 4) * .3 + grain * .15)), False
        if kind == "web":                                   # The skin of a wing between its fingers, with a torn edge.
            if y > h - 2 - abs(math.sin(x * .32)) * 5 and h > 8:
                return None
            if x % 9 == 0:
                return c[3], False
            return mix(c[1], c[2], .25 + .5 * grain + .25 * math.sin(x * .7 + y * .2)), False
        if kind == "tooth":
            return mix(rgb(0xB9A987), rgb(0xFFF8E6), min(1, .4 + .6 * (1 - y / max(1, h)) + grain * .15)), False
        if kind == "gem":                                   # Clear stone, lit from inside.
            facet = (x * 2 + y) % 11
            lit = facet in (0, 1) or grain > .93
            return mix(c[1] if facet > 6 else c[2], (255, 250, 220), .75 if lit else .12 + .3 * (1 - y / max(1, h))), lit or grain > .72
        if kind == "stripe":
            return (c[2 + (grain > .7)] if y // 2 % 2 else self.tones["trim"][1 + (grain > .4)]), False
        if kind == "charge":                                # Plates crossed by a current.
            vein = abs(math.sin(x * .55 + math.sin(y * 1.1) * 1.3))
            if vein < .13 and grain > .15:
                return mix(self.tones["glow"][2], (255, 240, 240), grain * .6), True
            return (c[0] if x in (0, w - 1) or y in (0, h - 1) else c[1] if grain < .45 else c[2]), False
        if kind == "shell":                                 # Broad scales with a bright rim.
            step = (x + (y // 4 % 2) * 3) % 6
            return (c[3] if y % 4 == 0 and 0 < step < 5 else c[0] if step == 0 else c[2] if grain > .3 else c[1]), False
        return super().pixel(style, x, y, w, h)


class Shape:
    """Bones in the order in which they were made, each one with its pieces."""

    def __init__(self):
        self.pivots, self.parts = {"root": (None, 0, 0, 0)}, {}

    def bone(self, name, parent, x, y, z, *pieces):
        self.pivots[name] = (parent, x, y, z)
        return self.put(name, *pieces)

    def put(self, name, *pieces):
        self.parts.setdefault(name, []).extend(pieces)
        return self


def spike(style, x, y, z, w, h, turn, d=None):
    return box(style, x, y, z, w, h, d or w, (x, y, z), turn)


def eyes(x, y, z, size=1.4, tall=1.1):
    return [box("glow", side * x, y, z, .5, tall, size) for _, side in SIDES]


def teeth(half, y, z0, z1, high=1.5, step=2.1, up=False):
    made, z = [], z0
    while z <= z1:
        for _, side in SIDES:
            made.append(box("tooth", side * half, y if up else y - high, z, .7, high, .7))
        z += step
    return made


# ---------- the ones that walk on four legs ----------
def legs(shape, style, foot, front, back, high, upper, lower, sprawl=0, claw="tooth"):
    """front and back are (half width, z). A leg that sprawls leaves the body sideways before it goes down."""
    for name, end, (wide, z), parent in (("delantera", "mano", front, "pecho"), ("trasera", "pie", back, "cuerpo")):
        for side, s in SIDES:
            x, knee, reach = s * wide, high * .5, s * (wide + sprawl)
            if sprawl:
                shape.bone(f"{name}_{side}", parent, x, high, z, box(style, s * (wide + sprawl / 2), high - upper / 2 - .4, z, sprawl + upper * .7, upper, upper * 1.15))
                shape.bone(f"{end}_{side}", f"{name}_{side}", reach, high, z, box(style, reach, 1, z, lower, high, lower))
            else:
                shape.bone(f"{name}_{side}", parent, x, high, z, box(style, x, knee - .6, z, upper, high - knee + 2.4, upper * 1.25))
                shape.bone(f"{end}_{side}", f"{name}_{side}", x, knee, z, box(style, x, 0, z, lower, knee, lower * 1.05))
            shape.put(f"{end}_{side}", box(foot, reach, 0, z - lower * .35, lower * 1.35, 1.9, lower * 1.75),
                      *[box(claw, reach + k * lower * .42, 0, z - lower * 1.35, .8, 1, 1.6) for k in (-1, 0, 1)])


def salamander():
    look = Look(21, lava=0x3A2422, glow=0xFF7A1E, belly=0xE0862E, trim=0xFFB648, skin=0x4A2A22, tooth=0xFFFFFF)
    s = Shape()
    s.bone("cuerpo", "root", 0, 7.4, 8, box("lava", 0, 3.6, 4, 12, 7.4, 14, down="belly"), *[spike("glow", 0, 10.4, z, 1.6, h, (-24, 0, 0)) for z, h in ((-1, 5), (3, 4.4), (7, 3.6))])
    s.bone("pecho", "cuerpo", 0, 7.4, -2, box("lava", 0, 3.4, -7, 13.4, 8.2, 10.4, down="belly"), *[spike("glow", 0, 11, z, 1.8, h, (-24, 0, 0)) for z, h in ((-10, 4.4), (-6, 5.4))],
           *[spike("lava", side * 4.4, 10.6, z, 1.5, 3, (-20, 0, side * 26)) for _, side in SIDES for z in (-9, -4)])
    s.bone("cuello", "pecho", 0, 7.8, -11.4, box("lava", 0, 4, -13, 9.4, 6.8, 5, down="belly"), *[box("glow", side * 5.6, 5.4, -12, 3.4, .8, .8, (side * 4.6, 5.8, -12), (0, 0, side * 26)) for _, side in SIDES],
           *[box("glow", side * 5.6, 7.4, -13, 4.2, .8, .8, (side * 4.6, 7.6, -13), (0, 0, -side * 12)) for _, side in SIDES])
    s.bone("cabeza", "cuello", 0, 7.8, -14.6, box("lava", 0, 6.6, -19.4, 11, 4.4, 10), box("lava", 0, 6.4, -26, 8.4, 3, 4), *eyes(5.6, 8, -20.6, 2, 1.5), *teeth(3.9, 6.5, -27.4, -20, 1.2),
           *[spike("lava", side * 4.2, 10.4, -16, 1.8, 5.4, (-52, 0, side * 14)) for _, side in SIDES], *[box("glow", side * 2, 8.6, -28.1, .8, .7, .4) for _, side in SIDES])
    s.bone("boca", "cabeza", 0, 6.2, -15.4, box("skin", 0, 4, -21.4, 9, 2.2, 12.6, up="core:glow", down="belly"), *teeth(3.8, 6, -27, -22, 1.1, up=True))
    for name, parent, y, z, w, h in (("cola1", "cuerpo", 7, 10.6, 9, 6.2), ("cola2", "cola1", 6.6, 18.6, 6.4, 4.6), ("cola3", "cola2", 6.2, 26.6, 4, 3.2)):
        s.bone(name, parent, 0, y, z, box("lava", 0, y - h / 2, z + 4, w, h, 8.8, down="belly"), spike("glow", 0, y + h / 2 - .4, z + 2, 1.3, 3.4, (-28, 0, 0)), spike("glow", 0, y + h / 2 - .4, z + 6, 1.1, 2.8, (-28, 0, 0)))
    s.put("cola3", *[spike("glow", x, 6, 34.6, 1.5, h, (-62 + abs(x) * 6, 0, x * 12)) for x, h in ((0, 8), (-1.4, 5.6), (1.4, 5.6))])
    legs(s, "lava", "skin", (6, -7), (5.4, 7), 7, 4.4, 4.2, 6.4)
    return look, s, quad(sprawl=True, low=True)


def behemoth():
    look = Look(22, charge=0x6E1220, metal=0x3A2A34, glow=0xFF3E5C, trim=0xE8B34A, skin=0x2C1A22, belly=0x7A5058, plate=0x8A1A2A)
    s = Shape()
    s.bone("cuerpo", "root", 0, 16, 9, box("charge", 0, 8.4, 5, 15, 13, 14, down="belly"), box("plate", 0, 20.4, 5, 11, 2.4, 11), *[spike("metal", 0, 22.4, z, 2.2, h, (-18, 0, 0)) for z, h in ((1, 6), (6, 5))])
    s.bone("pecho", "cuerpo", 0, 17, -2, box("charge", 0, 7.4, -8, 18.4, 17, 13, down="belly"), box("plate", 0, 23.4, -8, 14, 3, 11), box("plate", 0, 25.8, -9, 9, 2.2, 8))
    for _, side in SIDES:                                    # Rods that call the storm.
        s.put("pecho", box("metal", side * 6, 24, -6, 1.6, 9, 1.6, (side * 6, 24, -6), (-14, 0, side * 22)), box("glow", side * 9.2, 31.6, -8.2, 2.2, 2.2, 2.2, (side * 9.2, 32.7, -8.2), (45, 0, 45)),
              box("plate", side * 9.4, 12, -8, 2, 9, 9.6))
    s.bone("cabeza", "pecho", 0, 16, -14, box("charge", 0, 9, -19.4, 12, 11, 11), box("plate", 0, 18.4, -19, 10, 2.6, 10), box("skin", 0, 9.4, -26.6, 8.6, 6.4, 4.6), *eyes(6.1, 14.6, -21.6, 2.2, 1.6),
           box("metal", 0, 15, -26.6, 3.4, 5, 3.4, (0, 15, -26.6), (24, 0, 0)), box("glow", 0, 19.4, -28.6, 2.2, 7.4, 2.2, (0, 19.4, -28.6), (4, 0, 0)), box("glow", 0, 20.4, -23, 1.5, 3.6, 1.5, (0, 20.4, -23), (10, 0, 0)))
    for _, side in SIDES:
        s.put("cabeza", box("metal", side * 7.6, 15.4, -18, 6, 3, 3, (side * 6, 17, -18), (0, 0, -side * 18)), box("glow", side * 10.6, 17.4, -19.4, 2, 7, 2, (side * 10.6, 17.4, -19.4), (26, 0, side * 14)))
    s.bone("boca", "cabeza", 0, 10, -15.4, box("skin", 0, 6.8, -21.4, 8.8, 2.8, 12, up="core:glow"), *teeth(3.7, 9.4, -26.4, -22, 1.8, up=True))
    for name, parent, y, z, w in (("cola1", "cuerpo", 18, 11.6, 5), ("cola2", "cola1", 17.6, 18.4, 3.8), ("cola3", "cola2", 17.2, 25, 2.8)):
        s.bone(name, parent, 0, y, z, box("charge", 0, y - w / 2, z + 3.2, w, w, 7.4))
    s.put("cola3", box("glow", 0, 14.4, 33.4, 5.6, 5.6, 5.6, (0, 17.2, 33.4), (45, 0, 45)), box("metal", 0, 15.4, 31, 4, 4, 2))
    legs(s, "charge", "metal", (7.4, -8), (6, 8), 13, 6.6, 6, claw="trim")
    return look, s, quad(heavy=True)


def wolf():
    look = Look(23, fur=0x2A2038, dark=0x120C1C, glow=0xC27BFF, trim=0x7A4FB8, skin=0x3A2E4A, belly=0x4A3A62, disc=0x120C1C)
    s = Shape()
    s.bone("cuerpo", "root", 0, 17, 9, box("fur", 0, 12.4, 5, 8.6, 8.6, 14, down="fur:belly"), box("fur:dark", 0, 20.4, 4, 5, 2, 12))
    s.bone("pecho", "cuerpo", 0, 17.4, -1, box("fur", 0, 10.8, -6, 11, 11.6, 11, down="fur:belly"), box("fur:dark", 0, 21, -5, 8, 3, 9),
           *[spike("fur:dark", side * 3.4, 21.6, z, 2.4, 5, (-38, 0, side * 24)) for _, side in SIDES for z in (-8, -4, 0)], *[box("glow", side * 5.6, 14, -5, .4, 5, .9, (side * 5.6, 16, -5), (24, 0, 0)) for _, side in SIDES])
    s.bone("cuello", "pecho", 0, 19, -10, box("fur", 0, 14, -11.6, 9, 9.4, 6.6), box("fur:dark", 0, 21.6, -10.6, 7, 3.6, 7), *[box("fur:dark", side * 4.8, 13, -11, 1.4, 8, 5.4, (side * 4.4, 20, -11), (0, 0, -side * 12)) for _, side in SIDES])
    s.bone("cabeza", "cuello", 0, 20, -14, box("fur", 0, 16.4, -17.6, 8.4, 7, 7.6), box("fur", 0, 17, -23.6, 4.6, 3.2, 6.4), box("dark", 0, 19.2, -26.9, 2, 1.4, .8), box("glow", 0, 22.6, -21.5, 2.4, 1, .3), *eyes(3.2, 19.8, -21.3, .6, 1.3),
           *[box("glow", side * 2.6, 19.8, -21.5, 2, 1.2, .4, (side * 2.6, 20.4, -21.5), (0, 0, -side * 16)) for _, side in SIDES], *teeth(1.9, 17.2, -26, -21, 1.7, 1.6))
    for _, side in SIDES:
        s.put("cabeza", box("fur", side * 2.9, 22.6, -16, 2.6, 5.4, 1.4, (side * 2.9, 22.6, -16), (-12, 0, side * 10)), box("glow", side * 2.9, 23.2, -16.8, 1.1, 3.2, .3, (side * 2.9, 22.6, -16), (-12, 0, side * 10)),
              box("fur:dark", side * 4.4, 15, -15.6, 1.6, 6.4, 5))
    s.bone("boca", "cabeza", 0, 17, -19, box("fur:dark", 0, 15.2, -22.8, 4, 1.7, 7, up="core:glow"), *teeth(1.6, 16.8, -25.6, -23, 1.3, 1.6, up=True))
    for name, parent, y, z, w, d in (("cola1", "cuerpo", 18.4, 11.4, 3.6, 6.4), ("cola2", "cola1", 18.4, 17, 5.4, 8), ("cola3", "cola2", 18.4, 24.4, 4, 8)):
        s.bone(name, parent, 0, y, z, box("fur" if name != "cola3" else "fur:dark", 0, y - w / 2, z + d / 2 - .4, w, w, d))
    s.put("cola3", box("glow", 0, 17.4, 32, 2, 2, 2.4))
    legs(s, "fur", "fur:dark", (4.4, -6), (3.6, 8), 14, 4.2, 3.2)
    # The eclipse that it carries on its back.
    s.bone("disco", "pecho", 0, 31, 0, box("disc", 0, 21, 0, 20, 20, .4), *around(8, lambda a, c, n: box("glow", c * 11.4, 30.4 + n * 11.4, 0, 1, 1.2, .8, (c * 11.4, 31 + n * 11.4, 0), (0, 0, 45))))
    return look, s, quad(agile=True, aura=dict(disco={0: [0, 0, 0], 9: [0, 0, 360]}))


def wings(shape, parent, x, y, z, bone, skin, first, second, deep, thick=2.2):
    """Two sections for each side, spread out: the clips fold them."""
    for side, s in SIDES:
        middle, end = s * (x + first), s * (x + first + second)
        shape.bone("ala_" + side, parent, s * x, y, z, box(bone, s * (x + first / 2), y - thick / 2, z, first, thick, thick), box(skin, s * (x + first / 2), y - .2, z + deep / 2 + .6, first, .4, deep))
        shape.bone("alon_" + side, "ala_" + side, middle, y, z, box(bone, s * (x + first + second / 2), y - thick * .35, z, second, thick * .7, thick * .7), box(skin, s * (x + first + second / 2), y - .15, z + deep * .42 + .4, second, .3, deep * .84),
                   box("tooth", middle, y + .6, z - 1.4, 1, 1, 3.4))


def dragon():
    look = Look(24, shell=0x5E8FBF, ice=0x9ADAFF, glow=0x9BE8FF, belly=0xD6ECF8, web=0x6FA8D6, trim=0xF4FBFF, skin=0x3E6288, bone=0xC8E2F2)
    s = Shape()
    s.bone("cuerpo", "root", 0, 16, 9, box("shell", 0, 9.6, 5, 11.4, 11, 14, down="belly"), *[spike("ice", 0, 20, z, 1.8, h, (-26, 0, 0)) for z, h in ((0, 6), (4, 5.4), (8, 4.6))])
    s.bone("pecho", "cuerpo", 0, 17, -1, box("shell", 0, 8.6, -6, 13.4, 13.4, 11, down="belly", north="belly"), *[spike("ice", 0, 21.4, z, 2, h, (-26, 0, 0)) for z, h in ((-9, 6.4), (-4, 7))],
           *[spike("ice", side * 6, 18, -8, 1.7, 5, (-20, 0, side * 48)) for _, side in SIDES])
    s.bone("cuello", "pecho", 0, 19.4, -10.4, box("shell", 0, 15.4, -14.6, 7.6, 7.6, 9.4, down="belly"), spike("ice", 0, 22.6, -13, 1.5, 4.6, (-30, 0, 0)), spike("ice", 0, 22.6, -17, 1.4, 4.2, (-30, 0, 0)))
    s.bone("cuello2", "cuello", 0, 19.4, -18.6, box("shell", 0, 16, -22, 6.6, 6.6, 8, down="belly"), spike("ice", 0, 22.2, -20.6, 1.3, 4, (-30, 0, 0)), spike("ice", 0, 22.2, -24, 1.2, 3.6, (-30, 0, 0)))
    s.bone("cabeza", "cuello2", 0, 20, -25.4, box("shell", 0, 17.8, -29, 8.4, 6, 8), box("shell", 0, 17.8, -36, 5.8, 3.8, 6.6), box("ice", 0, 21.2, -38, 1.3, 2.8, 1.3, (0, 21.2, -38), (-18, 0, 0)), *eyes(4.3, 21, -30.6, 2.2, 1.3), *teeth(2.6, 17.9, -38.4, -31, 1.4),
           *[spike("ice", side * 2.8, 23, -26.6, 1.9, 9, (-62, 0, side * 14)) for _, side in SIDES], *[spike("ice", side * 4, 19.4, -26, 1.4, 5.4, (-70, 0, side * 40)) for _, side in SIDES])
    s.bone("boca", "cabeza", 0, 18, -27, box("skin", 0, 15.6, -33.4, 5.6, 2.2, 12, up="core:glow", down="belly"), *teeth(2.4, 17.6, -38, -33, 1.2, up=True))
    for name, parent, y, z, w in (("cola1", "cuerpo", 15.6, 11.4, 7.6), ("cola2", "cola1", 15.4, 20, 5.6), ("cola3", "cola2", 15.2, 28.6, 3.8)):
        s.bone(name, parent, 0, y, z, box("shell", 0, y - w / 2, z + 4.2, w, w, 9.2, down="belly"), spike("ice", 0, y + w / 2 - .4, z + 2, 1.3, 3.6, (-34, 0, 0)), spike("ice", 0, y + w / 2 - .4, z + 6, 1.2, 3, (-34, 0, 0)))
    s.put("cola3", *[spike("ice", x, 15.2, 36.6, 1.5, h, (-78, 0, x * 12)) for x, h in ((0, 8.4), (-1.6, 6), (1.6, 6))])
    wings(s, "pecho", 5, 21.6, -7, "shell", "web", 16, 18, 19, 2.4)
    legs(s, "shell", "skin", (6, -6), (5.2, 7.6), 13, 5, 4.4)
    return look, s, quad(winged=True, heavy=True)


def sphinx():
    look = Look(25, sand=0xD9AE62, metal=0xC58F3C, glow=0xFFE08A, trim=0x1F6E8C, stripe=0xE0A93A, skin=0xB98A4E, plate=0x8A5E2A, dark=0x2E2018, belly=0xEBD09A, dial=0xF3E3BC, feather=0xC9963E)
    s = Shape()
    s.bone("cuerpo", "root", 0, 16, 9, box("sand", 0, 10.6, 5, 10.4, 10, 14, down="belly"), box("plate:metal", 0, 20.2, 5, 8, 1.4, 10))
    s.bone("pecho", "cuerpo", 0, 17, -1, box("sand", 0, 9.4, -6, 12.4, 13, 11, down="belly"), box("plate:metal", 0, 14, -11.8, 10, 8, 1), box("dial", 0, 14.6, -12.5, 6.4, 6.4, .5), box("plate:metal", 0, 22, -6, 10.6, 1.6, 10))
    s.bone("cuello", "pecho", 0, 21, -9, box("skin", 0, 19.6, -10.4, 6, 7, 6), box("trim", 0, 20, -10.4, 10, 2, 8.4), box("glow", 0, 19.8, -14.7, 2, 2, .5))
    s.bone("cabeza", "cuello", 0, 26, -10.6, box("skin", 0, 25.4, -12, 8, 9, 8), box("stripe", 0, 34, -11.6, 10, 2, 9.4), box("stripe", 0, 24.4, -7.2, 10.4, 10.4, 1.6), box("metal", 0, 33, -16.4, 9.6, 1.4, .8), box("glow", 0, 34, -16.8, 1.4, 4, 1),
           *[box("stripe", side * 5.2, 21, -11, 1.6, 13.4, 7.4, (side * 5, 34, -11), (0, 0, -side * 7)) for _, side in SIDES], *[box("glow", side * 2.1, 30, -16.2, 2.2, 1, .4) for _, side in SIDES], box("trim", 0, 27, -16.2, 3, .8, .4),
           box("sand", 0, 28.2, -16.5, 1.4, 2.4, .9))
    s.bone("boca", "cabeza", 0, 26, -13, box("skin", 0, 24.4, -13.4, 5.4, 1.6, 5.2), box("metal", 0, 20.4, -15.4, 1.8, 4.6, 1.6))
    # A clock behind its head: the hands turn all the time.
    s.bone("halo", "cuello", 0, 32, -4, box("dial", 0, 21, -4, 22, 22, .5), *around(12, lambda a, c, n: box("metal", c * 11.8, 31 + n * 11.8, -4, 2, 2, 1.2, (c * 11.8, 32 + n * 11.8, -4), (0, 0, 45))))
    s.bone("aguja_l", "halo", 0, 32, -4.6, box("dark", 0, 31.4, -4.6, 1, 9.4, .4))
    s.bone("aguja_c", "halo", 0, 32, -4.8, box("dark", 0, 31.4, -4.8, 1.6, 6, .4))
    for name, parent, y, z, w in (("cola1", "cuerpo", 19, 11.6, 3), ("cola2", "cola1", 19, 18, 2.6), ("cola3", "cola2", 19, 24.4, 2.4)):
        s.bone(name, parent, 0, y, z, box("sand", 0, y - w / 2, z + 3, w, w, 7))
    s.put("cola3", box("metal", 0, 16.8, 32, 4.4, 4.4, 4.4, (0, 19, 32), (45, 0, 45)), box("glow", 0, 17.9, 32, 2.2, 2.2, 5.4))
    wings(s, "pecho", 5, 21, -5, "metal", "feather", 14, 15, 16, 2.2)
    for side, x in SIDES:
        s.put("ala_" + side, *[box("metal", x * (8 + i * 3.6), 20.6, 11 + i * .6, 3, .7, 5) for i in range(3)], box("dial", x * 12, 21.2, 1, 6, .4, 6, up="dial"))
        s.put("alon_" + side, *[box("glow", x * (22 + i * 4), 20.8, 9.4 - i * 1.4, .8, .6, 6) for i in range(3)])
    legs(s, "sand", "plate:metal", (5, -6), (4.4, 8), 13, 4.8, 4.2, claw="glow")
    return look, s, quad(winged=True, proud=True, aura=dict(aguja_l={0: [0, 0, 0], 9: [0, 0, -720]}, aguja_c={0: [0, 0, 0], 9: [0, 0, -60]}))


# ---------- the bird ----------
def roc():
    look = Look(26, feather=0x3E7F86, light=0xD8F2EA, glow=0x8CFFD8, metal=0xE0B24A, trim=0xF2FBF6, belly=0xBFE0D6, skin=0xC98E36, dark=0x1F4650)
    s = Shape()
    s.bone("cuerpo", "root", 0, 18, 2, box("feather", 0, 11.6, 3, 11, 11, 15, down="feather:belly"), box("feather:dark", 0, 22, 4, 7, 2, 12))
    s.bone("pecho", "cuerpo", 0, 18, -3, box("feather", 0, 10.6, -7, 12.4, 13, 9, down="feather:belly", north="feather:belly"), box("feather:dark", 0, 23, -6, 8, 2, 8), box("glow", 0, 15, -11.7, 2.4, 2.4, .5, (0, 16.2, -11.7), (0, 0, 45)))
    s.bone("cuello", "pecho", 0, 21, -9.4, box("feather:light", 0, 18.6, -12, 7.6, 9, 7), *[spike("feather:light", x, 25, -8.4, 2, 4.6, (-46, 0, x * 7)) for x in (-3, 0, 3)])
    s.bone("cabeza", "cuello", 0, 26, -13, box("feather:light", 0, 24.4, -15.6, 7.4, 6.8, 8.4), box("metal", 0, 25.4, -21.6, 4, 3.4, 5), box("metal", 0, 22.8, -24.2, 2.2, 4, 1.8, (0, 26, -24.2), (-14, 0, 0)), *eyes(3.8, 27.8, -17.6, 2, 1.4),
           *[spike("feather" if i % 2 else "glow", 0, 30.6 - i * .6, -14 + i * 2, 1.3, 7 - i, (-52 - i * 9, 0, 0)) for i in range(4)], *[box("feather:dark", side * 3.8, 29.2, -17.4, .8, .9, 4.4, (side * 3.8, 29.4, -17.4), (-14, 0, 0)) for _, side in SIDES])
    s.bone("boca", "cabeza", 0, 25.4, -18.6, box("skin", 0, 24, -21, 3.2, 1.5, 4.8, up="core:glow"))
    s.bone("cola1", "cuerpo", 0, 17, 10, *[box("feather" if x else "feather:dark", x, 16.6 - abs(x) * .1, 17, 3.2, .6, 15 - abs(x) * .5, (x * .4, 17, 10), (0, -x * 4.4, 0)) for x in (-5, -2.5, 0, 2.5, 5)], *[box("glow", x, 17, 23, .8, .5, 3, (x * .4, 17, 10), (0, -x * 4.4, 0)) for x in (-5, 0, 5)])
    for side, x in SIDES:
        a, b, c = 5.6, 19, 32
        s.bone("ala_" + side, "pecho", x * a, 21, -7, box("feather:dark", x * (a + b) / 2, 19.8, -7, b - a + 1, 2.6, 3), box("feather", x * (a + b) / 2, 20.6, 2, b - a, .7, 17), box("feather:light", x * (a + b) / 2, 21.2, -1.6, b - a, .5, 8))
        s.bone("alon_" + side, "ala_" + side, x * b, 21, -7, box("feather:dark", x * (b + c) / 2, 20, -7, c - b + .4, 2, 2.4), box("feather", x * (b + c) / 2, 20.7, 1.4, c - b, .6, 15.6), box("feather:light", x * (b + c) / 2, 21.2, -2, c - b, .4, 6))
        s.bone("punta_" + side, "alon_" + side, x * c, 21, -7, *[box("feather" if i % 2 else "feather:dark", x * (c + 6 - i * .6), 20.7, -6 + i * 3.2, 13 - i * 1.6, .5, 3, (x * c, 21, -6 + i * 3.2), (0, x * i * 11, 0)) for i in range(5)], box("glow", x * (c + 7), 21.3, -7, 11, .4, .8))
        s.bone("garra_" + side, "cuerpo", x * 3, 12.4, 3, box("feather:belly", x * 3, 7.4, 3, 4, 6, 4.4))
        s.bone("zarpa_" + side, "garra_" + side, x * 3, 7.6, 3, box("metal", x * 3, 2.4, 3, 2, 5.6, 2), *[box("skin", x * 3 + k * 1.4, 1.6, 1, 1.2, 1.4, 4.4, (x * 3, 2.4, 3), (0, -k * 16, 0)) for k in (-1, 0, 1)], *[box("dark", x * 3 + k * 2.4, .4, -1.6, .8, 1.8, 1) for k in (-1, 0, 1)])
    return look, s, bird()


# ---------- the ones made of segments ----------
def leviathan():
    look = Look(27, scale=0x1F6E9C, glow=0x5CF2FF, belly=0xBFEAF0, web=0x2FA8B8, trim=0xE6C66E, skin=0x174E78, dark=0x0C2C48, foam=0xDDF8FF)
    s = Shape()
    spots, widths = (0, 8.6, 17, 25, 32), (12, 11.6, 11, 10, 9)
    parent = "root"
    for i, (y, w) in enumerate(zip(spots, widths)):
        high = (spots + (38,))[i + 1] - y
        s.bone(f"anillo{i + 1}", parent, 0, y, 4, box("scale", 0, y - .8, 4, w, high + 1.6, w, north="belly"), box("web", 0, y, 4 + w / 2 + 2.4, .5, high, 5.4), *[box("glow", side * w / 2, y + high / 2 - .6, 2.4, .5, 1.3, 1.3) for _, side in SIDES])
        parent = f"anillo{i + 1}"
    for _, side in SIDES:                                    # Two great fins, like arms.
        s.put("anillo3", box("web", side * 11, 14.4, 5, 12, .5, 8, (side * 5, 20, 5), (0, side * 18, -side * 34)), box("scale", side * 10, 19.4, 1.4, 11, 1.4, 1.4, (side * 5, 20, 1.4), (0, side * 18, -side * 34)))
        s.put("anillo5", box("web", side * 8, 33, 5, 8, 6.6, .5, (side * 4.4, 36, 5), (0, -side * 28, side * 8)))
    s.bone("cabeza", "anillo5", 0, 38, 3, box("scale", 0, 35.6, -1, 11, 7.4, 11), box("scale", 0, 35.8, -10.6, 8.4, 5, 9), box("scale", 0, 40, -11, 4, 1.6, 7), *eyes(5.6, 39.6, -3.4, 2.4, 1.5), *teeth(3.8, 36, -14.4, -6, 2, 2),
           box("web", 0, 42.6, 1, .5, 6, 11), *[spike("trim", side * 4, 42, 2, 1.6, 8, (-58, 0, side * 18)) for _, side in SIDES], *[box("web", side * 8.4, 34.6, 2.6, 7, 8.6, .5, (side * 5.4, 39, 2.6), (0, -side * 34, 0)) for _, side in SIDES],
           *[box("glow", side * 2.8, 40.6, -14, 1, .7, 1) for _, side in SIDES], box("trim", 0, 42.6, -7, 1, 7, 1, (0, 42.6, -7), (30, 0, 0)), box("core:glow", 0, 47, -11.6, 2.6, 2.6, 2.6, (0, 48.3, -11.6), (45, 0, 45)))
    s.bone("boca", "cabeza", 0, 36.4, -2, box("skin", 0, 33.4, -8.6, 8, 2.8, 12.6, up="core:glow", down="belly"), *teeth(3.6, 36, -13.6, -8, 1.8, 2, up=True))
    s.bone("cola1", "root", 0, 0, 17, box("scale", 0, -1.4, 17, 7.6, 10, 7.6, south="belly"), box("web", 0, 0, 12.4, .5, 8, 4))
    s.bone("cola2", "cola1", 0, 8, 17, box("scale", 0, 7, 17, 6, 9, 6, south="belly"))
    s.bone("cola3", "cola2", 0, 15.6, 17, box("scale", 0, 14.6, 17, 4, 7, 4), *[box("web", side * 4.4, 19, 17, 9, 7, .5, (0, 19, 17), (0, 0, side * 28)) for _, side in SIDES], box("glow", 0, 20.6, 17, 1.4, 4, 1))
    s.bone("espuma", "root", 0, 0, 4, *around(12, lambda a, c, n: box("foam", c * 9, 0, 4 + n * 9, 3.6, 1 + (a * 7 % 5) / 3, 3.6, (c * 9, 0, 4 + n * 9), (0, -a, 0))), *around(7, lambda a, c, n: box("foam", c * 5.6, 0, 17 + n * 5.6, 2.8, 1.1, 2.8, (c * 5.6, 0, 17 + n * 5.6), (0, -a, 0))))
    return look, s, serpent()


def hydra():
    look = Look(28, bark=0x4F3A26, leaf=0x3E7A2C, moss=0x7FB04A, glow=0xB6FF5E, petal=0xC8406E, trim=0xE87BA6, skin=0x5E8F36, belly=0xB9D070, thorn=0xD9CBA0)
    s = Shape()
    s.bone("cuerpo", "root", 0, 6, 3, box("bark", 0, 0, 3, 20, 9, 18), box("leaf", 0, 8.4, 3, 17, 3, 15), box("bark", 0, 10, 4, 12, 4, 11),
           *around(9, lambda a, c, n: spike("petal", c * 9.4, 7.4, 3 + n * 8.4, 4.2, 8, (-n * 46, 0, c * 46), 1)), *around(10, lambda a, c, n: spike("thorn", c * 10, 5 + a % 7 * .4, 3 + n * 9, 1.2, 3.4, (-n * 80, 0, c * 80))))
    s.bone("raices", "root", 0, 0, 3, *around(9, lambda a, c, n: box("bark", c * 13, 0, 3 + n * 12.4, 9, 3, 3.4, (c * 10, 1, 3 + n * 9.6), (0, a, 0))), *around(9, lambda a, c, n: box("bark", c * 18, 0, 3 + n * 17.4, 7, 1.7, 2, (c * 16, .6, 3 + n * 15.4), (0, a + 16, 0))),
           *around(9, lambda a, c, n: spike("thorn", c * 14, 2.6, 3 + n * 13.4, .9, 2.4, (-n * 24, 0, c * 24))))
    for k, x, z, size, tall in ((1, 0, 0, 1.16, 11), (2, -6.4, 3, 1, 8.4), (3, 6.4, 3, 1, 8.4)):
        y, parent, w = 11, "cuerpo", 5.6 * size
        for j in range(3):
            name = f"cuello{k}{'abc'[j]}"
            s.bone(name, parent, x, y, z, box("scale:skin", x, y - .6, z, w - j * .5, tall + 1.2, w - j * .5, north="belly"), spike("thorn", x, y + tall * .5, z + w / 2 - .6, 1.1, 3.2, (-70, 0, 0)), box("leaf", x, y + tall * .7, z + w / 2, 4.4, .5, 4.6, (x, y + tall * .7, z + w / 2 - 1), (34, 0, 0)))
            parent, y = name, y + tall
        h = size
        s.bone(f"cabeza{k}", parent, x, y, z, box("scale:skin", x, y - 1, z - 3 * h, 8.4 * h, 4.6 * h, 9 * h), box("scale:skin", x, y - 1, z - 10 * h, 6.6 * h, 3.4 * h, 6 * h), box("petal", x, y + 3.2 * h, z - 1.4, 9.6 * h, 1, 7 * h, (x, y + 3 * h, z - 1.4), (-14, 0, 0)),
               *[spike("petal", x + side * 4 * h, y + 1, z + .6, 3.4 * h, 6 * h, (-40, 0, side * 52), .9) for _, side in SIDES], spike("petal", x, y + 3, z + 1, 3.6 * h, 6.4 * h, (-54, 0, 0), .9),
               *[box("glow", x + side * 4.3 * h, y + 1.4 * h, z - 4.6 * h, .5, 1.4, 2) for _, side in SIDES], *[box("thorn", x + side * 2.9 * h, y - 2.8 * h, z - 12.4 * h + i * 3 * h, .9, 2, .9) for _, side in SIDES for i in range(3)])
        s.bone(f"boca{k}", f"cabeza{k}", x, y - .8, z - .6, box("leaf", x, y - 3.4 * h, z - 6.6 * h, 6.4 * h, 2.2 * h, 12 * h, up="core:petal", down="belly"), *[box("thorn", x + side * 2.7 * h, y - 1.6 * h, z - 11.6 * h + i * 3.2 * h, .8, 1.8, .8) for _, side in SIDES for i in range(2)])
    return look, s, heads()


# ---------- the ones that stand and float ----------
def titan():
    look = Look(29, rock=0x6E5638, moss=0xA8792E, gem=0xE8921C, glow=0xFFB52E, metal=0x5A4630, trim=0xF0C060, skin=0x6E5638, cloth=0x4A3420, bone=0xE8DCC0, tooth=0xFFFFFF)
    s = Shape()
    s.pivots = {**kit.PIVOTS, "cristales": ("torso", 0, 24, 3)}
    parts = body("rock", "rock", "rock", "rock", "rock", bulk=1.42, head=6.4)
    add(parts, torso=[box("rock", 0, 21.6, .8, 16.4, 6.6, 8.6), box("gem", 0, 18.6, -3.7, 6.4, 7.4, 1.6), box("bone", 0, 20, -4.6, 1, 4.6, .4, (0, 22, -4.6), (0, 0, 24)), box("bone", 0, 20.6, -4.6, 3.4, .7, .4), box("bone", .4, 22, -4.6, 2.8, .7, .4), box("bone", .8, 23.6, -4.6, 2, .7, .4),
                      box("rock", 0, 14, 0, 9.6, 3, 7)],
        cristales=[spike("gem", x, y, 4, w, h, (-tilt, 0, side)) for x, y, w, h, tilt, side in ((0, 25, 3.6, 13, 30, 0), (-4, 25, 3, 10, 26, -24), (4, 25, 3, 10, 26, 24), (-2, 20, 2.4, 8, 62, -14), (2.6, 20, 2.4, 8, 62, 16), (-6.6, 24, 2.2, 7, 20, -46), (6.6, 24, 2.2, 7, 20, 46))],
        cabeza=[box("rock", 0, 32.4, .4, 7.4, 1.8, 7), box("rock", 0, 26.8, -3.6, 5.4, 2.6, 1.4), *[box("glow", side * 1.7, 29.8, -3.5, 1.7, 1.3, .6) for _, side in SIDES], *[spike("gem", side * 2.6, 33.6, 0, 1.6, 4.4, (-10, 0, side * 22)) for _, side in SIDES]],
        falda_f=[box("rock", 0, 9.4, -4, 7, 6, 1.4)], falda_t=[box("rock", 0, 9.4, 4, 7, 6, 1.4)])
    for side, x in SIDES:
        add(parts, **{"brazo_" + side: [box("rock", x * 8.4, 22.6, 0, 7.4, 6.6, 7.6), spike("gem", x * 9.4, 28.4, 0, 2.4, 6, (0, 0, x * 24)), spike("gem", x * 8, 28.4, 2.4, 1.8, 4.4, (-24, 0, x * 8))],
                      "antebrazo_" + side: [box("rock", x * 6.6, 12.4, 0, 7, 8, 7), box("rock", x * 6.6, 7.6, 0, 8.4, 6.4, 8.2), box("gem", x * 10.4, 12.6, 0, 1.6, 6.4, 4), *[box("rock", x * 6.6 + k * 2.6, 6, -2.6, 2.2, 2.6, 3) for k in (-1, 0, 1)]],
                      "pierna_" + side: [box("rock", x * 3.6, 8, 0, 6, 7.4, 6.4)], "espinilla_" + side: [box("rock", x * 3.8, 0, -.4, 6.8, 7.4, 7.6), box("gem", x * 3.8, 4, -4.4, 2.6, 2.6, .9)]})
    s.parts = parts
    made = kit.clips(0, False)
    made["animation.guardian.aura"] = kit.clip(6, True, None, cristales__scale={0: [1, 1, 1], 3: [1.05, 1.07, 1.05], 6: [1, 1, 1]})
    return look, s, made


def sovereign():
    look = Look(30, plate=0x2E2147, metal=0x6E4FA0, trim=0xD9A566, glow=0xE07BFF, rock=0x5C4A7E, moss=0x8F5FC0, stars=0x181030, torn=0x2A1C44, dark=0x0C0616, skin=0x3E2E60, core=0xFFD0FF)
    s = Shape()
    s.bone("cuerpo", "root", 0, 26, 0, box("plate", 0, 20, 1, 17, 9, 11), box("stars", 0, 13, 1, 12, 8, 8), box("plate", 0, 26.6, 2.4, 21, 4, 11), box("core:glow", 0, 21.6, -5, 4.4, 4.4, 1, (0, 23.8, -5), (0, 0, 45)),
           *[box("plate", side * 12, 25, 1, 8, 4, 10, (side * 9, 27, 1), (0, 0, side * 18)) for _, side in SIDES], *[spike("trim", side * 14, 29.4, 1, 2, 7, (0, 0, side * 22)) for _, side in SIDES])
    s.bone("cabeza", "cuerpo", 0, 31, -1, box("plate", 0, 30.6, -1.4, 12, 13, 9.6), box("metal", 0, 29, -6.6, 6, 6, 1.4, (0, 32, -6.6), (0, 0, 45)), box("dark", 0, 34.8, -6.3, 10, 4.6, .6), box("glow", 0, 35, -6.7, 4, 4, .7, (0, 37, -6.7), (0, 0, 45)), box("dark", 0, 35.6, -7.2, .9, 2.9, .3),
           *[box("metal", side * 6.4, 29, -2, 1.4, 12, 7, (side * 6, 41, -2), (0, 0, -side * 8)) for _, side in SIDES])
    s.bone("corona", "cabeza", 0, 45, -1, *around(9, lambda a, c, n: spike("trim", c * 7, 45, -1 + n * 6.2, 1.9, 8 + (a * 3 % 100) / 22, (-n * 12, 0, c * 12))), *around(16, lambda a, c, n: box("trim", c * 7, 44, -1 + n * 6.2, 3, 1.8, 1.2, (c * 7, 44, -1 + n * 6.2), (0, a + 90, 0))),
           box("core:glow", 0, 49, -1, 4, 4, 4, (0, 51, -1), (45, 0, 35)))
    for k in range(6):                                       # Its robe is made of arms of the abyss.
        angle = math.tau * (k + .5) / 6
        x, z = round(math.cos(angle) * 5, 2), round(1 + math.sin(angle) * 3.6, 2)
        s.bone(f"tent{k}a", "cuerpo", x, 14, z, box("scale:skin", x, 6, z, 4.2, 9, 4.2))
        s.bone(f"tent{k}b", f"tent{k}a", x, 6.6, z, box("scale:skin", x, -1, z, 3, 8.4, 3), *[box("glow", x, y, z - 1.6, .9, .9, .4) for y in (1, 3.4, 5.8)])
        s.bone(f"tent{k}c", f"tent{k}b", x, -.6, z, box("scale:skin", x, -7, z, 1.9, 7, 1.9), box("glow", x, -8, z, 1, 1.4, 1))
    for side, x in SIDES:                                    # Hands that no arm holds.
        s.bone("mano_" + side, "root", x * 21, 21, -7, box("plate", x * 21, 17, -7, 9, 8.6, 6), box("trim", x * 21, 25, -7, 10, 2, 7), box("metal", x * 21, 27, -7, 7.4, 4, 5.4), box("core:glow", x * 21, 19.6, -10.2, 3, 3, .5, (x * 21, 21.1, -10.2), (0, 0, 45)),
               box("plate", x * 15.6, 17.4, -8, 2.4, 6, 2.6, (x * 16.6, 22, -8), (0, 0, x * 24)))
        s.bone("dedos_" + side, "mano_" + side, x * 21, 17.6, -7, *[box("metal", x * 21 + i * 2.5 - 3.75, 10.6, -7, 2.1, 7.2, 2.6) for i in range(4)], *[box("trim", x * 21 + i * 2.5 - 3.75, 8.4, -7, 1.3, 2.6, 1.5) for i in range(4)])
    s.bone("aura", "root", 0, 26, 0, *[piece for k in range(3) for piece in (lambda c, n, a: (box("rock", c * 27, 27 + k * 5, n * 27, 6.4, 6.4, 6.4, (c * 27, 30 + k * 5, n * 27), (20, a, 12)), box("glow", c * 27, 29.8 + k * 5, n * 27, 11, .5, 4, (c * 27, 30 + k * 5, n * 27), (18, a, 14))))(math.cos(math.tau * k / 3), math.sin(math.tau * k / 3), 120 * k)])
    return look, s, floating()


BEASTS = {make.__name__: make for make in (salamander, roc, titan, leviathan, behemoth, hydra, dragon, wolf, sphinx, sovereign)}


# ---------- clips ----------
def track(*pairs):
    """Time and angles, one after the other; a single number is a tilt."""
    return {t: ([v, 0, 0] if isinstance(v, (int, float)) else list(v)) for t, v in pairs}


def bundle(made):
    return {"animation.guardian." + name: kit.clip(length, loop, None, **tracks) for name, (length, loop, tracks) in made.items()}


GONE = {"root__scale": {0: [1, 1, 1], 2.2: [1, 1, 1], 2.75: [.03, .03, .03]}}
BORN = {"root__scale": {0: [.05, .05, .05], .5: [1.05, 1.05, 1.05], .7: [1, 1, 1]}}
AWAY = {"root__scale": {0: [1, 1, 1], 1.5: [1, 1, 1], 2.15: [.03, .03, .03]}}


def quad(sprawl=False, low=False, heavy=False, agile=False, winged=False, proud=False, aura=None):
    """Tilts are positive towards the ground in front. The hips hold still, so whatever the back rises the hind legs undo."""
    size = .8 if heavy else 1.2 if agile else 1
    neck, head = (-26, 18) if winged and not proud else (0, 0)             # A long neck waits raised.
    lift = -14 if agile else -8 if proud else 0                             # Where the tail waits.

    def pose(back=0, twist=0, roll=0, neck_=0, head_=0, yaw=0, jaw=0, fr=0, fl=0, br=0, bl=0, kr=0, kl=0, hr=0, hl=0, tail=0, wag=0, drop=0, ahead=0, wing=0, sweep=0, tip=0):
        """fr..bl swing the legs, negative forwards; k and h bend the knees of the front and of the back."""
        swing = (lambda v, side: [v * .3, -v * side, 0]) if sprawl else (lambda v, side: [v, 0, 0])
        made = {"cuerpo": [back, twist * .5, roll], "pecho": [0, twist * .5, 0], "cuello": [neck + neck_ * .6, yaw * .5, 0], "cuello2": [(-neck * .4) + neck_ * .4, yaw * .2, 0], "cabeza": [head + head_ - (neck_ * .4 if not winged else 0), yaw * .5, 0], "boca": [jaw, 0, 0],
                "delantera_d": swing(fr - back * .5, -1), "delantera_i": swing(fl - back * .5, 1), "trasera_d": swing(br - back, -1), "trasera_i": swing(bl - back, 1), "mano_d": [kr, 0, 0], "mano_i": [kl, 0, 0], "pie_d": [hr, 0, 0], "pie_i": [hl, 0, 0],
                "cola1": [lift + tail * .5, wag * .4, 0], "cola2": [tail * .3 - lift * .3, wag * .6, 0], "cola3": [tail * .3 - lift * .5, wag * .8, 0], "root__position": [0, drop, ahead]}
        if winged:                                          # At rest they are folded: up, back, and the tip almost closed.
            for side, s in SIDES:
                made["ala_" + side] = [0, -s * (30 - sweep), s * (42 - wing)]
                made["alon_" + side] = [0, -s * (70 - sweep * 2 - tip * .2), -s * (52 - tip)]
        return made

    def film(length, loop, *frames, **more):
        tracks = {}
        for t, values in frames:
            for bone, value in pose(**values).items():
                tracks.setdefault(bone, {})[t] = [round(v, 2) for v in value]
        tracks.update(more)
        return length, loop, tracks

    crouch = dict(drop=-2.4 if low else -3.6, fr=-24, fl=-24, kr=44, kl=44, br=-20, bl=-20, hr=38, hl=38) if not sprawl else dict(drop=-1.6)
    step = 26 * size
    open_ = dict(wing=52, sweep=34, tip=52)                  # Wings spread out.
    high = dict(wing=88, sweep=30, tip=40)                   # Raised.
    down = dict(wing=12, sweep=30, tip=44)                   # Beaten.
    rear = 0 if sprawl else -34 if not heavy else -26
    stand = dict(fr=0, fl=0) if sprawl else dict(fr=-30, fl=-42, kr=52, kl=66)
    out = {
        "idle": film(3, True, (0, dict(tail=0, wag=-7)), (1.5, dict(neck_=4, head_=3, tail=4, wag=7, jaw=4, drop=-.35, wing=4)), (3, dict(tail=0, wag=-7))),
        "walk": film(.9, True, (0, dict(fr=-step, fl=step, br=step, bl=-step, kr=6, kl=10, hr=8, hl=6, wag=-14, twist=4, neck_=3)), (.225, dict(kl=40 * size, hr=34 * size, wag=0, drop=.6)), (.45, dict(fr=step, fl=-step, br=-step, bl=step, kr=10, kl=6, hr=6, hl=8, wag=14, twist=-4, neck_=3)),
                     (.675, dict(kr=40 * size, hl=34 * size, wag=0, drop=.6)), (.9, dict(fr=-step, fl=step, br=step, bl=-step, kr=6, kl=10, hr=8, hl=6, wag=-14, twist=4, neck_=3))),
        # The right paw, and then the left one.
        "slash": film(.9, False, (0, {}), (.28, dict(back=rear * .45, twist=26, yaw=-14, fr=-52, kr=70, fl=8, tail=10, wag=22, jaw=16, **(high if winged else {}))), (.45, dict(back=4, twist=-18, yaw=12, fr=-46, kr=4, fl=12, ahead=-3, wag=-20, jaw=30)), (.6, dict(back=6, twist=-26, yaw=16, fr=-18, fl=14, ahead=-3, wag=-26, jaw=10)), (.9, {})),
        "backhand": film(.9, False, (0, dict(back=6, twist=-20)), (.28, dict(back=rear * .45, twist=-26, yaw=14, fl=-52, kl=70, fr=8, tail=10, wag=-22, jaw=16, **(high if winged else {}))), (.45, dict(back=4, twist=18, yaw=-12, fl=-46, kl=4, fr=12, ahead=-3, wag=20, jaw=30)), (.6, dict(back=6, twist=26, yaw=-16, fl=-18, fr=14, ahead=-3, wag=26, jaw=10)), (.9, {})),
        "slam": film(1.3, False, (0, {}), (.42, dict(back=rear, neck_=-8, head_=12, jaw=22, tail=-10, **stand, **(open_ if winged else {}))), (.55, dict(back=rear * 1.1, neck_=-10, head_=12, jaw=26, tail=-12, **stand, **(high if winged else {}))), (.7, dict(back=12, neck_=14, head_=6, jaw=6, tail=26, drop=-1.4, fr=-16, fl=-16, kr=10, kl=10, **(down if winged else {}))),
                     (1.0, dict(back=9, neck_=12, head_=4, tail=16, drop=-1.2, fr=-12, fl=-12, **(open_ if winged else {}))), (1.3, {})),
        # Head first.
        "thrust": film(1.0, False, (0, {}), (.32, dict(ahead=4, neck_=-10, head_=10, jaw=8, tail=12, **crouch)), (.5, dict(ahead=-9, back=3, neck_=10, head_=-6, jaw=34, tail=-10, fr=-44, fl=-36, br=38, bl=30, **(open_ if winged else {}))), (.75, dict(ahead=-7, neck_=8, head_=-4, jaw=4, tail=-6, fr=-26, fl=-20, br=22, bl=18)), (1.0, {})),
        # Something comes out of its mouth.
        "cast": film(1.2, False, (0, {}), (.42, dict(back=rear * .3, neck_=-26, head_=-8, jaw=6, tail=10, **(high if winged else {}))), (.6, dict(back=3, neck_=16, head_=-6, jaw=38, ahead=-2, tail=-8, **(open_ if winged else {}))), (.95, dict(back=3, neck_=14, head_=-6, jaw=36, ahead=-2, tail=-4)), (1.2, {})),
        "raise": film(1.7, False, (0, {}), (.45, dict(neck_=16, head_=8, tail=8, **crouch)), (.9, dict(back=rear, neck_=-24, head_=-16, jaw=40, tail=-14, **stand, **(open_ if winged else {}))), (1.35, dict(back=rear * .94, neck_=-22, head_=-20, jaw=36, tail=-12, wag=10, **stand, **(high if winged else {}))), (1.7, dict(jaw=6))),
        "channel": film(2, True, (0, dict(neck_=-16, head_=-14, jaw=30, tail=-12, wag=-10, fr=-10, fl=10, **(open_ if winged else {}))), (1, dict(back=-3, neck_=-22, head_=-18, jaw=38, tail=-16, wag=10, fr=-10, fl=10, **(high if winged else {}))), (2, dict(neck_=-16, head_=-14, jaw=30, tail=-12, wag=-10, fr=-10, fl=10, **(open_ if winged else {})))),
        "leap": film(1.6, False, (0, {}), (.28, dict(neck_=8, tail=14, **crouch, **(high if winged else {}))), (.5, dict(back=-22, neck_=6, fr=-50, fl=-40, br=54, bl=46, tail=-6, jaw=14, **(down if winged else {}))), (.85, dict(back=2, neck_=4, fr=-36, fl=-46, br=40, bl=50, tail=8, jaw=20, **(open_ if winged else {}))), (1.05, dict(back=16, neck_=-6, fr=-40, fl=-40, br=20, bl=20, tail=20, jaw=30, **(high if winged else {}))),
                     (1.2, dict(back=6, neck_=16, jaw=8, tail=24, **crouch, **(down if winged else {}))), (1.6, {})),
        "stagger": film(2, True, (0, dict(roll=5, neck_=26, head_=16, yaw=12, jaw=14, tail=-22, **crouch)), (1, dict(roll=-3, neck_=30, head_=18, yaw=-8, jaw=20, tail=-26, **crouch)), (2, dict(roll=5, neck_=26, head_=16, yaw=12, jaw=14, tail=-22, **crouch))),
        "enter": film(2.2, False, (0, dict(neck_=20, head_=10, **crouch)), (.9, dict(neck_=22, head_=10, **crouch)), (1.5, dict(back=rear * .8, neck_=-22, head_=-18, jaw=42, tail=-14, **stand, **(open_ if winged else {}))), (1.85, dict(back=rear * .7, neck_=-20, head_=-20, jaw=38, wag=12, **stand, **(high if winged else {}))), (2.2, {}), **BORN),
        "bow": film(2.2, False, (0, {}), (.7, dict(neck_=22, head_=12, **crouch)), (1.4, dict(neck_=20, head_=10, **crouch)), (2.2, {}), **AWAY),
        "defeat": film(2.8, False, (0, {}), (.35, dict(back=rear * .6, neck_=-20, head_=-18, jaw=40, twist=10, **stand)), (.9, dict(roll=10, neck_=20, head_=10, yaw=14, jaw=12, tail=-24, **crouch)), (1.5, dict(roll=16, neck_=30, head_=18, yaw=18, jaw=6, tail=-30, **crouch)), (2.8, dict(roll=16, neck_=30, head_=18, yaw=18, jaw=6, tail=-30, **crouch)), **GONE),
    }
    out["glide"] = out["walk"]
    out["aura"] = (9, True, aura or {"cola3__scale": {0: [1, 1, 1], 9: [1, 1, 1]}})
    return bundle(out)


def bird():
    """It never lands: the talons hang and the wings beat."""
    def pose(wing=0, tip=0, sweep=0, back=0, twist=0, roll=0, neck_=0, head_=0, yaw=0, jaw=0, claw=0, open_=0, tail=0, drop=0, ahead=0):
        made = {"cuerpo": [back, twist, roll], "cuello": [neck_ * .6 - back * .4, yaw * .5, 0], "cabeza": [head_ + neck_ * .4 - back * .5, yaw * .5, 0], "boca": [jaw, 0, 0], "cola1": [tail, 0, 0], "root__position": [0, 9 + drop, ahead]}
        for side, s in SIDES:                               # Positive beats up.
            made["ala_" + side] = [0, -s * sweep, -s * wing]
            made["alon_" + side] = [0, -s * sweep * .3, -s * (wing * .5 + tip)]
            made["punta_" + side] = [0, -s * sweep * .3, -s * (wing * .3 + tip * 1.2)]
            made["garra_" + side], made["zarpa_" + side] = [24 + claw, 0, 0], [open_, 0, 0]
        return made

    def film(length, loop, *frames, **more):
        tracks = {}
        for t, values in frames:
            for bone, value in pose(**values).items():
                tracks.setdefault(bone, {})[t] = [round(v, 2) for v in value]
        tracks.update(more)
        return length, loop, tracks

    beat = lambda span, **also: [(0, dict(wing=34, tip=-14, **also)), (span * .45, dict(wing=-26, tip=10, drop=1.6, **also)), (span, dict(wing=34, tip=-14, **also))]
    gone = dict(GONE)
    out = {
        "idle": film(1.5, True, *beat(1.5, tail=-4)),
        "walk": film(1.1, True, *beat(1.1, back=16, claw=26, tail=6)),
        "slash": film(.9, False, (0, dict(wing=20)), (.28, dict(wing=52, tip=10, twist=-40, roll=22, sweep=14, back=-10)), (.45, dict(wing=-14, twist=34, roll=-26, sweep=-26, ahead=-4, jaw=20)), (.62, dict(wing=-24, twist=46, roll=-18, sweep=-22, ahead=-4)), (.9, dict(wing=20))),
        "backhand": film(.9, False, (0, dict(wing=-10, twist=20)), (.28, dict(wing=52, tip=10, twist=40, roll=-22, sweep=14, back=-10)), (.45, dict(wing=-14, twist=-34, roll=26, sweep=-26, ahead=-4, jaw=20)), (.62, dict(wing=-24, twist=-46, roll=18, sweep=-22, ahead=-4)), (.9, dict(wing=20))),
        "slam": film(1.3, False, (0, dict(wing=20)), (.45, dict(wing=64, tip=8, back=-34, claw=-50, open_=30, drop=6, neck_=20)), (.55, dict(wing=68, tip=10, back=-36, claw=-54, open_=34, drop=7, neck_=20)), (.7, dict(wing=-40, tip=-10, back=8, claw=-30, drop=-7, jaw=30)), (1.0, dict(wing=-20, back=4, drop=-6, claw=-20)), (1.3, dict(wing=20))),
        "thrust": film(1.0, False, (0, dict(wing=20)), (.32, dict(wing=46, back=-20, neck_=-20, ahead=5, sweep=10)), (.5, dict(wing=-6, sweep=42, back=40, neck_=8, jaw=30, claw=40, ahead=-9, tail=-10)), (.78, dict(wing=0, sweep=36, back=34, claw=34, ahead=-7)), (1.0, dict(wing=20))),
        "cast": film(1.2, False, (0, dict(wing=20)), (.42, dict(wing=66, tip=12, sweep=20, back=-22)), (.6, dict(wing=-30, tip=-12, sweep=-34, back=6, jaw=34)), (.95, dict(wing=-22, sweep=-26, back=4, jaw=30)), (1.2, dict(wing=20))),
        "raise": film(1.7, False, (0, dict(wing=20)), (.45, dict(wing=-34, tip=-12, back=14, drop=-3)), (.9, dict(wing=62, tip=14, back=-30, neck_=-14, head_=-14, jaw=42, claw=-20, open_=20, drop=6)), (1.35, dict(wing=54, tip=10, back=-26, neck_=-14, head_=-18, jaw=38, claw=-20, drop=6)), (1.7, dict(wing=20))),
        "channel": film(.9, True, *beat(.9, back=-20, neck_=-8, jaw=34, claw=-14, sweep=-12)),
        "leap": film(1.6, False, (0, dict(wing=20)), (.28, dict(wing=56, back=-12, drop=-4)), (.5, dict(wing=-40, back=-30, drop=2)), (.85, dict(wing=40, tip=10, back=10, claw=-20)), (1.05, dict(wing=20, sweep=44, back=56, claw=20, jaw=30)), (1.2, dict(wing=-34, back=-16, claw=-60, open_=30, drop=-9)), (1.6, dict(wing=20))),
        "stagger": film(2, True, (0, dict(wing=-34, tip=-22, back=26, roll=8, neck_=24, head_=16, drop=-10, claw=-10)), (1, dict(wing=-28, tip=-26, back=30, roll=-6, neck_=28, head_=18, drop=-10.6, claw=-10, jaw=14)), (2, dict(wing=-34, tip=-22, back=26, roll=8, neck_=24, head_=16, drop=-10, claw=-10))),
        "enter": film(2.2, False, (0, dict(wing=-60, tip=-30, back=20, neck_=20, drop=10)), (.9, dict(wing=-56, tip=-30, back=20, neck_=20, drop=2)), (1.5, dict(wing=60, tip=14, back=-30, neck_=-14, head_=-16, jaw=44, claw=-20, drop=4)), (1.85, dict(wing=52, tip=10, back=-26, head_=-18, jaw=38, drop=4)), (2.2, dict(wing=34, tip=-14)), **BORN),
        "bow": film(2.2, False, (0, dict(wing=20)), (.6, dict(wing=-20, back=26, neck_=14)), (1.2, dict(wing=60, back=-20, drop=6)), (1.6, dict(wing=-30, back=-30, drop=16)), (2.2, dict(wing=40, drop=30)), **AWAY),
        "defeat": film(2.8, False, (0, dict(wing=20)), (.35, dict(wing=60, back=-34, neck_=-20, jaw=44, drop=3)), (.9, dict(wing=-10, tip=-20, back=20, roll=30, drop=-9)), (1.4, dict(wing=-20, tip=-26, back=24, roll=16, neck_=30, head_=20, drop=-12)), (2.8, dict(wing=-20, tip=-26, back=24, roll=16, neck_=30, head_=20, drop=-12)), **gone),
    }
    out["glide"], out["aura"] = out["walk"], (9, True, {"cola1__scale": {0: [1, 1, 1], 9: [1, 1, 1]}})
    return bundle(out)


def serpent():
    """A column of five segments that comes out of the water, and a tail that shows behind it."""
    REST = (-24, -14, 12, 30, 26)

    def pose(bend=(0, 0, 0, 0, 0), turn=0, lean=0, head_=0, yaw=0, jaw=0, tail=0, wag=0, sink=0, ahead=0):
        made = {f"anillo{i + 1}": [REST[i] + bend[i], turn / 5, lean / 5] for i in range(5)}
        level = sum(REST) + sum(bend)                        # The head looks ahead whatever the column does.
        made.update({"cabeza": [head_ - level * .92, yaw, 0], "boca": [jaw, 0, 0], "cola1": [18 + tail, wag * .4, wag * .5], "cola2": [-26 + tail, 0, wag * .6], "cola3": [-30 + tail, 0, wag], "root__position": [0, sink, ahead], "espuma__position": [0, -sink, -ahead]})
        return made

    def film(length, loop, *frames, **more):
        tracks = {}
        for t, values in frames:
            for bone, value in pose(**values).items():
                tracks.setdefault(bone, {})[t] = [round(v, 2) for v in value]
        tracks.update(more)
        return length, loop, tracks

    up, strike = (-3, -8, -12, -12, -10), (34, 26, 18, 8, 0)
    whole = {"espuma__scale": {0: [1, 1, 1], 9: [1, 1, 1]}}
    out = {
        "idle": film(3.2, True, (0, dict(lean=-14, turn=-6, wag=-16)), (1.6, dict(lean=14, turn=6, wag=16, jaw=8, bend=(2, 3, -2, -3, 0))), (3.2, dict(lean=-14, turn=-6, wag=-16))),
        "walk": film(1.4, True, (0, dict(lean=-26, turn=-14, wag=-26, bend=(8, 4, 0, 0, 0))), (.7, dict(lean=26, turn=14, wag=26, bend=(8, 4, 0, 0, 0))), (1.4, dict(lean=-26, turn=-14, wag=-26, bend=(8, 4, 0, 0, 0)))),
        "slash": film(.9, False, (0, {}), (.28, dict(turn=70, lean=20, bend=(4, 6, 6, 4, 0), yaw=-20, jaw=10)), (.45, dict(turn=-40, lean=-30, bend=(22, 18, 12, 4, 0), yaw=16, jaw=30)), (.62, dict(turn=-74, lean=-30, bend=(16, 14, 10, 4, 0), yaw=20, jaw=12)), (.9, {})),
        "backhand": film(.9, False, (0, dict(turn=-40)), (.28, dict(turn=-70, lean=-20, bend=(4, 6, 6, 4, 0), yaw=20, jaw=10)), (.45, dict(turn=40, lean=30, bend=(22, 18, 12, 4, 0), yaw=-16, jaw=30)), (.62, dict(turn=74, lean=30, bend=(16, 14, 10, 4, 0), yaw=-20, jaw=12)), (.9, {})),
        "slam": film(1.3, False, (0, {}), (.42, dict(bend=up, head_=14, jaw=20, tail=8)), (.55, dict(bend=tuple(v * 1.2 for v in up), head_=16, jaw=24, tail=10)), (.7, dict(bend=(40, 30, 16, 0, -14), head_=14, jaw=6, tail=-14)), (1.0, dict(bend=(36, 28, 14, 0, -12), head_=12, tail=-8)), (1.3, {})),
        "thrust": film(1.0, False, (0, {}), (.32, dict(bend=(-16, -10, 20, 26, 10), head_=4, jaw=16)), (.5, dict(bend=strike, head_=-4, jaw=44, ahead=-5)), (.75, dict(bend=(28, 22, 16, 8, 0), jaw=4, ahead=-4)), (1.0, {})),
        "cast": film(1.2, False, (0, {}), (.42, dict(bend=up, head_=-18, jaw=6)), (.6, dict(bend=(16, 12, 8, 4, 0), head_=6, jaw=44)), (.95, dict(bend=(14, 10, 8, 4, 0), head_=4, jaw=40)), (1.2, {})),
        "raise": film(1.7, False, (0, {}), (.45, dict(bend=(16, 14, 8, 6, 0), head_=14, sink=-8)), (.9, dict(bend=(12, 0, -14, -26, -22), head_=-34, jaw=46, sink=3, tail=14)), (1.35, dict(bend=(12, 0, -14, -24, -20), head_=-36, jaw=42, sink=3, wag=16, tail=14)), (1.7, {})),
        "channel": film(2, True, (0, dict(bend=(8, 0, -8, -14, -12), head_=-22, jaw=34, turn=-30, wag=-24)), (1, dict(bend=(8, 0, -8, -14, -12), head_=-26, jaw=40, turn=30, wag=24)), (2, dict(bend=(8, 0, -8, -14, -12), head_=-22, jaw=34, turn=-30, wag=-24))),
        # It dives and comes out where it falls.
        "leap": film(1.6, False, (0, {}), (.28, dict(bend=up, head_=20)), (.45, dict(bend=(30, 26, 20, 16, 0), head_=40, sink=-26)), (.6, dict(sink=-52)), (1.0, dict(sink=-50, bend=(20, 10, -10, -20, -10), head_=-30)), (1.2, dict(sink=4, bend=(10, -2, -16, -26, -20), head_=-34, jaw=46)), (1.6, {})),
        "stagger": film(2, True, (0, dict(bend=(38, 24, 10, 6, 12), head_=30, lean=16, jaw=14, sink=-3)), (1, dict(bend=(40, 26, 12, 6, 12), head_=34, lean=4, jaw=20, sink=-3.6)), (2, dict(bend=(38, 24, 10, 6, 12), head_=30, lean=16, jaw=14, sink=-3))),
        "enter": film(2.2, False, (0, dict(sink=-52)), (.9, dict(sink=-48, bend=(20, 10, 0, 0, 0))), (1.4, dict(sink=4, bend=(12, 0, -14, -26, -22), head_=-34, jaw=48)), (1.85, dict(sink=2, bend=(12, 0, -12, -22, -18), head_=-34, jaw=42, wag=18)), (2.2, {})),
        "bow": film(2.2, False, (0, {}), (.7, dict(bend=(20, 16, 10, 6, 0), head_=20)), (1.2, dict(bend=(18, 14, 10, 6, 0), head_=20)), (2.1, dict(sink=-56)), (2.2, dict(sink=-56))),
        "defeat": film(2.8, False, (0, {}), (.4, dict(bend=(6, -4, -18, -30, -24), head_=-38, jaw=50)), (1.0, dict(bend=(40, 26, 12, 8, 14), head_=36, lean=30, jaw=16)), (1.5, dict(bend=(44, 28, 12, 8, 14), head_=40, lean=36, jaw=8)), (2.2, dict(bend=(44, 28, 12, 8, 14), head_=40, lean=36, sink=-20)), (2.75, dict(bend=(44, 28, 12, 8, 14), head_=40, lean=36, sink=-56)), (2.8, dict(sink=-56, bend=(44, 28, 12, 8, 14), head_=40, lean=36))),
    }
    out["glide"], out["aura"] = out["walk"], (9, True, whole)
    return bundle(out)


def heads():
    """Three necks over one trunk: each of them does the same a little later than the one before."""
    REST = (-22, 24, 40)

    def neck(k, reach=0, up=0, yaw=0, jaw=0, head_=0):
        side = {1: 0, 2: 1, 3: -1}[k]                       # The right neck leans to the right.
        bend = [REST[0] - up * .6 + reach * .7, REST[1] - up * .5 + reach * .3, REST[2] - up * .7 - reach * .5]
        return {f"cuello{k}a": [bend[0], yaw * .5 + side * 24, -side * 22], f"cuello{k}b": [bend[1], yaw * .3, 0], f"cuello{k}c": [bend[2], yaw * .2 - side * 14, side * 10], f"cabeza{k}": [head_ - sum(bend) * .9, 0, 0], f"boca{k}": [jaw, 0, 0]}

    def film(length, loop, *frames, lag=.0, **more):
        """Each frame: time, what every neck does, and what changes for one of them."""
        tracks = {}
        for t, every, *own in frames:
            own = own[0] if own else {}
            trunk = {key: every.get(key, 0) for key in ("tilt", "roll", "squat")}
            tracks.setdefault("cuerpo", {})[t] = [trunk["tilt"], 0, trunk["roll"]]
            tracks.setdefault("cuerpo__position", {})[t] = [0, trunk["squat"], 0]
            for k in (1, 2, 3):
                values = {**{key: value for key, value in every.items() if key not in trunk}, **own.get(k, {})}
                late = min(length, t + lag * (k - 1)) if 0 < t < length else t
                for bone, value in neck(k, **values).items():
                    tracks.setdefault(bone, {})[round(late, 4)] = [round(v, 2) for v in value]
        tracks.update(more)
        return length, loop, tracks

    out = {
        "idle": film(3.4, True, (0, dict(yaw=-6), {2: dict(yaw=8, up=6), 3: dict(yaw=-10)}), (1.7, dict(yaw=6, up=8, jaw=10), {2: dict(yaw=-6, jaw=16), 3: dict(yaw=8, up=10)}), (3.4, dict(yaw=-6), {2: dict(yaw=8, up=6), 3: dict(yaw=-10)})),
        "walk": film(1.2, True, (0, dict(reach=8, yaw=-10, roll=-3)), (.6, dict(reach=12, yaw=10, up=6, roll=3, squat=.8)), (1.2, dict(reach=8, yaw=-10, roll=-3))),
        "slash": film(.9, False, (0, {}), (.26, dict(yaw=54, up=16, jaw=20)), (.42, dict(yaw=-10, reach=52, jaw=40)), (.6, dict(yaw=-54, reach=34, jaw=8)), (.9, {}), lag=.03),
        "backhand": film(.9, False, (0, dict(yaw=-30)), (.26, dict(yaw=-54, up=16, jaw=20)), (.42, dict(yaw=10, reach=52, jaw=40)), (.6, dict(yaw=54, reach=34, jaw=8)), (.9, {}), lag=.03),
        "slam": film(1.3, False, (0, {}), (.42, dict(up=48, jaw=24, tilt=-6)), (.55, dict(up=52, jaw=26, tilt=-7)), (.7, dict(reach=74, jaw=6, tilt=8, squat=-1.4)), (1.0, dict(reach=66, tilt=6, squat=-1)), (1.3, {})),
        "thrust": film(1.0, False, (0, {}), (.3, dict(up=34, jaw=14)), (.5, dict(reach=64, jaw=46), {2: dict(reach=30, up=10), 3: dict(reach=30, up=10)}), (.72, dict(reach=50, jaw=4), {2: dict(reach=58, jaw=40), 3: dict(reach=58, jaw=40)}), (1.0, {})),
        "cast": film(1.2, False, (0, {}), (.42, dict(up=40, head_=-14, jaw=8)), (.6, dict(reach=24, jaw=46)), (.95, dict(reach=22, jaw=42)), (1.2, {}), lag=.05),
        "raise": film(1.7, False, (0, {}), (.45, dict(reach=26, head_=10, squat=-1.4)), (.9, dict(up=54, head_=-34, jaw=46, squat=1)), (1.35, dict(up=50, head_=-36, jaw=42, yaw=8, squat=1)), (1.7, {}), lag=.04),
        "channel": film(2, True, (0, dict(up=36, head_=-22, jaw=34, yaw=-14)), (1, dict(up=44, head_=-26, jaw=42, yaw=14)), (2, dict(up=36, head_=-22, jaw=34, yaw=-14))),
        "leap": film(1.6, False, (0, {}), (.28, dict(reach=20, squat=-3)), (.6, dict(up=30, squat=2, jaw=20)), (1.02, dict(up=44, jaw=36)), (1.2, dict(reach=60, squat=-2)), (1.6, {})),
        "stagger": film(2, True, (0, dict(reach=60, head_=34, roll=4, jaw=12, squat=-1.4), {2: dict(yaw=20), 3: dict(yaw=-16)}), (1, dict(reach=66, head_=38, roll=-3, jaw=20, squat=-1.8), {2: dict(yaw=14), 3: dict(yaw=-22)}), (2, dict(reach=60, head_=34, roll=4, jaw=12, squat=-1.4), {2: dict(yaw=20), 3: dict(yaw=-16)})),
        "enter": film(2.2, False, (0, dict(reach=50, head_=20)), (.9, dict(reach=46, head_=20)), (1.45, dict(up=54, head_=-34, jaw=48)), (1.85, dict(up=50, head_=-36, jaw=42, yaw=10)), (2.2, {}), lag=.06, **BORN),
        "bow": film(2.2, False, (0, {}), (.7, dict(reach=50, head_=20)), (1.4, dict(reach=50, head_=20)), (2.2, {}), **AWAY),
        "defeat": film(2.8, False, (0, {}), (.4, dict(up=56, head_=-38, jaw=50)), (1.0, dict(reach=70, head_=40, jaw=16, squat=-2), {1: dict(up=20, jaw=40)}), (1.5, dict(reach=76, head_=44, jaw=6, squat=-3)), (2.8, dict(reach=76, head_=44, jaw=6, squat=-3)), lag=.08, **GONE),
    }
    out["glide"], out["aura"] = out["walk"], (9, True, {"raices__scale": {0: [1, 1, 1], 4.5: [1.03, 1, 1.03], 9: [1, 1, 1]}})
    return bundle(out)


def floating():
    """Two hands that move by themselves around a crowned body."""
    def pose(back=0, twist=0, head_=0, yaw=0, drop=0, ahead=0, rd=(0, 0, 0), ri=(0, 0, 0), pd=(0, 0, 0), pi=(0, 0, 0), grip=0, curl=0, drift=0, crown=0):
        """r turns a hand and p moves it; grip closes the fingers."""
        made = {"cuerpo": [back, twist, 0], "cabeza": [head_, yaw, 0], "root__position": [0, 11 + drop, ahead], "corona__position": [0, crown, 0], "mano_d": list(rd), "mano_i": list(ri), "mano_d__position": list(pd), "mano_i__position": list(pi), "dedos_d": [-grip, 0, 0], "dedos_i": [-grip, 0, 0]}
        for k in range(6):
            angle = math.tau * (k + .5) / 6
            out, side = 10 + curl, math.sin(drift + k * 1.3) * 9
            made[f"tent{k}a"] = [math.sin(angle) * out + side * .4, 0, -math.cos(angle) * out + side * .3]
            made[f"tent{k}b"] = [math.sin(angle) * out * .8 - side, 0, -math.cos(angle) * out * .8]
            made[f"tent{k}c"] = [-math.sin(angle) * out * .9 + side * 1.6, 0, math.cos(angle) * out * .9]
        return made

    def film(length, loop, *frames, **more):
        tracks = {}
        for t, values in frames:
            for bone, value in pose(**values).items():
                tracks.setdefault(bone, {})[t] = [round(v, 2) for v in value]
        tracks.update(more)
        return length, loop, tracks

    full = math.tau
    out = {
        "idle": film(4, True, (0, dict(grip=18)), (1, dict(drop=1, drift=full / 4, pd=(0, 1, 0), pi=(0, -.6, 0), grip=22)), (2, dict(drop=1.8, drift=full / 2, pd=(0, 1.6, 0), pi=(0, -1, 0), crown=1, grip=26)), (3, dict(drop=1, drift=full * .75, pd=(0, .6, 0), pi=(0, -.4, 0), grip=22)), (4, dict(drift=full, grip=18))),
        "walk": film(2, True, (0, dict(back=12, head_=-8, curl=10, rd=(-20, 0, 0), ri=(-20, 0, 0), grip=40)), (1, dict(back=14, head_=-10, curl=16, drift=full / 2, drop=1, rd=(-26, 0, 0), ri=(-26, 0, 0), grip=46)), (2, dict(back=12, head_=-8, curl=10, drift=full, rd=(-20, 0, 0), ri=(-20, 0, 0), grip=40))),
        "slash": film(.9, False, (0, dict(grip=18)), (.28, dict(twist=24, yaw=-16, rd=(-40, 30, 30), pd=(0, 8, 8), grip=0)), (.45, dict(twist=-14, yaw=10, back=6, rd=(-80, -20, 0), pd=(0, -6, -16), grip=20)), (.62, dict(twist=-26, yaw=18, back=4, rd=(-70, -60, 0), pd=(0, -8, -14), grip=30)), (.9, dict(grip=18))),
        "backhand": film(.9, False, (0, dict(grip=18)), (.28, dict(twist=-24, yaw=16, ri=(-40, -30, -30), pi=(0, 8, 8), grip=0)), (.45, dict(twist=14, yaw=-10, back=6, ri=(-80, 20, 0), pi=(0, -6, -16), grip=20)), (.62, dict(twist=26, yaw=-18, back=4, ri=(-70, 60, 0), pi=(0, -8, -14), grip=30)), (.9, dict(grip=18))),
        "slam": film(1.3, False, (0, dict(grip=18)), (.42, dict(back=-14, head_=8, drop=4, pd=(0, 22, -2), pi=(0, 22, -2), grip=86, crown=3)), (.55, dict(back=-16, head_=8, drop=5, pd=(0, 24, -2), pi=(0, 24, -2), grip=90, crown=3)), (.7, dict(back=20, head_=-10, drop=-4, pd=(0, -16, -12), pi=(0, -16, -12), grip=90, curl=20)), (1.0, dict(back=16, head_=-8, drop=-3, pd=(0, -16, -12), pi=(0, -16, -12), grip=90, curl=14)), (1.3, dict(grip=18))),
        "thrust": film(1.0, False, (0, dict(grip=18)), (.32, dict(twist=20, rd=(-60, 0, 0), pd=(0, 4, 12), grip=88)), (.5, dict(twist=-16, back=10, rd=(-90, 0, 0), pd=(0, 0, -26), grip=90)), (.76, dict(twist=-14, back=8, rd=(-90, 0, 0), pd=(0, 0, -24), grip=70)), (1.0, dict(grip=18))),
        "cast": film(1.2, False, (0, dict(grip=18)), (.42, dict(back=-8, rd=(-30, 0, 10), ri=(-30, 0, -10), pd=(0, 4, 6), pi=(0, 4, 6), grip=80, crown=2)), (.6, dict(back=8, rd=(-100, 0, 0), ri=(-100, 0, 0), pd=(0, 4, -12), pi=(0, 4, -12), grip=-14, crown=-1)), (.95, dict(back=6, rd=(-98, 0, 0), ri=(-98, 0, 0), pd=(0, 4, -11), pi=(0, 4, -11), grip=-10)), (1.2, dict(grip=18))),
        "raise": film(1.7, False, (0, dict(grip=18)), (.45, dict(back=12, pd=(0, -8, 0), pi=(0, -8, 0), grip=70, drop=-2)), (.9, dict(back=-14, head_=-14, drop=5, rd=(-176, 0, 14), ri=(-176, 0, -14), pd=(0, 26, 0), pi=(0, 26, 0), grip=-20, crown=5, curl=24)), (1.35, dict(back=-12, head_=-14, drop=5, rd=(-172, 0, 18), ri=(-172, 0, -18), pd=(0, 27, 0), pi=(0, 27, 0), grip=-12, crown=5, curl=20, drift=2)), (1.7, dict(grip=18))),
        "channel": film(2, True, (0, dict(head_=-10, drop=3, rd=(-90, 0, 60), ri=(-90, 0, -60), pd=(0, 8, -2), pi=(0, 8, -2), grip=10, crown=4, curl=22)), (1, dict(head_=-14, drop=5, rd=(-90, 0, 74), ri=(-90, 0, -74), pd=(0, 10, -2), pi=(0, 10, -2), grip=30, crown=6, curl=34, drift=full / 2)), (2, dict(head_=-10, drop=3, rd=(-90, 0, 60), ri=(-90, 0, -60), pd=(0, 8, -2), pi=(0, 8, -2), grip=10, crown=4, curl=22, drift=full))),
        "leap": film(1.6, False, (0, dict(grip=18)), (.28, dict(back=14, drop=-5, grip=80)), (.6, dict(back=-14, pd=(0, 16, 0), pi=(0, 16, 0), grip=90, curl=30)), (1.02, dict(back=-20, pd=(0, 26, 0), pi=(0, 26, 0), grip=90, curl=40, crown=4)), (1.2, dict(back=22, drop=-7, pd=(0, -14, -10), pi=(0, -14, -10), grip=90, curl=40)), (1.6, dict(grip=18))),
        "stagger": film(2, True, (0, dict(back=26, head_=22, drop=-8, pd=(0, -14, 0), pi=(0, -16, 0), rd=(-70, 0, 0), ri=(-70, 0, 0), grip=0, crown=-1, curl=30)), (1, dict(back=30, head_=26, drop=-9, pd=(0, -14, 0), pi=(0, -16, 0), rd=(-74, 0, 0), ri=(-74, 0, 0), grip=10, crown=-1, curl=34, drift=full / 2)), (2, dict(back=26, head_=22, drop=-8, pd=(0, -14, 0), pi=(0, -16, 0), rd=(-70, 0, 0), ri=(-70, 0, 0), grip=0, crown=-1, curl=30, drift=full))),
        "enter": film(2.2, False, (0, dict(back=30, head_=20, drop=16, grip=90, crown=-3)), (.9, dict(back=30, head_=20, drop=6, grip=90, crown=-3)), (1.5, dict(back=-14, head_=-14, drop=5, rd=(-150, 0, 40), ri=(-150, 0, -40), pd=(0, 20, 0), pi=(0, 20, 0), grip=-20, crown=6, curl=30)), (1.85, dict(back=-12, head_=-12, drop=4, rd=(-140, 0, 40), ri=(-140, 0, -40), pd=(0, 18, 0), pi=(0, 18, 0), grip=-10, crown=5, curl=26)), (2.2, dict(grip=18)), **BORN),
        "bow": film(2.2, False, (0, dict(grip=18)), (.7, dict(back=20, head_=16, rd=(-50, -40, 0), pd=(0, 0, -8))), (1.4, dict(back=20, head_=16, rd=(-50, -40, 0), pd=(0, 0, -8))), (2.2, dict(drop=10)), **AWAY),
        "defeat": film(2.8, False, (0, dict(grip=18)), (.4, dict(back=-20, head_=-24, rd=(-120, 0, 50), ri=(-120, 0, -50), pd=(0, 10, 4), pi=(0, 10, 4), grip=-20, crown=10, curl=40)), (1.1, dict(back=26, head_=24, drop=-10, pd=(0, -22, 0), pi=(0, -22, 0), rd=(-80, 0, 0), ri=(-80, 0, 0), crown=-1, curl=20)), (2.8, dict(back=30, head_=28, drop=-11, pd=(0, -22, 0), pi=(0, -22, 0), rd=(-86, 0, 0), ri=(-86, 0, 0), crown=-1, curl=20)), **GONE),
    }
    out["glide"], out["aura"] = out["walk"], (12, True, {"aura": {0: [0, 0, 0], 12: [0, 360, 0]}})
    return bundle(out)


# ---------- files ----------
def make(name, size=256):
    """The model and its clips as they are written, and the sheet that they use: a bigger one if the pieces do not fit."""
    try:
        return assemble(name, size)
    except AssertionError:
        return assemble(name, size * 2)


def assemble(name, size):
    look, shape, clips = BEASTS[name]()
    look.rng = random.Random(name)
    sheet, bones = Sheet(look, size), []
    for bone, (parent, *pivot) in shape.pivots.items():
        made = {"name": bone, "pivot": [round(v, 3) for v in pivot]}
        if parent:
            made["parent"] = parent
        pieces = shape.parts.get(bone)
        if pieces:
            made["cubes"] = [sheet.cube(piece) for piece in pieces]
        bones.append(made)
    for clip in clips.values():                             # Not every beast has every bone that the common poses move.
        clip["bones"] = {bone: moves for bone, moves in clip["bones"].items() if bone in shape.pivots}
    return bones, clips, sheet


def build(name):
    bones, clips, sheet = make(name)
    write_json(ASSETS / f"geo/beast/{name}.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
        "identifier": f"geometry.beast_{name}", "texture_width": sheet.size, "texture_height": sheet.size, "visible_bounds_width": 12, "visible_bounds_height": 10, "visible_bounds_offset": [0, 3, 0]}, "bones": bones}]})
    write_json(ASSETS / f"animations/beast/{name}.animation.json", {"format_version": "1.8.0", "animations": clips})
    write_png(ASSETS / f"textures/entity/beast/{name}.png", sheet.skin)
    write_png(ASSETS / f"textures/entity/beast/{name}_glowmask.png", sheet.light)
    print(f"{name}: {sum(len(b.get('cubes', [])) for b in bones)} cubes, sheet used to row {sheet.used}")


if __name__ == "__main__":
    for each in sys.argv[1:] or BEASTS:
        build(each)
