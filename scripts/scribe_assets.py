"""Builds the corrupted scribe, the boss that wields the twelve grimoires: her model and one texture for each phase.

Her skin is scripts/scribe_skin.png. The corruption grows from her hands, her heart and half of her face; how much of the
skin it has taken is what changes from one phase to the next. Her clips come from blender/scribe.py. Usage:
  python scripts/scribe_assets.py
"""
import json
import pathlib

import numpy as np
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
ASSETS = HERE.parent / "src/main/resources/assets/arcane_grimoires"
NAME = "corrupted_scribe"
# How much of her is taken in each phase that exists.
TAKEN = {1: .2, 2: .4, 3: .62, 4: .86}
INK, GLOW = np.array((.13, .07, .20)), np.array((.60, .22, 1))
# part: u, v, width, height, depth, middle x, floor of the part; and where the outer layer of the skin is
PARTS = {"head": (0, 0, 8, 8, 8, 0, 24), "torso": (16, 16, 8, 12, 4, 0, 12), "right-arm2": (40, 16, 4, 12, 4, -6, 12), "left-arm": (32, 48, 4, 12, 4, 6, 12),
         "right-leg": (0, 16, 4, 12, 4, -2, 0), "left-leg": (16, 48, 4, 12, 4, 2, 0)}
OUTER = {"head": (32, 0), "torso": (16, 32), "right-arm2": (40, 32), "left-arm": (48, 48), "right-leg": (0, 32), "left-leg": (0, 48)}
LOWER = {"right-arm2": "right-forearm", "left-arm": "left-forearm", "right-leg": "right-kneel", "left-leg": "left-kneel"}
PIVOTS = {"root": (None, 0, 0, 0), "torso": ("root", 0, 12, 0), "head": ("torso", 0, 24, 0), "right-arm2": ("torso", -5, 22, 0), "right-forearm": ("right-arm2", -6, 18, 0),
          "left-arm": ("torso", 5, 22, 0), "left-forearm": ("left-arm", 6, 18, 0), "right-leg": ("root", -2, 12, 0), "right-kneel": ("right-leg", -2, 6, 0),
          "left-leg": ("root", 2, 12, 0), "left-kneel": ("left-leg", 2, 6, 0)}
# Cloth that hangs: name, holder, first pivot, links, length, width, left corner of its strip in the texture.
STRIPS = [("bufanda_a", "torso", (1.6, 23, 2.7), 6, 3.2, 2.4, 64), ("bufanda_b", "torso", (-1.2, 23, 2.7), 5, 2.7, 2, 68),
          ("faldon_d", "root", (-2.15, 12.6, 2.6), 3, 3.4, 4, 72), ("faldon_i", "root", (2.15, 12.6, 2.6), 3, 3.4, 4, 80)]


def box(u, v, w, h, d, cx, floor, top=0, bottom=None, grow=0):
    """A box of a skin between two of its rows, counted from above."""
    bottom = h if bottom is None else bottom
    tall, row = bottom - top, v + d + top
    face = lambda x, y, a, b: {"uv": [x, y], "uv_size": [a, b]}
    return {"origin": [cx - w / 2, floor + h - bottom, -d / 2], "size": [w, tall, d], "inflate": grow, "uv": {
        "north": face(u + d, row, w, tall), "east": face(u, row, d, tall), "west": face(u + d + w, row, d, tall), "south": face(u + 2 * d + w, row, w, tall),
        "up": face(u + d, v, w, d) if top == 0 else face(u + d, row, w, 1), "down": face(u + d + w, v, w, d) if bottom == h else face(u + d, v + d + bottom - 1, w, 1)}}


def model():
    bones = {name: {"name": name, **({"parent": parent} if parent else {}), "pivot": pivot, "cubes": []} for name, (parent, *pivot) in PIVOTS.items()}
    for part, shape in PARTS.items():
        for outer in (False, True):
            look = (*OUTER[part], *shape[2:]) if outer else shape
            grow = .5 if outer and part == "head" else .3 if outer else 0
            if part in LOWER:                            # Both halves overlap at the joint, so that it never opens.
                bones[part]["cubes"].append(box(*look, top=0, bottom=7, grow=grow + .03))
                bones[LOWER[part]]["cubes"].append(box(*look, top=5, bottom=12, grow=grow))
            else:
                bones[part]["cubes"].append(box(*look, grow=grow))
    for name, holder, (x, y, z), links, tall, wide, column in STRIPS:
        for i in range(links):
            top = y - tall * i
            uv = {side: {"uv": [column, i * 4], "uv_size": [round(wide), 4]} for side in ("north", "south")}
            uv |= {side: {"uv": [column, i * 4], "uv_size": [1, 4]} for side in ("east", "west")}
            uv |= {side: {"uv": [column, i * 4 + (3 if side == "down" else 0)], "uv_size": [round(wide), 1]} for side in ("up", "down")}
            bones[f"{name}_{i}"] = {"name": f"{name}_{i}", "parent": f"{name}_{i - 1}" if i else holder, "pivot": [x, round(top, 2), z],
                                    "cubes": [{"origin": [round(x - wide / 2 + .04 * i, 2), round(top - tall - .15, 2), z - .3], "size": [round(wide - .08 * i, 2), round(tall + .15, 2), .6], "uv": uv}]}
    return {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": "geometry." + NAME, "texture_width": 128, "texture_height": 64,
            "visible_bounds_width": 5, "visible_bounds_height": 5, "visible_bounds_offset": [0, 1.5, 0]}, "bones": list(bones.values())}]}


def faces(u, v, w, h, d, cx, floor):
    """The six faces of a part: first texel, size, and where its corners (left top, right top, left bottom) are, seen from outside."""
    x0, x1, y0, y1, z0, z1 = cx - w / 2, cx + w / 2, floor, floor + h, -d / 2, d / 2
    yield u + d, v + d, w, h, (x0, y1, z0), (x1, y1, z0), (x0, y0, z0)
    yield u, v + d, d, h, (x0, y1, z1), (x0, y1, z0), (x0, y0, z1)
    yield u + d + w, v + d, d, h, (x1, y1, z0), (x1, y1, z1), (x1, y0, z0)
    yield u + 2 * d + w, v + d, w, h, (x1, y1, z1), (x0, y1, z1), (x1, y0, z1)
    yield u + d, v, w, d, (x0, y1, z1), (x1, y1, z1), (x0, y1, z0)
    yield u + d + w, v, w, d, (x0, y0, z1), (x1, y0, z1), (x0, y0, z0)


def spread():
    """For each texel, when it is taken (0 to 1) and how far it is from a crack."""
    when, crack = np.full((64, 64), 9.), np.full((64, 64), 9.)
    rng = np.random.default_rng(12)
    seeds = rng.uniform((-9, 0, -5), (9, 33, 5), (64, 3))
    grain = rng.random((64, 64))
    for outer in (False, True):
        for part, shape in PARTS.items():
            for u, v, w, h, a, b, c in faces(*(OUTER[part] if outer else shape[:2]), *shape[2:]):
                a, b, c = np.array(a), np.array(b), np.array(c)
                for i in range(w):
                    for j in range(h):
                        p = a + (b - a) * (i + .5) / w + (c - a) * (j + .5) / h
                        near = np.sort(np.linalg.norm(seeds - p, axis=1))
                        gap = near[1] - near[0]
                        if "arm" in part:
                            far = (p[1] - 12) / 12 * (.55 if part == "left-arm" else .8)
                        elif "leg" in part:
                            far = .25 + p[1] / 12 * .55
                        elif part == "torso":
                            far = .12 + np.linalg.norm((p - (2, 20, -2)) * (1, 1, .5)) / 13
                        else:
                            far = .22 + np.clip((4 - p[0]) / 8, 0, 1) * .62 + abs(p[1] - 26) / 30
                        when[v + j, u + i] = far * .72 + min(gap, 2.4) * .16 + grain[v + j, u + i] * .05
                        crack[v + j, u + i] = gap
    used = when < 9
    # In order, so that the number is the share of her body that is taken.
    when[used] = .02 + .96 * np.argsort(np.argsort(when[used])) / used.sum()
    return when, crack


def linear(c):
    return np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)


def screen(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= .0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - .055)


def texture(taken):
    skin = np.asarray(Image.open(HERE / "scribe_skin.png").convert("RGBA")) / 255
    when, crack = spread()
    color = linear(skin[..., :3])
    grey = (color @ (.2126, .7152, .0722))[..., None]
    lost = when < taken
    color = np.where(lost[..., None], (color * .5 + grey * .5) * INK * 1.6, color)
    front, split = lost & (when > taken - .03), lost & (crack < .17)
    rgb = screen(color)
    light = (front | split) & (skin[..., 3] > 0)
    rgb[light] = GLOW
    rgb[split & ~front & light] = GLOW * (.78, .62, .9)
    for x, tone in ((10, (.25, .72, 1)), (13, (.93, .62, 1)), (14, (.93, .62, 1))):        # Her eyes: one is still her own.
        rgb[12, x], light[12, x] = tone, True
    sheet, glow = np.zeros((64, 128, 4)), np.zeros((64, 128), bool)
    sheet[:, :64, :3], sheet[:, :64, 3], glow[:, :64] = rgb, skin[..., 3], light
    rng = np.random.default_rng(5)
    for name, _, _, links, _, wide, column in STRIPS:
        scarf, wide = name.startswith("bufanda"), round(wide)
        for i in range(links):
            for y in range(i * 4, i * 4 + 4):
                for x in range(wide):
                    shade = .88 + .2 * rng.random()
                    tone = np.array((.70, .11, .17) if i % 2 == 0 else (.54, .07, .13)) if scarf else np.array((.13, .22, .45))
                    rim = not scarf and (x == (0 if name.endswith("_d") else wide - 1) or i == links - 1 and y % 4 == 3)
                    tone = np.array((.72, .52, .16)) if rim else tone
                    gone = (y + rng.random() * 3) / (links * 4) > 1.12 - taken * (1.4 if scarf else .8)
                    bright = gone and rng.random() < .16
                    sheet[y, column + x] = (*(GLOW if bright else np.array((.09, .05, .14)) * shade * 1.2 if gone else tone * shade), 1)
                    glow[y, column + x] = bright
    mask = np.zeros_like(sheet)
    mask[glow] = 1
    picture = lambda a: Image.fromarray((np.clip(a, 0, 1) * 255).round().astype(np.uint8), "RGBA")
    return picture(sheet), picture(mask)


def main():
    (ASSETS / f"geo/{NAME}.geo.json").write_text(json.dumps(model(), separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
    for phase, taken in TAKEN.items():
        skin, glow = texture(taken)
        skin.save(ASSETS / f"textures/entity/{NAME}_{phase}.png", optimize=True)
        glow.save(ASSETS / f"textures/entity/{NAME}_{phase}_glowmask.png", optimize=True)


if __name__ == "__main__":
    main()
