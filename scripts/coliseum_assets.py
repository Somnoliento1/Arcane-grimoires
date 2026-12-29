"""Builds the champion (model, texture, clips), the net's textures and the altar's model.

The champion starts from the skeleton gladiator, so run this again after changing that model. Usage:
  <blender>/python/bin/python.exe scripts/coliseum_assets.py
"""
import colorsys
import copy
import json
import math
import random
import struct
import zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/arcane_grimoires"
OLD, NEW = "skeleton_gladiator", "gladiator_champion"


def read_png(path):
    data = path.read_bytes()
    pos, idat, palette, alpha = 8, b"", None, b""
    while pos < len(data):
        size, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + size]
        pos += size + 12
        if kind == b"IHDR":
            width, height, depth, color, _, _, lace = struct.unpack(">IIBBBBB", body)
        elif kind == b"IDAT":
            idat += body
        elif kind == b"PLTE":
            palette = body
        elif kind == b"tRNS":
            alpha = body
    assert lace == 0, "interlaced"
    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[color]
    raw, stride, step = zlib.decompress(idat), (width * channels * depth + 7) // 8, max(1, channels * depth // 8)
    rows, last = [], bytearray(stride)
    for y in range(height):
        mode, line = raw[y * (stride + 1)], bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a = line[i - step] if i >= step else 0
            b, c = last[i], last[i - step] if i >= step else 0
            if mode == 1:
                line[i] = (line[i] + a) & 255
            elif mode == 2:
                line[i] = (line[i] + b) & 255
            elif mode == 3:
                line[i] = (line[i] + (a + b) // 2) & 255
            elif mode == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        last = line
        row = []
        for x in range(width):
            if depth == 8:
                v = tuple(line[x * channels:(x + 1) * channels])
            else:
                v = ((line[x * depth // 8] >> (8 - depth - x * depth % 8)) & ((1 << depth) - 1),)
            if color == 3:
                i = v[0]
                v = tuple(palette[i * 3:i * 3 + 3]) + (alpha[i] if i < len(alpha) else 255,)
            elif color == 2:
                v = v + (255,)
            elif color == 0:
                v = (v[0] * 255 // ((1 << depth) - 1),) * 3 + (255,)
            elif color == 4:
                v = (v[0],) * 3 + (v[1],)
            row.append(v)
        rows.append(row)
    return rows


def write_png(path, rows):
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    chunk = lambda kind, body: struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, separators=(",", ":")), encoding="utf-8", newline="\n")


# ---------- champion texture: imperial purple cloth, bright gold, and a cape in the free half of the sheet ----------
rng = random.Random(7)


def regild(pixel):
    r, g, b, a = pixel
    if a == 0:
        return pixel
    h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    if s > .6 and (h < .03 or h > .94):          # red cloth
        h, s, v = .77, min(1, s * .82), v * .74
    elif .3 < h < .55 and s > .15:                # verdigris: his bronze is polished
        h, s, v = .115, .72, min(1, v * 1.25)
    elif .06 < h < .14 and s > .55 and v > .5:   # bronze
        h, s, v = .125, min(1, s * 1.05), min(1, v * 1.16)
    elif .04 < h < .12 and s > .4:                # leather
        s, v = s * .6, v * .72
    r, g, b = colorsys.hsv_to_rgb(h, s, v)
    return round(r * 255), round(g * 255), round(b * 255), a


sheet = [[regild(p) for p in row] for row in read_png(ASSETS / f"textures/entity/{OLD}.png")]
PURPLE = [(38, 16, 56), (58, 25, 82), (78, 36, 106), (101, 50, 132)]
GOLD = [(122, 78, 22), (190, 132, 38), (232, 183, 66), (255, 226, 128)]


def cloth(x0, y0, w, h, hem, seed):
    """Folds run down the cloth. The hem is gold, and torn when asked."""
    local = random.Random(seed)
    for x in range(w):
        fold = .5 + .5 * math.sin(x * .95 + .6 * math.sin(x * .4))
        tear = local.choice([0, 0, 1, 2, 4]) if hem == "torn" else 0
        for y in range(h):
            tone = min(3, max(0, int(fold * 3.2 + local.random() * .9 - .3 - y / h * .5)))
            color = PURPLE[tone]
            if x < 2 or x >= w - 2:
                color = GOLD[1 + (x + y) % 2]
            if hem == "torn" and y >= h - 5 - tear and y < h - 2 - tear:
                color = GOLD[(x + y) % 3 + 1 if tone else 1]
            sheet[y0 + y][x0 + x] = (0, 0, 0, 0) if y >= h - tear else color + (255,)


def metal(x0, y0, w, h, seed):
    local = random.Random(seed)
    for y in range(h):
        for x in range(w):
            edge = x in (0, w - 1) or y in (0, h - 1)
            tone = 3 if y == 0 else 0 if y == h - 1 else 1 if edge else 2 if local.random() < .8 else 3
            sheet[y0 + y][x0 + x] = GOLD[tone] + (255,)


# Two pixels of the sheet for each unit of the model.
cloth(0, 72, 22, 26, "", 1)        # upper cape, 11 x 13
cloth(24, 72, 24, 24, "torn", 2)   # lower cape, 12 x 12
metal(52, 72, 12, 8, 3)            # pauldrons
metal(66, 72, 20, 6, 4)            # laurel
for y in range(72, 78):            # leaves cut into the laurel
    for x in range(66, 86):
        if (x + (y - 72)) % 5 == 0:
            sheet[y][x] = GOLD[0] + (255,)
for y in range(20):                # the net at his belt
    for x in range(16):
        rope = (x + y) % 5 == 0 or (x - y) % 5 == 0
        sheet[72 + y][90 + x] = ((205, 176, 118) if (x + y) % 2 else (160, 128, 78)) + (255,) if rope else (0, 0, 0, 0)
write_png(ASSETS / f"textures/entity/{NEW}.png", sheet)

glow = read_png(ASSETS / f"textures/entity/{OLD}_glowmask.png")
write_png(ASSETS / f"textures/entity/{NEW}_glowmask.png",
          [[(255, 214, 90, a) if a else (0, 0, 0, 0) for r, g, b, a in row] for row in glow])


# ---------- champion model ----------
def face(u, v, w, h):
    return {"uv": [u, v], "uv_size": [w, h]}


def cube(origin, size, front, side=None, **more):
    side = side or front[:2] + (min(1, front[2]), front[3])
    top = front[:2] + (front[2], min(1, front[3]))
    return {"origin": origin, "size": size, **more, "uv": {
        "north": face(*front), "south": face(*front), "east": face(*side), "west": face(*side), "up": face(*top), "down": face(*top)}}


geo = json.loads((ASSETS / f"geo/{OLD}.geo.json").read_text(encoding="utf-8"))
geometry = geo["minecraft:geometry"][0]
geometry["description"]["identifier"] = f"geometry.{NEW}"
geometry["description"]["visible_bounds_width"] = 7
geometry["description"]["visible_bounds_height"] = 5
bones = {bone["name"]: bone for bone in geometry["bones"]}
geometry["bones"] += [
    {"name": "capa", "parent": "torso", "pivot": [0, 25, 2.6], "rotation": [6, 0, 0],
     "cubes": [cube([-5.5, 12, 2.6], [11, 13, .35], (0, 36, 11, 13))]},
    {"name": "capa_baja", "parent": "capa", "pivot": [0, 12, 2.7], "rotation": [4, 0, 0],
     "cubes": [cube([-6, .6, 2.62], [12, 11.5, .3], (12, 36, 12, 12))]},
    {"name": "red_cinto", "parent": "cadera", "pivot": [4.2, 14, 0], "rotation": [0, 0, -8],
     "cubes": [cube([3.9, 6.5, -2.2], [1.1, 7.5, 4.4], (45, 36, 4, 8), (45, 36, 6, 8)),
               cube([3.6, 7.2, -1.7], [1.7, 6, 3.4], (45, 37, 3, 7), (46, 37, 5, 7))]},
]
for name, x in (("brazo_der", -5.2), ("brazo_izq", 5.2)):
    bones[name].setdefault("cubes", []).extend([
        cube([x - 2.5, 22.2, -2.6], [5, 2.6, 5.2], (26, 36, 6, 4)),
        cube([x - 2.9, 21.3, -2.9], [5.8, 1.1, 5.8], (26, 38, 6, 1.5))])
bones["cabeza"]["cubes"].append(cube([-3.95, 32.6, -4.1], [7.9, 1.3, 8.1], (33, 36, 10, 3)))
write_json(ASSETS / f"geo/{NEW}.geo.json", geo)


# ---------- champion clips ----------
clips = json.loads((ASSETS / f"animations/{OLD}.animation.json").read_text(encoding="utf-8"))
animations = clips["animations"]


def stamp(t):
    return str(round(t, 3))


def wave(length, lean, swing, beats):
    """A loop that never jumps: whole beats per clip."""
    steps = 12
    at = lambda i, lag: math.sin(2 * math.pi * (beats * i / steps - lag))
    return ({stamp(length * i / steps): {"vector": [round(lean + swing * at(i, 0), 2), 0, round(swing * .3 * at(i, .3), 2)]} for i in range(steps + 1)},
            {stamp(length * i / steps): {"vector": [round(lean * .35 + swing * 1.3 * at(i, .2), 2), 0, 0]} for i in range(steps + 1)})


for clip, lean, swing, beats in (("idle", 1, 1.5, 1), ("walk", 13, 4, 2), ("run", 38, 6, 2)):
    body = animations[f"animation.{OLD}.{clip}"]
    upper, lower = wave(body["animation_length"], lean, swing, beats)
    body["bones"]["capa"], body["bones"]["capa_baja"] = {"rotation": upper}, {"rotation": lower}


def eased(keys, length):
    """Bakes smooth motion between a few poses, as the gladiator's own clips are baked."""
    out, times = {}, sorted(keys)
    for i in range(round(length / .05) + 1):
        t = min(length, i * .05)
        after = next((k for k in times if k >= t - 1e-6), times[-1])
        before = max((k for k in times if k <= t + 1e-6), default=times[0])
        f = 0 if after == before else (t - before) / (after - before)
        f = f * f * (3 - 2 * f)
        out[stamp(t)] = {"vector": [round(a + (b - a) * f, 2) for a, b in zip(keys[before], keys[after])]}
    return out


def clip(name, length, parts):
    animations[f"animation.{NEW}.{name}"] = {"animation_length": length, "bones": {
        bone: {"rotation": eased(keys, length)} for bone, keys in parts.items()}}


REST = {"cadera": [3, 12, 0], "torso": [5, 4, 0], "cabeza": [-5, -15, 0], "mandibula": [3, 0, 0], "brazo_der": [6, 0, 12],
        "antebrazo_der": [-36, 0, 0], "mano_der": [18, -6, 0], "brazo_izq": [-24, 0, -10], "antebrazo_izq": [-62, 0, 0],
        "capa": [1, 0, 0], "capa_baja": [0, 0, 0]}


def pose(length, **moves):
    return {bone: {0: REST[bone], **keys, length: REST[bone]} for bone, keys in moves.items()}


# Sword to the sky, a roar, then the blade beaten against the shield.
clip("taunt", 2.0, pose(2.0,
    torso={.35: [12, 10, 0], .7: [-14, -6, 0], 1.35: [-16, -6, 0], 1.65: [10, 6, 0]},
    cabeza={.35: [10, -12, 0], .7: [-26, 0, 0], 1.35: [-24, 6, 0], 1.65: [4, -8, 0]},
    mandibula={.6: [4, 0, 0], .8: [30, 0, 0], 1.0: [22, 0, 0], 1.2: [31, 0, 0], 1.45: [4, 0, 0]},
    brazo_der={.35: [22, 0, 18], .7: [-172, 0, 14], 1.35: [-168, 0, 18], 1.65: [-52, 0, -18]},
    antebrazo_der={.35: [-70, 0, 0], .7: [-8, 0, 0], 1.35: [-12, 0, 0], 1.65: [-64, 0, 0]},
    mano_der={.7: [-62, 0, 0], 1.35: [-62, 0, 0], 1.65: [0, 0, 0]},
    brazo_izq={.7: [8, 0, -46], 1.35: [10, 0, -48], 1.65: [-44, 0, 4]},
    capa={.7: [20, 0, 0], 1.35: [14, 0, 0], 1.65: [2, 0, 0]},
    capa_baja={.7: [14, 0, 0], 1.35: [8, 0, 0]}))
# The net leaves the hand at .45 s.
clip("throw", .9, pose(.9,
    cadera={.28: [0, 34, 0], .48: [6, -18, 0], .65: [6, -14, 0]},
    torso={.28: [-10, 30, -6], .48: [20, -24, 0], .65: [18, -18, 0]},
    cabeza={.28: [2, -52, 0], .48: [-14, 22, 0], .65: [-12, 16, 0]},
    brazo_der={.14: [-70, 0, 52], .28: [-150, 0, 48], .48: [-82, 0, -12], .65: [-46, 0, -20]},
    antebrazo_der={.28: [-84, 0, 0], .48: [-6, 0, 0], .65: [-14, 0, 0]},
    mano_der={.28: [-20, 0, 0], .48: [30, 0, 0]},
    brazo_izq={.28: [-58, 0, -14], .48: [10, 0, -30]},
    capa={.28: [6, 0, 6], .48: [30, 0, -6]},
    capa_baja={.48: [18, 0, 0]}))
# Two whole turns. The first and last pose match because 720 degrees is no turn at all.
spin = pose(1.2,
    torso={.25: [10, 26, 0], .85: [8, -10, 0]},
    cabeza={.25: [-6, -30, 0], .85: [-4, 0, 0]},
    mandibula={.3: [22, 0, 0], .85: [18, 0, 0]},
    brazo_der={.25: [-14, 0, 88], .85: [-14, 0, 92]},
    antebrazo_der={.25: [-10, 0, 0], .85: [-8, 0, 0]},
    mano_der={.25: [-4, -70, 0], .85: [-4, -70, 0]},
    brazo_izq={.25: [-10, 0, -58], .85: [-10, 0, -58]},
    capa={.3: [52, 0, 0], .85: [50, 0, 0]},
    capa_baja={.3: [22, 0, 0], .85: [20, 0, 0]})
spin["cadera"] = {0: [3, 12, 0], .25: [6, 52, 0], .95: [6, -680, 0], 1.2: [3, -708, 0]}
clip("spin", 1.2, spin)
write_json(ASSETS / f"animations/{NEW}.animation.json", clips)


# ---------- net ----------
ROPE = [(94, 68, 38), (146, 112, 64), (190, 156, 98), (226, 198, 142)]
tile = [[(0, 0, 0, 0)] * 32 for _ in range(32)]
for y in range(32):
    for x in range(32):
        a, b = (x + y) % 16, (x - y) % 16
        for v, along in ((a, x), (b, x)):
            if v in (0, 1, 15):
                tone = 1 if v else 2 + (along % 4 < 2)
                tile[y][x] = ROPE[tone] + (255,)
        if a in (0, 1, 15) and b in (0, 1, 15):
            tile[y][x] = ROPE[0 if (a, b) != (0, 0) else 3] + (255,)
write_png(ASSETS / "textures/entity/gladiator_net.png", tile)

# The item: a bundled net with lead weights, 16 x 16.
icon = [[(0, 0, 0, 0)] * 16 for _ in range(16)]
LEAD = [(52, 54, 66), (96, 100, 116), (158, 164, 178)]
for y in range(16):
    for x in range(16):
        # Gathered at the upper right, open toward the lower left.
        along, across = (14 - x + y) / 2 - .5, (x + y - 15) / 2 + .5
        width = 1 + max(0, along - 2) * .55
        if 1.5 <= along <= 11.5 and abs(across) <= width:
            rim = along > 10.6 or abs(across) > width - .8
            if rim or (x % 3 == 0) or (y % 3 == 0):
                shade = (3 if across < -.5 else 2) if (x + y) % 2 == 0 else 1
                icon[y][x] = ROPE[max(0, shade - (across > width * .4))] + (255,)
for x, y in ((14, 0), (13, 1), (12, 2), (14, 1), (13, 2), (15, 1), (14, 2)):
    icon[y][x] = ROPE[(x + y) % 3 + 1] + (255,)
for x, y in ((0, 9), (2, 12), (5, 14)):
    for dx, dy, tone in ((0, 0, 2), (1, 0, 1), (0, 1, 1), (1, 1, 0)):
        icon[y + dy - (y + dy > 15)][x + dx] = LEAD[tone] + (255,)
write_png(ASSETS / "textures/item/gladiator_net.png", icon)


# ---------- altar ----------
def box(low, high, texture, **turn):
    return {"from": low, "to": high, **({"rotation": turn} if turn else {}),
            "faces": {side: {"texture": texture} for side in ("north", "south", "east", "west", "up", "down")}}


def altar(lit):
    elements = [
        box([1, 0, 1], [15, 3, 15], "#base"), box([2.5, 3, 2.5], [13.5, 10, 13.5], "#side"),
        box([1.5, 10, 1.5], [14.5, 12, 14.5], "#trim"), box([1, 12, 1], [15, 14, 15], "#base"),
        box([2.6, 13.9, 2.6], [13.4, 14.1, 13.4], "#ember"),
        # The gladius: blade, edge ridge, guard, grip and pommel.
        box([6.9, 13, 7.6], [9.1, 22, 8.4], "#blade"), box([7.6, 13, 7.4], [8.4, 21.6, 8.6], "#blade"),
        box([5.2, 22, 6.9], [10.8, 23.2, 9.1], "#gold"), box([7.3, 23.2, 7.3], [8.7, 27, 8.7], "#grip"),
        box([6.8, 27, 6.8], [9.2, 29.2, 9.2], "#gold")]
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "ambientocclusion": True, "textures": {
        "particle": "minecraft:block/chiseled_sandstone", "base": "minecraft:block/sandstone_top", "side": "minecraft:block/chiseled_sandstone",
        "trim": "minecraft:block/gold_block", "gold": "minecraft:block/gold_block", "blade": "minecraft:block/iron_block",
        "grip": "minecraft:block/stripped_dark_oak_log", "ember": "minecraft:block/magma" if lit else "minecraft:block/gravel"},
        "elements": elements, "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, -2.6, 0], "scale": [.46, .46, .46]},
            "ground": {"translation": [0, 2, 0], "scale": [.25, .25, .25]},
            "fixed": {"translation": [0, -2, 0], "scale": [.45, .45, .45]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1, 0], "scale": [.32, .32, .32]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -1, 0], "scale": [.34, .34, .34]}}}


def pretty(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8", newline="\n")


for name, lit in (("coliseum_altar", True), ("coliseum_altar_resting", False)):
    model = altar(lit)
    del model["render_type"]
    pretty(ASSETS / f"models/block/{name}.json", model)
pretty(ASSETS / "blockstates/coliseum_altar.json", {"variants": {
    f"axis={axis},lit={str(lit).lower()}": {"model": "arcane_grimoires:block/coliseum_altar" + ("" if lit else "_resting"), **({"y": 90} if axis == "x" else {})}
    for axis in "xz" for lit in (True, False)}})
pretty(ASSETS / "models/item/coliseum_altar.json", {"parent": "arcane_grimoires:block/coliseum_altar"})
pretty(ASSETS / "models/item/gladiator_net.json", {"parent": "minecraft:item/handheld", "textures": {"layer0": "arcane_grimoires:item/gladiator_net"}})
pretty(ASSETS / "models/item/gladiator_champion_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})
print("ok")
