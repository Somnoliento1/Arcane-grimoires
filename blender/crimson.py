"""Gestures of Relámpago Carmesí, animated in Blender and exported for Player Animation Library.

    python blender/crimson.py [--blend file.blend] [--preview folder] [names...]

The rig is a player whose arms and head hang from the torso, so a turn of the waist carries them along. Every bone
rests with the axes of Minecraft's model space, and the keys below use its angles: x < 0 raises an arm to the front,
z > 0 opens the right arm. Without the option "air" the feet stay on the ground.
"""
import argparse
import json
import math
import pathlib
import sys

import bpy
from mathutils import Euler, Matrix, Vector

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/arcane_grimoires/player_animations"
FPS = 20
# Minecraft's model space (y down, front at -z) seen from Blender's (z up).
TO_BLENDER = Matrix(((1, 0, 0), (0, 0, 1), (0, -1, 0)))
# bone: parent, pivot, box from, box size (in pixels), color
PARTS = {
    "body": (None, (0, 12, 0), None, None, None),
    "waist": ("body", (0, 12, 0), None, None, None),
    "torso": ("waist", (0, 0, 0), (-4, 0, -2), (8, 12, 4), (.55, .08, .1)),
    "head": ("waist", (0, 0, 0), (-4, -8, -4), (8, 8, 8), (.85, .62, .5)),
    "right_arm": ("waist", (-5, 2, 0), (-8, 0, -2), (4, 12, 4), (.8, .2, .2)),
    "left_arm": ("waist", (5, 2, 0), (4, 0, -2), (4, 12, 4), (.35, .1, .12)),
    "right_leg": ("body", (-1.9, 12, 0), (-3.9, 12, -2), (4, 12, 4), (.3, .3, .45)),
    "left_leg": ("body", (1.9, 12, 0), (-.1, 12, -2), (4, 12, 4), (.2, .2, .32)),
}
EXPORTED = ["torso", "head", "right_arm", "left_arm", "right_leg", "left_leg"]
R, L, H, W, B, RL, LL = "right_arm", "left_arm", "head", "waist", "body", "right_leg", "left_leg"

# name: ticks, keys {tick: {bone: (x, y, z)}}, tremor {bone: (degrees, from, to)}, air {tick: pixels}
CLIPS = {
    "crimson_chain": (14, {
        0: {R: (-62, -6, 10), L: (12, 0, -10), W: (0, 16, 0), B: (2, 0, 0), H: (0, -10, 0), RL: (14, 0, 2), LL: (-14, 0, -2)},
        2: {R: (-97, -4, 2), L: (26, 0, -16), W: (3, 22, 0), B: (5, 0, 0), H: (-2, -18, 0), RL: (22, 0, 3), LL: (-20, 0, -3)},
        4: {R: (-124, 2, 8), L: (18, 0, -20), W: (-5, 12, 0), B: (-3, 0, 0), H: (4, -8, 0), RL: (16, 0, 3), LL: (-16, 0, -3)},
        8: {R: (-92, -4, 3), L: (12, 0, -10), W: (1, 12, 0), B: (1, 0, 0), H: (0, -8, 0), RL: (10, 0, 2), LL: (-10, 0, -2)},
        14: {R: (-34, 0, 4), L: (2, 0, -3)}}, {R: (3, 2, 8)}, None),
    "crimson_blink": (16, {
        0: {R: (64, 0, 34), L: (-84, 38, -6), W: (10, -20, 0), B: (26, 0, 0), H: (-26, 12, 0), RL: (34, 0, 4), LL: (-58, 0, -4)},
        3: {R: (78, 0, 44), L: (-70, 44, -10), W: (14, -26, 0), B: (30, 0, 0), H: (-34, 18, 0), RL: (40, 0, 5), LL: (-64, 0, -5)},
        8: {R: (34, 0, 26), L: (-34, 26, -8), W: (6, -12, 0), B: (12, 0, 0), H: (-12, 8, 0), RL: (22, 0, 3), LL: (-30, 0, -3)},
        16: {R: (4, 0, 4), L: (-4, 0, -4), H: (0, 0, 0)}}, {R: (2, 0, 6), L: (2, 0, 6)}, None),
    "crimson_field": (26, {
        0: {R: (-70, -30, -4), L: (-70, 30, 4), W: (6, 0, 0), B: (4, 0, 0), H: (14, 0, 0), RL: (4, 0, 4), LL: (-4, 0, -4)},
        3: {R: (-104, -46, 0), L: (-98, 46, 0), W: (12, 0, 0), B: (8, 0, 0), H: (24, 0, 0), RL: (10, 0, 6), LL: (-14, 0, -6)},
        6: {R: (-26, 18, 74), L: (-26, -18, -74), W: (-9, 0, 0), B: (-5, 0, 0), H: (-12, 0, 0), RL: (8, 0, 12), LL: (-8, 0, -12)},
        9: {R: (-32, 14, 62), L: (-32, -14, -62), W: (-5, 0, 0), B: (-2, 0, 0), H: (-5, 0, 0), RL: (8, 0, 11), LL: (-8, 0, -11)},
        17: {R: (-30, 12, 58), L: (-30, -12, -58), W: (-4, 0, 0), B: (-2, 0, 0), H: (-3, 0, 0), RL: (7, 0, 9), LL: (-7, 0, -9)},
        26: {R: (0, 0, 6), L: (0, 0, -6)}}, {R: (3.5, 5, 18), L: (3.5, 5, 18)}, None),
    "crimson_return": (14, {
        0: {R: (-46, -26, 6), L: (-46, 26, -6), W: (-6, 0, 0), B: (-4, 0, 0), H: (4, 0, 0), RL: (12, 0, 3), LL: (-12, 0, -3)},
        2: {R: (-94, -8, 14), L: (-94, 8, -14), W: (9, 0, 0), B: (8, 0, 0), H: (-10, 0, 0), RL: (30, 0, 4), LL: (-30, 0, -4)},
        5: {R: (-108, -2, 20), L: (-108, 2, -20), W: (2, 0, 0), B: (2, 0, 0), H: (-3, 0, 0), RL: (24, 0, 4), LL: (-24, 0, -4)},
        9: {R: (-84, -4, 14), L: (-84, 4, -14), W: (1, 0, 0), RL: (12, 0, 3), LL: (-12, 0, -3)},
        14: {R: (-14, 0, 4), L: (-14, 0, -4)}}, {R: (3, 2, 7), L: (3, 2, 7)}, None),
    "crimson_spears": (22, {
        0: {R: (-30, 0, 24), L: (-10, 0, -20), W: (4, -8, 0), H: (4, 6, 0), RL: (4, 0, 3), LL: (-6, 0, -3)},
        5: {R: (-184, 0, 12), L: (24, 0, -34), W: (-7, -10, 0), B: (-4, 0, 0), H: (-26, 6, 0), RL: (10, 0, 6), LL: (-10, 0, -6)},
        10: {R: (-176, 0, 16), L: (20, 0, -32), W: (-6, -8, 0), B: (-3, 0, 0), H: (-22, 6, 0), RL: (9, 0, 6), LL: (-9, 0, -6)},
        14: {R: (-96, -6, 4), L: (14, 0, -20), W: (4, 12, 0), B: (4, 0, 0), H: (0, -10, 0), RL: (16, 0, 4), LL: (-16, 0, -4)},
        22: {R: (-40, 0, 6), L: (4, 0, -6), W: (0, 4, 0)}}, {R: (2.5, 4, 12)}, None),
    "crimson_throw": (12, {
        0: {R: (-206, 8, 18), L: (-72, 10, -14), W: (-10, -30, 0), B: (-7, 0, 0), H: (4, 26, 0), RL: (26, 0, 4), LL: (-22, 0, -3)},
        2: {R: (-116, -10, 8), L: (-20, 0, -26), W: (6, 14, 0), B: (8, 0, 0), H: (-6, -12, 0), RL: (32, 0, 4), LL: (-34, 0, -4)},
        4: {R: (-36, -34, -4), L: (28, 0, -34), W: (15, 34, 0), B: (13, 0, 0), H: (-16, -28, 0), RL: (38, 0, 4), LL: (-36, 0, -4)},
        7: {R: (-30, -22, 0), L: (20, 0, -22), W: (8, 20, 0), B: (7, 0, 0), H: (-8, -16, 0), RL: (22, 0, 3), LL: (-22, 0, -3)},
        12: {R: (-4, 0, 3), L: (2, 0, -3)}}, {}, None),
    "crimson_overload": (26, {
        0: {R: (-150, 0, 26), L: (-150, 0, -26), W: (-10, 0, 0), B: (-6, 0, 0), H: (-16, 0, 0), RL: (6, 0, 4), LL: (-8, 0, -4)},
        2: {R: (-110, -8, 18), L: (-110, 8, -18), W: (8, 0, 0), B: (12, 0, 0), H: (-6, 0, 0), RL: (40, 0, 4), LL: (-44, 0, -4)},
        4: {R: (-46, -12, 14), L: (-46, 12, -14), W: (30, 0, 0), B: (26, 0, 0), H: (-30, 0, 0), RL: (64, 0, 6), LL: (-66, 0, -6)},
        6: {R: (-54, -10, 17), L: (-54, 10, -17), W: (26, 0, 0), B: (22, 0, 0), H: (-34, 0, 0), RL: (61, 0, 6), LL: (-63, 0, -6)},
        15: {R: (-50, -10, 16), L: (-50, 10, -16), W: (25, 0, 0), B: (21, 0, 0), H: (-36, 0, 0), RL: (60, 0, 6), LL: (-62, 0, -6)},
        26: {R: (-4, 0, 5), L: (-4, 0, -5)}}, {R: (3.5, 4, 17), L: (3.5, 4, 17), H: (1.5, 4, 17)}, None),
    "crimson_god": (30, {
        0: {R: (-14, 0, 16), L: (-14, 0, -16), W: (4, 0, 0), H: (8, 0, 0), RL: (3, 0, 6), LL: (-3, 0, -6)},
        7: {R: (-58, -34, 14), L: (-58, 34, -14), W: (24, 0, 0), B: (6, 0, 0), H: (26, 0, 0), RL: (18, 0, 13), LL: (-24, 0, -13)},
        9: {R: (-62, -38, 12), L: (-62, 38, -12), W: (27, 0, 0), B: (7, 0, 0), H: (30, 0, 0), RL: (19, 0, 14), LL: (-26, 0, -14)},
        12: {R: (22, 10, 58), L: (22, -10, -58), W: (-22, 0, 0), B: (-6, 0, 0), H: (-38, 0, 0), RL: (10, 0, 15), LL: (-10, 0, -15)},
        16: {R: (14, 8, 48), L: (14, -8, -48), W: (-16, 0, 0), B: (-4, 0, 0), H: (-30, 0, 0), RL: (10, 0, 14), LL: (-10, 0, -14)},
        21: {R: (12, 6, 46), L: (12, -6, -46), W: (-14, 0, 0), B: (-3, 0, 0), H: (-26, 0, 0), RL: (9, 0, 13), LL: (-9, 0, -13)},
        30: {R: (4, 0, 10), L: (4, 0, -10), H: (-2, 0, 0)}}, {R: (5, 2, 22), L: (5, 2, 22), W: (1.6, 2, 22), H: (2.2, 9, 22)}, None),
    "crimson_judgment": (34, {
        0: {R: (-40, 0, 14), L: (-8, 0, -10), H: (-4, 0, 0), RL: (2, 0, 3), LL: (-4, 0, -3)},
        6: {R: (-188, 0, 6), L: (16, 0, -26), W: (-9, -14, 0), B: (-5, 0, 0), H: (-34, 10, 0), RL: (12, 0, 5), LL: (-12, 0, -5)},
        15: {R: (-192, 0, 9), L: (20, 0, -30), W: (-12, -18, 0), B: (-7, 0, 0), H: (-38, 12, 0), RL: (15, 0, 5), LL: (-15, 0, -5)},
        17: {R: (-206, 0, 14), L: (24, 0, -34), W: (-15, -26, 0), B: (-9, 0, 0), H: (-30, 18, 0), RL: (18, 0, 5), LL: (-18, 0, -5)},
        20: {R: (-62, -12, 2), L: (34, 0, -38), W: (20, 22, 0), B: (16, 0, 0), H: (-20, -16, 0), RL: (46, 0, 5), LL: (-48, 0, -5)},
        23: {R: (-74, -9, 5), L: (30, 0, -34), W: (16, 18, 0), B: (13, 0, 0), H: (-18, -13, 0), RL: (42, 0, 5), LL: (-44, 0, -5)},
        27: {R: (-70, -8, 4), L: (24, 0, -28), W: (13, 15, 0), B: (10, 0, 0), H: (-14, -11, 0), RL: (36, 0, 4), LL: (-38, 0, -4)},
        34: {R: (-8, 0, 4), L: (2, 0, -4)}}, {R: (3, 5, 17), H: (1, 5, 17)}, None),
    "plasma_storm": (60, {
        0: {R: (0, 0, 6), L: (0, 0, -6), RL: (2, 0, 3), LL: (-2, 0, -3)},
        8: {R: (-88, -52, 6), L: (-82, 52, -6), W: (24, 0, 0), B: (8, 0, 0), H: (34, 0, 0), RL: (26, 0, 8), LL: (-34, 0, -8)},
        13: {R: (-92, -56, 4), L: (-86, 56, -4), W: (28, 0, 0), B: (9, 0, 0), H: (38, 0, 0), RL: (28, 0, 8), LL: (-36, 0, -8)},
        20: {R: (-58, -24, 34), L: (-58, 24, -34), W: (4, 0, 0), B: (2, 0, 0), H: (-8, 0, 0), RL: (14, 0, 5), LL: (-6, 0, -5)},
        28: {R: (-14, 0, 78), L: (-14, 0, -78), W: (-14, 0, 0), B: (-8, 0, 0), H: (-40, 0, 0), RL: (18, 0, 4), LL: (4, 0, -4)},
        33: {R: (-10, 0, 88), L: (-10, 0, -88), W: (-18, 0, 0), B: (-11, 0, 0), H: (-46, 0, 0), RL: (22, 0, 4), LL: (8, 0, -4)},
        35: {R: (24, 0, 116), L: (24, 0, -116), W: (-30, 0, 0), B: (-16, 0, 0), H: (-56, 0, 0), RL: (38, 0, 9), LL: (26, 0, -9)},
        39: {R: (4, 0, 96), L: (4, 0, -96), W: (-16, 0, 0), B: (-8, 0, 0), H: (-26, 0, 0), RL: (24, 0, 6), LL: (6, 0, -6)},
        46: {R: (-6, 0, 62), L: (-6, 0, -62), W: (-6, 0, 0), B: (-3, 0, 0), H: (-6, 0, 0), RL: (16, 0, 5), LL: (-4, 0, -5)},
        53: {R: (-6, 0, 30), L: (-6, 0, -30), W: (6, 0, 0), B: (4, 0, 0), H: (4, 0, 0), RL: (18, 0, 6), LL: (-22, 0, -6)},
        60: {R: (0, 0, 8), L: (0, 0, -8)}},
        {R: (6, 6, 36), L: (6, 6, 36), W: (2, 6, 36), H: (3, 6, 36), B: (1.5, 28, 40)},
        {0: 0, 13: 0, 20: 3, 28: 9, 33: 11.5, 35: 14, 40: 12, 46: 9, 52: 0, 60: 0}),
}


def pixel(x, y, z):
    """Model space to Blender, where a pixel is a sixteenth and the feet are at zero."""
    return TO_BLENDER @ Vector((x, y - 24, z)) / 16


def build():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps = FPS
    armature = bpy.data.objects.new("player", bpy.data.armatures.new("player"))
    scene.collection.objects.link(armature)
    bpy.context.view_layer.objects.active = armature
    bpy.ops.object.mode_set(mode="EDIT")
    for name, (parent, pivot, *_rest) in PARTS.items():
        bone = armature.data.edit_bones.new(name)
        bone.head = pixel(*pivot)
        bone.tail = bone.head + Vector((0, 0, -.25))
        # Pointing down with this roll, its own axes are those of Minecraft's model space.
        bone.align_roll(TO_BLENDER @ Vector((0, 0, 1)))
        if parent:
            bone.parent = armature.data.edit_bones[parent]
    bpy.ops.object.mode_set(mode="POSE")
    for bone in armature.pose.bones:
        bone.rotation_mode = "XYZ"
    bpy.ops.object.mode_set(mode="OBJECT")
    for name, (_, _, start, size, color) in PARTS.items():
        if start is None:
            continue
        corners = [pixel(*(start[a] + size[a] * bit[a] for a in range(3))) for bit in
                   ((0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0), (0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))]
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata(corners, [], [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (3, 7, 6, 2), (0, 4, 7, 3), (1, 2, 6, 5)])
        box = bpy.data.objects.new(name, mesh)
        material = bpy.data.materials.new(name)
        material.diffuse_color = (*color, 1)
        mesh.materials.append(material)
        scene.collection.objects.link(box)
        group = box.vertex_groups.new(name=name)
        group.add(range(8), 1, "REPLACE")
        box.modifiers.new("rig", "ARMATURE").object = armature
        box.parent = armature
    return armature


def curves(action, armature):
    """F-curves of an action, which live in a slot since Blender 4.4."""
    if hasattr(action, "layers") and action.layers:
        return action.layers[0].strips[0].channelbag(armature.animation_data.action_slot).fcurves
    return action.fcurves


def animate(armature, name):
    ticks, keys, tremor, air = CLIPS[name]
    armature.animation_data_create()
    armature.animation_data.action = action = bpy.data.actions.new(name)
    action.use_fake_user = True
    for bone in armature.pose.bones:
        bone.rotation_euler = (0, 0, 0)
        bone.location = (0, 0, 0)
    for tick, pose in keys.items():
        for bone in armature.pose.bones:
            if bone.name == "torso":
                continue
            bone.rotation_euler = [math.radians(v) for v in pose.get(bone.name, (0, 0, 0))]
            bone.keyframe_insert("rotation_euler", frame=tick)
    if air:
        for tick, height in air.items():
            armature.pose.bones["body"].location = (0, -height / 16, 0)
            armature.pose.bones["body"].keyframe_insert("location", frame=tick)
    for curve in curves(action, armature):
        for key in curve.keyframe_points:
            key.interpolation = "BEZIER"
            key.handle_left_type = key.handle_right_type = "AUTO_CLAMPED"
        bone = curve.data_path.split('"')[1]
        if bone in tremor and curve.data_path.endswith("rotation_euler"):
            degrees, start, end = tremor[bone]
            # The current makes the muscles shake for as long as it runs.
            noise = curve.modifiers.new("NOISE")
            noise.strength = math.radians(degrees) * 2
            noise.scale = 1.7
            noise.phase = curve.array_index * 17.3 + len(bone) * 5.1
            noise.use_restricted_range = True
            noise.frame_start, noise.frame_end = start, end
            noise.blend_in = noise.blend_out = 2
    return action, ticks, air


def grounded(armature):
    """Pixels the hips have to go down so that the lowest foot touches the ground."""
    lowest = min((armature.pose.bones[leg].matrix @ armature.data.bones[leg].matrix_local.inverted() @ pixel(x, 24, z)).z
                 for leg, xs in ((RL, (-3.9, .1)), (LL, (-.1, 3.9))) for x in xs for z in (-2, 2))
    return lowest * 16


def sample(armature, name, scene):
    action, ticks, air = animate(armature, name)
    frames = []
    previous = {}
    for tick in range(ticks + 1):
        scene.frame_set(tick)
        root = armature.pose.bones["body"]
        drop = grounded(armature)
        frame = {}
        basis = armature.data.bones["body"].matrix_local.inverted()
        space = root.matrix @ basis
        turn = root.matrix_basis.to_euler("XYZ")
        lift = -root.matrix_basis.translation.y * 16
        height = lift if air and lift > drop * -1 else -drop
        frame["body"] = (turn, Vector((0, height, 0)))
        for bone in EXPORTED:
            pose = armature.pose.bones[bone]
            # Relative to the whole body, which the game moves by itself.
            local = space.inverted() @ pose.matrix @ armature.data.bones[bone].matrix_local.inverted()
            axes = TO_BLENDER.to_4x4()
            model = axes.inverted() @ local @ axes
            pivot = Vector(PARTS[bone][1])
            offset = (TO_BLENDER.inverted() @ (local @ pixel(*pivot) - pixel(*pivot))) * 16
            euler = model.to_euler("XYZ", previous[bone]) if bone in previous else model.to_euler("XYZ")
            previous[bone] = euler
            # In the file the vertical axis points up.
            frame[bone] = (euler, Vector((offset.x, -offset.y, offset.z)))
        frames.append(frame)
    return ticks, frames


def thin(times, values, tolerance):
    """Drops the samples that a straight line between their neighbours already explains."""
    keep = [0]
    while keep[-1] < len(times) - 1:
        start, best = keep[-1], keep[-1] + 1
        for end in range(start + 2, len(times)):
            if any(abs(values[start][a] + (values[end][a] - values[start][a]) * (i - start) / (end - start) - values[i][a]) > tolerance
                   for i in range(start + 1, end) for a in range(3)):
                break
            best = end
        keep.append(best)
    return keep


def export(name, ticks, frames):
    bones = {}
    times = [i / FPS for i in range(ticks + 1)]
    for bone in ["body", *EXPORTED]:
        turns = [[math.degrees(v) for v in frame[bone][0]] for frame in frames]
        # The game fades the last pose out towards zero, so a track that ended near 360 would spin the limb all the way back.
        spare = [360 * round(v / 360) for v in turns[-1]]
        turns = [[v - s for v, s in zip(turn, spare)] for turn in turns]
        moves = [list(frame[bone][1]) for frame in frames]
        tracks = {}
        if any(abs(v) > .05 for turn in turns for v in turn):
            tracks["rotation"] = {f"{times[i]:.4g}" if i else "0.0": {"vector": [round(v, 2) + 0 for v in turns[i]], "easing": "linear"} for i in thin(times, turns, .35)}
        if any(abs(v) > .02 for move in moves for v in move):
            tracks["position"] = {f"{times[i]:.4g}" if i else "0.0": {"vector": [round(v, 3) + 0 for v in moves[i]], "easing": "linear"} for i in thin(times, moves, .03)}
        if tracks:
            bones[bone] = tracks
    clip = {"format_version": "1.8.0", "animations": {name: {"animation_length": ticks / FPS, "bones": bones}}}
    (OUT / f"{name}.json").write_text(json.dumps(clip, separators=(",", ":")) + "\n", encoding="utf-8")


def preview(armature, name, folder, scene):
    from PIL import Image
    ticks = CLIPS[name][0]
    armature.animation_data.action = bpy.data.actions[name]
    if hasattr(armature.animation_data, "action_slot"):
        armature.animation_data.action_slot = bpy.data.actions[name].slots[0]
    camera = bpy.data.objects.get("camera")
    if camera is None:
        camera = bpy.data.objects.new("camera", bpy.data.cameras.new("camera"))
        scene.collection.objects.link(camera)
        scene.camera = camera
        camera.data.lens = 45
        scene.render.engine = "BLENDER_WORKBENCH"
        scene.display.shading.light = "STUDIO"
        scene.display.shading.color_type = "MATERIAL"
        scene.display.shading.show_cavity = True
        scene.render.resolution_x, scene.render.resolution_y = 180, 220
    shots = []
    count = 9
    for row, spot in enumerate(((1.9, -3.6, 1.5), (-3.9, -1.2, 1.3))):
        camera.location = spot
        camera.rotation_euler = (Vector((0, 0, 1.05)) - camera.location).to_track_quat("-Z", "Y").to_euler()
        for i in range(count):
            tick = round(i * ticks / (count - 1))
            scene.frame_set(tick)
            armature.location.z = 0 if CLIPS[name][3] else -grounded(armature) / 16
            scene.render.filepath = str(folder / "frame.png")
            bpy.ops.render.render(write_still=True)
            shots.append((row, i, Image.open(folder / "frame.png").convert("RGB").copy()))
    armature.location.z = 0
    sheet = Image.new("RGB", (180 * count, 440))
    for row, i, shot in shots:
        sheet.paste(shot, (180 * i, 220 * row))
    sheet.save(folder / f"{name}.png")


def main():
    options = argparse.ArgumentParser()
    options.add_argument("names", nargs="*")
    options.add_argument("--blend")
    options.add_argument("--preview")
    options = options.parse_args(sys.argv[1:])
    armature = build()
    scene = bpy.context.scene
    for name in options.names or CLIPS:
        ticks, frames = sample(armature, name, scene)
        export(name, ticks, frames)
        if options.preview:
            folder = pathlib.Path(options.preview)
            folder.mkdir(parents=True, exist_ok=True)
            preview(armature, name, folder, scene)
    if options.blend:
        bpy.ops.wm.save_as_mainfile(filepath=str(pathlib.Path(options.blend).resolve()), compress=True)


if __name__ == "__main__":
    main()
