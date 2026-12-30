"""Leviathan and surfboard of Mareas Abisales, built in Blender out of boxes like the mobs of the game, and exported for it.

    python blender/abismo.py [--blend folder] [--preview folder] [leviatan] [tabla]

Writes assets/arcane_grimoires/abyss/<name>.json, eight numbers for each corner (position, normal and texture) of the quads
of every part, and textures/entity/<name>.png, where every face of every box has its own pixels, one for each unit.
Measures are in pixels: x is the left, y the top and z the front. The head is 40 long, from the neck (z = 0) to the snout,
and the board 40, with its middle at 0. In the files both measure 1 and 2. The game puts one segment of the body behind the
other along the path that the leviathan swims (Leviathan.java).
"""
import argparse
import json
import math
import pathlib
import sys

import bpy
import numpy as np
from mathutils import Euler, Matrix, Vector

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/arcane_grimoires"
HIDE = (0x0C1F4C, 0x112A62, 0x17387C, 0x1E4896, 0x2A5DB2)
BELLY = (0x5FA3BF, 0x7FBFD0, 0x9ED6DD, 0xBCE8E8)
BONE = (0xA9B6A8, 0xC8D3C2, 0xDEE7D5, 0xF1F6E8)
MOUTH = (0x31103A, 0x451747, 0x5C2256)
WEB = (0x17618F, 0x1F7FAE, 0x2A9CC4)
GLOW = (0x2FD6BE, 0x74FFE6, 0xD9FFF8)
DECK = (0x1C4A55, 0x245B64, 0x2F7074, 0x3E8784)
HULL = (0x10293B, 0x17394C, 0x1F4A5C)


class Sheet:
    """The texture of a model. Every face gets a place of its own, row after row."""

    def __init__(self, wide, tall):
        self.pixels = np.zeros((tall, wide, 4), np.uint8)
        self.x = self.y = self.row = 0

    def place(self, picture):
        tall, wide = picture.shape[:2]
        if self.x + wide > self.pixels.shape[1]:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        if self.y + tall > self.pixels.shape[0]:
            raise SystemExit("the sheet is full")
        x, y = self.x, self.y
        self.pixels[y:y + tall, x:x + wide] = picture
        self.x, self.row = x + wide, max(self.row, tall)
        h, w = self.pixels.shape[:2]
        return x / w, 1 - (y + tall) / h, (x + wide) / w, 1 - y / h


sheet = None
rng = None
scale = 40


def paint(tones, colors):
    """From the number of a tone to its colour."""
    table = np.array([[c >> 16 & 255, c >> 8 & 255, c & 255, 255] for c in colors], np.uint8)
    return table[np.clip(np.round(tones), 0, len(colors) - 1).astype(int)]


def grain(w, h, amount=.6):
    return (rng.random((h, w)) - .5) * 2 * amount


def framed(tones):
    """A darker line under and a lighter one over, as in the textures of the game."""
    if tones.shape[0] > 2:
        tones[0] += .6
        tones[-1] -= .8
    return tones


def hide(face, w, h):
    y, x = np.mgrid[0:h, 0:w]
    if face == "bottom":
        return paint(1.6 - (y % 4 == 3) * 1.4 + grain(w, h, .5) - (np.minimum(x, w - 1 - x) == 0) * .8, BELLY)
    # Scales: a dark pixel at the corner of each one, in staggered rows.
    scales = ((x + (y // 3 % 2) * 2) % 4 == 0) & (y % 3 == 2)
    tones = 2 + grain(w, h, .7) - scales * 1.3
    if face == "top":
        tones -= .8 - (abs(x - (w - 1) / 2) > w * .36) * .8
        return paint(tones, HIDE)
    picture = paint(framed(tones + .7 * (y / max(1, h - 1))), HIDE)
    if h >= 8 and face != "front":
        # The belly comes up in teeth.
        low = y >= h - 2 - (x // 2 % 2)
        picture[low] = paint(1 + grain(w, h, .7), BELLY)[low]
    return picture


def bone(face, w, h):
    y, x = np.mgrid[0:h, 0:w]
    return paint(1.9 + grain(w, h, .6) - (y % 3 == 2) * .9, BONE)


def tooth(face, w, h):
    return paint(2.6 + grain(w, h, .5), BONE)


def mouth(face, w, h):
    return paint(1 + grain(w, h, .8), MOUTH)


def dark(face, w, h):
    return paint(.5 + grain(w, h, .6), HIDE)


def eye(face, w, h):
    y, x = np.mgrid[0:h, 0:w]
    tones = 1 + (y < h / 2) * 1.0
    picture = paint(tones + 0 * x, GLOW)
    if w >= 4:
        picture[:, w // 2 - 1:w // 2 + 1] = (8, 20, 40, 255)
    return picture


def glow(face, w, h):
    return paint(1 + grain(w, h, .9), GLOW)


def web(face, w, h):
    """A membrane between rays that end in points. It hangs from the top of its picture."""
    y, x = np.mgrid[0:h, 0:w]
    ray = x % 5 == 0
    picture = paint(1 + grain(w, h, .6) + (y < 2) * -1, WEB)
    picture[ray] = paint(1.4 + grain(w, h, .5), BELLY)[ray]
    picture[..., 3] = np.where(ray, 255, 225)
    end = h - np.where(ray, 0, np.array([0, 2, 4, 4, 2])[x % 5]) - (abs(x - w * .35) / w * h * .5).astype(int)
    picture[y >= end] = 0
    return picture


def deck(face, w, h):
    y, x = np.mgrid[0:h, 0:w]
    return paint(1.7 + grain(w, h, .6) - (y % 6 == 0) * 1.1 - ((x == w // 2) & (y % 12 < 6)) * .8 + (x == 0) * .8, DECK)


def hull(face, w, h):
    return paint(framed(1.2 + grain(w, h, .7)), HULL)


def rune(face, w, h):
    """The circle of the grimoire and a line of signs, one pixel wide."""
    signs = ["...##...", "..#..#..", ".#....#.", "#..##..#", "#..##..#", ".#....#.", "..#..#..", "...##...", "........", "...#....", "..###...", "...#....", "........", "..#.#...", "...#....", "..#.#..."]
    picture = np.zeros((h, w, 4), np.uint8)
    light = paint(1.4 + grain(w, h, .8), GLOW)
    for y in range(h):
        for x in range(w):
            if signs[y % 16][x % 8] == "#":
                picture[y, x] = light[y, x]
    return picture


def blender(p):
    """x left, y up, z ahead, seen from Blender's axes (z up)."""
    return Vector((p[0], -p[2], p[1]))


def game(p):
    return p.x, p.z, -p.y


def mesh(name, kind, faces):
    """@param faces four corners each, against the clock from outside, and the place of their picture"""
    verts, index, uv = [], [], []
    for corners, (u0, v0, u1, v1) in faces:
        index.append(tuple(range(len(verts), len(verts) + 4)))
        verts += [blender(Vector(c) / scale) for c in corners]
        uv += [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
    data = bpy.data.meshes.new(name)
    data.from_pydata(verts, [], index)
    layer = data.uv_layers.new(name="uv")
    for loop in data.loops:
        layer.data[loop.index].uv = uv[loop.vertex_index]
    thing = bpy.data.objects.new(name, data)
    thing["kind"] = kind
    bpy.context.scene.collection.objects.link(thing)
    return thing


def turned(pivot=(0, 0, 0), turn=(0, 0, 0), inside=None):
    """A place from where boxes are measured, turned around x, y and z in degrees."""
    here = Matrix.Translation(Vector(pivot)) @ Euler([math.radians(a) for a in turn]).to_matrix().to_4x4()
    return inside @ here if inside else here


def spread(at, along, out):
    """For a plane whose root runs from a point to one side and that grows to another."""
    x, y = Vector(along).normalized(), -Vector(out).normalized()
    z = x.cross(y).normalized()
    return Matrix.Translation(Vector(at)) @ Matrix((x, y, z)).transposed().to_4x4()


HERE = Matrix.Identity(4)


def box(name, kind, low, high, skin, place=HERE, skins=None):
    """@param skins other materials for some of its faces"""
    (x0, y0, z0), (x1, y1, z1) = low, high
    sides = {
        "front": ((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)), "back": ((x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)),
        "left": ((x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)), "right": ((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)),
        "top": ((x1, y1, z0), (x0, y1, z0), (x0, y1, z1), (x1, y1, z1)), "bottom": ((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)),
    }
    faces = []
    for side, corners in sides.items():
        a, b, _, d = (Vector(c) for c in corners)
        w, h = max(1, math.ceil((b - a).length - .01)), max(1, math.ceil((d - a).length - .01))
        picture = (skins or {}).get(side, skin)(side, w, h)
        faces.append(([place @ Vector(c) for c in corners], sheet.place(picture)))
    return mesh(name, kind, faces)


def plane(name, kind, wide, tall, skin, place):
    """A sheet without thickness that hangs down from its place: x to the sides, y to minus `tall`."""
    corners = ((0, -tall, 0), (wide, -tall, 0), (wide, 0, 0), (0, 0, 0))
    return mesh(name, kind, [([place @ Vector(c) for c in corners], sheet.place(skin("front", wide, tall)))])


def horn(name, kind, place, pieces, bend):
    """Boxes one after the other, thinner and more turned each time. They grow along z."""
    for i, (thick, long) in enumerate(pieces):
        box(f"{name} {i + 1}", kind, (-thick / 2, -thick / 2, 0), (thick / 2, thick / 2, long), bone, place)
        place = turned((0, 0, long - .8), bend, place)


def leviathan():
    box("craneo", "skull", (-9, -1, -1), (9, 9, 16), hide, skins={"bottom": mouth, "back": dark})
    box("frente", "skull", (-6, 9, 1), (6, 11, 13), hide)
    box("hocico", "skull", (-6, -1, 16), (6, 6, 35), hide, skins={"bottom": mouth})
    box("trompa", "skull", (-5, 0, 35), (5, 5, 40), hide, skins={"bottom": mouth})
    box("lomo del hocico", "skull", (-1.5, 6, 16), (1.5, 8, 28), hide)
    box("mandibula", "jaw", (-8, -7, 3), (8, -2, 16), hide, skins={"top": mouth, "back": dark})
    box("menton", "jaw", (-5, -6, 16), (5, -2, 34), hide, skins={"top": mouth})
    box("barba", "jaw", (-1, -10, 27), (1, -6, 31), bone)
    for side, name in ((1, "izquierdo"), (-1, "derecho")):
        def span(a, b):
            return (a, b) if side > 0 else (-b, -a)
        def across(kind, low, high, skin, label, place=HERE, **more):
            x0, x1 = span(low[0], high[0])
            return box(f"{label} {name}", kind, (x0, *low[1:]), (x1, *high[1:]), skin, place, **more)
        across("skull", (3, 6, 31), (5, 8, 35), hide, "orificio")
        across("skull", (5, 7, 8), (10, 10, 17), hide, "ceja", turned((0, 0, 0), (4, 0, 0)))
        across("eye", (8.4, 4, 10), (9.4, 7, 15), eye, "ojo")
        for i, z in enumerate((17.5, 21.5, 25.5, 29.5)):
            across("tooth", (4.2, -3 - i % 2, z), (5.7, -1, z + 1.6), tooth, f"diente {i}")
            across("jaw_tooth", (3.2, -2, z + 1.9), (4.6, .5 + i % 2, z + 3.4), tooth, f"diente de abajo {i}")
        across("tooth", (3, -5, 36.4), (4.8, 0, 38.4), tooth, "colmillo")
        horn(f"cuerno {name}", "horn", turned((side * 6, 9, 3), (-28, 180 - side * 22, 0)), ((4, 9), (3, 8), (2, 7)), (-20, side * 6, 0))
        horn(f"cuerno bajo {name}", "horn", turned((side * 8.5, 2, 2), (-4, 180 - side * 42, 0)), ((3, 6), (2, 6)), (-14, side * 18, 0))
        plane(f"aleta {name}", "skull_fin", 16, 15, web, spread((side * 9, 9, 3), (0, -1, 0), (side * .72, .1, -.70)))
    # One link of the body, with its middle at 0 and its front at z = 0, and what grows from it.
    box("segmento", "segment", (-9, -9, -13), (9, 9, 0), hide, skins={"back": dark, "front": dark})
    box("union", "segment", (-7, -7, -17), (7, 7, -13), dark)
    box("vientre", "segment", (-6, -10, -12), (6, -9, -1), hide, skins={s: (lambda f, w, h: paint(1 + grain(w, h, .6), BELLY)) for s in ("front", "back", "left", "right")})
    box("espina", "spike", (-1, 9, -11), (1, 14, -4), bone)
    box("punta de la espina", "spike", (-1, 14, -12), (1, 17, -8), bone)
    for side in (-1, 1):
        for z in (-4, -9):
            box(f"luz {side} {z}", "light", (side * 9.2 - .4, 1, z - 1), (side * 9.2 + .4, 3, z + 1), glow)
    # Fins open to the left (x) from 0; the game mirrors them.
    plane("aleta", "fin", 20, 18, web, spread((0, 0, 4), (0, 0, -1), (1, 0, -.35)))
    box("borde de la aleta", "fin", (0, -1, -1), (19, 1, 1), bone, turned((0, 0, 4), (0, 19, 0)))
    box("cola", "tail", (-4, -4, -12), (4, 4, 0), hide, skins={"back": dark})
    for side, name in ((1, "de arriba"), (-1, "de abajo")):
        plane(f"cola {name}", "tail", 24, 20, web, spread((0, side * 3, 0), (0, side * .15, -1), (0, side, -.9)))


def board():
    global scale
    scale = 20
    box("tabla", "board", (-5, -1, -14), (5, 1, 9), hull, skins={"top": deck})
    box("punta 1", "board", (-4, -.5, 9), (4, 1.5, 13), hull, skins={"top": deck})
    box("punta 2", "board", (-3, .5, 13), (3, 2.5, 17), hull, skins={"top": deck})
    box("punta 3", "board", (-1.5, 1.5, 17), (1.5, 3.5, 20), hull, skins={"top": deck})
    box("cola", "board", (-4, -.5, -17), (4, 1.5, -14), hull, skins={"top": deck})
    for side in (-1, 1):
        x = side * 2.5
        box(f"horquilla {side}", "board", (x - 1.5, 0, -20), (x + 1.5, 2, -17), hull, skins={"top": deck})
        box(f"canto {side}", "rail", (side * 5 - .5, -.5, -12), (side * 5 + .5, .5, 7), glow)
        box(f"quilla {side}", "board", (side * 3 - .5, -4, -13), (side * 3 + .5, -1, -9), bone)
    box("quilla", "board", (-.5, -5, -17), (.5, -.5, -12), bone)
    plane("runas", "rail", 8, 16, rune, turned((-4, 1.12, -8), (-90, 0, 0)))


def export(name):
    parts = {}
    graph = bpy.context.evaluated_depsgraph_get()
    for thing in bpy.context.scene.objects:
        if "kind" not in thing:
            continue
        shape = thing.evaluated_get(graph).to_mesh()
        layer = shape.uv_layers.active
        out = parts.setdefault(thing["kind"], [])
        for polygon in shape.polygons:
            for k in polygon.loop_indices:
                u, v = layer.data[k].uv
                out += [round(c, 4) + 0 for c in (*game(shape.vertices[shape.loops[k].vertex_index].co), *game(polygon.normal), u, 1 - v)]
    file = ASSETS / f"abyss/{name}.json"
    file.write_text(json.dumps(parts, separators=(",", ":")) + "\n", encoding="utf-8")
    print(name, {k: len(v) // 32 for k, v in parts.items()}, file.stat().st_size // 1024, "KB")


def picture(name):
    from PIL import Image
    used = sheet.y + sheet.row
    print(name, "rows used", used, "of", sheet.pixels.shape[0])
    path = ASSETS / f"textures/entity/{name}.png"
    Image.fromarray(sheet.pixels, "RGBA").save(path, optimize=True)
    return path


def preview(name, texture, path):
    from PIL import Image
    material = bpy.data.materials.new("piel")
    material.use_nodes = True
    node = material.node_tree.nodes.new("ShaderNodeTexImage")
    node.image = bpy.data.images.load(str(texture))
    node.interpolation = "Closest"
    material.node_tree.nodes.active = node
    scene = bpy.context.scene
    links = [thing for thing in scene.objects if "kind" in thing]
    for thing in links:
        thing.data.materials.append(material)
        if name == "leviatan" and thing["kind"] in ("segment", "spike", "light"):
            thing.location = blender((0, 0, 0))
            for i in range(1, 3):
                copy = thing.copy()
                copy.location = blender((0, 0, -16 * i / scale))
                scene.collection.objects.link(copy)
        elif thing["kind"] == "fin":
            thing.location = blender((9 / scale, -4 / scale, -20 / scale))
        elif thing["kind"] == "tail":
            thing.location = blender((0, 0, -48 / scale))
    camera = bpy.data.objects.new("camera", bpy.data.cameras.new("camera"))
    scene.collection.objects.link(camera)
    scene.camera = camera
    scene.render.engine = "BLENDER_WORKBENCH"
    scene.display.shading.color_type = "TEXTURE"
    scene.display.render_aa = "OFF"
    scene.render.resolution_x, scene.render.resolution_y = 640, 520
    shots = []
    head = name == "leviatan"
    for spot in ((2.2, 1.0, 2.4), (3.6, .3, -.2), (.3, .2, 3.0), (-1.4, 3.2, .6)) if head else ((2.2, 1.6, 2.0), (3, .1, 0), (0, 3.2, .01), (1.6, -1.6, -2)):
        camera.location = blender(spot)
        camera.rotation_euler = (blender((0, .0, -.1 if head else 0)) - camera.location).to_track_quat("-Z", "Y").to_euler()
        scene.render.filepath = "/tmp/abismo.png"
        bpy.ops.render.render(write_still=True)
        shots.append(Image.open("/tmp/abismo.png").convert("RGB").copy())
    both = Image.new("RGB", (1280, 1040))
    for i, shot in enumerate(shots):
        both.paste(shot, (i % 2 * 640, i // 2 * 520))
    both.save(path)


MODELS = {"leviatan": (leviathan, 128, 256), "tabla": (board, 128, 64)}

if __name__ == "__main__":
    options = argparse.ArgumentParser()
    options.add_argument("--blend")
    options.add_argument("--preview")
    options.add_argument("names", nargs="*")
    options = options.parse_args(sys.argv[1:])
    for name in options.names or MODELS:
        build, wide, tall = MODELS[name]
        bpy.ops.wm.read_factory_settings(use_empty=True)
        sheet, rng, scale = Sheet(wide, tall), np.random.default_rng(80), 40
        build()
        export(name)
        texture = picture(name)
        if options.preview:
            preview(name, texture, str(pathlib.Path(options.preview) / f"{name}.png"))
        if options.blend:
            bpy.ops.wm.save_as_mainfile(filepath=str(pathlib.Path(options.blend).resolve() / f"{name}.blend"), compress=True)
