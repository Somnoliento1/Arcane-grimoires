"""Stacks the mushroom cloud and the loose burst into the sheets read by NovaFlipbook.

blender -b --factory-startup -P supernova_merge.py -- <work folder> <textures/effect folder>
"""
import bpy, sys, os, struct, zlib
import numpy as np

work, target = sys.argv[sys.argv.index("--") + 1:][:2]


def read(name):
    raw = open(os.path.join(work, name), "rb").read()
    w, h, _, kind = struct.unpack(">IIBB", raw[16:26])
    n, at, body = {2: 3, 6: 4}[kind], 8, b""
    while at < len(raw):
        size = struct.unpack(">I", raw[at:at + 4])[0]
        if raw[at + 4:at + 8] == b"IDAT":
            body += raw[at + 8:at + 8 + size]
        at += size + 12
    rows = np.frombuffer(zlib.decompress(body), np.uint8).reshape(h, w * n + 1)[:, 1:]
    return np.cumsum(rows, 0, dtype=np.uint8).reshape(h, w, n)


def write(path, a):
    h, w, n = a.shape
    rows = a.reshape(h, -1)
    options = [rows, np.diff(rows, axis=0, prepend=np.zeros((1, w * n), np.uint8))]
    left = np.zeros_like(rows)
    left[:, n:] = rows[:, :-n]
    options.append(rows - left)
    cost = np.stack([np.abs(o.astype(np.int8).astype(np.int16)).sum(1) for o in options])
    best = cost.argmin(0)
    body = np.empty((h, w * n + 1), np.uint8)
    for k, code in enumerate((0, 2, 1)):
        body[best == k, 0] = code
        body[best == k, 1:] = options[k][best == k]
    chunk = lambda k, d: struct.pack(">I", len(d)) + k + d + struct.pack(">I", zlib.crc32(k + d))
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, {3: 2, 4: 6}[n], 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(body.tobytes(), 9)) + chunk(b"IEND", b""))


for part in ("smoke", "fire"):
    cloud, burst = read("hero_%s.png" % part), read("burst_%s.png" % part)
    assert cloud.shape[:2] == (3072, 3072) and burst.shape[:2] == (576, 3072), (cloud.shape, burst.shape)
    path = os.path.join(target, "supernova_%s.png" % part)
    write(path, np.concatenate([cloud, burst]))
    print("SHEET", path, os.path.getsize(path))
