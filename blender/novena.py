"""The big pieces of the ninth techniques, animated in Blender: the bird, the hands of the titan, the kraken, the rose...

    python blender/novena.py [--blend folder] [--preview folder] [names...]
    python blender/novena.py --from file.blend          exports a file that was retouched by hand in Blender

One scene for each technique, 1 unit = 1 block and 1 frame = 1 tick. The technique looks towards +Y, its right is +X and up
is +Z, with the place where it lands in the middle. Every bone rests with those same axes, so a turn means the same for
all of them. Blender only moves bones: SecretView.java dresses them with blocks, fire or water.

The ticks where something hits are read from Secret.java. The keys are written around them (`hit - 5`, `hit`, `hit + 3`):
every blow has its anticipation, a fast way down and a recoil, and long chains arrive late at their tips.
"""
import argparse
import json
import math
import pathlib
import re
import sys

import bpy
import numpy as np
from mathutils import Matrix, Vector

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/arcane_grimoires/ninth"
SECRETS = (ROOT / "src/main/java/com/arcanegrimoires/secret/Secret.java").read_text(encoding="utf-8")
TAU = math.tau


def timing(name):
    """@return radius, ticks and blows of a technique, as the server has them"""
    found = re.search(name.upper() + r"\s*\(([^)]*)\)", SECRETS).group(1).split(",")
    return float(found[1]), int(found[2]), [int(n) for n in found[3:]]


class Stage:
    def __init__(self, name):
        bpy.ops.wm.read_factory_settings(use_empty=True)
        self.name = name
        self.radius, self.ticks, self.blows = timing(name)
        self.scene = bpy.context.scene
        self.scene.render.fps = 20
        self.scene.frame_start, self.scene.frame_end = 0, self.ticks
        for i, tick in enumerate(self.blows):
            self.scene.timeline_markers.new(f"golpe {i}", frame=tick)
        self.rig = bpy.data.objects.new(name, bpy.data.armatures.new(name))
        self.scene.collection.objects.link(self.rig)
        self.plan, self.boxes = [], []

    def bone(self, name, at=(0, 0, 0), parent=None, box=None, size=(1, 1, 1), color=(.6, .6, .6)):
        """@param at where it rests, in the space of the scene. @param box middle of the box that shows it here, from the bone"""
        self.plan.append((name, Vector(at), parent))
        if box is not None:
            self.boxes.append((name, Vector(at) + Vector(box), size, color))
        return name

    def build(self):
        bpy.context.view_layer.objects.active = self.rig
        bpy.ops.object.mode_set(mode="EDIT")
        edit = self.rig.data.edit_bones
        for name, at, parent in self.plan:
            bone = edit.new(name)
            bone.head, bone.tail, bone.roll = at, at + Vector((0, .5, 0)), 0
            if parent:
                bone.parent = edit[parent]
        bpy.ops.object.mode_set(mode="OBJECT")
        self.rig["orden"] = json.dumps([(name, parent) for name, _, parent in self.plan])
        self.pose = self.rig.pose.bones
        for bone in self.pose:
            bone.rotation_mode = "XYZ"
        self.rig.animation_data_create()
        self.rig.animation_data.action = bpy.data.actions.new(self.name)
        for name, middle, size, color in self.boxes:
            corners = [middle + Vector((x * size[0], y * size[1], z * size[2])) / 2 for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)]
            mesh = bpy.data.meshes.new(name)
            mesh.from_pydata(corners, [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
            box = bpy.data.objects.new(name, mesh)
            self.scene.collection.objects.link(box)
            paint = bpy.data.materials.get(str(color)) or bpy.data.materials.new(str(color))
            paint.diffuse_color = (*color, 1)
            mesh.materials.append(paint)
            box.vertex_groups.new(name=name).add(range(8), 1, "REPLACE")
            box.modifiers.new("rig", "ARMATURE").object = self.rig
            box.parent = self.rig

    def key(self, name, frame, loc=None, rot=None, scale=None, ease=None, way="EASE_IN"):
        """@param loc in blocks, from where it rests. @param rot degrees around X, Y and Z. @param ease how it leaves this key"""
        bone = self.pose[name]
        if isinstance(scale, (int, float)):
            scale = (scale,) * 3
        for path, value in (("location", loc), ("rotation_euler", rot and [math.radians(v) for v in rot]), ("scale", scale)):
            if value is None:
                continue
            setattr(bone, path, value)
            bone.keyframe_insert(path, frame=frame)
            if ease:
                for curve in self.curves(name, path):
                    for point in curve.keyframe_points:
                        if abs(point.co.x - frame) < .01:
                            point.interpolation, point.easing = ease, way

    def keys(self, name, table):
        """@param table {frame: dict(loc=, rot=, scale=, ease=, way=)}"""
        for frame, pose in table.items():
            self.key(name, frame, **pose)

    def curves(self, name=None, path=None):
        action = self.rig.animation_data.action
        bag = action.layers[0].strips[0].channelbag(self.rig.animation_data.action_slot)
        if name:
            return [c for c in (bag.fcurves.find(f'pose.bones["{name}"].{path}', index=i) for i in range(3)) if c]
        return bag.fcurves

    def tremble(self, name, path, axis, amount, start, stop, speed=1.6, fade=3):
        """Shakes on top of the keys. @param amount degrees or blocks"""
        curve = self.curves(name, path)[axis]
        noise = curve.modifiers.new("NOISE")
        noise.strength = 2 * (math.radians(amount) if path == "rotation_euler" else amount)
        noise.scale, noise.phase = speed, axis * 17.3 + len(name) * 5.1 + start
        noise.use_restricted_range = True
        noise.frame_start, noise.frame_end = start, stop
        noise.blend_in = noise.blend_out = min(fade, (stop - start) / 2)

    def swing(self, name, axis, amount, period, start, stop, phase=0, fade=6, path="rotation_euler"):
        """A sine on top of the keys. @param amount degrees or blocks"""
        wave = self.curves(name, path)[axis].modifiers.new("FNGENERATOR")
        wave.use_additive, wave.function_type = True, "SIN"
        wave.amplitude = math.radians(amount) if path == "rotation_euler" else amount
        wave.phase_multiplier = TAU / period
        wave.phase_offset = phase * TAU - start * TAU / period
        wave.use_restricted_range = True
        wave.frame_start, wave.frame_end = start, stop
        wave.blend_in = wave.blend_out = min(fade, (stop - start) / 2)


# ---------- the choreographies ----------

def ash_flame(s):
    """The path of the body is that of `Secret.bird`; here it beats its wings, looks around and folds itself to fall."""
    fire, light = (.9, .35, .05), (1, .7, .2)
    s.bone("cuerpo", box=(0, 0, 0), size=(1.8, 6, 1.6), color=fire)
    s.bone("cuello", (0, 2.6, .5), "cuerpo", (0, 1.1, .3), (1.1, 2.3, 1), fire)
    s.bone("cabeza", (0, 4.9, 1.2), "cuello", (0, .6, 0), (1, 1.8, .9), light)
    for i in range(3):
        s.bone(f"cola.{i}", (0, -2.6 - 2.4 * i, 0), f"cola.{i - 1}" if i else "cuerpo", (0, -1.2, 0), (1.4 + i, 2.4, .3), fire)
    for side, tag in ((1, "R"), (-1, "L")):
        for i, long in enumerate((2.6, 2.9, 2.9)):
            x = .5 + (0, 2.6, 5.5)[i]
            s.bone(f"ala.{tag}.{i}", (side * x, 1.2, .3), f"ala.{tag}.{i - 1}" if i else "cuerpo", (side * long / 2, -1, 0), (long, 3, .3), light if i == 2 else fire)
    s.build()
    # frame: how far up each of the three pieces goes, how far back, and the twist of the whole wing
    beats = {0: ((64, 62, 58), (-26, -8, 0), 0), 11: ((58, 66, 60), (-24, -8, 0), 0), 17: ((56, 14, 16), (4, 0, 0), -10), 21: ((-40, -4, 12), (-14, -4, -4), 16),
             26: ((46, -22, -20), (14, 26, -16), -14), 28: ((52, 6, 8), (4, 4, 0), -6), 32: ((-34, -8, 16), (-12, -2, 0), 16), 36: ((30, -34, -30), (16, 32, -20), -14),
             38: ((44, 4, 6), (4, 4, 0), -6), 42: ((-26, -6, 14), (-10, 0, 0), 12), 47: ((10, 6, 10), (2, 6, 6), 0), 57: ((14, 8, 14), (4, 8, 8), 2),
             60: ((58, -14, -8), (6, 20, -8), -12), 64: ((-46, -10, 18), (-14, 0, 0), 20), 68: ((54, -18, -14), (8, 24, -10), -12), 72: ((-40, -6, 18), (-12, 0, 0), 18),
             76: ((52, 22, 24), (-4, -6, -4), -10), 80: ((26, 4, 2), (54, 12, 10), 0), 84: ((20, 2, 0), (68, 8, 6), 0), s.ticks: ((20, 2, 0), (68, 8, 6), 0)}
    for frame, (up, back, twist) in beats.items():
        for side, tag in ((1, "R"), (-1, "L")):
            for i in range(3):
                s.key(f"ala.{tag}.{i}", frame + 1.1 * i, rot=(twist if i == 0 else twist * .3, -up[i] * side, -back[i] * side))
    s.keys("cuerpo", {0: dict(loc=(0, 0, 0), rot=(0, 0, 0), scale=.05), 9: dict(scale=.7), 14: dict(rot=(18, 0, 0)), 18: dict(scale=1.1), 21: dict(loc=(0, 0, .7), rot=(-6, 0, 0)), 23: dict(scale=1),
                      28: dict(loc=(0, 0, -.5), rot=(5, 0, 0)), 32: dict(loc=(0, 0, .5), rot=(-3, 0, 0)), 38: dict(loc=(0, 0, -.4), rot=(3, 0, 0)), 42: dict(loc=(0, 0, .3), rot=(0, 7, 0)),
                      50: dict(loc=(0, 0, 0), rot=(0, 13, 0)), 57: dict(rot=(0, -11, 0)), 61: dict(loc=(0, 0, -.4), rot=(0, 0, 0)), 64: dict(loc=(0, 0, .8)), 68: dict(loc=(0, 0, -.4)), 72: dict(loc=(0, 0, .7)),
                      76: dict(loc=(0, 0, 0), rot=(0, 0, 0)), 88: dict(rot=(0, 160, 0))})
    s.keys("cuello", {0: dict(rot=(-70, 0, 0)), 12: dict(rot=(-60, 0, 0)), 18: dict(rot=(34, 0, 0)), 24: dict(rot=(-4, 0, 0)), 34: dict(rot=(4, 0, 10)), 46: dict(rot=(-16, 0, -14)), 54: dict(rot=(-18, 0, 14)),
                      62: dict(rot=(8, 0, 0)), 73: dict(rot=(30, 0, 0)), 77: dict(rot=(22, 0, 0)), 82: dict(rot=(-6, 0, 0))})
    s.keys("cabeza", {0: dict(rot=(-40, 0, 0)), 14: dict(rot=(-36, 0, 0)), 19: dict(rot=(22, 0, 0)), 26: dict(rot=(-6, 0, 0)), 36: dict(rot=(-8, 0, 14)), 48: dict(rot=(-14, 0, -20)), 56: dict(rot=(-14, 0, 18)),
                      64: dict(rot=(0, 0, 0)), 74: dict(rot=(26, 0, 0)), 78: dict(rot=(-24, 0, 0)), 84: dict(rot=(4, 0, 0))})
    for i in range(3):
        for frame, angle in ((0, -20), (16, -26), (22, 22), (28, -12), (33, 14), (39, -10), (44, 6), (56, -4), (62, 18), (66, -14), (70, 16), (76, -20), (82, 4), (88, 0)):
            s.key(f"cola.{i}", frame + 2.2 * i, rot=(angle * (.5 + .3 * i), 0, 0))
        s.swing(f"cola.{i}", 2, 6 + 3 * i, 26, 18, 84, -.12 * i)


def cutting_gale(s):
    """The eye in the sky: it wakes up, looks for its prey, goes quiet and flinches with every cut."""
    first, last = s.blows[0], s.blows[-1]
    s.bone("ojo", (0, 0, 17), box=(0, 0, 0), size=(15, 8.8, .3), color=(.7, .9, .85))
    s.bone("parpado", (0, 0, 17), "ojo", (0, 0, .2), (1, 1, 1), (.1, .3, .3))
    s.bone("iris", (0, 0, 17), "ojo", (0, 0, -.3), (7, 7, .3), (.25, .55, .5))
    s.bone("pupila", (0, 0, 17), "iris", (0, 0, -.6), (2.4, 2.4, .3), (.03, .02, .05))
    s.build()
    s.keys("ojo", {0: dict(loc=(0, 0, -16), rot=(0, 0, -70), scale=.1), 14: dict(loc=(0, 0, -5), scale=.8), 27: dict(loc=(0, 0, .8), rot=(0, 0, 6), scale=1.06), 34: dict(loc=(0, 0, 0), rot=(0, 0, 0), scale=1),
                   60: dict(loc=(0, 0, .6), rot=(4, -5, 3)), first - 10: dict(loc=(0, 0, 0), rot=(0, 0, 0)), first - 2: dict(loc=(0, 0, 1.4), scale=1)})
    # How open it is goes in the scale: it is not a thing, but a number for the game.
    s.keys("parpado", {0: dict(scale=.02), 12: dict(scale=.02), 20: dict(scale=.35), 23: dict(scale=.2), 32: dict(scale=1.08), 38: dict(scale=1), 49: dict(scale=1), 51: dict(scale=.05), 54: dict(scale=1),
                       72: dict(scale=1), 74: dict(scale=.06), 77: dict(scale=.95), first - 8: dict(scale=.5), first - 1: dict(scale=.42)})
    s.keys("iris", {0: dict(loc=(0, 0, 0), rot=(0, 0, 0)), 36: dict(loc=(0, 0, 0)), 39: dict(loc=(-2.6, .6, 0)), 46: dict(loc=(-2.4, .5, 0)), 49: dict(loc=(2.5, -.7, 0)), 58: dict(loc=(2.6, -.6, 0)), 61: dict(loc=(.4, 1.2, 0)),
                    68: dict(loc=(.4, 1.1, 0)), 71: dict(loc=(0, 0, 0)), s.ticks: dict(rot=(0, 0, 560))})
    s.keys("pupila", {0: dict(scale=.4), 34: dict(scale=1.3), 40: dict(scale=.8), first - 12: dict(scale=1), first - 2: dict(scale=.35)})
    for i, hit in enumerate(s.blows):
        side = 1 if i % 2 == 0 else -1
        great = hit == last
        s.key("ojo", hit - 1, rot=(0, 0, 0))
        s.key("ojo", hit + 1, loc=(0, 0, 1.4 - (3 if great else .9)), rot=(9 * side, -7 * side, 5 * side))
        s.key("parpado", hit - 1, scale=.45)
        s.key("parpado", hit + 1, scale=1.25 if great else .95)
        s.key("pupila", hit, scale=.3)
        s.key("pupila", hit + 2, scale=1.6 if great else .9)
    s.key("ojo", last + 6, loc=(0, 0, 0), rot=(0, 0, 0), scale=1.1)
    s.key("ojo", last + 16, loc=(0, 0, 5), scale=.6)
    s.key("parpado", last + 6, scale=.9)
    s.key("parpado", last + 13, scale=.01)
    s.key("parpado", s.ticks, scale=.01)


def primordial_stone(s):
    """They claw their way out, stretch, clap, rise together and fall with the palms on the ground."""
    clap, smash = s.blows
    rock, amber = (.28, .28, .32), (.95, .6, .1)
    for side, tag in ((1, "R"), (-1, "L")):
        s.bone(f"palma.{tag}", box=(0, 0, 3), size=(2, 5, 11), color=rock)
        for f in range(4):
            y, long = -2.15 + 1.43 * f, 1.35 if f in (0, 3) else 1.7
            for j in range(3):
                s.bone(f"dedo.{tag}.{f}.{j}", (0, y, 8.6 + long * j), f"dedo.{tag}.{f}.{j - 1}" if j else f"palma.{tag}", (0, 0, long / 2), (1.2, 1.2, long), amber if j == 1 else rock)
        for j in range(2):
            s.bone(f"pulgar.{tag}.{j}", (0, 2.6 + 1.1 * j, 4.4 + 1.9 * j), f"pulgar.{tag}.{j - 1}" if j else f"palma.{tag}", (0, .55, .95), (1.25, 1.4, 2.1), rock)
    s.build()
    # frame: apart, ahead, height, lean outwards, turn of the wrist
    palms = {0: (9, 0, -17, 26, 34), 4: (9.4, 0, -13, 30, 30), 9: (10.4, 0, -8.5, 24, 16), 12: (10.6, 0, -8.8, 20, 10), 20: (11, 0, 1.0, 9, -8), 24: (11, 0, -.3, 11, 0), clap - 7: (12.8, 0, 0, 24, 8), clap - 4: (13.2, 0, .3, 27, 10),
             clap: (1.55, 0, 0, 0, 0), clap + 2: (1.95, 0, .2, 3, 0), clap + 4: (1.5, 0, 0, 0, 0), clap + 9: (1.5, 0, -.8, -1, 0), smash - 13: (2.6, 1.2, 7, -20, 0), smash - 8: (6.6, 2.7, 13.5, -66, 0), smash - 5: (7, 2.7, 14.6, -72, 0),
             smash: (7.4, 2.7, 1, -90, 0), smash + 2: (7.4, 2.7, 1.9, -88, 0), smash + 4: (7.4, 2.7, .9, -90, 0), smash + 14: (7.6, 2.7, .7, -90, 0), smash + 26: (10, 2.7, -3, -78, 0), s.ticks: (11, 2.7, -9, -66, 0)}
    fast = {clap - 4: "CUBIC", smash - 5: "CUBIC"}
    for frame, (apart, ahead, high, lean, turn) in palms.items():
        for side, tag in ((1, "R"), (-1, "L")):
            # The left one is always a little late, except when they hit.
            late = 0 if tag == "R" or frame >= clap - 4 or frame == 0 else 1.6
            s.key(f"palma.{tag}", frame + late, loc=(apart * side, ahead * side, high), rot=(0, lean * side, turn * side), ease=fast.get(frame))
    # frame: how closed each knuckle is, and how open the hand
    curls = {0: ((70, 80, 60), 0), 7: ((38, 62, 48), 10), 11: ((58, 72, 54), 4), 19: ((-12, 6, 6), 16), 25: ((8, 12, 10), 7), clap - 4: ((-20, -8, -4), 12), clap: ((-6, 0, 0), 1), clap + 1.5: ((-20, -6, -4), 5), clap + 5: ((2, 2, 2), 0),
             clap + 12: ((22, 26, 18), 0), smash - 6: ((-16, 6, 14), 10), smash: ((-4, 0, 0), 9), smash + 2: ((-22, -8, -4), 12), smash + 5: ((1, 0, 0), 10), smash + 14: ((14, 30, 26), 5), smash + 28: ((44, 60, 50), 0), s.ticks: ((50, 60, 50), 0)}
    for frame, (curl, spread) in curls.items():
        for side, tag in ((1, "R"), (-1, "L")):
            for f in range(4):
                late = 0 if abs(frame - clap) < 1 or abs(frame - smash) < 1 else (3 - f) * .7
                for j in range(3):
                    s.key(f"dedo.{tag}.{f}.{j}", max(0, frame + late + .4 * j * (late > 0)), rot=(-(f - 1.5) * spread / 1.5 if j == 0 else 0, -curl[j] * side, 0))
            for j in range(2):
                s.key(f"pulgar.{tag}.{j}", frame, rot=(-spread * 1.2 if j == 0 else 0, -(curl[j] * .55 + (10 if j == 0 else 4)) * side, 0))
    for tag in "RL":
        s.tremble(f"palma.{tag}", "location", 0, .16, 2, 18, 1.3)
        s.tremble(f"palma.{tag}", "location", 2, .22, smash - 9, smash - 4, 1.1, 1)


ARM_PIECES, PIECE = 17, .92


def abyssal_tides(s):
    """Eight arms. A pose is the heading of every piece, from the root to the tip, and it reaches the tip late, like a whip."""
    close = s.blows[-1]
    skin, belly = (.08, .32, .32), (.25, .6, .55)
    n = ARM_PIECES
    for arm in range(8):
        # Each one in its own place: +Y is the way to the middle. The game puts them around the pool.
        for k in range(n):
            wide = 1.95 - 1.45 * k / (n - 1)
            s.bone(f"brazo.{arm}.{k}", (0, 0, PIECE * k), f"brazo.{arm}.{k - 1}" if k else None, (0, 0, PIECE / 2), (wide, wide, PIECE), belly if k % 3 == 2 else skin)
    s.build()

    def share(lean, curl, wave=0, phase=0, power=2):
        out = []
        for k in range(n):
            t = k / (n - 1)
            out.append(lean * min(1, (k + 1) / 4) + curl * t ** power + wave * math.sin(phase + 5.2 * t) * min(1, t * 2.5))
        return out

    def key(arm, frame, heading, whip, side=0, ease=None, height=None, twist=0):
        before = 0
        for k, angle in enumerate(heading):
            at = frame + whip * k
            loc = (0, 0, height) if k == 0 and height is not None else None
            s.key(f"brazo.{arm}.{k}", at, loc=loc, rot=(-math.degrees(angle - before), side * math.sin(1.1 + 4 * k / n) * 3.2, twist if k == 0 else 0), ease=ease)
            before = angle

    for arm in range(8):
        hit, up = s.blows[arm], arm * .8
        lazy = 1 if arm % 2 else -1
        key(arm, 0, share(0, 6.5, power=1), 0, height=-17)
        key(arm, 7 + up, share(.05, .5), .1, height=-17)
        s.key(f"brazo.{arm}.0", 17 + up, loc=(0, 0, .5))
        s.key(f"brazo.{arm}.0", 22 + up, loc=(0, 0, 0))
        key(arm, 15 + up, share(-.18, .2, .25, 1), .25, lazy)
        key(arm, 25 + up * .4, share(-.42, 2.5, .2, 3), .15, -lazy)
        # It goes on swaying until it is its turn, each one at its own pace.
        beat, frame = 0, 34 + up * .4
        while frame < hit - 15:
            key(arm, frame, share(-.30 - .1 * (beat % 2), 1.3 + 1.0 * (beat % 2), .32, 2.2 * beat + arm), .12, lazy * (1 if beat % 2 else -1))
            beat, frame = beat + 1, frame + 10
        if hit - 13 > 25 + up * .4 + 3:
            key(arm, hit - 12, share(-.36, 1.5, .1, 0), .06, lazy)
        key(arm, hit - 6.5, share(-.78, -.55 if hit > 40 else .3), .05, 0)                    # back, with the tip behind
        key(arm, hit - 3, share(.35, -1.5), .04, 0)                                          # the root is already coming, the tip hangs back
        key(arm, hit - .8, share(1.62, 0), .047, 0)
        key(arm, hit + 2, share(1.44, .34), .05, 0)                                          # it bounces
        key(arm, hit + 4.5, share(1.60, 0), .05, 0)
        if hit + 9 < close - 20:
            key(arm, hit + 9, share(1.2, .9, .25, 0), .2, lazy)
            key(arm, hit + 18, share(-.25, 2.2, .3, 1), .18, -lazy)
            beat, frame = 0, hit + 29
            while frame < close - 19:
                key(arm, frame, share(-.34 + .1 * (beat % 2), 1.4 + .9 * (beat % 2), .34, 2.4 * beat + arm), .12, lazy * (1 if beat % 2 else -1))
                beat, frame = beat + 1, frame + 10
        else:
            key(arm, hit + 9, share(.7, .8, .2, 0), .1, lazy)
        if hit + 13 < close - 9:
            key(arm, close - 9, share(-.62, .9), .04, 0)                                     # all of them open at once
        key(arm, close - .5, share(.46, 2.75), .03, 0, twist=0)                                # and close
        for beat in range(3):
            key(arm, close + 4 + 6 * beat, share(.40, 2.55), .03, 0)
            key(arm, close + 7 + 6 * beat, share(.50, 2.95), .03, 0)
        s.key(f"brazo.{arm}.0", close + 10, loc=(0, 0, 0), ease="QUAD")
        s.key(f"brazo.{arm}.0", s.ticks - 2, loc=(0, 0, -15))


def crimson_lightning(s):
    """The lance over the head of the caster, along what they look at. It is born, turns, goes back and leaves."""
    red = (.85, .12, .2)
    s.bone("lanza", box=(0, 0, 0), size=(.5, 9.5, .5), color=red)
    for i in range(3):
        s.bone(f"aro.{i}", (0, -3 + 2.6 * i, 0), "lanza", (0, 0, 0), (3 + i, .15, 3 + i), (.4, .05, .1))
    s.build()
    leaves = int(re.search(r"LANCE_LEAVES = (\d+)", SECRETS).group(1))
    s.keys("lanza", {0: dict(loc=(0, 0, -1.6), rot=(86, 0, 0), scale=.05), 7: dict(loc=(0, 0, .6), rot=(80, 200, 0), scale=.55), 13: dict(loc=(0, 0, .9), rot=(34, 420, 24), scale=.8), 19: dict(loc=(0, 0, .3), rot=(-5, 640, -4), scale=1.08),
                     23: dict(loc=(0, 0, 0), rot=(0, 800, 0), scale=1), leaves - 2: dict(loc=(0, -4.2, .25), rot=(3, 1360, 0), scale=1.05, ease="EXPO"), leaves + 1: dict(loc=(0, 3, 0), rot=(0, 1500, 0), scale=(.8, 1.3, .8))})
    s.tremble("lanza", "location", 0, .14, 16, leaves - 1, 1.1)
    s.tremble("lanza", "location", 2, .14, 16, leaves - 1, 1.1)
    for i in range(3):
        s.keys(f"aro.{i}", {0: dict(loc=(0, 0, 0), rot=(0, 0, 0), scale=.05), 6 + 3 * i: dict(scale=.05), 14 + 3 * i: dict(scale=1.35), 19 + 3 * i: dict(loc=(0, 0, 0), scale=1),
                            leaves - 3: dict(loc=(0, 1.2 - .5 * i, 0), scale=.62), leaves + 1: dict(loc=(0, -1.5 * i, 0), rot=(0, 260 * (1 if i % 2 else -1), 0), scale=1.7)})
        s.swing(f"aro.{i}", 0, 14, 17, 8, leaves - 3, i / 3)
        s.swing(f"aro.{i}", 2, 14, 17, 8, leaves - 3, i / 3 + .25)


PETALS, JOINTS = (5, 6, 7, 8), 4


def thornwood(s):
    """Layer after layer it opens; it waits a little too open, shuts from the inside out, swallows, bursts and withers."""
    shut, burst = s.blows
    s.bone("flor", box=(0, 0, .5), size=(1.5, 1.5, 1), color=(.2, .35, .1))
    s.bone("cierre")
    for layer, count in enumerate(PETALS):
        step, foot = (5.2 + 1.25 * layer) / JOINTS, .35 + .22 * layer
        for i in range(count):
            base = s.bone(f"petalo.{layer}.{i}", (0, 0, 0), "flor")
            for j in range(JOINTS):
                wide = step * JOINTS * .8 * math.sin(math.pi * (.13 + .8 * (j + .5) / JOINTS))
                s.bone(f"{base}.{j}", (foot, 0, .1 + .05 * layer + step * j), f"{base}.{j - 1}" if j else base, (0, 0, step / 2), (.15, wide, step), (.75 - .1 * layer, .08, .22 + .04 * j))
    s.build()

    def headings(layer, closed, open_more=0, droop=0):
        flat = 1.05 + .17 * layer + open_more
        lean = flat + (.13 + .06 * layer - flat) * closed
        out = []
        for j in range(JOINTS):
            t = (j + .5) / JOINTS
            out.append(lean + closed * .95 * (1 - 2.1 * t) + (1 - closed) * (.75 * t * t - .55 * (1 - t)) + droop * t * t)
        return out

    # frame: closed, how much further than open, how much the edges hang, turn of the whole layer
    story = {0: (1, 0, 0, -150), 8: (1, 0, 0, -110), 20: (.35, 0, -.4, -34), 28: (-.06, .10, .15, 6), 34: (0, 0, 0, 0), 41: (.05, 0, -.1, -3), shut - 8: (0, .16, .35, 9), shut - 5: (0, .2, .4, 11), shut: (1, 0, 0, -40),
             shut + 2: (.93, 0, 0, -36), shut + 5: (1, 0, 0, -42), burst - 7: (1, 0, 0, -44), burst - 2: (1.05, 0, 0, -58), burst + 3: (-.1, .3, .7, 14), burst + 8: (0, .12, .3, 0), burst + 18: (0, .22, .9, 4), s.ticks: (0, .35, 1.9, 10)}
    for frame, (closed, more, droop, turn) in story.items():
        for layer, count in enumerate(PETALS):
            opening = frame < shut - 8
            for i in range(count):
                name = f"petalo.{layer}.{i}"
                late = ((3 - layer) * 2.2 + i * .5) if 0 < frame and opening else (layer * .5 if frame < burst else i * .25) if frame not in (0, shut) else 0
                at = min(frame + late, s.ticks)
                s.key(name, at, rot=(0, 0, math.degrees(TAU * (i + layer * .5) / count) + 57.3 * layer + turn * (1 if layer % 2 == 0 else .7)))
                before = 0
                for j, angle in enumerate(headings(layer, closed, more, droop)):
                    s.key(f"{name}.{j}", min(at + (.5 * j if frame not in (0, shut) else 0), s.ticks), rot=(0, math.degrees(angle - before), 0), ease="QUAD" if frame == shut - 5 else None)
                    before = angle
    for layer, count in enumerate(PETALS):
        for i in range(count):
            for j in range(1, JOINTS):
                s.swing(f"petalo.{layer}.{i}.{j}", 1, 2.2, 23 + 2 * layer, 24, shut - 6, i / count - .1 * j)
    s.keys("flor", {0: dict(loc=(0, 0, -2), scale=.03), 9: dict(loc=(0, 0, 0), scale=(.4, .4, .55)), 24: dict(scale=1.04), 30: dict(scale=1), shut - 5: dict(scale=(1.05, 1.05, .94)), shut: dict(scale=(.92, .92, 1.12)), shut + 4: dict(scale=1)})
    for sip in range(5):
        # It swells from below and squeezes, twelve ticks a gulp, as the server counts them.
        at = shut + 12 * (sip + 1)
        s.key("flor", at - 5, scale=(1.12, 1.12, .9))
        s.key("flor", at, scale=(.93, .93, 1.1))
    s.keys("flor", {burst - 3: dict(scale=(1.24, 1.24, .84)), burst + 2: dict(scale=1.12), burst + 9: dict(loc=(0, 0, 0), scale=1), burst + 20: dict(scale=.95), s.ticks: dict(loc=(0, 0, -1.5), scale=.04)})
    s.tremble("flor", "location", 0, .12, burst - 12, burst, 1.1)
    s.tremble("flor", "location", 1, .12, burst - 12, burst, 1.1)
    # A number for the game: how closed it is.
    s.keys("cierre", {0: dict(loc=(0, 0, 0)), shut - 5: dict(loc=(0, 0, 0), ease="QUAD"), shut: dict(loc=(1, 0, 0)), burst: dict(loc=(1, 0, 0)), burst + 4: dict(loc=(0, 0, 0))})


def eternal_winter(s):
    """Twelve spires and twelve small ones break the ground one after another, overshoot and settle. The bells shake them."""
    sealed, broken = s.blows
    for i in range(24):
        small = i >= 12
        angle, far, tall = TAU * (i % 12 + (.5 if small else 0)) / 12, s.radius + (.4 if small else 0), 6 if small else 14
        s.bone(f"aguja.{i}", (math.cos(angle) * far, math.sin(angle) * far, 0), None, (0, 0, tall / 2), (1.2 if small else 2, 1.2 if small else 2, tall), (.6, .8, 1))
    s.bone("boveda")
    s.bone("clave", (0, 0, 20), None, (0, 0, 0), (1.5, 1.5, 2.4), (.9, .95, 1))
    s.bone("copo", box=(0, 0, .05), size=(20, .4, .1), color=(.8, .95, 1))
    s.build()
    for i in range(24):
        small, name, start = i >= 12, f"aguja.{i}", 3 + (i % 12) * 2 + (8 if i >= 12 else 0)
        angle = TAU * (i % 12 + (.5 if small else 0)) / 12
        out = lambda degrees: (-math.sin(angle) * degrees, math.cos(angle) * degrees, 0)
        lean = 13 if i % 2 else 9
        s.keys(name, {0: dict(loc=(0, 0, -3), rot=out(lean), scale=(1, 1, .01)), start: dict(loc=(0, 0, -3), rot=out(lean), scale=(1.3, 1.3, .01)), start + 3: dict(scale=(.86, .86, .62)), start + 6: dict(loc=(0, 0, .5), rot=out(-3), scale=(.92, .92, 1.16)),
                      start + 9: dict(loc=(0, 0, 0), rot=out(1.2), scale=(1.05, 1.05, .95)), start + 12: dict(rot=(0, 0, 0), scale=1)})
        for bell in (sealed, 60, 76):
            if bell > start + 13:
                s.keys(name, {bell - 1: dict(rot=(0, 0, 0), scale=1), bell + 1: dict(rot=out(2.4), scale=(1.07, 1.07, .97)), bell + 4: dict(rot=out(-1.2), scale=(.98, .98, 1.02)), bell + 8: dict(rot=(0, 0, 0), scale=1)})
        s.keys(name, {broken - 9: dict(loc=(0, 0, 0), rot=(0, 0, 0), scale=1), broken - 1: dict(loc=(0, 0, -.5), rot=out(-3.5), scale=(1.08, 1.08, .96)), broken + 1: dict(loc=(0, 0, 0), rot=out(4))})
        for axis in (0, 1):
            s.tremble(name, "rotation_euler", axis, 1.4, broken - 9, broken, 1.0, 4)
    # Numbers for the game: how much of the vault is drawn, and of the snowflake.
    s.keys("boveda", {0: dict(loc=(0, 0, 0)), 23: dict(loc=(0, 0, 0)), 30: dict(loc=(.42, 0, 0)), 33: dict(loc=(.46, 0, 0)), sealed: dict(loc=(1, 0, 0)), broken: dict(loc=(1, 0, 0)), broken + 2: dict(loc=(0, 0, 0))})
    s.keys("clave", {0: dict(loc=(0, 0, 9), rot=(0, 0, 0), scale=.05), 26: dict(loc=(0, 0, 9), scale=.05), 32: dict(loc=(0, 0, 6), rot=(0, 0, 160), scale=1.5, ease="QUAD"), sealed: dict(loc=(0, 0, -.9), rot=(0, 0, 360), scale=1), sealed + 3: dict(loc=(0, 0, .3)), sealed + 7: dict(loc=(0, 0, 0)),
                     broken - 8: dict(loc=(0, 0, 0), rot=(0, 0, 460), scale=1), broken - 1: dict(loc=(0, 0, 1.4), scale=1.7), broken + 2: dict(loc=(0, 0, -6), rot=(0, 0, 640), scale=.05)})
    s.keys("copo", {0: dict(rot=(0, 0, -120), scale=.02), 8: dict(rot=(0, 0, -100), scale=.02), 26: dict(rot=(0, 0, -20), scale=.7), sealed: dict(rot=(0, 0, 0), scale=1.05), sealed + 5: dict(scale=1), broken: dict(rot=(0, 0, 14), scale=1), broken + 6: dict(rot=(0, 0, 60), scale=1.5), s.ticks: dict(scale=1.5)})


def phantom_steel(s):
    """The sword is forged turning in the sky, stops, takes a breath upwards and falls. Then it rings with every pulse."""
    lands, pulses = s.blows[0], s.blows[1:]
    leaves = pulses[-1] + 12
    s.bone("espada", box=(0, 0, 13), size=(3.6, 1.2, 26), color=(.8, .83, .9))
    s.bone("guarda", (0, 0, 27), "espada", (0, 0, 4), (13, 1.4, 1.6), (.95, .75, .2))
    for blow in range(len(pulses)):
        for i in range(12):
            angle = TAU * i / 12 + (blow + 1) * .26
            s.bone(f"caballero.{blow}.{i}", (math.cos(angle) * (7 + blow), math.sin(angle) * (7 + blow), 0), None, (0, 0, 3.2), (.5, .2, 6.4), (.6, .7, .9))
    s.build()
    s.keys("espada", {0: dict(loc=(0, 0, 34), rot=(16, 10, -300), scale=1), 13: dict(loc=(0, 0, 28), rot=(7, -6, -60)), 22: dict(loc=(0, 0, 26), rot=(0, 0, 0)), lands - 12: dict(loc=(0, 0, 26.2), rot=(0, 0, 0)), lands - 6: dict(loc=(0, 0, 30.5), rot=(0, 0, 0), ease="QUAD"),
                      lands: dict(loc=(0, 0, -5), rot=(0, 0, 0), scale=(1, 1, 1))})
    # It quivers like a blade that has just been nailed.
    for i in range(7):
        force = 3.4 * .62 ** i
        s.key("espada", lands + 1.5 + 2 * i, rot=(force * (1 if i % 2 else -1) * .5, force * (1 if i % 2 else -1), 0))
    s.key("espada", lands + 17, rot=(0, 0, 0))
    for hit in pulses:
        s.keys("espada", {hit - 6: dict(loc=(0, 0, -5), rot=(0, 0, 0)), hit - 2: dict(loc=(0, 0, -3.6), ease="QUAD"), hit: dict(loc=(0, 0, -5.5), rot=(0, 0, 0)), hit + 1.5: dict(rot=(1, 1.7, 0)), hit + 3.5: dict(rot=(-.6, -1.1, 0)), hit + 5.5: dict(loc=(0, 0, -5), rot=(.3, .6, 0)), hit + 8: dict(rot=(0, 0, 0))})
    s.keys("espada", {leaves: dict(loc=(0, 0, -5), rot=(0, 0, 0)), leaves + 4: dict(loc=(0, 0, -5.8)), s.ticks: dict(loc=(0, 0, 9), rot=(0, 0, 90))})
    s.keys("guarda", {0: dict(rot=(0, 0, 120)), 20: dict(rot=(0, 0, 0)), lands: dict(rot=(0, 0, 0))})
    for blow, hit in enumerate(pulses):
        for i in range(12):
            name, angle, late = f"caballero.{blow}.{i}", TAU * i / 12 + (blow + 1) * .26, (i * 5 % 12) * .16
            out = lambda degrees: (-math.sin(angle) * degrees, math.cos(angle) * degrees, 0)
            s.keys(name, {0: dict(loc=(0, 0, -8), rot=out(-14)), hit - 1: dict(loc=(0, 0, -8), rot=out(-14)), hit + 2 + late: dict(loc=(0, 0, 1.4), rot=out(20)), hit + 5 + late: dict(loc=(0, 0, .2), rot=out(13)), hit + 9: dict(loc=(0, 0, 0), rot=out(16)), hit + 16: dict(loc=(0, 0, -8), rot=out(26))})


def shadow_eclipse(s):
    """The mouth comes up already hungry: before each bite it opens beyond its limit, and after the second one it chews."""
    first, second, third = s.blows
    s.bone("boca", box=(0, 0, -1), size=(1, 1, 1), color=(.1, .02, .1))
    for side, tag in ((1, "A"), (-1, "B")):
        s.bone(f"mandibula.{tag}", (0, 0, 0), "boca", (0, side * s.radius * .55, 0), (s.radius * 1.9, s.radius * 1.1, 1.6), (.12, .05, .2))
        for i in (-2, -1, 0, 1, 2):
            s.boxes.append((f"mandibula.{tag}", Vector((i * 3.2, side * s.radius * math.sqrt(max(0, 1 - (i * .33) ** 2)), 1.8)), (.9, .9, 3), (.9, .85, .75)))
    for side, tag in ((1, "R"), (-1, "L")):
        s.bone(f"ojo.{tag}", (side * 4.6, s.radius + 1.5, 10.5), None, (0, 0, 0), (4, .3, 2), (.7, .4, 1))
    s.build()
    # frame: how closed each half is, in degrees from flat on the ground. The far one works more.
    tilt = {0: (-52, -52), 9: (-52, -52), 20: (16, 12), 24: (6, 6), first - 9: (0, 2), first - 4: (-18, -14), first: (88, 88), first + 2: (80, 82), first + 4: (87, 87), first + 9: (30, 34),
            second - 5: (-14, -12), second: (88, 88), second + 2: (78, 80), second + 5: (66, 88), second + 8: (87, 70), second + 11: (68, 87), second + 14: (84, 76), third - 6: (-26, -22), third - 4: (-28, -24), third: (91, 91),
            third + 3: (87, 87), third + 6: (91, 91), s.ticks: (91, 91)}
    for frame, (far, near) in tilt.items():
        fast = "CUBIC" if frame in (first - 4, second - 5, third - 4) else None
        for tag, angle, sign in (("A", far, 1), ("B", near, -1)):
            chew = 7 * sign * (1 if (frame - second) % 2 else -1) if second + 4 < frame < third - 7 else 0
            s.key(f"mandibula.{tag}", frame, rot=(angle * sign, 0, chew), ease=fast)
    s.tremble("mandibula.A", "rotation_euler", 0, 2.2, first - 11, first - 3, 1.2, 2)
    s.tremble("mandibula.B", "rotation_euler", 0, 2.2, first - 11, first - 3, 1.2, 2)
    s.keys("boca", {0: dict(loc=(0, 0, -5), rot=(0, 0, 0), scale=.1), 8: dict(loc=(0, 0, -5), scale=.4), 19: dict(loc=(0, 0, .5), scale=1.04), 24: dict(loc=(0, 0, -.4), rot=(0, 0, 0), scale=1), first - 4: dict(loc=(0, 0, -1.6)), first: dict(loc=(0, 0, 1)), first + 6: dict(loc=(0, 0, -.6), rot=(0, 0, -6)),
                    second - 5: dict(loc=(0, 0, -1.6), rot=(0, 0, 5)), second: dict(loc=(0, 0, 1), rot=(0, 0, 0)), third - 4: dict(loc=(0, 0, -2.6), rot=(0, 0, 0)), third: dict(loc=(0, 0, 2.6)), third + 6: dict(loc=(0, 0, 1.6)),
                    third + 9: dict(loc=(0, 0, 2.2), rot=(0, 0, 0), ease="QUAD"), s.ticks: dict(loc=(0, 0, -15), rot=(0, 0, 24), scale=1)})
    for side, tag in ((1, "R"), (-1, "L")):
        eye = {0: dict(loc=(0, 0, -7), scale=(.1, 1, .02)), 14: dict(loc=(0, 0, -5), scale=(.4, 1, .02)), 21: dict(scale=(1, 1, .25)), 23: dict(scale=(1, 1, .1)), 28: dict(loc=(0, 0, .5), scale=(1, 1, 1.1)), first - 4: dict(loc=(0, 0, 0), scale=(1.12, 1, 1.35)),
               first: dict(loc=(-.5 * side, 0, -1.3), scale=(.95, 1, .4)), first + 8: dict(loc=(0, 0, 0), scale=(1, 1, 1)), second - 6: dict(scale=(1.1, 1, 1.3)), second: dict(loc=(-.5 * side, 0, -1.3), scale=(.95, 1, .35)), second + 7: dict(loc=(0, 0, 0), scale=(1, 1, .55)),
               third - 5: dict(loc=(.5 * side, 0, 1.2), scale=(1.25, 1, 1.6)), third: dict(loc=(-.8 * side, 0, -2), scale=(1, 1, .3)), third + 6: dict(loc=(0, 0, -.6), scale=(1, 1, .7)), third + 12: dict(scale=(1, 1, .35)), third + 19: dict(loc=(0, 0, -1.5), scale=(.8, 1, .01)), s.ticks: dict(scale=(.1, 1, .01))}
        s.keys(f"ojo.{tag}", eye)
        s.swing(f"ojo.{tag}", 2, .25, 34, 26, third - 6, 0, path="location")


def eternal_clock(s):
    """The long hand takes a run-up before every chime, goes past the hour and comes back; the tower feels it."""
    s.bone("minutero", box=(0, s.radius * .37, .3), size=(.7, s.radius * .74, .4), color=(1, .8, .2))
    s.bone("horario", box=(0, s.radius * .23, .5), size=(.9, s.radius * .46, .4), color=(.8, .55, .1))
    s.bone("torre", (0, s.radius + 1, 9.5), None, (0, 0, 0), (17, .5, 17), (.35, .25, .1))
    s.bone("suelo", box=(0, 0, 0), size=(2 * s.radius, 2 * s.radius, .1), color=(.25, .18, .08))
    s.build()
    last = s.blows[-1]
    s.keys("suelo", {0: dict(rot=(0, 0, 150), scale=.02), 11: dict(scale=1.06), 15: dict(rot=(0, 0, 0), scale=1)})
    s.keys("torre", {0: dict(loc=(0, 0, 26), rot=(-28, 0, 0), scale=.1), 8: dict(loc=(0, 0, 12), scale=.8, ease="QUAD"), 14: dict(loc=(0, 0, -1), rot=(5, 0, 0), scale=(1.08, 1, .92)), 17: dict(loc=(0, 0, .5), rot=(-2, 0, 0), scale=1), 19: dict(loc=(0, 0, 0), rot=(0, 0, 0))})
    s.keys("minutero", {0: dict(rot=(0, 0, 0)), s.blows[0] - 1: dict(rot=(0, 0, 0))})
    s.keys("horario", {0: dict(rot=(0, 0, 0)), s.blows[0] - 1: dict(rot=(0, 0, 0))})
    for i, hit in enumerate(s.blows):
        great, angle, slow = hit == last, -30 * i, 15 * i
        if i:
            back = 26 if great else 7
            s.key("minutero", hit - (9 if great else 2.6), rot=(0, 0, -30 * (i - 1) + back), ease="QUAD")
            s.key("minutero", hit, rot=(0, 0, angle - (0 if great else 5)))
            s.key("minutero", hit + 1.6, rot=(0, 0, angle + (3 if great else 2)))
            s.key("minutero", hit + 3.4, rot=(0, 0, angle))
            s.key("horario", hit - 1, rot=(0, 0, slow - 15))
            s.key("horario", hit + 1.5, rot=(0, 0, slow + 3))
            s.key("horario", hit + 3.5, rot=(0, 0, slow))
        side = 1 if i % 2 else -1
        if not great:
            s.key("torre", hit, rot=(0, 0, 0), loc=(0, 0, 0))
            s.key("torre", hit + 2, rot=(1 + .25 * i, (1.5 + .35 * i) * side, 0), loc=(0, 0, -.25))
            s.key("torre", hit + 5, rot=(0, -(.6 + .15 * i) * side, 0), loc=(0, 0, .1))
    s.keys("torre", {last - 8: dict(loc=(0, 0, 0), rot=(0, 0, 0), scale=1), last - 2: dict(loc=(0, 1, 2), rot=(12, 0, 0), scale=1.08, ease="QUAD"), last: dict(loc=(0, -.5, -.6), rot=(-7, 0, 0), scale=1.14), last + 4: dict(loc=(0, 0, 0), rot=(2, 0, 0), scale=1),
                     s.ticks: dict(loc=(0, 1.5, -4), rot=(30, 0, 14), scale=.9)})


def sovereign_gravity(s):
    """The moon resists: it hangs, shudders, lets go, and is squashed when it lands. Then it breaks from inside."""
    lands, breaks = s.blows
    s.bone("luna", box=(0, 0, 0), size=(10, 10, 10), color=(.85, .85, .65))
    for i in range(3):
        s.bone(f"orbita.{i}", (0, 0, 0), "luna", (0, 0, 0), (17 + 2.6 * i, 17 + 2.6 * i, .3), (.6, .4, .85))
    s.build()
    s.keys("luna", {0: dict(loc=(0, 0, 58), rot=(0, 0, 0), scale=.05), 10: dict(loc=(0, 0, 53), scale=1.08), 15: dict(loc=(0, 0, 50.5), rot=(4, 8, 30), scale=1), 34: dict(loc=(0, 0, 42), rot=(12, 20, 80)), 46: dict(loc=(0, 0, 36), rot=(14, 24, 104)), 54: dict(loc=(0, 0, 34.5), rot=(12, 22, 112)),
                    58: dict(loc=(0, 0, 35.8), rot=(8, 20, 114), scale=1, ease="CUBIC"), lands: dict(loc=(0, 0, 5.4), rot=(38, 34, 140), scale=(.96, .96, 1.06)), lands + 2: dict(loc=(0, 0, 3.9), scale=(1.12, 1.12, .84)), lands + 5: dict(loc=(0, 0, 4.6), rot=(40, 35, 143), scale=(.97, .97, 1.05)),
                    breaks: dict(loc=(0, 0, 4.3), rot=(40, 35, 144), scale=1.1), s.ticks: dict(loc=(0, 0, 4.3), scale=1.1)})
    for axis in range(3):
        s.tremble("luna", "location", axis, .5, 42, 59, 1.1, 5)
        s.tremble("luna", "location", axis, .3, lands + 3, breaks, 1.0, 2)
    for i in range(3):
        name, turn = f"orbita.{i}", 1 if i % 2 else -1
        s.keys(name, {0: dict(rot=(20 + 25 * i, 14 * turn, 0), scale=.1), 16 + 3 * i: dict(scale=1.12), 22 + 3 * i: dict(scale=1), 50: dict(rot=(52 + 30 * i, 40 * turn, 160 * turn), scale=.94), 58: dict(rot=(74 + 34 * i, 52 * turn, 210 * turn), scale=1.1),
                      lands: dict(rot=(90 + 10 * i, 60 * turn, 330 * turn), scale=.86), lands + 3: dict(scale=1.3), breaks: dict(rot=(94 + 10 * i, 64 * turn, 420 * turn), scale=1.55), s.ticks: dict(scale=1.55)})


SCENES = {f.__name__: f for f in (ash_flame, cutting_gale, primordial_stone, abyssal_tides, crimson_lightning, thornwood, eternal_winter, phantom_steel, shadow_eclipse, eternal_clock, sovereign_gravity)}


# ---------- export ----------

def sample(rig, scene):
    """@return for each bone, one row per tick: place inside its parent, turn as a quaternion, and size over that of its parent"""
    order = json.loads(rig["orden"])
    tracks = {name: [] for name, _ in order}
    for tick in range(scene.frame_end + 1):
        scene.frame_set(tick)
        stand = {}
        for name, parent in order:
            bone = rig.pose.bones[name]
            at, turn, _ = bone.matrix.decompose()
            size = Vector(bone.scale)
            if parent:
                above, tilt, big = stand[parent]
                back = tilt.inverted()
                local, spin = back @ (at - above), back @ turn
                local, whole = Vector(a / b for a, b in zip(local, big)), Vector(a * b for a, b in zip(size, big))
            else:
                local, spin, whole = at, turn, size
            stand[name] = at, turn, whole
            row = tracks[name]
            if row and sum(a * b for a, b in zip(row[-1][3:7], spin)) < 0:
                spin = -spin
            row.append([*local, *spin, *size])
    return order, {name: np.array(rows) for name, rows in tracks.items()}


def thin(rows, slack, digits):
    """Leaves out the ticks that a straight line already gives. @return [value...] when it never moves, or [[tick, value...]...]"""
    if (rows.max(0) - rows.min(0)).max() < slack:
        return [round(float(v), digits) + 0 for v in rows[0]]
    keep, todo = {0, len(rows) - 1}, [(0, len(rows) - 1)]
    while todo:
        a, b = todo.pop()
        if b - a < 2:
            continue
        way = np.linspace(0, 1, b - a + 1)[1:-1, None]
        off = np.abs(rows[a] + (rows[b] - rows[a]) * way - rows[a + 1:b]).max(1)
        far = int(off.argmax())
        if off[far] > slack:
            keep.add(a + 1 + far)
            todo += [(a, a + 1 + far), (a + 1 + far, b)]
    return [[i, *(round(float(v), digits) + 0 for v in rows[i])] for i in sorted(keep)]


def export(rig, scene, folder=OUT):
    order, tracks = sample(rig, scene)
    lines = []
    for name, parent in order:
        rows, entry = tracks[name], {}
        if parent:
            entry["parent"] = parent
        for tag, part, slack, digits, still in (("p", rows[:, :3], .015, 3, [0, 0, 0]), ("q", rows[:, 3:7], .004, 4, [1, 0, 0, 0]), ("s", rows[:, 7:], .006, 3, [1, 1, 1])):
            track = thin(part, slack, digits)
            if track != still:
                entry[tag] = track
        lines.append(f"{json.dumps(name)}:{json.dumps(entry, separators=(',', ':'))}")
    marks = {m.name: m.frame for m in scene.timeline_markers}
    folder.mkdir(parents=True, exist_ok=True)
    path = folder / f"{rig.name}.json"
    path.write_text(f'{{"ticks":{scene.frame_end},"marks":{json.dumps(marks)},"bones":{{\n' + ",\n".join(lines) + "\n}}\n", encoding="utf-8", newline="\n")
    print(rig.name, len(order), "huesos,", path.stat().st_size // 1024, "KB")


VIEWS = {"ash_flame": ((14, 17, 7), (0, 0, 0)), "cutting_gale": ((14, -18, 2), (0, 0, 15)), "primordial_stone": ((14, -30, 12), (0, 0, 5)), "abyssal_tides": ((26, -4, 7), (0, 5, 5)), "crimson_lightning": ((11, -9, 4), (0, 0, 0)),
         "thornwood": ((0, -19, 11), (0, 0, 3)), "eternal_winter": ((18, -36, 20), (0, 0, 7)), "phantom_steel": ((30, -62, 16), (0, 0, 24)), "shadow_eclipse": ((16, -27, 15), (0, 2, 3)), "eternal_clock": ((14, -34, 22), (0, 5, 4)), "sovereign_gravity": ((30, -76, 22), (0, 0, 26))}


def preview(stage, folder):
    """A sheet with the ticks around every blow, to look at the poses before going into the game."""
    from PIL import Image, ImageDraw
    scene = stage.scene
    camera = bpy.data.objects.new("camera", bpy.data.cameras.new("camera"))
    scene.collection.objects.link(camera)
    scene.camera = camera
    spot, target = (Vector(v) for v in VIEWS[stage.name])
    camera.location, camera.data.lens, camera.data.clip_end = spot, 32, 500
    camera.rotation_euler = (target - spot).to_track_quat("-Z", "Y").to_euler()
    scene.render.engine = "BLENDER_WORKBENCH"
    scene.display.shading.light, scene.display.shading.color_type = "STUDIO", "MATERIAL"
    scene.render.resolution_x, scene.render.resolution_y = 300, 220
    ticks = sorted({round(t) for t in np.linspace(0, stage.ticks, 9)} | {t for hit in stage.blows[:3] + stage.blows[-1:] for t in (hit - 5, hit - 2, hit, hit + 3)})
    sheet = Image.new("RGB", (300 * 6, 220 * math.ceil(len(ticks) / 6)))
    folder.mkdir(parents=True, exist_ok=True)
    for i, tick in enumerate(ticks):
        scene.frame_set(min(tick, stage.ticks))
        scene.render.filepath = str(folder / f"{stage.name}_cuadro.png")
        bpy.ops.render.render(write_still=True)
        shot = Image.open(scene.render.filepath)
        back = Image.new("RGB", shot.size, (70, 74, 84))
        back.paste(shot, mask=shot.getchannel("A") if shot.mode == "RGBA" else None)
        ImageDraw.Draw(back).text((6, 4), f"{tick}{' GOLPE' if tick in stage.blows else ''}", fill="white")
        sheet.paste(back, (300 * (i % 6), 220 * (i // 6)))
    (folder / f"{stage.name}_cuadro.png").unlink()
    sheet.save(folder / f"{stage.name}.png")


def main():
    options = argparse.ArgumentParser()
    options.add_argument("names", nargs="*")
    options.add_argument("--blend")
    options.add_argument("--preview")
    options.add_argument("--from", dest="source")
    options = options.parse_args(sys.argv[1:])
    if options.source:
        bpy.ops.wm.open_mainfile(filepath=str(pathlib.Path(options.source).resolve()))
        export(next(o for o in bpy.data.objects if "orden" in o), bpy.context.scene)
        return
    for name in options.names or SCENES:
        stage = Stage(name)
        SCENES[name](stage)
        export(stage.rig, stage.scene)
        if options.preview:
            preview(stage, pathlib.Path(options.preview))
        if options.blend:
            folder = pathlib.Path(options.blend).resolve()
            folder.mkdir(parents=True, exist_ok=True)
            bpy.ops.wm.save_as_mainfile(filepath=str(folder / f"{name}.blend"), compress=True)


if __name__ == "__main__":
    main()
