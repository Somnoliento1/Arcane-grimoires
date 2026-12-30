"""How the victims of Prisión de Burbuja float and drown, animated in Blender: one clip for each way of being built.

    python blender/drown.py [--blend file.blend] [--preview folder] [names...]

The bodies are the ones of shock.py. A clip follows the technique tick by tick (BubblePrison.java): the bubble holds the
victim in the air until 70, squeezing every ten ticks; from 76 on a drop covers its head, from 116 on the second one, and
at 150 it breathes again. What the arms do is written once and played in the mirror every other time, so nothing repeats
too soon.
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

# When every pose is reached. "~" plays it in the mirror; "^" only what is above the waist, so that the feet stay put.
FLOATING = ((3, "swept"), (8, "open1"), (11, "shut"), (18, "open2"), (21, "shut~"), (28, "open1~"), (31, "shut"), (38, "open2~"), (41, "shut~"),
            (48, "open1"), (51, "shut"), (58, "open2"), (61, "shut~"), (67, "open1~"))
STANDING_UP = ((73, "fall"), (80, "land"))
STRUGGLE = ((84, "claw1"), (88, "claw2"), (91, "jerk"), (95, "claw1^"), (99, "claw2^"), (101, "jerk"), (105, "claw1"), (108, "claw2"), (111, "jerk"))
GIVING_IN = ((116, "claw1^"), (121, "jerk"), (127, "weak1"), (131, "spasm"), (137, "weak2"), (141, "spasm"), (147, "weak1"), (151, "gasp"), (158, "rest"))
TIMES = FLOATING + STANDING_UP + STRUGGLE + GIVING_IN

# How the whole body turns over in the bubble: forwards, around itself and to a side. It comes down straight.
ADRIFT = {0: (0, 0, 0), 7: (-14, 6, 10), 20: (12, 16, -15), 34: (-13, -14, 13), 49: (11, 12, -17), 62: (-10, -8, 11), 74: (4, 0, -3), 80: (0, 0, 0), 158: (0, 0, 0)}
LYING = {0: (0, 0, 0), 7: (-20, 8, 16), 20: (12, 20, -26), 34: (-16, -18, 24), 49: (14, 14, -28), 62: (-8, -10, 16), 74: (6, 0, -4), 80: (0, 0, 0), 158: (0, 0, 0)}


def both(**bones):
    """The same for the two sides: `arm` becomes arm_r and arm_l."""
    pose = {}
    for name, (x, y, z) in bones.items():
        pose[name + "_r"], pose[name + "_l"] = (x, y, z), (x, -y, -z)
    return pose


BIPED = {
    "swept": {"waist": (-16, 0, 0), "head": (-30, 0, 0), "arm_r": (-30, 0, 84), "arm_l": (-52, 0, -72), "arms": (-34, 0, 0), "leg_r": (34, 0, 10), "leg_l": (-14, 0, -12)},
    "open1": {"waist": (-8, 12, 4), "head": (-16, -14, -6), "arm_r": (-24, 0, 104), "arm_l": (-74, 20, -38), "arms": (-36, 8, 0), "leg_r": (-34, 0, 10), "leg_l": (26, 0, -12)},
    "open2": {"waist": (6, -14, -5), "head": (-22, 12, 8), "arm_r": (-92, -16, 34), "arm_l": (20, 0, -66), "arms": (-22, -8, 0), "leg_r": (24, 0, 14), "leg_l": (-42, 0, -8)},
    "shut": {"waist": (34, 0, 0), "head": (38, 0, 0), "arm_r": (-78, -46, 4), "arm_l": (-70, 44, -4), "arms": (-6, 0, 0), "leg_r": (-58, 0, 3), "leg_l": (-44, 0, -3)},
    "fall": {"waist": (-10, 0, 0), "head": (-24, 0, 0), "arm_r": (-14, 0, 118), "arm_l": (-20, 0, -112), "arms": (-46, 0, 0), "leg_r": (16, 0, 8), "leg_l": (-12, 0, -8)},
    "land": {"waist": (30, 0, 0), "head": (14, 0, 0), "arm_r": (-30, 0, 26), "arm_l": (-26, 0, -30), "arms": (10, 0, 0), "leg_r": (30, 0, 10), "leg_l": (-34, 0, -10)},
    "claw1": {"waist": (10, -10, 4), "head": (-18, 14, 8), "arm_r": (-128, -34, 0), "arm_l": (-98, 42, 0), "arms": (-58, 0, 0), "leg_r": (20, 0, 9), "leg_l": (-24, 0, -9)},
    "claw2": {"waist": (18, 10, -4), "head": (10, -18, -8), "arm_r": (-100, -42, 0), "arm_l": (-130, 34, 0), "arms": (-44, 0, 0), "leg_r": (26, 0, 9), "leg_l": (-18, 0, -9)},
    "jerk": {"waist": (-20, 0, 0), "head": (-42, 0, 0), "arm_r": (-118, -30, 10), "arm_l": (-118, 30, -10), "arms": (-62, 0, 0), "leg_r": (18, 0, 11), "leg_l": (-26, 0, -11)},
    "weak1": {"waist": (30, -8, 6), "head": (26, 10, 10), "arm_r": (-88, -40, 4), "arm_l": (-20, 0, -14), "arms": (-20, 0, 0), "leg_r": (58, 0, 8), "leg_l": (-50, 0, -8)},
    "weak2": {"waist": (22, 10, -6), "head": (8, -14, -12), "arm_r": (-104, -38, 4), "arm_l": (-6, 0, -26), "arms": (-30, 0, 0), "leg_r": (62, 0, 8), "leg_l": (-54, 0, -8)},
    "spasm": {"waist": (4, 0, 0), "head": (-30, 0, 0), "arm_r": (-112, -34, 10), "arm_l": (-40, 0, -40), "arms": (-44, 0, 0), "leg_r": (60, 0, 10), "leg_l": (-52, 0, -10)},
    "gasp": {"waist": (-26, 0, 0), "head": (-50, 0, 0), **both(arm=(14, 0, 82)), "arms": (-50, 0, 0), "leg_r": (40, 0, 11), "leg_l": (-36, 0, -11)},
}
JOINTED = {
    "swept": {"waist": (-16, 0, 0), "head": (-28, 0, 0), "arm_r": (-26, 0, 78), "arm_l": (-44, 0, -66), **both(forearm=(-30, 0, 0)), "leg_r": (18, 0, 10), "leg_l": (-26, 0, -12), "shin_r": (30, 0, 0), "shin_l": (44, 0, 0)},
    "open1": {"waist": (-8, 12, 4), "head": (-16, -14, -6), "arm_r": (-10, 0, 88), "forearm_r": (-34, 0, 0), "arm_l": (-62, 18, -30), "forearm_l": (-58, 0, 0), "leg_r": (-42, 0, 8), "shin_r": (56, 0, 0), "leg_l": (12, 0, -10), "shin_l": (38, 0, 0)},
    "open2": {"waist": (6, -14, -5), "head": (-20, 12, 8), "arm_r": (-76, -14, 30), "forearm_r": (-42, 0, 0), "arm_l": (18, 0, -58), "forearm_l": (-66, 0, 0), "leg_r": (8, 0, 13), "shin_r": (46, 0, 0), "leg_l": (-56, 0, -8), "shin_l": (72, 0, 0)},
    "shut": {"waist": (32, 0, 0), "head": (36, 0, 0), **both(arm=(-52, -40, 6), forearm=(-118, 0, 0)), "leg_r": (-76, 0, 3), "leg_l": (-62, 0, -3), "shin_r": (100, 0, 0), "shin_l": (92, 0, 0)},
    "fall": {"waist": (-10, 0, 0), "head": (-22, 0, 0), **both(arm=(-16, 0, 112), forearm=(-26, 0, 0)), "leg_r": (-22, 0, 8), "leg_l": (-6, 0, -8), "shin_r": (36, 0, 0), "shin_l": (28, 0, 0)},
    "land": {"waist": (30, 0, 0), "head": (12, 0, 0), "arm_r": (-24, 0, 30), "arm_l": (-20, 0, -34), **both(forearm=(-34, 0, 0)), "leg_r": (-50, 0, 9), "leg_l": (-36, 0, -9), "shin_r": (72, 0, 0), "shin_l": (68, 0, 0)},
    "claw1": {"waist": (8, -10, 4), "head": (-16, 14, 8), "arm_r": (-82, -30, 0), "forearm_r": (-98, 0, 0), "arm_l": (-60, 34, 0), "forearm_l": (-116, 0, 0), "leg_r": (-20, 0, 9), "shin_r": (26, 0, 0), "leg_l": (6, 0, -9), "shin_l": (20, 0, 0)},
    "claw2": {"waist": (18, 10, -4), "head": (10, -18, -8), "arm_r": (-58, -36, 0), "forearm_r": (-118, 0, 0), "arm_l": (-86, 30, 0), "forearm_l": (-94, 0, 0), "leg_r": (-28, 0, 9), "shin_r": (38, 0, 0), "leg_l": (0, 0, -9), "shin_l": (30, 0, 0)},
    "jerk": {"waist": (-18, 0, 0), "head": (-38, 0, 0), **both(arm=(-84, -26, 8), forearm=(-104, 0, 0)), "leg_r": (-12, 0, 11), "shin_r": (22, 0, 0), "leg_l": (10, 0, -11), "shin_l": (18, 0, 0)},
    "weak1": {"waist": (26, -8, 6), "head": (26, 10, 10), "arm_r": (-54, -36, 4), "forearm_r": (-108, 0, 0), "arm_l": (-24, 0, -16), "forearm_l": (-30, 0, 0), **both(leg=(-8, 0, 8), shin=(92, 0, 0))},
    "weak2": {"waist": (18, 10, -6), "head": (8, -14, -12), "arm_r": (-70, -34, 4), "forearm_r": (-104, 0, 0), "arm_l": (-8, 0, -28), "forearm_l": (-22, 0, 0), **both(leg=(-5, 0, 8), shin=(92, 0, 0))},
    "spasm": {"waist": (2, 0, 0), "head": (-30, 0, 0), "arm_r": (-80, -30, 10), "forearm_r": (-100, 0, 0), "arm_l": (-30, 0, -40), "forearm_l": (-46, 0, 0), **both(leg=(0, 0, 10), shin=(88, 0, 0))},
    "gasp": {"waist": (-24, 0, 0), "head": (-46, 0, 0), **both(arm=(12, 0, 76), forearm=(-22, 0, 0), leg=(6, 0, 10), shin=(78, 0, 0))},
}
# A boss does not beg for air: it holds its throat, tears at the water and never falls.
RESIST = {**JOINTED,
    "claw1": {"waist": (14, -14, 3), "head": (6, 10, 4), "arm_r": (-46, -34, 0), "forearm_r": (-116, 0, 0), "arm_l": (-44, 0, -46), "forearm_l": (-36, 0, 0), "leg_r": (-26, 0, 12), "shin_r": (28, 0, 0), "leg_l": (20, 0, -12), "shin_l": (16, 0, 0)},
    "claw2": {"waist": (8, 18, -4), "head": (-8, -14, -6), "arm_r": (-50, -34, 0), "forearm_r": (-116, 0, 0), "arm_l": (-104, 40, 0), "forearm_l": (-52, 0, 0), "leg_r": (-28, 0, 12), "shin_r": (32, 0, 0), "leg_l": (18, 0, -12), "shin_l": (20, 0, 0)},
    "jerk": {"waist": (-10, 6, 0), "head": (-22, 0, 0), "arm_r": (-48, -30, 6), "forearm_r": (-116, 0, 0), "arm_l": (-20, 0, -58), "forearm_l": (-70, 0, 0), "leg_r": (-18, 0, 13), "shin_r": (18, 0, 0), "leg_l": (16, 0, -13), "shin_l": (12, 0, 0)},
    "weak1": {"waist": (30, -10, 4), "head": (24, 8, 6), "arm_r": (-48, -36, 2), "forearm_r": (-112, 0, 0), "arm_l": (-42, 10, -8), "forearm_l": (-20, 0, 0), "leg_r": (-52, 0, 10), "shin_r": (62, 0, 0), "leg_l": (12, 0, -10), "shin_l": (52, 0, 0)},
    "weak2": {"waist": (24, 8, -4), "head": (10, -10, -8), "arm_r": (-54, -34, 2), "forearm_r": (-112, 0, 0), "arm_l": (-36, 8, -10), "forearm_l": (-26, 0, 0), "leg_r": (-50, 0, 10), "shin_r": (60, 0, 0), "leg_l": (12, 0, -10), "shin_l": (54, 0, 0)},
    "spasm": {"waist": (12, 0, 0), "head": (-14, 0, 0), "arm_r": (-60, -30, 8), "forearm_r": (-108, 0, 0), "arm_l": (-40, 0, -24), "forearm_l": (-30, 0, 0), "leg_r": (-46, 0, 11), "shin_r": (56, 0, 0), "leg_l": (12, 0, -11), "shin_l": (50, 0, 0)},
    "gasp": {"waist": (-18, 0, 0), "head": (-26, 0, 0), **both(arm=(24, 0, 52), forearm=(-34, 0, 0)), "leg_r": (-18, 0, 12), "shin_r": (22, 0, 0), "leg_l": (16, 0, -12), "shin_l": (14, 0, 0)},
}
# Slow and enormous. Its arms are too long to reach its own face, so it hammers the water over its head.
HEAVY = {
    "swept": {"waist": (-12, 0, 0), "head": (-22, 0, 0), **both(arm=(-30, 0, 46)), "leg_r": (22, 0, 5), "leg_l": (-12, 0, -5)},
    "open1": {"waist": (-6, 9, 3), "head": (-14, -12, 0), "arm_r": (-18, 0, 62), "arm_l": (-66, 0, -22), "leg_r": (-26, 0, 5), "leg_l": (20, 0, -6)},
    "open2": {"waist": (6, -10, -3), "head": (-18, 10, 0), "arm_r": (-82, 0, 20), "arm_l": (18, 0, -48), "leg_r": (20, 0, 6), "leg_l": (-32, 0, -5)},
    "shut": {"waist": (24, 0, 0), "head": (26, 0, 0), **both(arm=(-52, -10, 4)), "leg_r": (-42, 0, 2), "leg_l": (-32, 0, -2)},
    "fall": {"waist": (-6, 0, 0), "head": (-18, 0, 0), **both(arm=(-20, 0, 66)), "leg_r": (12, 0, 5), "leg_l": (-10, 0, -5)},
    "land": {"waist": (26, 0, 0), "head": (12, 0, 0), **both(arm=(-34, 0, 12)), "leg_r": (30, 0, 5), "leg_l": (-32, 0, -5)},
    "claw1": {"waist": (6, -14, 5), "head": (-10, 14, 0), "arm_r": (-172, 0, 12), "arm_l": (-26, 0, -22), "leg_r": (18, 0, 5), "leg_l": (-20, 0, -5)},
    "claw2": {"waist": (18, 14, -5), "head": (14, -14, 0), "arm_r": (-34, 0, 18), "arm_l": (-172, 0, -12), "leg_r": (24, 0, 5), "leg_l": (-16, 0, -5)},
    "jerk": {"waist": (-14, 0, 0), "head": (-30, 0, 0), **both(arm=(-158, 0, 20)), "leg_r": (16, 0, 6), "leg_l": (-20, 0, -6)},
    "weak1": {"waist": (26, -8, 4), "head": (22, 8, 0), "arm_r": (-128, 0, 14), "arm_l": (-30, 0, -8), "leg_r": (56, 0, 4), "leg_l": (-44, 0, -4)},
    "weak2": {"waist": (18, 8, -4), "head": (8, -10, 0), "arm_r": (-58, 0, 10), "arm_l": (-22, 0, -14), "leg_r": (58, 0, 4), "leg_l": (-46, 0, -4)},
    "spasm": {"waist": (4, 0, 0), "head": (-22, 0, 0), "arm_r": (-150, 0, 18), "arm_l": (-54, 0, -20), "leg_r": (54, 0, 5), "leg_l": (-44, 0, -5)},
    "gasp": {"waist": (-18, 0, 0), "head": (-34, 0, 0), **both(arm=(10, 0, 52)), "leg_r": (36, 0, 6), "leg_l": (-30, 0, -6)},
}
# It paddles in the air as dogs do, and on the ground it backs away from its own head.
QUADRUPED = {
    "swept": {"body": (-8, 0, 0), "head": (-36, 0, 0), "tail": (-60, 0, 0), "fr": (-40, 0, 14), "fl": (-30, 0, -14), "hr": (36, 0, 12), "hl": (28, 0, -12)},
    "open1": {"body": (4, 0, 4), "head": (-42, 16, 6), "tail": (-84, 18, 0), "fr": (-66, 0, 12), "fl": (18, 0, -10), "hr": (44, 0, 10), "hl": (-22, 0, -12)},
    "open2": {"body": (-5, 0, -4), "head": (-28, -22, -8), "tail": (-50, -24, 0), "fr": (10, 0, 16), "fl": (-72, 0, -10), "hr": (-30, 0, 12), "hl": (50, 0, -10)},
    "shut": {"body": (8, 0, 0), "head": (34, 0, 0), "tail": (-6, 0, 0), "fr": (-58, 0, 4), "fl": (-50, 0, -4), "hr": (52, 0, 4), "hl": (44, 0, -4)},
    "fall": {"body": (-4, 0, 0), "head": (-30, 0, 0), "tail": (-96, 0, 0), "fr": (-18, 0, 14), "fl": (-14, 0, -14), "hr": (18, 0, 14), "hl": (14, 0, -14)},
    "land": {"body": (6, 0, 0), "head": (14, 0, 0), "tail": (-30, 0, 0), "fr": (-32, 0, 14), "fl": (-28, 0, -14), "hr": (30, 0, 12), "hl": (26, 0, -12)},
    "claw1": {"body": (-9, 0, 5), "head": (-26, 36, 20), "tail": (-70, 30, 0), "fr": (-48, 0, 8), "fl": (12, 0, -10), "hr": (6, 0, 10), "hl": (30, 0, -10)},
    "claw2": {"body": (9, 0, -5), "head": (30, -34, -20), "tail": (-40, -30, 0), "fr": (10, 0, 10), "fl": (-44, 0, -8), "hr": (30, 0, 10), "hl": (4, 0, -10)},
    "jerk": {"body": (-15, 0, 0), "head": (-52, 0, 0), "tail": (-110, 0, 0), "fr": (-56, 0, 10), "fl": (-48, 0, -10), "hr": (26, 0, 12), "hl": (22, 0, -12)},
    "weak1": {"body": (17, 0, 4), "head": (24, 16, 14), "tail": (-24, 10, 0), "fr": (-72, 0, 16), "fl": (-66, 0, -16), "hr": (14, 0, 10), "hl": (10, 0, -10)},
    "weak2": {"body": (15, 0, -5), "head": (6, -20, -16), "tail": (-40, -12, 0), "fr": (-66, 0, 18), "fl": (-72, 0, -16), "hr": (10, 0, 10), "hl": (16, 0, -10)},
    "spasm": {"body": (10, 0, 0), "head": (-36, 0, 0), "tail": (-80, 0, 0), "fr": (-58, 0, 16), "fl": (-58, 0, -16), "hr": (14, 0, 11), "hl": (14, 0, -11)},
    "gasp": {"body": (-10, 0, 0), "head": (-62, 0, 0), "tail": (-116, 0, 0), **{side: (x, 0, z) for side, x, z in (("fr", -20, 10), ("fl", -20, -10), ("hr", 22, 10), ("hl", 22, -10))}},
}
CREEPER = {
    "swept": {"waist": (-16, 0, 0), "head": (-30, 0, 0), "fr": (-36, 0, 12), "fl": (-28, 0, -12), "hr": (36, 0, 12), "hl": (28, 0, -12)},
    "open1": {"waist": (-10, 14, 6), "head": (-26, 16, 8), "fr": (-48, 0, 10), "fl": (24, 0, -12), "hr": (-20, 0, 12), "hl": (44, 0, -10)},
    "open2": {"waist": (12, -16, -7), "head": (-12, -20, -10), "fr": (22, 0, 12), "fl": (-50, 0, -10), "hr": (46, 0, 10), "hl": (-24, 0, -12)},
    "shut": {"waist": (30, 0, 0), "head": (32, 0, 0), "fr": (-34, 0, 2), "fl": (-28, 0, -2), "hr": (30, 0, 2), "hl": (26, 0, -2)},
    "fall": {"waist": (-10, 0, 0), "head": (-22, 0, 0), "fr": (-20, 0, 14), "fl": (-20, 0, -14), "hr": (20, 0, 14), "hl": (20, 0, -14)},
    "land": {"waist": (24, 0, 0), "head": (10, 0, 0), "fr": (-26, 0, 10), "fl": (-26, 0, -10), "hr": (24, 0, 10), "hl": (24, 0, -10)},
    "claw1": {"waist": (-14, 18, 9), "head": (-22, 30, 14), "fr": (-30, 0, 10), "fl": (14, 0, -10), "hr": (10, 0, 10), "hl": (26, 0, -10)},
    "claw2": {"waist": (18, -18, -9), "head": (22, -30, -14), "fr": (12, 0, 10), "fl": (-30, 0, -10), "hr": (26, 0, 10), "hl": (8, 0, -10)},
    "jerk": {"waist": (-24, 0, 0), "head": (-46, 0, 0), "fr": (-32, 0, 13), "fl": (-32, 0, -13), "hr": (30, 0, 13), "hl": (30, 0, -13)},
    "weak1": {"waist": (30, 10, 8), "head": (28, 14, 12), "fr": (-36, 0, 12), "fl": (-30, 0, -12), "hr": (16, 0, 10), "hl": (12, 0, -10)},
    "weak2": {"waist": (24, -12, -8), "head": (6, -16, -12), "fr": (-32, 0, 12), "fl": (-36, 0, -12), "hr": (12, 0, 10), "hl": (16, 0, -10)},
    "spasm": {"waist": (4, 0, 0), "head": (-30, 0, 0), "fr": (-32, 0, 13), "fl": (-32, 0, -13), "hr": (18, 0, 11), "hl": (18, 0, -11)},
    "gasp": {"waist": (-26, 0, 0), "head": (-50, 0, 0), "fr": (-34, 0, 15), "fl": (-34, 0, -15), "hr": (34, 0, 15), "hl": (34, 0, -15)},
}


def legs(right, left, sweep=0):
    """The eight legs of a spider: how high the ones of each side go, from the front to the back."""
    pose = {f"leg{i}_r": (0, (i - 1.5) * sweep, lift) for i, lift in enumerate(right)}
    pose.update({f"leg{i}_l": (0, (1.5 - i) * sweep, -lift) for i, lift in enumerate(left)})
    return pose


# In the bubble the legs open, and close under the body like a hand. On the ground the front ones rub the head, as when it cleans itself.
SPIDER = {
    "swept": {"head": (-20, 0, 0), "body": (-6, 0, 0), **legs((-20, -22, -20, -18), (-20, -22, -20, -18))},
    "open1": {"head": (-14, 14, 8), "body": (4, 0, 5), **legs((-26, 14, -18, 20), (16, -22, 18, -16), 10)},
    "open2": {"head": (12, -16, -8), "body": (-4, 0, -6), **legs((18, -20, 22, -14), (-24, 18, -14, 24), 10)},
    "shut": {"head": (18, 0, 0), "body": (5, 0, 0), **legs((-36, -46, -46, -34), (-32, -44, -48, -36), -8)},
    "fall": {"head": (-16, 0, 0), "body": (-4, 0, 0), **legs((-26, -24, -24, -26), (-26, -24, -24, -26), 6)},
    "land": {"head": (8, 0, 0), "body": (3, 0, 0), **legs((22, 26, 26, 22), (22, 26, 26, 22), 8)},
    "claw1": {"head": (-10, 16, 12), "body": (-7, 0, 4), **legs((0, 8, 4, 2), (0, 2, 8, 4)), "leg0_r": (0, -62, 44), "leg0_l": (0, 48, -22)},
    "claw2": {"head": (8, -16, -12), "body": (-3, 0, -4), **legs((0, 2, 8, 4), (0, 8, 4, 2)), "leg0_r": (0, -48, 22), "leg0_l": (0, 62, -44)},
    "jerk": {"head": (-28, 0, 0), "body": (-10, 0, 0), **legs((0, -8, -6, 8), (0, -8, -6, 8)), "leg0_r": (0, -54, 40), "leg0_l": (0, 54, -40)},
    "weak1": {"head": (16, 12, 10), "body": (6, 0, 6), **legs((36, 40, 38, 30), (28, 34, 36, 32), 10), "leg0_r": (0, -50, 34)},
    "weak2": {"head": (4, -14, -10), "body": (5, 0, -6), **legs((30, 36, 38, 32), (36, 40, 36, 28), 10), "leg0_l": (0, 50, -34)},
    "spasm": {"head": (-20, 0, 0), "body": (0, 0, 0), **legs((20, 24, 22, 20), (20, 24, 22, 20), 12)},
    "gasp": {"head": (-36, 0, 0), "body": (-10, 0, 0), **legs((-14, -16, -14, -12), (-14, -16, -14, -12), 8)},
}
# Wings are no use here, although it rows with them.
WINGED = {
    "swept": {"body": (-14, 0, 0), "head": (-26, 0, 0), "tail": (-20, 0, 0), **both(wing=(0, 0, 104), tip=(0, 0, 20), leg=(36, 0, 8))},
    "open1": {"body": (-8, 8, 10), "head": (-22, 16, 0), "tail": (18, 0, 0), "wing_r": (-24, 0, 116), "wing_l": (20, 0, -58), "tip_r": (0, 0, 26), "tip_l": (0, 0, 20), "leg_r": (30, 0, 8), "leg_l": (-24, 0, -8)},
    "open2": {"body": (8, -10, -12), "head": (-14, -18, 0), "tail": (-24, 0, 0), "wing_r": (22, 0, 52), "wing_l": (-26, 0, -112), "tip_r": (0, 0, -18), "tip_l": (0, 0, -28), "leg_r": (-28, 0, 8), "leg_l": (34, 0, -8)},
    "shut": {"body": (18, 0, 0), "head": (32, 0, 0), "tail": (26, 0, 0), **both(wing=(-16, 0, 8), tip=(0, 0, -34), leg=(-40, 0, 2))},
    "fall": {"body": (-10, 0, 0), "head": (-18, 0, 0), "tail": (-26, 0, 0), **both(wing=(0, 0, 128), tip=(0, 0, 14), leg=(20, 0, 8))},
    "land": {"body": (12, 0, 0), "head": (8, 0, 0), "tail": (8, 0, 0), **both(wing=(0, 0, 40), tip=(0, 0, -10), leg=(-10, 0, 8))},
    "claw1": {"body": (-12, 0, 12), "head": (-20, 34, 16), "tail": (22, 0, 0), "wing_r": (0, 0, 122), "wing_l": (0, 0, -36), "tip_r": (0, 0, 30), "tip_l": (0, 0, 10), "leg_r": (20, 0, 6), "leg_l": (-14, 0, -6)},
    "claw2": {"body": (10, 0, -12), "head": (20, -34, -16), "tail": (-26, 0, 0), "wing_r": (0, 0, 34), "wing_l": (0, 0, -120), "tip_r": (0, 0, -12), "tip_l": (0, 0, -30), "leg_r": (-14, 0, 6), "leg_l": (22, 0, -6)},
    "jerk": {"body": (-20, 0, 0), "head": (-44, 0, 0), "tail": (-34, 0, 0), **both(wing=(0, 0, 134), tip=(0, 0, 24), leg=(38, 0, 10))},
    "weak1": {"body": (14, 0, 16), "head": (28, 14, 8), "tail": (14, 0, 0), "wing_r": (0, 0, 56), "wing_l": (0, 0, -30), "tip_r": (0, 0, -20), "tip_l": (0, 0, 16), "leg_r": (12, 0, 6), "leg_l": (6, 0, -6)},
    "weak2": {"body": (10, 0, -14), "head": (10, -18, -8), "tail": (6, 0, 0), "wing_r": (0, 0, 28), "wing_l": (0, 0, -50), "tip_r": (0, 0, -14), "tip_l": (0, 0, 22), "leg_r": (6, 0, 6), "leg_l": (12, 0, -6)},
    "spasm": {"body": (-6, 0, 0), "head": (-26, 0, 0), "tail": (-14, 0, 0), **both(wing=(0, 0, 84), tip=(0, 0, 10), leg=(20, 0, 8))},
    "gasp": {"body": (-24, 0, 0), "head": (-42, 0, 0), "tail": (-38, 0, 0), **both(wing=(0, 0, 130), tip=(0, 0, 18), leg=(44, 0, 12))},
}
# Water is not what kills these, but the grip around them is.
SWIMMER = {
    "swept": {"head": (0, -26, 0), "tail": (0, 32, 0), "tail2": (0, 38, 0), "fin_r": (0, 0, 46), "fin_l": (0, 0, -46), "body": (0, 0, 10)},
    "open1": {"head": (0, 24, 0), "tail": (0, -30, 0), "tail2": (0, -36, 0), "fin_r": (0, 0, -22), "fin_l": (0, 0, 22), "body": (-8, 8, -14)},
    "open2": {"head": (0, -28, 0), "tail": (0, 34, 0), "tail2": (0, 40, 0), "fin_r": (0, 0, 40), "fin_l": (0, 0, -40), "body": (8, -8, 16)},
    "shut": {"head": (0, 44, 0), "tail": (0, 52, 0), "tail2": (0, 56, 0), "fin_r": (0, 0, 64), "fin_l": (0, 0, -64), "body": (0, 0, -8)},
    "fall": {"head": (0, -12, 0), "tail": (0, 14, 0), "tail2": (0, 18, 0), "fin_r": (0, 0, -34), "fin_l": (0, 0, 34)},
    "land": {"head": (0, 20, 0), "tail": (0, -26, 0), "tail2": (0, -30, 0), "fin_r": (0, 0, 30), "fin_l": (0, 0, -30), "body": (0, 0, 24)},
    "claw1": {"head": (0, -36, 0), "tail": (0, 44, 0), "tail2": (0, 50, 0), "fin_r": (0, 0, 52), "fin_l": (0, 0, -20), "body": (0, 10, 28)},
    "claw2": {"head": (0, 36, 0), "tail": (0, -46, 0), "tail2": (0, -50, 0), "fin_r": (0, 0, -18), "fin_l": (0, 0, 50), "body": (0, -10, -24)},
    "jerk": {"head": (0, -46, 0), "tail": (0, 56, 0), "tail2": (0, 60, 0), "fin_r": (0, 0, 66), "fin_l": (0, 0, -66), "body": (0, 0, 8)},
    "weak1": {"head": (0, 16, 0), "tail": (0, -20, 0), "tail2": (0, -26, 0), "fin_r": (0, 0, 12), "fin_l": (0, 0, -12), "body": (0, 4, -32)},
    "weak2": {"head": (0, -14, 0), "tail": (0, 18, 0), "tail2": (0, 24, 0), "fin_r": (0, 0, 20), "fin_l": (0, 0, -20), "body": (0, -4, -26)},
    "spasm": {"head": (0, -30, 0), "tail": (0, 36, 0), "tail2": (0, 42, 0), "fin_r": (0, 0, 40), "fin_l": (0, 0, -40), "body": (0, 0, -18)},
    "gasp": {"head": (0, 40, 0), "tail": (0, -48, 0), "tail2": (0, -52, 0), "fin_r": (0, 0, 56), "fin_l": (0, 0, -56), "body": (0, 0, 0)},
}
JELLY = {0: (1, 1, 1), 3: (.86, 1.24, .86), 8: (1.08, .92, 1.08), 11: (.80, .84, .80), 18: (1.12, 1.0, 1.12), 21: (.80, .86, .80), 28: (1.04, 1.14, 1.04), 31: (.78, .84, .78),
         38: (1.14, .98, 1.14), 41: (.78, .86, .78), 48: (1.04, 1.14, 1.04), 51: (.76, .84, .76), 58: (1.12, 1.02, 1.12), 61: (.76, .84, .76), 67: (1.06, 1.12, 1.06), 73: (.90, 1.24, .90),
         80: (1.34, .62, 1.34), 85: (.88, 1.18, .88), 91: (.80, .92, .80), 96: (1.16, .88, 1.16), 101: (.80, .94, .80), 106: (1.18, .84, 1.18), 111: (.82, .92, .82), 121: (.86, .88, .86),
         127: (1.26, .72, 1.26), 131: (1.02, .80, 1.02), 137: (1.30, .66, 1.30), 141: (1.06, .76, 1.06), 147: (1.32, .62, 1.32), 151: (.78, 1.42, .78), 155: (1.10, .90, 1.10), 158: (1, 1, 1)}

# name: rig, poses, how it turns over, height of its middle over the feet
CLIPS = {
    "biped": (biped(False), BIPED, ADRIFT, 15), "jointed": (biped(True), JOINTED, ADRIFT, 15), "resist": (biped(True), RESIST, ADRIFT, 15), "heavy": (biped(False), HEAVY, ADRIFT, 15),
    "quadruped": (quadruped(), QUADRUPED, LYING, 14), "creeper": (creeper(), CREEPER, ADRIFT, 13), "spider": (spider(), SPIDER, LYING, 9),
    "winged": (bird(), WINGED, LYING, 0), "swimmer": (fish(), SWIMMER, LYING, 0), "blob": (slime(), {}, LYING, 7),
}
LEGS = ("leg_", "shin_", "fr", "fl", "hr", "hl")


def mirror(pose, feet):
    """The right does what the left did, and back again. Without the feet, those stay as they were."""
    turned = {}
    for bone, (x, y, z) in pose.items():
        if not feet and bone.startswith(LEGS):
            turned[bone] = (x, y, z)
            continue
        sided = "_" in bone or len(bone) == 2
        other = bone[:-1] + {"r": "l", "l": "r"}[bone[-1]] if sided and bone[-1] in "rl" else bone
        turned[other] = (x, -y, -z)
    return turned


def pose_at(poses, name):
    if name == "rest" or not poses:
        return {}
    pose = poses[name.rstrip("~^")]
    return mirror(pose, name.endswith("~")) if name[-1] in "~^" else pose


def animate(armature, name):
    _, poses, drift, _ = CLIPS[name]
    armature.animation_data_create()
    armature.animation_data.action = action = bpy.data.actions.new(name)
    action.use_fake_user = True
    whole = armature.pose.bones["whole"]
    for tick, called in ((0, "rest"),) + TIMES:
        pose = pose_at(poses, called)
        for bone in armature.pose.bones:
            if bone.name in ("torso", "whole"):
                continue
            bone.rotation_euler = [math.radians(v) for v in pose.get(bone.name, (0, 0, 0))]
            bone.keyframe_insert("rotation_euler", frame=tick)
    for tick, turn in drift.items():
        whole.rotation_euler = [math.radians(v) for v in turn]
        whole.keyframe_insert("rotation_euler", frame=tick)
    # Off its feet while the bubble holds it.
    for tick, up in ((0, 0), (5, 2.6), (20, 1.6), (34, 2.8), (49, 1.6), (62, 2.6), (72, 1), (79, 0), (158, 0)):
        whole.location = (0, -up / 16, 0)
        whole.keyframe_insert("location", frame=tick)
    if name == "blob":
        for tick, scale in JELLY.items():
            whole.scale = scale
            whole.keyframe_insert("scale", frame=tick)
    for curve in shock.curves(action, armature):
        for key in curve.keyframe_points:
            key.interpolation = "BEZIER"
            key.handle_left_type = key.handle_right_type = "AUTO_CLAMPED"
        bone = curve.data_path.split('"')[1]
        if curve.data_path.endswith("rotation_euler") and bone != "whole":
            # Nothing is still under water.
            sway = curve.modifiers.new("NOISE")
            sway.strength = math.radians(7 if bone.startswith(("arm", "fore", "wing", "tip", "tail", "fin")) else 4)
            sway.scale = 9
            sway.phase = curve.array_index * 13.7 + sum(map(ord, bone)) * .37
            sway.use_restricted_range = True
            sway.frame_start, sway.frame_end, sway.blend_in, sway.blend_out = 0, TICKS, 6, 14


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
