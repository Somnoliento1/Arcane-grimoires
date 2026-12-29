"""Builds the Herald of the Rupture, its glaive and the horn that calls it.

It borrows the skeleton, the clips and the brushes of guardian_assets.py. Its head and its chest are made of two halves,
one of marble and one of night, that HeraldRenderer pulls apart during the fight. Usage:
  python scripts/herald_assets.py
"""
import math

import guardian_assets as kit
from guardian_assets import ASSETS, box, mix, rgb, spike, write_json, write_png

SIDES = (("d", -1, "marble", "white", "trim"), ("i", 1, "stars", "torn:night", "glow"))      # Bone, side, skin, cloth and rim.


class HeraldLook(kit.Look):
    def pixel(self, style, x, y, w, h):
        kind, _, tone = style.partition(":")
        grain = self.rng.random()
        if kind in ("mask", "hollow"):                       # Half a face with a single eye, tall and narrow.
            eye = w * .30 <= x < w * .72 and h * .36 <= y < h * .60 and abs(x - w * .5) < (h * .62 - y) * .8 + .8
            if eye:
                return mix(self.tones["glow"][2], (255, 255, 255), .75 if kind == "mask" else .45), True
            if kind == "mask" and (x + y // 3) % 7 == 0 and y > h * .62:
                return self.tones["trim"][2], False
            return self.pixel("marble" if kind == "mask" else "stars", x, y, w, h)
        if kind == "marble":                                 # Veins of gold.
            c = self.tones["marble"]
            vein = abs(math.sin(x * .43 + math.sin(y * .37) * 2.1 + y * .16))
            if vein < .07:
                return self.tones["trim"][2], False
            return (c[3] if grain > .8 else c[1] if vein < .16 or y == h - 1 else c[2]), False
        if kind == "white":
            fold = math.sin(x * 1.1 + math.sin(y * .2) * 1.3)
            if h > 10 and y > h - 1 - (x * 7919 % 6):
                return None
            c = self.tones["marble"]
            if x in (0, w - 1):
                return self.tones["trim"][2], False
            return (c[1] if fold < -.4 else c[3] if fold > .8 else c[2]), False
        return super().pixel(style, x, y, w, h)


def arc(style, side, first, last, count, radius, width, middle=30.5, z=5.4):
    """Part of the broken halo, seen from the front."""
    pieces = []
    for i in range(count):
        angle = math.radians(first + (last - first) * i / max(1, count - 1))
        x, y = side * math.sin(angle) * radius, middle + math.cos(angle) * radius
        pieces.append(box(style, x, y - width / 2, z, radius * math.radians(abs(last - first)) / count * 1.12, width, .8, (x, y, z), (0, 0, side * math.degrees(angle))))
    return pieces


def heraldo():
    look = HeraldLook(23, skin=0xE6E0F0, marble=0xE6E0F0, metal=0xD9D2EA, cloth=0x3A2F5C, trim=0xE3B756, glow=0x9A7BFF, core=0xFFF1C8, stars=0x120D30, night=0x1B1440)
    parts = {bone: [] for bone in kit.PIVOTS}
    for side, x, skin, cloth, rim in SIDES:
        rimmed = "plate:marble" if side == "d" else "plate:night"
        parts["torso_" + side] += [
            box(skin, x * 2.2, 19.5, 0, 4.4, 7, 4.8), box(skin, x * 1.7, 15, 0, 3.4, 4.7, 4.2), box(rimmed, x * 2.6, 22.6, -.3, 4.8, 3.8, 5.6),
            box(rim, x * .5, 16, -2.5, .5, 10, .5), box(rim, x * 2.4, 26.2, 0, 4.4, .7, 5.2)]
        # Shards that fan out behind the shoulders, longer the higher they are.
        for i in range(4):
            tall = 15 - i * 2.4
            parts["torso_" + side].append(box("metal" if side == "d" else "stars", x * (5 + i * .9), 23 - i * 2.4, 4.4 + i * .3, 2.4, tall, .7, (x * 3.6, 23 - i * 2.4, 4.2), (10, 0, x * -(26 + i * 21))))
            parts["torso_" + side].append(box("trim" if side == "d" else "glow", x * (6.3 + i * .9), 24 - i * 2.4, 4.3 + i * .3, .5, tall - 1, .9, (x * 3.6, 23 - i * 2.4, 4.2), (10, 0, x * -(26 + i * 21))))
        parts["cabeza_" + side] += [
            box(skin, x * 1.9, 27.3, 0, 3.8, 7.8, 7.6, north="mask" if side == "d" else "hollow"), box(rimmed, x * 2.1, 33.4, .1, 4.3, 2.2, 8.2),
            spike(rim, x * 1.2, 35.2, -2.6, 1, 5.4, (-10, 0, x * -8)), spike(rim, x * 3.3, 34.8, -1.4, .9, 4, (-6, 0, x * -24)), box(rimmed, x * 4, 27.4, .8, .8, 6.4, 6)]
        parts["cabeza_" + side] += arc("trim", x, 14, 118, 9, 9.6, 1.3) if side == "d" else arc("glow", x, 22, 150, 8, 9.6, 1.1)
        parts["cabeza_" + side] += [spike(rim, x * math.sin(math.radians(a)) * 10, 30.5 + math.cos(math.radians(a)) * 10, 5.4, .9, 3.4, (0, 0, x * -a)) for a in (30, 62, 94)]
        parts["brazo_" + side] += [box(skin, x * 5.8, 20, 0, 3, 6.4, 3), box(rimmed, x * 6.4, 23.8, 0, 5.2, 3, 5.6, (x * 5.4, 24, 0), (0, 0, x * -14)), spike(rim, x * 7.6, 26.6, 0, 1.2, 4.4, (0, 0, x * -30))]
        parts["antebrazo_" + side] += [box(rimmed, x * 5.8, 15.6, 0, 3.6, 4.4, 3.6), box(skin, x * 5.8, 13.2, 0, 2.6, 2.6, 2.8),
                                       box(cloth, x * 5.8, 10.6, 1.4, 3.4, 9, .5, (x * 5.8, 19, 1.4), (14, 0, 0))]
        # Two long panels in front, two behind and one on each hip.
        parts["falda_f"].append(box(cloth, x * 2.2, -1.5, -2.6, 4.2, 17.4, .5, (x * 2.2, 15.6, -2.5), (-8, 0, x * -4)))
        parts["falda_t"].append(box(cloth, x * 2.3, -2.5, 2.7, 4.6, 18.4, .5, (x * 2.3, 15.6, 2.5), (12, 0, x * -5)))
        parts["cuerpo"] += [box(cloth, x * 4, -1, 0, .5, 16.8, 6, (x * 3.9, 15.6, 0), (0, 0, x * -9)), box("trim" if side == "d" else "glow", x * 2.1, 14.6, 0, 4.3, 1.3, 5)]
        parts["capa"].append(box(cloth, x * 2.5, 14, 2.9, 4.8, 12.4, .5))
        parts["capa_baja"].append(box(cloth, x * 2.7, 1, 2.9, 5.2, 14, .5))
    parts["cabeza"].append(box("core", 0, 26.2, 0, .9, 9, 5.4))
    parts["corazon"] += [box("core", 0, 20.6, -.6, 2.6, 2.6, 2.6, (0, 21.9, -.6), (45, 0, 35)), box("glow", 0, 20.9, -.6, 4.2, .5, 4.2, (0, 21.2, -.6), (20, 0, 24))]
    parts["aura"] += kit.around(8, lambda a, c, s: box("marble" if a < 180 else "stars", c * 12.5, 10 + a * 5 % 170 / 9, s * 12.5, 1.6, 2.8, 1.1, (c * 12.5, 11 + a * 5 % 170 / 9, s * 12.5), (a % 50, a, 30)))
    weapon = [
        box("night", 0, -19, 0, 1.2, 40, 1.2), box("trim", 0, -20.6, 0, 2, 2, 2), box("trim", 0, 5, 0, 1.8, 1.2, 1.8), box("trim", 0, -8, 0, 1.8, 1.2, 1.8),
        box("trim", 0, 20.4, 0, 5, 1.6, 2), box("core", 0, 20, 0, 2, 2, 2.4),
        # The blade is two, and light shows between them.
        box("metal", 1.7, 22, 0, 2.4, 13, .8), box("metal", 3, 22.4, 0, 2, 8, .7, (3, 22.4, 0), (0, 0, -22.5)), box("trim", 3, 23, 0, .5, 11, .95),
        box("stars", -1.5, 22, 0, 2, 16, .8), box("glow", -2.7, 23, 0, .5, 14, .6), box("stars", -3.2, 21.6, 0, 1.8, 6, .7, (-3.2, 21.6, 0), (0, 0, 45)),
        box("core", .1, 22, 0, .6, 14.5, .5)]
    return look, parts, weapon, 6


def horn():
    """The runic horn of the yeti with the colours of the heart: night inside, violet on the edge and light in its runes."""
    from PIL import Image
    base = Image.open(ASSETS / "textures/item/runic_horn.png").convert("RGBA")
    rows = []
    for y in range(base.height):
        row = []
        for x in range(base.width):
            r, g, b, a = base.getpixel((x, y))
            light = (r * 3 + g * 6 + b) / 2550
            rune = b > 200 and b - r > 90
            row.append((*(rgb(0x7A54DB) if light < .11 else rgb(0xFFFFFF if y % 2 else 0xFFD78A) if rune else mix(rgb(0x140929), rgb(0x8E74E0), light * light)), a))
        rows.append(row)
    write_png(ASSETS / "textures/item/rupture_horn.png", rows)
    write_json(ASSETS / "models/item/rupture_horn.json", {"parent": "item/generated", "textures": {"layer0": "arcane_grimoires:item/rupture_horn"}})


PIVOTS = {}
for bone, pivot in kit.PIVOTS.items():
    PIVOTS[bone] = pivot
    if bone in ("torso", "cabeza"):
        PIVOTS.update({bone + "_d": (bone, *pivot[1:]), bone + "_i": (bone, *pivot[1:])})
PIVOTS["brazo_d"], PIVOTS["brazo_i"] = ("torso_d", *PIVOTS["brazo_d"][1:]), ("torso_i", *PIVOTS["brazo_i"][1:])
PIVOTS["corazon"] = ("torso", 0, 21.9, -.6)
kit.PIVOTS = PIVOTS
kit.FLOATING.add("heraldo")
kit.build("heraldo", heraldo)
horn()
