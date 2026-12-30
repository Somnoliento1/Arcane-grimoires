"""Pixel art of the techniques of Mareas Abisales that are made of blocks, written to textures/block/tide_*.png.

    python scripts/tide_blocks.py [folder]

They go into the block atlas of the game, next to its own water, so every side is a multiple of 16: anything smaller would
take away mipmaps from all the blocks of the game. The ones with four frames have them one under the other.

foam       four frames of dense foam, for the crest of the waves
spray      the same foam with holes, over water
film       four frames of the skin of a bubble: almost nothing but its corners and a few glints
light      what shines in the sea
particles  4x2 cells of 16 px: bubble, two splashes, three frames of a bubble that bursts, spark, small bubble
seal       the circle of the grimoire, 32 px, and vast_seal, 64 px
"""
import math
import pathlib
import sys

import numpy as np
from PIL import Image

OUT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else
                   pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires/textures/block")
RNG = np.random.default_rng(11)


def save(name, pixels):
    Image.fromarray(np.asarray(pixels, np.uint8), "RGBA").save(OUT / f"tide_{name}.png", optimize=True)


def waves(size, seed, frame, count=6):
    """Tiling noise that closes after four frames."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:size, 0:size] / size * 2 * np.pi
    total = np.zeros((size, size))
    for _ in range(count):
        a, b = rng.integers(-3, 4), rng.integers(-3, 4)
        total += np.sin(a * x + b * y + rng.random() * 7 + frame / 4 * 2 * np.pi * rng.choice((-1, 1)))
    return total / count ** .5


def foam(holes):
    frames = []
    for frame in range(4):
        field = waves(16, 5, frame) + (np.random.default_rng(9).random((16, 16)) - .5) * .9
        out = np.zeros((16, 16, 4))
        out[...] = (214, 238, 250, 255)
        out[field > .1] = (244, 252, 255, 255)
        out[field < -.75] = (168, 212, 240, 255)
        if holes:
            out[field < .25] = 0
            out[(field >= .25) & (field < .45)] = (176, 218, 244, 200)
        frames.append(out)
    return np.concatenate(frames)


def film():
    frames = []
    for frame in range(4):
        field = waves(16, 21, frame, 5)
        out = np.zeros((16, 16, 4))
        out[...] = (150, 206, 255, 58)
        out[field > .7] = (190, 228, 255, 104)
        out[field > 1.25] = (240, 252, 255, 190)
        frames.append(out)
    return np.concatenate(frames)


def light():
    out = np.zeros((16, 16, 4))
    out[...] = (196, 236, 226, 255)
    grain = RNG.random((16, 16))
    out[grain > .55] = (226, 255, 248, 255)
    out[grain > .85] = (255, 255, 255, 255)
    return out


PARTICLES = {
    (0, 0): ["..####..", ".#....#.", "#.WW...#", "#.W....#", "#......#", "#....w.#", ".#....#.", "..####.."],
    (1, 0): ["........", "...#....", "...#....", "..###...", "..#W#...", "..###...", "........", "........"],
    (2, 0): ["........", "........", ".#...#..", ".....##.", "..#.....", ".###..#.", "..#.....", "........"],
    (3, 0): [".##..##.", "#......#", "#......#", "........", "........", "#......#", "#......#", ".##..##."],
    (0, 1): ["#..##..#", "........", ".#....#.", "#......#", "#......#", ".#....#.", "........", "#..##..#"],
    (1, 1): ["#......#", "........", "...#....", "........", "........", "....#...", "........", "#......#"],
    (2, 1): ["........", "...W....", "...W....", ".WWWWW..", "...W....", "...W....", "........", "........"],
    (3, 1): ["........", "........", "..##....", ".#W.#...", ".#..#...", "..##....", "........", "........"],
}


def particles():
    colors = {"#": (206, 234, 255, 255), "W": (255, 255, 255, 255), "w": (255, 255, 255, 170), ".": (0, 0, 0, 0)}
    out = np.zeros((32, 64, 4))
    for (column, row), rows in PARTICLES.items():
        for y, line in enumerate(rows):
            for x, sign in enumerate(line):
                # Two pixels of the sheet for each one of the picture: from far away it loses its edges later.
                out[row * 16 + y * 2:row * 16 + y * 2 + 2, column * 16 + x * 2:column * 16 + x * 2 + 2] = colors[sign]
    return out


def seal(size, rings, marks, signs):
    """Circles, a star between them and signs of the enchanting table, all of them one pixel wide."""
    out = np.zeros((size, size, 4))
    c = (size - 1) / 2
    white = (255, 255, 255, 235)

    def dot(x, y):
        x, y = int(round(x)), int(round(y))
        if 0 <= x < size and 0 <= y < size:
            out[y, x] = white

    def line(a, b):
        steps = int(max(abs(a[0] - b[0]), abs(a[1] - b[1]))) + 1
        for i in range(steps + 1):
            dot(a[0] + (b[0] - a[0]) * i / steps, a[1] + (b[1] - a[1]) * i / steps)

    for r in rings:
        for i in range(size * 8):
            a = i / (size * 8) * 2 * math.pi
            dot(c + math.cos(a) * r, c + math.sin(a) * r)
    for points, step, r in marks:
        ends = [(c + math.cos(i / points * 2 * math.pi - math.pi / 2) * r, c + math.sin(i / points * 2 * math.pi - math.pi / 2) * r) for i in range(points)]
        for i in range(points):
            line(ends[i], ends[(i + step) % points])
    glyphs = ["#.#\n.#.\n#..", "##.\n..#\n##.", ".#.\n###\n.#.", "#..\n###\n..#", "#.#\n#.#\n.#.", "###\n.#.\n#.#"]
    for count, r in signs:
        for i in range(count):
            a = (i + .5) / count * 2 * math.pi
            x0, y0 = round(c + math.cos(a) * r) - 1, round(c + math.sin(a) * r) - 1
            for y, row in enumerate(glyphs[i % len(glyphs)].split("\n")):
                for x, sign in enumerate(row):
                    if sign == "#":
                        dot(x0 + x, y0 + y)
    return out


if __name__ == "__main__":
    save("foam", foam(False))
    save("spray", foam(True))
    save("film", film())
    save("light", light())
    save("particles", particles())
    save("seal", seal(32, (15.4, 10.6, 4.6), ((4, 1, 10.4),), ((8, 13),)))
    save("vast_seal", seal(64, (31.4, 25, 14, 6), ((6, 2, 25), (4, 1, 14)), ((16, 28.2), (6, 10))))
