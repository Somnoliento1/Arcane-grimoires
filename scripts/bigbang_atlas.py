"""Packs the rendered Big Bang frames into the flipbook sheet of the game.

blender -b --factory-startup -P bigbang_atlas.py -- <frames folder> <output png> <columns> <cell> <frame,frame,...>

One premultiplied sheet: colour is the light the gas gives off and alpha is how much it hides, so a single
draw both glows and covers what is behind.
"""
import bpy, sys, os, zlib, struct
import numpy as np

folder, target, columns, cell, wanted = sys.argv[sys.argv.index("--") + 1:][:5]
columns, cell = int(columns), int(cell)
wanted = [int(x) for x in wanted.split(",")]


def read(frame):
    image = bpy.data.images.load(os.path.join(folder, "bang%04d.exr" % frame))
    image.colorspace_settings.name = "Non-Color"
    w, h = image.size
    data = np.empty(w * h * 4, np.float32)
    image.pixels.foreach_get(data)
    bpy.data.images.remove(image)
    a, k = data.reshape(h, w, 4)[::-1], w // cell
    return a if k == 1 else a.reshape(cell, k, cell, k, 4).mean((1, 3))


def srgb(x):
    x = np.clip(x, 0, 1)
    return np.where(x <= .0031308, x * 12.92, 1.055 * np.power(np.maximum(x, 1e-9), 1 / 2.4) - .055)


def filmic(x):
    """Bright gas rolls off towards white gold instead of clipping to one flat colour."""
    peak = x.max(-1, keepdims=True)
    hue = x / np.maximum(peak, 1e-6)
    white = np.clip((peak - 1.4) / 7, 0, 1) ** .8
    return (1 - np.exp(-peak * 1.1)) * (hue + (np.array([1, .95, .86]) - hue) * white)


def png(path, a):
    a = (np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)
    h, w, n = a.shape
    rows = a.reshape(h, -1)
    left = np.zeros_like(rows)
    left[:, n:] = rows[:, :-n]
    options = [rows, np.diff(rows, axis=0, prepend=np.zeros((1, w * n), np.uint8)), rows - left]
    best = np.stack([np.abs(o.astype(np.int8).astype(np.int16)).sum(1) for o in options]).argmin(0)
    body = np.empty((h, w * n + 1), np.uint8)
    for k, code in enumerate((0, 2, 1)):
        body[best == k, 0] = code
        body[best == k, 1:] = options[k][best == k]
    chunk = lambda k, d: struct.pack(">I", len(d)) + k + d + struct.pack(">I", zlib.crc32(k + d))
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, {3: 2, 4: 6}[n], 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(body.tobytes(), 9)) + chunk(b"IEND", b""))


rows = (len(wanted) + columns - 1) // columns
sheet = np.zeros((rows * cell, columns * cell, 4), np.float32)
spot = (np.arange(cell) + .5) / cell * 2 - 1
far = np.sqrt(spot[None] ** 2 + spot[:, None] ** 2)
# The picture is round: whatever reaches the walls of the simulation fades before the edge of the cell.
mask = np.clip((.985 - far) / .16, 0, 1)[..., None]
mask = mask * mask * (3 - 2 * mask)
for i, frame in enumerate(wanted):
    a = read(frame) * mask
    y, x = i // columns * cell, i % columns * cell
    light = srgb(filmic(np.maximum(a[..., :3], 0)))
    # Gas has to hide at least as much as it shines, or a bright sky would wash it out.
    hide = np.maximum(np.clip((a[..., 3:] - .012) / .988, 0, 1) ** .7, light.max(-1, keepdims=True) * .92) * .96
    sheet[y:y + cell, x:x + cell] = np.concatenate([light, hide], -1)
    print("cell", i, frame, "light %.2f mean %.3f alpha %.2f edge %.3f" % (a[..., :3].max(), light.mean(), a[..., 3].max(), read(frame)[:, [0, -1], 3].max()))
png(target, sheet)
sky = np.array([.10, .10, .20])
png(target.replace(".png", "_preview.png"), sheet[..., :3] + sky * (1 - sheet[..., 3:]))
print("SHEET", os.path.getsize(target))
