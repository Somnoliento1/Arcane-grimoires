"""Paints the grimoire, the glow of its gems and the icons of the six grimoires that can be held.

The book is the same for the twelve: what changes is the gem that is awake, whose colors live in GemRing.java.
Run it from anywhere: python scripts/grimoire_assets.py (needs Pillow).
"""
import math
import random
import re
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
TEXTURES = ROOT / "src/main/resources/assets/arcane_grimoires/textures"
RING = ROOT / "src/main/java/com/arcanegrimoires/client/vfx/GemRing.java"
BOOKS = ("ash_flame", "cutting_gale", "primordial_stone", "abyssal_tides", "crimson_lightning", "thornwood",
         "eternal_winter", "phantom_steel", "shadow_eclipse", "stellar_void", "eternal_clock", "sovereign_gravity")
LEATHER = ((72, 42, 142), (92, 56, 172), (58, 33, 118), (110, 70, 194), (50, 28, 102))
GOLD = ((246, 186, 74), (228, 160, 52), (255, 206, 104), (206, 134, 38), (238, 174, 62))
PAPER = (247, 236, 220)
SCALE = 2  # texels in a pixel of the model
rng = random.Random(12)


def shade(color, by):
    return tuple(max(0, min(255, round(c * by))) for c in color)


def fill(sheet, x, y, w, h, color):
    """x, y, w and h in pixels of the model; color(u, v) in texels."""
    for v in range(round(h * SCALE)):
        for u in range(round(w * SCALE)):
            sheet.putpixel((round(x * SCALE) + u, round(y * SCALE) + v), tuple(color(u, v)) + (255,))


def leather(u, v):
    return shade(rng.choices(LEATHER, (5, 3, 4, 1, 2))[0], .97 + rng.random() * .06)


def cover(u, v):
    edge = u in (0, 21) or v in (0, 31)
    return shade(leather(u, v), .72 if edge else 1)


def edges(u, v):
    return shade(PAPER, (1.0, .93, .82, .95)[u % 4] - rng.random() * .03)


def page(u, v):
    color = shade(PAPER, .97 + rng.random() * .04)
    if u in (0, 19):
        return shade(color, .84)
    if 5 <= v <= 22 and v % 3 == 2 and 3 <= u <= 16 and not (v > 20 and u > 9) and (u * 7 + v * 5) % 11:
        return (150, 120, 128)
    # The mark of the star at the foot of the page.
    if abs(u - 9.5) + abs(v - 25) < 2:
        return (206, 134, 38)
    return color


def grimoire():
    sheet = Image.new("RGBA", (128 * SCALE, 128 * SCALE))
    fill(sheet, 0, 0, 24, 27, leather)
    fill(sheet, 0, 11, 11, 16, cover)
    fill(sheet, 12, 11, 11, 16, cover)
    fill(sheet, 24, 0, 14, 18, lambda u, v: shade(leather(u, v), .9))
    for x in (0, 22):
        fill(sheet, x, 28, 22, 24, lambda u, v: edges(v, u))
        fill(sheet, x, 38, 10, 14, page)
        fill(sheet, x + 11, 38, 10, 14, page)
        fill(sheet, x + 10, 38, 1, 14, edges)
        fill(sheet, x + 21, 38, 1, 14, edges)
    fill(sheet, 48, 0, 50, 26, lambda u, v: shade(rng.choices(GOLD, (5, 4, 2, 2, 4))[0], .98 + rng.random() * .04))
    fill(sheet, 100, 0, 12, 12, lambda u, v: (255, 255, 255) if rng.random() < .7 else (240, 236, 226))
    fill(sheet, 100, 12, 28, 20, lambda u, v: (255, 255, 255))
    folder = TEXTURES / "entity/grimoire"
    folder.mkdir(parents=True, exist_ok=True)
    sheet.save(folder / "grimoire.png", optimize=True)

    halo = Image.new("RGBA", (64, 64))
    for y in range(64):
        for x in range(64):
            far = math.hypot(x - 31.5, y - 31.5) / 31.5
            light = round(255 * max(0, 1 - far) ** 2.1)  # it is added to the picture: black is nothing
            halo.putpixel((x, y), (light, light, light, 255))
    halo.save(folder / "halo.png", optimize=True)


def gems():
    colors = re.findall(r"^\s+0x([0-9A-F]{6}),? *// ", RING.read_text(encoding="utf-8"), re.M)
    assert len(colors) == 12, "GemRing changed its layout"
    return {name: tuple(bytes.fromhex(color)) for name, color in zip(BOOKS, colors)}


ICON = (
    "................",
    "...oooooooooo...",
    "..oDGGvvvvGGgo..",
    "..oDGvvvvvvGgpo.",
    "..oDvvvggvvvvpo.",
    "..oYvvgvvgvvvpo.",
    "..oDvgvLlvgvvpo.",
    "..oDgvLWWLvgvpo.",
    "..oYgvLWWLvgvpo.",
    "..oDvgvlLvgvvpo.",
    "..oDvvgvvgvvvpo.",
    "..oYvvvggvvvvpo.",
    "..oDGvvvvvvGgpo.",
    "..oDGGvvvvGGgpo.",
    "...oooooooooooo.",
    "................",
)


def icon(gem):
    ink = {"o": (30, 16, 60), "D": (58, 33, 118), "v": (84, 50, 160), "G": (246, 186, 74), "g": (222, 152, 48),
           "Y": (246, 186, 74), "p": (240, 226, 206), "W": (255, 255, 255), "L": gem, "l": shade(gem, .8)}
    image = Image.new("RGBA", (16, 16))
    for y, row in enumerate(ICON):
        for x, key in enumerate(row):
            if key != ".":
                image.putpixel((x, y), ink[key] + (255,))
    return image


if __name__ == "__main__":
    grimoire()
    for name, color in gems().items():
        path = TEXTURES / f"item/grimoire_{name}.png"
        if path.exists():
            icon(color).save(path, optimize=True)
