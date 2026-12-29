"""Packs the rendered frames into the two flipbook textures of the game (smoke and fire).

blender -b --factory-startup -P supernova_atlas.py -- <frames folder> <output prefix> <columns> <cell> <frame,frame,...>

Smoke is stored with straight alpha. Fire is stored for additive blending over black.
"""
import bpy, sys, os, zlib, struct
import numpy as np

folder, prefix, columns, cell, wanted = sys.argv[sys.argv.index("--") + 1:][:5]
columns, cell = int(columns), int(cell)
wanted = [int(x) for x in wanted.split(",")]


def read(part, frame):
    image = bpy.data.images.load(os.path.join(folder, "%s%04d.exr" % (part, frame)))
    image.colorspace_settings.name = "Non-Color"
    w, h = image.size
    data = np.empty(w * h * 4, np.float32)
    image.pixels.foreach_get(data)
    bpy.data.images.remove(image)
    return shrink(data.reshape(h, w, 4)[::-1], cell)

def shrink(a, size):
    k = a.shape[0] // size
    return a if k == 1 else a.reshape(size, k, size, k, -1).mean((1, 3))


def srgb(x):
    x = np.clip(x, 0, 1)
    return np.where(x <= .0031308, x * 12.92, 1.055 * np.power(np.maximum(x, 1e-9), 1 / 2.4) - .055)


def filmic(x):
    """Rolls the bright fire off towards pale yellow instead of clipping it to one flat color."""
    peak = x.max(-1, keepdims=True)
    mapped = 1 - np.exp(-peak * 1.15)
    hue = x / np.maximum(peak, 1e-6)
    white = np.clip((peak - 1.2) / 4.5, 0, 1) ** .8
    return mapped * (hue + (np.array([1, .93, .70]) - hue) * white)


def png(path, a):
    a = (np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)
    h, w, n = a.shape
    raw = np.zeros((h, w * n), np.int16)
    raw[:] = a.reshape(h, -1)
    up = raw.copy()
    up[1:] -= raw[:-1]
    body = np.empty((h, w * n + 1), np.uint8)
    body[:, 0] = 2
    body[:, 1:] = (up & 255).astype(np.uint8)
    chunk = lambda k, d: struct.pack(">I", len(d)) + k + d + struct.pack(">I", zlib.crc32(k + d))
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, {3: 2, 4: 6}[n], 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(body.tobytes(), 9)) + chunk(b"IEND", b""))


rows = (len(wanted) + columns - 1) // columns
smoke = np.zeros((rows * cell, columns * cell, 4), np.float32)
fire = np.zeros((rows * cell, columns * cell, 3), np.float32)
edge = np.minimum(np.arange(cell), np.arange(cell)[::-1]).astype(np.float32)
rim = np.clip(edge / (cell * .045), 0, 1)
mask = np.minimum(rim[None, :], np.where(np.arange(cell)[:, None] > cell / 2, 1 if "hero" in prefix else rim[:, None], rim[:, None]))[..., None]
mask = mask * mask * (3 - 2 * mask)
mask[[0, -1]] = 0
for i, frame in enumerate(wanted):
    day = read("smoke", frame)
    alpha, lit, glow = day[..., 3:] * mask, day[..., :3] * mask, read("fire", frame)[..., :3] * mask
    y, x = i // columns * cell, i % columns * cell
    color = srgb(np.where(alpha > .002, lit / np.maximum(alpha, .002), 0)
                 # Gray smoke under orange light turns pink, so burning smoke goes dark.
                 / (1 + 9 * glow.max(-1, keepdims=True)))
    smoke[y:y + cell, x:x + cell] = np.concatenate([color, alpha], -1)
    fire[y:y + cell, x:x + cell] = srgb(filmic(np.maximum(glow, 0)))
    print("cell", i, frame, "smoke %.2f alpha %.2f fire %.2f" % (color.max(), alpha.max(), glow.max()))
smoke[smoke[..., 3] < 1 / 255] = 0
png(prefix + "_smoke.png", smoke)
png(prefix + "_fire.png", fire)
sky = np.array([.45, .62, .85])
preview = smoke[..., :3] * smoke[..., 3:] + sky * (1 - smoke[..., 3:]) + fire
png(prefix + "_preview.png", preview)
