"""Pixel-art textures of Mareas Abisales, written to textures/effect/abyss_*.png.

    python scripts/abyss_assets.py [folder]

current   tiling body of the water: slow bands, multiplied by the colour of each technique
scales    tiling hide of the leviathan
caustics  tiling net of light, drawn additively
lace      foam that is dense at the bottom and breaks up towards the top; tiles sideways
patches   tiling flecks of foam for open surfaces
sprites   4x2 atlas of 32 px cells: bubble, drop, star of light, burst, jellyfish (2 frames), vapour, ring
mist      a bank of mist, fading out before its edges
seal      the circle of the grimoire
"""
import math
import pathlib
import sys

import numpy as np
from PIL import Image, ImageDraw

OUT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else
                   pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires/textures/effect")
RNG = np.random.default_rng(80)


def save(name, rgba):
    Image.fromarray(np.clip(rgba * 255 + .5, 0, 255).astype(np.uint8), "RGBA").save(OUT / f"abyss_{name}.png", optimize=True)


def cells(size, count, squash=1.0):
    """Distance to the two nearest points of a tiling cloud."""
    points = RNG.random((count, 2)) * size
    y, x = np.mgrid[0:size, 0:size] + .5
    near = []
    for px, py in points:
        dx = np.abs(x - px)
        dy = np.abs(y - py)
        near.append(np.hypot(np.minimum(dx, size - dx), np.minimum(dy, size - dy) * squash))
    near = np.sort(np.array(near), axis=0)
    return near[0], near[1]


def smooth_noise(size, waves, seed):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:size, 0:size] / size * 2 * np.pi
    total = np.zeros((size, size))
    for _ in range(waves):
        total += np.sin(rng.integers(-3, 4) * x + rng.integers(1, 5) * y + rng.random() * 7) / waves ** .5
    return total


def steps(value, count):
    return np.round(np.clip(value, 0, 1) * count) / count


def current():
    size = 64
    a = smooth_noise(size, 7, 3) * .5 + smooth_noise(size, 9, 5) * .35
    first, second = cells(size, 26, .55)
    veins = np.clip(1 - (second - first) / 3.2, 0, 1)
    tone = steps(.62 + a * .17 + veins * .24, 7)
    out = np.ones((size, size, 4))
    out[..., 0] = .50 + .5 * tone
    out[..., 1] = .62 + .38 * tone
    out[..., 2] = .72 + .28 * tone
    out[..., 3] = .80 + .20 * tone
    save("current", out)


def caustics():
    """Threads of light that thin out and break, never a closed net."""
    size = 64
    first, second = cells(size, 30, .7)
    warp = smooth_noise(size, 6, 11)
    fade = np.clip(.42 + smooth_noise(size, 8, 17) * .48, 0, 1)
    line = np.clip(1 - (second - first + warp * .35) / 1.9, 0, 1) ** 1.2 * fade
    out = np.ones((size, size, 4))
    out[..., 3] = steps(line, 5)
    save("caustics", out)


def scales():
    """Overlapping scales: dark where one goes under the next, with a pale lip."""
    size, wide, tall = 64, 8, 8
    y, x = np.mgrid[0:size, 0:size] + .5
    tone = np.zeros((size, size))
    grain = RNG.random((16, 16))
    for shift in (0, 1):
        for row in range(-1, size // tall + 1):
            if row % 2 != shift:
                continue
            top = row * tall
            cx = (np.floor((x - shift * wide / 2) / wide) + .5) * wide + shift * wide / 2
            u, v = (x - cx) / (wide / 2), ((y - top) % size) / (tall * 1.55)
            inside = (v < 1) & (np.abs(u) < np.sqrt(np.clip(1.05 - v ** 3, 0, 1)))
            edge = np.maximum(np.abs(u) ** 2.4, v ** 2.2)
            shade = .30 + .42 * v + .22 * np.clip((edge - .55) * 3, 0, 1) + .18 * grain[row % 16, (cx // wide).astype(int) % 16]
            tone = np.where(inside & (v < .66), shade, np.where(inside, np.maximum(tone, shade), tone))
    tone = steps(np.clip(tone * 1.25 - .22, .08, 1), 7)
    out = np.ones((size, size, 4))
    out[..., 0] = .34 + .66 * tone
    out[..., 1] = .40 + .60 * tone
    out[..., 2] = .50 + .50 * tone
    save("scales", out)


def lace():
    width, height = 64, 32
    first, second = cells(64, 60)
    holes = np.concatenate([first, first])[:height * 2:2] / 4.6
    noise = RNG.random((height, width)) * .16
    up = 1 - (np.arange(height)[:, None] + .5) / height          # 1 on the top row
    solid = (1.25 - 1.55 * up ** .8) + noise - np.clip(1 - holes, 0, 1) * (.35 + .5 * up)
    alpha = np.where(solid > .52, 1.0, np.where(solid > .36, .62, 0.0))
    out = np.ones((height, width, 4))
    shade = np.where(alpha == 1, 1.0, .86)
    out[..., 0] = shade * (.90 + .10 * (1 - up))
    out[..., 1] = shade * (.97 + .03 * (1 - up))
    out[..., 3] = alpha
    save("lace", out)


def patches():
    size = 64
    first, second = cells(size, 34)
    field = smooth_noise(size, 8, 21)
    net = np.clip(1 - (second - first) / 2.0, 0, 1)
    alpha = np.where((net > .5) & (field > .15), 1.0, np.where((net > .25) & (field > .35), .55, 0.0))
    out = np.ones((size, size, 4))
    out[..., 0] = .92
    out[..., 3] = alpha
    save("patches", out)


def mist():
    """Heaps of round puffs lit from above. The bank thins out by itself: the edge of a puff must never cut it."""
    size = 96
    y, x = np.mgrid[0:size, 0:size] + .5
    rng = np.random.default_rng(31)
    bank = np.zeros((size, size))
    height = np.full((size, size), -9.0)
    top = np.full((size, size), .5)
    for _ in range(150):
        a, d = rng.random() * 6.283, rng.random() ** .6
        cx, cy, r = size / 2 + math.cos(a) * d * 34, size / 2 + math.sin(a) * d * 27, 5 + 8 * rng.random()
        far = (x - cx) ** 2 + (y - cy) ** 2
        bank += np.exp(-far / (r * r * .9))
        z = np.where(far < r * r, np.sqrt(np.maximum(r * r - far, 0)) + rng.random() * 10, -9)
        light = .5 - .5 * (y - cy) / r
        top = np.where(z > height, light, top)
        height = np.maximum(height, z)
    fall = np.clip(1.02 - np.hypot((x - size / 2) / (size * .48), (y - size / 2) / (size * .45)), 0, 1)
    body = np.clip(bank / 3.2, 0, 1)
    grain = (rng.random((size, size)) - .5) * .05
    out = np.ones((size, size, 4))
    tone = steps(top * .7 + .3 * (1 - y / size), 6)
    out[..., 0] = .74 + .26 * tone
    out[..., 1] = .87 + .13 * tone
    out[..., 2] = .92 + .08 * tone
    out[..., 3] = steps(np.clip((fall * 1.5) ** 1.2 * body ** .7 + grain * (fall > .05), 0, 1), 18)
    save("mist", out)


def sprites():
    cell = 32
    atlas = np.zeros((cell * 2, cell * 4, 4))

    def put(col, row, rgba):
        atlas[row * cell:(row + 1) * cell, col * cell:(col + 1) * cell] = rgba

    def disc(px):
        """Coordinates of a drawing made of px big pixels."""
        y, x = np.mgrid[0:px, 0:px] + .5
        return (x - px / 2) / (px / 2), (y - px / 2) / (px / 2)

    def big(small):
        return np.kron(small, np.ones((cell // small.shape[0], cell // small.shape[0], 1)))

    x, y = disc(16)
    r = np.hypot(x, y)
    bubble = np.ones((16, 16, 4))
    rim = (r < .98) & (r > .80)
    bubble[..., 0] = np.where(rim, .72, .45)
    bubble[..., 1] = np.where(rim, .97, .85)
    bubble[..., 3] = np.where(rim, .85, np.where(r <= .8, .16, 0))
    shine = (np.hypot(x + .38, y + .40) < .24)
    bubble[shine] = (1, 1, 1, .95)
    low = (r < .8) & (r > .58) & (x > .1) & (y > .1)
    bubble[low, 3] = .42
    put(0, 0, big(bubble))

    x, y = disc(8)
    r = np.hypot(x, y)
    drop = np.ones((8, 8, 4))
    drop[..., 0] = np.where(y < -.2, .92, .45)
    drop[..., 1] = np.where(y < -.2, 1, .86)
    drop[..., 3] = np.where(r < .8, 1, 0)
    put(1, 0, big(drop))

    x, y = disc(32)
    r = np.hypot(x, y)
    star = np.ones((32, 32, 4))
    star[..., 3] = steps(np.clip(1 - r, 0, 1) ** 2 * 1.15, 24)
    put(2, 0, big(star))

    x, y = disc(32)
    r, a = np.hypot(x, y), np.arctan2(y, x)
    spikes = .55 + .22 * np.cos(a * 7) + .14 * np.cos(a * 11 + 1)
    burst = np.ones((32, 32, 4))
    burst[..., 3] = np.where((r < spikes + .16) & (r > spikes - .22), np.where(RNG.random((32, 32)) < .85, 1, 0), 0)
    put(3, 0, burst)

    for frame in range(2):
        im = Image.new("RGBA", (32, 32))
        d = ImageDraw.Draw(im)
        wide, top = (9, 5) if frame == 0 else (7, 3)
        bell = 13
        d.pieslice((16 - wide, top, 15 + wide, top + 2 * (bell - top)), 180, 360, fill=(120, 235, 245, 120), outline=(214, 255, 255, 225))
        d.line((16 - wide, bell, 15 + wide, bell), fill=(214, 255, 255, 235))
        d.ellipse((13, bell - 6, 18, bell - 2), fill=(190, 150, 255, 210))
        for i, start in enumerate(range(16 - wide + 1, 15 + wide, 3)):
            for k in range(8 + (i * 5) % 9):
                sway = round(1.4 * math.sin(k * .55 + i * 1.3 + frame * 1.6))
                d.point((start + sway, bell + 1 + k), fill=(150, 245, 250, max(40, 215 - k * 13)))
                if i % 2 == 0 and k < 9:
                    d.point((start + sway + 1, bell + 1 + k), fill=(180, 170, 255, max(30, 150 - k * 14)))
        put(frame, 1, np.asarray(im) / 255)

    x, y = disc(32)
    lump = np.zeros((32, 32))
    for px, py, pr in ((0, .12, .62), (-.42, .22, .46), (.44, .2, .44), (-.18, -.3, .46), (.26, -.24, .42)):
        lump = lump + np.clip(1 - np.hypot(x - px, y - py) / pr, 0, 1) ** 1.3 * .75
    vapour = np.ones((32, 32, 4))
    vapour[..., 3] = steps(np.clip(lump, 0, .92), 8)
    put(2, 1, vapour)

    r = np.hypot(x, y)
    ring = np.ones((32, 32, 4))
    ring[..., 3] = np.where(np.abs(r - .84) < .07, 1, np.where((r < .77) & (r > .6), .35, 0))
    put(3, 1, ring)
    save("sprites", atlas)


def vast_seal():
    """The same circle for the ones as big as a house: there is room for runes, scales and a serpent around the trident."""
    size, scale = 512, 3
    im = Image.new("L", (size * scale, size * scale))
    d = ImageDraw.Draw(im)
    c, turn = size * scale / 2, 2 * math.pi

    def at(radius, angle):
        return c + math.cos(angle) * radius * c, c + math.sin(angle) * radius * c

    def circle(radius, width, tone=255):
        d.ellipse((c - radius * c, c - radius * c, c + radius * c, c + radius * c), outline=tone, width=round(width * scale))

    def path(points, width, tone=255):
        d.line(list(points), fill=tone, width=round(width * scale), joint="curve")

    def dot(point, radius, tone=255):
        d.ellipse((point[0] - radius * scale, point[1] - radius * scale, point[0] + radius * scale, point[1] + radius * scale), fill=tone)

    circle(.990, 5)
    circle(.955, 2.4, 170)
    circle(.868, 3.4, 220)
    # Runes between two rings: strokes that join the points of a small grid.
    pick = np.random.default_rng(12)
    for i in range(40):
        a = i * turn / 40
        if i % 5 == 0:
            dot(at(.911, a), 6.5, 235)
            continue
        spots = [(x, y) for x in (-1, 0, 1) for y in (-1, 0, 1)]
        pick.shuffle(spots)
        path([at(.911 + y * .024, a + x * .040) for x, y in spots[:4]], 2.8, 225)
    # Crests that run around, one row over the other.
    for row, (count, base, high) in enumerate(((36, .765, .075), (28, .690, .065))):
        for i in range(count):
            a = (i + row * .5) * turn / count
            path([at(base + high * math.sin(math.pi * t) ** 1.3, a + 1.12 * t * turn / count) for t in np.linspace(0, 1, 14)], 3.2, 255 - 60 * row)
            dot(at(base + high * .72, a + .86 * turn / count), 2.8, 190)
    circle(.665, 3.6, 235)
    # The arms of the whirlpool, with the foam that they leave behind.
    for i in range(8):
        a = i * turn / 8
        arm = lambda t, off=0: at(.65 - .30 * t, a + off + 1.35 * t ** 1.2)
        path([arm(t) for t in np.linspace(0, 1, 40)], 4.6 if i % 2 == 0 else 3, 255 if i % 2 == 0 else 200)
        path([arm(t, .085 * (1 - t)) for t in np.linspace(.05, .8, 30)], 2.2, 150)
        for k in range(9):
            t = .06 + k * .095
            path([arm(t, .10 * (1 - t)), arm(t + .02, .19 * (1 - t))], 2.4, 170)
    # A serpent that bites its tail, with its scales.
    path([at(.318 + .010 * math.sin(6 * b), b) for b in np.linspace(-1.30, turn - 1.72, 160)], 12, 150)
    for b in np.linspace(-1.22, turn - 1.80, 74):
        path([at(.300, b), at(.318, b + .035), at(.336, b)], 1.8, 255)
    head = -1.52
    d.polygon([at(.318, head - .16), at(.352, head + .10), at(.318, head + .22), at(.284, head + .10)], fill=255)
    dot(at(.326, head + .05), 2.4, 40)
    # Trident.
    path([at(.250, math.pi / 2), at(.235, -math.pi / 2)], 5.5)
    for side in (-1, 1):
        path([(c + side * x * c, c - y * c) for x, y in ((0, -.02), (.05, -.01), (.10, .04), (.115, .10), (.105, .185))], 5)
        path([(c + side * x * c, c - y * c) for x, y in ((.105, .185), (.078, .145))], 3.4)
        path([(c, c - .235 * c), (c + side * .034 * c, c - .185 * c)], 3.6)
    for y in (.09, .115):
        path([(c - .05 * c, c + y * c), (c + .05 * c, c + y * c)], 3)
    dot((c, c + .165 * c), 5)
    small = np.asarray(im.resize((size, size), Image.BOX)) / 255
    out = np.ones((size, size, 4))
    out[..., 3] = steps(small * 1.2, 5)
    save("vast_seal", out)


def seal():
    """A whirlpool of eight waves around a trident, inside a ring of bubbles and runes."""
    size = 128
    scale = 6
    im = Image.new("L", (size * scale, size * scale))
    d = ImageDraw.Draw(im)
    c = size * scale / 2

    def at(radius, angle):
        return c + math.cos(angle) * radius * c, c + math.sin(angle) * radius * c

    def circle(radius, width, tone=255):
        d.ellipse((c - radius * c, c - radius * c, c + radius * c, c + radius * c), outline=tone, width=round(width * scale))

    def path(points, width, tone=255):
        d.line([p for p in points], fill=tone, width=round(width * scale), joint="curve")

    circle(.985, 1.6)
    circle(.90, 1, 170)
    circle(.70, 1.2, 230)
    turn = 2 * math.pi
    # Crests that run around the outer band, like a sea seen from above.
    for i in range(16):
        a = i * turn / 16
        path([at(.755 + .11 * math.sin(math.pi * t) ** 1.4, a + (t * 1.1) * turn / 16) for t in np.linspace(0, 1, 16)], 1.4)
        tip = at(.835, a + .92 * turn / 16)
        d.ellipse((tip[0] - 1.6 * scale, tip[1] - 1.6 * scale, tip[0] + 1.6 * scale, tip[1] + 1.6 * scale), fill=200)
    # The arms of the whirlpool.
    for i in range(8):
        a = i * turn / 8
        path([at(.67 - .37 * t, a + 1.25 * t ** 1.2) for t in np.linspace(0, 1, 24)], 2.0 if i % 2 == 0 else 1.2, 255 if i % 2 == 0 else 180)
    circle(.27, 1.4)
    # Trident.
    path([at(.24, math.pi / 2), at(.21, -math.pi / 2)], 2)
    for side in (-1, 1):
        path([(c + side * x * c, c - y * c) for x, y in ((0, .0), (.07, .02), (.11, .07), (.11, .17))], 1.8)
    path([(c - .05 * c, c + .10 * c), (c + .05 * c, c + .10 * c)], 1.6)
    small = np.asarray(im.resize((size, size), Image.BOX)) / 255
    out = np.ones((size, size, 4))
    out[..., 3] = steps(small * 1.25, 5)
    save("seal", out)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for draw in (current, caustics, scales, lace, patches, mist, sprites, seal, vast_seal):
        draw()
