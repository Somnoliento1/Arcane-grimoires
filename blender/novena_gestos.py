"""Gestures of the ninth techniques, animated in Blender and exported for Player Animation Library.

    python blender/novena_gestos.py [--blend file.blend] [--preview folder] [names...]

Same rig, keys and export as crimson.py. Every gesture is timed with the pieces of novena.py: the ticks where something
lands are those of `Secret.java`, and the hands get there one or two ticks before what they command.
"""
import crimson
from crimson import R, L, H, W, B, RL, LL

STAND = {R: (0, 0, 7), L: (0, 0, -7)}
WIDE = {RL: (12, 0, 9), LL: (-12, 0, -9)}
LUNGE = {RL: (34, 0, 5), LL: (-36, 0, -5)}


def raised(arm):
    """Above the head an arm opens the other way round, so here z always means how far it is from the head."""
    x, y, z = arm
    return (x, y, -z) if x < -125 else arm


def pose(right=(0, 0, 7), left=(0, 0, -7), waist=(0, 0, 0), body=(0, 0, 0), head=(0, 0, 0), legs=WIDE):
    return {R: raised(right), L: raised(left), W: waist, B: body, H: head, **legs}


def both(x, y, z, **rest):
    return pose((x, y, z), (x, -y, -z), **rest)


def cuts():
    """Cutting Gale: seven cuts, one arm and then the other, and the last with both."""
    keys = {}
    for i, tick in enumerate((98, 104, 110, 116, 122, 128)):
        side = 1 if i % 2 == 0 else -1
        wound = pose((-70, 52, 0), (-20, 0, -30), (4, -30 * side, 0), (4, 0, 0), (0, 24 * side, 0), LUNGE)
        done = pose((-84, -44, 26), (-10, 0, -42), (6, 34 * side, 0), (6, 0, 0), (0, -26 * side, 0), LUNGE)
        if side < 0:
            for key in (wound, done):
                key[R], key[L] = [(x, -y, -z) for x, y, z in (key[L], key[R])]
        keys[tick - 3], keys[tick] = wound, done
    return keys


crimson.CLIPS = {
    # Gathers the ashes, throws the bird out, follows it with the arm and brings it down.
    "ninth_ash_flame": (104, {
        0: STAND, 5: both(-30, 34, 0, waist=(34, 0, 0), body=(10, 0, 0), head=(12, 0, 0), legs=LUNGE),
        13: both(-52, 40, 4, waist=(38, 0, 0), body=(12, 0, 0), head=(-6, 0, 0), legs=LUNGE),
        17: both(18, 0, 58, waist=(-8, 0, 0), head=(-8, 0, 0)),
        21: both(-104, -10, 6, waist=(14, 0, 0), body=(8, 0, 0), head=(-10, 0, 0), legs=LUNGE),
        28: both(-92, 10, 22, waist=(6, 0, 0), body=(4, 0, 0), head=(-4, 0, 0)),
        38: pose((-92, -6, 6), (-20, 0, -28), (2, 14, 0), (2, 0, 0), (0, -12, 0)),
        56: pose((-96, 4, 8), (-16, 0, -24), (2, 10, 0), (2, 0, 0), (0, -8, 0)),
        66: pose((-168, 0, 14), (-10, 0, -34), (-10, 6, 0), (-4, 0, 0), (-34, -4, 0)),
        78: pose((-194, 0, 12), (-150, 0, -22), (-16, 0, 0), (-6, 0, 0), (-36, 0, 0)),
        86: both(-34, 10, 10, waist=(36, 0, 0), body=(16, 0, 0), head=(-26, 0, 0), legs=LUNGE),
        92: both(-28, 6, 16, waist=(30, 0, 0), body=(12, 0, 0), head=(-26, 0, 0), legs=LUNGE),
        104: STAND}, {R: (2.5, 5, 16), L: (2.5, 5, 16)}, None),
    # Stirs the wind up, holds the silence with the arms crossed and lets the seven cuts go.
    "ninth_cutting_gale": (152, {
        0: STAND, 6: both(-20, 40, 0, waist=(20, -20, 0), head=(6, 14, 0)),
        16: both(-60, 0, 70, waist=(-4, 34, 0), head=(-12, -20, 0)), 28: both(-120, 0, 52, waist=(-10, -30, 0), head=(-24, 18, 0)),
        42: both(-160, 0, 40, waist=(-12, 26, 0), head=(-30, -14, 0)), 58: both(-172, 0, 44, waist=(-14, -18, 0), head=(-34, 10, 0)),
        76: both(-176, 0, 36, waist=(-14, 8, 0), head=(-36, 0, 0)),
        86: both(-58, -46, 0, waist=(16, 0, 0), body=(6, 0, 0), head=(18, 0, 0)),
        93: both(-54, -50, 0, waist=(20, 0, 0), body=(8, 0, 0), head=(22, 0, 0)),
        **cuts(),
        131: both(-100, -58, 0, waist=(22, 0, 0), body=(8, 0, 0), head=(12, 0, 0), legs=LUNGE),
        134: both(-78, 24, 84, waist=(-12, 0, 0), body=(-4, 0, 0), head=(-10, 0, 0), legs=LUNGE),
        141: both(-60, 18, 76, waist=(-8, 0, 0), body=(-2, 0, 0), head=(-6, 0, 0)), 152: STAND}, {R: (1.6, 60, 84), L: (1.6, 60, 84)}, None),
    # Does with its own hands what the hands of the titan do.
    "ninth_primordial_stone": (92, {
        0: STAND, 5: both(-22, 0, 14, waist=(40, 0, 0), body=(12, 0, 0), head=(-20, 0, 0), legs=LUNGE),
        10: both(-30, 0, 18, waist=(36, 0, 0), body=(12, 0, 0), head=(-22, 0, 0), legs=LUNGE),
        24: both(-72, 0, 42, waist=(-6, 0, 0), head=(-10, 0, 0)), 30: both(-70, 26, 74, waist=(-14, 0, 0), body=(-4, 0, 0), head=(-6, 0, 0)),
        35: both(-88, -26, 0, waist=(10, 0, 0), body=(4, 0, 0), head=(-4, 0, 0)), 44: both(-90, -25, 0, waist=(8, 0, 0), body=(4, 0, 0), head=(-2, 0, 0)),
        55: both(-172, -14, 0, waist=(-18, 0, 0), body=(-6, 0, 0), head=(-26, 0, 0)), 58: both(-182, -8, 4, waist=(-20, 0, 0), body=(-7, 0, 0), head=(-24, 0, 0)),
        63: both(-40, 0, 6, waist=(44, 0, 0), body=(18, 0, 0), head=(-34, 0, 0), legs=LUNGE), 74: both(-38, 0, 8, waist=(42, 0, 0), body=(17, 0, 0), head=(-34, 0, 0), legs=LUNGE),
        92: STAND}, {R: (3, 8, 24), L: (3, 8, 24)}, None),
    # Eight orders, one for each arm of the kraken, and then it closes the fists.
    "ninth_abyssal_tides": (118, {
        0: STAND, 8: both(-28, 10, 26, waist=(20, 0, 0), head=(8, 0, 0)), 22: both(-138, 0, 34, waist=(-10, 0, 0), head=(-14, 0, 0)),
        **{34 + 6 * i - 4: (pose((-164, 0, 16), (-64, 12, -20), (-6, -12, 0), head=(-6, 8, 0)) if i % 2 == 0 else pose((-64, -12, 20), (-164, 0, -16), (-6, 12, 0), head=(-6, -8, 0))) for i in range(8)},
        **{34 + 6 * i - 1: (pose((-54, -10, 4), (-110, 10, -20), (14, 16, 0), head=(-8, -10, 0)) if i % 2 == 0 else pose((-110, -10, 20), (-54, 10, -4), (14, -16, 0), head=(-8, 10, 0))) for i in range(8)},
        88: both(-80, 20, 62, waist=(-8, 0, 0), head=(-6, 0, 0)), 97: both(-86, -34, 0, waist=(14, 0, 0), body=(6, 0, 0), head=(8, 0, 0), legs=LUNGE),
        108: both(-82, -34, 0, waist=(14, 0, 0), body=(6, 0, 0), head=(8, 0, 0), legs=LUNGE), 118: STAND}, {R: (3, 97, 108), L: (3, 97, 108)}, None),
    # Holds the lance over the head, takes it back and throws it on tick 33.
    "ninth_crimson_lightning": (52, {
        0: STAND, 7: pose((-172, 0, 8), (-30, 0, -20), (-6, 0, 0), head=(-20, 0, 0)), 20: pose((-184, 0, 6), (-70, 10, -8), (-8, -10, 0), (-3, 0, 0), (-10, 8, 0)),
        30: pose((-224, 10, 16), (-88, 6, -4), (-18, -34, 0), (-10, 0, 0), (0, 32, 0), LUNGE),
        33: pose((-104, -8, 4), (-20, 0, -30), (16, 26, 0), (12, 0, 0), (-12, -22, 0), LUNGE),
        36: pose((-44, -26, 0), (24, 0, -36), (26, 36, 0), (18, 0, 0), (-22, -30, 0), LUNGE),
        42: pose((-40, -20, 2), (18, 0, -26), (18, 24, 0), (12, 0, 0), (-16, -20, 0), LUNGE), 52: STAND}, {R: (3, 6, 30), L: (1.5, 14, 30)}, None),
    # A flower between the palms: it opens, it shuts, it swallows five times and it bursts.
    "ninth_thornwood": (146, {
        0: STAND, 8: both(-56, -30, 0, waist=(18, 0, 0), head=(20, 0, 0)), 20: both(-78, -28, 0, waist=(4, 0, 0), head=(6, 0, 0)),
        32: both(-70, 14, 46, waist=(-8, 0, 0), head=(-8, 0, 0)), 46: both(-66, 18, 62, waist=(-12, 0, 0), head=(-8, 0, 0)),
        56: both(-92, -28, 0, waist=(12, 0, 0), body=(5, 0, 0), head=(6, 0, 0)),
        **{58 + 12 * i + 6: both(-84, -26, 6, waist=(6, 0, 0), body=(4, 0, 0), head=(2, 0, 0)) for i in range(5)},
        **{58 + 12 * i + 12: both(-94, -30, -2, waist=(16, 0, 0), body=(6, 0, 0), head=(12, 0, 0)) for i in range(5)},
        122: both(-70, -40, -4, waist=(26, 0, 0), body=(8, 0, 0), head=(22, 0, 0)),
        126: both(-76, 26, 96, waist=(-16, 0, 0), body=(-5, 0, 0), head=(-22, 0, 0)), 134: both(-60, 20, 84, waist=(-10, 0, 0), body=(-3, 0, 0), head=(-14, 0, 0)), 146: STAND},
        {R: (1.5, 100, 124), L: (1.5, 100, 124)}, None),
    # Conducts the spires up, joins the palms when the vault closes and breaks it with the fist.
    "ninth_eternal_winter": (108, {
        0: STAND, 5: both(-18, 0, 30, waist=(16, 0, 0), head=(6, 0, 0)), 24: both(-134, 0, 48, waist=(-10, 0, 0), head=(-18, 0, 0)),
        33: both(-168, 0, 26, waist=(-12, 0, 0), head=(-28, 0, 0)), 40: both(-84, -32, 0, waist=(4, 0, 0), head=(18, 0, 0)),
        78: both(-84, -32, 0, waist=(6, 0, 0), head=(20, 0, 0)), 87: pose((-150, 0, 24), (-60, 30, 0), (-10, -20, 0), head=(-8, 16, 0)),
        92: pose((-50, -16, 6), (10, 0, -40), (24, 22, 0), (10, 0, 0), (-18, -16, 0), LUNGE), 98: pose((-46, -12, 8), (6, 0, -34), (20, 18, 0), (8, 0, 0), (-16, -14, 0), LUNGE),
        108: STAND}, {R: (2.4, 80, 90)}, None),
    # Calls the sword with one arm, brings it down with both and leans on it three times.
    "ninth_phantom_steel": (106, {
        0: STAND, 8: pose((-178, 0, 8), (0, 0, -14), (-8, -6, 0), head=(-34, 4, 0)), 26: pose((-184, 0, 6), (-8, 0, -18), (-10, -8, 0), head=(-38, 6, 0)),
        31: both(-196, -8, 2, waist=(-18, 0, 0), body=(-6, 0, 0), head=(-34, 0, 0)), 37: both(-52, -24, 0, waist=(32, 0, 0), body=(14, 0, 0), head=(-26, 0, 0), legs=LUNGE),
        48: both(-62, -26, 0, waist=(16, 0, 0), body=(6, 0, 0), head=(-10, 0, 0)),
        **{t - 5: both(-84, -26, 0, waist=(-2, 0, 0), head=(-6, 0, 0)) for t in (62, 76, 90)}, **{t: both(-52, -26, 0, waist=(24, 0, 0), body=(9, 0, 0), head=(-14, 0, 0), legs=LUNGE) for t in (62, 76, 90)},
        106: STAND}, {R: (2, 10, 30)}, None),
    # The arms are the jaws: one from above, the other from below.
    "ninth_shadow_eclipse": (100, {
        0: STAND, 8: both(-16, 0, 20, waist=(30, 0, 0), body=(8, 0, 0), head=(-14, 0, 0)), 22: pose((-150, 0, 6), (-36, 0, -4), (-8, 0, 0), head=(-8, 0, 0)),
        31: pose((-166, 0, 8), (-22, 0, -6), (-14, 0, 0), (-4, 0, 0), (-6, 0, 0)), 35: pose((-94, -16, 0), (-80, 16, 0), (12, 0, 0), (6, 0, 0), (-6, 0, 0), LUNGE),
        51: pose((-160, 0, 8), (-26, 0, -6), (-10, 0, 0), (-3, 0, 0), (-6, 0, 0)), 55: pose((-94, -16, 0), (-80, 16, 0), (12, 0, 0), (6, 0, 0), (-6, 0, 0), LUNGE),
        66: pose((-120, -10, 6), (-60, 14, -4), (2, 14, 0), head=(0, -10, 0)), 74: pose((-186, 0, 12), (-4, 0, -10), (-20, 0, 0), (-7, 0, 0), (-8, 0, 0)),
        79: pose((-92, -18, 0), (-84, 18, 0), (22, 0, 0), (12, 0, 0), (-14, 0, 0), LUNGE), 88: both(-60, -24, 0, waist=(28, 0, 0), body=(10, 0, 0), head=(-10, 0, 0), legs=LUNGE),
        100: STAND}, {R: (2.5, 24, 30), L: (2.5, 24, 30)}, None),
    # The right arm is the hand of the clock and goes round with it: a third of a turn before each blow it hesitates.
    "ninth_eternal_clock": (134, {
        0: STAND, 14: pose((-180, 0, 0), (-60, 30, -6), (-4, 0, 0), head=(-10, 0, 0)),
        **{20 + 8 * i - 2: pose((-180 + 0 * i, 0, 14 * i - 4), (-60, 30, -6), (-2, 3 * i - 16, 0), head=(-8, 10 - 2 * i, 0)) for i in range(11)},
        **{20 + 8 * i + 1: pose((-180, 0, 14 * i + 14), (-66, 34, -4), (0, 3 * i - 13, 0), head=(-6, 8 - 2 * i, 0)) for i in range(11)},
        110: both(-190, 0, 12, waist=(-18, 0, 0), body=(-6, 0, 0), head=(-26, 0, 0)), 115: both(-62, -20, 0, waist=(30, 0, 0), body=(12, 0, 0), head=(-24, 0, 0), legs=LUNGE),
        122: both(-58, -14, 8, waist=(24, 0, 0), body=(9, 0, 0), head=(-20, 0, 0), legs=LUNGE), 134: STAND}, {}, None),
    # Reaches for the moon, pulls it down with its whole weight and breaks it open.
    "ninth_sovereign_gravity": (98, {
        0: STAND, 9: both(-176, 0, 26, waist=(-14, 0, 0), body=(-4, 0, 0), head=(-42, 0, 0)), 24: both(-170, -6, 14, waist=(-10, 0, 0), head=(-38, 0, 0)),
        44: both(-160, -10, 12, waist=(2, 0, 0), body=(2, 0, 0), head=(-36, 0, 0), legs=LUNGE), 60: both(-182, -4, 10, waist=(-16, 0, 0), body=(-6, 0, 0), head=(-36, 0, 0), legs=LUNGE),
        69: both(-36, 4, 10, waist=(42, 0, 0), body=(18, 0, 0), head=(-34, 0, 0), legs=LUNGE), 74: both(-44, -30, 0, waist=(38, 0, 0), body=(15, 0, 0), head=(-28, 0, 0), legs=LUNGE),
        78: both(-60, 20, 92, waist=(-12, 0, 0), body=(-4, 0, 0), head=(-12, 0, 0)), 86: both(-50, 14, 78, waist=(-8, 0, 0), body=(-2, 0, 0), head=(-8, 0, 0)), 98: STAND},
        {R: (3.5, 14, 62), L: (3.5, 14, 62), W: (1, 30, 62)}, None),
}
# The keys can be written in any order.
crimson.CLIPS = {name: (ticks, dict(sorted(keys.items())), *rest) for name, (ticks, keys, *rest) in crimson.CLIPS.items()}

if __name__ == "__main__":
    crimson.main()
