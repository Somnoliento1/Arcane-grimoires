"""Builds the corrupted mages: model, texture and glow, all starting from the first one that was made.

geo/mago_corrupto.geo.json and its texture are no longer a mob of the game, only what all of them come from. They keep his body, his book and the names of his bones, so whatever poses him poses them too. Here his clothes are dyed
and each one gets the pieces that tell him apart. Their clips come out of blender/mages.py. Run this again after changing
that model. Usage:
  python scripts/mage_assets.py [ash_mage stone_mage thunder_mage tide_mage gale_mage thorn_mage frost_mage shadow_mage steel_mage]
"""
import copy
import json
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
PX = 8            # Pixels of the sheet for each unit of the model.
GRAIN = 2         # Pixels of the sheet for each visible one.
WIDTH, FREE, HEIGHT = 128, 128, 160  # In units. The new pieces go below the sheet of the corrupted mage.
TALL = {"tide_mage": 192, "gale_mage": 192, "thorn_mage": 224, "frost_mage": 192, "shadow_mage": 192, "steel_mage": 224}
BOOK = 104        # The book is painted from this row on and keeps its colours.
HAT = range(7, 17)


# ---------- dyes: what every colour of the corrupted mage turns into, as hue, saturation and brightness ----------
def dye(sheet, colours):
    rgb, alpha = sheet[..., :3] / 255.0, sheet[..., 3:]
    top, low = rgb.max(-1), rgb.min(-1)
    span = np.where(top - low < 1e-6, 1, top - low)
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    hue = np.where(top == r, ((g - b) / span) % 6, np.where(top == g, (b - r) / span + 2, (r - g) / span + 4)) * 60
    sat = np.where(top < 1e-6, 0, (top - low) / np.where(top < 1e-6, 1, top))
    kinds = {"cloth": (hue > 205) & (hue < 255), "lining": (hue >= 255) & (hue < 345), "trim": (hue > 25) & (hue < 75), "glow": (hue > 150) & (hue <= 205)}
    out = rgb.copy()
    plain = sat < .16
    for kind, mask in kinds.items():
        h, s, v = colours[kind]
        mask = mask & ~plain
        out[mask] = paint(h, s, np.clip(top[mask] * v, 0, 1))
    h, s, v = colours["bone"]
    bone = plain & (top > .3)
    out[bone] = paint(h, s, np.clip(top[bone] * v, 0, 1))
    out[BOOK * PX:] = rgb[BOOK * PX:]
    glow = kinds["glow"] & ~plain & (top > .55)
    glow[BOOK * PX:] = False
    return np.concatenate([out * 255, alpha], -1), glow


def paint(h, s, v):
    v = np.asarray(v, float)
    i, f = int(h // 60) % 6, h / 60 % 1
    p, q, t = v * (1 - s), v * (1 - s * f), v * (1 - s * (1 - f))
    return np.stack([(v, q, p, p, t, v)[i], (t, v, v, q, p, p)[i], (p, p, t, v, v, q)[i]], -1)


# ---------- brushes: each returns the visible pixels of a face and which of them give light ----------
def tones(rng, w, h, palette, clumps=.45):
    """Speckles that stick together, like the ones of the game's own blocks."""
    field = np.array([[rng.random() for _ in range(w)] for _ in range(h)])
    soft = sum(np.roll(field, (a, b), (0, 1)) for a in (-1, 0, 1) for b in (-1, 0, 1)) / 9
    field = field * (1 - clumps) * .3 + soft * clumps * 1.9
    order = np.argsort(np.argsort(field, None)).reshape(h, w) / max(1, w * h)
    return np.array(palette, float)[np.minimum((order * len(palette)).astype(int), len(palette) - 1)]


def rock(rng, w, h, palette, moss=None, crack=None, amount=.5):
    face = tones(rng, w, h, palette)
    face[0] *= 1.16
    face[:, 0] *= 1.07
    face[-1] *= .78
    face[:, -1] *= .88
    lit = np.zeros((h, w), bool)
    for _ in range(int(w * h / 60 * amount) + (rng.random() < amount and w * h > 12)):
        x, y = rng.randrange(w), rng.randrange(h)
        for _ in range(rng.randint(3, 7)):
            if 0 <= x < w and 0 <= y < h:
                face[y, x] = crack if crack is not None else face[y, x] * .55
                lit[y, x] = crack is not None
            if rng.random() < .55:
                y += 1
            else:
                x += rng.choice((-1, 1))
    if moss is not None:
        for x in range(w):
            for y in range(min(h, rng.choice((0, 1, 1, 2, 3)))):
                face[y, x] = moss[rng.randrange(len(moss))]
                lit[y, x] = False
    return np.clip(face, 0, 255), lit


def crystal(rng, w, h, dark, light):
    face = np.zeros((h, w, 3))
    for y in range(h):
        for x in range(w):
            t = 1 - y / max(1, h - 1) * .75 + (rng.random() - .5) * .22 + (.18 if x == 0 else -.12 if x == w - 1 else 0)
            face[y, x] = np.array(dark) + (np.array(light) - np.array(dark)) * min(1, max(0, t))
    return face, np.ones((h, w), bool)


def ramp(rng, w, h, foot, tip, light=0):
    """From the foot, below, to the tip. The lit part is the upper one."""
    face, lit = np.zeros((h, w, 3)), np.zeros((h, w), bool)
    for y in range(h):
        for x in range(w):
            t = 1 - (y + .5) / h + (rng.random() - .5) * .3
            face[y, x] = (np.array(foot) + (np.array(tip) - np.array(foot)) * min(1, max(0, t))) * (1.1 if x == 0 else .9 if x == w - 1 else 1)
            lit[y, x] = t > 1 - light
    return np.clip(face, 0, 255), lit


def cloth(rng, w, h, palette, torn=0, hem=None, trim=None):
    """Folded cloth whose lower edge is torn; the hem is the colour of what is burning it."""
    face = np.zeros((h, w, 4))
    lit = np.zeros((h, w), bool)
    folds = [rng.random() for _ in range(w)]
    for x in range(w):
        long = h - (int(torn * (rng.random() ** 1.4)) if torn else 0)
        for y in range(long):
            shade = .8 + .3 * folds[x // 2] + (rng.random() - .5) * .1 - .12 * y / h
            face[y, x, :3] = np.array(palette[rng.random() < .16]) * shade
            face[y, x, 3] = 255
        if trim is not None and x in (0, w - 1):
            face[:long, x, :3] = trim
        if hem is not None:
            for k in range(rng.choice((1, 1, 2))):
                if long - 1 - k >= 0:
                    face[long - 1 - k, x, :3] = hem[k]
                    lit[long - 1 - k, x] = True
    return np.clip(face, 0, 255), lit


def bell(rng, w, h, palette, vein, lights=0.0, rim=0):
    """Skin of a jellyfish: soft veins that run down it, freckles that glow and, below, a lit edge."""
    face, lit = tones(rng, w, h, palette, .7), np.zeros((h, w), bool)
    start = rng.randrange(4)
    for x in range(w):
        wave = .5 + .5 * math.cos((x + start) * math.tau / 5)
        face[:, x] = face[:, x] * (.86 + .2 * wave) + np.array(vein) * .16 * wave
    face *= np.linspace(1.12, .86, h)[:, None, None]
    for _ in range(round(w * h * lights)):
        x, y = rng.randrange(w), rng.randrange(h)
        face[y, x], lit[y, x] = vein, True
    if rim:
        face[-rim:] = np.array(vein) * np.array([.8 + .2 * rng.random() for _ in range(w)])[None, :, None]
        lit[-rim:] = True
    return np.clip(face, 0, 255), lit


def ribbon(rng, w, h, top, tip, light=.3):
    """A strand that narrows, with ruffled sides and a tip that glows."""
    face, lit = np.zeros((h, w, 4)), np.zeros((h, w), bool)
    phase = rng.random() * 6
    for y in range(h):
        t = y / max(1, h - 1)
        for x in range(w):
            if w > 3 and x in (0, w - 1) and math.sin(y * 1.25 + phase + (x > 0) * 2) > .25:
                continue
            shade = (.88 + .2 * rng.random()) * (1.1 if x == w // 2 else 1)
            face[y, x] = [*np.clip((np.array(top) + (np.array(tip) - np.array(top)) * t ** 1.4) * shade, 0, 255), 255]
            lit[y, x] = t > 1 - light
    return face, lit


def feather(rng, w, h, light, tip):
    """A shaft down the middle, barbs to both sides, a few splits and a rounded end."""
    face, middle = np.zeros((h, w, 4)), (w - 1) / 2
    splits = {(rng.randrange(h), side) for _ in range(max(1, h // 5)) for side in (-1, 1)}
    for y in range(h):
        t = (y + .5) / h
        half = (w / 2) * min(1, .62 + t * 2, math.sqrt(max(0, (1 - t) * 4.5)))
        for x in range(w):
            off = x - middle
            if abs(off) > half or (y, 1 if off > 0 else -1) in splits and abs(off) > w * .22:
                continue
            shade = 1.08 if abs(off) < .6 else .96 - .08 * ((y + int(abs(off))) % 2)
            colour = np.array(light) + (np.array(tip) - np.array(light)) * min(1, max(0, t * 1.7 - .7))
            face[y, x] = [*np.clip(colour * shade, 0, 255), 255]
    return face, np.zeros((h, w), bool)


def leaves(rng, w, h, palette):
    """Leaves of the game's trees: clumps with holes, more of them below."""
    face = np.zeros((h, w, 4))
    face[..., :3], face[..., 3] = tones(rng, w, h, palette, .4), 255
    for y in range(h):
        for x in range(w):
            if rng.random() < .1 + .5 * max(0, (y + 1) / h - .72) / .28:
                face[y, x] = 0
    return face, np.zeros((h, w), bool)


def plate(rng, w, h, colour):
    """Hammered metal: light from above, an edge that shines, one below that does not and a few dents."""
    face = np.zeros((h, w, 3))
    for y in range(h):
        for x in range(w):
            rim = 1.2 if y == 0 or x == 0 else .78 if y == h - 1 or x == w - 1 else 1
            face[y, x] = np.array(colour) * (1.08 - .18 * y / max(1, h - 1)) * rim * (1 + .035 * (rng.random() * 2 - 1)) * (.88 if rng.random() < .05 else 1)
    return np.clip(face, 0, 255), np.zeros((h, w), bool)


def edge(rng, w, h, flat, sharp):
    """The flat of a blade between its two edges."""
    face = np.zeros((h, w, 3))
    for x in range(w):
        face[:, x] = np.array(sharp if x in (0, w - 1) and w > 1 else flat) * (.92 if x > w / 2 else 1.06)
    return np.clip(face * np.array([.95 + .1 * rng.random() for _ in range(h)])[:, None, None], 0, 255), np.zeros((h, w), bool)


CHAR = [(37, 31, 29), (43, 36, 33), (50, 42, 38), (58, 48, 43)]
SLATE = [(104, 98, 91), (117, 111, 101), (128, 120, 109), (140, 131, 119)]
WINE = [(24, 14, 19), (33, 18, 24), (44, 22, 29), (56, 28, 35)]
MOSS = [(74, 92, 44), (92, 112, 52), (60, 78, 40)]
EMBER, HOT = (255, 122, 24), (255, 214, 110)
AMBER, HONEY = (196, 104, 20), (255, 226, 128)
CRIMSON, ROSE = (196, 12, 36), (255, 96, 108)
JELLY = [(18, 52, 78), (22, 66, 92), (28, 82, 106), (34, 98, 118)]
GLOW = (118, 246, 232)
RUST = [(74, 58, 52), (88, 70, 60), (102, 80, 66), (120, 74, 50)]
REEF = [(196, 66, 74), (214, 84, 82), (232, 108, 94)]
DOWN = [(196, 208, 204), (214, 224, 220), (230, 238, 234)]
BARK = [(58, 42, 30), (72, 53, 37), (88, 66, 45), (104, 80, 54)]
ICE = [(126, 178, 224), (150, 198, 236), (178, 216, 244), (206, 232, 250)]
FUR = [(218, 228, 238), (232, 240, 246), (246, 250, 253)]
NIGHT = [(20, 16, 30), (27, 21, 40), (35, 27, 52), (44, 34, 64)]
STYLES = {
    "char": lambda r, w, h: rock(r, w, h, CHAR, crack=EMBER, amount=.75),
    "iron": lambda r, w, h: rock(r, w, h, [(48, 41, 40), (60, 51, 48), (72, 61, 55)], amount=.2),
    "horn": lambda r, w, h: rock(r, w, h, [(38, 30, 28), (50, 39, 35), (62, 48, 42)], amount=.25),
    "horn_hot": lambda r, w, h: rock(r, w, h, [(120, 42, 14), (176, 62, 14), (222, 92, 18)], crack=HOT, amount=.8),
    "coal": lambda r, w, h: crystal(r, w, h, (228, 74, 10), HOT),
    "burnt_cape": lambda r, w, h: cloth(r, w, h, [(58, 40, 36), (92, 34, 24)], h * .16),
    "burnt_hem": lambda r, w, h: cloth(r, w, h, [(46, 33, 30), (76, 30, 22)], h * .62, [HOT, EMBER]),
    "rock": lambda r, w, h: rock(r, w, h, SLATE, amount=.55),
    "mossy": lambda r, w, h: rock(r, w, h, SLATE, moss=MOSS, amount=.5),
    "moss": lambda r, w, h: rock(r, w, h, [(84, 88, 58), (92, 112, 52), (74, 92, 44), (108, 102, 93)], amount=.1),
    "veined": lambda r, w, h: rock(r, w, h, SLATE, crack=(255, 184, 62), amount=.9),
    "amber": lambda r, w, h: crystal(r, w, h, AMBER, HONEY),
    "wine": lambda r, w, h: rock(r, w, h, WINE, amount=.2),
    "wine_cape": lambda r, w, h: cloth(r, w, h, [(44, 20, 28), (70, 18, 30)], 0, None, (176, 22, 40)),
    "wine_hem": lambda r, w, h: cloth(r, w, h, [(38, 17, 24), (62, 16, 27)], h * .42, None, (176, 22, 40)),
    "rod": lambda r, w, h: ramp(r, w, h, (70, 40, 42), (150, 60, 62)),
    "rod_tip": lambda r, w, h: crystal(r, w, h, CRIMSON, ROSE),
    "spark": lambda r, w, h: crystal(r, w, h, CRIMSON, ROSE),
    "hat": lambda r, w, h: ramp(r, w, h, (40, 20, 28), (58, 24, 34)),
    "hat_band": lambda r, w, h: rock(r, w, h, [(150, 18, 36), (182, 24, 44)], amount=0),
    "bell": lambda r, w, h: bell(r, w, h, JELLY, GLOW, .02),
    "bell_top": lambda r, w, h: bell(r, w, h, JELLY[1:], GLOW, .035),
    "bell_rim": lambda r, w, h: bell(r, w, h, JELLY, GLOW, .03, 2),
    "gills": lambda r, w, h: bell(r, w, h, [(70, 34, 92), (92, 44, 112), (112, 58, 130)], (214, 128, 226), .05),
    "frill": lambda r, w, h: ribbon(r, w, h, (34, 98, 118), GLOW, .4),
    "strand": lambda r, w, h: ribbon(r, w, h, (40, 104, 126), (70, 170, 178), 0),
    "strand_tip": lambda r, w, h: ribbon(r, w, h, (70, 170, 178), GLOW, .55),
    "veil": lambda r, w, h: ribbon(r, w, h, (104, 52, 124), (150, 80, 166), 0),
    "veil_tip": lambda r, w, h: ribbon(r, w, h, (150, 80, 166), (236, 170, 240), .3),
    "rust": lambda r, w, h: rock(r, w, h, RUST, moss=[(52, 104, 96), (44, 88, 86)], amount=.2),
    "chain": lambda r, w, h: rock(r, w, h, RUST, amount=.1),
    "reef": lambda r, w, h: rock(r, w, h, REEF, amount=.1),
    "reef_tip": lambda r, w, h: ramp(r, w, h, (232, 108, 94), (255, 206, 176)),
    "barnacle": lambda r, w, h: rock(r, w, h, [(150, 148, 134), (172, 168, 150), (194, 188, 168)], amount=.3),
    "feather": lambda r, w, h: feather(r, w, h, (236, 243, 239), (128, 176, 160)),
    "feather_dark": lambda r, w, h: feather(r, w, h, (150, 190, 176), (58, 98, 92)),
    "down": lambda r, w, h: rock(r, w, h, DOWN, amount=0),
    "beak": lambda r, w, h: ramp(r, w, h, (226, 166, 62), (246, 204, 110)),
    "beak_tip": lambda r, w, h: rock(r, w, h, [(58, 52, 50), (74, 66, 60)], amount=0),
    "sash": lambda r, w, h: cloth(r, w, h, [(222, 142, 58), (236, 164, 78)], h * .1),
    "sash_end": lambda r, w, h: cloth(r, w, h, [(206, 122, 48), (222, 142, 58)], h * .5),
    "wind_eye": lambda r, w, h: crystal(r, w, h, (140, 240, 200), (238, 255, 248)),
    "bark": lambda r, w, h: rock(r, w, h, BARK, crack=(38, 27, 20), amount=.5),
    "bark_moss": lambda r, w, h: rock(r, w, h, BARK, moss=[(82, 124, 46), (102, 146, 58), (66, 104, 40)], amount=.4),
    "antler": lambda r, w, h: rock(r, w, h, [(150, 124, 88), (170, 144, 104), (190, 166, 124)], amount=.2),
    "leaves": lambda r, w, h: leaves(r, w, h, [(58, 98, 36), (76, 122, 44), (96, 146, 56), (44, 78, 30)]),
    "leaf": lambda r, w, h: rock(r, w, h, [(58, 98, 36), (76, 122, 44), (96, 146, 56)], amount=.2),
    "thorn": lambda r, w, h: ramp(r, w, h, (74, 54, 38), (206, 62, 66)),
    "petal": lambda r, w, h: rock(r, w, h, [(176, 26, 46), (202, 40, 60), (224, 66, 80)], amount=0),
    "pollen": lambda r, w, h: crystal(r, w, h, (238, 178, 44), (255, 236, 140)),
    "shroom": lambda r, w, h: rock(r, w, h, [(176, 92, 40), (198, 110, 50), (216, 134, 70)], amount=.1),
    "shroom_gill": lambda r, w, h: rock(r, w, h, [(214, 196, 160), (230, 214, 182)], amount=0),
    "sap": lambda r, w, h: crystal(r, w, h, (150, 220, 60), (232, 255, 160)),
    "ice": lambda r, w, h: rock(r, w, h, ICE, crack=(236, 248, 255), amount=.6),
    "ice_dark": lambda r, w, h: rock(r, w, h, [(72, 118, 186), (90, 138, 204), (112, 160, 218)], crack=(176, 216, 248), amount=.5),
    "ice_tip": lambda r, w, h: crystal(r, w, h, (134, 196, 246), (240, 251, 255)),
    "fur": lambda r, w, h: rock(r, w, h, FUR, amount=0),
    "fur_hem": lambda r, w, h: cloth(r, w, h, [(214, 226, 238), (236, 243, 250)], h * .5),
    "frost_cape": lambda r, w, h: cloth(r, w, h, [(54, 84, 142), (68, 102, 164)], 0, None, (196, 222, 246)),
    "frost_hem": lambda r, w, h: cloth(r, w, h, [(48, 76, 132), (62, 94, 154)], h * .4, [(238, 246, 255), (176, 212, 244)]),
    "night": lambda r, w, h: rock(r, w, h, NIGHT, amount=.2),
    "night_cape": lambda r, w, h: cloth(r, w, h, [(26, 20, 40), (38, 28, 58)], 0),
    "night_hem": lambda r, w, h: cloth(r, w, h, [(22, 17, 34), (32, 24, 50)], h * .6, [(150, 84, 226), (88, 46, 146)]),
    "claw": lambda r, w, h: ramp(r, w, h, (196, 142, 255), (40, 28, 62)),
    "corona": lambda r, w, h: crystal(r, w, h, (134, 66, 226), (238, 210, 255)),
    "void": lambda r, w, h: rock(r, w, h, [(6, 5, 10), (10, 8, 16)], amount=0),
    "steel": lambda r, w, h: plate(r, w, h, (150, 161, 188)),
    "steel_dark": lambda r, w, h: plate(r, w, h, (76, 84, 108)),
    "gilt": lambda r, w, h: plate(r, w, h, (206, 168, 90)),
    "blade": lambda r, w, h: edge(r, w, h, (146, 160, 196), (238, 244, 255)),
    "soul": lambda r, w, h: crystal(r, w, h, (150, 176, 255), (240, 245, 255)),
    "plume": lambda r, w, h: ribbon(r, w, h, (118, 146, 240), (226, 234, 255), .5),
    "drift": lambda r, w, h: rock(r, w, h, [(104, 92, 80), (128, 116, 100), (152, 140, 122)], moss=[(52, 104, 96), (44, 88, 86)], amount=.35),
    "pearl": lambda r, w, h: crystal(r, w, h, (104, 226, 220), (240, 255, 250)),
    "eye": lambda r, w, h: crystal(r, w, h, (150, 240, 226), (236, 255, 246)),
    "hole": lambda r, w, h: rock(r, w, h, [(26, 30, 38), (36, 42, 50)], amount=0),
    "weed": lambda r, w, h: ribbon(r, w, h, (38, 86, 62), (84, 138, 76), 0),
}


class Sheet:
    """Where the faces of the new pieces go."""

    def __init__(self, name, base):
        self.height = TALL.get(name, HEIGHT)
        self.pixels = np.zeros((self.height * PX, WIDTH * PX, 4))
        self.light = np.zeros((self.height * PX, WIDTH * PX), bool)
        self.pixels[:base.shape[0]] = base
        self.rng = random.Random(name)
        self.x, self.y, self.tall = 0, FREE, 0

    def patch(self, style, w, h):
        cols, rows = max(1, round(w * PX / GRAIN)), max(1, round(h * PX / GRAIN))
        wide, high = cols * GRAIN / PX, rows * GRAIN / PX
        if self.x + wide > WIDTH:
            self.x, self.y, self.tall = 0, self.y + self.tall + .25, 0
        assert self.y + high <= self.height, "the sheet is full"
        face, lit = STYLES[style](self.rng, cols, rows)
        if face.shape[-1] == 3:
            face = np.concatenate([face, np.full(face.shape[:2] + (1,), 255.0)], -1)
        x, y = round(self.x * PX), round(self.y * PX)
        self.pixels[y:y + rows * GRAIN, x:x + cols * GRAIN] = face.repeat(GRAIN, 0).repeat(GRAIN, 1)
        self.light[y:y + rows * GRAIN, x:x + cols * GRAIN] = lit.repeat(GRAIN, 0).repeat(GRAIN, 1)
        uv = {"uv": [self.x, self.y], "uv_size": [wide, high]}
        self.x += wide + .25
        self.tall = max(self.tall, high)
        return uv

    def cube(self, style, at, size, turn=None, pivot=None, **faces):
        """Its lowest corner, its size and how it is turned, around its own middle unless told otherwise."""
        w, h, d = size
        uv = {side: self.patch(faces.get(side, style), a, b) for side, (a, b) in
              {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}.items()
              if d > .3 or side in ("north", "south")}
        made = {"origin": [round(v, 4) for v in at], "size": list(size), "uv": uv}
        if turn:
            made.update(pivot=pivot or [round(a + s / 2, 4) for a, s in zip(at, size)], rotation=list(turn))
        return made


def bone(name, parent, pivot, cubes=(), turn=None):
    made = {"name": name, "parent": parent, "pivot": list(pivot)}
    if parent is None:
        del made["parent"]
    if turn:
        made["rotation"] = list(turn)
    if cubes:
        made["cubes"] = list(cubes)
    return made


# ---------- Llama Ceniza: a burnt robe, horns of coal and a crown that keeps a fire on his head ----------
def ash(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in HAT]
    made = []
    for side, name in ((-1, "der"), (1, "izq")):
        x = .2 + side * 3
        at = lambda start, long: start if side > 0 else start - long
        made += [
            bone("cuerno_" + name, "head", (x, 21.2, .2), [c("horn", (at(x - side * .3, 2.3), 20.5, -.5), (2.3, 1.5, 1.5))], (0, side * 14, -side * 14)),
            bone("cuerno_medio_" + name, "cuerno_" + name, (x + side * 1.8, 21.2, .2), [c("horn", (at(x + side * 1.5, 2.2), 20.6, -.4), (2.2, 1.2, 1.2))], (0, 0, -side * 48)),
            bone("cuerno_alto_" + name, "cuerno_medio_" + name, (x + side * 3.5, 21.2, .2), [c("horn", (at(x + side * 3.2, 2), 20.75, -.25), (2, .9, .9))], (0, 0, -side * 30)),
            bone("cuerno_punta_" + name, "cuerno_alto_" + name, (x + side * 5, 21.2, .2), [c("horn_hot", (at(x + side * 4.8, 1.7), 20.9, -.1), (1.7, .6, .6))], (0, 0, side * 26)),
        ]
    crown = [c("iron", (-3.3, 21.9, -1.8), (7, 1, 4.5))]
    for x, z, h in ((-3.1, -1.7, 1.2), (-1.5, -1.8, 1.5), (-.2, -1.85, 2.1), (1.2, -1.8, 1.5), (2.8, -1.7, 1.2), (-3.1, 1.8, 1.2), (2.8, 1.8, 1.2), (-.2, 2, 1.6)):
        crown.append(c("iron", (x, 22.8, z), (.7, h, .7), up="coal"))
    crown.append(c("coal", (-.35, 21.8, -2.1), (1, 1, .5), (0, 0, 45)))
    made.append(bone("corona", "head", (.2, 22, .4), crown))
    for side, name, limb, x in ((-1, "der", "right-arm2", -3.7), (1, "izq", "left-arm", 4.1)):
        made.append(bone("hombrera_" + name, limb, (x, 18, .8), [
            c("char", (x - 1.9, 17.3, -1), (3.8, 1.5, 3.6)), c("char", (x - 1.7 + side * .5, 15.9, -.85), (3.4, 1.5, 3.3)),
            c("horn_hot", (x - .45 + side * .9, 18.5, .3), (.9, 1.9, .9), (0, 0, -side * 24))], (0, 0, side * -10)))
    made += [
        bone("capa", "torso", (.2, 17.8, 2.4), [c("char", (-2.7, 17, 2), (5.8, 1.3, .9)), c("burnt_cape", (-2.6, 10.6, 2.35), (5.6, 6.8, .3))], (6, 0, 0)),
        bone("capa_baja", "capa", (.2, 10.8, 2.5), [c("burnt_hem", (-2.9, 4.4, 2.35), (6.2, 6.4, .25))], (5, 0, 0)),
        bone("farol", "torso", (-2.6, 10.4, -1.5), [
            c("iron", (-2.72, 8.7, -1.7), (.25, 1.7, .25)), c("iron", (-3.25, 8.4, -2.25), (1.3, .35, 1.3)),
            c("coal", (-3.05, 7.2, -2.05), (.9, 1.2, .9)), c("iron", (-3.25, 6.9, -2.25), (1.3, .35, 1.3))]),
    ]
    burn(sheet, bones)
    return made


def burn(sheet, bones):
    """The torn hem of the robe is still alight."""
    for name in ("skirt-left", "skirt-right", "skirt-front", "skirt-back"):
        for cube in bones[name]["cubes"]:
            if cube["origin"][1] > 3:
                continue
            for side in ("north", "south", "east", "west"):
                u, v = cube["uv"][side]["uv"]
                w, h = cube["uv"][side]["uv_size"]
                x0, x1, y0, y1 = round(u * PX), round((u + w) * PX), round(v * PX), round((v + h) * PX)
                if x1 - x0 < 8:
                    continue
                solid = np.pad(sheet.pixels[y0:y1, x0:x1, 3] > 0, 8, mode="edge")
                solid[-8:] = False
                for reach, colour in ((8, EMBER), (4, HOT)):
                    near = np.zeros_like(solid)
                    for d in range(1, reach + 1):
                        for step, axis in ((-d, 0), (d, 1), (-d, 1)):
                            near |= ~np.roll(solid, step, axis)
                    edge = (near & solid)[8:-8, 8:-8]
                    edge[:(y1 - y0) // 3] = False
                    sheet.pixels[y0:y1, x0:x1][edge, :3] = colour
                    sheet.light[y0:y1, x0:x1][edge] = True


# ---------- Roca Primordial: half mountain already, with a fist of stone and amber growing out of his back ----------
def stone(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in HAT]
    shard = lambda x, y, z, w, h, turn, style="amber": c(style, (x - w / 2, y, z - w / 2), (w, h, w), turn, [x, y, z])
    made = [
        bone("yelmo", "head", (.2, 21.5, .4), [
            c("veined", (-3.8, 22.2, -2.4), (8, 1.3, 5.6), up="mossy"), c("rock", (-3.1, 23.3, -1.5), (6.6, 1.6, 4.1), (0, 4, 0), up="moss"),
            c("mossy", (-3.9, 18.6, -1.7), (1, 3.7, 3.6), (0, 0, -3)), c("mossy", (3.3, 18.6, -1.7), (1, 3.7, 3.6), (0, 0, 3)),
            shard(-1.9, 24.3, .6, 1.7, 3, (0, 20, -16), "rock"), shard(.5, 24.4, .9, 2.1, 4.2, (-10, 35, 3), "veined"), shard(2.5, 24.3, .3, 1.5, 2.4, (0, 10, 20), "rock"),
            shard(-.4, 24.2, -.9, .9, 1.8, (16, 30, -8)), c("amber", (-.3, 22.3, -2.75), (1.1, 1.1, .6), (0, 0, 45))]),
        bone("hombro_der", "right-arm2", (-4, 17.6, .8), [
            c("mossy", (-7.2, 15.6, -1.6), (4.8, 4.2, 4.8), (8, 12, 14)), c("rock", (-7.9, 14, -.6), (2.6, 2.8, 2.9), (0, 25, 20)),
            c("veined", (-5.3, 18.6, -.9), (2.4, 2, 2.6), (12, 40, 8), up="moss"), shard(-6.6, 19, .8, 1.1, 3.1, (-14, 20, -26)), shard(-5.1, 19.6, 1.8, .8, 2.2, (-24, 45, -4))]),
        bone("hombro_izq", "left-arm", (4.2, 17.6, .8), [
            c("mossy", (2.8, 16.3, -1.2), (3.7, 3, 4), (6, -10, -12)), c("rock", (4.6, 15, -.4), (1.9, 2, 2.4), (0, 15, -18)), shard(5.2, 18.8, .9, .8, 1.9, (-8, 30, 20))]),
        bone("puno", "right-forearm", (-3.8, 12, .8), [
            c("veined", (-6, 9.6, -1.4), (4.6, 4, 4.4), (0, 4, 3)), c("rock", (-6.5, 6.4, -1.9), (5.4, 3.6, 5.2), (0, -3, 0), north="veined"),
            c("rock", (-6.4, 5.1, -2.2), (1.5, 2, 2.6)), c("mossy", (-4.7, 4.9, -2.3), (1.6, 2.2, 2.7)), c("rock", (-2.9, 5.1, -2.2), (1.6, 2, 2.6)),
            c("rock", (-1.6, 6.6, -1.6), (1.3, 2.2, 1.8), (0, 0, 16)), shard(-6.3, 11.6, 1.2, .9, 2.3, (0, 20, -46))]),
        bone("lomo", "torso", (.2, 15, 2.2), [
            c("mossy", (-2.6, 12.6, 1.7), (5.6, 4.9, 1.7), (5, 0, 0)), shard(-1.4, 15.8, 2.9, 1.5, 4.4, (-38, 20, -18)), shard(1.3, 16.3, 2.9, 1.8, 5.4, (-34, 40, 12)),
            shard(.1, 13.6, 3, 1.2, 3.2, (-62, 10, 0)), shard(2.3, 13.4, 2.9, .9, 2.4, (-56, 30, 26))]),
        bone("losa_frente", "skirt-front", (.2, 9.7, -1.6), [c("veined", (-1.4, 5.2, -2.15), (3.2, 4.4, .6), (-2, 0, 0))]),
        bone("losa_der", "skirt-right", (-2.8, 9.7, .5), [c("rock", (-3.4, 5.9, -.9), (.6, 3.8, 3))]),
        bone("losa_izq", "skirt-left", (3.2, 9.7, .5), [c("rock", (3.1, 5.9, -.9), (.6, 3.8, 3))]),
        bone("bota_der", "right-leg", (-1, 1, 0), [c("rock", (-2.3, 0, -1.8), (2.4, 1.7, 3.4)), c("mossy", (-2.1, 1.6, -.9), (2, 2, 2.3))]),
        bone("bota_izq", "left-leg", (1.4, 1, 0), [c("rock", (.3, 0, -1.8), (2.4, 1.7, 3.4)), c("mossy", (.5, 1.6, -.9), (2, 2, 2.3))]),
    ]
    return made


# ---------- Relámpago Carmesí: thin and quick, a hat bent like a bolt and six rods turning behind him ----------
def thunder(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in (9, 10)]
    made, parent, y, z = [], "head", 24.9, 1
    for i, (w, h, lean) in enumerate(((4.2, 2, -34), (3.2, 2.2, 56), (2.3, 2.5, -62), (1.4, 2.8, 36))):
        name = f"sombrero_{i + 1}"
        made.append(bone(name, parent, (.2, y, z), [c("hat", (.2 - w / 2, y - .5, z - w * .38), (w, h + .5, w * .76)),
                                                    c("hat_band", (.1 - w / 2, y - .45, z - w * .38 - .1), (w + .2, .45, w * .76 + .2))], (lean, 0, (6, -9, 8, 0)[i])))
        parent, y = name, y + h - .5
    made.append(bone("sombrero_chispa", parent, (.2, y + .5, z), [c("spark", (-.35, y + .2, z - .55), (1.1, 1.1, 1.1), (45, 0, 45))]))
    made += [
        bone("cuello", "torso", (.2, 17.4, 2.2), [
            c("wine_cape", (-3, 17, 2.4), (6.4, 4.6, .3), (-16, 0, 0), [.2, 17, 2.4]),
            c("wine_cape", (-3.4, 17, -.6), (.3, 4, 3.2), (0, 0, -14), [-3.3, 17, 1]), c("wine_cape", (3.5, 17, -.6), (.3, 4, 3.2), (0, 0, 14), [3.6, 17, 1])]),
        bone("brazal", "right-forearm", (-3.7, 11.5, .8), [
            c("wine", (-5.5, 10.6, -.8), (3.6, 2.4, 3.2)), c("spark", (-5.65, 11.5, -.95), (3.9, .5, 3.5)),
            *(c("rod", (-5 + i * .85, 8.2, -.2 + (i % 2) * .5), (.45, 2.2, .45), down="spark") for i in range(4))]),
        bone("hombrera_der", "right-arm2", (-3.7, 18, .8), [c("wine", (-5.9, 17.6, -.9), (3.8, 1, 3.4), (0, 0, 14)), c("rod_tip", (-6.2, 18.2, .5), (.6, 2.2, .6), (0, 0, -30))]),
        bone("hombrera_izq", "left-arm", (4.1, 18, .8), [c("wine", (2.5, 17.6, -.9), (3.8, 1, 3.4), (0, 0, -14)), c("rod_tip", (6, 18.2, .5), (.6, 2.2, .6), (0, 0, 30))]),
        bone("capa", "torso", (.2, 17.4, 2.5), [c("wine_cape", (-2.5, 11, 2.45), (5.4, 6.4, .3))], (9, 0, 0)),
        bone("cola_der", "capa", (-1.4, 11.2, 2.6), [c("wine_hem", (-3, 3.4, 2.45), (2.9, 7.8, .25))], (7, 0, 5)),
        bone("cola_izq", "capa", (1.8, 11.2, 2.6), [c("wine_hem", (.4, 3.4, 2.45), (2.9, 7.8, .25))], (7, 0, -5)),
        bone("halo", "torso", (.2, 17.5, 6), ()),
    ]
    for i in range(6):
        made.append(bone(f"vara_{i + 1}", "halo", (.2, 17.5, 6), [
            c("rod", (-.05, 21.2, 5.75), (.5, 3.6, .5)), c("rod_tip", (-.2, 24.6, 5.6), (.8, 1.7, .8)), c("spark", (-.15, 20.7, 5.65), (.7, .5, .7))], (0, 0, i * 60)))
    return made


# ---------- Mareas Abisales: drowned long ago. A jellyfish took him for a reef and a pearl lights his staff ----------
def tide(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in HAT]
    x, z = .2, .5
    box = lambda style, w, y, h, d=None, **faces: c(style, (x - w / 2, y, z - (d or w) / 2), (w, h, d or w), **faces)
    made = [bone("medusa", "head", (x, 22.2, z), [
        box("bell_rim", 9.8, 22.3, 1.2, up="bell_top", down="gills"), box("bell", 8.8, 23.4, 1.5, up="bell_top", down="gills"),
        box("bell", 7.2, 24.8, 1.4, up="bell_top", down="gills"), box("bell_top", 5, 26.1, 1, down="gills"), box("bell_top", 2.6, 27, .5, down="gills")], (5, 0, 0))]
    # The skirt of the bell, one frill on each side.
    for name, at, turn in (("frente", (x, 22.4, z - 4.7), 0), ("atras", (x, 22.4, z + 4.7), 0), ("der", (x - 4.7, 22.4, z), 90), ("izq", (x + 4.7, 22.4, z), 90)):
        short = .8 if name == "frente" else 1.9
        made.append(bone("volado_" + name, "medusa", at, [c("frill", (at[0] - 4.6, 22.4 - short, at[2] - .05), (9.2, short, .1), (0, turn, 0), list(at))]))
    # Its arms hang behind him down to the knees; the thin strands, at the sides.
    for i, (px, pz, w, long, styles) in enumerate(((-2.2, 3.7, 1.8, 5.4, "veil"), (.2, 4.2, 2.2, 6.6, "veil"), (2.6, 3.7, 1.8, 5.9, "veil"),
                                                  (-4.1, 2.9, 1, 5, "strand"), (4.5, 2.9, 1, 5, "strand"), (-4.3, -1.2, .9, 3.4, "strand"), (4.7, -1.2, .9, 3.4, "strand"))):
        name, y = f"hebra_{i + 1}", 22.4
        plane = lambda style, top, size: [c(style, (px - w / 2, top - size, pz - .05), (w, size, .1))] + (
            [c(style, (px - w / 2, top - size, pz - .05), (w, size, .1), (0, 90, 0))] if styles == "strand" else [])
        made += [bone(name, "medusa", (px, y, pz), plane(styles, y, long)),
                 bone(name + "_baja", name, (px, y - long, pz), plane(styles + "_tip", y - long, long * .95))]
    made.append(bone("ojos", "head", (x, 19.9, -1.5), [c("eye", (x + side * 1.15 - .5, 19.7, -1.42), (1, .5, .1), (0, 0, side * 16)) for side in (-1, 1)]))
    # A reef on one shoulder and barnacles on the other.
    twig = lambda px, py, pz, w, h, turn, tip=False: c("reef_tip" if tip else "reef", (px - w / 2, py, pz - w / 2), (w, h, w), turn, [px, py, pz])
    made += [
        bone("coral", "left-arm", (4.3, 18, .8), [
            c("barnacle", (2.8, 17.2, -1), (3.7, 1.6, 3.7), (0, 0, -14)), c("reef", (4.3, 17.7, -.5), (2.2, 1.2, 2.6), (0, 12, -20)),
            twig(5.4, 18.2, .7, 1, 2.6, (0, 0, -34)), twig(6.8, 20.1, .7, .7, 2.3, (0, 0, -8), True), twig(6.5, 19.7, .7, .7, 2, (0, 0, -74), True),
            twig(5.9, 17.9, 1.9, .8, 2.8, (26, 0, -48), True), twig(6.1, 17.8, -.5, .8, 2.4, (-26, 0, -54), True), twig(6.1, 17, .8, .7, 1.8, (0, 0, -96), True)]),
        bone("percebes", "right-arm2", (-3.9, 18, .8), [
            c("barnacle", (-5.6, 17.6, -.9), (3.4, 1.2, 3.5), (0, 0, 10)), c("barnacle", (-5.8, 18.2, -.6), (1.6, 1.5, 1.6), (0, 0, 18), up="hole"),
            c("barnacle", (-4.2, 18.6, .6), (1.3, 1.2, 1.3), (12, 20, 0), up="hole"), c("barnacle", (-5.7, 16.4, 1.2), (1.1, 1.2, 1.1), (0, 0, 60), up="hole"),
            c("weed", (-5.6, 13.6, 2.3), (2.2, 4.4, .1))]),
        bone("algas_frente", "skirt-front", (.2, 9.7, -1.5), [c("weed", (-2.4, 3.6, -1.75), (1.8, 6, .1)), c("weed", (1.4, 5, -1.75), (1.4, 4.6, .1))]),
        bone("algas_atras", "skirt-back", (.2, 9.7, 2.5), [c("weed", (-1.9, 2.8, 2.55), (4.4, 6.8, .1))]),
    ]
    made += [bone("baculo", "right-forearm", GRIP, staff(c, *GRIP)), bone("mano", "baculo", (GRIP[0] + .3, GRIP[1] + 13.6, GRIP[2]))]
    return made


GRIP = (-3.7, 9.8, .8)


def staff(c, x, y, z):
    """A mast the sea gave back, held by its middle. Coral grew on its top around a pearl that still has light."""
    at = lambda dx, dy, dz: (x + dx, y + dy, z + dz)
    twig = lambda dx, dy, w, h, turn, tip=False, dz=0: c("reef_tip" if tip else "reef", at(dx - w / 2, dy, dz - w / 2), (w, h, w), turn, list(at(dx, dy, dz)))
    return [
        c("drift", at(-.4, -12.6, -.4), (.8, 6.4, .8)), c("drift", at(-.55, -6.4, -.55), (1.1, 6.6, 1.1)), c("drift", at(-.45, .1, -.45), (.9, 9.4, .9)),
        c("rust", at(-.65, -12.8, -.65), (1.3, 1.1, 1.3)), c("rust", at(-.75, 2.2, -.75), (1.5, .7, 1.5)),
        c("barnacle", at(-1, 8.6, -1), (2, 1.6, 2), (0, 20, 0)), c("barnacle", at(.1, -4.4, -.9), (.9, 1, .8), (0, 0, 24)),
        # Two branches close around the pearl and the short ones point outwards.
        twig(-.3, 9.6, 1.1, 2.9, (0, 0, -52)), twig(-2.1, 11.2, 1, 3, (0, 0, -6)), twig(-2.4, 13.9, .85, 2.7, (0, 0, 34)), twig(-1.1, 16, .7, 2, (0, 0, 74), True),
        twig(.3, 9.6, 1, 2.7, (0, 0, 58)), twig(2.3, 11.1, .85, 2.6, (0, 0, 10)), twig(1.9, 13.6, .7, 2, (0, 0, -22), True),
        twig(-2.3, 12.6, .7, 2, (0, 0, -62), True), twig(2.5, 12, .6, 1.6, (0, 0, 60), True), twig(0, 9.9, .7, 2, (-44, 0, 0), True, -.4), twig(0, 9.9, .7, 2, (44, 0, 0), True, .4),
        c("pearl", at(-.9, 12.4, -1.2), (2.4, 2.4, 2.4)), c("pearl", at(-.7, 12.6, -1), (2, 2, 2), (0, 45, 0)), c("pearl", at(-.7, 12.6, -1), (2, 2, 2), (45, 0, 0)),
        c("weed", at(-1.5, 4.6, -.6), (1.6, 4.4, .1), (0, 0, -8)), c("weed", at(.2, 5.6, .55), (1.3, 3.4, .1), (0, 0, 10))]


# ---------- Vendaval Cortante: a heron's mask, sleeves of feathers and a fan as wide as his chest ----------
def gale(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in HAT]
    x, z = .2, .4
    made = [
        bone("mascara", "head", (x, 20.4, -1.6), [
            c("down", (-2.9, 18.6, -2.2), (6.2, 3.9, 1.2)), c("down", (-3.1, 21.8, -2), (6.6, 1.2, 4.8)),
            c("beak", (-.8, 19, -4), (2, 1.6, 2)), c("beak", (-.45, 18.9, -6), (1.3, 1.1, 2.4), (-6, 0, 0)), c("beak_tip", (-.15, 18.7, -7.4), (.7, .7, 1.6), (-10, 0, 0)),
            c("wind_eye", (-2.4, 20.2, -2.4), (1.2, 1, .4), (0, 0, -14)), c("wind_eye", (1.6, 20.2, -2.4), (1.2, 1, .4), (0, 0, 14)),
            c("feather_dark", (-3.7, 20.9, -2.5), (2.5, .7, .5), (0, 0, -18)), c("feather_dark", (1.6, 20.9, -2.5), (2.5, .7, .5), (0, 0, 18))]),
        bone("cresta", "head", (x, 22.6, .6), [
            c("feather", (x - .8, 22.4, .2), (1.6, 7, .1), (-46, 0, 0), [x, 22.4, .2]), c("feather", (x - 2.3, 22.2, .6), (1.5, 6, .1), (-58, 0, 14), [x - 1.5, 22.2, .6]),
            c("feather", (x + .8, 22.2, .6), (1.5, 6, .1), (-58, 0, -14), [x + 1.5, 22.2, .6]), c("feather_dark", (x - .6, 21.6, 1.8), (1.2, 7.4, .1), (-84, 0, 0), [x, 21.6, 1.8]),
            c("feather_dark", (x - 2.6, 21.4, 1.6), (1.2, 5.4, .1), (-82, 0, 22), [x - 2, 21.4, 1.6]), c("feather_dark", (x + 1.4, 21.4, 1.6), (1.2, 5.4, .1), (-82, 0, -22), [x + 2, 21.4, 1.6])]),
        bone("gorguera", "torso", (x, 17.4, .6), [c("down", (-3.3, 16.6, -2), (7, 1.6, 5.2)), *(
            c("feather", (-3.2 + i * 1.75, 14.2, -2.15 - .1 * (i % 2)), (1.7, 2.9, .1), (6, 0, (i - 1.5) * -5)) for i in range(4))]),
        bone("cinturon", "torso", (x, 10.6, .5), [c("sash", (-2.9, 9.6, -1.7), (6.2, 1.5, 4.5)), c("sash_end", (-2.6, 4, -1.95), (1.6, 5.8, .1), (0, 0, 5))]),
    ]
    # Two rows of feathers hang from each arm and open as a wing when he raises it.
    for limb, low, side, px, name in (("right-arm2", "right-forearm", -1, -3.9, "der"), ("left-arm", "left-forearm", 1, 4.3, "izq")):
        made.append(bone("ala_" + name, limb, (px, 17.6, 1.6), [
            c("down", (px - 1.9, 17, -1), (3.8, 1.6, 3.7), (0, 0, side * -12)), *(
                c("feather" if i % 2 else "feather_dark", (px - .8 + side * .5, 10.4 + i * 1.2, 2.5 + .12 * i), (1.9, 6, .1), (14 + i * 5, 0, side * (8 + i * 7)), [px, 16.4 + i * .3, 2.4]) for i in range(4))]))
        made.append(bone("plumas_" + name, low, (px, 12.6, 1.8), [
            c("feather" if i % 2 else "feather_dark", (px - .8 + side * .6, 5.6 + i * 1.3, 2.4 + .12 * i), (1.8, 5.8, .1), (18 + i * 8, 0, side * (4 + i * 6)), [px, 11.4 + i * .3, 2.3]) for i in range(3)]))
    # The ends of the sash fly behind him: blender/mages.py moves whatever is called a strand.
    for i, (px, long) in enumerate(((-1.3, 7), (1.7, 8.2))):
        name = f"hebra_{i + 1}"
        made += [bone(name, "torso", (px, 16.8, 2.8), [c("sash", (px - 1, 16.8 - long, 2.75), (2, long, .1))]),
                 bone(name + "_baja", name, (px, 16.8 - long, 2.8), [c("sash_end", (px - 1, 16.8 - long * 1.9, 2.75), (2, long * .9, .1))])]
    # The fan: seven feathers from the hand, spread in the plane of the palm.
    gx, gy, gz = GRIP
    made.append(bone("abanico", "right-forearm", GRIP, [
        c("gilt", (gx - .35, gy - 1.3, gz - .35), (.7, 2.4, .7)), c("sash_end", (gx - .4, gy - 4.2, gz), (.9, 3, .1)),
        *(c("feather" if i % 2 else "feather_dark", (gx - 1.1, gy + .6, gz + (.12 if i % 2 else -.12)), (2.2, 8.6 - abs(i - 3) * .35, .1), (180, 0, (i - 3) * 21), [gx, gy, gz]) for i in range(7)),
        *(c("beak", (gx - .15, gy + .4, gz - .2), (.3, 5, .4), (180, 0, (i - 3) * 21), [gx, gy, gz]) for i in range(0, 7, 2))]))
    return made


# ---------- Bosque Espinado: a tree that remembers having been a man, with the antlers of what he hunted ----------
def thorn(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in HAT]
    x = .2
    stick = lambda px, py, pz, w, h, turn, style="antler": c(style, (px - w / 2, py, pz - w / 2), (w, h, w), turn, [px, py, pz])
    flower = lambda px, py, pz, size=1.8: [c("petal", (px - size / 2, py - size / 2, pz - .3), (size, size, .6)), c("petal", (px - size / 2, py - size / 2, pz - .35), (size, size, .6), (0, 0, 45)),
                                           c("pollen", (px - size / 5, py - size / 5, pz - .6), (size * .4, size * .4, .5))]
    made = [
        bone("corteza", "head", (x, 20, 0), [
            c("bark", (-3.2, 18.2, -2.1), (1.7, 4.4, 1)), c("bark", (1.9, 18.2, -2.1), (1.7, 4.4, 1)), c("bark_moss", (-3.5, 21.6, -2.4), (7.4, 1.5, 5.6)),
            c("leaves", (-3.9, 22.7, -2.5), (8.2, 1.7, 6.2)), c("leaves", (-2.9, 24.2, -1.4), (6.2, 1.3, 4.2)), c("bark", (-.3, 18.6, -2.4), (1, 3.2, .8)),
            c("sap", (-1.7, 19.9, -1.7), (1.2, .7, .3), (0, 0, -12)), c("sap", (.9, 19.9, -1.7), (1.2, .7, .3), (0, 0, 12)),
            c("weed", (-1.8, 14.6, -2.05), (1.7, 3.9, .1)), c("weed", (.2, 13.6, -2), (2, 4.9, .1))]),
    ]
    for side, name in ((-1, "der"), (1, "izq")):
        px = x + side * 2.2
        made.append(bone("asta_" + name, "head", (px, 23.6, .2), [
            stick(px, 23.4, .2, 1.1, 3.8, (0, 0, side * 38)), stick(px + side * 2.2, 26, .2, .95, 3.6, (-8, 0, side * 14)), stick(px + side * 3, 29.2, -.2, .75, 3, (14, 0, side * -16)),
            stick(px + side * 1.5, 25.3, .2, .7, 2.6, (34, 0, side * 62)), stick(px + side * 2.7, 27.6, .1, .65, 2.8, (-26, 0, side * 58)), stick(px + side * 2.4, 26.6, .1, .6, 2.3, (40, 0, side * -24)),
            c("leaves", (px + side * 4.4 - 1.1, 27.6, -.9), (2.2, 1.8, 2.2)), c("leaves", (px + side * 2.2 - .9, 31, -.6), (1.8, 1.5, 1.8))]))
    made += [
        bone("hombro_der", "right-arm2", (-4, 17.6, .8), [
            c("bark_moss", (-6.4, 16, -1.3), (4.4, 2.8, 4.2), (0, 0, 14)), stick(-5.6, 18.4, .2, .9, 3, (-12, 0, 32), "thorn"), stick(-4.4, 18.8, 1.4, .8, 2.4, (-30, 0, 8), "thorn"),
            stick(-6.6, 17, 1.4, .8, 2.4, (-18, 0, 66), "thorn"), *flower(-5.2, 17.6, -1.6)]),
        bone("hombro_izq", "left-arm", (4.2, 17.6, .8), [
            c("bark_moss", (2.6, 16.6, -1.1), (3.8, 2.2, 3.9), (0, 0, -12)), c("shroom", (3.6, 19.4, -.8), (3.4, 1.1, 3.4), (0, 14, -8), down="shroom_gill"), c("shroom_gill", (4.8, 18.4, .4), (1, 1.4, 1)),
            c("shroom", (6, 17.3, .8), (2.2, .8, 2.2), (0, 0, -16), down="shroom_gill")]),
        # His right arm is all root: four fingers as long as his forearm.
        bone("raiz", "right-forearm", (-3.8, 12, .8), [
            c("bark", (-5.6, 9.4, -1), (3.7, 4.4, 3.6)), c("bark_moss", (-5.9, 7.6, -1.2), (4.2, 2.4, 4)), stick(-5.8, 11.4, .8, .8, 2.6, (0, 0, 104), "thorn"), stick(-5.4, 9.2, 2.4, .8, 2.4, (-96, 0, 20), "thorn"),
            *(c("bark", (px - .45, 4.4, pz - .45), (.9, 3.8, .9), (tilt, 0, roll), [px, 8, pz]) for px, pz, tilt, roll in DIGITS),
            *(c("thorn", (px - .3, 2.2, pz - .3), (.6, 2.4, .6), (tilt, 0, roll), [px, 8, pz], north="bark") for px, pz, tilt, roll in DIGITS)]),
        bone("lomo", "torso", (x, 14, 2.2), [
            c("bark_moss", (-2.4, 11, 1.8), (5.2, 6.4, 1.3)), stick(-1.4, 16.4, 2.8, 1, 5, (-36, 0, -24), "bark"), stick(1.6, 16.2, 2.8, 1, 5.8, (-30, 0, 20), "bark"), stick(.2, 13.8, 3, .9, 4, (-64, 0, 4), "bark"),
            c("leaves", (-5.2, 19.4, 4.4), (3.6, 2.6, 3.2)), c("leaves", (2, 20.2, 4.2), (4, 2.8, 3.4)), c("leaves", (-1.2, 14.4, 5.4), (2.8, 2.2, 2.4)), *flower(-3.4, 20.8, 4.3, 1.5), *flower(4, 21.6, 4.1, 1.7)]),
        bone("faldon", "skirt-front", (x, 9.7, -1.6), [c("leaves", (-2.7, 5.4, -2.05), (5.8, 4.6, .4)), *flower(1.9, 9.4, -2.1, 1.3)]),
        bone("faldon_atras", "skirt-back", (x, 9.7, 2.4), [c("leaves", (-2.7, 4.6, 2.5), (5.8, 5.4, .4))]),
        bone("bota_der", "right-leg", (-1, 1, 0), [c("bark", (-2.2, 0, -2.2), (2.3, 1.5, 3.9)), c("bark_moss", (-2, 1.4, -.9), (1.9, 2.6, 2.2))]),
        bone("bota_izq", "left-leg", (1.4, 1, 0), [c("bark", (.4, 0, -2.2), (2.3, 1.5, 3.9)), c("bark_moss", (.6, 1.4, -.9), (1.9, 2.6, 2.2))]),
    ]
    return made


# Where each finger starts and how it is turned.
DIGITS = ((-5.4, -.6, 10, 10), (-4.2, -1, 14, 2), (-3, -.8, 12, -8), (-5, 2, -16, 12))


# ---------- Invierno Eterno: a dead king under his own snow, with a blade of ice where the hand was ----------
def frost(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in HAT]
    x = .2
    spike = lambda px, py, pz, w, h, turn, style="ice_tip": c(style, (px - w / 2, py, pz - w / 2), (w, h, w), turn, [px, py, pz])
    made = [
        bone("corona", "head", (x, 22, .4), [
            c("fur", (-3.3, 21.6, -2), (7, 1.2, 4.9)), c("ice_dark", (-3, 22.6, -1.7), (6.4, 1.1, 4.3)),
            spike(x, 23.2, -1.5, 1.4, 5.4, (4, 45, 0)), spike(-1.7, 23.2, -1.4, 1.2, 3.8, (4, 40, 8)), spike(2.1, 23.2, -1.4, 1.2, 3.8, (4, 50, -8)), spike(-2.8, 23.2, .2, 1.1, 4.6, (0, 45, 16)),
            spike(3.2, 23.2, .2, 1.1, 4.6, (0, 45, -16)), spike(-1.9, 23.2, 2.2, 1, 3.4, (-14, 45, 8)), spike(2.3, 23.2, 2.2, 1, 3.4, (-14, 45, -8)), spike(x, 23.2, 2.5, 1.1, 4.2, (-16, 45, 0)),
            c("ice_tip", (-.35, 22.4, -2.05), (1.1, 1.1, .5), (0, 0, 45))]),
        bone("barba", "head", (x, 18.8, -1.6), [
            c("fur", (-2.5, 17.7, -2), (5.4, 1.4, 1)), c("ice", (-1.9, 15.9, -2.05), (1.1, 2.2, .9)), c("ice", (-.7, 14.4, -2.15), (1.8, 3.6, 1)), c("ice", (1.2, 15.9, -2.05), (1.1, 2.2, .9)),
            c("ice_tip", (-.3, 13, -2.05), (1, 1.6, .8)), c("ice_tip", (-1.75, 15.1, -1.95), (.7, 1, .7)), c("ice_tip", (1.45, 15.1, -1.95), (.7, 1, .7)),
            c("ice_tip", (-1.9, 20, -1.6), (1.3, .6, .3), (0, 0, -10)), c("ice_tip", (1, 20, -1.6), (1.3, .6, .3), (0, 0, 10))]),
        bone("cuello", "torso", (x, 17.6, .8), [
            c("fur", (-4, 16.2, -2.1), (8.4, 2.2, 2.2)), c("fur", (-4.2, 16.6, .6), (8.8, 3, 3.2)), c("fur", (-4.4, 16.4, -.8), (2, 2.4, 3)), c("fur", (2.8, 16.4, -.8), (2, 2.4, 3))]),
        bone("capa", "torso", (x, 17.2, 3), [c("frost_cape", (-3.6, 9.6, 2.9), (7.6, 7.8, .3))], (7, 0, 0)),
        bone("capa_baja", "capa", (x, 9.8, 3), [c("frost_hem", (-4, .9, 2.9), (8.4, 9, .3))], (6, 0, 0)),
        bone("hombrera_der", "right-arm2", (-4, 18, .8), [
            c("ice_dark", (-6.3, 16.6, -1.2), (4, 1.8, 4), (0, 0, 12)), spike(-5.8, 18, -.2, 1.2, 3.8, (4, 30, 34)), spike(-4.8, 18.4, 1.4, 1, 2.8, (-14, 20, 16)), spike(-6.4, 17.2, 1.4, .9, 2.8, (-10, 0, 64))]),
        bone("hombrera_izq", "left-arm", (4.4, 18, .8), [
            c("ice_dark", (2.7, 16.6, -1.2), (4, 1.8, 4), (0, 0, -12)), spike(6.2, 18, -.2, 1.2, 3.8, (4, 30, -34)), spike(5.2, 18.4, 1.4, 1, 2.8, (-14, 20, -16))]),
        # Under the sleeve there is no hand any more.
        bone("filo", "right-forearm", (-3.8, 11, .8), [
            c("ice_dark", (-5.6, 9.8, -1), (3.7, 2.8, 3.6)), c("fur", (-5.8, 12, -1.2), (4.1, 1.2, 4)), c("ice", (-4.5, 3.4, -1), (1.4, 6.8, 3.4)), c("ice", (-4.4, -1.8, -.8), (1.2, 5.4, 2.6)),
            c("ice_tip", (-4.25, -5.6, -.5), (.9, 4, 1.7)), c("ice_tip", (-4.3, 5.4, 2.2), (1, 3.2, 1), (-28, 0, 0)), c("ice_tip", (-4.3, 1.6, 1.6), (1, 2.6, .9), (-28, 0, 0))]),
        bone("pechera", "torso", (x, 14, -1.6), [c("ice_dark", (-1.9, 12.2, -2), (4.2, 3, .7)), c("ice_tip", (-.4, 13, -2.3), (1.2, 1.2, .5), (0, 0, 45))]),
        bone("ribete", "skirt-front", (x, 9.7, -1.6), [c("fur_hem", (-2.8, 2.2, -1.85), (1.4, 7.4, .1)), c("fur_hem", (1.8, 2.2, -1.85), (1.4, 7.4, .1))]),
    ]
    return made


# ---------- Eclipse Sombrío: nobody inside the hood, an eclipse behind it and two hands too many ----------
def shadow(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in HAT]
    x = .2
    made = [
        bone("capucha", "head", (x, 21, .8), [
            c("night", (-3.5, 21.6, -2.6), (7.4, 1.5, 6.2)), c("night", (-3.6, 17.8, -2.3), (1.1, 4.2, 5.6)), c("night", (2.9, 17.8, -2.3), (1.1, 4.2, 5.6)), c("night", (-3.2, 17.6, 2.4), (6.8, 4.6, 1.6)),
            c("night", (-2.7, 22.9, -1.4), (5.8, 1.4, 5)), c("night", (-1.8, 24, .4), (4, 1.4, 4)), c("night", (-1.1, 24.6, 2.8), (2.6, 1.3, 3), (-24, 0, 0)), c("night", (-.6, 24.6, 5.2), (1.6, .9, 2.4), (-46, 0, 0)),
            c("void", (-2.5, 18.2, -1.75), (5.4, 3.4, .3)),
            c("corona", (-1.8, 19.8, -2), (1.3, .5, .3), (0, 0, -16)), c("corona", (.9, 19.8, -2), (1.3, .5, .3), (0, 0, 16)), c("corona", (-1.2, 18.9, -2), (.7, .4, .3), (0, 0, -16)), c("corona", (.9, 18.9, -2), (.7, .4, .3), (0, 0, 16))]),
        # The disc is black and only its edge has light, with the longest rays above and below.
        bone("eclipse", "torso", (x, 21, 6), [
            c("void", (x - 4.4, 18.6, 5.9), (8.8, 4.8, .4)), c("void", (x - 2.4, 16.6, 5.9), (4.8, 8.8, .4)), c("void", (x - 3.7, 17.3, 5.92), (7.4, 7.4, .36)),
            *(c("corona", (x - 1.75, 25.1 if i % 2 else 25.4, 6.05), (3.5, .7, .2), (0, 0, i * 45), [x, 21, 6]) for i in range(8)),
            *(c("corona", (x - .35, 25.8, 6.1), (.7, long, .15), (0, 0, i * 45), [x, 21, 6]) for i, long in enumerate((4, 1.6, 2.4, 1.6, 4, 1.6, 2.4, 1.6)))]),
        bone("hombros", "torso", (x, 17.4, .8), [c("night", (-4.4, 16.4, -1.7), (9.2, 1.7, 5)), c("night_hem", (-4.2, 12, -1.85), (3.2, 4.8, .1), (0, 0, 6)), c("night_hem", (1.4, 12, -1.85), (3.2, 4.8, .1), (0, 0, -6)),
                                              c("corona", (-.3, 16, -2), (1, 1, .5), (0, 0, 45))]),
        bone("capa", "torso", (x, 17, 3), [c("night_cape", (-3.7, 9.4, 2.9), (7.8, 7.8, .3))], (8, 0, 0)),
        bone("capa_baja", "capa", (x, 9.6, 3), [c("night_hem", (-4.4, .8, 2.9), (9.2, 8.9, .3))], (6, 0, 0)),
        bone("jirones", "skirt-front", (x, 9.7, -1.6), [c("night_hem", (-2.8, 1.4, -1.8), (6, 8.2, .1))]),
    ]
    # The hand that casts, and two more that come out of his back.
    claw = lambda px, py, pz, long, turn: [c("claw", (px - .3, py - long, pz - .3), (.6, long, .6), turn, [px, py, pz])]
    made.append(bone("garra", "right-forearm", (-3.8, 10.4, .8), [c("night_hem", (-5.6, 7.6, 2.5), (3.7, 5, .1)), c("night", (-4.9, 8.8, -.3), (2.2, 1.9, 2.2)), *claw(-4.6, 9, -.1, 3.8, (10, 0, 8)), *claw(-3.8, 9, -.2, 4.2, (10, 0, 0)), *claw(-3, 9, -.1, 3.8, (10, 0, -8)), *claw(-3, 9.4, 1.4, 2.8, (-24, 0, -22))]))
    for side, name in ((-1, "der"), (1, "izq")):
        px = x + side * 2.4
        at = lambda dx, w: (px + dx if side > 0 else px - dx - w)
        made += [
            bone("brazo_" + name, "torso", (px, 16, 3), [c("night", (at(-.4, 6.6), 15.3, 2.3), (6.6, 1.4, 1.4))], (0, side * 24, side * 38)),
            bone("codo_" + name, "brazo_" + name, (px + side * 6, 16, 3), [c("night", (px + side * 6 - .6, 9.2, 2.4), (1.2, 7, 1.2))], (0, 0, side * -34)),
            bone("mano_" + name, "codo_" + name, (px + side * 6, 9.4, 3), [
                c("night", (px + side * 6 - 1.2, 7.8, 2.2), (2.4, 1.8, 1.7)), *(claw(px + side * 6 + d, 8, 2.8, 4, (-6, 0, -d * 14))[0] for d in (-.9, 0, .9)), *claw(px + side * 4.9, 8.6, 3, 2.6, (0, 0, side * 40))])]
    return made


# ---------- Acero Fantasmal: an empty suit of armour that drags along the swords of whoever wore it ----------
def steel(sheet, bones):
    c = sheet.cube
    bones["head"]["cubes"] = [cube for i, cube in enumerate(bones["head"]["cubes"]) if i not in HAT]
    x = .2
    made = [
        bone("yelmo", "head", (x, 20.4, .4), [
            c("steel", (-3.8, 20.6, -2.2), (8, 3, 5.6)), c("steel", (-2.9, 23.4, -1.5), (6.2, 1.1, 4.2)), c("steel", (-3.9, 17.8, .4), (8.2, 3, 3.1)), c("steel_dark", (-3.85, 17.8, -2.2), (3.2, 2, 3.4)), c("steel_dark", (1.05, 17.8, -2.2), (3.2, 2, 3.4)),
            c("void", (-3.6, 19.7, -2), (7.6, 1.1, .4)), c("soul", (-1.9, 19.95, -2.1), (1.3, .5, .3)), c("soul", (1, 19.95, -2.1), (1.3, .5, .3)), c("gilt", (-.25, 17.8, -2.5), (.9, 6.4, .5)), c("gilt", (-3.95, 20.5, -2.35), (8.3, .5, 5.8)),
            c("void", (-2.4, 17.9, -2.15), (4.8, 1.8, .2))]),
        bone("penacho", "head", (x, 24.4, .2), [c("gilt", (-.4, 24.2, -.8), (1.2, .8, 2.4))]),
        bone("hebra_1", "penacho", (x, 25, .8), [c("plume", (x - 1.3, 18.8, 3.4), (2.6, 6.4, .1)), c("plume", (x - 1.3, 18.8, 3.4), (2.6, 6.4, .1), (0, 90, 0))]),
        bone("hebra_1_baja", "hebra_1", (x, 19, 3.4), [c("plume", (x - 1.1, 13.4, 3.4), (2.2, 5.8, .1)), c("plume", (x - 1.1, 13.4, 3.4), (2.2, 5.8, .1), (0, 90, 0))]),
        bone("coraza", "torso", (x, 14, .5), [
            c("steel", (-3, 13.4, -2), (6.4, 4.2, 5)), c("steel_dark", (-2.7, 10.8, -1.8), (5.8, 2.7, 4.6)), c("gilt", (-3.1, 13.2, -2.1), (6.6, .5, 5.2)), c("soul", (-.35, 15, -2.3), (1.1, 1.1, .5), (0, 0, 45)), c("steel", (-2.4, 17.4, -1.7), (5.2, 1, 4.4))]),
        bone("faldar", "skirt-front", (x, 9.7, -1.6), [c("steel", (-2.8, 6.4, -2), (2.6, 4, .6), (-4, 0, 4)), c("steel", (.6, 6.4, -2), (2.6, 4, .6), (-4, 0, -4))]),
        bone("faldar_der", "skirt-right", (-2.8, 9.7, .5), [c("steel_dark", (-3.4, 6.2, -1.1), (.6, 4, 3.4))]),
        bone("faldar_izq", "skirt-left", (3.2, 9.7, .5), [c("steel_dark", (3.1, 6.2, -1.1), (.6, 4, 3.4))]),
        bone("bota_der", "right-leg", (-1, 1, 0), [c("steel_dark", (-2.1, 0, -2.2), (2.2, 1.6, 3.6)), c("steel", (-2, 1.5, -1), (2, 4, 2.3))]),
        bone("bota_izq", "left-leg", (1.4, 1, 0), [c("steel_dark", (.4, 0, -2.2), (2.2, 1.6, 3.6)), c("steel", (.5, 1.5, -1), (2, 4, 2.3))]),
    ]
    for side, limb, low, px, name in ((-1, "right-arm2", "right-forearm", -3.8, "der"), (1, "left-arm", "left-forearm", 4.2, "izq")):
        made.append(bone("hombrera_" + name, limb, (px, 17.8, .8), [
            c("steel", (px - 2.4, 16.6, -1.6), (4.8, 2.4, 4.8), (0, 0, side * -10)), c("steel_dark", (px - 2.1, 14.9, -1.3), (4.2, 1.9, 4.2), (0, 0, side * -6)), c("gilt", (px - 2.5, 16.3, -1.7), (5, .5, 5), (0, 0, side * -10))]))
        made.append(bone("guantelete_" + name, low, (px, 11.6, .8), [c("steel", (px - 1.9, 10, -1.1), (3.8, 2.8, 3.8)), c("gilt", (px - 2, 12.6, -1.2), (4, .5, 4))]))
    made.append(bone("espada", "right-forearm", GRIP, sword(c, *GRIP, 1.15)))
    # Three swords behind each shoulder, points down, as the feathers of a wing. MageView hides the ones he has thrown.
    for side, name in ((-1, "der"), (1, "izq")):
        for i, (dx, dy, lean) in enumerate(((2.6, 3.4, 26), (4.2, 1.6, 48), (4.9, -.8, 72))):
            px, py = x + side * dx, 18 + dy
            made.append(bone(f"hoja_{name}_{i + 1}", "torso", (px, py, 5.4), sword(c, px, py, 5.4, .82), (0, 0, side * -lean)))
    return made


def sword(c, x, y, z, size):
    """Held by the grip, with the point down."""
    at = lambda dx, dy, dz: (x + dx * size, y + dy * size, z + dz * size)
    of = lambda *sizes: tuple(round(v * size, 3) for v in sizes)
    return [c("steel_dark", at(-.35, -1.4, -.35), of(.7, 2.8, .7)), c("gilt", at(-.55, 1.3, -.55), of(1.1, 1, 1.1)), c("gilt", at(-2.2, -2, -.5), of(4.4, .8, 1)), c("soul", at(-.4, -2.1, -.65), of(.8, .9, 1.3)),
            c("blade", at(-.85, -10.6, -.2), of(1.7, 8.8, .4)), c("blade", at(-.55, -12.4, -.18), of(1.1, 1.9, .36))]


MAGES = {
    "tide_mage": (tide, {"cloth": (196, .5, .98), "lining": (288, .42, 1.1), "trim": (174, .34, .86), "glow": (174, .55, 1.25), "bone": (170, .14, .86)}),
    "gale_mage": (gale, {"cloth": (156, .24, 1.35), "lining": (30, .62, 1.35), "trim": (158, .3, 1.5), "glow": (152, .4, 1.4), "bone": (36, .3, 1)}),
    "thorn_mage": (thorn, {"cloth": (92, .42, .74), "lining": (24, .52, .8), "trim": (84, .56, .9), "glow": (84, .7, 1.25), "bone": (30, .38, .62)}),
    "frost_mage": (frost, {"cloth": (216, .5, 1.05), "lining": (208, .14, 1.9), "trim": (204, .2, 1.5), "glow": (198, .4, 1.4), "bone": (206, .3, 1.02)}),
    "shadow_mage": (shadow, {"cloth": (264, .5, .46), "lining": (276, .62, .9), "trim": (268, .5, .9), "glow": (274, .55, 1.35), "bone": (262, .3, .34)}),
    "steel_mage": (steel, {"cloth": (226, .34, .72), "lining": (228, .5, 1.1), "trim": (40, .5, 1.05), "glow": (224, .35, 1.4), "bone": (226, .2, .7)}),
    "ash_mage": (ash, {"cloth": (16, .34, .74), "lining": (10, .84, 1.5), "trim": (27, .92, .92), "glow": (42, .72, 1.25), "bone": (22, .2, .52)}),
    "stone_mage": (stone, {"cloth": (32, .4, 1.12), "lining": (74, .46, 1.05), "trim": (37, .78, .82), "glow": (43, .7, 1.25), "bone": (38, .2, .88)}),
    "thunder_mage": (thunder, {"cloth": (346, .5, .62), "lining": (350, .88, 1.55), "trim": (352, .86, .86), "glow": (354, .5, 1.25), "bone": (350, .05, .92)}),
}


def main():
    source = json.loads((ASSETS / "geo/mago_corrupto.geo.json").read_text(encoding="utf-8"))
    skin = np.asarray(Image.open(ASSETS / "textures/entity/mago_corrupto.png").convert("RGBA")).astype(float)
    for name in sys.argv[1:] or MAGES:
        dress, colours = MAGES[name]
        geo = copy.deepcopy(source)
        shape = geo["minecraft:geometry"][0]
        shape["description"].update(identifier="geometry." + name, texture_width=WIDTH, texture_height=TALL.get(name, HEIGHT), visible_bounds_width=4, visible_bounds_height=4)
        base, glow = dye(skin, colours)
        sheet = Sheet(name, base)
        sheet.light[:glow.shape[0]] = glow
        shape["bones"] += dress(sheet, {bone["name"]: bone for bone in shape["bones"]})
        # Where MageView lights the fires: over the crown and in the palm. The drowned one has it in the pearl.
        shape["bones"].append(bone("llama", "head", (.2, 23.2, .4)))
        if name != "tide_mage":
            shape["bones"].append(bone("mano", "right-forearm", (-3.7, 6.6 if name == "stone_mage" else 9, .6)))
        (ASSETS / f"geo/{name}.geo.json").write_text(json.dumps(geo, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
        pixels = sheet.pixels.round().clip(0, 255).astype(np.uint8)
        light = np.where(sheet.light[..., None] & (pixels[..., 3:] > 0), pixels, 0).astype(np.uint8)
        for suffix, image in (("", pixels), ("_glowmask", light)):
            Image.fromarray(image).save(ASSETS / f"textures/entity/{name}{suffix}.png", optimize=True)
        print(name, "used up to row", math.ceil(sheet.y + sheet.tall), "of", sheet.height)


if __name__ == "__main__":
    main()
