"""Clips of the corrupted scribe, animated in Blender and exported for GeckoLib.

    python blender/scribe.py [--blend file.blend] [--preview folder] [clips...]

The rig and the exporter are those of the mages (mages.py), with the model that scripts/scribe_assets.py builds. Keys use
the angles of the game: x < 0 raises an arm or a leg to the front, z > 0 opens the right arm and z < 0 the left one, and
an elbow closes with x < 0. Once an arm is over the shoulder z works the other way round. What a key does not name stays as it was. She floats: "air" is how many pixels, and nothing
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
    # The price again, but the grimoires of the second phase let her go sooner: she catches herself on one hand.
    "falter_brief": (54, False, {
        0: REST,
        4: {W: (-16, -10, 0), H: (-24, 6, 0), R: (-30, 0, 40), E: (-50, 0, 0), L: (-50, 0, -28), F: (-70, 0, 0), RL: (-20, 0, 6), RK: (50, 0, 0), LL: (16, 0, -6), LK: (30, 0, 0)},
        10: {**KNEEL, W: (52, 8, 0), H: (14, -8, 0), R: (-62, 0, 14), E: (-6, 0, 0), L: (-104, 40, 0), F: (-112, 0, 0)},
        20: {W: (56, 4, 2), H: (20, -4, 0)},
        30: {W: (50, 8, -2), H: (8, -10, 0), R: (-58, 0, 16), L: (-110, 40, 0)},
        36: {W: (44, 4, 0), H: (-14, 0, 0), E: (-22, 0, 0)},
        44: {W: (-8, 0, 0), H: (-10, 0, 0), R: (10, 0, 40), E: (-16, 0, 0), L: (10, 0, -40), F: (-16, 0, 0), RL: (-20, 0, 4), RK: (44, 0, 0), LL: (6, 0, -4), LK: (30, 0, 0)},
        54: REST}, {0: HOVER, 3: HOVER + 2, 9: 0, 36: 0, 54: HOVER}, {W: (2.4, 11, 35), H: (3.2, 11, 35)}),
    # From one phase to the next: the three books go back into her, something else pushes from inside, and it breaks out at 46.
    "turn": (88, False, {
        0: REST,
        5: {W: (-20, 14, 0), H: (-28, -8, 0), R: (-20, 0, 46), E: (-40, 0, 0), L: (-20, 0, -46), F: (-40, 0, 0), RL: (-26, 0, 5), RK: (40, 0, 0), LL: (12, 0, -5), LK: (30, 0, 0)},
        15: {W: (34, -8, 4), H: (22, 10, 0), R: (-60, -38, 0), E: (-104, 0, 0), L: (-112, 34, 0), F: (-116, 0, 0), RL: (-44, 0, 5), RK: (78, 0, 0), LL: (-18, 0, -5), LK: (66, 0, 0)},
        24: {W: (42, 10, -5), H: (30, -14, 6)},
        32: {W: (30, -12, 5), H: (12, 16, -6), R: (-70, -40, 0), L: (-118, 36, 0)},
        42: {W: (54, 0, 0), H: (38, 0, 0), R: (-74, -40, 0), E: (-112, 0, 0), L: (-74, 40, 0), F: (-112, 0, 0), RL: (-70, 0, 5), RK: (112, 0, 0), LL: (-60, 0, -5), LK: (110, 0, 0)},
        47: {W: (-34, 0, 0), H: (-42, 0, 0), R: (24, 0, 84), E: (-8, 0, 0), L: (24, 0, -84), F: (-8, 0, 0), RL: (-4, 0, 9), RK: (34, 0, 0), LL: (18, 0, -9), LK: (40, 0, 0)},
        58: {W: (-30, 0, 0), H: (-38, 4, 0), R: (16, 0, 96), L: (16, 0, -96)},
        66: {W: (-22, 0, 0), H: (-20, 0, 0), R: (4, 0, 78), L: (4, 0, -78)},
        76: {W: (12, 0, 0), H: (16, 0, 0), R: (-14, 0, 24), E: (-34, 0, 0), L: (-14, 0, -24), F: (-34, 0, 0)},
        88: REST}, {0: HOVER, 5: HOVER + 4, 16: HOVER - 2, 42: HOVER - 3, 52: 17, 66: 18, 88: HOVER}, {W: (3, 14, 45), H: (4.5, 14, 45)}),
    # Abyssal Tides: both hands push a wall of water (23), draw the sea back and push again (46).
    "tide": (62, False, {
        0: REST,
        10: {W: (-14, 10, 0), H: (2, -8, 0), R: (34, 0, 34), E: (-78, 0, 0), L: (34, 0, -34), F: (-78, 0, 0), RL: (-26, 0, 3), RK: (50, 0, 0), LL: (4, 0, -3), LK: (24, 0, 0)},
        19: {W: (-20, 14, 0), H: (6, -12, 0), R: (42, 0, 38), E: (-96, 0, 0), L: (42, 0, -38), F: (-96, 0, 0)},
        23: {W: (24, 0, 0), H: (-18, 0, 0), R: (-92, 0, 6), E: (-4, 0, 0), L: (-92, 0, -6), F: (-4, 0, 0), RL: (-36, 0, 3), RK: (40, 0, 0), LL: (30, 0, -3), LK: (26, 0, 0)},
        28: {W: (22, 0, 0), R: (-86, 0, 14), L: (-86, 0, -14)},
        36: {W: (-12, -16, 0), H: (0, 14, 0), R: (-40, 0, 64), E: (-50, 0, 0), L: (-40, 0, -64), F: (-50, 0, 0), RL: (-8, 0, 3), RK: (40, 0, 0), LL: (0, 0, -3), LK: (40, 0, 0)},
        42: {W: (-20, -20, 0), H: (6, 16, 0), R: (36, 0, 40), E: (-98, 0, 0), L: (36, 0, -40), F: (-98, 0, 0)},
        46: {W: (28, 0, 0), H: (-20, 0, 0), R: (-94, 0, 4), E: (-4, 0, 0), L: (-94, 0, -4), F: (-4, 0, 0), RL: (30, 0, 3), RK: (26, 0, 0), LL: (-38, 0, -3), LK: (42, 0, 0)},
        52: {W: (24, 0, 0), R: (-86, 0, 16), L: (-86, 0, -16)},
        62: REST}, {0: HOVER, 19: HOVER + 5, 23: HOVER - 1, 41: HOVER + 7, 46: HOVER - 1, 62: HOVER}, {}),
    # Abyssal Tides: one arm stirs the sea from above (6 to 42), and the fist closes when it bursts (46).
    "whirl": (60, False, {
        0: REST,
        6: {W: (4, 14, 0), H: (-6, -10, 0), R: (-150, 0, -30), E: (-40, 0, 0), L: (14, 0, -30), F: (-34, 0, 0), RL: (-20, 0, 3), RK: (44, 0, 0), LL: (8, 0, -3), LK: (26, 0, 0)},
        12: {W: (10, 0, 4), R: (-120, 0, -10)},
        18: {W: (2, -14, 0), R: (-150, 0, 24)},
        24: {W: (-8, 0, -4), R: (-186, 0, -6)},
        30: {W: (4, 16, 0), R: (-150, 0, -34)},
        35: {W: (12, 0, 4), R: (-116, 0, -8)},
        39: {W: (-2, -14, 0), R: (-154, 0, 24)},
        42: {W: (-16, 4, 0), H: (-14, 0, 0), R: (-184, 0, -10), E: (-60, 0, 0)},
        46: {W: (26, -18, 0), H: (-16, 12, 0), R: (-64, -14, 0), E: (-30, 0, 0), L: (30, 0, -44), RL: (-34, 0, 3), LL: (22, 0, -3)},
        51: {W: (24, -16, 0), R: (-58, -14, 0), E: (-44, 0, 0)},
        60: REST}, {0: HOVER, 8: HOVER + 4, 42: HOVER + 8, 46: HOVER - 1, 60: HOVER}, {R: (2.5, 46, 53)}),
    # Crimson Lightning: her left hand calls it down three times (21, 37 and 53), each one with more of her body.
    "storm": (68, False, {
        0: REST,
        9: {W: (-8, -18, 0), H: (-16, 12, 0), L: (-168, 0, 10), F: (-20, 0, 0), R: (16, 0, 26), E: (-60, 0, 0), RL: (-14, 0, 3), RK: (40, 0, 0), LL: (10, 0, -3), LK: (30, 0, 0)},
        18: {W: (-14, -24, 0), H: (-18, 16, 0), L: (-182, 0, 14), F: (-36, 0, 0)},
        21: {W: (16, 20, 0), H: (-10, -14, 0), L: (-66, 10, 0), F: (-8, 0, 0), R: (30, 0, 34)},
        29: {W: (-10, 14, 0), H: (-14, -10, 0), R: (-166, 0, -12), E: (-24, 0, 0), L: (10, 0, -30), F: (-50, 0, 0)},
        34: {W: (-16, 22, 0), H: (-18, -14, 0), R: (-184, 0, -14), E: (-40, 0, 0)},
        37: {W: (18, -20, 0), H: (-10, 14, 0), R: (-64, -10, 0), E: (-8, 0, 0), L: (30, 0, -36)},
        45: {W: (-14, 0, 0), H: (-20, 0, 0), R: (-166, 0, -22), E: (-20, 0, 0), L: (-166, 0, 22), F: (-20, 0, 0), RL: (-30, 0, 4), RK: (70, 0, 0), LL: (-10, 0, -4), LK: (60, 0, 0)},
        50: {W: (-26, 0, 0), H: (-22, 0, 0), R: (-188, 0, -16), E: (-44, 0, 0), L: (-188, 0, 16), F: (-44, 0, 0)},
        53: {W: (36, 0, 0), H: (-26, 0, 0), R: (-52, 0, 30), E: (-4, 0, 0), L: (-52, 0, -30), F: (-4, 0, 0), RL: (-10, 0, 6), RK: (30, 0, 0), LL: (24, 0, -6), LK: (30, 0, 0)},
        58: {W: (30, 0, 0), H: (-22, 0, 0), R: (-44, 0, 36), L: (-44, 0, -36)},
        68: REST}, {0: HOVER, 18: HOVER + 4, 21: HOVER + 1, 34: HOVER + 6, 37: HOVER + 2, 50: HOVER + 12, 53: HOVER + 1, 68: HOVER}, {}),
    # Crimson Lightning: she gathers herself and is already on the other side (13, 27 and 41), with a cut in each arrival.
    "steps": (58, False, {
        0: REST,
        8: {W: (30, 28, 0), H: (-24, -24, 0), R: (-40, 40, 0), E: (-84, 0, 0), L: (36, 0, -24), F: (-40, 0, 0), RL: (-60, 0, 3), RK: (94, 0, 0), LL: (14, 0, -3), LK: (56, 0, 0)},
        12: {W: (38, 34, 0), H: (-30, -28, 0)},
        14: {W: (6, -40, 0), H: (-6, 30, 0), R: (-70, -40, 70), E: (-4, 0, 0), L: (40, 0, -50), F: (-10, 0, 0), RL: (-30, 0, 5), RK: (30, 0, 0), LL: (34, 0, -5), LK: (20, 0, 0)},
        22: {W: (30, -30, 0), H: (-24, 26, 0), L: (-40, -40, 0), F: (-84, 0, 0), R: (36, 0, 24), E: (-40, 0, 0), LL: (-60, 0, -3), LK: (94, 0, 0), RL: (14, 0, 3), RK: (56, 0, 0)},
        26: {W: (38, -36, 0), H: (-30, 30, 0)},
        28: {W: (6, 40, 0), H: (-6, -30, 0), L: (-70, 40, -70), F: (-4, 0, 0), R: (40, 0, 50), E: (-10, 0, 0), LL: (-30, 0, -5), LK: (30, 0, 0), RL: (34, 0, 5), RK: (20, 0, 0)},
        36: {W: (36, 0, 0), H: (-28, 0, 0), R: (-50, 42, 0), E: (-96, 0, 0), L: (-50, -42, 0), F: (-96, 0, 0), RL: (-60, 0, 3), RK: (100, 0, 0), LL: (-40, 0, -3), LK: (96, 0, 0)},
        40: {W: (44, 0, 0), H: (-34, 0, 0)},
        42: {W: (-20, 0, 0), H: (-10, 0, 0), R: (-20, 0, 88), E: (-4, 0, 0), L: (-20, 0, -88), F: (-4, 0, 0), RL: (-14, 0, 8), RK: (30, 0, 0), LL: (24, 0, -8), LK: (30, 0, 0)},
        49: {W: (-12, 0, 0), R: (-12, 0, 70), L: (-12, 0, -70)},
        58: REST}, {0: HOVER, 12: 2, 14: HOVER + 2, 26: 2, 28: HOVER + 2, 40: 2, 42: HOVER + 5, 58: HOVER}, {}),
    # Thornwood: her fist goes into the ground (11), finds the root and hauls it out (22); then she closes her arms and it comes down on whoever is there.
    "brambles": (50, False, {
        0: REST,
        5: {W: (-16, 20, 0), H: (-8, -14, 0), R: (-170, 0, 6), E: (-34, 0, 0), L: (-40, 0, -28), F: (-30, 0, 0), RL: (-14, 0, 4), RK: (56, 0, 0), LL: (14, 0, -4), LK: (50, 0, 0)},
        8: {W: (-20, 26, 0), R: (-182, 0, 8), E: (-50, 0, 0)},
        11: {W: (64, -14, 0), H: (-34, 10, 0), R: (-66, -6, 4), E: (-2, 0, 0), L: (20, 0, -40), F: (-40, 0, 0), RL: (-82, 0, 10), RK: (114, 0, 0), LL: (10, 0, -8), LK: (72, 0, 0)},
        15: {W: (67, -20, 4), H: (-40, 16, 0), R: (-62, -10, 4), L: (-58, 22, 0), F: (-26, 0, 0)},
        19: {W: (70, -24, 6), H: (-44, 20, 0), R: (-58, -12, 4), E: (-16, 0, 0), L: (-60, 24, 0), F: (-36, 0, 0)},
        23: {W: (-26, 22, 0), H: (-26, -12, 0), R: (-166, 0, -6), E: (-20, 0, 0), L: (-120, 20, 20), F: (-50, 0, 0), RL: (-34, 0, 5), RK: (62, 0, 0), LL: (20, 0, -6), LK: (24, 0, 0)},
        27: {W: (-30, 16, 0), H: (-30, -8, 0), R: (-176, 0, -4), E: (-8, 0, 0), L: (-170, 0, 8), F: (-24, 0, 0)},
        31: {W: (30, 0, 0), H: (-14, 0, 0), R: (-62, -38, 0), E: (-84, 0, 0), L: (-62, 38, 0), F: (-84, 0, 0), RL: (-44, 0, 5), RK: (70, 0, 0), LL: (-10, 0, -5), LK: (52, 0, 0)},
        36: {W: (34, 0, 0), H: (-18, 0, 0), R: (-58, -44, 0), E: (-96, 0, 0), L: (-58, 44, 0), F: (-96, 0, 0)},
        42: {W: (-4, 0, 0), H: (-2, 0, 0), R: (-20, 0, 46), E: (-20, 0, 0), L: (-20, 0, -46), F: (-20, 0, 0), RL: (-16, 0, 4), RK: (38, 0, 0), LL: (6, 0, -4), LK: (28, 0, 0)},
        50: REST}, {0: HOVER, 8: HOVER + 9, 11: 0, 19: 0, 24: HOVER + 10, 28: HOVER + 10, 32: HOVER + 1, 50: HOVER}, {W: (2.2, 12, 20), R: (2.6, 12, 20)}),
    # Thornwood: one hand aims, the other draws the thorns back like a bow and lets them go (12, 23); the last ones leave from both (34).
    "thorns": (54, False, {
        0: REST,
        4: {W: (4, 16, 0), H: (-2, -14, 0), L: (-84, -6, 0), F: (-12, 0, 0), R: (-76, 4, 6), E: (-20, 0, 0)},
        9: {W: (-6, 46, 0), H: (4, -42, 0), L: (-86, 42, 0), F: (-4, 0, 0), R: (-78, 74, 24), E: (-112, 0, 0), RL: (14, 0, 5), RK: (40, 0, 0), LL: (-30, 0, -4), LK: (34, 0, 0)},
        11: {W: (-9, 50, 0), H: (5, -46, 0), R: (-78, 80, 26), E: (-120, 0, 0)},
        13: {W: (14, -18, 0), H: (-8, 12, 0), R: (-92, -14, 12), E: (-2, 0, 0), L: (24, 0, -42), F: (-36, 0, 0), RL: (-34, 0, 3), RK: (34, 0, 0), LL: (24, 0, -3), LK: (30, 0, 0)},
        16: {W: (8, -16, 0), H: (-4, 14, 0), R: (-84, 6, 0), E: (-12, 0, 0), L: (-76, -4, -6), F: (-20, 0, 0)},
        20: {W: (-6, -46, 0), H: (4, 42, 0), R: (-86, -42, 0), E: (-4, 0, 0), L: (-78, -74, -24), F: (-112, 0, 0), LL: (14, 0, -5), LK: (40, 0, 0), RL: (-30, 0, 4)},
        22: {W: (-9, -50, 0), H: (5, 46, 0), L: (-78, -80, -26), F: (-120, 0, 0)},
        24: {W: (14, 18, 0), H: (-8, -12, 0), L: (-92, 14, -12), F: (-2, 0, 0), R: (24, 0, 42), E: (-36, 0, 0), LL: (-34, 0, -3), LK: (34, 0, 0), RL: (24, 0, 3), RK: (30, 0, 0)},
        30: {W: (34, 0, 0), H: (-20, 0, 0), R: (-70, -48, 0), E: (-92, 0, 0), L: (-70, 48, 0), F: (-92, 0, 0), RL: (-66, 0, 4), RK: (106, 0, 0), LL: (-50, 0, -4), LK: (102, 0, 0)},
        33: {W: (40, 0, 0), H: (-24, 0, 0), R: (-74, -52, 0), E: (-104, 0, 0), L: (-74, 52, 0), F: (-104, 0, 0)},
        35: {W: (-20, 0, 0), H: (4, 0, 0), R: (-74, 0, 74), E: (-2, 0, 0), L: (-74, 0, -74), F: (-2, 0, 0), RL: (-18, 0, 14), RK: (24, 0, 0), LL: (18, 0, -14), LK: (28, 0, 0)},
        41: {W: (-14, 0, 0), H: (0, 0, 0), R: (-60, 0, 66), L: (-60, 0, -66)},
        54: REST}, {0: HOVER, 11: HOVER + 2, 13: HOVER - 1, 22: HOVER + 3, 24: HOVER, 33: HOVER + 6, 35: HOVER + 9, 54: HOVER}, {R: (1.6, 8, 11), L: (1.6, 19, 22)}),
    # Eternal Winter: her palm freezes the floor (20) and the ice runs; then she folds herself and it closes around her (53).
    "glacier": (66, False, {
        0: REST,
        8: {W: (-10, 24, 0), H: (-6, -18, 0), R: (-150, 0, 10), E: (-30, 0, 0), L: (-30, 0, -34), F: (-20, 0, 0), RL: (-10, 0, 3), RK: (48, 0, 0), LL: (12, 0, -3), LK: (36, 0, 0)},
        16: {W: (-20, 30, 0), H: (-8, -22, 0), R: (-180, 0, 8), E: (-44, 0, 0), L: (-20, 0, -52)},
        20: {W: (58, -12, 0), H: (-44, 8, 0), R: (-72, 0, 6), E: (-2, 0, 0), L: (34, 0, -48), F: (-10, 0, 0), RL: (-80, 0, 8), RK: (112, 0, 0), LL: (6, 0, -6), LK: (70, 0, 0)},
        34: {W: (55, -6, 0), H: (-46, 4, 0), R: (-69, 0, 8), L: (40, 0, -56)},
        42: {W: (22, 0, 0), H: (4, 0, 0), R: (-64, -44, 0), E: (-98, 0, 0), L: (-64, 44, 0), F: (-98, 0, 0), RL: (-70, 0, 4), RK: (110, 0, 0), LL: (-58, 0, -4), LK: (108, 0, 0)},
        50: {W: (36, 0, 0), H: (22, 0, 0), R: (-70, -50, 0), E: (-108, 0, 0), L: (-70, 50, 0), F: (-108, 0, 0)},
        53: {W: (-22, 0, 0), H: (-28, 0, 0), R: (-20, 0, 92), E: (-2, 0, 0), L: (-20, 0, -92), F: (-2, 0, 0), RL: (-6, 0, 12), RK: (20, 0, 0), LL: (10, 0, -12), LK: (24, 0, 0)},
        58: {W: (-16, 0, 0), H: (-18, 0, 0), R: (-12, 0, 78), L: (-12, 0, -78)},
        66: REST}, {0: HOVER, 16: HOVER + 9, 20: 0, 34: 0, 42: HOVER + 5, 50: HOVER + 7, 53: HOVER + 4, 66: HOVER}, {W: (1.4, 20, 34), H: (2, 43, 52)}),
    # Eternal Winter: she turns slowly inside her own storm and closes her fists (36); then both hands bring the sky down (64).
    "blizzard": (76, False, {
        0: REST,
        8: {B: (0, 20, 0), W: (12, 0, 0), H: (10, 0, 0), R: (-40, -30, 0), E: (-90, 0, 0), L: (-40, 30, 0), F: (-90, 0, 0), RL: (-30, 0, 3), RK: (70, 0, 0), LL: (-10, 0, -3), LK: (60, 0, 0)},
        18: {B: (0, -80, 0), W: (-8, 0, 0), H: (-14, 0, 0), R: (-30, 0, 70), E: (-16, 0, 0), L: (-30, 0, -70), F: (-16, 0, 0), RL: (-14, 0, 5), RK: (40, 0, 0), LL: (10, 0, -5), LK: (36, 0, 0)},
        33: {B: (0, -350, 0), W: (-14, 0, 0), H: (-22, 0, 0), R: (-30, 0, 98), E: (-10, 0, 0), L: (-30, 0, -98), F: (-10, 0, 0)},
        36: {B: (0, -360, 0), W: (18, 0, 0), H: (-6, 0, 0), R: (-60, 0, 20), E: (-96, 0, 0), L: (-60, 0, -20), F: (-96, 0, 0), RL: (-40, 0, 4), RK: (66, 0, 0), LL: (-24, 0, -4), LK: (62, 0, 0)},
        42: {W: (14, 0, 0), H: (-4, 0, 0), R: (-56, 0, 24), L: (-56, 0, -24)},
        54: {W: (-22, 0, 0), H: (-20, 0, 0), R: (-170, 0, -8), E: (-16, 0, 0), L: (-170, 0, 8), F: (-16, 0, 0), RL: (-12, 0, 4), RK: (54, 0, 0), LL: (16, 0, -4), LK: (60, 0, 0)},
        61: {W: (-28, 0, 0), H: (-22, 0, 0), R: (-186, 0, -10), E: (-40, 0, 0), L: (-186, 0, 10), F: (-40, 0, 0)},
        64: {W: (38, 0, 0), H: (-28, 0, 0), R: (-50, 0, 30), E: (-4, 0, 0), L: (-50, 0, -30), F: (-4, 0, 0), RL: (-20, 0, 6), RK: (36, 0, 0), LL: (22, 0, -6), LK: (30, 0, 0)},
        69: {W: (28, 0, 0), H: (-20, 0, 0), R: (-40, 0, 32), L: (-40, 0, -32)},
        76: {**REST, B: (0, -360, 0)}}, {0: HOVER, 8: HOVER - 1, 33: HOVER + 12, 36: HOVER + 7, 48: HOVER + 8, 61: HOVER + 15, 64: HOVER + 1, 76: HOVER}, {H: (1.6, 20, 34), W: (1.6, 52, 62)}),
    # Phantom Steel, as Saber would: two cuts with a step in each one (14 and 27), and the sword comes down with both hands (44).
    "slashes": (64, False, {
        0: REST,
        7: {W: (4, 46, 0), H: (0, -38, 0), R: (-54, 62, 26), E: (-64, 0, 0), L: (-46, 30, 0), F: (-60, 0, 0), RL: (18, 0, 5), RK: (44, 0, 0), LL: (-36, 0, -4), LK: (40, 0, 0)},
        12: {W: (2, 54, 0), H: (2, -46, 0), R: (-52, 72, 30), E: (-76, 0, 0)},
        14: {W: (16, -36, 0), H: (-10, 30, 0), R: (-82, -48, 0), E: (-4, 0, 0), L: (34, 0, -44), F: (-30, 0, 0), RL: (-44, 0, 4), RK: (40, 0, 0), LL: (32, 0, -4), LK: (26, 0, 0)},
        18: {W: (14, -52, 0), H: (-8, 44, 0), R: (-76, -74, 0), E: (-20, 0, 0)},
        24: {W: (4, -60, 0), H: (-2, 50, 0), R: (-84, -88, 0), E: (-64, 0, 0), L: (16, 0, -38), RL: (-20, 0, 4), LL: (-8, 0, -4)},
        27: {W: (14, 38, 0), H: (-8, -32, 0), R: (-86, 56, 18), E: (-3, 0, 0), L: (10, 0, -50), F: (-20, 0, 0), RL: (30, 0, 5), RK: (28, 0, 0), LL: (-42, 0, -4), LK: (42, 0, 0)},
        31: {W: (10, 48, 0), H: (-6, -40, 0), R: (-78, 70, 26), E: (-16, 0, 0)},
        38: {W: (-22, 8, 0), H: (-4, -6, 0), R: (-172, 0, -6), E: (-50, 0, 0), L: (-166, 0, 14), F: (-66, 0, 0), RL: (-28, 0, 4), RK: (64, 0, 0), LL: (16, 0, -4), LK: (58, 0, 0)},
        42: {W: (-30, 6, 0), H: (0, -4, 0), R: (-188, 0, -6), E: (-70, 0, 0), L: (-182, 0, 14), F: (-84, 0, 0)},
        44: {W: (46, -4, 0), H: (-34, 2, 0), R: (-58, -18, 0), E: (-3, 0, 0), L: (-58, 24, 0), F: (-14, 0, 0), RL: (-62, 0, 6), RK: (66, 0, 0), LL: (24, 0, -6), LK: (44, 0, 0)},
        52: {W: (42, -4, 0), H: (-30, 2, 0), R: (-54, -18, 0), L: (-54, 24, 0)},
        64: REST}, {0: HOVER, 12: 2, 14: 3, 24: HOVER, 27: 3, 42: HOVER + 13, 44: 1, 52: 1, 64: HOVER}, {R: (1.4, 44, 50)}),
    # Phantom Steel: the swords come up with her hands. The right one lets the first rows fall (30), the left one the others (48), and both the great one (62).
    "blades": (74, False, {
        0: REST,
        6: {W: (16, 0, 0), H: (-6, 0, 0), R: (-20, 0, 30), E: (-10, 0, 0), L: (-20, 0, -30), F: (-10, 0, 0), RL: (-30, 0, 3), RK: (62, 0, 0), LL: (-12, 0, -3), LK: (54, 0, 0)},
        20: {W: (-14, 0, 0), H: (-20, 0, 0), R: (-140, 0, -36), E: (-20, 0, 0), L: (-140, 0, 36), F: (-20, 0, 0), RL: (-8, 0, 3), RK: (34, 0, 0), LL: (10, 0, -3), LK: (30, 0, 0)},
        27: {W: (-18, 12, 0), H: (-18, -10, 0), R: (-166, 0, -20), E: (-34, 0, 0), L: (-138, 0, 38)},
        30: {W: (16, -24, 0), H: (-12, 18, 0), R: (-58, -16, 0), E: (-4, 0, 0), L: (-128, 0, 44), RL: (-26, 0, 3), LL: (18, 0, -3)},
        38: {W: (8, -12, 0), H: (-10, 10, 0), R: (-30, 0, 30), E: (-16, 0, 0), L: (-150, 0, 30)},
        45: {W: (-16, -14, 0), H: (-18, 10, 0), L: (-170, 0, 18), F: (-36, 0, 0)},
        48: {W: (16, 24, 0), H: (-12, -18, 0), L: (-58, 16, 0), F: (-4, 0, 0), R: (20, 0, 40), RL: (18, 0, 3), LL: (-26, 0, -3)},
        55: {W: (-20, 0, 0), H: (-24, 0, 0), R: (-170, 0, -14), E: (-24, 0, 0), L: (-170, 0, 14), F: (-24, 0, 0), RL: (-20, 0, 4), RK: (60, 0, 0), LL: (8, 0, -4), LK: (56, 0, 0)},
        59: {W: (-26, 0, 0), R: (-184, 0, -12), E: (-44, 0, 0), L: (-184, 0, 12), F: (-44, 0, 0)},
        62: {W: (50, 0, 0), H: (-36, 0, 0), R: (-60, -6, 0), E: (-4, 0, 0), L: (-60, 6, 0), F: (-4, 0, 0), RL: (-60, 0, 6), RK: (76, 0, 0), LL: (16, 0, -6), LK: (54, 0, 0)},
        67: {W: (44, 0, 0), H: (-30, 0, 0), R: (-52, 0, 10), L: (-52, 0, -10)},
        74: REST}, {0: HOVER, 6: 2, 22: HOVER + 9, 30: HOVER + 5, 45: HOVER + 9, 48: HOVER + 5, 59: HOVER + 14, 62: 1, 67: 2, 74: HOVER}, {R: (1.5, 10, 26), L: (1.5, 10, 26)}),
    # Shadow Eclipse: she folds and the floor takes her (12). From then on this is how her shadows wait, and she too, until she goes through (53).
    "stalk": (72, False, {
        0: REST,
        4: {W: (-10, 0, 0), H: (-16, 0, 0), R: (-30, 0, 50), E: (-40, 0, 0), L: (-30, 0, -50), F: (-40, 0, 0)},
        12: {W: (40, 0, 0), H: (20, 0, 0), R: (-60, -40, 0), E: (-90, 0, 0), L: (-60, 40, 0), F: (-90, 0, 0), RL: (-60, 0, 4), RK: (104, 0, 0), LL: (-40, 0, -4), LK: (100, 0, 0)},
        17: {B: (16, 0, 0), W: (34, 16, 0), H: (-44, -12, 0), R: (52, 0, 44), E: (-36, 0, 0), L: (36, 0, -56), F: (-30, 0, 0), RL: (-66, 0, 6), RK: (84, 0, 0), LL: (34, 0, -6), LK: (46, 0, 0)},
        34: {B: (18, 0, 0), W: (36, 10, 0), H: (-46, -8, 0), R: (56, 0, 50), L: (42, 0, -60)},
        52: {B: (20, 0, 0), W: (38, 24, 0), H: (-48, -18, 0), R: (62, 0, 54), L: (44, 0, -60)},
        55: {B: (30, 0, 0), W: (16, -34, 0), H: (-40, 24, 0), R: (-76, -52, 0), E: (-2, 0, 0), L: (60, 0, -40), F: (-8, 0, 0), RL: (20, 0, 4), RK: (20, 0, 0), LL: (36, 0, -4), LK: (30, 0, 0)},
        60: {B: (-4, 0, 0), W: (6, -46, 0), H: (-6, 36, 0), R: (-60, -64, 0), E: (-20, 0, 0), L: (20, 0, -44), RL: (-24, 0, 3), RK: (40, 0, 0), LL: (12, 0, -3), LK: (34, 0, 0)},
        72: {**REST, B: (0, 0, 0)}}, {0: HOVER, 4: HOVER + 3, 12: 1, 17: 2, 52: 2, 56: 6, 62: HOVER, 72: HOVER}, {H: (2.4, 18, 52)}),
    # Shadow Eclipse: she lifts something black over her head; the shadows turn (27 to 63), she stops them and drags them back (71 to 103).
    "eclipse": (108, False, {
        0: REST,
        8: {W: (22, 0, 0), H: (14, 0, 0), R: (-40, -28, 0), E: (-80, 0, 0), L: (-40, 28, 0), F: (-80, 0, 0), RL: (-36, 0, 3), RK: (74, 0, 0), LL: (-16, 0, -3), LK: (66, 0, 0)},
        18: {W: (-16, 0, 0), H: (-30, 0, 0), R: (-168, 0, -14), E: (-14, 0, 0), L: (-168, 0, 14), F: (-14, 0, 0), RL: (-10, 0, 3), RK: (36, 0, 0), LL: (8, 0, -3), LK: (30, 0, 0)},
        27: {W: (-8, 0, 0), H: (-16, 0, 0), R: (-24, 0, 92), E: (-10, 0, 0), L: (-24, 0, -92), F: (-10, 0, 0), RL: (-12, 0, 6), RK: (30, 0, 0), LL: (10, 0, -6), LK: (26, 0, 0)},
        45: {W: (-5, 6, 2), H: (-12, -6, 0), R: (-20, 0, 98), L: (-28, 0, -86)},
        61: {W: (-9, -6, -2), H: (-16, 6, 0), R: (-28, 0, 86), L: (-20, 0, -98)},
        65: {W: (20, 0, 0), H: (-4, 0, 0), R: (-60, -24, 0), E: (-92, 0, 0), L: (-60, 24, 0), F: (-92, 0, 0), RL: (-34, 0, 4), RK: (66, 0, 0), LL: (-16, 0, -4), LK: (60, 0, 0)},
        71: {W: (-14, 0, 0), H: (-22, 0, 0), R: (-30, 0, 100), E: (-6, 0, 0), L: (-30, 0, -100), F: (-6, 0, 0), RL: (-8, 0, 8), RK: (24, 0, 0), LL: (12, 0, -8), LK: (26, 0, 0)},
        86: {W: (-8, -6, -2), H: (-14, 6, 0), R: (-24, 0, 90), L: (-30, 0, -98)},
        98: {W: (-4, 4, 0), H: (-4, -4, 0), R: (-20, 0, 78), E: (-14, 0, 0), L: (-20, 0, -78), F: (-14, 0, 0)},
        108: REST}, {0: HOVER, 8: HOVER - 2, 20: HOVER + 9, 60: HOVER + 10, 65: HOVER + 6, 72: HOVER + 10, 96: HOVER + 7, 108: HOVER}, {R: (1.5, 12, 26), L: (1.5, 12, 26), H: (2, 30, 62)}),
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
