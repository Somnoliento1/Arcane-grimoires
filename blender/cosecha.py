"""La Cosecha, the end of Jardín del Edén Perdido (Bosque Espinado), modelled and animated in Blender and exported for the game.

    python blender/cosecha.py [--blend folder] [--preview folder]

Writes, inside assets/arcane_grimoires/:
  eden/fruto.json and textures/entity/fruto.png: the golden fruit, made of boxes like the mobs of the game (see abismo.py).
  eden/fruta.json: how it ripens (0 to `cuelga`), hangs (repeats until `suelta`) and shrinks before it lets go.
  eden/cosecha.json: the scene, one frame for each tick since the key was pressed. `falange.*` are the three joints of every
    claw of the root, `camara` and `mira` from where and to where the caster sees it. The game takes the first shot from the
    caster, with z towards the tree, and the others from the foot of the tree, with z away from the trunk.
  player_animations/eden_harvest.json: what the caster does, with the rig of crimson.py.
EdenHarvest.java has the same times: the claws close at 7, the roots pull from 10 to 30 and the fruits fall from 40 on.
"""
import argparse
import json
import math
import pathlib

import bpy
import numpy as np

import abismo
import crimson
from crimson import R, L, H, W, B, RL, LL

ASSETS = abismo.ASSETS
SKIN = (0xA85A0C, 0xD98613, 0xF5B021, 0xFFD24A, 0xFFEE96)
LEAF = (0x1F5A24, 0x2F7D2E, 0x4BA53C, 0x7ACB55)
STALK = (0x3A2A1A, 0x55402A, 0x6E5638)
SHINE = (0xFFDD6A, 0xFFF0A8, 0xFFFBE0)


def skin(face, w, h):
    y, x = np.mgrid[0:h, 0:w]
    tones = 2 + abismo.grain(w, h, .55) - 1.3 * (y / max(1, h - 1)) + .5
    if face == "top":
        tones = 3 + abismo.grain(w, h, .6)
    if face == "bottom":
        tones = .6 + abismo.grain(w, h, .5)
    tones[(x == 0) | (x == w - 1)] -= .7
    if face == "front" and w > 6:
        tones[1:4, 2:4] = 4
    return abismo.paint(tones, SKIN)


def leaf(face, w, h):
    y, x = np.mgrid[0:h, 0:w]
    return abismo.paint(1.6 + abismo.grain(w, h, .7) + (abs(x - (w - 1) / 2) < .6) * 1.0, LEAF)


def stalk(face, w, h):
    return abismo.paint(1 + abismo.grain(w, h, .8), STALK)


def shine(face, w, h):
    return abismo.paint(1 + abismo.grain(w, h, .9), SHINE)


def fruit():
    """Sixteen units to a side, hanging from (0, 0, 0)."""
    box, turned = abismo.box, abismo.turned
    box("cuerpo", "fruit", (-7, -17, -7), (7, -5, 7), skin)
    box("hombros", "fruit", (-5, -5, -5), (5, -3, 5), skin)
    box("base", "fruit", (-5, -19, -5), (5, -17, 5), skin)
    for i in range(4):
        side = turned((0, 0, 0), (0, i * 90, 0))
        box(f"gajo {i}", "fruit", (-5, -15, 7), (5, -7, 8), skin, side)
        box(f"veta {i}", "shine", (-.5, -16, 8), (.5, -6, 8.4), shine, side)
        box(f"hoja {i}", "leaf", (-2, -.5, 1), (2, .5, 8), leaf, turned((0, -1.8, 0), (6, 45 + i * 90, 0)))
    box("tallo", "leaf", (-1, -4, -1), (1, 1, 1), stalk)


# --- Movements: name: {bone: {channel: {tick: value}}}. Blocks are written as sixteenths, as in the game.
FRUIT_CLIP = ({"cuelga": 24, "suelta": 64, "fin": 70}, {"fruto": {
    "s": {0: .02, 6: .28, 8: .24, 14: .66, 16: .6, 22: 1.08, 24: 1, 44: 1.03, 64: 1, 66: 1.18, 68: .92, 70: 1.05},
    "rx": {0: 0, 24: 3, 34: -2.5, 44: -3, 54: 2.5, 64: 3, 70: 0},
    "rz": {0: 0, 14: 5, 24: 0, 34: 4, 44: 0, 54: -4, 64: 0, 66: 9, 68: -9, 70: 0}}})
SHOTS = {"toma 1": 0, "toma 2": 13, "toma 3": 34, "toma 4": 54}
END = 116
SCENE_CLIP = ({**SHOTS, "agarra": 7, "fin": END}, {
    # From lying open under the earth to closed over whoever it holds; it opens again at the end.
    "falange.1": {"rx": {0: -70, 3: -34, 5: 4, 7: -10, 9: -6, END: -6}, "y": {0: -26, 3: -8, 5: 1, 7: 0, END: 0}},
    "falange.2": {"rx": {0: -6, 3: 12, 5: 22, 7: 46, 9: 40, END: 40}},
    "falange.3": {"rx": {0: -10, 3: 10, 5: 20, 7: 62, 9: 54, END: 54}},
})
# tick: (camera, what it looks at), in blocks
CAMERA = {
    "toma 1": {0: ((1.9, 1.5, 3.0), (0, 1.25, 0)), 12: ((1.2, 1.15, 2.2), (0, 1.35, 0))},
    "toma 2": {13: ((15, 7.5, 18), (0, 1, 12)), 24: ((13, 5.6, 12), (0, 1, 5)), 33: ((11, 4.4, 8), (0, 1.2, 0))},
    "toma 3": {34: ((5.6, 1.4, 10), (0, 17, -6)), 40: ((5.4, 1.6, 10.5), (0, 12, -5)), 46: ((6, 2.2, 12), (0, 5, -2)), 53: ((6.6, 2.8, 13.4), (0, 3, -1))},
    "toma 4": {54: ((26, 13, 52), (0, 24, -9)), 70: ((29, 20, 60), (0, 38, -11)), END: ((31, 24, 69), (0, 30, -12.5))},
}

crimson.CLIPS = {
    # One hand goes down to the earth, closes on the roots and pulls them in with the whole body, and the other calls the fruits.
    "eden_harvest": (40, {
        0: {R: (-20, 0, 12), L: (-14, 0, -12), H: (4, 0, 0)},
        4: {R: (-62, 14, 34), L: (-30, -10, -20), W: (24, -18, 0), H: (-4, 14, 0), RL: (-14, 0, 6), LL: (16, 0, -6)},
        7: {R: (-70, 4, 10), L: (-24, -8, -22), W: (28, -20, 0), H: (-8, 16, 0), RL: (-16, 0, 6), LL: (18, 0, -6)},
        12: {R: (-112, -28, -6), L: (-10, 0, -30), W: (-12, 26, 0), B: (-4, 0, 0), H: (4, -20, 0), RL: (18, 0, 5), LL: (-20, 0, -5)},
        18: {R: (-104, -34, -10), L: (-18, 0, -30), W: (-10, 24, 0), B: (-4, 0, 0), H: (2, -18, 0), RL: (18, 0, 5), LL: (-20, 0, -5)},
        25: {R: (-168, 0, -20), L: (-168, 0, 20), W: (-10, 0, 0), B: (-3, 0, 0), H: (-26, 0, 0), RL: (10, 0, 5), LL: (-10, 0, -5)},
        30: {R: (-170, 0, -24), L: (-170, 0, 24), W: (-11, 0, 0), B: (-3, 0, 0), H: (-28, 0, 0), RL: (10, 0, 5), LL: (-10, 0, -5)},
        34: {R: (-46, 0, 14), L: (-46, 0, -14), W: (22, 0, 0), B: (6, 0, 0), H: (-14, 0, 0), RL: (16, 0, 4), LL: (-18, 0, -4)},
        40: {R: (-8, 0, 5), L: (-8, 0, -5)}}, {R: (2.5, 7, 12)}, None),
}


def animate(marks, bones):
    """Puts the keys on empties, so that they can be seen and moved in Blender, and reads every frame back."""
    scene = bpy.context.scene
    scene.render.fps = 20
    scene.frame_start, scene.frame_end = 0, marks["fin"]
    for name, frame in marks.items():
        scene.timeline_markers.new(name, frame=frame)
    out, things = {}, {}
    for bone, channels in bones.items():
        thing = things[bone] = bpy.data.objects.new(bone, None)
        scene.collection.objects.link(thing)
        for channel, keys in channels.items():
            for tick, value in keys.items():
                if channel == "s":
                    thing.scale = (value,) * 3
                    thing.keyframe_insert("scale", frame=tick)
                elif channel[0] == "r":
                    axis = "xyz".index(channel[1])
                    thing.rotation_euler[axis] = math.radians(value)
                    thing.keyframe_insert("rotation_euler", index=axis, frame=tick)
                else:
                    axis = "xyz".index(channel)
                    thing.location[axis] = value / 16
                    thing.keyframe_insert("location", index=axis, frame=tick)
        for curve in crimson.curves(thing.animation_data.action, thing):
            for key in curve.keyframe_points:
                key.interpolation = "BEZIER"
                key.handle_left_type = key.handle_right_type = "AUTO_CLAMPED"
                # A cut: the next shot begins somewhere else.
                if bone in ("camara", "mira") and int(key.co.x) + 1 in SHOTS.values():
                    key.interpolation = "CONSTANT"
        out[bone] = {channel: [] for channel in channels}
    for frame in range(marks["fin"] + 1):
        scene.frame_set(frame)
        for bone, channels in out.items():
            for channel, line in channels.items():
                thing = things[bone]
                value = thing.scale.x if channel == "s" else math.degrees(thing.rotation_euler["xyz".index(channel[1])]) if channel[0] == "r" \
                    else thing.location["xyz".index(channel)] * 16
                line += [frame, round(value, 3) + 0]
    return {bone: {name: line for channel, line in channels.items() for name in (("sx", "sy", "sz") if channel == "s" else (channel,))}
            for bone, channels in out.items()}


def write(path, data):
    path.parent.mkdir(exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="utf-8")
    print(path.name, path.stat().st_size // 1024, "KB")


def camera():
    bones = {"camara": {c: {} for c in "xyz"}, "mira": {c: {} for c in "xyz"}}
    for shot in CAMERA.values():
        for tick, places in shot.items():
            for bone, place in zip(("camara", "mira"), places):
                for axis, value in zip("xyz", place):
                    bones[bone][axis][tick] = value * 16
    return bones


if __name__ == "__main__":
    options = argparse.ArgumentParser()
    options.add_argument("--blend")
    options.add_argument("--preview")
    options = options.parse_args()

    def save(name):
        if options.blend:
            bpy.ops.wm.save_as_mainfile(filepath=str(pathlib.Path(options.blend).resolve() / f"{name}.blend"), compress=True)

    (ASSETS / "eden").mkdir(exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    abismo.sheet, abismo.rng, abismo.scale = abismo.Sheet(128, 128), np.random.default_rng(7), 16
    fruit()
    abismo.export("../eden/fruto")
    texture = abismo.picture("fruto")
    if options.preview:
        for thing in bpy.context.scene.objects:
            thing.location.z += .65
        abismo.preview("fruto", texture, str(pathlib.Path(options.preview) / "fruto.png"))
        for thing in bpy.context.scene.objects:
            thing.location.z -= .65
    write(ASSETS / "eden/fruta.json", {"marks": FRUIT_CLIP[0], "parts": animate(*FRUIT_CLIP)})
    save("fruto")
    bpy.ops.wm.read_factory_settings(use_empty=True)
    write(ASSETS / "eden/cosecha.json", {"marks": SCENE_CLIP[0], "parts": animate(SCENE_CLIP[0], {**SCENE_CLIP[1], **camera()})})
    save("cosecha")
    import sys
    sys.argv = ["crimson.py"] + (["--blend", str(pathlib.Path(options.blend).resolve() / "gesto-cosecha.blend")] if options.blend else []) \
        + (["--preview", options.preview] if options.preview else [])
    crimson.main()
