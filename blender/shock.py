"""Convulsions of Sobrecarga Neural, animated in Blender: one clip for each way of being built.

    python blender/shock.py [--blend file.blend] [--preview folder] [names...]

Each clip has its own rig with the proportions of the mob it is named after in RIGS. The game does not play the clip
on the rig: it adds these turns to whatever pose the mob had, so every animal of the same build can use it.
"""
import argparse
import json
import math
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import bpy
from mathutils import Vector
from crimson import FPS, ROOT, TO_BLENDER, curves, pixel

OUT = ROOT / "src/main/resources/assets/arcane_grimoires/shock"
TICKS = 60
STANDING = ("biped", "jointed", "resist", "heavy", "quadruped", "creeper")
RED, DARK, SKIN, BLUE = (.6, .1, .13), (.3, .08, .1), (.5, .62, .4), (.25, .28, .45)


def biped(elbows):
    """A zombie. With elbows it is one of the mod's own mobs, whose limbs have two bones."""
    rig = {
        "whole": (None, (0, 24, 0), []),
        "waist": ("whole", (0, 12, 0), []),
        "torso": ("waist", (0, 0, 0), [((-4, 0, -2), (8, 12, 4), RED)]),
        "head": ("waist", (0, 0, 0), [((-4, -8, -4), (8, 8, 8), SKIN)]),
        "arms": ("waist", (0, 2, 0), []),
    }
    half = 6 if elbows else 12
    for side, x in (("r", -5), ("l", 5)):
        out = -3 if side == "r" else -1
        rig["arm_" + side] = ("waist", (x, 2, 0), [((x + out, 0, -2), (4, half, 4), DARK if side == "l" else SKIN)])
        rig["leg_" + side] = ("whole", (x * .38, 12, 0), [((x * .38 - 2, 12, -2), (4, half, 4), BLUE)])
        if elbows:
            rig["forearm_" + side] = ("arm_" + side, (x + out + 2, 6, 0), [((x + out, 6, -2), (4, 6, 4), RED)])
            rig["shin_" + side] = ("leg_" + side, (x * .38, 18, 0), [((x * .38 - 2, 18, -2), (4, 6, 4), DARK)])
    return rig


def quadruped():
    rig = {
        "whole": (None, (0, 24, 0), []),
        "body": ("whole", (0, 8, 0), [((-5, 3, -8), (10, 9, 17), RED)]),
        "head": ("body", (0, 5, -8), [((-4, 0, -14), (8, 8, 6), SKIN)]),
        "tail": ("body", (0, 4, 9), [((-1, 4, 9), (2, 9, 1), DARK)]),
    }
    for name, x, z in (("fr", -3, -6), ("fl", 3, -6), ("hr", -3, 7), ("hl", 3, 7)):
        rig[name] = ("body", (x, 12, z), [((x - 2, 12, z - 2), (4, 12, 4), BLUE if x < 0 else DARK)])
    return rig


def creeper():
    rig = {
        "whole": (None, (0, 24, 0), []),
        "waist": ("whole", (0, 18, 0), []),
        "torso": ("waist", (0, 6, 0), [((-4, 6, -2), (8, 12, 4), SKIN)]),
        "head": ("waist", (0, 6, 0), [((-4, -2, -4), (8, 8, 8), SKIN)]),
    }
    for name, x, z in (("fr", -2, -4), ("fl", 2, -4), ("hr", -2, 4), ("hl", 2, 4)):
        rig[name] = ("whole", (x, 18, z), [((x - 2, 18, z - 2), (4, 6, 4), DARK)])
    return rig


def spider():
    rig = {
        "whole": (None, (0, 24, 0), []),
        "body": ("whole", (0, 15, 0), [((-3, 12, -3), (6, 6, 6), DARK), ((-5, 11, 3), (10, 8, 12), DARK)]),
        "head": ("body", (0, 15, -3), [((-4, 11, -11), (8, 8, 8), RED)]),
    }
    for i, z in enumerate((-1, 0, 1, 2)):
        for side, x in (("r", -4), ("l", 4)):
            start = (x - 15 if x < 0 else x - 1, 14, z * 2.4 - 1)
            rig[f"leg{i}_{side}"] = ("body", (x, 15, z * 2.4), [(start, (16, 2, 2), BLUE if x < 0 else SKIN)])
    return rig


def bird():
    rig = {
        "whole": (None, (0, 18, 0), []),
        "body": ("whole", (0, 18, 0), [((-3, 14, -4), (6, 6, 8), RED)]),
        "head": ("body", (0, 15, -4), [((-2, 9, -6), (4, 6, 3), SKIN)]),
        "tail": ("body", (0, 15, 4), [((-1.5, 15, 4), (3, 1, 5), DARK)]),
    }
    for side, x in (("r", -4), ("l", 4)):
        rig["wing_" + side] = ("body", (x, 14, 0), [((x - .5, 14, -3), (1, 5, 6), DARK if x > 0 else SKIN)])
        rig["tip_" + side] = ("wing_" + side, (x, 19, 0), [((x - .5, 19, -2), (1, 4, 5), BLUE)])
        rig["leg_" + side] = ("body", (x * .4, 19, 1), [((x * .4 - .5, 19, .5), (1, 5, 1), BLUE)])
    return rig


def fish():
    return {
        "whole": (None, (0, 21, 0), []),
        "body": ("whole", (0, 21, 0), [((-1.5, 18, -3), (3, 6, 7), RED)]),
        "head": ("body", (0, 21, -3), [((-1.5, 18.5, -8), (3, 5, 5), SKIN)]),
        "tail": ("body", (0, 21, 4), [((-1, 18.5, 4), (2, 5, 5), DARK)]),
        "tail2": ("tail", (0, 21, 9), [((-.5, 18, 9), (1, 6, 5), BLUE)]),
        "fin_r": ("body", (-1.5, 22, -1), [((-4.5, 21.5, -1), (3, 1, 2), BLUE)]),
        "fin_l": ("body", (1.5, 22, -1), [((1.5, 21.5, -1), (3, 1, 2), BLUE)]),
    }


def slime():
    return {"whole": (None, (0, 24, 0), [((-6, 12, -6), (12, 12, 12), SKIN)])}


REST = {}
# name: rig, keys {tick: {bone: (x, y, z)}}, moves of the whole {tick: (x, up, z)}, scales, tremor {bone: degrees}
CLIPS = {
    # Thrown back by the discharge, down with one leg ahead and the other behind, since they are in one piece and cannot
    # kneel, and one last arch before it lets go.
    "biped": (biped(False), {
        0: REST,
        2: {"waist": (-15, 0, 0), "head": (-44, 0, 0), "arm_r": (-18, 0, 76), "arm_l": (-34, 0, -64), "arms": (-30, 0, 0), "leg_r": (10, 0, 7), "leg_l": (-6, 0, -7)},
        6: {"waist": (-19, 6, 0), "head": (-52, 10, 6), "arm_r": (-6, 0, 52), "arm_l": (-20, 0, -84), "arms": (-44, 0, 0), "leg_r": (16, 0, 8), "leg_l": (-8, 0, -8)},
        12: {"waist": (24, -14, 4), "head": (22, 18, 8), "arm_r": (-74, -36, 8), "arm_l": (-40, 24, -14), "arms": (12, 0, 0), "leg_r": (48, 0, 6), "leg_l": (-36, 0, -6)},
        17: {"waist": (12, -6, -3), "head": (-14, -12, -10), "arm_r": (-48, -20, 26), "arm_l": (-62, 30, -10), "arms": (-20, 0, 6), "leg_r": (66, 0, 6), "leg_l": (-56, 0, -7)},
        23: {"waist": (-14, 26, 9), "head": (-36, -28, 14), "arm_r": (-104, -14, 44), "arm_l": (22, 0, -48), "arms": (-38, 10, 0), "leg_r": (62, 0, 9), "leg_l": (-60, 0, -9)},
        30: {"waist": (20, -28, -9), "head": (30, 24, -14), "arm_r": (16, 0, 38), "arm_l": (-96, 18, -40), "arms": (16, -10, 0), "leg_r": (68, 0, 7), "leg_l": (-54, 0, -9)},
        37: {"waist": (36, 0, 0), "head": (34, 0, 0), "arm_r": (-66, -44, 4), "arm_l": (-66, 44, -4), "arms": (22, 0, 0), "leg_r": (68, 0, 7), "leg_l": (-60, 0, -7)},
        43: {"waist": (-32, 0, 0), "head": (-60, 0, 0), "arm_r": (14, 0, 96), "arm_l": (14, 0, -96), "arms": (-56, 0, 0), "leg_r": (54, 0, 12), "leg_l": (-48, 0, -12)},
        47: {"waist": (-20, 0, 0), "head": (-40, 0, 0), "arm_r": (6, 0, 60), "arm_l": (6, 0, -60), "arms": (-36, 0, 0), "leg_r": (58, 0, 9), "leg_l": (-50, 0, -9)},
        51: {"waist": (34, 0, 0), "head": (40, 0, 0), "arm_r": (-30, 0, 6), "arm_l": (-30, 0, -6), "arms": (8, 0, 0), "leg_r": (58, 0, 6), "leg_l": (-48, 0, -6)},
        60: REST},
        {0: (0, 0, 0), 2: (0, 2.4, 0), 6: (0, 1.4, 0), 9: (0, 0, 0), 60: (0, 0, 0)}, {},
        {"waist": 4, "head": 8, "arm_r": 11, "arm_l": 11, "arms": 6, "leg_r": 3, "leg_l": 3, "whole": 1.4}),
    # The same fall for whoever has elbows and knees.
    "jointed": (biped(True), {
        0: REST,
        2: {"waist": (-16, 0, 0), "head": (-40, 0, 0), "arm_r": (-24, 0, 70), "arm_l": (-36, 0, -60), "forearm_r": (-70, 0, 0), "forearm_l": (-40, 0, 0), "leg_r": (6, 0, 8), "leg_l": (-4, 0, -8)},
        6: {"waist": (-20, 6, 0), "head": (-46, 10, 6), "arm_r": (-10, 0, 56), "arm_l": (-26, 0, -78), "forearm_r": (-104, 0, 0), "forearm_l": (-84, 0, 0), "leg_r": (-6, 0, 8), "leg_l": (2, 0, -8), "shin_r": (18, 0, 0)},
        12: {"waist": (26, -14, 4), "head": (24, 18, 8), "arm_r": (-58, -36, 8), "arm_l": (-36, 24, -14), "forearm_r": (-110, 0, 0), "forearm_l": (-96, 0, 0), "leg_r": (-30, 0, 6), "leg_l": (-34, 0, -6), "shin_r": (74, 0, 0), "shin_l": (72, 0, 0)},
        17: {"waist": (12, -6, -3), "head": (-12, -12, -10), "arm_r": (-30, -20, 26), "arm_l": (-46, 30, -10), "forearm_r": (-84, 0, 0), "forearm_l": (-112, 0, 0), "leg_r": (-6, 0, 8), "leg_l": (-4, 0, -8), "shin_r": (92, 0, 0), "shin_l": (90, 0, 0)},
        23: {"waist": (-14, 26, 9), "head": (-32, -26, 14), "arm_r": (-84, -14, 44), "arm_l": (22, 0, -48), "forearm_r": (-60, 0, 0), "forearm_l": (-100, 0, 0), "leg_r": (-4, 0, 10), "leg_l": (-8, 0, -8), "shin_r": (92, 0, 0), "shin_l": (92, 0, 0)},
        30: {"waist": (18, -28, -9), "head": (28, 24, -14), "arm_r": (16, 0, 38), "arm_l": (-76, 18, -40), "forearm_r": (-108, 0, 0), "forearm_l": (-50, 0, 0), "leg_r": (-8, 0, 8), "leg_l": (-4, 0, -10), "shin_r": (92, 0, 0), "shin_l": (92, 0, 0)},
        37: {"waist": (34, 0, 0), "head": (32, 0, 0), "arm_r": (-50, -40, 4), "arm_l": (-50, 40, -4), "forearm_r": (-120, 0, 0), "forearm_l": (-120, 0, 0), "leg_r": (-8, 0, 7), "leg_l": (-8, 0, -7), "shin_r": (94, 0, 0), "shin_l": (94, 0, 0)},
        43: {"waist": (-30, 0, 0), "head": (-52, 0, 0), "arm_r": (14, 0, 90), "arm_l": (14, 0, -90), "forearm_r": (-24, 0, 0), "forearm_l": (-24, 0, 0), "leg_r": (4, 0, 12), "leg_l": (4, 0, -12), "shin_r": (84, 0, 0), "shin_l": (84, 0, 0)},
        47: {"waist": (-18, 0, 0), "head": (-34, 0, 0), "arm_r": (6, 0, 56), "arm_l": (6, 0, -56), "forearm_r": (-40, 0, 0), "forearm_l": (-40, 0, 0), "leg_r": (0, 0, 9), "leg_l": (0, 0, -9), "shin_r": (88, 0, 0), "shin_l": (88, 0, 0)},
        51: {"waist": (38, 0, 0), "head": (36, 0, 0), "arm_r": (-34, 0, 6), "arm_l": (-34, 0, -6), "forearm_r": (-20, 0, 0), "forearm_l": (-20, 0, 0), "leg_r": (-14, 0, 5), "leg_l": (-30, 0, -5), "shin_r": (86, 0, 0), "shin_l": (70, 0, 0)},
        60: REST},
        {0: (0, 0, 0), 2: (0, 1.2, 0), 6: (0, .4, 0), 12: (0, -3.2, 0), 17: (0, -5.6, 0), 43: (0, -5.3, 0), 51: (0, -4.8, 0), 60: (0, 0, 0)}, {},
        {"waist": 4, "head": 7, "arm_r": 9, "arm_l": 9, "forearm_r": 12, "forearm_l": 12, "leg_r": 2.5, "leg_l": 2.5, "shin_r": 3, "shin_l": 3}),
    # Whoever is strong enough does not fall: it clenches its body, staggers and shakes the current off.
    "resist": (biped(True), {
        0: REST,
        3: {"waist": (-9, 0, 0), "head": (-20, 0, 0), "arm_r": (-14, 0, 34), "arm_l": (-20, 0, -30), "forearm_r": (-60, 0, 0), "forearm_l": (-50, 0, 0), "leg_r": (12, 0, 9), "leg_l": (-10, 0, -9), "shin_r": (6, 0, 0), "shin_l": (10, 0, 0)},
        10: {"waist": (22, -10, 0), "head": (18, 6, 0), "arm_r": (-20, -20, 14), "arm_l": (-48, 46, -8), "forearm_r": (-64, 0, 0), "forearm_l": (-86, 0, 0), "leg_r": (20, 0, 12), "leg_l": (-34, 0, -12), "shin_r": (22, 0, 0), "shin_l": (36, 0, 0)},
        20: {"waist": (18, -14, 3), "head": (6, 12, 4), "arm_r": (-10, -10, 22), "arm_l": (-54, 50, -8), "forearm_r": (-80, 0, 0), "forearm_l": (-92, 0, 0), "leg_r": (18, 0, 12), "leg_l": (-32, 0, -12), "shin_r": (24, 0, 0), "shin_l": (34, 0, 0)},
        31: {"waist": (26, -6, -3), "head": (22, 4, -4), "arm_r": (-26, -24, 12), "arm_l": (-46, 44, -8), "forearm_r": (-70, 0, 0), "forearm_l": (-88, 0, 0), "leg_r": (24, 0, 12), "leg_l": (-38, 0, -12), "shin_r": (26, 0, 0), "shin_l": (42, 0, 0)},
        41: {"waist": (30, -4, 0), "head": (28, 2, 0), "arm_r": (-34, -30, 8), "arm_l": (-50, 44, -8), "forearm_r": (-92, 0, 0), "forearm_l": (-94, 0, 0), "leg_r": (24, 0, 12), "leg_l": (-40, 0, -12), "shin_r": (28, 0, 0), "shin_l": (44, 0, 0)},
        45: {"waist": (-16, 8, 0), "head": (-24, -4, 0), "arm_r": (22, 0, 54), "arm_l": (18, 0, -50), "forearm_r": (-26, 0, 0), "forearm_l": (-26, 0, 0), "leg_r": (16, 0, 13), "leg_l": (-16, 0, -13), "shin_r": (10, 0, 0), "shin_l": (14, 0, 0)},
        51: {"waist": (-6, 4, 0), "head": (-8, -2, 0), "arm_r": (10, 0, 28), "arm_l": (8, 0, -26), "forearm_r": (-30, 0, 0), "forearm_l": (-30, 0, 0), "leg_r": (10, 0, 8), "leg_l": (-10, 0, -8), "shin_r": (6, 0, 0), "shin_l": (8, 0, 0)},
        60: REST},
        {0: (0, 0, 0), 3: (0, -.3, 0), 10: (0, -1.7, 0), 41: (0, -2.1, 0), 45: (0, -.6, 0), 60: (0, 0, 0)}, {},
        {"waist": 1.8, "head": 2.6, "arm_r": 3.4, "arm_l": 3.4, "forearm_r": 5, "forearm_l": 5, "leg_r": 1, "leg_l": 1}),
    # Too heavy to be thrown around: slow blows from inside that bring it down on one knee.
    "heavy": (biped(False), {
        0: REST,
        4: {"waist": (-10, 0, 0), "head": (-26, 0, 0), "arm_r": (-24, 0, 30), "arm_l": (-24, 0, -30), "leg_r": (6, 0, 4), "leg_l": (-6, 0, -4)},
        12: {"waist": (24, 8, 0), "head": (20, 0, 0), "arm_r": (-34, 0, 10), "arm_l": (-20, 0, -16), "leg_r": (56, 0, 4), "leg_l": (-44, 0, -4)},
        20: {"waist": (6, -10, 4), "head": (-18, 10, 0), "arm_r": (-70, 0, 18), "arm_l": (4, 0, -30), "leg_r": (52, 0, 4), "leg_l": (-40, 0, -4)},
        28: {"waist": (28, 10, -4), "head": (24, -8, 0), "arm_r": (-26, 0, 12), "arm_l": (-64, 0, -14), "leg_r": (60, 0, 4), "leg_l": (-48, 0, -4)},
        37: {"waist": (20, 0, 0), "head": (14, 0, 0), "arm_r": (-44, 0, 8), "arm_l": (-44, 0, -8), "leg_r": (58, 0, 4), "leg_l": (-46, 0, -4)},
        43: {"waist": (-20, 0, 0), "head": (-36, 0, 0), "arm_r": (8, 0, 52), "arm_l": (8, 0, -52), "leg_r": (44, 0, 6), "leg_l": (-34, 0, -6)},
        50: {"waist": (18, 0, 0), "head": (22, 0, 0), "arm_r": (-18, 0, 8), "arm_l": (-18, 0, -8), "leg_r": (36, 0, 4), "leg_l": (-30, 0, -4)},
        60: REST},
        {0: (0, 0, 0), 4: (0, 0, 0), 12: (0, -4.2, 0), 28: (0, -4.9, 0), 43: (0, -2.6, 0), 50: (0, -2.2, 0), 60: (0, 0, 0)}, {},
        {"waist": 2.2, "head": 4, "arm_r": 5, "arm_l": 5, "leg_r": 1.4, "leg_l": 1.4}),
    # Four stiff legs that slide apart, a buck, and the head thrown from one side to the other.
    "quadruped": (quadruped(), {
        0: REST,
        2: {"body": (-4, 0, 0), "head": (-46, 0, 0), "tail": (-70, 0, 0), "fr": (-30, 0, 16), "fl": (-30, 0, -16), "hr": (30, 0, 16), "hl": (30, 0, -16)},
        7: {"body": (5, 0, 3), "head": (-30, 22, 8), "tail": (-96, 20, 0), "fr": (-38, 0, 24), "fl": (-34, 0, -22), "hr": (32, 0, 20), "hl": (36, 0, -22)},
        13: {"body": (17, 0, -5), "head": (26, -20, -10), "tail": (-60, -30, 0), "fr": (-72, 0, 14), "fl": (-66, 0, -14), "hr": (14, 0, 12), "hl": (8, 0, -12)},
        20: {"body": (-13, 0, 6), "head": (-40, 26, 12), "tail": (-110, 24, 0), "fr": (22, 0, 12), "fl": (-30, 0, -10), "hr": (58, 0, 14), "hl": (50, 0, -14)},
        27: {"body": (14, 0, -7), "head": (30, -28, -10), "tail": (-54, -34, 0), "fr": (-68, 0, 18), "fl": (-50, 0, -16), "hr": (20, 0, 14), "hl": (30, 0, -16)},
        35: {"body": (6, 0, 4), "head": (8, 18, 6), "tail": (-84, 12, 0), "fr": (-50, 0, 26), "fl": (-52, 0, -26), "hr": (44, 0, 24), "hl": (44, 0, -24)},
        43: {"body": (-6, 0, 0), "head": (-58, 0, 0), "tail": (-124, 0, 0), "fr": (-24, 0, 10), "fl": (-24, 0, -10), "hr": (24, 0, 10), "hl": (24, 0, -10)},
        50: {"body": (5, 0, 0), "head": (28, 0, 0), "tail": (-20, 0, 0), "fr": (-34, 0, 14), "fl": (-34, 0, -14), "hr": (30, 0, 12), "hl": (30, 0, -12)},
        60: REST},
        {0: (0, 0, 0), 2: (0, -.9, 0), 7: (0, -2.2, 0), 13: (0, -3.6, 0), 20: (0, -1.6, 0), 27: (0, -3.4, 0), 35: (0, -4, 0), 43: (0, .6, 0), 50: (0, -2, 0), 60: (0, 0, 0)}, {},
        {"body": 2.4, "head": 8, "tail": 14, "fr": 5, "fl": 5, "hr": 5, "hl": 5}),
    # It has nothing to hold on to: the trunk cracks like a whip over four short legs, and it swells.
    "creeper": (creeper(), {
        0: REST,
        2: {"waist": (-18, 0, 0), "head": (-34, 0, 0), "fr": (-34, 0, 10), "fl": (-34, 0, -10), "hr": (34, 0, 10), "hl": (34, 0, -10)},
        8: {"waist": (26, 12, 4), "head": (22, 14, 8), "fr": (-10, 0, 14), "fl": (24, 0, -8), "hr": (40, 0, 8), "hl": (10, 0, -14)},
        15: {"waist": (-24, -16, -6), "head": (-40, -18, -10), "fr": (-44, 0, 10), "fl": (-20, 0, -14), "hr": (8, 0, 14), "hl": (36, 0, -10)},
        22: {"waist": (22, 20, 8), "head": (30, 20, 12), "fr": (18, 0, 12), "fl": (-28, 0, -10), "hr": (30, 0, 12), "hl": (-14, 0, -12)},
        29: {"waist": (-18, -20, -8), "head": (-28, -22, -12), "fr": (-36, 0, 12), "fl": (14, 0, -12), "hr": (-12, 0, 12), "hl": (32, 0, -12)},
        36: {"waist": (14, 8, 3), "head": (20, 8, 4), "fr": (-18, 0, 12), "fl": (-22, 0, -12), "hr": (22, 0, 12), "hl": (20, 0, -12)},
        43: {"waist": (-26, 0, 0), "head": (-50, 0, 0), "fr": (-40, 0, 16), "fl": (-40, 0, -16), "hr": (40, 0, 16), "hl": (40, 0, -16)},
        50: {"waist": (24, 0, 0), "head": (34, 0, 0), "fr": (-14, 0, 6), "fl": (-14, 0, -6), "hr": (14, 0, 6), "hl": (14, 0, -6)},
        60: REST},
        {0: (0, 0, 0), 2: (0, .6, 0), 8: (0, -.6, 0), 43: (0, 0, 0), 60: (0, 0, 0)},
        {0: (1, 1, 1), 2: (.95, 1.08, .95), 8: (1.04, .97, 1.04), 22: (1.06, .98, 1.06), 36: (1.1, 1.02, 1.1), 43: (1.22, 1.08, 1.22), 48: (.96, .96, .96), 60: (1, 1, 1)},
        {"waist": 5, "head": 8, "fr": 9, "fl": 9, "hr": 9, "hl": 9}),
    # The legs lock, curl over the body and let it drop, then stab the ground without any order.
    "spider": (spider(), {
        0: REST,
        2: {"head": (-24, 0, 0), "body": (-6, 0, 0), **{f"leg{i}_r": (0, 0, -22) for i in range(4)}, **{f"leg{i}_l": (0, 0, 22) for i in range(4)}},
        9: {"head": (18, 16, 10), "body": (4, 0, 6), "leg0_r": (0, -20, 46), "leg0_l": (0, 20, -40), "leg1_r": (0, -8, 58), "leg1_l": (0, 8, -56), "leg2_r": (0, 8, 54), "leg2_l": (0, -8, -58), "leg3_r": (0, 20, 44), "leg3_l": (0, -20, -46)},
        16: {"head": (-10, -18, -8), "body": (-4, 0, -8), "leg0_r": (0, -26, 12), "leg0_l": (0, 30, -64), "leg1_r": (0, -4, 66), "leg1_l": (0, 4, -16), "leg2_r": (0, 6, 14), "leg2_l": (0, -10, -66), "leg3_r": (0, 24, 62), "leg3_l": (0, -14, -12)},
        23: {"head": (14, 20, 8), "body": (5, 0, 9), "leg0_r": (0, -30, 62), "leg0_l": (0, 20, -10), "leg1_r": (0, -10, 14), "leg1_l": (0, 10, -64), "leg2_r": (0, 8, 64), "leg2_l": (0, -6, -14), "leg3_r": (0, 14, 12), "leg3_l": (0, -26, -60)},
        30: {"head": (-12, -16, -10), "body": (-5, 0, -9), "leg0_r": (0, -20, 10), "leg0_l": (0, 34, -66), "leg1_r": (0, -6, 62), "leg1_l": (0, 8, -12), "leg2_r": (0, 10, 12), "leg2_l": (0, -8, -62), "leg3_r": (0, 28, 66), "leg3_l": (0, -16, -10)},
        37: {"head": (16, 0, 0), "body": (3, 0, 0), **{f"leg{i}_r": (0, (i - 1.5) * 14, 60) for i in range(4)}, **{f"leg{i}_l": (0, (1.5 - i) * 14, -60) for i in range(4)}},
        43: {"head": (-34, 0, 0), "body": (-8, 0, 0), **{f"leg{i}_r": (0, (1.5 - i) * -16, -16) for i in range(4)}, **{f"leg{i}_l": (0, (1.5 - i) * 16, 16) for i in range(4)}},
        50: {"head": (14, 0, 0), "body": (4, 0, 0), **{f"leg{i}_r": (0, 0, 30) for i in range(4)}, **{f"leg{i}_l": (0, 0, -30) for i in range(4)}},
        60: REST},
        {0: (0, 0, 0), 2: (0, 3, 0), 9: (0, -4.6, 0), 16: (0, -4.2, 0), 37: (0, -4.8, 0), 43: (0, 2.4, 0), 50: (0, -3.6, 0), 60: (0, 0, 0)}, {},
        {"head": 6, "body": 2.5, **{f"leg{i}_{s}": 9 for i in range(4) for s in "rl"}}),
    # Wings nailed open that only manage to shiver, while the body rolls and loses height.
    "winged": (bird(), {
        0: REST,
        2: {"body": (-18, 0, 0), "head": (-36, 0, 0), "tail": (-30, 0, 0), "wing_r": (0, 0, 96), "wing_l": (0, 0, -96), "tip_r": (0, 0, 10), "tip_l": (0, 0, -10), "leg_r": (40, 0, 10), "leg_l": (40, 0, -10)},
        9: {"body": (8, 8, 20), "head": (20, 22, 0), "tail": (26, 0, 0), "wing_r": (0, 0, 124), "wing_l": (0, 0, -62), "tip_r": (0, 0, 34), "tip_l": (0, 0, 28), "leg_r": (-20, 0, 8), "leg_l": (34, 0, -8)},
        16: {"body": (-10, -10, -24), "head": (-24, -26, 0), "tail": (-34, 0, 0), "wing_r": (0, 0, 58), "wing_l": (0, 0, -126), "tip_r": (0, 0, -30), "tip_l": (0, 0, -34), "leg_r": (36, 0, 8), "leg_l": (-22, 0, -8)},
        24: {"body": (12, 12, 22), "head": (24, 20, 0), "tail": (30, 0, 0), "wing_r": (0, 0, 118), "wing_l": (0, 0, -70), "tip_r": (0, 0, 36), "tip_l": (0, 0, 24), "leg_r": (-14, 0, 8), "leg_l": (30, 0, -8)},
        33: {"body": (-6, -8, -16), "head": (-18, -18, 0), "tail": (-22, 0, 0), "wing_r": (0, 0, 74), "wing_l": (0, 0, -112), "tip_r": (0, 0, -24), "tip_l": (0, 0, -30), "leg_r": (26, 0, 8), "leg_l": (-10, 0, -8)},
        43: {"body": (-28, 0, 0), "head": (-46, 0, 0), "tail": (-44, 0, 0), "wing_r": (0, 0, 132), "wing_l": (0, 0, -132), "tip_r": (0, 0, 20), "tip_l": (0, 0, -20), "leg_r": (50, 0, 14), "leg_l": (50, 0, -14)},
        51: {"body": (20, 0, 0), "head": (34, 0, 0), "tail": (14, 0, 0), "wing_r": (0, 0, 24), "wing_l": (0, 0, -24), "leg_r": (6, 0, 0), "leg_l": (6, 0, 0)},
        60: REST},
        {0: (0, 0, 0), 2: (0, 1.4, 0), 9: (0, -1.2, 0), 33: (0, -2, 0), 43: (0, 1, 0), 51: (0, -2, 0), 60: (0, 0, 0)}, {},
        {"body": 5, "head": 8, "tail": 9, "wing_r": 13, "wing_l": 13, "tip_r": 16, "tip_l": 16, "leg_r": 8, "leg_l": 8}),
    # The body bends into a bow, to one side and to the other, each time with less strength.
    "swimmer": (fish(), {
        0: REST,
        2: {"head": (0, -34, 0), "tail": (0, 40, 0), "tail2": (0, 46, 0), "fin_r": (0, 0, 50), "fin_l": (0, 0, -50), "body": (0, 0, 12)},
        6: {"head": (0, 36, 0), "tail": (0, -44, 0), "tail2": (0, -50, 0), "fin_r": (0, 0, -30), "fin_l": (0, 0, 30), "body": (0, 10, -18)},
        11: {"head": (0, -30, 0), "tail": (0, 42, 0), "tail2": (0, 44, 0), "fin_r": (0, 0, 46), "fin_l": (0, 0, -46), "body": (0, -10, 22)},
        17: {"head": (0, 28, 0), "tail": (0, -38, 0), "tail2": (0, -42, 0), "fin_r": (0, 0, -24), "fin_l": (0, 0, 24), "body": (0, 8, -24)},
        24: {"head": (0, -24, 0), "tail": (0, 32, 0), "tail2": (0, 38, 0), "fin_r": (0, 0, 40), "fin_l": (0, 0, -40), "body": (0, -8, 26)},
        33: {"head": (0, 18, 0), "tail": (0, -26, 0), "tail2": (0, -30, 0), "fin_r": (0, 0, 10), "fin_l": (0, 0, -10), "body": (0, 6, -30)},
        43: {"head": (0, -42, 0), "tail": (0, 50, 0), "tail2": (0, 56, 0), "fin_r": (0, 0, 60), "fin_l": (0, 0, -60), "body": (0, 0, 40)},
        50: {"head": (0, 10, 0), "tail": (0, -14, 0), "tail2": (0, -16, 0), "body": (0, 0, 22)},
        60: REST},
        {0: (0, 0, 0), 2: (0, 2, 0), 6: (0, 0, 0), 11: (0, 1.6, 0), 17: (0, 0, 0), 43: (0, 2.4, 0), 50: (0, 0, 0), 60: (0, 0, 0)}, {},
        {"head": 6, "tail": 10, "tail2": 12, "fin_r": 14, "fin_l": 14, "body": 4}),
    # No bones at all: the discharge pulls it up, flattens it and leaves it trembling like a jelly.
    "blob": (slime(), {
        0: REST, 3: {"whole": (0, 0, 5)}, 9: {"whole": (4, 0, -6)}, 16: {"whole": (-4, 0, 6)}, 24: {"whole": (4, 0, -5)}, 33: {"whole": (-3, 0, 4)}, 43: REST, 60: REST},
        {}, {0: (1, 1, 1), 2: (.74, 1.42, .74), 6: (1.32, .66, 1.32), 10: (.86, 1.2, .86), 14: (1.2, .8, 1.2), 18: (.88, 1.16, .88), 23: (1.16, .84, 1.16), 28: (.9, 1.12, .9),
             34: (1.12, .88, 1.12), 39: (1.26, .74, 1.26), 43: (.62, 1.56, .62), 47: (1.42, .56, 1.42), 51: (.9, 1.12, .9), 55: (1.06, .95, 1.06), 60: (1, 1, 1)},
        {"whole": 3}),
}


def build(name, rig):
    armature = bpy.data.objects.new(name, bpy.data.armatures.new(name))
    bpy.context.scene.collection.objects.link(armature)
    bpy.context.view_layer.objects.active = armature
    bpy.ops.object.mode_set(mode="EDIT")
    for bone, (parent, pivot, _) in rig.items():
        edit = armature.data.edit_bones.new(bone)
        edit.head = pixel(*pivot)
        edit.tail = edit.head + Vector((0, 0, -.2))
        edit.align_roll(TO_BLENDER @ Vector((0, 0, 1)))
        if parent:
            edit.parent = armature.data.edit_bones[parent]
    bpy.ops.object.mode_set(mode="POSE")
    for bone in armature.pose.bones:
        bone.rotation_mode = "XYZ"
    bpy.ops.object.mode_set(mode="OBJECT")
    for bone, (_, _, boxes) in rig.items():
        for i, (start, size, color) in enumerate(boxes):
            corners = [pixel(*(start[a] + size[a] * bit[a] for a in range(3))) for bit in
                       ((0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0), (0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))]
            mesh = bpy.data.meshes.new(f"{name}.{bone}.{i}")
            mesh.from_pydata(corners, [], [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (3, 7, 6, 2), (0, 4, 7, 3), (1, 2, 6, 5)])
            box = bpy.data.objects.new(mesh.name, mesh)
            material = bpy.data.materials.new(mesh.name)
            material.diffuse_color = (*color, 1)
            mesh.materials.append(material)
            bpy.context.scene.collection.objects.link(box)
            box.vertex_groups.new(name=bone).add(range(8), 1, "REPLACE")
            box.modifiers.new("rig", "ARMATURE").object = armature
            box.parent = armature
    return armature


def animate(armature, name):
    _, keys, moves, scales, tremor = CLIPS[name]
    armature.animation_data_create()
    armature.animation_data.action = action = bpy.data.actions.new(name)
    action.use_fake_user = True
    for tick, pose in keys.items():
        for bone in armature.pose.bones:
            if bone.name == "torso":
                continue
            bone.rotation_euler = [math.radians(v) for v in pose.get(bone.name, (0, 0, 0))]
            bone.keyframe_insert("rotation_euler", frame=tick)
    whole = armature.pose.bones["whole"]
    for tick, (x, up, z) in moves.items():
        whole.location = (x / 16, -up / 16, z / 16)
        whole.keyframe_insert("location", frame=tick)
    for tick, scale in scales.items():
        whole.scale = scale
        whole.keyframe_insert("scale", frame=tick)
    for curve in curves(action, armature):
        for key in curve.keyframe_points:
            key.interpolation = "BEZIER"
            key.handle_left_type = key.handle_right_type = "AUTO_CLAMPED"
        bone = curve.data_path.split('"')[1]
        if bone in tremor and curve.data_path.endswith("rotation_euler"):
            # Fast and dirty at first; the second layer is the slower shudder of a tired muscle.
            for strength, scale, start, end in ((1.5, 1.6, 0, 48), (1, 4.3, 6, 54)):
                noise = curve.modifiers.new("NOISE")
                noise.strength = math.radians(tremor[bone]) * strength
                noise.scale = scale
                noise.phase = curve.array_index * 13.7 + sum(map(ord, bone)) * .37 + scale
                noise.use_restricted_range = True
                noise.frame_start, noise.frame_end = start, end
                noise.blend_in, noise.blend_out = 1, 6


def corners(armature, rig):
    """Height over the floor of every corner of the body, in pixels."""
    for bone, (_, _, boxes) in rig.items():
        space = armature.pose.bones[bone].matrix @ armature.data.bones[bone].matrix_local.inverted()
        for start, size, _ in boxes:
            for bit in range(8):
                yield (space @ pixel(*(start[a] + size[a] * (bit >> a & 1) for a in range(3)))).z * 16


def settle(armature, rig, scene):
    """Whoever stands keeps something on the floor and nothing below it, except when it is meant to be in the air."""
    whole = armature.pose.bones["whole"]
    places = []
    for tick in range(TICKS + 1):
        scene.frame_set(tick)
        gap, up = min(corners(armature, rig)), -whole.location.y * 16
        places.append(whole.location.y + (gap / 16 if gap < 0 or up <= 0 else 0))
    for tick, y in enumerate(places):
        whole.location.y = y
        whole.keyframe_insert("location", index=1, frame=tick)


def sample(armature, rig, scene):
    """How every bone is turned, compared to the rest of the rig and leaving out what the whole body does."""
    tracks = {bone: [] for bone in rig if bone not in ("whole", "waist")}
    whole = {"q": [], "p": [], "s": []}
    axes = TO_BLENDER.to_4x4()

    def turn(matrix, track):
        q = (axes.inverted() @ matrix @ axes).to_quaternion().normalized()
        if track and sum(a * b for a, b in zip(track[-1], (q.x, q.y, q.z, q.w))) < 0:
            q.negate()
        track.append([round(v, 4) + 0 for v in (q.x, q.y, q.z, q.w)])

    for tick in range(TICKS + 1):
        scene.frame_set(tick)
        root = armature.pose.bones["whole"]
        space = root.matrix @ armature.data.bones["whole"].matrix_local.inverted()
        turn(space, whole["q"])
        whole["p"].append([round(v * 16, 3) + 0 for v in TO_BLENDER.inverted() @ (space @ root.bone.head_local - root.bone.head_local)])
        whole["s"].append([round(v, 4) for v in root.scale])
        for bone, track in tracks.items():
            turn(space.inverted() @ armature.pose.bones[bone].matrix @ armature.data.bones[bone].matrix_local.inverted(), track)
    return tracks, whole


def export(name, rig, tracks, whole):
    OUT.mkdir(parents=True, exist_ok=True)
    clip = {"ticks": TICKS, "pivot": rig["whole"][1][1], "whole": whole, "bones": tracks}
    (OUT / f"{name}.json").write_text(json.dumps(clip, separators=(",", ":")) + "\n", encoding="utf-8")


def preview(armature, name, folder, scene):
    from PIL import Image
    for other in scene.objects:
        other.hide_render = other is not armature and other.parent is not armature and other.type != "CAMERA" and other.name != "floor"
    camera = bpy.data.objects.get("camera")
    if camera is None:
        camera = bpy.data.objects.new("camera", bpy.data.cameras.new("camera"))
        scene.collection.objects.link(camera)
        scene.camera = camera
        camera.data.lens = 45
        scene.render.engine = "BLENDER_WORKBENCH"
        scene.display.shading.color_type = "MATERIAL"
        scene.display.shading.show_cavity = True
        scene.render.resolution_x, scene.render.resolution_y = 150, 180
        ground = bpy.data.meshes.new("floor")
        ground.from_pydata([(-3, -3, 0), (3, -3, 0), (3, 3, 0), (-3, 3, 0)], [], [(0, 1, 2, 3)])
        ground.materials.append(bpy.data.materials.new("floor"))
        ground.materials[0].diffuse_color = (.12, .2, .1, 1)
        scene.collection.objects.link(bpy.data.objects.new("floor", ground))
    small = name in ("winged", "swimmer", "blob", "spider")
    camera.location = Vector((2.6, -3.7, 1.7)) * (.62 if small else 1)
    aim = Vector((0, 0, .45 if small else .95))
    camera.rotation_euler = (aim - camera.location).to_track_quat("-Z", "Y").to_euler()
    ticks = (0, 2, 6, 9, 13, 17, 23, 30, 37, 43, 51, 57)
    sheet = Image.new("RGB", (150 * len(ticks), 180))
    for i, tick in enumerate(ticks):
        scene.frame_set(tick)
        scene.render.filepath = str(folder / "frame.png")
        bpy.ops.render.render(write_still=True)
        sheet.paste(Image.open(folder / "frame.png").convert("RGB"), (150 * i, 0))
    sheet.save(folder / f"{name}.png")


def main():
    options = argparse.ArgumentParser()
    options.add_argument("names", nargs="*")
    options.add_argument("--blend")
    options.add_argument("--preview")
    options = options.parse_args(sys.argv[1:])
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps = FPS
    scene.frame_end = TICKS
    for i, name in enumerate(options.names or CLIPS):
        rig = CLIPS[name][0]
        armature = build(name, rig)
        animate(armature, name)
        if name in STANDING:
            settle(armature, rig, scene)
        tracks, whole = sample(armature, rig, scene)
        export(name, rig, tracks, whole)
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
