"""Clips of the corrupted mages, animated in Blender and exported for GeckoLib.

    python blender/mages.py [--blend file.blend] [ash_mage stone_mage thunder_mage tide_mage]

The rig is the model of the game, which scripts/mage_assets.py builds. The keys below use the angles of the game's own
clips: x < 0 raises an arm to the front, y turns it to the sides once it is raised and z > 0 opens the right arm. Here the
arms hang from the waist, so a turn of the waist carries them along. The left arm holds the book with the corrupted
mage's own clips, which are copied as they are. Unless a clip says "air", something always rests on the floor and nothing
goes through it.
"""
import argparse
import json
import math
import pathlib
import sys

import bpy
from mathutils import Euler, Matrix, Vector

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/arcane_grimoires"
FPS = 20
# The model seen from Blender, with z going up. Its x is mirrored first, as GeckoLib does when it loads it.
AXES = Matrix(((1, 0, 0), (0, 0, -1), (0, 1, 0)))
W, H, R, E, L, F, RL, LL, B = "waist", "head", "right-arm2", "right-forearm", "left-arm", "left-forearm", "right-leg", "left-leg", "root"
FEET = ("right-leg", "right-kneel", "left-leg", "left-kneel", "bota_der", "bota_izq")
HIPS = (0, 10, .5)
S = "baculo"
# How the drowned mage rests on his staff.
HOLD = {R: (-28, 0, 6), E: (-52, 0, 0), S: (4, 0, 0)}


# The rods of the thunder mage never stop: their ring looks the same every sixty degrees.
# mage: clip: ticks, loops, keys {tick: {bone: (x, y, z)}}, tremor {bone: (degrees, from, to)}, air {tick: pixels}
CLIPS = {
    "ash_mage": {
        "idle": (48, True, {
            0: {W: (1, 0, 0), H: (2, 0, 0), R: (0, 0, 2), L: (0, 0, -2), "capa": (0, 0, 0), "capa_baja": (0, 0, 2), "farol": (0, 0, 0)},
            12: {W: (2.5, 1.5, 0), H: (0, -3, 0), R: (-3, 0, 4), L: (-2, 0, -3), "capa": (3, 0, 1), "capa_baja": (5, 0, 0), "farol": (-3, 0, 4)},
            24: {W: (3, 0, 0), H: (-2, 0, 0), R: (-4, 0, 5), L: (-3, 0, -4), "capa": (4, 0, 0), "capa_baja": (7, 0, -2), "farol": (0, 0, 0)},
            36: {W: (2.5, -1.5, 0), H: (0, 3, 0), R: (-2, 0, 3), L: (-1, 0, -3), "capa": (2, 0, -1), "capa_baja": (3, 0, 0), "farol": (-3, 0, -4)}}, {}, None),
        "walk": (20, True, {
            0: {W: (5, 4, 0), H: (-3, -3, 0), R: (20, 0, 4), L: (-16, 0, -4), RL: (-22, 0, 0), LL: (22, 0, 0), "capa": (8, 0, 2), "capa_baja": (10, 0, 0), "farol": (-8, 0, 6)},
            5: {W: (6, 0, 0), H: (-4, 0, 0), R: (2, 0, 5), L: (2, 0, -5), "capa": (10, 0, 0), "capa_baja": (16, 0, 0), "farol": (4, 0, 0)},
            10: {W: (5, -4, 0), H: (-3, 3, 0), R: (-16, 0, 4), L: (20, 0, -4), RL: (22, 0, 0), LL: (-22, 0, 0), "capa": (8, 0, -2), "capa_baja": (10, 0, 0), "farol": (-8, 0, -6)},
            15: {W: (6, 0, 0), H: (-4, 0, 0), R: (2, 0, 5), L: (2, 0, -5), "capa": (10, 0, 0), "capa_baja": (16, 0, 0), "farol": (4, 0, 0)}}, {}, None),
        # Three jabs, one for each cinder: 12, 16 and 20.
        "sparks": (30, False, {
            0: {},
            7: {W: (-7, 26, 0), H: (2, -20, 0), R: (-52, 14, 34), E: (-104, 0, 0), RL: (14, 0, 0), LL: (-18, 0, 0), "capa": (4, 0, 0)},
            10: {W: (-9, 30, 0), H: (3, -24, 0), R: (-58, 18, 36), E: (-112, 0, 0), RL: (17, 0, 0), LL: (-20, 0, 0), "capa": (6, 0, 0)},
            12: {W: (9, -22, 0), H: (-6, 18, 0), R: (-98, 0, 2), E: (-4, 0, 0), RL: (-16, 0, 0), LL: (20, 0, 0), "capa": (20, 0, 0), "capa_baja": (16, 0, 0)},
            14: {W: (2, -4, 0), H: (-2, 4, 0), R: (-78, 6, 14), E: (-66, 0, 0), RL: (-12, 0, 0), LL: (16, 0, 0), "capa": (14, 0, 0)},
            16: {W: (10, -24, 0), H: (-6, 20, 0), R: (-104, 10, 0), E: (-4, 0, 0), RL: (-18, 0, 0), LL: (22, 0, 0), "capa": (22, 0, 0), "capa_baja": (16, 0, 0)},
            18: {W: (2, -2, 0), H: (-2, 2, 0), R: (-78, 0, 16), E: (-72, 0, 0), RL: (-14, 0, 0), LL: (18, 0, 0), "capa": (14, 0, 0)},
            20: {W: (16, -32, 0), H: (-10, 26, 0), R: (-100, -10, 0), E: (0, 0, 0), RL: (-26, 0, 0), LL: (28, 0, 0), "capa": (30, 0, 0), "capa_baja": (22, 0, 0)},
            23: {W: (13, -27, 0), H: (-8, 22, 0), R: (-92, -8, 2), E: (-8, 0, 0), RL: (-23, 0, 0), LL: (25, 0, 0), "capa": (18, 0, 0), "capa_baja": (26, 0, 0)},
            30: {}}, {}, None),
        # The whip opens at 10 and has crossed the front at 15.
        "whip": (28, False, {
            0: {},
            6: {W: (-4, 42, 0), H: (0, -34, 0), R: (-84, 62, 10), E: (-62, 0, 0), RL: (18, 0, 0), LL: (-20, 0, 0), "capa": (10, 0, -6)},
            9: {W: (-6, 48, 0), H: (2, -38, 0), R: (-92, 70, 8), E: (-70, 0, 0), RL: (20, 0, 0), LL: (-22, 0, 0), "capa": (12, 0, -8)},
            12: {W: (10, -4, 0), H: (-6, 4, 0), R: (-94, 4, 0), E: (-6, 0, 0), RL: (-8, 0, 0), LL: (12, 0, 0), "capa": (30, 0, 10), "capa_baja": (14, 0, 6)},
            15: {W: (14, -44, 0), H: (-8, 36, 0), R: (-82, -44, 0), E: (-10, 0, 0), RL: (-24, 0, 0), LL: (26, 0, 0), "capa": (26, 0, 16), "capa_baja": (20, 0, 8)},
            19: {W: (13, -48, 0), H: (-8, 40, 0), R: (-72, -52, 0), E: (-22, 0, 0), RL: (-23, 0, 0), LL: (25, 0, 0), "capa": (14, 0, 6), "capa_baja": (10, 0, 2)},
            28: {}}, {}, None),
        # He points at the sky, keeps it there while the rock comes down and buries it with his hand at 34.
        "meteor": (46, False, {
            0: {},
            5: {W: (16, 0, 0), H: (12, 0, 0), R: (24, 0, 14), E: (-34, 0, 0), RL: (-10, 0, 0), LL: (10, 0, 0), "capa": (-4, 0, 0)},
            11: {W: (-12, 8, 0), H: (-26, -6, 0), R: (-176, 0, 8), E: (-8, 0, 0), RL: (12, 0, 0), LL: (-12, 0, 0), "capa": (6, 0, 0), "capa_baja": (10, 0, 0)},
            26: {W: (-15, 10, 0), H: (-30, -8, 0), R: (-182, 0, 10), E: (-4, 0, 0), RL: (15, 0, 0), LL: (-14, 0, 0), "capa": (10, 0, 0), "capa_baja": (18, 0, 0)},
            30: {W: (-20, 16, 0), H: (-28, -12, 0), R: (-198, 0, 12), E: (-22, 0, 0), RL: (19, 0, 0), LL: (-17, 0, 0), "capa": (6, 0, 0)},
            34: {W: (32, -14, 0), H: (-26, 10, 0), R: (-50, -6, 0), E: (-6, 0, 0), RL: (-32, 0, 0), LL: (32, 0, 0), "capa": (46, 0, 0), "capa_baja": (20, 0, 0)},
            39: {W: (28, -11, 0), H: (-24, 9, 0), R: (-46, -5, 0), E: (-12, 0, 0), RL: (-29, 0, 0), LL: (29, 0, 0), "capa": (22, 0, 0), "capa_baja": (26, 0, 0)},
            46: {}}, {R: (3.4, 12, 29), H: (1.4, 12, 29)}, None),
    },
    "stone_mage": {
        "idle": (60, True, {
            0: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0), L: (-2, 0, -6)},
            30: {W: (13, 0, 2), H: (-9, 0, -1), R: (-13, 0, 14), E: (-14, 0, 0), L: (-6, 0, -9)}}, {}, None),
        "walk": (28, True, {
            0: {W: (11, 7, 4), H: (-8, -6, -2), R: (12, 0, 12), E: (-12, 0, 0), L: (-14, 0, -8), RL: (-24, 0, 0), LL: (20, 0, 0)},
            4: {W: (14, 5, 6), H: (-9, -4, -3), R: (8, 0, 13), E: (-16, 0, 0), L: (-10, 0, -8), RL: (-16, 0, 0), LL: (14, 0, 0)},
            7: {W: (12, 0, 4), H: (-8, 0, -2), R: (-4, 0, 12), E: (-14, 0, 0), L: (0, 0, -8)},
            14: {W: (11, -7, -3), H: (-8, 6, 2), R: (-22, 0, 10), E: (-18, 0, 0), L: (14, 0, -8), RL: (20, 0, 0), LL: (-24, 0, 0)},
            18: {W: (14, -5, -4), H: (-9, 4, 3), R: (-18, 0, 10), E: (-20, 0, 0), L: (10, 0, -9), RL: (14, 0, 0), LL: (-16, 0, 0)},
            21: {W: (12, 0, 0), H: (-8, 0, 0), R: (-6, 0, 11), E: (-14, 0, 0), L: (0, 0, -8)}}, {}, None),
        # The fist goes into the ground at 15.
        "spikes": (36, False, {
            0: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0)},
            8: {W: (-14, 20, 0), H: (-4, -16, 0), R: (-160, 10, 20), E: (-52, 0, 0), RL: (16, 0, 0), LL: (-14, 0, 0)},
            11: {W: (-18, 24, 0), H: (-4, -20, 0), R: (-172, 10, 22), E: (-60, 0, 0), RL: (18, 0, 0), LL: (-16, 0, 0)},
            15: {W: (58, -18, 0), H: (-46, 14, 0), R: (-62, -4, 0), E: (-6, 0, 0), L: (18, 0, -24), RL: (-40, 0, 0), LL: (38, 0, 0)},
            18: {W: (55, -16, 0), H: (-46, 13, 0), R: (-60, -4, 0), E: (-10, 0, 0), L: (14, 0, -20), RL: (-39, 0, 0), LL: (37, 0, 0)},
            26: {W: (56, -16, 0), H: (-48, 13, 0), R: (-61, -4, 0), E: (-8, 0, 0), L: (12, 0, -18), RL: (-39, 0, 0), LL: (37, 0, 0)},
            36: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0)}}, {R: (1.6, 15, 26)}, None),
        # Tears a rock off the ground at 7, holds it over his head and throws it at 25.
        "throw": (40, False, {
            0: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0)},
            6: {W: (46, -8, 0), H: (-26, 6, 0), R: (-54, 0, 8), E: (-20, 0, 0), RL: (-28, 0, 0), LL: (26, 0, 0)},
            9: {W: (40, -6, 0), H: (-24, 6, 0), R: (-62, 0, 10), E: (-34, 0, 0), RL: (-26, 0, 0), LL: (24, 0, 0)},
            16: {W: (-10, 14, 0), H: (-10, -12, 0), R: (-158, 0, 16), E: (-22, 0, 0), RL: (10, 0, 0), LL: (-10, 0, 0)},
            21: {W: (-20, 26, 0), H: (-2, -22, 0), R: (-178, 4, 20), E: (-46, 0, 0), RL: (18, 0, 0), LL: (-18, 0, 0)},
            25: {W: (28, -26, 0), H: (-20, 20, 0), R: (-96, -4, 0), E: (-4, 0, 0), L: (22, 0, -20), RL: (-30, 0, 0), LL: (30, 0, 0)},
            29: {W: (34, -34, 0), H: (-24, 28, 0), R: (-50, -14, 0), E: (-14, 0, 0), L: (18, 0, -16), RL: (-30, 0, 0), LL: (30, 0, 0)},
            40: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0)}}, {R: (1.4, 10, 22)}, None),
        # A short jump that ends with the whole weight on the fist at 17.
        "slam": (40, False, {
            0: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0)},
            6: {W: (34, 0, 0), H: (-16, 0, 0), R: (30, 0, 22), E: (-30, 0, 0), L: (26, 0, -20), RL: (-20, 0, 0), LL: (16, 0, 0)},
            12: {W: (-24, 6, 0), H: (-8, 0, 0), R: (-186, 0, 12), E: (-40, 0, 0), L: (-60, 0, -30), RL: (24, 0, 0), LL: (6, 0, 0)},
            17: {W: (62, -8, 0), H: (-50, 6, 0), R: (-66, 0, 0), E: (-4, 0, 0), L: (30, 0, -34), RL: (-42, 0, 0), LL: (42, 0, 0)},
            20: {W: (58, -7, 0), H: (-48, 6, 0), R: (-63, 0, 0), E: (-10, 0, 0), L: (22, 0, -28), RL: (-40, 0, 0), LL: (40, 0, 0)},
            29: {W: (56, -6, 0), H: (-46, 6, 0), R: (-61, 0, 0), E: (-8, 0, 0), L: (16, 0, -22), RL: (-39, 0, 0), LL: (39, 0, 0)},
            40: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0)}}, {}, {0: 0, 6: 0, 12: 7, 14: 6, 17: 0, 40: 0}),
        # The fist on the chest calls the stones, which come up when he opens his arms at 13.
        "armor": (30, False, {
            0: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0)},
            7: {W: (24, -8, 0), H: (18, 6, 0), R: (-56, -34, 0), E: (-92, 0, 0), RL: (-10, 0, 0), LL: (10, 0, 0)},
            10: {W: (28, -10, 0), H: (22, 8, 0), R: (-58, -38, 0), E: (-98, 0, 0), RL: (-12, 0, 0), LL: (12, 0, 0)},
            13: {W: (-18, 6, 0), H: (-26, 0, 0), R: (-24, 0, 72), E: (-34, 0, 0), L: (-10, 0, -54), RL: (12, 0, 4), LL: (-12, 0, -4)},
            22: {W: (-14, 4, 0), H: (-22, 0, 0), R: (-22, 0, 64), E: (-38, 0, 0), L: (-10, 0, -46), RL: (11, 0, 4), LL: (-11, 0, -4)},
            30: {W: (9, 0, 2), H: (-6, 0, 0), R: (-8, 0, 10), E: (-10, 0, 0)}}, {R: (3, 13, 23), W: (1.2, 13, 23)}, None),
    },
    "thunder_mage": {
        "idle": (40, True, {
            0: {W: (-1, 0, 0), H: (3, 0, 0), R: (4, 0, 6), E: (-16, 0, 0), L: (2, 0, -4), "capa": (2, 0, 0), "cola_der": (2, 0, 1), "cola_izq": (6, 0, -1), "halo": (0, 0, 0)},
            20: {W: (2, 0, 0), H: (-1, 0, 0), R: (-2, 0, 9), E: (-24, 0, 0), L: (-3, 0, -6), "capa": (6, 0, 0), "cola_der": (9, 0, 3), "cola_izq": (3, 0, -3), "halo": (0, 0, 30)},
            40: {"halo": (0, 0, 60)}}, {R: (1.4, 0, 40)}, None),
        "walk": (14, True, {
            0: {W: (12, 5, 0), H: (-9, -4, 0), R: (30, 0, 14), E: (-22, 0, 0), L: (-18, 0, -5), RL: (-30, 0, 0), LL: (30, 0, 0), "capa": (22, 0, 0), "cola_der": (16, 0, 4), "cola_izq": (24, 0, -4), "halo": (0, 0, 0)},
            7: {W: (12, -5, 0), H: (-9, 4, 0), R: (16, 0, 18), E: (-34, 0, 0), L: (22, 0, -5), RL: (30, 0, 0), LL: (-30, 0, 0), "capa": (26, 0, 0), "cola_der": (26, 0, 2), "cola_izq": (14, 0, -2), "halo": (0, 0, 30)},
            14: {"halo": (0, 0, 60)}}, {}, None),
        # Aims with the arm drawn back, as an archer; the discharge leaves at 18.
        "bolt": (32, False, {
            0: {R: (0, 0, 6), "halo": (0, 0, 0)},
            6: {W: (-3, 44, 0), H: (0, -36, 0), R: (-92, 34, 0), E: (-96, 0, 0), RL: (18, 0, 0), LL: (-20, 0, 0), "capa": (6, 0, -4), "halo": (0, 0, 20)},
            16: {W: (-6, 52, 0), H: (2, -42, 0), R: (-94, 44, 0), E: (-108, 0, 0), RL: (22, 0, 0), LL: (-24, 0, 0), "capa": (8, 0, -6), "halo": (0, 0, 150)},
            18: {W: (10, -28, 0), H: (-6, 24, 0), R: (-94, -2, 0), E: (0, 0, 0), RL: (-24, 0, 0), LL: (26, 0, 0), "capa": (34, 0, 8), "cola_der": (20, 0, 0), "cola_izq": (20, 0, 0), "halo": (0, 0, 200)},
            20: {W: (-6, -20, 0), H: (-2, 18, 0), R: (-126, 0, 6), E: (-20, 0, 0), RL: (-18, 0, 0), LL: (22, 0, 0), "capa": (20, 0, 4), "cola_der": (30, 0, 4), "cola_izq": (30, 0, -4), "halo": (0, 0, 225)},
            25: {W: (4, -18, 0), H: (-2, 15, 0), R: (-88, 0, 4), E: (-14, 0, 0), RL: (-17, 0, 0), LL: (20, 0, 0), "capa": (10, 0, 0), "halo": (0, 0, 265)},
            32: {R: (0, 0, 6), "halo": (0, 0, 300)}}, {R: (3, 7, 17), E: (3, 7, 17)}, None),
        # One pull of the raised hand for every bolt he calls: 10, 20 and 30.
        "storm": (50, False, {
            0: {R: (0, 0, 6), "halo": (0, 0, 0)},
            7: {W: (-12, 8, 0), H: (-28, -6, 0), R: (-184, 0, 10), E: (-6, 0, 0), RL: (12, 0, 0), LL: (-12, 0, 0), "capa": (4, 0, 0), "halo": (0, 0, 50)},
            10: {W: (4, -4, 0), H: (-20, 2, 0), R: (-138, 0, 12), E: (-46, 0, 0), RL: (8, 0, 0), LL: (-8, 0, 0), "capa": (24, 0, 0), "cola_der": (14, 0, 3), "cola_izq": (14, 0, -3), "halo": (0, 0, 90)},
            16: {W: (-13, 9, 0), H: (-29, -7, 0), R: (-186, 0, 12), E: (-6, 0, 0), RL: (13, 0, 0), LL: (-13, 0, 0), "capa": (6, 0, 0), "halo": (0, 0, 170)},
            20: {W: (5, -6, 0), H: (-20, 4, 0), R: (-136, 0, 14), E: (-50, 0, 0), RL: (8, 0, 0), LL: (-8, 0, 0), "capa": (26, 0, 0), "cola_der": (16, 0, 3), "cola_izq": (16, 0, -3), "halo": (0, 0, 240)},
            26: {W: (-15, 11, 0), H: (-30, -8, 0), R: (-190, 0, 12), E: (-4, 0, 0), RL: (15, 0, 0), LL: (-15, 0, 0), "capa": (6, 0, 0), "halo": (0, 0, 340)},
            30: {W: (24, -16, 0), H: (-22, 12, 0), R: (-58, -8, 0), E: (-6, 0, 0), RL: (-26, 0, 0), LL: (26, 0, 0), "capa": (42, 0, 0), "cola_der": (20, 0, 4), "cola_izq": (20, 0, -4), "halo": (0, 0, 410)},
            38: {W: (18, -12, 0), H: (-18, 9, 0), R: (-50, -6, 0), E: (-14, 0, 0), RL: (-22, 0, 0), LL: (22, 0, 0), "capa": (16, 0, 0), "halo": (0, 0, 460)},
            50: {R: (0, 0, 6), "halo": (0, 0, 480)}}, {R: (3, 3, 29), H: (1.2, 5, 29)}, None),
        # He folds until 5, is somewhere else on the next tick and skids to a stop.
        "blink": (16, False, {
            0: {R: (0, 0, 6), "halo": (0, 0, 0)},
            4: {W: (38, 0, 0), H: (-10, 0, 0), R: (46, 0, 30), E: (-40, 0, 0), L: (40, 0, -24), RL: (-26, 0, 0), LL: (24, 0, 0), "capa": (10, 0, 0), "halo": (0, 0, 60)},
            6: {W: (-16, 12, 0), H: (4, -10, 0), R: (30, 0, 58), E: (-20, 0, 0), L: (24, 0, -40), RL: (-34, 0, 0), LL: (26, 0, 0), "capa": (50, 0, 0), "cola_der": (26, 0, 8), "cola_izq": (26, 0, -8), "halo": (0, 0, 120)},
            10: {W: (-6, 8, 0), H: (0, -6, 0), R: (12, 0, 34), E: (-24, 0, 0), L: (10, 0, -20), RL: (-22, 0, 0), LL: (18, 0, 0), "capa": (22, 0, 0), "cola_der": (20, 0, 4), "cola_izq": (20, 0, -4), "halo": (0, 0, 160)},
            16: {R: (0, 0, 6), "halo": (0, 0, 180)}}, {}, None),
    },
    # His staff is keyed by how much it leans in the world, x > 0 with the pearl to the front: see upright().
    "tide_mage": {
        "idle": (60, True, {
            0: {W: (2, 0, 0), H: (4, 0, 0), **HOLD, L: (0, 0, -3), "medusa": (0, 0, 0)},
            15: {W: (3.5, 3, 1), H: (3, -5, 2), R: (-29, 0, 6), E: (-54, 0, 0), L: (-2, 0, -4), S: (5, 0, 0), "medusa": (2, 0, 1.5)},
            30: {W: (4, 0, 0), H: (1, 0, 0), R: (-30, 0, 7), E: (-55, 0, 0), L: (-3, 0, -5), S: (6, 0, 0), "medusa": (3, 0, 0)},
            45: {W: (3.5, -3, -1), H: (3, 5, -2), R: (-29, 0, 6), E: (-54, 0, 0), L: (-2, 0, -4), S: (5, 0, 0), "medusa": (1, 0, -1.5)}}, {}, None),
        # Heavy with water: he drags the feet and leans on the staff every two steps.
        "walk": (24, True, {
            0: {W: (8, 5, 2), H: (-4, -4, -1), R: (-22, 0, 7), E: (-66, 0, 0), L: (-12, 0, -4), RL: (-20, 0, 0), LL: (20, 0, 0), S: (3, 0, 0), "medusa": (2, 0, -2)},
            6: {W: (10, 0, 0), H: (-5, 0, 0), R: (-34, 0, 7), E: (-62, 0, 0), L: (0, 0, -4), S: (12, 0, 0), "medusa": (-3, 0, 0)},
            12: {W: (8, -5, -2), H: (-4, 4, 1), R: (-42, 0, 6), E: (-44, 0, 0), L: (12, 0, -4), RL: (20, 0, 0), LL: (-20, 0, 0), S: (14, 0, 0), "medusa": (2, 0, 2)},
            18: {W: (10, 0, 0), H: (-5, 0, 0), R: (-32, 0, 6), E: (-52, 0, 0), L: (0, 0, -4), S: (7, 0, 0), "medusa": (-3, 0, 0)}}, {}, None),
        # Abyssal Burst: he levels the staff and it kicks once for every jet, at 12, 14 and 16.
        "burst": (30, False, {
            0: HOLD,
            6: {W: (-7, 26, 0), H: (3, -22, 0), R: (-20, 0, 18), E: (-74, 0, 0), S: (40, 0, 0), RL: (14, 0, 0), LL: (-16, 0, 0), "medusa": (4, 0, 0)},
            9: {W: (-9, 30, 0), H: (4, -25, 0), R: (-12, 0, 18), E: (-84, 0, 0), S: (62, 0, 0), RL: (17, 0, 0), LL: (-19, 0, 0), "medusa": (5, 0, 0)},
            12: {W: (13, -18, 0), H: (-9, 15, 0), R: (-52, 0, 4), E: (-22, 0, 0), S: (80, 0, 0), RL: (-22, 0, 0), LL: (24, 0, 0), "medusa": (-10, 0, 0)},
            13: {W: (7, -11, 0), H: (-6, 9, 0), R: (-40, 0, 8), E: (-46, 0, 0), S: (73, 0, 0), RL: (-20, 0, 0), LL: (22, 0, 0), "medusa": (-4, 0, 0)},
            14: {W: (13, -18, 0), H: (-9, 15, 0), R: (-52, 0, 4), E: (-22, 0, 0), S: (80, 0, 0), RL: (-22, 0, 0), LL: (24, 0, 0), "medusa": (-8, 0, 0)},
            15: {W: (6, -10, 0), H: (-5, 8, 0), R: (-38, 0, 8), E: (-50, 0, 0), S: (71, 0, 0), RL: (-20, 0, 0), LL: (22, 0, 0), "medusa": (-2, 0, 0)},
            16: {W: (15, -20, 0), H: (-10, 17, 0), R: (-55, 0, 3), E: (-18, 0, 0), S: (82, 0, 0), RL: (-24, 0, 0), LL: (26, 0, 0), "medusa": (-8, 0, 0)},
            20: {W: (4, -10, 0), H: (-4, 8, 0), R: (-40, 0, 8), E: (-46, 0, 0), S: (60, 0, 0), RL: (-20, 0, 0), LL: (22, 0, 0), "medusa": (6, 0, 0)},
            30: HOLD}, {}, None),
        # Bubble Prison: the pearl stirs the water in front of him, and he pushes it away at 20.
        "bubble": (38, False, {
            0: HOLD,
            4: {W: (4, 8, 0), H: (0, -6, 0), R: (-48, 0, 12), E: (-52, 0, 0), S: (26, 0, -20)},
            8: {W: (-3, 2, 0), H: (-3, -2, 0), R: (-56, 0, 14), E: (-56, 0, 0), S: (2, 0, -30)},
            12: {W: (2, -4, 0), H: (-2, 3, 0), R: (-54, 0, 10), E: (-50, 0, 0), S: (28, 0, 10), "medusa": (4, 0, 0)},
            16: {W: (-10, 16, 0), H: (4, -13, 0), R: (-58, 0, 16), E: (-78, 0, 0), S: (-6, 0, -8), RL: (12, 0, 0), LL: (-14, 0, 0), "medusa": (6, 0, 0)},
            20: {W: (15, -16, 0), H: (-10, 13, 0), R: (-72, 0, 4), E: (-10, 0, 0), S: (46, 0, 0), RL: (-22, 0, 0), LL: (24, 0, 0), "medusa": (-10, 0, 0)},
            27: {W: (12, -13, 0), H: (-9, 10, 0), R: (-68, 0, 5), E: (-16, 0, 0), S: (38, 0, 0), RL: (-20, 0, 0), LL: (22, 0, 0), "medusa": (4, 0, 0)},
            38: HOLD}, {}, None),
        # Leviathan's Maw: the staff goes up with all of him behind it and comes down at 20.
        "bite": (42, False, {
            0: HOLD,
            5: {W: (15, 0, 0), H: (4, 0, 0), R: (-20, 0, 14), E: (-66, 0, 0), S: (14, 0, 0), RL: (-12, 0, 0), LL: (12, 0, 0)},
            12: {W: (-15, 14, 0), H: (-6, -11, 0), R: (-142, 0, 20), E: (-26, 0, 0), S: (-24, 0, -20), RL: (16, 0, 0), LL: (-16, 0, 0), "medusa": (6, 0, 0)},
            17: {W: (-20, 20, 0), H: (-2, -16, 0), R: (-158, 0, 22), E: (-30, 0, 0), S: (-40, 0, -22), RL: (20, 0, 0), LL: (-20, 0, 0), "medusa": (9, 0, 0)},
            20: {W: (28, -20, 0), H: (-21, 16, 0), R: (-68, 0, 3), E: (-6, 0, 0), S: (84, 0, 0), RL: (-31, 0, 0), LL: (32, 0, 0), "medusa": (-14, 0, 0)},
            28: {W: (24, -16, 0), H: (-18, 13, 0), R: (-62, 0, 4), E: (-12, 0, 0), S: (74, 0, 0), RL: (-28, 0, 0), LL: (29, 0, 0), "medusa": (5, 0, 0)},
            42: HOLD}, {R: (2.4, 12, 18)}, None),
        # He calls one at 12, another at 17 and another at 22, and brings all of them down with the staff from 34 on.
        "tentacles": (48, False, {
            0: HOLD,
            6: {W: (14, 0, 0), H: (6, 0, 0), R: (-24, 0, 14), E: (-60, 0, 0), S: (16, 0, 0), RL: (-10, 0, 0), LL: (10, 0, 0)},
            12: {W: (0, 12, 0), H: (-6, -9, 0), R: (-92, 0, 18), E: (-32, 0, 0), S: (-6, 0, -6)},
            15: {W: (5, 4, 0), H: (-4, -3, 0), R: (-60, 0, 14), E: (-56, 0, 0), S: (14, 0, 0), RL: (-4, 0, 0), LL: (4, 0, 0)},
            17: {W: (-3, -8, 0), H: (-8, 6, 0), R: (-104, 0, 16), E: (-30, 0, 0), S: (-8, 0, -6)},
            20: {W: (3, -2, 0), H: (-6, 2, 0), R: (-72, 0, 14), E: (-54, 0, 0), S: (12, 0, 0)},
            22: {W: (-9, 6, 0), H: (-14, -4, 0), R: (-126, 0, 18), E: (-26, 0, 0), S: (-12, 0, -6), RL: (10, 0, 0), LL: (-10, 0, 0)},
            30: {W: (-16, 16, 0), H: (-10, -12, 0), R: (-156, 0, 20), E: (-28, 0, 0), S: (-38, 0, -20), RL: (18, 0, 0), LL: (-16, 0, 0)},
            34: {W: (27, -16, 0), H: (-20, 12, 0), R: (-66, 0, 4), E: (-8, 0, 0), S: (92, 0, 0), RL: (-30, 0, 0), LL: (30, 0, 0), "medusa": (-10, 0, 0)},
            40: {W: (24, -13, 0), H: (-18, 10, 0), R: (-60, 0, 5), E: (-14, 0, 0), S: (84, 0, 0), RL: (-27, 0, 0), LL: (27, 0, 0), "medusa": (4, 0, 0)},
            48: HOLD}, {R: (3, 23, 30)}, None),
        # The staff scoops the water from behind him: the wave leaves at 16.
        "wave": (40, False, {
            0: HOLD,
            3: {W: (8, 18, 0), H: (-4, -14, 0), R: (-26, 0, 18), E: (-76, 0, 0), S: (-22, 0, 0), RL: (8, 0, 0), LL: (-9, 0, 0)},
            7: {W: (14, 40, 0), H: (-7, -31, 0), R: (8, 0, 30), E: (-52, 0, 0), S: (-52, 0, 0), RL: (16, 0, 0), LL: (-20, 0, 0)},
            12: {W: (17, 48, 0), H: (-8, -37, 0), R: (24, 0, 34), E: (-26, 0, 0), S: (-74, 0, 0), RL: (19, 0, 0), LL: (-23, 0, 0), "medusa": (5, 0, 4)},
            16: {W: (6, -14, 0), H: (-4, 10, 0), R: (-70, 0, 10), E: (-10, 0, 0), S: (58, 0, 0), RL: (-18, 0, 0), LL: (22, 0, 0), "medusa": (-8, 0, -6)},
            20: {W: (-13, -34, 0), H: (-4, 27, 0), R: (-102, 0, 24), E: (-14, 0, 0), S: (20, 0, -18), RL: (-22, 0, 0), LL: (24, 0, 0), "medusa": (6, 0, 0)},
            27: {W: (-15, -37, 0), H: (-4, 30, 0), R: (-108, 0, 26), E: (-18, 0, 0), S: (8, 0, -20), RL: (-22, 0, 0), LL: (24, 0, 0)},
            40: HOLD}, {}, None),
        # Between 9 and 29 he is a puddle. He comes back with a geyser.
        "sink": (46, False, {
            0: HOLD,
            4: {W: (12, 0, 0), H: (14, 0, 0), R: (-34, 0, 14), E: (-56, 0, 0), S: (4, 0, 0)},
            9: {H: (-20, 0, 0), R: (-150, 0, 18), E: (-20, 0, 0)},
            29: {H: (-26, 0, 0), R: (-150, 0, 18), E: (-20, 0, 0)},
            33: {W: (-10, 0, 0), H: (-24, 0, 0), R: (-150, 0, 20), E: (-20, 0, 0), S: (-14, 0, -6), RL: (10, 0, 0), LL: (-6, 0, 0), "medusa": (-10, 0, 0)},
            38: {W: (18, -10, 0), H: (-14, 8, 0), R: (-58, 0, 12), E: (-34, 0, 0), S: (30, 0, 0), RL: (-20, 0, 0), LL: (20, 0, 0), "medusa": (10, 0, 0)},
            46: HOLD}, {}, {0: 0, 29: 0, 33: 9, 38: 0, 46: 0}),
    },
}


def upright(clips):
    """The staff hangs from the forearm: takes away what the arm turns it, so that it leans as its keys say and keeps off the jellyfish."""
    for *_, keys, _, _ in clips.values():
        for tick, pose in keys.items():
            turned = [sum(pose.get(name, (0, 0, 0))[axis] for name in (W, R, E)) for axis in range(3)]
            lean = pose.get(S, (0, 0, 0))
            keys[tick] = {**pose, S: (lean[0] - turned[0], 0, lean[2] - 4 - turned[2])}


upright(CLIPS["tide_mage"])

# How a whole body is stretched, (x, y, z) at each tick. Blender keeps it on the root.
SQUASH = {("tide_mage", "sink"): {0: (1, 1, 1), 3: (1.1, .88, 1.1), 5: (.86, 1.1, .86), 9: (1.5, .03, 1.5), 10: (.01, .01, .01), 28: (.01, .01, .01), 29: (1.3, .03, 1.3), 31: (.7, 1.3, .7), 34: (1.1, .92, 1.1), 37: (1, 1, 1)}}


def mirrored(point):
    return Vector((-point[0], point[1], point[2]))


def angles(turn):
    """The game's degrees to the rotation it ends up doing."""
    return Euler((math.radians(-turn[0]), math.radians(-turn[1]), math.radians(turn[2])), "XYZ")


class Rig:
    def __init__(self, name):
        geo = json.loads((ASSETS / f"geo/{name}.geo.json").read_text(encoding="utf-8"))["minecraft:geometry"][0]
        self.name = name
        self.bones = {bone["name"]: bone for bone in geo["bones"] if not self.book(bone["name"])}
        self.armature = armature = bpy.data.objects.new(name, bpy.data.armatures.new(name))
        bpy.context.scene.collection.objects.link(armature)
        bpy.context.view_layer.objects.active = armature
        bpy.ops.object.mode_set(mode="EDIT")
        self.bone(B, None, (0, 10, .5))
        self.bone(W, B, HIPS)
        for bone in self.bones.values():
            if bone["name"] != B:
                parent = W if bone["name"] in ("torso", R, L) else bone.get("parent")
                self.bone(bone["name"], parent, bone["pivot"])
        bpy.ops.object.mode_set(mode="POSE")
        for bone in armature.pose.bones:
            bone.rotation_mode = "XYZ"
        bpy.ops.object.mode_set(mode="OBJECT")
        self.boxes = [(bone["name"], cube) for bone in self.bones.values() for cube in bone.get("cubes", ())]
        for i, (bone, cube) in enumerate(self.boxes):
            self.draw(i, bone, cube)

    @staticmethod
    def book(name):
        return name == "grimoire2" or name.startswith(("cover-", "page"))

    def bone(self, name, parent, pivot):
        edit = self.armature.data.edit_bones.new(name)
        edit.head = AXES @ mirrored(pivot) / 16
        # Pointing up with this roll, its own axes are those of the model.
        edit.tail = edit.head + Vector((0, 0, .15))
        edit.align_roll(AXES @ Vector((0, 0, 1)))
        if parent:
            edit.parent = self.armature.data.edit_bones[parent]

    def corners(self, bone, cube):
        """Those of a box with the rest of its bones applied, in pixels."""
        grow = cube.get("inflate", 0)
        low = Vector([-(cube["origin"][0] + cube["size"][0]) - grow, cube["origin"][1] - grow, cube["origin"][2] - grow])
        size = Vector(cube["size"]) + Vector((grow, grow, grow)) * 2
        points = [low + Vector((size[0] * (i & 1), size[1] * (i >> 1 & 1), size[2] * (i >> 2 & 1))) for i in range(8)]
        if cube.get("rotation"):
            pivot = mirrored(cube["pivot"])
            points = [pivot + angles(cube["rotation"]).to_matrix() @ (p - pivot) for p in points]
        return points

    def draw(self, i, bone, cube):
        mesh = bpy.data.meshes.new(f"{self.name}.{bone}.{i}")
        mesh.from_pydata([AXES @ p / 16 for p in self.corners(bone, cube)], [],
                         [(0, 2, 3, 1), (4, 5, 7, 6), (0, 1, 5, 4), (2, 6, 7, 3), (0, 4, 6, 2), (1, 3, 7, 5)])
        box = bpy.data.objects.new(mesh.name, mesh)
        material = bpy.data.materials.new(mesh.name)
        shade = .25 + (sum(map(ord, bone)) % 9) * .06
        material.diffuse_color = {"ash_mage": (shade, shade * .45, .1, 1), "stone_mage": (shade, shade * .9, shade * .7, 1), "thunder_mage": (shade, .08, .14, 1), "tide_mage": (.08, shade * .8, shade, 1)}[self.name]
        mesh.materials.append(material)
        bpy.context.scene.collection.objects.link(box)
        box.vertex_groups.new(name=bone).add(range(8), 1, "REPLACE")
        box.modifiers.new("rig", "ARMATURE").object = self.armature
        box.parent = self.armature

    def rest(self, name):
        return self.bones[name].get("rotation", (0, 0, 0)) if name in self.bones else (0, 0, 0)

    def key(self, name, turn, tick):
        """What a bone is turned at rest is part of its pose, as in the game."""
        bone = self.armature.pose.bones[name]
        bone.rotation_euler = angles([a + b for a, b in zip(self.rest(name), turn)])
        bone.keyframe_insert("rotation_euler", frame=tick)

    def animate(self, clip, scene):
        ticks, loops, keys, tremor, air = CLIPS[self.name][clip]
        armature = self.armature
        armature.animation_data_create()
        armature.animation_data.action = action = bpy.data.actions.new(f"{self.name}.{clip}")
        action.use_fake_user = True
        if loops:
            first, last = keys[0], keys.get(ticks, {})
            keys = {**keys, ticks: {**first, **last}}
        used = {name for pose in keys.values() for name in pose} | {W, H, R, E, L, RL, LL}
        armature.pose.bones[B].scale = (1, 1, 1)
        for name in armature.pose.bones.keys():
            armature.pose.bones[name].location = (0, 0, 0)
            armature.pose.bones[name].rotation_euler = angles(self.rest(name))
            armature.pose.bones[name].keyframe_insert("rotation_euler", frame=0)
        for tick, pose in keys.items():
            for name in used:
                self.key(name, pose.get(name, (0, 0, 0)), tick)
            # The robe makes room for the legs, and hangs while the body leans.
            legs = pose.get(RL, (0, 0, 0))[0], pose.get(LL, (0, 0, 0))[0]
            self.key("skirt-front", (min(0, *legs) * .92, 0, 0), tick)
            self.key("skirt-back", (max(0, *legs) * .92, 0, 0), tick)
        self.drift(ticks, keys, loops)
        root = armature.pose.bones[B]
        for tick, up in (air or {}).items():
            root.location = (0, up / 16, 0)
            root.keyframe_insert("location", frame=tick)
        for curve in curves(action, armature):
            name = curve.data_path.split('"')[1]
            for point in curve.keyframe_points:
                point.interpolation = "LINEAR" if name == "halo" else "BEZIER"
                point.handle_left_type = point.handle_right_type = "AUTO_CLAMPED"
            if loops:
                curve.modifiers.new("CYCLES")
            if name in tremor and curve.data_path.endswith("rotation_euler") and not loops:
                strength, start, end = tremor[name]
                noise = curve.modifiers.new("NOISE")
                noise.strength, noise.scale = math.radians(strength) * 2, 1.7
                noise.phase = curve.array_index * 13.7 + len(name)
                noise.use_restricted_range = True
                noise.frame_start, noise.frame_end, noise.blend_in, noise.blend_out = start, end, 2, 2
        self.settle(ticks, air, scene)
        return ticks, loops

    def drift(self, ticks, keys, loops):
        """The strands of the jellyfish hang on their own: they sway, trail behind and never go into his back."""
        strands = [name for name in self.bones if name.startswith("hebra_")]
        times = sorted(keys)
        def lean(tick):
            after = next((t for t in times if t >= tick), times[-1])
            before = max((t for t in times if t <= tick), default=0)
            at = lambda t: sum(keys[t].get(name, (0, 0, 0))[0] for name in (W, H, "medusa"))
            return at(before) + (at(after) - at(before)) * ((tick - before) / (after - before) if after > before else 0)
        turns = max(1, round(ticks / 30))
        for name in strands:
            index = int(name.split("_")[1])
            low = name.endswith("_baja")
            for tick in range(0, ticks + 1, 3):
                still = 1 if loops else min(1, tick / 6, (ticks - tick) / 6)
                phase = math.tau * turns * tick / ticks - index * 1.3 - low * 1.1
                pull = lean(max(0, tick - 2 - 2 * low)) - lean(tick)
                back = 5 + 4 * math.sin(phase) + still * (max(0, -lean(tick)) * .8 - pull * .7) if index < 6 else -lean(tick) + 4 * math.sin(phase)
                self.key(name, (max(-2 if index < 6 else -40, min(70, back * (.6 if low else 1))), 0, 3.5 * math.cos(phase)), tick)

    def lowest(self):
        """Height of whatever is closest to the floor: the feet, or the fist when it comes down."""
        low = 1e9
        for name, points in self.heavy:
            space = self.armature.pose.bones[name].matrix @ self.armature.data.bones[name].matrix_local.inverted()
            low = min(low, *((space @ (AXES @ p / 16)).z * 16 for p in points))
        return low

    def settle(self, ticks, air, scene):
        self.heavy = [(name, self.corners(name, cube)) for name, cube in self.boxes if name in FEET + ("puno", "brazal", E)]
        root = self.armature.pose.bones[B]
        heights = []
        for tick in range(ticks + 1):
            scene.frame_set(tick)
            up, gap = root.location.y * 16, self.lowest()
            heights.append(up - gap if gap < 0 or up <= .01 else up)
        for tick, up in enumerate(heights):
            root.location = (0, up / 16, 0)
            root.keyframe_insert("location", frame=tick)

    def squash(self, sizes):
        """After the rest has been sampled, since only the root has it."""
        root = self.armature.pose.bones[B]
        for tick, size in sizes.items():
            root.scale = size
            root.keyframe_insert("scale", frame=tick)
        return {f"{tick / FPS:.2f}".rstrip("0").ljust(3, "0"): {"vector": list(size)} for tick, size in sizes.items()}

    def sample(self, ticks, scene):
        """Every bone as the game wants it: how far its pivot went and its angles, both compared to its own parent."""
        pose, rest = self.armature.pose.bones, self.armature.data.bones
        change = AXES.to_4x4()
        tracks = {name: ([], []) for name in self.bones}
        for tick in range(ticks + 1):
            scene.frame_set(tick)
            spaces = {name: change.inverted() @ pose[name].matrix @ rest[name].matrix_local.inverted() @ change for name in self.bones}
            for name, (moves, turns) in tracks.items():
                parent = self.bones[name].get("parent")
                local = (spaces[parent].inverted() if parent else Matrix()) @ spaces[name]
                pivot = mirrored(self.bones[name].get("pivot", (0, 0, 0)))
                move = (local @ (pivot / 16)) * 16 - pivot
                before = Euler([math.radians(v) for v in turns[-1][1]], "XYZ") if turns else angles(self.rest(name))
                euler = local.to_3x3().to_euler("XYZ", before)
                own = pose[name].rotation_euler
                # Nothing but its own keys moved it: take them, so that a full turn stays a full turn.
                if (euler.to_matrix() - own.to_matrix()).to_4x4().median_scale < 1e-4 and all(abs(math.sin((a - b) / 2)) < 1e-3 for a, b in zip(euler, own)):
                    euler = own.copy()
                turn = [math.degrees(v) for v in euler]
                back = self.rest(name)
                turns.append(([-turn[0] - back[0], -turn[1] - back[1], turn[2] - back[2]], turn))
                moves.append([-move[0], move[1], move[2]])
        return {name: (moves, [turn for turn, _ in turns]) for name, (moves, turns) in tracks.items()}


def curves(action, armature):
    if hasattr(action, "fcurves"):
        return list(action.fcurves)
    return [curve for layer in action.layers for strip in layer.strips
            for bag in strip.channelbags if bag.slot == armature.animation_data.action_slot for curve in bag.fcurves]


def thin(track, slack):
    """Leaves out the ticks that the line between their neighbours already gives."""
    kept, start = [0], 0
    while start < len(track) - 1:
        end = start + 1
        while end + 1 < len(track):
            far = end + 1
            if any(abs(track[start][a] + (track[far][a] - track[start][a]) * (t - start) / (far - start) - track[t][a]) > slack
                   for t in range(start + 1, far) for a in range(3)):
                break
            end = far
        kept.append(end)
        start = end
    return kept


def channel(track, slack):
    if all(abs(v) < slack for value in track for v in value):
        return None
    number = lambda v: round(v, 3) + 0
    return {f"{t / FPS:.2f}".rstrip("0").ljust(3, "0"): {"vector": [number(v) for v in track[t]]} for t in thin(track, slack)}


def main():
    options = argparse.ArgumentParser()
    options.add_argument("names", nargs="*")
    options.add_argument("--blend")
    options = options.parse_args(sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:])
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps = FPS
    scene.frame_start, scene.frame_end = 0, 60
    book = json.loads((ASSETS / "animations/mago_corrupto.animation.json").read_text(encoding="utf-8"))
    for i, name in enumerate(options.names or CLIPS):
        rig = Rig(name)
        made = {"format_version": "1.8.0", "animations": {clip: book["animations"][clip] for clip in ("abrir_grimorio", "grimorio_abierto", "cerrar_grimorio")}}
        for clip in CLIPS[name]:
            ticks, loops = rig.animate(clip, scene)
            bones = {}
            for bone, (moves, turns) in rig.sample(ticks, scene).items():
                parts = {"rotation": channel(turns, .06), "position": channel(moves, .012)}
                if bone == B and (name, clip) in SQUASH:
                    parts["scale"] = rig.squash(SQUASH[name, clip])
                if any(parts.values()):
                    bones[bone] = {key: value for key, value in parts.items() if value}
            made["animations"][clip] = {"loop": True if loops else "hold_on_last_frame", "animation_length": ticks / FPS, "bones": bones}
        (ASSETS / f"animations/{name}.animation.json").write_text(json.dumps(made, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
        rig.armature.location.x = i * 3
        rig.armature.animation_data.action = bpy.data.actions[f"{name}.idle"]
        print(name, ", ".join(CLIPS[name]))
    if options.blend:
        bpy.ops.wm.save_as_mainfile(filepath=str(pathlib.Path(options.blend).resolve()))


if __name__ == "__main__":
    main()
