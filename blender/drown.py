"""How the victims of Prisión de Burbuja float and drown, animated in Blender: one clip for each way of being built.

    python blender/drown.py [--blend file.blend] [--preview folder] [names...]

The bodies are the ones of shock.py and they move as the mobs of the game do: stiff limbs that swing on a sine, each side
half a turn after the other, faster the more they fight. A clip follows the technique tick by tick (BubblePrison.java):
the bubble holds the victim in the air until 70 and hurts it every ten ticks; from 76 on a block of water covers its head,
from 116 on the second one, and at 150 it breathes again.
"""
import argparse
import math
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import bpy
from mathutils import Quaternion, Vector
import shock
from shock import biped, bird, creeper, fish, quadruped, slime, spider

shock.TICKS = TICKS = 158
shock.OUT = shock.ROOT / "src/main/resources/assets/arcane_grimoires/drown"
STANDING = ("biped", "jointed", "resist", "heavy", "quadruped", "creeper", "spider")

# From when to when each part of it lasts; between two of them the body goes from one to the other in a straight line.
PARTS = (("rest", 0, 0), ("float", 4, 72), ("fight", 79, 113), ("fade", 119, 147), ("gasp", 151, 152), ("rest", 158, 158))
# Ticks of a whole swing. The game walks with cos(distance * 0.6662), which are 9.4 of them.
PERIOD = {"float": 12, "fight": 7, "fade": 18}
HURT = 4  # ticks that a flinch takes to go away

# How the whole body turns over in the bubble: slowly around itself, like an item that floats, and a bit to the sides.
ADRIFT = {0: (0, 0, 0), 8: (-8, 0, 8), 24: (8, 24, -8), 40: (-8, 0, 8), 56: (8, -24, -8), 72: (0, 0, 0), 158: (0, 0, 0)}
LYING = {0: (0, 0, 0), 8: (-12, 0, 14), 24: (10, 28, -14), 40: (-12, 0, 14), 56: (10, -28, -14), 72: (0, 0, 0), 158: (0, 0, 0)}

# part: {bone: (rest x, y, z, axis that swings, degrees, when)}. A bone without its side is both: the left one is the mirror
# of the right one, half a swing later. "hurt" is added at every blow.
BIPED = {
    "float": {"arm": (-25, 0, 70, 0, 38, 0), "leg": (0, 0, 6, 0, 42, .5), "head": (-10, 0, 0, 1, 14, .25), "arms": (-30, 0, 0, 0, 16, 0)},
    "fight": {"arm": (-135, -24, 0, 0, 20, 0), "leg": (0, 0, 0, 0, 24, .5), "waist": (10, 0, 0, 1, 8, 0), "head": (-6, 0, 0, 1, 26, .25), "arms": (-60, 0, 0, 0, 14, 0)},
    "fade": {"arm": (-70, -18, 0, 0, 14, 0), "waist": (28, 0, 0, 0, 3, 0), "head": (14, 0, 0, 1, 10, 0), "arms": (-25, 0, 0, 0, 6, 0)},
    "gasp": {"arm": (0, 0, 60, 0, 0, 0), "waist": (-10, 0, 0, 0, 0, 0), "head": (-42, 0, 0, 0, 0, 0), "arms": (-40, 0, 0, 0, 0, 0)},
    "hurt": {"waist": (14, 0, 0), "head": (-22, 0, 0)},
}
JOINTED = {
    "float": {"arm": (-25, 0, 64, 0, 34, 0), "forearm": (-20, 0, 0, 0, 14, 0), "leg": (-8, 0, 6, 0, 36, .5), "shin": (24, 0, 0, 0, 18, .5), "head": (-10, 0, 0, 1, 14, .25)},
    "fight": {"arm": (-80, -28, 0, 0, 14, 0), "forearm": (-100, 0, 0, 0, 14, 0), "leg": (0, 0, 2, 0, 18, .5), "shin": (12, 0, 0, 0, 10, .5), "waist": (10, 0, 0, 1, 8, 0), "head": (-6, 0, 0, 1, 26, .25)},
    "fade": {"arm": (-40, -14, 0, 0, 10, 0), "forearm": (-60, 0, 0, 0, 10, 0), "waist": (26, 0, 0, 0, 3, 0), "head": (14, 0, 0, 1, 10, 0), "leg": (-20, 0, 3, 0, 0, 0), "shin": (34, 0, 0, 0, 0, 0)},
    "gasp": {"arm": (0, 0, 56, 0, 0, 0), "forearm": (-12, 0, 0, 0, 0, 0), "waist": (-10, 0, 0, 0, 0, 0), "head": (-40, 0, 0, 0, 0, 0)},
    "hurt": {"waist": (14, 0, 0), "head": (-22, 0, 0)},
}
# A boss does not beg for air: one hand on the throat, blows at the water with the other, and never bends.
RESIST = {
    "float": {"arm": (-15, 0, 40, 0, 20, 0), "forearm": (-34, 0, 0, 0, 10, 0), "leg": (-6, 0, 8, 0, 18, .5), "shin": (14, 0, 0, 0, 8, .5), "head": (0, 0, 0, 1, 10, .25)},
    "fight": {"arm_r": (-50, -34, 0, 0, 5, 0), "forearm_r": (-112, 0, 0, 0, 5, 0), "arm_l": (-90, 0, -20, 0, 50, 0), "forearm_l": (-30, 0, 0, 0, 14, 0), "leg_r": (-22, 0, 8, 0, 0, 0), "shin_r": (24, 0, 0, 0, 0, 0),
              "leg_l": (18, 0, -8, 0, 0, 0), "shin_l": (14, 0, 0, 0, 0, 0), "waist": (8, 0, 0, 1, 10, .25), "head": (0, 0, 0, 1, 10, 0)},
    "fade": {"arm_r": (-50, -34, 0, 0, 4, 0), "forearm_r": (-112, 0, 0, 0, 4, 0), "arm_l": (-30, 0, -14, 0, 10, 0), "forearm_l": (-20, 0, 0, 0, 0, 0), "leg_r": (-34, 0, 8, 0, 0, 0), "shin_r": (40, 0, 0, 0, 0, 0),
             "leg_l": (14, 0, -8, 0, 0, 0), "shin_l": (30, 0, 0, 0, 0, 0), "waist": (18, 0, 0, 0, 3, 0), "head": (6, 0, 0, 1, 8, 0)},
    "gasp": {"arm": (15, 0, 40, 0, 0, 0), "forearm": (-30, 0, 0, 0, 0, 0), "leg": (0, 0, 10, 0, 0, 0), "head": (-24, 0, 0, 0, 0, 0)},
    "hurt": {"waist": (8, 0, 0), "head": (-10, 0, 0)},
}
# Slow and enormous, like an iron golem: it hammers the water over its head.
HEAVY = {
    "float": {"arm": (-20, 0, 30, 0, 26, 0), "leg": (0, 0, 3, 0, 24, .5), "head": (-6, 0, 0, 1, 10, .25)},
    "fight": {"arm": (-120, 0, 6, 0, 46, 0), "waist": (6, 0, 0, 1, 8, 0), "head": (-10, 0, 0, 1, 14, .25)},
    "fade": {"arm": (-46, 0, 4, 0, 14, 0), "waist": (20, 0, 0, 0, 3, 0), "head": (14, 0, 0, 1, 8, 0)},
    "gasp": {"arm": (0, 0, 34, 0, 0, 0), "waist": (-8, 0, 0, 0, 0, 0), "head": (-26, 0, 0, 0, 0, 0)},
    "hurt": {"waist": (8, 0, 0), "head": (-12, 0, 0)},
}
# It walks in the air, and on the ground it shakes the head like a wet wolf.
QUADRUPED = {
    "float": {"fr": (0, 0, 0, 0, 42, 0), "fl": (0, 0, 0, 0, 42, .5), "hr": (0, 0, 0, 0, 42, .5), "hl": (0, 0, 0, 0, 42, 0), "head": (-20, 0, 0, 1, 16, .25), "tail": (-50, 0, 0, 1, 24, 0)},
    "fight": {"fr": (-10, 0, 6, 0, 16, 0), "fl": (-10, 0, -6, 0, 16, .5), "hr": (6, 0, 6, 0, 10, .5), "hl": (6, 0, -6, 0, 10, 0), "body": (0, 0, 0, 2, 5, 0), "head": (-16, 0, 0, 2, 34, 0), "tail": (-60, 0, 0, 1, 34, 0)},
    "fade": {"body": (14, 0, 0, 0, 2, 0), "fr": (-62, 0, 6, 0, 3, 0), "fl": (-62, 0, -6, 0, 3, .5), "hr": (-12, 0, 4, 0, 0, 0), "hl": (-12, 0, -4, 0, 0, 0), "head": (16, 0, 0, 1, 14, 0), "tail": (-20, 0, 0, 1, 10, 0)},
    "gasp": {"head": (-46, 0, 0, 0, 0, 0), "tail": (-70, 0, 0, 0, 0, 0), "fr": (-10, 0, 4, 0, 0, 0), "fl": (-10, 0, -4, 0, 0, 0), "hr": (8, 0, 4, 0, 0, 0), "hl": (8, 0, -4, 0, 0, 0)},
    "hurt": {"head": (-26, 0, 0), "body": (5, 0, 0)},
}
CREEPER = {
    "float": {"fr": (0, 0, 0, 0, 40, 0), "fl": (0, 0, 0, 0, 40, .5), "hr": (0, 0, 0, 0, 40, .5), "hl": (0, 0, 0, 0, 40, 0), "waist": (0, 0, 0, 2, 7, 0), "head": (-10, 0, 0, 1, 22, .25)},
    "fight": {"fr": (0, 0, 0, 0, 22, 0), "fl": (0, 0, 0, 0, 22, .5), "hr": (0, 0, 0, 0, 22, .5), "hl": (0, 0, 0, 0, 22, 0), "waist": (4, 0, 0, 2, 9, 0), "head": (-8, 0, 0, 1, 40, .25)},
    "fade": {"waist": (22, 0, 0, 2, 4, 0), "head": (18, 0, 0, 1, 14, 0), "fr": (-14, 0, 4, 0, 0, 0), "fl": (-14, 0, -4, 0, 0, 0), "hr": (14, 0, 4, 0, 0, 0), "hl": (14, 0, -4, 0, 0, 0)},
    "gasp": {"waist": (-14, 0, 0, 0, 0, 0), "head": (-40, 0, 0, 0, 0, 0)},
    "hurt": {"waist": (12, 0, 0), "head": (-22, 0, 0)},
}


def legs(lift, sweep, up, back, beat):
    """The eight legs of a spider, that go in pairs as when it walks: how high they are, how far they open and how much both change."""
    pose = {}
    for i in range(4):
        pose[f"leg{i}_r"] = ((0, (i - 1.5) * sweep, lift, 1, back, i * .25 + beat), (0, 0, 0, 2, up, i * .25 + beat + .25))
        pose[f"leg{i}_l"] = ((0, (1.5 - i) * sweep, -lift, 1, back, i * .25 + beat), (0, 0, 0, 2, up, i * .25 + beat - .25))
    return pose


SPIDER = {
    "float": {**legs(-14, 8, 16, 22, 0), "head": (-10, 0, 0, 1, 16, .25)},
    "fight": {**legs(4, 0, 12, 18, 0), "head": (-4, 0, 0, 1, 34, .25), "body": (0, 0, 0, 2, 5, 0)},
    "fade": {**legs(30, 8, 3, 3, 0), "head": (14, 0, 0, 1, 12, 0)},
    "gasp": {**legs(-8, 4, 0, 0, 0), "head": (-26, 0, 0, 0, 0, 0)},
    "hurt": {"head": (-16, 0, 0), "body": (4, 0, 0)},
}
# It flaps as when a chicken falls.
WINGED = {
    "float": {"wing": (0, 0, 60, 2, 46, 0), "tip": (0, 0, 8, 2, 14, .2), "leg": (10, 0, 2, 0, 26, 0), "head": (-10, 0, 0, 1, 16, .25)},
    "fight": {"wing": (0, 0, 80, 2, 50, 0), "tip": (0, 0, 8, 2, 16, .2), "leg": (6, 0, 2, 0, 18, 0), "head": (-10, 0, 0, 1, 34, .25), "body": (0, 0, 0, 2, 8, 0)},
    "fade": {"wing": (0, 0, 26, 2, 12, 0), "leg": (0, 0, 4, 0, 4, 0), "head": (24, 0, 0, 1, 10, 0), "body": (10, 0, 0, 2, 4, 0)},
    "gasp": {"wing": (0, 0, 100, 2, 0, 0), "head": (-36, 0, 0, 0, 0, 0), "body": (-14, 0, 0, 0, 0, 0)},
    "hurt": {"body": (10, 0, 0), "head": (-24, 0, 0)},
}
# Water is not what kills these, but the grip around them is. They flap like a fish on land.
SWIMMER = {
    "float": {"head": (0, 0, 0, 1, 16, .5), "tail": (0, 0, 0, 1, 26, 0), "tail2": (0, 0, 0, 1, 30, .85), "fin": (0, 0, 10, 2, 26, 0)},
    "fight": {"head": (0, 0, 0, 1, 26, .5), "tail": (0, 0, 0, 1, 40, 0), "tail2": (0, 0, 0, 1, 44, .85), "fin": (0, 0, 16, 2, 34, 0), "body": (0, 0, 0, 2, 12, 0)},
    "fade": {"head": (0, 0, 0, 1, 8, .5), "tail": (0, 0, 0, 1, 12, 0), "tail2": (0, 0, 0, 1, 14, .85), "fin": (0, 0, 6, 2, 8, 0), "body": (0, 0, 40, 2, 4, 0)},
    "gasp": {"head": (0, 24, 0, 0, 0, 0), "tail": (0, -30, 0, 0, 0, 0), "tail2": (0, -34, 0, 0, 0, 0), "fin": (0, 0, 40, 0, 0, 0)},
    "hurt": {"head": (0, 20, 0), "tail": (0, 24, 0)},
}
# A slime squashes and stretches as when it jumps: at every blow it is flat, and then it is tall.
JELLY = {0: (1, 1, 1), 4: (.88, 1.24, .88), **{t + d: scale for t in range(10, 150, 10) for d, scale in ((0, (1.18, .74, 1.18)), (3, (.90, 1.20, .90)), (6, (1.04, .94, 1.04)))}, 151: (.80, 1.40, .80), 154: (1.10, .88, 1.10), 158: (1, 1, 1)}

# name: rig, poses, how it turns over, height of its middle over the feet
CLIPS = {
    "biped": (biped(False), BIPED, ADRIFT, 15), "jointed": (biped(True), JOINTED, ADRIFT, 15), "resist": (biped(True), RESIST, ADRIFT, 15), "heavy": (biped(False), HEAVY, ADRIFT, 15),
    "quadruped": (quadruped(), QUADRUPED, LYING, 14), "creeper": (creeper(), CREEPER, ADRIFT, 13), "spider": (spider(), SPIDER, LYING, 9),
    "winged": (bird(), WINGED, LYING, 0), "swimmer": (fish(), SWIMMER, LYING, 0), "blob": (slime(), {}, LYING, 7),
}


def swing(what, clock):
    x, y, z, axis, degrees, when = what
    turn = [x, y, z]
    turn[axis] += degrees * math.cos((clock + when) * math.tau)
    return turn


def pose_in(poses, part, tick, bones):
    """The turn of every bone if this part of the clip went on forever."""
    pose = {bone: [0, 0, 0] for bone in bones}
    if part == "rest" or not poses:
        return pose
    clock = tick / PERIOD.get(part, 1)
    for name, what in poses[part].items():
        for piece in what if isinstance(what[0], tuple) else (what,):
            for bone in ((name,) if name in pose else (name + "_r", name + "_l")):
                if bone not in pose:
                    continue
                mirrored = bone != name and bone.endswith("_l")
                x, y, z = swing(piece, clock + (.5 if mirrored and piece[3] == 0 else 0))
                turn = (x, -y, -z) if mirrored else (x, y, z)
                pose[bone] = [a + b for a, b in zip(pose[bone], turn)]
    if 9 < tick < 148:
        hurt = max(0, 1 - tick % 10 / HURT)
        for bone, turn in poses["hurt"].items():
            pose[bone] = [a + b * hurt for a, b in zip(pose[bone], turn)]
    return pose


def pose_at(poses, tick, bones):
    for (part, start, end), (after, begins, _) in zip(PARTS, PARTS[1:]):
        if tick <= end:
            return pose_in(poses, part, tick, bones)
        if tick < begins:
            t = (tick - end) / (begins - end)
            one, two = pose_in(poses, part, tick, bones), pose_in(poses, after, tick, bones)
            return {bone: [a + (b - a) * t for a, b in zip(one[bone], two[bone])] for bone in bones}
    return pose_in(poses, "rest", tick, bones)


def animate(armature, name):
    _, poses, drift, _ = CLIPS[name]
    armature.animation_data_create()
    armature.animation_data.action = action = bpy.data.actions.new(name)
    action.use_fake_user = True
    whole = armature.pose.bones["whole"]
    bones = [bone.name for bone in armature.pose.bones if bone.name not in ("torso", "whole")]
    for tick in range(TICKS + 1):
        for bone, turn in pose_at(poses, tick, bones).items():
            armature.pose.bones[bone].rotation_euler = [math.radians(v) for v in turn]
            armature.pose.bones[bone].keyframe_insert("rotation_euler", frame=tick)
    for tick, turn in drift.items():
        whole.rotation_euler = [math.radians(v) for v in turn]
        whole.keyframe_insert("rotation_euler", frame=tick)
    # Off its feet while the bubble holds it, up and down like an item on the ground.
    for tick, up in ((0, 0), (5, 2.6), (15, 1.4), (25, 2.6), (35, 1.4), (45, 2.6), (55, 1.4), (65, 2.6), (72, 1.5), (78, 0), (158, 0)):
        whole.location = (0, -up / 16, 0)
        whole.keyframe_insert("location", frame=tick)
    if name == "blob":
        for tick, scale in JELLY.items():
            whole.scale = scale
            whole.keyframe_insert("scale", frame=tick)
    for curve in shock.curves(action, armature):
        for key in curve.keyframe_points:
            own = curve.data_path.split('"')[1] == "whole" and not curve.data_path.endswith("scale")
            key.interpolation = "BEZIER" if own else "LINEAR"
            if own:
                key.handle_left_type = key.handle_right_type = "AUTO_CLAMPED"


def around_the_middle(whole, middle):
    """A clip turns around the feet, but whoever floats turns around the middle of the body."""
    for turn, place in zip(whole["q"], whole["p"]):
        x, y, z, w = turn
        arm = Vector((0, -middle, 0))
        moved = arm - Quaternion((w, x, y, z)) @ arm
        for i in range(3):
            place[i] = round(place[i] + moved[i], 3) + 0
    for track in (whole["q"], whole["p"], whole["s"]):
        for sample in track:
            sample[:] = [round(v, 3) + 0 for v in sample]


def preview(armature, name, folder, scene):
    from PIL import Image, ImageDraw
    ticks = (0, 3, 8, 11, 18, 21, 28, 34, 48, 61, 73, 80, 84, 88, 91, 99, 108, 121, 127, 131, 137, 147, 151, 155)
    shock.preview(armature, name, folder, scene)
    sheet = Image.new("RGB", (150 * 12, 360))
    draw = ImageDraw.Draw(sheet)
    for i, tick in enumerate(ticks):
        scene.frame_set(tick)
        scene.render.filepath = str(folder / "frame.png")
        bpy.ops.render.render(write_still=True)
        sheet.paste(Image.open(folder / "frame.png").convert("RGB"), (150 * (i % 12), 180 * (i // 12)))
        draw.text((150 * (i % 12) + 5, 180 * (i // 12) + 4), str(tick), (255, 230, 90))
    sheet.save(folder / f"{name}.png")


def main():
    options = argparse.ArgumentParser()
    options.add_argument("names", nargs="*")
    options.add_argument("--blend")
    options.add_argument("--preview")
    options = options.parse_args(sys.argv[1:])
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps = shock.FPS
    scene.frame_end = TICKS
    for i, name in enumerate(options.names or CLIPS):
        rig, _, _, middle = CLIPS[name]
        armature = shock.build(name, rig)
        animate(armature, name)
        if name in STANDING:
            shock.settle(armature, rig, scene)
        tracks, whole = shock.sample(armature, rig, scene)
        for track in tracks.values():
            for sample in track:
                sample[:] = [round(v, 3) + 0 for v in sample]
        around_the_middle(whole, middle)
        shock.export(name, rig, tracks, whole)
        if options.preview:
            folder = pathlib.Path(options.preview)
            folder.mkdir(parents=True, exist_ok=True)
            preview(armature, name, folder, scene)
        armature.location.x = i * 2.5
    if options.blend:
        for thing in scene.objects:
            thing.hide_render = False
        bpy.ops.wm.save_as_mainfile(filepath=str(pathlib.Path(options.blend).resolve()), compress=True)


if __name__ == "__main__":
    main()
