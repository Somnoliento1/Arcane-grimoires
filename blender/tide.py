"""Gestures of Mareas Abisales, animated in Blender and exported for Player Animation Library.

    python blender/tide.py [--blend file.blend] [--preview folder] [names...]

Same rig, keys and export as crimson.py. In tide_burst and tide_mist the body moves like water: every push starts at the
hips and reaches the hands late. The others move as the mobs of the game do: whole limbs, a pose that is reached in two or
three ticks and held, no more bend at the waist than when sneaking, and arms that swing on a sine like those of an evoker
(SWINGS). Above the head an arm opens the other way round: z < 0 for the right one.
"""
import json
import math

import bpy
import crimson
from crimson import R, L, H, W, B, RL, LL

LOOPS = {"tide_ride"}
SNEAK = 28  # how far the game bends a player that sneaks
SPELL = {R: (-48, 0, 128), L: (-48, 0, -128)}  # an evoker, with the arms far enough ahead to see them oneself
SURF = {R: (0, 0, 84), L: (0, 0, -84), W: (6, 0, 0), H: (-4, -56, 0), RL: (-10, 0, 17), LL: (10, 0, -17)}

# bone: (axis, degrees, ticks of a whole swing, phase, first tick, last tick)
CAST = 9.43  # the arms of an evoker: cos(age * 0.6662)
SWINGS = {
    "tide_surf": [(R, 2, 11, 24, 0, 9, 84), (L, 2, 11, 24, 0, 9, 84), (W, 2, 4, 24, .25, 9, 84)],
    "tide_board": [(R, 0, 14, CAST, 0, 5, 17), (L, 0, 14, CAST, .5, 5, 17)],
    "tide_ride": [(R, 2, 9, 24, 0, None, None), (L, 2, 9, 24, 0, None, None), (W, 2, 3, 24, .25, None, None)],
    "tide_shell": [(R, 0, 14, CAST, 0, 5, 16), (L, 0, 14, CAST, .5, 5, 16)],
    "tide_prison": [(R, 1, 6, 4, 0, 8, 19), (L, 1, 6, 4, .5, 8, 19)],
    "tide_bite": [(R, 0, 5, 5, 0, 4, 11)],
    "tide_vortex": [(R, 0, 22, 4.5, 0, 0, 9), (R, 2, 22, 4.5, .25, 0, 9), (R, 0, 5, CAST, 0, 13, 24), (L, 0, 5, CAST, .5, 13, 24)],
    "tide_deluge": [(R, 0, 14, CAST, 0, 6, 46), (L, 0, 14, CAST, .5, 6, 46), (R, 2, 8, 5, 0, 50, 72), (L, 2, 8, 5, .5, 50, 72), (RL, 0, 8, 28, 0, 6, 80), (LL, 0, 8, 28, .5, 6, 80)],
    "tide_deluge_fall": [(R, 0, 4, CAST, 0, 11, 22), (L, 0, 4, CAST, .5, 11, 22)],
}

crimson.CLIPS = {
    # Three palms, one for each jet: ticks 0, 2 and 4.
    "tide_burst": (18, {
        0: {R: (-94, -8, 2), L: (-30, 34, -8), W: (2, 26, 0), B: (4, 0, 0), H: (-2, -22, 0), RL: (22, 0, 4), LL: (-24, 0, -4)},
        1: {R: (-60, -14, 8), L: (-60, 18, -6), W: (1, 2, 0), B: (4, 0, 0), H: (-2, -2, 0), RL: (24, 0, 4), LL: (-26, 0, -4)},
        2: {R: (-34, -34, 10), L: (-95, 8, -2), W: (3, -26, 0), B: (6, 0, 0), H: (-3, 22, 0), RL: (26, 0, 4), LL: (-28, 0, -4)},
        3: {R: (-64, -16, 6), L: (-62, 16, -8), W: (3, 0, 0), B: (7, 0, 0), H: (-4, 0, 0), RL: (28, 0, 4), LL: (-30, 0, -4)},
        4: {R: (-98, -4, 0), L: (-88, 34, 2), W: (8, 22, 0), B: (10, 0, 0), H: (-8, -18, 0), RL: (34, 0, 4), LL: (-36, 0, -4)},
        6: {R: (-116, 0, 6), L: (-70, 30, -6), W: (-3, 16, 0), B: (0, 0, 0), H: (2, -13, 0), RL: (22, 0, 4), LL: (-24, 0, -4)},
        10: {R: (-84, 6, 14), L: (-44, 16, -14), W: (1, 9, 0), B: (2, 0, 0), H: (0, -7, 0), RL: (15, 0, 3), LL: (-16, 0, -3)},
        18: {R: (-8, 0, 5), L: (-6, 0, -5)}}, {}, None),
    # Crouches, jumps on the board and stays there with the arms open, like somebody who walks on a wall.
    "tide_surf": (90, {
        0: {R: (20, 0, 10), L: (20, 0, -10), W: (SNEAK, 0, 0), H: (-10, -20, 0)},
        3: {R: (-20, 0, 150), L: (-20, 0, -150), H: (0, -40, 0), RL: (-35, 0, 0), LL: (35, 0, 0)},
        7: SURF, 34: {**SURF, W: (16, 0, 0)}, 37: SURF, 60: {**SURF, W: (16, 0, 0)}, 63: SURF, 84: SURF,
        90: {R: (0, 0, 8), L: (0, 0, -8)}}, {}, None),
    # Crouches over the puddle, calls the board out of it like an evoker and points at the place where it lands.
    "tide_board": (26, {
        0: {R: (-30, 0, 0), L: (-30, 0, 0), W: (SNEAK, 0, 0), H: (8, 0, 0)}, 3: {R: (-30, 0, 0), L: (-30, 0, 0), W: (SNEAK, 0, 0), H: (8, 0, 0)},
        5: {**SPELL, H: (-12, 0, 0)}, 16: {**SPELL, H: (-12, 0, 0)},
        18: {R: (-70, 0, 0), L: (-70, 0, 0), H: (10, 0, 0)}, 22: {R: (-70, 0, 0), L: (-70, 0, 0), H: (10, 0, 0)},
        26: {}}, {}, None),
    # Sideways on the board, with the arms open.
    "tide_ride": (48, {0: SURF, 48: SURF}, {}, None),
    # Crouches, throws the arms up like an evoker while the blocks of the bubble are laid, and opens them when it closes.
    "tide_shell": (26, {
        0: {R: (-25, 0, 0), L: (-25, 0, 0), W: (SNEAK, 0, 0), H: (10, 0, 0)}, 3: {R: (-25, 0, 0), L: (-25, 0, 0), W: (SNEAK, 0, 0), H: (10, 0, 0)},
        5: {**SPELL, H: (-20, 0, 0)}, 15: {**SPELL, H: (-20, 0, 0)},
        17: {R: (0, 0, 90), L: (0, 0, -90)}, 21: {R: (0, 0, 90), L: (0, 0, -90)},
        26: {}}, {}, None),
    # Throws the water with both arms stiff, like a zombie, and claps when it closes on the victim at tick 8.
    "tide_prison": (26, {
        0: {R: (45, 0, 12), L: (45, 0, -12), W: (10, 0, 0), H: (-6, 0, 0), RL: (18, 0, 0), LL: (-18, 0, 0)},
        2: {R: (-90, 0, 0), L: (-90, 0, 0), RL: (-22, 0, 0), LL: (22, 0, 0)}, 5: {R: (-90, 0, 38), L: (-90, 0, -38), RL: (-22, 0, 0), LL: (22, 0, 0)},
        7: {R: (-90, 38, 0), L: (-90, -38, 0)}, 8: {R: (-90, -24, 0), L: (-90, 24, 0)}, 19: {R: (-90, -24, 0), L: (-90, 24, 0)},
        26: {}}, {}, None),
    # The arm goes back over the head as with a trident and throws the leviathan at tick 3. It points at the prey until it bites.
    "tide_bite": (26, {
        0: {R: (-180, 0, 0), L: (-40, 0, 0), W: (0, -22, 0), H: (0, 22, 0)}, 1: {R: (-196, 0, 0), L: (-50, 0, 0), W: (-6, -26, 0), H: (4, 26, 0)},
        3: {R: (-90, 0, 0), L: (35, 0, 0), W: (14, 22, 0), H: (-12, -22, 0), RL: (32, 0, 0), LL: (-32, 0, 0)},
        11: {R: (-90, 0, 0), L: (35, 0, 0), W: (14, 22, 0), H: (-12, -22, 0), RL: (32, 0, 0), LL: (-32, 0, 0)},
        12: {R: (-60, 0, 0), L: (20, 0, 0), W: (6, 0, 0), RL: (20, 0, 0), LL: (-20, 0, 0)}, 18: {R: (-60, 0, 0), L: (10, 0, 0), RL: (0, 0, 0), LL: (0, 0, 0)},
        26: {}}, {}, None),
    # A slow wave from one side to the other that ends with the palms on the mist.
    "tide_mist": (36, {
        0: {R: (-40, 30, 40), L: (-60, 50, 0), W: (6, 34, 0), B: (2, 0, 0), H: (4, -20, 0), RL: (12, 0, 8), LL: (-12, 0, -8)},
        5: {R: (-78, 34, 54), L: (-84, 62, 8), W: (4, 44, 0), B: (2, 0, 0), H: (0, -28, 0), RL: (14, 0, 10), LL: (-14, 0, -10)},
        14: {R: (-84, -22, 4), L: (-84, 22, -4), W: (12, 0, 0), B: (4, 0, 0), H: (4, 0, 0), RL: (18, 0, 10), LL: (-20, 0, -10)},
        22: {R: (-62, 24, 72), L: (-62, -24, -72), W: (-6, -16, 0), B: (-1, 0, 0), H: (-8, 10, 0), RL: (12, 0, 11), LL: (-12, 0, -11)},
        28: {R: (-28, 8, 40), L: (-28, -8, -40), W: (6, -6, 0), B: (0, 0, 0), H: (6, 4, 0), RL: (9, 0, 8), LL: (-9, 0, -8)},
        36: {R: (0, 0, 7), L: (0, 0, -7)}}, {}, None),
    # Stirs the sky with one arm straight up and drives the whirlpool into the ground with both.
    "tide_vortex": (34, {
        0: {R: (-180, 0, 0), L: (0, 0, -20), H: (-30, 0, 0)}, 8: {R: (-180, 0, 0), L: (0, 0, -20), H: (-30, 0, 0)},
        9: {R: (-200, 0, 0), L: (-200, 0, 0), W: (-8, 0, 0), H: (-20, 0, 0)}, 11: {R: (-40, 0, 0), L: (-40, 0, 0), W: (SNEAK, 0, 0), H: (-24, 0, 0)},
        25: {R: (-40, 0, 0), L: (-40, 0, 0), W: (SNEAK, 0, 0), H: (-24, 0, 0)}, 29: {R: (-15, 0, 0), L: (-15, 0, 0)},
        34: {}}, {}, None),
    # Rises with the arms of an evoker, and holds the sky open with both straight up while the leviathan roars.
    "tide_deluge": (84, {
        0: {R: (-25, 0, 0), L: (-25, 0, 0), W: (SNEAK, 0, 0), H: (10, 0, 0)}, 4: {R: (-25, 0, 0), L: (-25, 0, 0), W: (SNEAK, 0, 0), H: (10, 0, 0)},
        7: {**SPELL, H: (-12, 0, 0)}, 27: {**SPELL, H: (-35, 0, 0)}, 46: {**SPELL, H: (-35, 0, 0)},
        49: {R: (-180, 0, -24), L: (-180, 0, 24), H: (-40, 0, 0), W: (-6, 0, 0)}, 72: {R: (-180, 0, -24), L: (-180, 0, 24), H: (-40, 0, 0), W: (-6, 0, 0)},
        78: {R: (-60, 0, 0), L: (-60, 0, 0), H: (-10, 0, 0)}, 84: {}}, {},
        {0: 0, 6: 0, 18: 3, 27: 7, 44: 9, 52: 11, 60: 9, 70: 7, 78: 0, 84: 0}),
    # Brings the leviathan down with both arms: they reach the ground at tick 9, with the impact.
    "tide_deluge_fall": (30, {
        0: SPELL, 4: {R: (-200, 0, 0), L: (-200, 0, 0), W: (-10, 0, 0), H: (-25, 0, 0)}, 7: {R: (-200, 0, 0), L: (-200, 0, 0), W: (-10, 0, 0), H: (-25, 0, 0)},
        9: {R: (-40, 0, 0), L: (-40, 0, 0), W: (SNEAK, 0, 0), H: (-24, 0, 0)}, 22: {R: (-40, 0, 0), L: (-40, 0, 0), W: (SNEAK, 0, 0), H: (-24, 0, 0)},
        30: {}}, {}, None),
}


def animate(armature, name, plain=crimson.animate):
    action, ticks, air = plain(armature, name)
    if name in SWINGS:
        for curve in crimson.curves(action, armature):
            bone, turn = curve.data_path.split('"')[1], curve.data_path.endswith("rotation_euler")
            for key in curve.keyframe_points:
                key.interpolation = "LINEAR" if turn else "BEZIER"
            for limb, axis, degrees, period, phase, start, end in SWINGS[name]:
                if not turn or limb != bone or axis != curve.array_index:
                    continue
                wave = curve.modifiers.new("FNGENERATOR")
                wave.use_additive = True
                wave.function_type = "SIN"
                wave.amplitude = math.radians(degrees)
                wave.phase_multiplier = math.tau / period
                wave.phase_offset = phase * math.tau - (start or 0) * wave.phase_multiplier
                if start is not None:
                    wave.use_restricted_range = True
                    wave.frame_start, wave.frame_end, wave.blend_in, wave.blend_out = start, end, 1, 2
    return action, ticks, air


def export(name, ticks, frames, write=crimson.export):
    # An arm that went over the head can end a whole turn away from where it rests, and would spin to get back there.
    for bone in frames[-1]:
        for axis in range(3):
            turns = round(frames[-1][bone][0][axis] / math.tau)
            for frame in frames:
                frame[bone][0][axis] -= turns * math.tau
    write(name, ticks, frames)
    if name in LOOPS:
        path = crimson.OUT / f"{name}.json"
        clip = json.loads(path.read_text(encoding="utf-8"))
        clip["animations"][name]["loop"] = True
        path.write_text(json.dumps(clip, separators=(",", ":")) + "\n", encoding="utf-8")


crimson.animate, crimson.export = animate, export

if __name__ == "__main__":
    crimson.main()
