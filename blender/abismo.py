"""Leviathan and surfboard of Mareas Abisales, modelled in Blender and exported for the game.

    python blender/abismo.py [--blend folder] [--preview folder] [leviatan] [tabla]

Writes assets/arcane_grimoires/abyss/<name>.json: eight numbers for each corner (position, normal and texture) of the quads
of every part. The board is 2 long, looks along +z and has its deck above. The head measures 1 from the neck (z = 0) to the snout (z = 1), looks
along +z, has +y above and +x at its left. The body, the fins of the back and the whiskers are drawn by the game along the
path that the leviathan swims (AbyssLife.java), because they change on every frame.
"""
import argparse
import json
import math
import pathlib
import sys

import bpy
from mathutils import Vector

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/arcane_grimoires/abyss"
# z, half width, top, bottom
SKULL = [(-.02, .175, .17, -.17), (.08, .205, .20, -.165), (.20, .235, .225, -.10), (.30, .245, .225, -.062), (.40, .215, .185, -.052),
         (.52, .160, .135, -.050), (.66, .128, .108, -.050), (.80, .122, .104, -.052), (.90, .108, .098, -.058), (.97, .072, .068, -.062), (1.0, .030, .030, -.050)]
JAW = [(.10, .170, -.045, -.165), (.20, .200, -.060, -.185), (.34, .188, -.068, -.175), (.50, .138, -.070, -.150), (.66, .110, -.070, -.132),
       (.80, .100, -.070, -.128), (.90, .074, -.070, -.122), (.955, .030, -.078, -.108)]


def blender(p):
    """x left, y up, z ahead, seen from Blender's axes (z up)."""
    return Vector((p[0], -p[2], p[1]))


def game(p):
    return p.x, p.z, -p.y


def obj(name, verts, faces, kind, uv=None):
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata([blender(v) for v in verts], [], faces)
    if uv:
        layer = mesh.uv_layers.new(name="uv")
        for loop in mesh.loops:
            layer.data[loop.index].uv = uv[loop.vertex_index]
    thing = bpy.data.objects.new(name, mesh)
    thing["kind"] = kind
    bpy.context.scene.collection.objects.link(thing)
    for polygon in mesh.polygons:
        polygon.use_smooth = True
    return thing


def loft(name, stations, kind, square, bump=None):
    """Rings along the head. A higher `square` gives flatter sides."""
    sides, verts, faces = 16, [], []
    for z, wide, top, low in stations:
        middle, tall = (top + low) / 2, (top - low) / 2
        for i in range(sides):
            a = i * 2 * math.pi / sides
            c, s = math.cos(a), math.sin(a)
            p = [math.copysign(abs(c) ** (2 / square), c) * wide, middle + math.copysign(abs(s) ** (2 / square), s) * tall, z]
            verts.append(bump(p) if bump else p)
    for j in range(len(stations) - 1):
        for i in range(sides):
            k = (i + 1) % sides
            faces.append((j * sides + i, j * sides + k, (j + 1) * sides + k, (j + 1) * sides + i))
    last = (len(stations) - 1) * sides
    faces.append(tuple(range(last, last + sides)))
    faces.append(tuple(reversed(range(sides))))
    thing = obj(name, verts, faces, kind)
    thing.modifiers.new("smooth", "SUBSURF").levels = 1
    return thing


def features(p):
    """Brow, eye sockets, nostrils and the ridge of the snout."""
    x, y, z = p
    def near(cx, cy, cz, size):
        return math.exp(-((abs(x) - cx) ** 2 + (y - cy) ** 2 + (z - cz) ** 2) / size ** 2)
    side = math.copysign(1, x) if abs(x) > 1e-6 else 0
    brow, socket, nose = near(.15, .20, .33, .085), near(.215, .09, .42, .06), near(.06, .09, .88, .05)
    ridge = math.exp(-(x / .035) ** 2) * (1 if y > .05 else 0) * max(0, min(1, (z - .3) * 4)) * max(0, min(1, (.95 - z) * 5))
    return [x + side * (.040 * brow - .045 * socket + .012 * nose), y + .055 * brow + .030 * nose + .022 * ridge, z + .02 * brow]


def bezier(points, t):
    a, b, c, d = (Vector(p) for p in points)
    return a * (1 - t) ** 3 + b * 3 * t * (1 - t) ** 2 + c * 3 * t * t * (1 - t) + d * t ** 3


def horn(name, points, thick, sides=6, rings=10):
    verts, faces = [], []
    for j in range(rings + 1):
        t = j / rings
        at = bezier(points, t)
        axis = (bezier(points, min(1, t + .02)) - bezier(points, max(0, t - .02))).normalized()
        u = axis.cross(Vector((0, 1, .01))).normalized()
        v = axis.cross(u)
        r = thick * (1 - t) ** .8 * (1 + .10 * math.sin(t * 40)) + .002
        for i in range(sides):
            a = i * 2 * math.pi / sides
            verts.append(at + u * math.cos(a) * r + v * math.sin(a) * r)
    for j in range(rings):
        for i in range(sides):
            k = (i + 1) % sides
            faces.append((j * sides + i, j * sides + k, (j + 1) * sides + k, (j + 1) * sides + i))
    return obj(name, verts, faces, "horn")


def fan(name, root, spread, length, rays, lean, side):
    """A membrane between rays, like the fin of a lionfish. v = 0 at its root."""
    steps, between = 6, 4
    verts, faces, uv = [], [], []
    columns = (rays - 1) * between
    for j in range(steps + 1):
        v = j / steps
        for i in range(columns + 1):
            u = i / columns
            a = spread[0] + (spread[1] - spread[0]) * u
            hollow = math.sin(math.pi * (i % between) / between)
            reach = length * (.62 + .38 * math.sin(math.pi * (u * .8 + .16))) * (1 - .20 * hollow * v)
            out = Vector((side * math.cos(a) * math.cos(lean), math.sin(a), -math.sin(lean) * (1.2 - .3 * abs(math.sin(a)))))
            at = Vector(root) + Vector((0, .13 * (u - .5) * -2 * math.copysign(1, spread[0] - spread[1]), 0)) + out * reach * v
            at.z -= .16 * v * v * length
            at.x += side * .035 * hollow * v
            verts.append(at)
            uv.append((u * (rays - 1), v))
    for j in range(steps):
        for i in range(columns):
            a = j * (columns + 1) + i
            faces.append((a, a + 1, a + columns + 2, a + columns + 1))
    return obj(name, verts, faces, "fin", uv)


def teeth(name, stations, inset, down, kind):
    """Along both sides of a jaw, longer towards the front."""
    verts, faces = [], []
    def width(z):
        for (za, wa, *_), (zb, wb, *_) in zip(stations, stations[1:]):
            if za <= z <= zb:
                return wa + (wb - wa) * (z - za) / (zb - za)
        return stations[-1][1]
    for n in range(10):
        z = .36 + .058 * n + (.03 if down < 0 else 0)
        if z > .93:
            continue
        size = .030 + (.030 if n in (7, 8) else .016 if n == 4 else 0) + .010 * (n % 2)
        for side in (-1, 1):
            x, y = side * (width(z) - inset), inset_y[kind]
            base = len(verts)
            for dx, dz in ((-.010, -.012), (.010, -.012), (.010, .012), (-.010, .012)):
                verts.append((x + dx, y, z + dz))
            verts.append((x - side * .004, y + down * size, z - .008))
            faces += [(base, base + 1, base + 4), (base + 1, base + 2, base + 4), (base + 2, base + 3, base + 4), (base + 3, base, base + 4)]
    return obj(name, verts, faces, kind)


inset_y = {"tooth": -.045, "jaw_tooth": -.075}


def board():
    """Sharp nose, swallow tail, a raised spine and three fins like blades."""
    def outline(t):  # half width from the tail (0) to the nose (1)
        return .29 * (math.sin(math.pi * min(1, .20 + .80 * t)) ** .62) * (1 - .30 * max(0, t - .55) / .45) + .004
    def rocker(t):
        return .20 * max(0, (t - .55) / .45) ** 2.2 + .05 * max(0, (.22 - t) / .22) ** 2
    rows, half = 26, 6
    for name, up in (("cubierta", 1), ("fondo", -1)):
        verts, faces, uv = [], [], []
        for j in range(rows + 1):
            t = j / rows
            for i in range(-half, half + 1):
                x = i / half
                notch = .16 * (1 - abs(x)) * max(0, 1 - t * 6)
                thick = .052 * (1 - abs(x) ** 2.6) * min(1, (1.02 - t) * 5) * min(1, .45 + t * 4)
                spine = .020 * math.exp(-(x / .13) ** 2) * min(1, (1 - t) * 4) if up > 0 else 0
                verts.append((x * outline(t), rocker(t) + up * (thick + spine), -1 + 2 * t + notch))
                uv.append((x * .5 + .5, t))
        for j in range(rows):
            for i in range(half * 2):
                a = j * (half * 2 + 1) + i
                quad = (a, a + 1, a + half * 2 + 2, a + half * 2 + 1)
                faces.append(quad if up > 0 else quad[::-1])
        obj(name, verts, faces, "deck" if up > 0 else "hull", uv)
    # A line of light around the edge.
    verts, faces, uv = [], [], []
    for side in (-1, 1):
        base = len(verts)
        for j in range(rows + 1):
            t = j / rows
            for k, (wide, y) in enumerate(((.93, .030), (1.05, .012), (1.05, -.012), (.93, -.030))):
                verts.append((side * outline(t) * wide, rocker(t) + y, -1.0 + 2.02 * t))
                uv.append((t * 6, k / 3))
        for j in range(rows):
            for k in range(3):
                a = base + j * 4 + k
                faces.append((a, a + 1, a + 5, a + 4))
    obj("canto", verts, faces, "rail", uv)
    for name, x, z, size in (("quilla", 0, -.74, 1.0), ("quilla izquierda", .15, -.52, .72), ("quilla derecha", -.15, -.52, .72)):
        verts, faces = [], []
        for thick in (-.012, .012):
            for j in range(6):
                t = j / 5
                for edge in (0, 1):
                    chord = (.20 * (1 - t) ** .7 + .012) * size
                    verts.append((x * (1 + .35 * t) + thick * (1 - t), -.03 - .20 * t * size, z - .15 * t * t * size + (chord if edge else 0) - .04))
        for s in (0, 12):
            for j in range(5):
                a = s + j * 2
                faces.append((a, a + 1, a + 3, a + 2))
        obj(name, verts, faces, "blade")


def leviathan():
    loft("craneo", SKULL, "skull", 2.35, features)
    loft("mandibula", JAW, "jaw", 2.3)
    teeth("colmillos", SKULL, .022, -1, "tooth")
    teeth("colmillos de abajo", JAW, .020, 1, "jaw_tooth")
    for side, name in ((1, "izquierda"), (-1, "derecha")):
        horn(f"cuerno {name}", ((side * .13, .20, .22), (side * .20, .36, .10), (side * .34, .46, -.12), (side * .30, .60, -.46)), .042)
        horn(f"punta {name}", ((side * .235, .365, .02), (side * .33, .40, .0), (side * .42, .40, -.08), (side * .47, .47, -.20)), .022, rings=6)
        horn(f"ceja {name}", ((side * .17, .215, .36), (side * .235, .27, .30), (side * .28, .28, .18), (side * .31, .33, .06)), .020, rings=6)
        horn(f"menton {name}", ((side * .06, -.12, .82), (side * .07, -.17, .80), (side * .075, -.20, .74), (side * .07, -.21, .66)), .014, rings=5).__setitem__("kind", "jaw_horn")
        fan(f"aleta {name}", (side * .19, .0, .10), (1.15, -1.05), .52, 7, .85, side)
        eye = [(side * (.196 + .020 * math.cos(b)), .098 + .030 * math.sin(b) * math.sin(a), .425 + .040 * math.sin(b) * math.cos(a)) for b in (0, .8, 1.57) for a in [k * math.pi / 4 for k in range(8)]]
        faces = [(j * 8 + i, j * 8 + (i + 1) % 8, (j + 1) * 8 + (i + 1) % 8, (j + 1) * 8 + i) for j in range(2) for i in range(8)]
        obj(f"ojo {name}", eye, faces, "eye")


def export(name):
    parts = {}
    graph = bpy.context.evaluated_depsgraph_get()
    for thing in bpy.context.scene.objects:
        if "kind" not in thing:
            continue
        mesh = thing.evaluated_get(graph).to_mesh()
        layer = mesh.uv_layers.active
        out = parts.setdefault(thing["kind"], [])
        for polygon in mesh.polygons:
            loops = list(polygon.loop_indices)
            fans = [loops] if len(loops) == 4 else [[loops[0], loops[i], loops[i + 1], loops[i + 1]] for i in range(1, len(loops) - 1)]
            for quad in fans:
                for k in quad:
                    vertex = mesh.vertices[mesh.loops[k].vertex_index]
                    u, v = layer.data[k].uv if layer else (0, 0)
                    out += [round(c, 4) + 0 for c in (*game(vertex.co), *game(vertex.normal), u, v)]
    OUT.mkdir(parents=True, exist_ok=True)
    file = OUT / f"{name}.json"
    file.write_text(json.dumps(parts, separators=(",", ":")) + "\n", encoding="utf-8")
    print(name, {k: len(v) // 32 for k, v in parts.items()}, file.stat().st_size // 1024, "KB")


def preview(path):
    from PIL import Image
    colors = {"skull": (.05, .35, .5), "jaw": (.05, .28, .42), "horn": (.7, .95, .95), "jaw_horn": (.7, .95, .95), "tooth": (.95, 1, 1), "jaw_tooth": (.95, 1, 1), "eye": (.2, 1, .8), "fin": (.25, .75, .85),
              "deck": (.05, .3, .45), "hull": (.03, .15, .3), "rail": (.3, 1, .85), "blade": (.3, .8, .9)}
    scene = bpy.context.scene
    for thing in scene.objects:
        thing.color = (*colors[thing["kind"]], 1)
    camera = bpy.data.objects.new("camera", bpy.data.cameras.new("camera"))
    scene.collection.objects.link(camera)
    scene.camera = camera
    scene.render.engine = "BLENDER_WORKBENCH"
    scene.display.shading.color_type = "OBJECT"
    scene.display.shading.show_cavity = True
    scene.render.resolution_x, scene.render.resolution_y = 520, 420
    shots = []
    for spot in ((2.0, .5, 2.0), (2.6, .2, .3), (.2, .35, 2.7), (.6, 2.4, 1.2)) if "craneo" in bpy.data.objects else ((2.2, 1.2, 2.0), (3, .1, 0), (0, 3.2, .01), (1.6, -1.6, -2)):
        camera.location = blender(spot)
        camera.rotation_euler = (blender((0, .08, .25 if "craneo" in bpy.data.objects else 0)) - camera.location).to_track_quat("-Z", "Y").to_euler()
        scene.render.filepath = "/tmp/leviatan.png"
        bpy.ops.render.render(write_still=True)
        shots.append(Image.open("/tmp/leviatan.png").convert("RGB").copy())
    sheet = Image.new("RGB", (1040, 840))
    for i, shot in enumerate(shots):
        sheet.paste(shot, (i % 2 * 520, i // 2 * 420))
    sheet.save(path)


MODELS = {"leviatan": leviathan, "tabla": board}

if __name__ == "__main__":
    options = argparse.ArgumentParser()
    options.add_argument("--blend")
    options.add_argument("--preview")
    options.add_argument("names", nargs="*")
    options = options.parse_args(sys.argv[1:])
    for name in options.names or MODELS:
        bpy.ops.wm.read_factory_settings(use_empty=True)
        MODELS[name]()
        export(name)
        if options.blend:
            bpy.ops.wm.save_as_mainfile(filepath=str(pathlib.Path(options.blend).resolve() / f"{name}.blend"), compress=True)
        if options.preview:
            preview(str(pathlib.Path(options.preview) / f"{name}.png"))
