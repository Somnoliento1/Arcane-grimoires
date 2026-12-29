"""Builds the goblin shaman: model, clips and texture, all starting from the goblin.

He keeps the goblin's body. The headdress, cloak, necklace, beard and staff are added here, the skin and cloth are
repainted, and every clip turns the staff so that it stays upright whatever the arm does. Run this again after
changing the goblin. Usage:
  python scripts/shaman_assets.py
"""
import bisect
import colorsys
import copy
import json
import math
import random
import struct
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
UNIT = 8          # Pixels of the sheet for each unit of the model.
FREE_ROW = 34     # The goblin leaves everything below this row empty.
PREFIX = "animation.goblin."


def read_png(path):
    """Reads the 8-bit RGB and RGBA sheet of the goblin."""
    data = path.read_bytes()
    pos, idat = 8, b""
    while pos < len(data):
        size, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + size]
        pos += size + 12
        if kind == b"IHDR":
            width, height, depth, color, _, _, lace = struct.unpack(">IIBBBBB", body)
        elif kind == b"IDAT":
            idat += body
    assert depth == 8 and lace == 0 and color in (2, 6), f"{path.name}: unsupported PNG"
    step = 3 if color == 2 else 4
    raw, stride = zlib.decompress(idat), width * step
    rows, last = [], bytearray(stride)
    for y in range(height):
        mode, line = raw[y * (stride + 1)], bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a = line[i - step] if i >= step else 0
            b, c = last[i], last[i - step] if i >= step else 0
            p = a + b - c
            pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
            line[i] = (line[i] + (0, a, b, (a + b) // 2, a if pa <= pb and pa <= pc else b if pb <= pc else c)[mode]) & 255
        last = line
        rows.append([tuple(line[x:x + step]) + ((255,) if step == 3 else ()) for x in range(0, stride, step)])
    return rows


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write_json(path, value):
    path.write_text(json.dumps(value, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")


# ---------- the extra pieces: every face takes a patch of the empty half of the sheet ----------
shelf = [0, FREE_ROW, 0]
patches = []


def patch(style, w, h):
    pw, ph = max(1, math.ceil(w * UNIT)), max(1, math.ceil(h * UNIT))
    cw, ch = (pw + 1) / UNIT, (ph + 1) / UNIT
    if shelf[0] + cw > 64:
        shelf[:] = [0, shelf[1] + shelf[2], 0]
    x, y = shelf[0], shelf[1]
    shelf[0] += cw
    shelf[2] = max(shelf[2], ch)
    assert y + ch <= 64, "texture full"
    patches.append((style, round(x * UNIT), round(y * UNIT), pw, ph))
    return {"uv": [x, y], "uv_size": [pw / UNIT, ph / UNIT]}


def cube(style, x, y, z, w, h, d, faces=None, pivot=None, rotation=None):
    uv = {}
    for side, (a, b) in {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}.items():
        uv[side] = patch((faces or {}).get(side, style), a, b)
    made = {"origin": [round(v, 4) for v in (x, y, z)], "size": [w, h, d], "uv": uv}
    if rotation:
        made.update(pivot=pivot, rotation=rotation)
    return made


def bone(name, parent, pivot, cubes=(), rotation=None):
    made = {"name": name, "parent": parent, "pivot": pivot}
    if rotation:
        made["rotation"] = rotation
    if cubes:
        made["cubes"] = list(cubes)
    return made


MID = -.5         # The goblin is not centred on zero.
GRIP = [-3.35, 2.8, -.9]
FOOT = -2.95      # From the grip to both ends of the staff.
CROWN = 5.4


def horn(side):
    """Three pieces that leave the skull sideways and turn up."""
    name = "cuerno_izq" if side > 0 else "cuerno_dere"
    root = [MID + side * 1.0, 9.1, .1]
    span = lambda start, w: start if side > 0 else start - w
    first, second = root[0] + side * 1.2, 9.1
    return [bone(name, "tocado", root, [cube("horn", span(root[0], 1.3), 8.8, -.2, 1.3, .6, .6)], [0, side * 12, -side * 18]),
            bone(name + "_medio", name, [first, second, .1], [cube("horn", span(first - side * .1, 1.1), 8.87, -.12, 1.1, .46, .46)], [0, 0, -side * 42]),
            bone(name + "_punta", name + "_medio", [first + side * .9, second, .1], [cube("horn_tip", span(first + side * .85, 1), 8.95, -.03, 1, .28, .28)], [0, 0, -side * 34])]


def plume(style, x, y, z, length, lean, tilt):
    return cube(style, x - .22, y, z, .44, length, .07, pivot=[x, y, z], rotation=[tilt, 0, -lean])


def tooth(x, y, z, size, turn=0):
    return cube("bone", x - .1, y - size, z, .2, size, .16, pivot=[x, y, z], rotation=[0, 0, turn])


skull = [cube("bone", MID - 1.1, 8.25, -1.05, 2.2, 1.15, 2.1, {"north": "skull_face"}),
         cube("bone", MID - .55, 8.2, -2.15, 1.1, .7, 1.15, {"north": "snout"}),
         cube("bone", MID - .4, 9.35, -.8, .8, .2, 1.6)]
skull += [tooth(MID + x, 8.25, -2.1, size) for x, size in ((-.42, .42), (.42, .42), (-.15, .22), (.15, .22))]
plumes = [plume("feather_red", MID - .85, 9, .95, 2.3, 26, -24), plume("feather_gold", MID - .3, 9.1, 1.02, 2.9, 9, -26),
          plume("feather_teal", MID + .3, 9.1, 1.02, 2.9, -9, -26), plume("feather_red", MID + .85, 9, .95, 2.3, -26, -24)]
extra = [
    bone("tocado", "Cabeza", [MID, 8.3, 0], skull),
    *horn(1), *horn(-1),
    bone("plumas", "tocado", [MID, 9, 1], plumes),
    bone("barba", "Cabeza", [MID, 6.1, -1.2], [cube("hair", MID - .5, 5.2, -1.32, 1, .85, .3), cube("hair", MID - .3, 4.55, -1.27, .6, .7, .22)]),
    bone("collar", "Torso", [MID, 5.6, -.4], [
        tooth(MID - .95, 5.55, -.72, .4, 16), tooth(MID - .55, 5.38, -.74, .5, 8), tooth(MID + .55, 5.38, -.74, .5, -8),
        tooth(MID + .95, 5.55, -.72, .4, -16), cube("jade", MID - .22, 4.85, -.78, .44, .44, .2)]),
    bone("capa", "Torso", [MID, 5.75, 1.1], [
        cube("fur", MID - 1.55, 5.2, .5, 3.1, .75, .85), cube("hide", MID - 1.35, 2.9, 1.1, 2.7, 2.5, .16)]),
    bone("capa_baja", "capa", [MID, 2.95, 1.18], [cube("hide_torn", MID - 1.45, 1, 1.12, 2.9, 2, .12)]),
]
gx, gy, gz = GRIP
gem = [gx, gy + CROWN + .75, gz]


def crystal(style):
    x, y, z = gem
    return [cube(style, x - .36, y - .36, z - .36, .72, .72, .72, pivot=gem, rotation=[45, 0, 35]),
            cube(style, x - .2, y - .62, z - .2, .4, 1.24, .4)]


top = gy + CROWN
extra += [
    bone("baston", "mano2", GRIP, [
        cube("wood", gx - .17, gy + FOOT, gz - .17, .34, CROWN - FOOT - .6, .34), cube("wrap", gx - .21, gy - .55, gz - .21, .42, 1.1, .42),
        cube("wood", gx - .26, top - .75, gz - .26, .52, .55, .52), cube("wrap", gx - .23, top - 1.5, gz - .23, .46, .3, .46),
        cube("wood", gx - .72, top - .35, gz - .12, .3, 1.1, .24, pivot=[gx - .3, top - .4, gz], rotation=[0, 0, 14]),
        cube("wood", gx + .42, top - .35, gz - .12, .3, 1.5, .24, pivot=[gx + .3, top - .4, gz], rotation=[0, 0, -14]),
        cube("wood", gx - .6, top - .45, gz - .14, 1.2, .3, .28)]),
    bone("amuletos", "baston", [gx, top - 1.3, gz], [
        plume("feather_teal", gx - .32, top - 2.7, gz, 1.3, -10, 0), plume("feather_red", gx + .34, top - 2.5, gz - .05, 1.1, 12, 0),
        cube("bone", gx - .26, top - 1.95, gz - .5, .52, .5, .45, {"north": "charm_face"})]),
    bone("gema_cura", "baston", gem, crystal("jade")),
    bone("gema_guerra", "baston", gem, crystal("ember")),
]

geo = json.loads((ASSETS / "geo/goblin.geo.json").read_text(encoding="utf-8"))
model = geo["minecraft:geometry"][0]
model["description"].update(identifier="geometry.goblin_shaman", visible_bounds_width=4, visible_bounds_height=4, visible_bounds_offset=[0, 1, 0])
model["bones"] = [b for b in model["bones"] if b["name"] != "daga"] + extra
for part in model["bones"]:
    if part["name"].startswith("ceja"):   # Old and white, like the beard.
        for brow in part["cubes"]:
            w, h, d = brow["size"]
            brow["uv"] = {side: patch("hair", *size) for side, size in
                          {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}.items()}
write_json(ASSETS / "geo/goblin_shaman.geo.json", geo)


# ---------- texture ----------
def repaint(pixel):
    r, g, b, a = pixel
    if a == 0:
        return pixel
    h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    if .2 < h < .4 and s > .6:                      # skin: older and colder than his guards
        h, s, v = .345, .42, v * .84
    elif .05 < h < .12 and v < .68:                 # leather becomes plum cloth
        h, s, v = .865, .46, v * .86
    r, g, b = colorsys.hsv_to_rgb(h, s, v)
    return round(r * 255), round(g * 255), round(b * 255), a


PALETTES = {
    "bone": [(158, 140, 104), (201, 186, 148), (226, 214, 180), (240, 232, 205)],
    "horn": [(58, 44, 40), (80, 62, 53), (101, 80, 66), (122, 99, 80)],
    "horn_tip": [(120, 100, 82), (160, 140, 112), (196, 178, 146), (218, 203, 172)],
    "hair": [(168, 168, 164), (200, 200, 195), (222, 222, 217), (240, 240, 236)],
    "wood": [(56, 38, 28), (76, 53, 38), (97, 69, 48), (116, 85, 60)],
    "wrap": [(104, 34, 38), (136, 45, 46), (165, 58, 54), (190, 78, 66)],
    "fur": [(66, 54, 52), (92, 77, 72), (121, 104, 96), (150, 133, 122)],
    "hide": [(62, 32, 56), (80, 43, 71), (98, 55, 86), (116, 69, 101)],
    "feather_red": [(118, 28, 34), (160, 40, 42), (196, 58, 50), (222, 90, 70)],
    "feather_gold": [(150, 98, 28), (196, 138, 40), (230, 178, 62), (250, 212, 104)],
    "feather_teal": [(18, 82, 84), (28, 116, 114), (44, 152, 144), (84, 190, 176)],
    "jade": [(18, 140, 82), (40, 196, 112), (96, 240, 150), (206, 255, 220)],
    "ember": [(170, 34, 18), (230, 72, 26), (255, 132, 48), (255, 224, 150)],
}
SOCKET = (34, 24, 30)
rng = random.Random(5)
sheet = [[repaint(p) for p in row] for row in read_png(ASSETS / "textures/entity/goblin.png")]
glow = [[(0, 0, 0, 0)] * len(sheet[0]) for _ in sheet]


def paint(style, x, y, w, h):
    base = {"skull_face": "bone", "snout": "bone", "charm_face": "bone", "hide_torn": "hide"}.get(style, style)
    colors, edge = PALETTES[base], x in (0, w - 1) or y in (0, h - 1)
    grain = rng.random()
    if style == "skull_face" and h * .3 < y < h * .75 and (w * .12 < x < w * .38 or w * .62 < x < w * .88):
        return SOCKET
    if style == "snout" and y < h * .45 and (w * .2 < x < w * .4 or w * .6 < x < w * .8 - .01):
        return SOCKET
    if style == "charm_face" and 1 <= y <= 1 and x in (1, w - 2):
        return SOCKET
    if base.startswith("feather"):
        return colors[0] if x == w // 2 and w > 2 else (40, 30, 34) if y < h * .14 else colors[2 if (y + abs(x - w // 2)) % 4 else 1]
    if base in ("jade", "ember"):
        return colors[3] if (x + y) % 7 == 0 and not edge else colors[1 if edge else 2]
    if base in ("fur", "hair"):
        return colors[min(3, int((x * 7 + (y // 3) * 5) % 4 * .7 + grain * 1.6))]
    if base == "hide":
        if y < 1 or x < 1 or x >= w - 1:
            return colors[0]
        if w > 12 and (y // 2) % 5 == 2 and x % 6 in (2, 3):   # rows of pale marks along the hem
            return (196, 178, 146)
        return colors[1 if (x * 3 + y // 5) % 7 < 2 else 2 if grain < .85 else 3]
    if base == "wood":
        return colors[min(3, (x * 5) % 3 + (grain > .75))]
    if base == "wrap":
        return colors[0 if (y + x // 2) % 3 == 0 else 2]
    return colors[0 if edge and grain < .5 else 1 if edge or grain < .2 else 2 if grain < .8 else 3]


for style, x0, y0, w, h in patches:
    tears = [rng.choice((0, 1, 2, 4, 5)) for _ in range(w // 2 + 1)]
    for y in range(h):
        for x in range(w):
            if style == "hide_torn" and h > 4 and y >= h - tears[x // 2]:
                continue
            color = paint(style, x, y, w, h) + (255,)
            sheet[y0 + y][x0 + x] = color
            if style in ("jade", "ember"):
                glow[y0 + y][x0 + x] = color

# War paint on the front of the head, whose patch starts at (0, 48) with 21 x 18 pixels.
for x, y, w, h in ((4, 13, 2, 4), (7, 13, 1, 3), (15, 13, 2, 4), (13, 13, 1, 3), (9, 1, 3, 2), (10, 3, 1, 3)):
    for py in range(y, y + h):
        for px in range(x, x + w):
            sheet[48 + py][px] = (232, 226, 206, 255)

write_png(ASSETS / "textures/entity/goblin_shaman.png", sheet)
write_png(ASSETS / "textures/entity/goblin_shaman_glowmask.png", glow)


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
    if "vector" in channel:
        return channel["vector"]
    keys = sorted(channel, key=float)
    stamps = [float(k) for k in keys]
    i = bisect.bisect_right(stamps, t)
    if i == 0 or i == len(keys):
        return channel[keys[min(i, len(keys) - 1)]]["vector"]
    a, b = channel[keys[i - 1]]["vector"], channel[keys[i]]["vector"]
    k = (t - stamps[i - 1]) / (stamps[i] - stamps[i - 1])
    return [p + (q - p) * k for p, q in zip(a, b)]


bones = {b["name"]: b for b in model["bones"]}
chain = ["Goblin", "Torso", "brazo_dere", "brazo2", "antebrazo2", "mano2"]


def frame(clip, t):
    """Where the hand's bone is and how it is turned at a moment of the clip."""
    turned, place, last = [[1, 0, 0], [0, 1, 0], [0, 0, 1]], [0, 0, 0], [0, 0, 0]
    for name in chain:
        moves = clip["bones"].get(name, {})
        pivot = [-bones[name]["pivot"][0], *bones[name]["pivot"][1:]]
        shift = sample(moves.get("position"), t)
        step = [pivot[i] - last[i] + (-shift[0] if i == 0 else shift[i]) for i in range(3)]
        place = [place[i] + sum(turned[i][k] * step[k] for k in range(3)) for i in range(3)]
        total = [a + b for a, b in zip(bones[name].get("rotation", [0, 0, 0]), sample(moves.get("rotation"), t))]
        turned = times(turned, matrix(total))
        last = pivot
    return turned, place, last


def grip_height(clip, t):
    turned, place, last = frame(clip, t)
    offset = [-GRIP[0] - last[0], GRIP[1] - last[1], GRIP[2] - last[2]]
    return place[1] + sum(turned[1][k] * offset[k] for k in range(3))


def hold(clip, lean):
    """Writes the turn that keeps the staff leaning by lean(t), in degrees forward and sideways."""
    length, keys, before = clip["animation_length"], {}, None
    steps = max(4, round(length * 20))
    for i in range(steps + 1):
        t = length * i / steps
        hand = frame(clip, t)[0]
        back = [[hand[j][i] for j in range(3)] for i in range(3)]
        forward, side = lean(t)
        now = angles(times(back, matrix([forward, 0, side])))
        if before:
            now = [v + 360 * round((p - v) / 360) for v, p in zip(now, before)]
        keys[f"{t:.4f}"] = {"vector": [round(v, 2) for v in now]}
        before = now
    clip["bones"]["baston"] = {"rotation": keys}


def keyed(length, loop, **tracks):
    moves = {}
    for name, keys in tracks.items():
        part, _, kind = name.partition("__")
        moves.setdefault(part, {})[kind or "rotation"] = {str(t): {"vector": v} for t, v in keys.items()}
    return {"loop": loop, "animation_length": length, "bones": moves}


def steady(clip, center, share):
    """The arm that carries the staff swings less than an empty one."""
    for name, middle in center.items():
        moves = clip["bones"].setdefault(name, {})
        old = moves.get("rotation") or {"0.0": {"vector": [0, 0, 0]}}
        old = old if "vector" not in old else {"0.0": old}
        mean = [sum(k["vector"][i] for k in old.values()) / len(old) for i in range(3)]
        moves["rotation"] = {t: {"vector": [round(middle[i] + (k["vector"][i] - mean[i]) * share, 2) for i in range(3)]} for t, k in old.items()}


def lean_of(keys):
    channel = {str(t): {"vector": [*v, 0]} for t, v in keys.items()}
    return lambda t: sample(channel, t)[:2]


sheet_of_clips = json.loads((ASSETS / "animations/goblin.animation.json").read_text(encoding="utf-8"))
clips = {name: copy.deepcopy(clip) for name, clip in sheet_of_clips["animations"].items()}
CARRY = {"brazo_dere": [-16, 0, 6], "antebrazo2": [-8, 0, 0], "mano2": [0, 0, 0]}
for name, share in (("idle", 1), ("walk", .3), ("run", .35), ("swim", .4)):
    clip = clips[PREFIX + name]
    lift = {"walk": 10, "run": 24}.get(name, 0)   # His hips drop as he moves, so the hand goes up.
    steady(clip, {**CARRY, "brazo_dere": [CARRY["brazo_dere"][0] - lift, 0, 6]}, share)
    tilt = {"idle": 0, "walk": 5, "run": 14, "swim": 24}[name]
    hold(clip, lambda t, tilt=tilt: (tilt, 0))
    end, far = clip["animation_length"], {"idle": 3, "walk": 10, "run": 26, "swim": 20}[name]
    clip["bones"]["capa"] = {"rotation": {"0.0": {"vector": [-far * .6, 0, 0]}, str(end / 2): {"vector": [-far, 0, 0]}, str(end): {"vector": [-far * .6, 0, 0]}}}
    clip["bones"]["capa_baja"] = {"rotation": {"0.0": {"vector": [-far * .4, 0, 0]}, str(end / 2): {"vector": [-far, 0, 0]}, str(end): {"vector": [-far * .4, 0, 0]}}}
for name in ("jump", "hurt"):
    hold(clips[PREFIX + name], lambda t: (10, 0))

# The staff comes down like a club; the goblin's own stab moves the arm.
hold(clips[PREFIX + "attack"], lean_of({0: [0, 0], .1: [-35, 0], .2: [88, 0], .3: [70, 0], .45: [0, 0]}))
# It slips from his hand as he falls.
death = clips[PREFIX + "death"]
end = death["animation_length"]
hold(death, lean_of({0: [0, 0], end * .35: [12, 10], end * .8: [84, 24], end: [88, 26]}))

# Healing: the staff goes up, circles and points at the wounded at 0.9 s (tick 18 of GoblinShamanEntity).
heal = keyed(1.2, "hold_on_last_frame",
             Torso={0: [8, 0, 0], .3: [-8, 0, 0], .75: [-10, 6, 0], .9: [20, 0, 0], 1.05: [18, 0, 0], 1.2: [8, 0, 0]},
             Cabeza={0: [-6, 0, 0], .3: [-20, 0, 0], .75: [-22, -6, 0], .9: [-10, 0, 0], 1.2: [-6, 0, 0]},
             brazo_dere={0: [-16, 0, 6], .3: [-112, 0, 4], .75: [-122, 0, 4], .9: [-78, 14, 0], 1.05: [-74, 14, 0], 1.2: [-16, 0, 6]},
             antebrazo2={0: [-8, 0, 0], .3: [4, 0, 0], .75: [0, 0, 0], .9: [22, 0, 0], 1.05: [22, 0, 0], 1.2: [-8, 0, 0]},
             brazo_izq={0: [-8, 0, -5], .3: [-70, -10, -26], .6: [-82, 8, -30], .75: [-88, 0, -30], .9: [-96, 0, -8], 1.05: [-92, 0, -8], 1.2: [-8, 0, -5]},
             antebrazo={0: [0, 0, 0], .3: [-24, 0, 0], .75: [-30, 0, 0], .9: [10, 0, 0], 1.2: [0, 0, 0]},
             plumas={0: [0, 0, 0], .3: [10, 0, 0], .75: [14, 0, 0], .9: [-20, 0, 0], 1.2: [0, 0, 0]},
             capa={0: [-2, 0, 0], .3: [-14, 0, 0], .75: [-18, 0, 0], .9: [-4, 0, 0], 1.2: [-2, 0, 0]},
             gema_cura__scale={0: [1, 1, 1], .3: [1.3, 1.3, 1.3], .6: [1.55, 1.55, 1.55], .9: [2.1, 2.1, 2.1], 1.2: [1, 1, 1]},
             gema_cura__rotation={0: [0, 0, 0], .9: [0, 360, 0], 1.2: [0, 360, 0]})
hold(heal, lean_of({0: [0, 0], .3: [-4, 0], .45: [0, 12], .6: [8, 0], .75: [-8, -12], .9: [48, 0], 1.05: [46, 0], 1.2: [0, 0]}))
clips[PREFIX + "heal"] = heal

# War cry: two blows of the staff on the ground, then he lifts it at 1.1 s (tick 22).
beat = lambda up, down: {0: down, .15: up, .3: down, .45: up, .6: down}
rally = keyed(1.4, "hold_on_last_frame",
              Goblin__position={**beat([0, .25, 0], [0, 0, 0]), .85: [0, -.35, 0], 1.1: [0, .5, 0], 1.25: [0, 0, 0], 1.4: [0, 0, 0]},
              Torso={**beat([0, 0, 0], [16, 0, 0]), .85: [22, 0, 0], 1.1: [-14, 0, 0], 1.25: [-12, 0, 0], 1.4: [8, 0, 0]},
              Cabeza={**beat([-8, 0, 0], [-12, 0, 0]), .85: [-6, 0, 0], 1.1: [-30, 0, 0], 1.25: [-28, 0, 0], 1.4: [-6, 0, 0]},
              brazo_dere={**beat([-52, 0, 6], [-20, 0, 6]), .85: [-16, 0, 6], 1.1: [-136, 0, 2], 1.25: [-132, 0, 2], 1.4: [-16, 0, 6]},
              antebrazo2={**beat([-30, 0, 0], [-8, 0, 0]), .85: [-8, 0, 0], 1.1: [10, 0, 0], 1.25: [10, 0, 0], 1.4: [-8, 0, 0]},
              brazo_izq={**beat([-30, 0, -20], [-14, 0, -10]), .85: [-34, 0, -8], 1.1: [-128, 0, -26], 1.25: [-124, 0, -26], 1.4: [-8, 0, -5]},
              plumas={**beat([12, 0, 0], [-12, 0, 0]), .85: [-6, 0, 0], 1.1: [22, 0, 0], 1.4: [0, 0, 0]},
              capa={**beat([-4, 0, 0], [-16, 0, 0]), .85: [-4, 0, 0], 1.1: [-22, 0, 0], 1.4: [-2, 0, 0]},
              gema_cura__scale={0: [1, 1, 1], .12: [0, 0, 0], 1.3: [0, 0, 0], 1.4: [1, 1, 1]},
              gema_guerra__scale={0: [0, 0, 0], .12: [1.1, 1.1, 1.1], .85: [1.4, 1.4, 1.4], 1.1: [2.2, 2.2, 2.2], 1.3: [1.2, 1.2, 1.2], 1.4: [0, 0, 0]})
hold(rally, lean_of({0: [0, 0], .85: [0, 0], 1.1: [-6, 0], 1.25: [-4, 0], 1.4: [0, 0]}))
clips[PREFIX + "empower"] = rally
for name in ("blink", "death"):   # The blink runs under every other clip: only the war cry shows the red gem.
    clips[PREFIX + name]["bones"]["gema_guerra"] = {"scale": {"0.0": {"vector": [0, 0, 0]}}}
sheet_of_clips["animations"] = clips
write_json(ASSETS / "animations/goblin_shaman.animation.json", sheet_of_clips)

for name in ("idle", "walk", "run", "heal", "empower"):
    clip = clips[PREFIX + name]
    heights = [grip_height(clip, clip["animation_length"] * i / 20) + FOOT for i in range(21)]
    print(f"{name}: foot of the staff between {min(heights):.2f} and {max(heights):.2f}")
