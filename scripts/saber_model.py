"""Adds to Saber's model what her fight needs, without changing how she looks standing still.

    python scripts/saber_model.py

- The boots are cut from the shins at the ankle, so that a foot can stay flat on the ground while its leg leans.
- Avalon, the scabbard, as the ten plates that open in front of her. Its texture goes in the free rows of saber.png.
"""
import json
import math
import pathlib
import random

from PIL import Image

ASSETS = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
MODEL, TEXTURE = ASSETS / "geo/saber.geo.json", ASSETS / "textures/entity/saber.png"
ANKLE = 1.5
TOP = 212                                               # first free row of the texture
WIDE, TALL = 5.4, 8.6                                   # of a plate, in pixels of the model
TEXELS = 4                                              # per pixel, like the rest of her
# From the middle outwards: which piece of the scabbard, turned how far from the front, and how high.
PLATES = [("throat", 13.5, 18.6), ("body", 40, 18.6), ("body", 66.5, 18.2), ("point", 13.5, 9.4), ("body", 40, 9.8)]
RADIUS = 15.5
GOLD = [(122, 78, 20), (176, 124, 36), (216, 168, 58), (240, 205, 98), (255, 240, 170)]
BLUE = [(14, 26, 84), (22, 42, 122), (30, 62, 164), (48, 92, 206), (96, 150, 240)]


def boots(bones):
    names = [b["name"] for b in bones]
    for side in ("left", "right"):
        if f"{side}-foot" in names:
            continue
        shin = next(b for b in bones if b["name"] == f"{side}-knee")
        foot = {"name": f"{side}-foot", "parent": shin["name"], "pivot": [shin["pivot"][0], ANKLE, 0.0], "cubes": []}
        kept = []
        for cube in shin["cubes"]:
            low, high = cube["origin"][1], cube["origin"][1] + cube["size"][1]
            if low >= ANKLE:
                kept.append(cube)
            elif high <= ANKLE + 1:                     # the toes and the ring around the ankle
                foot["cubes"].append(cube)
            else:
                scale = cube["uv"]["north"]["uv_size"][1] / cube["size"][1]
                upper, lower = json.loads(json.dumps(cube)), json.loads(json.dumps(cube))
                upper["origin"][1], upper["size"][1], lower["size"][1] = ANKLE, high - ANKLE, ANKLE - low
                for face in ("north", "south", "east", "west"):
                    cut = round((high - ANKLE) * scale)
                    upper["uv"][face]["uv_size"][1] = cut
                    lower["uv"][face]["uv"][1] += cut
                    lower["uv"][face]["uv_size"][1] -= cut
                kept.append(upper)
                foot["cubes"].append(lower)
        shin["cubes"] = kept
        bones.insert(bones.index(shin) + 1, foot)


class Paint:
    """Puts one box after the other in the free rows."""
    def __init__(self, image):
        self.image, self.x, self.y, self.row = image, 0, TOP, 0
        self.dice = random.Random(5)

    def face(self, w, h, color):
        w, h = max(1, round(w * TEXELS)), max(1, round(h * TEXELS))
        if self.x + w > 512:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        at = (self.x, self.y)
        for i in range(w):
            for j in range(h):
                self.image.putpixel((at[0] + i, at[1] + j), (*color(i, j, w, h), 255))
        self.x, self.row = self.x + w, max(self.row, h)
        return {"uv": [float(at[0]), float(at[1])], "uv_size": [float(w), float(h)]}

    def shade(self, ramp, level):
        """Between two tones of a ramp, one or the other at random, like the armour is painted."""
        level = max(0, min(len(ramp) - 1.001, level))
        return ramp[int(level) + (self.dice.random() < level % 1)]

    def gold(self, i, j, w, h):
        edge = min(i, j, w - 1 - i, h - 1 - j)
        return self.shade(GOLD, 1.2 if edge == 0 else 2.2 + 1.2 * math.cos((i + j) * .45))

    def enamel(self, i, j, w, h):
        """The front of a plate: blue, darker towards the ridge, with a gold vine and the letters of the fairies."""
        if j in (0, h - 1):
            return self.shade(GOLD, 1.3)
        vine = 5 + 3.4 * math.sin(j * math.pi / 8.6)
        if abs(i - vine) < .62:
            return self.shade(GOLD, 3.2)
        leaf = (j - 4) % 17
        if 6 <= leaf <= 9 and abs(i - 12) + abs(leaf - 7.5) < 2.6:
            return self.shade(GOLD, 3.9 if abs(i - 12) + abs(leaf - 7.5) < 1.2 else 2.4)
        if i >= 15 and leaf in (1, 2, 3, 11, 13, 14) and (i * 7 + j * 3) % 5 < 2:
            return self.shade(GOLD, 2.8)
        return self.shade(BLUE, 1.1 + 2.1 * (i / w) + .8 * math.sin(j * .21) ** 2 - (.9 if i < 2 else 0))

    def plain(self, i, j, w, h):
        edge = min(i, j, w - 1 - i, h - 1 - j)
        return self.shade(GOLD, 1.4) if edge == 0 else self.shade(BLUE, .9 + .9 * math.sin((i + j) * .18) ** 2)


def box(paint, looks, x, y, z, w, h, d, uv={}):
    """@param looks how to paint it. The front and the back share the drawing, and every box of a kind the same place."""
    key = (looks, w, h, d)
    if key not in uv:
        front, side = {"enamel": (paint.enamel, paint.gold), "plain": (paint.plain, paint.gold), "gold": (paint.gold, paint.gold)}[looks]
        flat, edge, lid = paint.face(w, h, front), paint.face(d, h, side), paint.face(w, d, side)
        uv[key] = {"north": flat, "south": flat, "east": edge, "west": edge, "up": lid, "down": lid}
    return [round(x, 3), round(y, 3), round(z, 3)], [w, h, d], uv[key]


def mirrored(face):
    (u, v), (w, h) = face["uv"], face["uv_size"]
    return {"uv": [u + w, v], "uv_size": [-w, h]}


def plate(paint, kind, sign, middle):
    """Half of the scabbard's width. `sign` says to which side its outer edge looks: 1 to her left."""
    tall = TALL if kind != "point" else TALL - 3
    top = TALL / 2
    boxes = [box(paint, "enamel", -WIDE / 2, top - tall, -.35, WIDE, tall, .7),
             box(paint, "gold", WIDE / 2 - .9, top - tall, -.6, .9, tall, 1.2),
             box(paint, "gold", -WIDE / 2, top - tall, -.5, .4, tall, 1.0)]
    if kind == "throat":
        boxes += [box(paint, "gold", -WIDE / 2, top - 1.7, -.7, WIDE, 1.7, 1.4), box(paint, "gold", -WIDE / 2, top - 3, -.55, WIDE, .5, 1.1)]
    elif kind == "point":
        boxes += [box(paint, "gold", -WIDE / 2, top - tall - .5, -.6, WIDE - .5, 1.5, 1.2), box(paint, "enamel", -WIDE / 2, top - tall - 1.8, -.35, WIDE - 1.8, 1.6, .7),
                  box(paint, "gold", -WIDE / 2, top - TALL, -.5, WIDE - 3.2, 1.6, 1.0)]
    cubes = []
    for at, size, uv in boxes:
        faces = {side: dict(face) for side, face in uv.items()}
        if sign < 0:                                    # the other half is this one seen in a mirror
            at = [round(-at[0] - size[0], 3), at[1], at[2]]
            faces["north"], faces["south"] = faces["south"], faces["north"]
        cubes.append({"origin": [round(m + a, 3) for m, a in zip(middle, at)], "size": size, "uv": {
            **faces, "south" if sign > 0 else "north": mirrored(faces["south" if sign > 0 else "north"])}})
    return cubes


def avalon(bones, image):
    bones[:] = [b for b in bones if not b["name"].startswith("avalon")]
    paint = Paint(image)
    image.paste((0, 0, 0, 0), (0, TOP, 512, 512))
    bones.append({"name": "avalon", "parent": "root", "pivot": [0.0, 0.0, 0.0]})
    for i, (kind, turned, height) in enumerate(PLATES):
        for k, sign in enumerate((1, -1)):
            angle = math.radians(turned * sign)
            middle = [round(RADIUS * math.sin(angle), 3), height, round(-RADIUS * math.cos(angle), 3)]
            bones.append({"name": f"avalon_{i * 2 + k}", "parent": "avalon", "pivot": middle,
                          "rotation": [-7.0 if height > 14 else 7.0, round(-turned * sign, 2), 0.0], "cubes": plate(paint, kind, sign, middle)})
    print("texture used down to row", paint.y + paint.row)


def main():
    model = json.loads(MODEL.read_text(encoding="utf-8"))
    bones = model["minecraft:geometry"][0]["bones"]
    boots(bones)
    image = Image.open(TEXTURE).convert("RGBA")
    avalon(bones, image)
    image.save(TEXTURE, optimize=True)
    MODEL.write_text(json.dumps(model, separators=(",", ":"), ensure_ascii=False), encoding="utf-8")


if __name__ == "__main__":
    main()
