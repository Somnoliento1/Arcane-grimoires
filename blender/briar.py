"""Clips of the plants of the corrupted scribe, animated in Blender and exported for GeckoLib.

    python blender/briar.py [--preview folder]

The models are those of scripts/briar_assets.py. A cane is a chain: the whole of it is keyed once and every link repeats
the keys a little later than the one below, so that the blow runs along it. The first thorns tear the floor at BLOW, and
from the end of "burst" on there is a lash every ten ticks, which is when the ground hurts (DuelMagic.zone).
"""
import argparse
import json
import math
import pathlib
import sys

import bpy
from mathutils import Vector

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent / "scripts"))
import mages
from briar_assets import CANES, LINKS, PETALS, ROOTS
from mages import ASSETS, AXES, FPS

BLOW = 19
# How much each link bends outwards when the cane rests, and when it comes down on somebody.
ARCH = (10, 13, 20, 27, 31, 30, 24)
LASH = (7, 9, 9, 8, 6, 3, 2)
LAG = .55


class Plant(mages.Rig):
    def __init__(self, name):
        geo = json.loads((ASSETS / f"geo/{name}.geo.json").read_text(encoding="utf-8"))["minecraft:geometry"][0]
        self.name, self.bones = name, {bone["name"]: bone for bone in geo["bones"]}
        self.armature = armature = bpy.data.objects.new(name, bpy.data.armatures.new(name))
        bpy.context.scene.collection.objects.link(armature)
        bpy.context.view_layer.objects.active = armature
        bpy.ops.object.mode_set(mode="EDIT")
        for bone in self.bones.values():
            self.bone(bone["name"], bone.get("parent"), bone["pivot"])
        bpy.ops.object.mode_set(mode="POSE")
        for bone in armature.pose.bones:
            bone.rotation_mode = "XYZ"
        bpy.ops.object.mode_set(mode="OBJECT")
        for bone in self.bones.values():
            for i, cube in enumerate(bone.get("cubes", ())):
                self.draw(i, bone["name"], cube)

    def draw(self, i, bone, cube):
        corners = self.corners(bone, cube)
        sides = {"north": (3, 2, 0, 1), "south": (6, 7, 5, 4), "east": (7, 3, 1, 5), "west": (2, 6, 4, 0), "up": (7, 6, 2, 3), "down": (5, 4, 0, 1)}
        faces, uvs = [], []
        for side, order in sides.items():
            if side in cube["uv"]:
                (u, v), (w, h) = cube["uv"][side]["uv"], cube["uv"][side]["uv_size"]
                faces.append(order)
                uvs += [(u / 64, 1 - v / 32), ((u + w) / 64, 1 - v / 32), ((u + w) / 64, 1 - (v + h) / 32), (u / 64, 1 - (v + h) / 32)]
        mesh = bpy.data.meshes.new(f"{self.name}.{bone}.{i}")
        mesh.from_pydata([AXES @ p / 16 for p in corners], [], faces)
        layer = mesh.uv_layers.new(name="UVMap")
        for k, uv in enumerate(uvs):
            layer.data[k].uv = uv
        mesh.materials.append(skin())
        box = bpy.data.objects.new(mesh.name, mesh)
        bpy.context.scene.collection.objects.link(box)
        box.vertex_groups.new(name=bone).add(range(8), 1, "REPLACE")
        box.modifiers.new("rig", "ARMATURE").object = self.armature
        box.parent = self.armature

    def begin(self, clip):
        armature = self.armature
        armature.animation_data_create()
        armature.animation_data.action = action = bpy.data.actions.new(f"{self.name}.{clip}")
        action.use_fake_user = True
        for bone in armature.pose.bones:
            bone.location = (0, 0, 0)
            bone.rotation_euler = mages.angles(self.rest(bone.name))
        return action

    def rise(self, name, up, tick):
        bone = self.armature.pose.bones[name]
        # Its axes are those of the model, so its own height is the second one.
        bone.location = (0, up / 16, 0)
        bone.keyframe_insert("location", frame=tick)

    def cane(self, i, keys, speed=1):
        """keys: tick: (share of the arch, share of the lash, degrees to a side)."""
        for tick, (arch, lash, side) in keys.items():
            for k in range(LINKS):
                self.key(f"c{i}_{k}", (ARCH[k] * arch + LASH[k] * lash, 0, side * (.4 + .25 * k)), tick + (k * LAG * speed if tick else 0))


def skin():
    material = bpy.data.materials.get("briar")
    if not material:
        material = bpy.data.materials.new("briar")
        material.use_nodes = True
        nodes = material.node_tree
        image = nodes.nodes.new("ShaderNodeTexImage")
        image.image, image.interpolation = bpy.data.images.load(str(ASSETS / "textures/entity/briar.png")), "Closest"
        shader = nodes.nodes["Principled BSDF"]
        nodes.links.new(image.outputs[0], shader.inputs["Base Color"])
        nodes.links.new(image.outputs[1], shader.inputs["Alpha"])
        nodes.nodes.active = image
    return material


def sway(i, tick, power=1):
    return 5 * power * math.sin(math.tau * tick / 20 + i * 2.1)


def burst(rig):
    """The tips feel the floor, everything goes back for a moment, and the canes shoot up and fall outwards."""
    sizes = {}
    for i, (_, _, tall, _, _) in enumerate(CANES):
        deep, late = -LINKS * tall - 6, (i * 2 % 6) * .5
        for tick, up in ((0, deep), (4 + late, deep + 6), (8 + late, deep + 9), (11 + late, deep + 12), (15 + late, deep + 11), (BLOW - 1, deep + 5), (BLOW + 2 + late * .6, 2), (BLOW + 5 + late, 0)):
            rig.rise(f"c{i}", up, tick)
        shiver = {6 + late + n: (.02, 0, 3 * (-1) ** (n // 2)) for n in range(0, 10, 2)}
        rig.cane(i, {0: (0, 0, 0), **shiver, BLOW - 1: (0, 0, 0), BLOW + 2: (-.14, 0, 6 * (-1) ** i), BLOW + 6 + late: (.5, .5, 0), BLOW + 9 + late: (1.02, 1.15, -5), BLOW + 14 + late: (.86, -.5, 3),
                     BLOW + 19 + late: (1.05, .2, sway(i, 10)), 49 - LINKS * LAG: (1, 0, sway(i, 0))})
    for i in range(len(ROOTS)):
        sizes[f"r{i}"] = {0: 0, 3: 0, 16: .55, BLOW: .6, BLOW + 4: 1.08, BLOW + 8: 1}
    for name in rig.bones:
        if name.startswith("h"):
            k = int(name[3])
            sizes[name] = {0: 0, BLOW + 5 + k: 0, BLOW + 10 + k: 1.25, BLOW + 14 + k: 1}
        elif name.startswith("b"):
            sizes[name] = {0: 0, BLOW + 10: 0, BLOW + 16: 1.3, BLOW + 20: 1}
    rig.rise("rosa", -26, 0)
    rig.rise("rosa", -26, BLOW + 4)
    rig.rise("rosa", 1.5, BLOW + 11)
    rig.rise("rosa", 0, BLOW + 14)
    bloom(rig, {0: 0, BLOW + 11: 0, BLOW + 19: 1.2, BLOW + 24: 1})
    sizes["centro"] = {0: .5, BLOW + 12: .5, BLOW + 19: 1.25, BLOW + 23: 1}
    return 49, False, sizes


def bloom(rig, keys):
    for ring in range(2):
        for i in range(PETALS):
            for tick, open_ in keys.items():
                rig.key(f"p{ring}_{i}", (-24 + open_ * (88 - 34 * ring), 0, 0), tick + (ring if tick else 0))


def beat(rig):
    """Three canes raise themselves and come down, and then the other three."""
    sizes = {"centro": {}, **{f"r{i}": {} for i in range(len(ROOTS))}}
    for i in range(len(CANES)):
        at = 1 if i % 2 else 11
        keys = {}
        for turn in (-20, 0, 20):
            for tick, value in ((at - 6, (.78, -.9, 2)), (at - 3, (.74, -1.3, 3)), (at, (1.06, 1.5, -2)), (at + 2, (1.1, 1.2, -1)), (at + 6, (1, .1, 0))):
                keys[tick + turn + .001] = (value[0], value[1], value[2] + sway(i, tick))
        rig.cane(i, keys)
    bloom(rig, {t: 1 + (.12 if t % 10 == 1 else -.04) for t in range(-9, 31, 5)})
    for t in (0, 1, 5, 10, 11, 15, 20):
        sizes["centro"][t] = 1.3 if t in (1, 11) else 1
    for i in range(len(ROOTS)):
        sizes[f"r{i}"] = {t: 1.06 if t in (1, 11) else 1 for t in (0, 1, 5, 10, 11, 15, 20)}
    return 20, True, sizes


def wither(rig):
    """The canes close like a fist over the rose and go back to the ground."""
    sizes = {}
    for i, (_, _, tall, _, _) in enumerate(CANES):
        late = (i * 2 % 6) * .4
        rig.cane(i, {0: (1, 0, sway(i, 0)), 4 + late: (.5, -1.2, 0), 11 + late: (-.2, -1.5, 8 * (-1) ** i), 17: (-.3, -1, 10 * (-1) ** i)}, .6)
        for tick, up in ((0, 0), (6 + late, 3), (20, -LINKS * tall - 8)):
            rig.rise(f"c{i}", up, tick)
    for i in range(len(ROOTS)):
        sizes[f"r{i}"] = {0: 1, 8: 1, 19: 0, 20: 0}
    for name in rig.bones:
        if name[0] in "hb":
            sizes[name] = {0: 1, 5: 1, 12: 0, 20: 0}
    rig.rise("rosa", 0, 0)
    rig.rise("rosa", 1, 6)
    rig.rise("rosa", -26, 18)
    bloom(rig, {0: 1, 10: 0})
    return 20, False, sizes


def sprout(rig):
    """It comes out of the air with a turn, and then it waits with its leaves open."""
    for tick, turn in ((0, -260), (6, 20), (9, 0), (12, 0)):
        rig.key("espina", (0, turn, 0), tick)
    for i in range(3):
        for tick, open_ in ((0, 60), (4, 60), (8, -12), (12, 0)):
            rig.key(f"hoja{i}", (open_, 0, 0), tick)
    return 12, False, {"espina": {0: .05, 3: .5, 6: 1.18, 9: 1}}


def fly(rig):
    for tick in (0, 5, 10):
        rig.key("espina", (0, 36 * tick, 0), tick)
    for i in range(3):
        for tick in (0, 2.5, 5, 7.5, 10):
            rig.key(f"hoja{i}", (-22 + 10 * math.cos(math.tau * tick / 5 + i * 2), 0, 0), tick)
    return 10, True, {}


CLIPS = {"briar": {"burst": burst, "beat": beat, "wither": wither}, "briar_thorn": {"sprout": sprout, "fly": fly}}


def sheet(rig, clip, ticks, folder, scene):
    scene.render.engine = "BLENDER_WORKBENCH"
    scene.display.shading.light, scene.display.shading.color_type = "STUDIO", "TEXTURE"
    scene.render.resolution_x, scene.render.resolution_y = 320, 240
    camera = bpy.data.objects.get("ojo") or bpy.data.objects.new("ojo", bpy.data.cameras.new("ojo"))
    if camera.name not in scene.collection.objects:
        scene.collection.objects.link(camera)
        if rig.name == "briar":
            bpy.ops.mesh.primitive_plane_add(size=7)
    camera.data.type, camera.data.ortho_scale, scene.camera = "ORTHO", 5.4 if rig.name == "briar" else 1.8, camera
    way = Vector((.5, 1, .55))
    for k in range(16):
        tick = round(k * ticks / 15)
        scene.frame_set(tick)
        camera.location = Vector((0, 0, 1.1 if rig.name == "briar" else 0)) + way * 8
        camera.rotation_euler = (-way).to_track_quat("-Z", "Y").to_euler()
        scene.render.filepath = f"{folder}/{rig.name}_{clip}_{k:02}.png"
        bpy.ops.render.render(write_still=True)


def main():
    options = argparse.ArgumentParser()
    options.add_argument("--preview")
    options = options.parse_args()
    for name, clips in CLIPS.items():
        bpy.ops.wm.read_factory_settings(use_empty=True)
        scene = bpy.context.scene
        scene.render.fps = FPS
        rig = Plant(name)
        made = {"format_version": "1.8.0", "animations": {}}
        for clip, play in clips.items():
            action = rig.begin(clip)
            ticks, loops, sizes = play(rig)
            for curve in mages.curves(action, rig.armature):
                for point in curve.keyframe_points:
                    point.interpolation = "LINEAR" if clip == "fly" and '"espina"' in curve.data_path else "BEZIER"
                    point.handle_left_type = point.handle_right_type = "AUTO_CLAMPED"
            bones = {}
            for bone, (moves, turns) in rig.sample(ticks, scene).items():
                parts = {"rotation": mages.channel(turns, .35, 360 if loops else None), "position": mages.channel(moves, .05)}
                if bone in sizes:
                    parts["scale"] = {f"{tick / FPS:.2f}".rstrip("0").ljust(3, "0"): {"vector": [max(size, .001)] * 3} for tick, size in sizes[bone].items()}
                if any(parts.values()):
                    bones[bone] = {key: value for key, value in parts.items() if value}
            made["animations"][clip] = {"loop": True if loops else "hold_on_last_frame", "animation_length": ticks / FPS, "bones": bones}
            if options.preview:
                sheet(rig, clip, ticks, options.preview, scene)
        (ASSETS / f"animations/{name}.animation.json").write_text(json.dumps(made, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
        print(name, ", ".join(clips))


if __name__ == "__main__":
    main()
