"""Clips of the corrupted scribe, animated in Blender and exported for GeckoLib.

    python blender/scribe.py [--blend file.blend] [--preview folder] [clips...]

The rig and the exporter are those of the mages (mages.py), with the model that scripts/scribe_assets.py builds. Keys use
the angles of the game: x < 0 raises an arm or a leg to the front, z > 0 opens the right arm and z < 0 the left one, and
an elbow closes with x < 0. What a key does not name stays as it was. She floats: "air" is how many pixels, and nothing
goes through the floor. Scarf and coat hang on their own. The ticks of each blow are those of ScribeMoves.java.
"""
import argparse
import json
import math
import pathlib
import sys

import bpy
from mathutils import Vector

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import mages
from mages import ASSETS, AXES, B, E, F, FPS, H, L, LL, R, RL, W

NAME = "corrupted_scribe"
RK, LK = "right-kneel", "left-kneel"
STRIPS = {"bufanda_a": 6, "bufanda_b": 5, "faldon_d": 3, "faldon_i": 3}
HOVER = 5
REST = {B: (0, 0, 0), W: (2, 0, 0), H: (2, 0, 0), R: (-6, 0, 12), E: (-22, 0, 0), L: (-6, 0, -12), F: (-22, 0, 0), RL: (-10, 0, 3), RK: (26, 0, 0), LL: (6, 0, -3), LK: (12, 0, 0)}
GLIDE = {W: (16, 0, 0), H: (-12, 0, 0), R: (18, 0, 16), E: (-18, 0, 0), L: (18, 0, -16), F: (-18, 0, 0), RL: (14, 0, 3), RK: (22, 0, 0), LL: (26, 0, -3), LK: (14, 0, 0)}
KNEEL = {W: (34, 0, 0), H: (26, 0, 0), RL: (-62, 0, 6), RK: (128, 0, 0), LL: (8, 0, -6), LK: (80, 0, 0)}

# clip: ticks, loops, keys, air, tremor {bone: (degrees, from, to)}
CLIPS = {
    "idle": (60, True, {
        0: REST,
        15: {W: (3, 2, 0), H: (1, -5, 0), R: (-8, 0, 15), L: (-3, 0, -11)},
        30: {W: (4, 0, 0), H: (0, 0, 0), R: (-9, 0, 16), E: (-28, 0, 0), L: (-9, 0, -16), F: (-28, 0, 0), RL: (-15, 0, 3), RK: (33, 0, 0), LL: (9, 0, -3), LK: (17, 0, 0)},
        45: {W: (3, -2, 0), H: (1, 5, 0), R: (-3, 0, 11), L: (-8, 0, -15)}}, {0: HOVER, 30: HOVER + 2.4, 60: HOVER}, {}),
    "glide": (40, True, {
        0: GLIDE,
        20: {W: (18, 0, 0), H: (-14, 0, 0), R: (22, 0, 19), L: (22, 0, -19), RL: (18, 0, 3), RK: (28, 0, 0), LL: (23, 0, -3), LK: (19, 0, 0)}}, {0: HOVER, 20: HOVER + 1.5, 40: HOVER}, {}),
    # Bent over the three books that she holds against her chest. They break out at 36.
    "enter": (70, False, {
        0: {**KNEEL, R: (-58, -26, 0), E: (-92, 0, 0), L: (-58, 26, 0), F: (-92, 0, 0)},
        14: {W: (30, 0, 0), H: (20, 5, 0)},
        24: {W: (38, 4, 3), H: (30, -6, 0)},
        33: {W: (46, 0, 0), H: (34, 0, 0), R: (-66, -30, 0), L: (-66, 30, 0), E: (-104, 0, 0), F: (-104, 0, 0)},
        38: {W: (-24, 0, 0), H: (-30, 0, 0), R: (18, 0, 62), E: (-16, 0, 0), L: (18, 0, -62), F: (-16, 0, 0), RL: (-16, 0, 6), RK: (40, 0, 0), LL: (10, 0, -6), LK: (34, 0, 0)},
        48: {W: (-20, 0, 0), H: (-26, 0, 0), R: (10, 0, 72), L: (10, 0, -72)},
        58: {W: (6, 0, 0), H: (10, 0, 0), R: (-10, 0, 26), L: (-10, 0, -26), E: (-30, 0, 0), F: (-30, 0, 0)},
        70: REST}, {0: 0, 33: 0, 42: 11, 52: 13, 70: HOVER}, {W: (2.2, 12, 35), H: (3, 12, 35)}),
    # Ash Flame: her right arm opens a fire in front (14) and comes back with two more (28).
    "flare": (42, False, {
        0: REST,
        8: {W: (-5, 34, 0), H: (4, -26, 0), R: (-62, 46, 24), E: (-58, 0, 0), L: (-34, 0, -8), F: (-44, 0, 0), RL: (8, 0, 4), LL: (-14, 0, -3)},
        12: {W: (-7, 42, 0), H: (4, -33, 0), R: (-66, 56, 26), E: (-66, 0, 0)},
        14: {W: (16, -28, 0), H: (-8, 22, 0), R: (-88, -28, 0), E: (-6, 0, 0), L: (26, 0, -34), F: (-26, 0, 0), RL: (-34, 0, 3), RK: (36, 0, 0), LL: (26, 0, -3), LK: (28, 0, 0)},
        19: {W: (14, -38, 0), H: (-6, 30, 0), R: (-84, -48, 0), E: (-22, 0, 0)},
        25: {W: (6, -46, 0), H: (-2, 36, 0), R: (-94, -60, 0), E: (-64, 0, 0), L: (10, 0, -30)},
        28: {W: (10, 30, 0), H: (-4, -24, 0), R: (-84, 52, 14), E: (-4, 0, 0), L: (20, 0, -44), RL: (-8, 0, 4), LL: (8, 0, -6)},
        33: {W: (8, 36, 0), H: (-2, -28, 0), R: (-74, 58, 22), E: (-14, 0, 0)},
        42: REST}, {0: HOVER, 10: HOVER + 3, 14: HOVER - 1, 27: HOVER + 1, 42: HOVER}, {}),
    # Ash Flame: the hand that calls the embers, and lets them fall three times (at 8, 18 and 28).
    "embers": (52, False, {
        0: REST,
        6: {W: (10, 0, 0), H: (8, 0, 0), R: (-28, 0, 20), E: (-96, 0, 0), L: (12, 0, -20)},
        10: {W: (-10, 8, 0), H: (-20, -6, 0), R: (-172, 0, 8), E: (-8, 0, 0), L: (16, 0, -36), F: (-34, 0, 0), RL: (-20, 0, 3), RK: (46, 0, 0), LL: (10, 0, -3), LK: (24, 0, 0)},
        16: {R: (-164, 0, 12), E: (-26, 0, 0)},
        20: {W: (-12, 6, 0), R: (-176, 0, 6), E: (-4, 0, 0)},
        26: {R: (-164, 0, 12), E: (-28, 0, 0)},
        30: {W: (-13, 4, 0), R: (-178, 0, 4), E: (-2, 0, 0)},
        36: {W: (-11, 4, 0), R: (-170, 0, 8), E: (-12, 0, 0)},
        41: {W: (18, -10, 0), H: (-10, 8, 0), R: (-58, -10, 4), E: (-10, 0, 0), L: (20, 0, -26)},
        52: REST}, {0: HOVER, 10: HOVER + 7, 36: HOVER + 8, 42: HOVER + 1, 52: HOVER}, {}),
    # Cutting Gale: a whole turn with her arms open. The crescents leave at 14, 19 and 24.
    "crescents": (44, False, {
        0: REST,
        8: {B: (0, 26, 0), W: (8, 30, 0), H: (-2, -30, 0), R: (-34, 40, 30), E: (-70, 0, 0), L: (-64, 44, 0), F: (-72, 0, 0), RL: (-26, 0, 3), RK: (58, 0, 0), LL: (-6, 0, -3), LK: (52, 0, 0)},
        12: {B: (0, 4, 0), W: (4, 0, 0), H: (0, 0, 0), R: (-4, 0, 84), E: (-6, 0, 0), L: (-4, 0, -84), F: (-6, 0, 0), RL: (-6, 0, 3), RK: (30, 0, 0), LL: (6, 0, -3), LK: (20, 0, 0)},
        24: {B: (0, -352, 0), W: (4, -16, 0), H: (0, 10, 0)},
        28: {B: (0, -368, 0), W: (8, -24, 0), H: (-2, 20, 0), R: (-76, -20, 20), E: (-12, 0, 0), L: (12, 0, -66), F: (-16, 0, 0)},
        34: {B: (0, -364, 0), W: (6, -20, 0), R: (-64, -16, 24), E: (-20, 0, 0), L: (8, 0, -50)},
        44: {**REST, B: (0, -360, 0)}}, {0: HOVER, 8: HOVER - 2, 14: HOVER + 7, 24: HOVER + 7, 32: HOVER + 2, 44: HOVER}, {}),
    # Cutting Gale: she gathers herself, and from 14 to 20 she is the wind.
    "dash": (36, False, {
        0: REST,
        8: {B: (0, 0, 0), W: (24, 20, 0), H: (-20, -18, 0), R: (34, 0, 28), E: (-70, 0, 0), L: (-70, -24, 0), F: (-76, 0, 0), RL: (-58, 0, 3), RK: (96, 0, 0), LL: (10, 0, -3), LK: (62, 0, 0)},
        13: {W: (28, 26, 0), H: (-22, -24, 0), R: (42, 0, 30)},
        15: {B: (38, 0, 0), W: (20, -16, 0), H: (-46, 10, 0), R: (66, 0, 20), E: (-6, 0, 0), L: (60, 0, -24), F: (-8, 0, 0), RL: (18, 0, 3), RK: (16, 0, 0), LL: (30, 0, -3), LK: (30, 0, 0)},
        20: {B: (40, 0, 0)},
        23: {B: (-8, 0, 0), W: (-4, -34, 0), H: (4, 24, 0), R: (-92, -34, 0), E: (-4, 0, 0), L: (24, 0, -40), F: (-20, 0, 0), RL: (-30, 0, 3), RK: (34, 0, 0), LL: (16, 0, -3), LK: (30, 0, 0)},
        28: {B: (0, 0, 0), W: (4, -26, 0), R: (-78, -26, 4), E: (-18, 0, 0)},
        36: REST}, {0: HOVER, 12: 2, 15: 7, 20: 7, 24: HOVER + 1, 36: HOVER}, {}),
    # Primordial Stone: she rises and brings both hands down on the floor (20).
    "pillars": (56, False, {
        0: REST,
        6: {W: (20, 0, 0), H: (-8, 0, 0), R: (20, 0, 24), E: (-60, 0, 0), L: (20, 0, -24), F: (-60, 0, 0), RL: (-40, 0, 4), RK: (80, 0, 0), LL: (-30, 0, -4), LK: (76, 0, 0)},
        13: {W: (-22, 0, 0), H: (-6, 0, 0), R: (-172, 0, 12), E: (-24, 0, 0), L: (-172, 0, -12), F: (-24, 0, 0), RL: (-10, 0, 4), RK: (52, 0, 0), LL: (16, 0, -4), LK: (64, 0, 0)},
        17: {W: (-27, 0, 0), H: (-2, 0, 0), R: (-182, 0, 12), E: (-36, 0, 0), L: (-182, 0, -12), F: (-36, 0, 0)},
        20: {W: (66, 0, 0), H: (-46, 0, 0), R: (-74, 0, 12), E: (-4, 0, 0), L: (-74, 0, -12), F: (-4, 0, 0), RL: (-82, 0, 8), RK: (112, 0, 0), LL: (4, 0, -6), LK: (68, 0, 0)},
        24: {W: (63, 0, 0), H: (-44, 0, 0), R: (-70, 0, 14), L: (-70, 0, -14)},
        38: {W: (62, 0, 0), H: (-50, 0, 0), R: (-68, 0, 14), L: (-68, 0, -14)},
        46: {W: (18, 0, 0), H: (-12, 0, 0), R: (-24, 0, 20), E: (-30, 0, 0), L: (-24, 0, -20), F: (-30, 0, 0), RL: (-34, 0, 4), RK: (62, 0, 0), LL: (4, 0, -4), LK: (36, 0, 0)},
        56: REST}, {0: HOVER, 6: 1, 15: 20, 17: 21, 20: 0, 38: 0, 56: HOVER}, {W: (1.6, 20, 27)}),
    # Primordial Stone: the left hand raises a ring of rock (22) and closes over what stayed inside (40).
    "cage": (54, False, {
        0: REST,
        9: {W: (20, -16, 0), H: (-12, 12, 0), L: (-22, 0, -18), F: (-20, 0, 0), R: (16, 0, 24), E: (-40, 0, 0), RL: (-20, 0, 3), LL: (-4, 0, -3)},
        18: {W: (6, -6, 0), H: (-8, 4, 0), L: (-62, 0, -18), F: (-34, 0, 0)},
        22: {W: (-10, 12, 0), H: (4, -8, 0), L: (-112, 0, -14), F: (-20, 0, 0), R: (20, 0, 30), RL: (-14, 0, 3), LL: (10, 0, -3)},
        34: {W: (-12, 16, 0), H: (4, -12, 0), L: (-118, 10, -20), F: (-10, 0, 0)},
        40: {W: (14, -22, 0), H: (-8, 16, 0), L: (-72, 20, 0), F: (-84, 0, 0), R: (26, 0, 34)},
        45: {W: (12, -18, 0), H: (-6, 14, 0), L: (-66, 20, 0), F: (-92, 0, 0)},
        54: REST}, {0: HOVER, 9: HOVER - 2, 22: HOVER + 5, 36: HOVER + 5, 40: HOVER, 54: HOVER}, {L: (2, 36, 46), F: (3, 36, 46)}),
    # The corruption asks for its price: she falls on one knee with her head in her hands, and gets up from 66 on.
    "falter": (84, False, {
        0: REST,
        5: {W: (-18, 8, 0), H: (-26, 0, 0), R: (-44, 0, 34), E: (-60, 0, 0), L: (-44, 0, -34), F: (-60, 0, 0), RL: (-20, 0, 6), RK: (50, 0, 0), LL: (16, 0, -6), LK: (30, 0, 0)},
        12: {**KNEEL, W: (40, -4, 0), H: (30, 0, 0), R: (-118, -36, 0), E: (-118, 0, 0), L: (-118, 36, 0), F: (-118, 0, 0)},
        26: {W: (46, 6, 3), H: (24, -8, 0)},
        40: {W: (38, -6, -3), H: (34, 8, 0), R: (-110, -34, 0), L: (-122, 36, 0)},
        54: {W: (44, 3, 0), H: (28, -4, 0), R: (-118, -36, 0), L: (-112, 34, 0)},
        66: {W: (36, 0, 0), H: (22, 0, 0), R: (-50, -6, 10), E: (-60, 0, 0), L: (-50, 6, -10), F: (-60, 0, 0)},
        75: {W: (-6, 0, 0), H: (-8, 0, 0), R: (8, 0, 34), E: (-20, 0, 0), L: (8, 0, -34), F: (-20, 0, 0), RL: (-20, 0, 4), RK: (44, 0, 0), LL: (6, 0, -4), LK: (30, 0, 0)},
        84: REST}, {0: HOVER, 4: HOVER + 2, 11: 0, 66: 0, 84: HOVER}, {W: (2.4, 14, 64), H: (3.4, 14, 64)}),
    "defeat": (80, False, {
        0: REST,
        6: {W: (-26, 10, 0), H: (-30, 6, 0), R: (-14, 0, 58), E: (-30, 0, 0), L: (-14, 0, -58), F: (-30, 0, 0), RL: (-24, 0, 6), RK: (30, 0, 0), LL: (10, 0, -6), LK: (22, 0, 0)},
        16: {W: (-20, 6, 0), H: (-26, 2, 0), R: (-4, 0, 42), L: (-4, 0, -42)},
        26: {W: (14, 0, 0), H: (20, 0, 0), R: (-16, 0, 10), E: (-14, 0, 0), L: (-16, 0, -10), F: (-14, 0, 0), RL: (-8, 0, 5), RK: (98, 0, 0), LL: (-8, 0, -5), LK: (98, 0, 0)},
        36: {W: (20, 0, 0), H: (30, 0, 0)},
        50: {W: (14, 0, 0), H: (-24, 6, 0), R: (-40, 0, 20), E: (-50, 0, 0), L: (-10, 0, -10)},
        64: {W: (8, 0, 0), H: (-32, 4, 0), R: (-52, 0, 22), E: (-34, 0, 0)},
        80: {W: (30, 0, 0), H: (34, 0, 0), R: (-22, 0, 6), E: (-14, 0, 0), L: (-22, 0, -6), F: (-14, 0, 0)}}, {0: HOVER, 7: HOVER + 4, 16: HOVER + 3, 26: 0, 80: 0}, {W: (1.6, 28, 48)}),
}
mages.HIPS = (0, 12, 0)
mages.CLIPS[NAME] = CLIPS


class Scribe(mages.Rig):
    def draw(self, i, bone, cube):
        """With her own skin, for the previews."""
        corners = self.corners(bone, cube)
        # Of each face: its corners from the left top one, clockwise, as the game lays the texture.
        sides = {"north": (3, 2, 0, 1), "south": (6, 7, 5, 4), "east": (7, 3, 1, 5), "west": (2, 6, 4, 0), "up": (7, 6, 2, 3), "down": (5, 4, 0, 1)}
        faces, uvs = [], []
        for side, order in sides.items():
            (u, v), (w, h) = cube["uv"][side]["uv"], cube["uv"][side]["uv_size"]
            faces.append(order)
            uvs += [(u / 128, 1 - v / 64), ((u + w) / 128, 1 - v / 64), ((u + w) / 128, 1 - (v + h) / 64), (u / 128, 1 - (v + h) / 64)]
        mesh = bpy.data.meshes.new(f"{self.name}.{bone}.{i}")
        mesh.from_pydata([AXES @ p / 16 for p in corners], [], faces)
        layer = mesh.uv_layers.new(name="UVMap")
        for k, uv in enumerate(uvs):
            layer.data[k].uv = uv
        mesh.materials.append(self.skin())
        box = bpy.data.objects.new(mesh.name, mesh)
        bpy.context.scene.collection.objects.link(box)
        box.vertex_groups.new(name=bone).add(range(8), 1, "REPLACE")
        box.modifiers.new("rig", "ARMATURE").object = self.armature
        box.parent = self.armature

    def skin(self):
        material = bpy.data.materials.get(NAME)
        if not material:
            material = bpy.data.materials.new(NAME)
            material.use_nodes = True
            nodes = material.node_tree
            image = nodes.nodes.new("ShaderNodeTexImage")
            image.image, image.interpolation = bpy.data.images.load(str(ASSETS / f"textures/entity/{NAME}_1.png")), "Closest"
            shader = nodes.nodes["Principled BSDF"]
            nodes.links.new(image.outputs[0], shader.inputs["Base Color"])
            nodes.links.new(image.outputs[1], shader.inputs["Alpha"])
            nodes.nodes.active = image
        return material

    def animate(self, clip, scene):
        ticks, loops, keys, air, tremor = CLIPS[clip]
        armature = self.armature
        armature.animation_data_create()
        armature.animation_data.action = action = bpy.data.actions.new(f"{NAME}.{clip}")
        action.use_fake_user = True
        for bone in armature.pose.bones:
            bone.location = (0, 0, 0)
            bone.rotation_euler = mages.angles(self.rest(bone.name))
        pose = dict(REST)
        keys = {**keys, ticks: keys[0]} if loops else keys
        for tick, change in sorted(keys.items()):
            pose = {**pose, **change}
            for name, turn in pose.items():
                self.key(name, turn, tick)
        root = armature.pose.bones[B]
        for tick, up in air.items():
            root.location = (0, up / 16, 0)
            root.keyframe_insert("location", frame=tick)
        for curve in mages.curves(action, armature):
            name = curve.data_path.split('"')[1]
            for point in curve.keyframe_points:
                point.interpolation = "BEZIER"
                point.handle_left_type = point.handle_right_type = "AUTO_CLAMPED"
            if loops:
                curve.modifiers.new("CYCLES")
            if name in tremor and curve.data_path.endswith("rotation_euler"):
                strength, start, end = tremor[name]
                noise = curve.modifiers.new("NOISE")
                noise.strength, noise.scale, noise.phase = math.radians(strength) * 2, 1.7, curve.array_index * 13.7 + len(name)
                noise.use_restricted_range = True
                noise.frame_start, noise.frame_end, noise.blend_in, noise.blend_out = start, end, 2, 2
        self.hang(ticks, loops, scene)
        self.settle(ticks, air, scene)
        return ticks, loops

    def hang(self, ticks, loops, scene):
        """Scarf and coat: each link goes after where the air and its weight want it, later the lower it is."""
        bones, degrees = self.armature.pose.bones, math.degrees
        track = []
        for tick in range(ticks + 1):
            scene.frame_set(tick)
            track.append((-degrees(bones[B].rotation_euler.x), -degrees(bones[W].rotation_euler.x), degrees(bones[B].rotation_euler.y), bones[B].location.y * 16,
                          *(-degrees(bones[leg].rotation_euler.x) for leg in (RL, LL))))
        state = {}
        for round_ in range(3 if loops else 2):             # The first rounds only leave it swinging as it should begin.
            for tick in range(ticks + 1):
                now = track[tick if loops or round_ else 0]
                before = track[(tick - 1) % ticks if loops else max(0, tick - 1)] if loops or round_ else now
                pitch, waist, turned, up, right, left = now
                spin, rise, nod = abs(turned - before[2]), up - before[3], (waist + pitch) - (before[1] + before[0])
                for k, (name, links) in enumerate(STRIPS.items()):
                    scarf = name.startswith("bufanda")
                    lean = pitch + (waist if scarf else 0)
                    leg = 0 if scarf else max(0, right if name.endswith("_d") else left)
                    for i in range(links):
                        phase = math.tau * (2 if scarf else 1) * tick / (60 if not loops else ticks) - i * .8 - k * 1.7
                        if i == 0:
                            want = (max(1, 16 - max(0, lean) * .4) if scarf else 7) + max(0, -lean) + min(70, spin * 2.4) + max(-10, min(45, -rise * 9)) - nod * .8 + leg * .9
                        else:
                            want = (4 if scarf else 3) + min(16, spin * .5) - min(13, max(0, lean) * .25)
                        want += math.sin(phase) * (7 if scarf else 3.5)
                        side = math.cos(phase * .5 if not loops else phase) * (5 if scarf else 2)
                        pace = .42 / (1 + i * .22)
                        at, speed = state.get((name, i), (want, 0))
                        speed = speed * .55 + (want - at) * pace * .6
                        at = max(0 if i == 0 else -14, min(104 if i == 0 else 38, at + speed))
                        state[name, i] = at, speed
                        if round_ == (2 if loops else 1):
                            self.key(f"{name}_{i}", (at, 0, side), tick)


def preview(rig, clip, ticks, folder, scene):
    """Two sheets in one: from the front and from a side, every few ticks."""
    scene.render.engine = "BLENDER_WORKBENCH"
    scene.display.shading.light, scene.display.shading.color_type = "STUDIO", "TEXTURE"
    scene.render.resolution_x, scene.render.resolution_y, scene.render.film_transparent = 200, 240, False
    camera = bpy.data.objects.get("ojo") or bpy.data.objects.new("ojo", bpy.data.cameras.new("ojo"))
    if camera.name not in scene.collection.objects:
        scene.collection.objects.link(camera)
        bpy.ops.mesh.primitive_plane_add(size=5)
    camera.data.type, camera.data.ortho_scale, scene.camera = "ORTHO", 3.4, camera
    for k, tick in enumerate(range(0, ticks + 1, max(2, math.ceil(ticks / 15)))):
        scene.frame_set(tick)
        for j, way in enumerate((Vector((.5, 1, .25)), Vector((1, -.1, .12)))):
            camera.location = Vector((0, 0, 1.45)) + way * 8
            camera.rotation_euler = (-way).to_track_quat("-Z", "Y").to_euler()
            scene.render.filepath = f"{folder}/{clip}_{j}_{tick:03}.png"
            bpy.ops.render.render(write_still=True)


def main():
    options = argparse.ArgumentParser()
    options.add_argument("names", nargs="*")
    options.add_argument("--blend")
    options.add_argument("--preview")
    options = options.parse_args()
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps = FPS
    rig = Scribe(NAME)
    target = ASSETS / f"animations/{NAME}.animation.json"
    made = json.loads(target.read_text(encoding="utf-8")) if options.names and target.exists() else {"format_version": "1.8.0", "animations": {}}
    for clip in options.names or CLIPS:
        ticks, loops = rig.animate(clip, scene)
        bones = {}
        for bone, (moves, turns) in rig.sample(ticks, scene).items():
            parts = {"rotation": mages.channel(turns, .06, None if loops else 360), "position": mages.channel(moves, .012)}
            if any(parts.values()):
                bones[bone] = {key: value for key, value in parts.items() if value}
        made["animations"][clip] = {"loop": True if loops else "hold_on_last_frame", "animation_length": ticks / FPS, "bones": bones}
        if options.preview:
            preview(rig, clip, ticks, options.preview, scene)
    target.write_text(json.dumps(made, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
    rig.armature.animation_data.action = bpy.data.actions[f"{NAME}.idle"] if f"{NAME}.idle" in bpy.data.actions else None
    if options.blend:
        bpy.ops.wm.save_as_mainfile(filepath=str(pathlib.Path(options.blend).resolve()))


if __name__ == "__main__":
    main()
