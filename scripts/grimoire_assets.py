"""Builds the twelve grimoires: shape and movements (grimoire/*.json), textures, glow and icons.

GrimoireShape.java draws what this writes. All lengths are in pixels of the model; the drawings on the covers use a
grid of half pixels whose center is the middle of the cover, with X from the spine outwards and Y downwards.
Usage, from anywhere: python scripts/grimoire_assets.py (needs numpy and Pillow). F3+T in the game reloads them.
"""
import json
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/arcane_grimoires"
TEXTURES = ASSETS / "textures/entity/grimoire"
PAD = 8
Y, X = np.mgrid[-15.5 - PAD:16 + PAD, -10.5 - PAD:11 + PAD]
INSIDE = (abs(X) < 11) & (abs(Y) < 16)
SWATCHES = {"A": [44, 0, 30, 32], "B": [76, 0, 30, 32], "C": [44, 34, 30, 32], "D": [76, 34, 30, 32]}
FRONT, BACK = "front", "back"


# ---------- drawings ----------
def disc(x, y, r): return np.hypot(X - x, Y - y) <= r
def ring(x, y, inner, outer): return disc(x, y, outer) & ~disc(x, y, inner)
def rect(x0, y0, x1, y1): return (X > x0) & (X < x1) & (Y > y0) & (Y < y1)
def rhombus(x, y, w, h): return abs(X - x) / w + abs(Y - y) / h <= 1


def line(x0, y0, x1, y1, thick, tip=None):
    """A stroke whose half width goes from thick to tip."""
    dx, dy = x1 - x0, y1 - y0
    t = np.clip(((X - x0) * dx + (Y - y0) * dy) / (dx * dx + dy * dy), 0, 1)
    return np.hypot(X - x0 - t * dx, Y - y0 - t * dy) <= thick + ((thick if tip is None else tip) - thick) * t


def path(points, thick):
    mask = np.zeros(X.shape, bool)
    for a, b in zip(points, points[1:]):
        mask |= line(*a, *b, thick)
    return mask


def poly(points):
    mask = np.zeros(X.shape, bool)
    for (x0, y0), (x1, y1) in zip(points, points[1:] + points[:1]):
        if y0 != y1:
            mask ^= ((y0 > Y) != (y1 > Y)) & (X < (x1 - x0) * (Y - y0) / (y1 - y0) + x0)
    return mask


def grow(mask, by):
    out = mask.copy()
    for dy in range(-by, by + 1):
        for dx in range(-by, by + 1):
            if abs(dx) + abs(dy) <= by:
                out |= np.roll(np.roll(mask, dy, 0), dx, 1)
    return out


def border(width): return INSIDE & ~((abs(X) < 11 - width) & (abs(Y) < 16 - width))
def corners(size): return INSIDE & ((11 - abs(X)) + (16 - abs(Y)) < size)


def rectangles(mask):
    """Covers the mask with few rectangles: x, y, width and height in pixels of the model."""
    left, out = mask.copy(), []
    for r, c in zip(*np.nonzero(mask)):
        if not left[r, c]:
            continue
        w = 1
        while c + w < left.shape[1] and left[r, c + w]:
            w += 1
        h = 1
        while r + h < left.shape[0] and left[r + h, c:c + w].all():
            h += 1
        left[r:r + h, c:c + w] = False
        out.append(((X[r, c] - .5) / 2, (Y[r, c] - .5) / 2, w / 2, h / 2))
    return out


# ---------- pieces ----------
class Part:
    def __init__(self, book, name, parent, pivot, turn, moves, side=1):
        self.book, self.side = book, side
        self.data = {"name": name, "pivot": list(pivot)}
        if parent:
            self.data["parent"] = parent
        if turn:
            self.data["turn"] = list(turn)
        if moves:
            self.data["moves"] = [list(m) for m in moves]

    def box(self, mat, x, y, z, w, h, d):
        """x, y, z is the corner. On a back cover, x is measured outwards too."""
        if self.side < 0:
            x = -x - w
        self.book.seed += 1
        self.data.setdefault("boxes", []).append([round(v, 3) for v in (x, y, z, w, h, d)] + ["ABCD".index(mat), self.book.seed % 97])
        return self

    def cube(self, mat, x, y, z, w, h=None, d=None):
        """x, y, z is the center."""
        h, d = h or w, d or w
        return self.box(mat, x - w / 2, y - h / 2, z - d / 2, w, h, d)


class Pair:
    """The same piece on both covers, mirrored."""
    def __init__(self, parts): self.parts = parts

    def box(self, *a):
        for p in self.parts: p.box(*a)
        return self

    def cube(self, *a):
        for p in self.parts: p.cube(*a)
        return self


class Book:
    def __init__(self, name, leather, mats, glow="C", paper=(240, 226, 200), ink=(110, 84, 80), glowing_ink=None):
        self.name, self.leather, self.mats, self.glow = name, leather, mats, glow
        self.paper, self.ink, self.glowing_ink = paper, ink, glowing_ink
        self.seed, self.parts, self.window, self.layers = 0, [], None, None
        self.rng = np.random.default_rng(sum(map(ord, name)))
        self.dice = random.Random(name)
        self.art = np.zeros((*X.shape, 3)) + leather
        self.shine = np.zeros((*X.shape, 3))
        self.top, self.height = np.zeros((*X.shape, 3)) + leather, np.zeros(X.shape)
        self.art *= (1 + (self.rng.random(X.shape) - .5) * .26)[..., None]
        self.spine = self.part("spine")
        self.spine.data["wraps"] = [[-2.5, -8, -6, 5, 16, 2, 24, 0]]
        self.front = self.part(FRONT, pivot=(2, 0, -5), moves=[("swing", "y", 1)])
        self.back = self.part(BACK, pivot=(-2, 0, -5), moves=[("swing", "y", -1)], side=-1)
        for cover in (self.front, self.back):
            cover.data["wraps"] = [[-.5, -8, 0, 1, 16, 11, 0, 0]]
        for name, x, u, move in (("left", 1.5, 0, ("swing", "y", 1)), ("flip", .5, 22, ("page", "y")), ("right", -.5, 0, ("swing", "y", -1))):
            self.part("pages_" + name, pivot=(x - .5 if name != "right" else -1, 0, -5), moves=[move]).data["wraps"] = [[-.5, -7, 0, 1, 14, 10, u, 28]]
        self.part("halo", moves=[("halo", "x")])

    def part(self, name, parent=None, pivot=(0, 0, 0), turn=None, moves=(), side=1):
        part = Part(self, name, parent, pivot, turn, moves, side)
        self.parts.append(part)
        return part

    def on_covers(self, name, x, y, z, turn=None, moves=(), parent=None):
        """A piece that moves on its own, hung from both covers. x is measured outwards; y and z from the hinge."""
        def flip(move):
            move = list(move)
            if move[1] in "yz" and move[0] in ("open", "wake", "spin", "sway") or move[1] == "x" and move[0] == "bob":
                move[2:] = [-v if i != 1 or move[0] in ("wake", "spin") else v for i, v in enumerate(move[2:])]
            return move
        made = []
        for side, cover in ((1, FRONT), (-1, BACK)):
            t = turn and (turn[0], turn[1] * side, turn[2] * side)
            made.append(self.part(f"{name}_{cover}", f"{parent}_{cover}" if parent else cover, (x * side, y, z), t,
                                  [m if side > 0 else flip(m) for m in moves], side))
        return Pair(made)

    def relief(self, mask, mat, low, high, into=None):
        """Raises a drawing over both covers, or over a piece hung from the middle of them."""
        if into is None:
            self.mark(mask, mat, high)
        for bx, by, w, h in rectangles(mask):
            if into is None:
                Pair([self.front, self.back]).box(mat, low, by, bx + 5.5, high - low, h, w)
            else:
                into.box(mat, low, by, bx, high - low, h, w)

    def mark(self, mask, mat, high=2):
        """What the icon shows there."""
        seen = mask & (high > self.height)
        self.top[seen], self.height[seen] = self.mats[mat][0], high

    def icon(self):
        """The cover seen from the front, in the sixteen pixels of an item."""
        image = np.zeros((16, 16, 4))
        cover = self.top[PAD:-PAD, PAD + 1:-PAD - 1].reshape(16, 2, 10, 2, 3)
        # Of the four half pixels, the one that stands out the most.
        cover = cover.transpose(0, 2, 1, 3, 4).reshape(16, 10, 4, 3)
        best = np.abs(cover - self.leather).sum(-1).argmax(-1)
        cover = np.take_along_axis(cover, best[..., None, None].repeat(3, -1), 2)[:, :, 0]
        image[1:15, 3:13, :3], image[1:15, 3:13, 3] = cover[1:15], 255
        image[1:15, 13, :3], image[1:15, 13, 3] = np.array(self.paper) * .92, 255
        dark = np.array(self.leather) * .45
        for area in ((0, slice(3, 14)), (15, slice(3, 14)), (slice(1, 15), 2), (slice(1, 15), 14)):
            image[area][..., :3], image[area][..., 3] = dark, 255
        return Image.fromarray(image.clip(0, 255).astype(np.uint8), "RGBA")

    def paint(self, mask, color, glow=0):
        self.top[mask & (self.height == 0) & (glow > .8)] = color
        self.art[mask] = np.array(color) * (1 + (self.rng.random(X.shape) - .5) * .2)[mask][:, None]
        if glow:
            self.shine[mask] = np.array(color) * glow

    def hole(self, mask, window, layers):
        """The drawing becomes a window to a distant place. Each layer: depth, size, drift and strength."""
        self.window, self.layers = window, layers
        for part, side in ((self.front, 1), (self.back, -1)):
            part.data["windows"] = [[side * .53, y, x + 5.5, h, w] for x, y, w, h in rectangles(mask)]

    def floaters(self, count, closed, opened, speed, build, **more):
        """Pieces that go around the book. build(part, i) makes each one."""
        for i in range(count):
            orbit = self.part(f"orbit{i}", "halo", moves=[("orbit", "x", closed + more.get("spread", 0) * (i % 3), opened + more.get("spread", 0) * (i % 3), i * math.tau / count, speed)])
            part = self.part(f"floater{i}", orbit.data["name"], turn=(i * 1.3, i * .7, i * 2.1) if more.get("tumble") else None,
                             moves=[("bob", "x", 1.6, .06, i * 1.9, 0)] + ([("spin", "y", .03 + .01 * (i % 3), 0)] if more.get("tumble") else []))
            build(part, i)

    def relic(self, moves=(), y=-1):
        """What appears over the open pages."""
        return self.part("relic", pivot=(0, y, .4), moves=[("grow", "y", .25), ("bob", "y", .5, .09, 0, 0), *moves])

    def bands(self, mat, *heights, size=1.2):
        for y in heights:
            self.spine.box(mat, -2.8, y - size / 2, -6.35, 5.6, size, 2.3)

    # ---------- files ----------
    def save(self):
        shape = {"swatches": SWATCHES, "glow": self.glow, "parts": [p.data for p in self.parts]}
        if self.window:
            shape |= {"window": self.window, "layers": self.layers}
        folder = ASSETS / "grimoire"
        folder.mkdir(exist_ok=True)
        (folder / f"{self.name}.json").write_text(json.dumps(shape, separators=(",", ":")) + "\n", encoding="utf-8")
        sheet, glow = np.zeros((256, 256, 4)), np.zeros((256, 256, 4))
        glow[..., 3] = 255
        def put(u, v, colors, shine=None):
            h, w = colors.shape[:2]
            sheet[v:v + h, u:u + w, :3], sheet[v:v + h, u:u + w, 3] = colors, 255
            if shine is not None:
                glow[v:v + h, u:u + w, :3] = shine
        def noise(h, w, color, by): return np.array(color) * (1 + (self.rng.random((h, w)) - .5) * by)[..., None]
        put(0, 0, noise(54, 48, self.leather, .25))
        art, shine = self.art[PAD:-PAD, PAD:-PAD], self.shine[PAD:-PAD, PAD:-PAD]
        put(0, 22, art, shine)
        put(24, 22, art, shine)
        put(48, 0, noise(36, 28, np.array(self.leather) * .85, .25))
        for u in (0, 44):
            put(u, 56, noise(48, 44, self.paper, .06))
            sheet[56:76, u:u + 44, :3] *= np.array([1, .92, .8, .94])[np.arange(44) % 4][None, :, None]
            for start in (u, u + 22):
                for x in (0, 19):
                    sheet[76:104, start + x, :3] *= .82
                sheet[76:104, start + 20:start + 22, :3] *= np.array([1, .84])[None, :, None]
                for row in range(5, 21, 3):
                    for x in range(3, 17 if row < 20 else 11):
                        if (x * 7 + row * 5 + start) % 11:
                            sheet[76 + row, start + x, :3] = self.ink
                            if self.glowing_ink:
                                glow[76 + row, start + x, :3] = self.glowing_ink
        for letter, (color, by) in self.mats.items():
            u, v, w, h = (n * 2 for n in SWATCHES[letter])
            put(u, v, noise(h, w, color, by), np.zeros((h, w, 3)) + np.array(color) * .8 if letter in self.glow else None)
        for name, pixels in ((self.name, sheet), (self.name + "_glow", glow)):
            Image.fromarray(pixels.clip(0, 255).round().astype(np.uint8), "RGBA").save(TEXTURES / f"{name}.png", optimize=True)


def windows():
    """Tiles for what is seen through a hole: a background, and dots of light that are added to it."""
    size = 64
    yy, xx = np.mgrid[0:size, 0:size] / size * math.tau
    for name, dark, tint, dots, lights in (
            ("void", (14, 6, 40), (104, 46, 176), 58, ((255, 255, 255), (190, 160, 255), (130, 170, 255))),
            ("deep", (4, 26, 52), (10, 104, 138), 30, ((120, 240, 255), (60, 190, 220), (190, 255, 240)))):
        rng = random.Random(name)
        cloud = sum(np.sin(xx * a + yy * b + rng.random() * 6) for a, b in ((1, 1), (2, -1), (-1, 2), (3, 1), (1, -3))) / 5
        base = np.array(dark) + np.array(tint) * (cloud.clip(0, 1) ** .8)[..., None]
        Image.fromarray(np.dstack([base, np.full((size, size), 255)]).clip(0, 255).astype(np.uint8), "RGBA").save(TEXTURES / f"window_{name}.png")
        far = np.zeros((size, size, 3))
        for _ in range(dots):
            x, y, color = rng.randrange(size), rng.randrange(size), np.array(rng.choice(lights))
            far[y, x] = color
            if rng.random() < .3:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    far[(y + dy) % size, (x + dx) % size] = color * .45
        Image.fromarray(np.dstack([far, np.full((size, size), 255)]).clip(0, 255).astype(np.uint8), "RGBA").save(TEXTURES / f"window_{name}_far.png")


# ---------- the twelve ----------
def stellar_void():
    """A crypt: two stone doors under a pointed arch, and behind them there is only the void."""
    b = Book("stellar_void", (46, 40, 72), {"A": ((74, 68, 104), .3), "B": ((150, 146, 190), .22), "C": ((168, 130, 255), .15), "D": ((16, 12, 34), .3)},
             paper=(44, 36, 78), ink=(178, 160, 255), glowing_ink=(120, 100, 220))
    course = np.floor((Y + 16) / 4)
    joint = ((Y + 16) % 4 < 1) | ((X + 40 + (course % 2) * 3.5) % 7 < 1)
    b.art[joint] *= .55
    opening = rect(-6, -3, 6, 11) | disc(5.5, -3, 11.6) & disc(-5.5, -3, 11.6) & (Y < -2)
    frame = grow(opening, 2) & ~opening & (Y < 11)
    b.hole(opening, "void", [[4, 18, .0011, .55], [14, 24, -.0007, .8], [40, 40, .0004, 1]])
    b.relief(frame, "B", .4, 1.15)
    b.relief(rect(-9, 9, -6, 13) | rect(6, 9, 9, 13) | rect(-9, -4, -6, -2) | rect(6, -4, 9, -2), "B", .4, 1.4)
    b.relief(rect(-9, 11, 9, 13), "A", .4, 1.5)
    b.relief(rect(-11, 13, 11, 16), "A", .4, 1.9)
    b.relief(rect(-11, -16, -9, 13) | rect(9, -16, 11, 13), "A", .4, 1.0)
    # The gable, with its pinnacles, rises over the book.
    b.relief(rect(-11, -17, 11, -15) | poly([(-9, -16), (0, -22), (9, -16)]) & ~disc(0, -17.5, 1.6), "A", -.6, .9)
    b.relief(rect(-11, -20, -9, -16) | rect(9, -20, 11, -16) | rect(-10.5, -22, -9.5, -20) | rect(9.5, -22, 10.5, -20) | rect(-1, -24, 1, -21), "B", -.4, .7)
    b.relief(disc(0, -17.5, 1.6), "C", -.3, .6)
    b.relief(rhombus(0, -14, 1.6, 2.2), "C", 1.1, 1.5)
    half = opening & (X < 0)
    rune = (path([(-3, -5), (-3, 7)], .5) | path([(-5, -1), (-3, -3), (-1, -1)], .5) | path([(-5, 5), (-3, 3), (-1, 5)], .5))
    for name, hinge, mask, angle in (("door_in", -6, half, 2.0), ("door_out", 6, opening & (X > 0), -2.0)):
        door = b.on_covers(name, .75, 0, 5.5 + hinge / 2, moves=[("wake", "y", angle * .62, angle * .3)])
        shift = -int(hinge)
        moved = np.roll(mask, shift, 1)
        sign = np.roll(rune if hinge < 0 else rune[:, ::-1], shift, 1) & moved
        b.relief(moved, "A", -.15, .2, door)
        b.relief(sign, "C", .2, .4, door)
    b.bands("B", -6, 6, size=1.6)
    b.spine.box("C", -.6, -3.5, -6.5, 1.2, 7, 1)
    def shard(part, i):
        part.box("A", -.6, -1.2, -.6, 1.2, 2.4, 1.2).box("D", -.4, -1.8, -.4, .8, 3.6, .8).box("C", -.7, -.2, -.7, 1.4, .4, 1.4)
    b.floaters(5, 11.5, 14, .012, shard, tumble=True, spread=1)
    core = b.relic([("spin", "y", .05, 2)], y=-2)
    core.cube("D", 0, 0, 0, 2.6)
    orbit = b.part("relic_ring", "relic", turn=(.5, 0, .3), moves=[("spin", "y", -.13, 3)])
    for i in range(10):
        a = i * math.tau / 10
        orbit.cube("C", 2.9 * math.cos(a), 0, 2.9 * math.sin(a), .7, .35, .7)
    return b


def ash_flame():
    """Burnt basalt split by lava, with a crest of living flames."""
    b = Book("ash_flame", (46, 36, 38), {"A": ((40, 32, 35), .35), "B": ((92, 74, 68), .3), "C": ((255, 104, 22), .22), "D": ((255, 200, 70), .15)}, glow="CD",
             paper=(222, 196, 156), ink=(92, 40, 26))
    for i in range(9):
        a, x, y = i * math.tau / 9 + .2, 0, 0
        for _ in range(9):
            nx, ny = x + 2.6 * math.cos(a), y + 2.6 * math.sin(a)
            b.paint(line(x, y, nx, ny, .75), (255, 110 + b.dice.randrange(70), 24), .9)
            x, y, a = nx, ny, a + b.dice.uniform(-.7, .7)
    jag = np.sin(X * 1.9) + np.sin(Y * 1.7)
    b.relief(INSIDE & ((11 - abs(X)) + (16 - abs(Y)) < 11 + jag), "A", .4, 1.1)
    b.relief(INSIDE & ((11 - abs(X)) + (16 - abs(Y)) < 6 + jag), "B", 1.1, 1.5)
    b.relief(ring(0, 1, 7, 8.8) & (abs(X * .7 - Y) > 1.6), "B", .4, 1.0)
    outer = disc(0, 3, 4.6) | poly([(-4.6, 2), (-3.4, -3), (-1.6, -1.5), (.8, -8), (2.4, -2.5), (3.4, -4), (4.6, 2)])
    inner = disc(0, 4, 2.5) | poly([(-2.4, 4), (.4, -2.6), (2.4, 4)])
    b.relief(outer & ~inner, "C", .5, 1.3)
    b.relief(inner, "D", .5, 1.7)
    b.relief(poly([(-11, -15), (-10, -21), (-7, -15)]) | poly([(5, -15), (10.5, -24), (11.5, -15)]) | poly([(4, 15), (11, 21), (11.4, 14)]), "A", -.7, .7)
    for i, (z, tall, wide) in enumerate(((2.4, 3.2, 1.5), (4, 4.8, 1.7), (5.8, 3.8, 1.6), (7.3, 5.2, 1.6))):
        flame = b.on_covers(f"flame{i}", 0, -7.9, z, moves=[("flame", "y", .33 + .05 * i, i * 2.1)])
        flame.box("C", -.6, -tall * .55, -wide / 2, 1.2, tall * .55, wide).box("C", -.4, -tall * .85, -wide / 4, .8, tall * .3, wide / 2)
        flame.box("D", -.3, -tall * .4, -wide / 3.4, 1.3, tall * .4, wide / 1.7)
    b.bands("A", -5.5, 0, 5.5, size=1.8)
    b.spine.box("C", -2.65, -2.9, -6.2, 5.3, .5, 2).box("C", -2.65, 2.6, -6.2, 5.3, .5, 2)
    for i in range(9):
        a = i * 2.4
        ember = b.part(f"ember{i}", "halo", ((i % 3 - 1) * 2.5, 5 - i % 4, 7.5 * math.cos(a)), moves=[("rise", "y", 15, 46 + i * 7, i * .31), ("spin", "y", .1, 0)])
        ember.cube("CD"[i % 2], 0, 0, 0, .8 - .1 * (i % 3))
    fire = b.relic(y=1.2)
    for i, (x, z, tall) in enumerate(((0, 0, 5.4), (-1.1, .3, 3.6), (1.1, -.2, 4))):
        tongue = b.part(f"tongue{i}", "relic", (x, 0, z), moves=[("flame", "y", .37 + i * .06, i * 1.7)])
        tongue.box("C", -.9, -tall * .6, -.7, 1.8, tall * .6, 1.4).box("C", -.45, -tall, -.4, .9, tall * .4, .8).box("D", -.5, -tall * .45, -.8, 1, tall * .45, 1.6)
    return b


def cutting_gale():
    """A winged book: feathers of wind that spread when it opens."""
    b = Book("cutting_gale", (44, 98, 84), {"A": ((198, 226, 212), .14), "B": ((240, 252, 246), .08), "C": ((128, 255, 206), .1), "D": ((232, 200, 116), .2)},
             paper=(238, 244, 230), ink=(60, 122, 104))
    for i in range(5):
        b.paint((abs(Y - (i * 7 - 14) - 2 * np.sin(X * .45 + i)) < .7) & INSIDE, (92, 164, 140))
    b.relief(border(1.2) | corners(5), "A", .4, .85)
    b.relief(corners(3.2), "D", .8, 1.2)
    spiral = np.zeros(X.shape, bool)
    for arm in range(3):
        points = [((1 + t * .62) * math.cos(t * .42 + arm * math.tau / 3), (1 + t * .62) * math.sin(t * .42 + arm * math.tau / 3)) for t in range(12)]
        for i, (p, q) in enumerate(zip(points, points[1:])):
            spiral |= line(*p, *q, 1.35 - .08 * i)
    b.relief(spiral, "C", .5, 1.15)
    b.relief(ring(0, 0, 8.3, 9.4) & (np.sin(np.arctan2(Y, X) * 3 + 1) > -.4), "A", .4, 1.0)
    b.relief(disc(0, 0, 1.6), "B", .5, 1.5)
    for i in range(7):
        base = -1.15 + i * .36
        length = 9.5 - abs(i - 1.5) * 1.05
        wing = b.on_covers(f"feather{i}", .05 + (i % 2) * .35, -4.4 + i * 1.25, 9.8, turn=(-base * .25, 0, 0),
                           moves=[("open", "x", -base * .75), ("sway", "x", .05, .13, i * .35), ("sway", "y", .09, .13, i * .3)])
        wing.box("B", -.25, -.85, 0, .5, 1.7, length * .72).box("A", -.2, -.6, length * .72, .4, 1.2, length * .2)
        wing.box("C", -.12, -.25, length * .9, .24, .5, length * .16).box("D", -.35, -.3, 0, .7, .6, length * .3)
    b.bands("A", -6.4, 6.4, size=.9)
    b.bands("D", -3, 3, size=.6)
    def blade(part, i):
        for k in range(5):
            a = -.9 + k * .45
            part.cube("C" if k % 4 else "B", 0, 3 * math.cos(a) - 3, 3 * math.sin(a), .3, 1 - .12 * abs(k - 2), 1.5)
    b.floaters(3, 11, 13.5, .055, blade)
    wind = b.relic(y=2)
    for i in range(6):
        whirl = b.part(f"whirl{i}", "relic", (.3 * math.sin(i * 2), -i * 1.1, 0), moves=[("spin", "y", .32 - .025 * i, 4)])
        r = .5 + i * .42
        for k in range(4):
            a = k * math.tau / 4
            whirl.cube("CB"[k % 2], r * math.cos(a), 0, r * math.sin(a), .55 + abs(math.sin(a)) * r, .4, .55 + abs(math.cos(a)) * r)
    return b


def primordial_stone():
    """A slab torn from the mountain, uneven and mossy, with amber still inside."""
    b = Book("primordial_stone", (88, 78, 70), {"A": ((132, 122, 110), .28), "B": ((84, 74, 66), .3), "C": ((255, 178, 60), .18), "D": ((112, 142, 58), .35)},
             paper=(222, 204, 168), ink=(110, 78, 48))
    seeds = [(b.dice.uniform(-13, 13), b.dice.uniform(-18, 18)) for _ in range(26)]
    far = np.array([np.hypot(X - x, (Y - y) * 1.1) for x, y in seeds])
    near, order = far.argmin(0), np.sort(far, 0)
    seam = order[1] - order[0] < 1.1
    center = rhombus(0, 0, 6.6, 9)
    b.paint(seam & INSIDE, (240, 150, 40), .6)
    for i in range(len(seeds)):
        rock = (near == i) & ~seam & ~center & (abs(X) < 12.5 - i % 2) & (abs(Y) < 17.5 - i % 3) & (X > -11)
        b.relief(rock, "AB"[i % 3 == 0], -.6 if i % 2 else .3, .8 + .28 * (i * 7 % 5))
        if i % 4 == 1:
            b.relief(rock & (Y < seeds[i][1]), "D", .8 + .28 * (i * 7 % 5), 1.05 + .28 * (i * 7 % 5))
    b.relief(center & ~rhombus(0, 0, 5, 7), "B", .4, 1.6)
    b.mark(rhombus(0, 0, 4.6, 7), "C", 9)
    for i, (y, z, w, h, turn) in enumerate(((0, 0, 1.9, 5.2, 0), (.9, -1.1, 1.3, 3.2, .5), (.7, 1.1, 1.3, 3.4, -.45), (-1, .8, 1, 2.4, -.8))):
        b.on_covers(f"crystal{i}", .6, y, 5.5 + z, turn=(turn, .78, 0)).box("C", -w / 2, -h / 2, -w / 2, w, h, w).box("C", -w / 3.4, -h / 2 - .6, -w / 3.4, w / 1.7, h + 1.2, w / 1.7)
    b.bands("A", -6, -1, 5, size=2.4)
    b.bands("D", -4.5, size=.7)
    def rock(part, i):
        s = 1.6 + .5 * (i % 3)
        part.cube("A", 0, 0, 0, s, s * .8, s * 1.2).cube("B", .4, .3, 0, s * .9, s * .8, s * .8).cube("D" if i % 2 else "C", 0, -s * .42, 0, s * .6, .3, s * .7)
    b.floaters(6, 11.3, 14, .009, rock, tumble=True, spread=.9)
    gem = b.relic([("spin", "y", .04, 2)], y=-1.5)
    gem.box("C", -.9, -2.6, -.9, 1.8, 5.2, 1.8).box("C", -.5, -3.4, -.5, 1, 6.8, 1).cube("A", 0, 2.4, 0, 2.8, 1, 2.8).cube("B", .5, 2.9, .3, 2, .9, 2.2)
    return b


def abyssal_tides():
    """A porthole to the abyss, overgrown with coral, and tentacles that come out of it."""
    b = Book("abyssal_tides", (16, 50, 82), {"A": ((70, 146, 142), .3), "B": ((240, 116, 124), .22), "C": ((66, 222, 255), .12), "D": ((228, 246, 240), .08)},
             paper=(214, 232, 224), ink=(28, 96, 120))
    for i in range(6):
        b.paint((abs(Y - (i * 6 - 15) - 1.3 * np.sin(X * .8 + i * 1.9)) < .7) & INSIDE, (30, 92, 126))
    hole = disc(0, -1, 6.4)
    b.hole(hole, "deep", [[5, 20, .0016, .7], [16, 26, .0009, .9], [36, 40, .0005, 1]])
    b.relief(ring(0, -1, 6.4, 8.6), "A", .4, 1.4)
    for i in range(8):
        a = i * math.tau / 8 + .39
        b.relief(disc(7.5 * math.cos(a), -1 + 7.5 * math.sin(a), .9), "D", 1.4, 1.75)
    b.relief(border(1.1), "A", .4, .8)
    b.relief(corners(5) & (Y < 0), "A", .4, 1.1)
    coral = np.zeros(X.shape, bool)
    for x, lean, tall in ((-8, -.2, 9), (-4, .1, 5), (5, -.1, 6), (9, .15, 11)):
        coral |= line(x, 16, x + lean * tall, 16 - tall, 1.1, .7)
        for k in (.45, .7):
            coral |= line(x + lean * tall * k, 16 - tall * k, x + lean * tall * k + 2.4, 16 - tall * k - 2.8, .8, .6) | line(x + lean * tall * k, 16 - tall * k, x + lean * tall * k - 2.2, 16 - tall * k - 2, .8, .6)
    b.relief(coral & ~disc(0, -1, 8.6) & (abs(X) < 12) & (X > -11), "B", .4, 1.5)
    for i, (z, lean, way) in enumerate(((-2.3, .7, 1), (0, 0, -1), (2.3, -.7, 1))):
        parent = None
        for k in range(5):
            name = f"tentacle{i}{k}"
            w = 1.5 - .25 * k
            made = b.on_covers(name, .9 if k == 0 else .12, 1.6 if k == 0 else 1.7, 5.5 + z if k == 0 else 0, turn=(lean if k == 0 else .12 * way, 0, -.28 if k < 2 else .22),
                               moves=[("sway", "x", .17, .09, i * 2 + k * .7), ("sway", "z", .1, .07, i + k * .6)], parent=f"tentacle{i}{k - 1}" if k else None)
            made.box("A", -w / 2, 0, -w / 2, w, 1.9, w).box("B" if k % 2 else "C", w / 2 - .1, .5, -w / 5, .25, .8, w / 2.5)
    b.bands("A", -6, 0, 6, size=1.3)
    b.bands("C", -3, 3, size=.35)
    for i in range(10):
        a = i * 2.4
        bubble = b.part(f"bubble{i}", "halo", ((i % 3 - 1) * 2.6, 8 - i % 3, 8.5 * math.cos(a)), moves=[("rise", "y", 18, 70 + i * 9, i * .27), ("bob", "z", .8, .11, i, 0)])
        s = .7 + .25 * (i % 3)
        bubble.cube("C", 0, 0, 0, s, s, s).cube("D", 0, -s * .3, s * .3, s * .5, s * .5, s * .6)
    drop = b.relic([("pulse", "y", .05, .15, 0, .1)], y=-2)
    drop.cube("C", 0, 0, 0, 3, 2, 2).cube("C", 0, 0, 0, 2, 3, 2).cube("C", 0, 0, 0, 2, 2, 3).cube("D", -.7, -.8, 1, .8, .8, .8)
    wave = b.part("relic_wave", "relic", (0, 2.4, 0), moves=[("spin", "y", .09, 3)])
    for i in range(8):
        a = i * math.tau / 8
        wave.cube("CA"[i % 2], 3 * math.cos(a), .3 * (i % 2), 3 * math.sin(a), 1, .5, 1)
    return b


def crimson_lightning():
    """Black iron around a caged bolt; the current jumps between its rods."""
    b = Book("crimson_lightning", (42, 18, 28), {"A": ((78, 64, 74), .25), "B": ((150, 24, 48), .25), "C": ((255, 44, 78), .15), "D": ((255, 214, 222), .06)}, glow="CD",
             paper=(236, 210, 200), ink=(140, 24, 46))
    for i in range(7):
        x, y = b.dice.choice([(-11, b.dice.uniform(-15, 15)), (11, b.dice.uniform(-15, 15))])
        for _ in range(3):
            nx, ny = x * .82 + b.dice.uniform(-2, 2), y * .82 + b.dice.uniform(-3, 3)
            b.paint(line(x, y, nx, ny, .6) & INSIDE, (190, 26, 54), .55)
            x, y = nx, ny
    b.relief(border(1.6), "A", .4, 1.0)
    b.relief(corners(8) & ~corners(5.6), "B", .4, 1.2)
    b.relief(corners(5.6), "A", .4, 1.5)
    bolt = [(1, -13.5), (-6.5, 2), (-1.2, 2), (-4.5, 13.5), (7, -3.2), (1.8, -3.2), (6.5, -13.5)]
    big = poly(bolt)
    core = path([(3.4, -12), (-3.4, 0), (2.4, -.6), (-2.6, 10)], .62) & big
    b.relief(grow(big, 1) & ~big, "A", .4, .8)
    b.relief(big & ~core, "C", .5, 1.45)
    b.relief(core, "D", .5, 1.7)
    for y0, y1 in ((-11.6, -10.2), (10.2, 11.6)):
        b.relief(rect(-9.4, y0, 9.4, y1), "A", 1.5, 1.95)
        b.relief(rect(-9.4, y0, -8, y1) | rect(8, y0, 9.4, y1), "A", .9, 1.5)
    rods = ((-8, 1.6), (-8, 10), (8, 1.6), (8, 10))
    for i, (y, z) in enumerate(rods):
        up = -1 if y < 0 else 1
        rod = b.on_covers(f"rod{i}", 0, y, z)
        for k, (w, h) in enumerate(((1.5, .7), (.7, .9), (1.2, .5), (.6, 1.2))):
            top = sum(r[1] for r in ((1.5, .7), (.7, .9), (1.2, .5), (.6, 1.2))[:k])
            rod.box("AB"[k == 2], -w / 2, up * top if up > 0 else -top - h, -w / 2, w, h, w)
        rod.cube("D", 0, up * 3.6, 0, .9)
    for i in range(6):
        y, spots = (-11.4, 11.4)[i % 2], []
        for k in range(7):
            spots.append((y + b.dice.uniform(-1.4, 1.4) * (0 < k < 6), 1.6 + 8.4 * k / 6))
        arc = b.on_covers(f"arc{i}", 0, 0, 0, moves=[("flicker", "y", 3 + i % 3, i * 3.7, .38)])
        for (y0, z0), (y1, z1) in zip(spots, spots[1:]):
            arc.box("CD"[i % 3 == 0], -.2, min(y0, y1) - .2, z0, .4, abs(y1 - y0) + .4, .4).box("CD"[i % 3 == 0], -.2, y1 - .2, z0, .4, .4, z1 - z0 + .2)
    b.bands("A", -6, -2, 2, 6, size=1)
    b.spine.box("C", -.5, -6, -6.3, 1, 12, 1)
    for i in range(6):
        a, spark = i * math.tau / 6, b.part(f"spark{i}", "halo", moves=[("orbit", "x", 11.5, 14, i * math.tau / 6, .02), ("flicker", "y", 4, i * 5.1, .55)])
        spark.box("C", -.2, -1.6, -.2, .4, 1.6, .4).box("C", -.2, -.2, -.2, .4, .4, 1.5).box("D", -.2, 0, 1, .4, 1.6, .4)
    bolt3 = b.relic([("spin", "y", .06, 4)], y=-2)
    for k, (x, y) in enumerate(((1, -3), (.3, -2), (-.4, -1), (.6, -.4), (0, .6), (-.6, 1.6), (-1, 2.6))):
        bolt3.cube("D" if k in (2, 3, 4) else "C", x, y, 0, 1.3 if k != 3 else 2.2, 1.2, .8)
    return b


def thornwood():
    """Bark bound with briars, a rose that opens and leaves in the wind."""
    b = Book("thornwood", (80, 56, 36), {"A": ((74, 104, 44), .3), "B": ((104, 164, 58), .28), "C": ((206, 255, 110), .1), "D": ((226, 66, 116), .2)},
             paper=(226, 214, 170), ink=(72, 96, 42))
    grain = np.sin(X * 2.1 + 1.4 * np.sin(Y * .35)) > .55
    b.art[grain] *= .62
    b.art[np.sin(X * 2.1 + 1.4 * np.sin(Y * .35)) < -.8] *= 1.25
    vines = [lambda t: (-9 + 2 * math.sin(t * .5), t), lambda t: (8.6 + 1.8 * math.sin(t * .45 + 2), t)]
    for i, vine in enumerate(vines):
        points = [vine(t) for t in range(-16, 18, 2)]
        b.relief(path(points, 1.05) & INSIDE, "A", .4, 1.35)
        for k, (x, y) in enumerate(points[1:-1]):
            way = 1 if k % 2 else -1
            b.relief(line(x, y, x + way * 2.6, y - 1.6, .7, .4) & (abs(X) < 14) & (X > -11), "A", .6, 1.0)
            if k % 3 == 1:
                b.relief(rhombus(x - way * 2.4, y + 1, 2.2, 1.4) & (X > -11), "B", 1.0, 1.4)
    b.relief(path([(-11, -11), (-3, -9), (4, -12), (11, -10)], .9) & INSIDE | path([(-11, 11), (-2, 9.5), (5, 12), (11, 10)], .9) & INSIDE, "A", .4, 1.15)
    b.relief(disc(0, 0, 6.8) & (np.cos(np.arctan2(Y, X) * 5) > -.35) & ~disc(0, 0, 4), "B", .4, 1.0)
    for i in range(5):
        a = i * math.tau / 5
        b.on_covers(f"petal{i}", .9, 1.1 * math.sin(a), 5.5 + 1.1 * math.cos(a), turn=(-a, 0, 0), moves=[("wake", "y", -.38, -.35)]).box("D", 0, -1.2, 0, .5, 2.4, 2.1).box("D", .1, -.8, 2, .5, 1.6, .6)
        c = a + .6
        b.on_covers(f"bud{i}", 1.3, .5 * math.sin(c), 5.5 + .5 * math.cos(c), turn=(-c, 0, 0), moves=[("wake", "y", -.6, -.3)]).box("D", 0, -.7, 0, .45, 1.4, 1.2)
    b.mark(disc(0, 0, 4.6), "D", 8)
    b.mark(disc(0, 0, 1.5), "C", 9)
    b.on_covers("heart", 1.3, 0, 5.5).cube("C", .3, 0, 0, 1, 1.1, 1.1)
    roots = np.zeros(X.shape, bool)
    for x, lean in ((-8, -.1), (-4, .2), (1, -.15), (5, .2), (9, -.05)):
        roots |= line(x, 14, x + lean * 7, 19 + (x * 3) % 4, 1.2, .5)
    b.relief(roots & (X > -11), "A", -.4, .4)
    for i, (y, z) in enumerate(((-8, 3), (-8, 8.6), (-3, 11), (5, 11))):
        leaf = b.on_covers(f"leaf{i}", .2, y, z, turn=(-.4 if y > -8 else .9 - i * .7, 0, .3), moves=[("sway", "x", .16, .08, i * 1.4), ("sway", "z", .2, .06, i)])
        leaf.box("A", -.15, -.2, 0, .3, .4, 1.2).box("B", -.2, -.9, 1, .4, 1.8, 1.6).box("B", -.15, -.5, 2.6, .3, 1, .9)
    b.bands("A", -5.6, 1, 6, size=1.3)
    def leaf(part, i):
        part.cube("B", 0, 0, 0, .3, 1.5, 2).cube("B", 0, 0, 1.3, .25, .8, .8).cube("A", 0, 0, -1.2, .25, .3, .8)
        if i % 3 == 0:
            part.cube("D", 0, -1.6, 0, .35, 1, 1)
    b.floaters(6, 11.6, 14, .016, leaf, tumble=True, spread=.8)
    sprout = b.relic([("sway", "z", .09, .08, 0)], y=2.2)
    sprout.box("A", -.35, -4.4, -.35, .7, 4.4, .7).box("B", -2.2, -2.2, -.5, 2, .4, 1).box("B", .2, -3, -.5, 2, .4, 1)
    bloom = b.part("bloom", "relic", (0, -4.6, 0), moves=[("spin", "y", .03, 2)])
    for i in range(6):
        b.part(f"bloom{i}", "bloom", turn=(0, i * math.tau / 6, .45)).box("D", .2, -.3, -.7, 1.9, .4, 1.4)
    bloom.cube("C", 0, -.5, 0, 1.2)
    return b


def eternal_winter():
    """A block of ice with a snowflake frozen into it, icicles below and crystals above."""
    b = Book("eternal_winter", (74, 136, 186), {"A": ((218, 242, 252), .08), "B": ((136, 200, 236), .16), "C": ((178, 240, 255), .1), "D": ((255, 255, 255), .03)},
             paper=(232, 242, 248), ink=(74, 128, 172))
    for i in range(6):
        x, y, a = b.dice.uniform(-10, 10), b.dice.uniform(-14, 14), b.dice.uniform(0, 6)
        b.paint(line(x, y, x + 9 * math.cos(a), y + 9 * math.sin(a), .55) & INSIDE, (166, 218, 244))
    frost = np.sin(X * 1.3 + Y * .7) + np.sin(Y * 1.1 - X * .6)
    b.relief(INSIDE & ((11 - abs(X) < 2 + frost * .7) | (16 - abs(Y) < 2 + frost * .8)), "A", .4, .95)
    b.relief(corners(6 ) & (frost > -1.2), "B", .9, 1.35)
    flake = np.zeros(X.shape, bool)
    for i in range(6):
        a = i * math.tau / 6 + math.pi / 2
        c, s = math.cos(a), math.sin(a)
        flake |= line(0, 0, 9 * c, 9 * s, .72)
        for k, size in ((4.2, 3), (6.8, 2.2)):
            for way in (-1, 1):
                flake |= line(k * c, k * s, k * c + size * math.cos(a + way * .95), k * s + size * math.sin(a + way * .95), .6)
    b.relief(flake, "C", .5, 1.25)
    b.relief(rhombus(0, 0, 2.6, 3), "D", .5, 1.6)
    for i in range(8):
        z, tall = .9 + i * 1.33, (2.2, 4.4, 3, 5.6, 2.6, 4.8, 3.4, 1.8)[i]
        icicle = b.on_covers(f"icicle{i}", (i % 3 - 1) * .2, 7.9, z)
        icicle.box("B", -.55, 0, -.55, 1.1, tall * .4, 1.1).box("A", -.38, tall * .4, -.38, .76, tall * .35, .76).box("C", -.2, tall * .75, -.2, .4, tall * .3, .4)
    for i, (y, z, tall, turn) in enumerate(((-7.4, 9.8, 5.6, -.55), (-7.8, 8, 4.4, -.15), (-6, 10.6, 4, -1.05), (-7.8, 1.2, 3.2, .25))):
        b.on_covers(f"spike{i}", 0, y, z, turn=(turn, 0, 0)).box("B", -.75, -tall * .65, -.75, 1.5, tall * .65, 1.5).box("C", -.45, -tall, -.45, .9, tall * .36, .9)
    b.bands("A", -6, 0, 6, size=1.5)
    def flakes(part, i):
        for k in range(3):
            a = k * math.pi / 3
            for r in (-.9, 0, .9):
                part.cube("D" if r == 0 else "C", 0, r * math.sin(a), r * math.cos(a), .25, .55, .55)
    b.floaters(7, 11.5, 14, .01, flakes, tumble=True, spread=.8)
    b.relic([("spin", "y", .035, 2.5)], y=-1.8)
    for k in range(6):
        arm = b.part(f"arm{k}", "relic", turn=(0, 0, k * math.tau / 6))
        arm.box("C", -.3, -3.6, -.3, .6, 3.6, .6)
        for way in (-1, 1):
            b.part(f"arm{k}{way}", f"arm{k}", (0, -2, 0), turn=(0, 0, way * .9)).box("A", -.22, -1.4, -.22, .44, 1.4, .44)
    return b


def sword(part, blade, trim, grip, long, wide=1.0, thick=.5):
    """Points towards +Y, with the guard at the origin."""
    part.box(blade, -thick / 2, 0, -wide / 2, thick, long * .85, wide).box(blade, -thick / 2, long * .85, -wide / 4, thick, long * .15, wide / 2)
    part.box(trim, -thick, -.7, -wide * 1.5, thick * 2, .7, wide * 3).box(grip, -thick * .7, -.7 - long * .22, -wide * .25, thick * 1.4, long * .22, wide * .5)
    part.cube(trim, 0, -.7 - long * .25, 0, thick * 2, wide * .8, wide * .8)


def phantom_steel():
    """Riveted plate with a sword driven through it, guarded by its phantoms."""
    b = Book("phantom_steel", (52, 60, 78), {"A": ((186, 196, 212), .12), "B": ((92, 102, 122), .18), "C": ((150, 196, 255), .1), "D": ((226, 182, 88), .18)},
             paper=(228, 226, 220), ink=(64, 76, 104))
    b.art[(X + Y) % 6 < 1] *= .75
    b.relief(border(2.4), "B", .4, .95)
    b.relief(corners(9), "A", .4, 1.15)
    for x in (-9.5, 9.5):
        for y in (-14.5, -7, 0, 7, 14.5):
            b.relief(rect(x - 1, y - 1, x + 1, y + 1), "D", .9, 1.45)
    b.relief(ring(0, 1, 6, 7.4) & (abs(X) > 2), "D", .4, .95)
    b.relief(poly([(-7, -4), (7, -4), (6, 4), (0, 11), (-6, 4)]) & ~rect(-1.6, -30, 1.6, 30), "B", .4, 1.05)
    sword(b.on_covers("blade", 1.35, -4.2, 5.5, moves=[("bob", "y", .12, .05, 0, -1.4)]), "A", "D", "B", 15.5, 1.6, .7)
    b.on_covers("fuller", 1.75, -3.6, 5.5, moves=[("bob", "y", .12, .05, 0, -1.4)]).box("C", -.1, 0, -.25, .25, 11, .5)
    b.bands("A", -6, 6, size=2)
    b.bands("D", -3.6, 0, 3.6, size=.7)
    def phantom(part, i):
        sword(part, "C", "A", "B", 5, .8, .35)
    for i in range(5):
        orbit = b.part(f"orbit{i}", "halo", moves=[("orbit", "x", 11.6, 13.6, i * math.tau / 5, .017)])
        phantom(b.part(f"phantom{i}", f"orbit{i}", turn=(math.pi, 0, 0), moves=[("bob", "y", .7, .08, i * 1.3, 2.2)]), i)
    relic = b.relic([("spin", "y", .05, 5)], y=-4)
    sword(relic, "C", "D", "B", 6.5, 1.2, .5)
    return b


def shadow_eclipse():
    """The black sun, its crown of fire and the claws that close over it."""
    b = Book("shadow_eclipse", (30, 22, 42), {"A": ((84, 64, 116), .25), "B": ((12, 9, 20), .5), "C": ((178, 84, 255), .15), "D": ((236, 214, 255), .06)}, glow="CD",
             paper=(196, 180, 214), ink=(70, 34, 104))
    b.art *= (1.25 - np.hypot(X, Y) / 30)[..., None]
    angle, far = np.arctan2(Y, X), np.hypot(X, Y)
    for i in range(12):
        a = i * math.tau / 12
        b.paint(line(7 * math.cos(a), 7 * math.sin(a), 13 * math.cos(a), 16 * math.sin(a), .9, .3) & INSIDE, (128, 52, 200), .6)
    crown = (far < 7.6 + 1.5 * abs(np.sin(angle * 4)) ** 3) & (far > 5.8)
    b.relief(crown & (far > 6.9), "C", .4, .9)
    b.relief(crown & (far <= 6.9), "D", .4, 1.15)
    b.relief(disc(0, 0, 5.8), "B", .4, 1.5)
    b.relief(disc(0, 0, 4), "B", 1.5, 1.9)
    b.relief(border(1), "A", .4, .85)
    for y in (-12.5, 12.5):
        b.relief(disc(0, y, 1.8), "D", .4, 1.0)
        for way in (-1, 1):
            b.relief(disc(4.5 * way, y, 1.9) & ~disc(3.2 * way, y, 1.7), "D", .4, 1.0)
    for i, (y, z, turn) in enumerate(((-7.6, 10.6, 2.45), (7.6, 10.6, .7), (0, 11.2, 1.57), (-7.6, .8, -2.6), (7.6, .8, -.55))):
        claw = b.on_covers(f"claw{i}", .4, y, z, turn=(turn - math.pi, 0, 0), moves=[("wake", "z", .12, .25)])
        claw.box("A", -.7, -.8, -.9, 1.4, 2.6, 1.8).box("A", -.1, 1.6, -.65, 1.1, 1.9, 1.3).box("B", .4, 3.2, -.4, .9, 1.5, .8)
    b.bands("A", -6, 6, size=1.8)
    b.spine.box("C", -.7, -1.8, -6.4, 1.4, 3.6, 1).box("D", -.4, -.9, -6.55, .8, 1.8, 1)
    def moon(part, i):
        for k in range(7):
            a = -1.35 + k * .45
            part.cube("D" if i % 2 else "C", 0, -1.5 * math.cos(a), 1.5 * math.sin(a), .5, .75 - .1 * abs(k - 3), .75 - .1 * abs(k - 3))
    b.floaters(4, 12, 14.4, .014, moon)
    for i in range(6):
        wisp = b.part(f"wisp{i}", "halo", ((i % 2 * 2 - 1) * 2.6, 6, 9 * math.cos(i * 2.4)), moves=[("rise", "y", 13, 90 + i * 11, i * .19)])
        wisp.cube("B", 0, 0, 0, 1.3).cube("C", 0, 0, 0, .5, 1.7, .5)
    b.relic(y=-2).cube("B", 0, 0, 0, 3.2, 2.2, 2.2).cube("B", 0, 0, 0, 2.2, 3.2, 2.2).cube("B", 0, 0, 0, 2.2, 2.2, 3.2)
    rays = b.part("relic_rays", "relic", moves=[("spin", "z", .03, 2)])
    for i in range(12):
        a = i * math.tau / 12
        b.part(f"ray{i}", "relic_rays", turn=(0, 0, a)).box("CD"[i % 2], -.3, -2.6 - (i % 2 == 0) * .9, -.3, .6, .9 + (i % 2 == 0) * .9, .6)
    return b


def gear(part, mat, radius, teeth, thick, hub, spokes=None):
    """Turns around X."""
    count = max(8, round(radius * 4))
    for i in range(count):
        a = i * math.tau / count
        part.cube(mat, 0, (radius - .5) * math.cos(a), (radius - .5) * math.sin(a), thick, .95, .95)
    for i in range(teeth):
        a = i * math.tau / teeth
        part.cube(mat, 0, (radius + .35) * math.cos(a), (radius + .35) * math.sin(a), thick, .8, .8)
    part.box(spokes or mat, -thick / 3, -radius + .6, -.35, thick / 1.5, radius * 2 - 1.2, .7).box(spokes or mat, -thick / 3, -.35, -radius + .6, thick / 1.5, .7, radius * 2 - 1.2)
    part.cube(hub, 0, 0, 0, thick * 1.3, 1.2, 1.2)


def eternal_clock():
    """A working clock: dial, hands and the gears that stick out of its edges."""
    b = Book("eternal_clock", (92, 66, 40), {"A": ((212, 164, 72), .2), "B": ((134, 96, 46), .22), "C": ((255, 222, 130), .1), "D": ((246, 236, 208), .05)},
             paper=(242, 226, 186), ink=(126, 92, 44))
    b.relief(border(1.4), "A", .4, .9)
    b.relief(corners(7) & ~corners(4.6) | corners(3), "A", .4, 1.15)
    b.relief(disc(0, 0, 7.4), "D", .4, .85)
    b.relief(ring(0, 0, 7.4, 9.1), "A", .4, 1.35)
    for i in range(12):
        a = i * math.tau / 12
        b.relief(line(5.7 * math.cos(a), 5.7 * math.sin(a), (6.9 if i % 3 else 4.9) * math.cos(a) if i % 3 else 7 * math.cos(a), 6.9 * math.sin(a) if i % 3 else 7 * math.sin(a), .5 if i % 3 else .8), "B" if i % 3 else "C", .85, 1.05)
    b.on_covers("minute", 1.2, 0, 5.5, moves=[("spin", "x", .045, 6)]).box("B", -.1, -3.1, -.25, .25, 3.8, .5).box("C", -.05, -3.3, -.2, .25, 1, .4)
    b.on_covers("hour", 1.05, 0, 5.5, moves=[("spin", "x", .00375, .5)]).box("B", -.1, -2.1, -.35, .25, 2.6, .7)
    b.on_covers("axle", 1.4, 0, 5.5).cube("A", 0, 0, 0, .5, .9, .9)
    gear(b.on_covers("gear0", 0, -4, 11, moves=[("spin", "x", .03, 3)]), "A", 2.8, 9, .8, "B")
    gear(b.on_covers("gear1", 0, .9, 11.4, moves=[("spin", "x", -.042, -4.2)]), "B", 2, 7, .7, "A", "B")
    gear(b.on_covers("gear2", 0, 8, 3.6, moves=[("spin", "x", .035, 3.5)]), "B", 2.4, 8, .8, "A")
    gear(b.on_covers("gear3", 0, 5.4, 11, moves=[("spin", "x", .034, 3.4)]), "A", 2.4, 8, .8, "B")
    # A little bell crowns it.
    b.relief(rect(3, -17, 7, -15) | rect(3.5, -19, 6.5, -17) | rect(4.3, -21, 5.7, -19), "A", -.7, .7)
    b.bands("A", -6.2, -2, 2, 6.2, size=1)
    def small(part, i):
        gear(part, "AC"[i % 2], 1.5, 6, .45, "B")
    for i in range(4):
        orbit = b.part(f"orbit{i}", "halo", moves=[("orbit", "x", 12.6, 14.6, i * math.tau / 4 + .4, .008)])
        small(b.part(f"small{i}", f"orbit{i}", moves=[("spin", "x", .06 * (-1) ** i, 4), ("bob", "x", 1.2, .05, i, 0)]), i)
    glass = b.relic([("spin", "y", .03, 6)], y=-1.6)
    glass.cube("A", 0, -3, 0, 3, .6, 3).cube("A", 0, 3, 0, 3, .6, 3)
    for k, w in enumerate((2.2, 1.8, 1.1, .5, 1.1, 1.8, 2.2)):
        glass.cube("C" if k in (3, 5, 6) else "D", 0, -2.4 + k * .8, 0, w, .8, w)
    for x, z in ((-1.2, -1.2), (1.2, -1.2), (-1.2, 1.2), (1.2, 1.2)):
        glass.cube("B", x, 0, z, .4, 5.6, .4)
    return b


def sovereign_gravity():
    """Its cover came apart and orbits a black star; the crown stays over all of it."""
    b = Book("sovereign_gravity", (44, 24, 66), {"A": ((196, 156, 232), .16), "B": ((78, 50, 116), .22), "C": ((236, 130, 255), .12), "D": ((244, 198, 96), .16)},
             paper=(226, 210, 236), ink=(110, 56, 144))
    seeds = [(b.dice.uniform(-11, 11), b.dice.uniform(-16, 16)) for _ in range(17)]
    far = np.array([np.hypot(X - x, Y - y) for x, y in seeds])
    near, order = far.argmin(0), np.sort(far, 0)
    seam, hollow = order[1] - order[0] < 1.3, disc(0, 0, 6.4)
    b.paint((seam | hollow) & INSIDE, (190, 84, 236), .7)
    for i, (x, y) in enumerate(seeds):
        plate = (near == i) & ~seam & ~hollow & INSIDE
        if not plate.any():
            continue
        out = math.hypot(x, y) / 30
        piece = b.on_covers(f"plate{i}", .5, 0, 5.5, moves=[("bob", "x", .22 + out * .5, .06, i * 1.7, .8 + i % 3 * .5)])
        b.relief(plate, "B", .25, 1.0, piece)
        b.relief(plate & grow(~plate, 1), "A" if i % 3 else "D", 1.0, 1.2, piece)
    star = b.on_covers("star", 1.7, 0, 5.5, moves=[("pulse", "y", .04, .1, 0, .15)])
    star.cube("B", 0, 0, 0, 2.2, 3.2, 2.2).cube("B", 0, 0, 0, 2.2, 2.2, 3.2).cube("B", 0, 0, 0, 2.8, 2.4, 2.4)
    for name, turn, speed, mat, r in (("disc", (0, .0, 1.25), .07, "C", 3.2), ("disc2", (0, .5, .5), -.05, "D", 3.9)):
        b.on_covers(name, 1.7, 0, 5.5, turn=turn)
        spin = b.on_covers(name + "s", 0, 0, 0, moves=[("spin", "y", speed, 4)], parent=name)
        for k in range(14):
            if name == "disc2" and k % 7 > 4:
                continue
            a = k * math.tau / 14
            spin.cube(mat, r * math.cos(a), 0, r * math.sin(a), .85, .3, .85)
    b.bands("D", -6, 6, size=1.4)
    b.bands("C", -2, 2, size=.5)
    crown = b.part("crown", "halo", (0, -11, 0), moves=[("bob", "y", .5, .06, 0, -1.2), ("spin", "y", .02, 2)])
    for k in range(8):
        a = k * math.tau / 8
        x, z = 2.7 * math.cos(a), 2.7 * math.sin(a)
        crown.cube("D", x, 0, z, 1.9, 1.2, 1.9).box("D", x - .4, -2.2 if k % 2 else -1.5, z - .4, .8, 1.8, .8)
        if k % 2:
            crown.cube("C", x, -2.5, z, .9)
    def debris(part, i):
        part.cube("B", 0, 0, 0, 1.5, 1, 1.8).cube("AD"[i % 2], .3, -.5, 0, 1, .3, 1.2)
    b.floaters(6, 11.8, 14, .02, debris, tumble=True, spread=.7)
    b.relic(y=-2).cube("B", 0, 0, 0, 3, 2, 2).cube("B", 0, 0, 0, 2, 3, 2).cube("B", 0, 0, 0, 2, 2, 3)
    b.part("relic_tilt", "relic", turn=(.35, 0, .3))
    disc3 = b.part("relic_disc", "relic_tilt", moves=[("spin", "y", .1, 5)])
    for k in range(16):
        a = k * math.tau / 16
        r = 2.9 + .7 * (k % 2)
        disc3.cube("CA"[k % 4 == 3], r * math.cos(a), 0, r * math.sin(a), .9, .3, .9)
    return b


ALL = (ash_flame, cutting_gale, primordial_stone, abyssal_tides, crimson_lightning, thornwood,
       eternal_winter, phantom_steel, shadow_eclipse, stellar_void, eternal_clock, sovereign_gravity)


if __name__ == "__main__":
    TEXTURES.mkdir(parents=True, exist_ok=True)
    windows()
    for make in ALL:
        book = make()
        book.save()
        item = ASSETS / f"textures/item/grimoire_{book.name}.png"
        if item.exists():
            book.icon().save(item, optimize=True)
        print(f"{book.name}: {len(book.parts)} parts, {sum(len(p.data.get('boxes', ())) for p in book.parts)} boxes")
