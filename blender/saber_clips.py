"""The poses of Saber's fight. saber.py puts them on her rig, moves what is in between and exports it.

Pixels and degrees, a tick per frame. Everything is seen from her: x to her left, then to the front, then up.
    raiz      x, front, up, turn, lean, tilt of the whole body. What it goes to the front, the game moves her
    cadera    the hips: how far from standing straight, and turn (+ to her left), lean (+ to the front), tilt (+ to her left)
    pecho     the chest over the hips: turn, lean, tilt
    mirada    the head over the ground: turn, lean, tilt
    espada    x, front, up of the hilt, and where the blade points: turn, elevation, roll (90 lays the edge flat)
    clavada   the sword stays where it is instead of going with the chest
    manoR/L   None on the hilt, or x, front, up
    pieR/L    on the ground, not from her: x, front, height, where it points and how much the heel is up
    rodillaR/L  where the knee points: x, front, up. None for where the foot does
    placas    the ten pieces of Avalon: x, front, up, turn, lean, tilt and size of each one
A pose only writes what changes from the one before, and the first starts from the guard.
"""
from math import cos, pi, radians, sin

GUARD = {
    "raiz": (0, 0, 0), "cadera": (0, 0, -1.3, -24, 4, 0), "pecho": (-8, 5, 0), "mirada": (0, 2, 0),
    "espada": (-1.5, 5.5, 12.5, 8, 38, 0), "clavada": False, "manoR": None, "manoL": None,
    "codoR": (16, -9, 8), "codoL": (16, -9, 8),
    "pieR": (-2.6, -3.6, 0, -38, 0), "pieL": (1.8, 3.2, 0, -4, 0), "rodillaR": None, "rodillaL": None,
    "cejas": (6, 0), "parpados": 0, "pupilas": (0, 0), "placas": None,
}
# Standing without the sword in sight, with the arms down.
REST = {
    "cadera": (0, 0, -.15, 0, 0, 0), "pecho": (0, 0, 0), "mirada": (0, 3, 0), "espada": (-6.4, .3, 11, -4, -62, 0),
    "manoL": (6.4, .3, 11), "pieR": (-1.7, -.3, 0, -12, 0), "pieL": (1.7, .3, 0, 10, 0), "cejas": (0, 0),
}


def guard(ahead=0):
    """The guard, after having gone this many pixels to the front."""
    return {**GUARD, "raiz": (0, ahead, 0), "pieR": (-2.6, ahead - 3.6, 0, -38, 0), "pieL": (1.8, ahead + 3.2, 0, -4, 0)}


def kneel(ahead=0):
    """On her right knee, with the left foot in front."""
    return {"raiz": (0, ahead, 0), "cadera": (0, 0, -2.4, -6, 6, 0), "pieR": (-2.2, ahead - 5.4, 0, -4, 84), "rodillaR": (-.1, 1, -.6),
            "pieL": (2.4, ahead + 4, 0, 6, 0)}


def cycle(ticks, pose):
    """@param pose gives the pose at a point of the loop, from 0 to 1"""
    return {t: pose(t / ticks) for t in range(ticks + 1)}


def swing(phase, back, front, up, down, kick, land, still):
    """How far, how high and how tilted a foot goes along a step. It is on the ground until `still`."""
    phase %= 1
    if phase < still:
        t = phase / still
        return front + (back - front) * t, 0, land * max(0, 1 - 4 * t) + kick * .55 * max(0, (t - .6) / .4) ** 2
    t = (phase - still) / (1 - still)
    ease = t * t * (3 - 2 * t)
    return back + (front - back) * ease, sin(pi * t) * up * (1 - .25 * t) + down * t * (1 - t), kick * (1 - t) ** 2 * (.55 + 2.4 * t) + land * t * t


def walk(p):
    step = {}
    for side, x, way, off in (("R", -2.6, -30, 0), ("L", 1.8, -6, .5)):
        f, h, heel = swing(p + off, -4.6, 4, 1.7, 0, 34, -14, .58)
        step["pie" + side] = (x, f - .3, h, way, heel)
    beat = cos(4 * pi * p)
    return {**step, "cadera": (.25 * sin(2 * pi * p), 0, -1.25 - .3 * beat, -20 + 7 * cos(2 * pi * p), 6, 0),
            "pecho": (-9 - 5 * cos(2 * pi * p), 6, 0), "espada": (-1.5, 5.5, 12.6 + .25 * beat, 8, 37 + 1.5 * beat, 0)}


def sidestep(p):
    """To her left: the left foot opens and the right one closes."""
    step = {}
    for side, x, f, way, off in (("L", 3.6, 2.4, -2, .5), ("R", -3.4, -3, -34, 0)):
        moved, h, heel = swing(p + off, -1.9, 1.9, 1.2, 0, 16, 0, .56)
        step["pie" + side] = (x + moved, f, h, way, heel)
    beat = cos(4 * pi * p)
    return {**step, "cadera": (.5 * sin(2 * pi * p + .6), 0, -1.6 - .25 * beat, -22, 5, 2.5 * sin(2 * pi * p)), "pecho": (-8, 6, -2 * sin(2 * pi * p)),
            "espada": (-1.5, 5.5, 12.3 + .2 * beat, 8, 38 + 1.2 * beat, 0)}


def run(p):
    """Leaning into it, the sword low and behind on her right."""
    step = {}
    for side, x, off in (("R", -1.6, 0), ("L", 1.6, .5)):
        f, h, heel = swing(p + off, -5.8, 4.6, 4.4, 2, 74, -12, .3)
        step["pie" + side] = (x, f - .6, h, -4 if side == "R" else 4, heel)
    beat, sway = cos(4 * pi * (p - .15)), cos(2 * pi * p)
    return {**step, "cadera": (0, 0, -.6 - .7 * beat, 13 * sway - 6, 20, 0), "pecho": (-19 * sway - 6, 10, 0), "mirada": (0, 6, 0),
            "espada": (-6.6, -3.2 + 1.2 * sway, 10.9 + .3 * beat, -158, -8 + 3 * sway, 18), "manoL": (5.6, 1 + 4.6 * sway, 12.6 + 1.4 * abs(sway)),
            "codoL": (12, -14, 10), "cejas": (9, -.1)}


# Avalon. The plates go in pairs, one on each side: the throat, two of the upper row, the point and one of the lower row.
OPEN = [(13.5, 18.6), (40, 18.6), (66.5, 18.2), (13.5, 9.4), (40, 9.8)]
CLOSED = [2, 1, 0, -2, -1]


def around(i, turned=1, out=0, up=0, lean=0, size=1):
    """A plate in its place of the arch. `out` pixels further, and turned this part of the way."""
    angle, height = OPEN[i // 2]
    angle *= (1 - 2 * (i % 2)) * turned
    return ((15.5 + out) * sin(radians(angle)), (15.5 + out) * cos(radians(angle)), height + up, angle, (-7 if height > 14 else 7) + lean, 0, size)


def sheath(i, size=.52, up=0, turned=0):
    """The same plate as a piece of the closed scabbard, upright in front of her."""
    side = 1.36 * (1 - 2 * (i % 2)) * size / .52
    return (side * cos(radians(turned)), 13 - side * sin(radians(turned)), 14.6 + 4.46 * CLOSED[i // 2] * size / .52 + up, turned, 0, 0, size)


def unfold():
    """It appears closed, and each pair leaves it a little later than the one before."""
    poses = {t: {"placas": [sheath(i, size, up) for i in range(10)]} for t, size, up in ((0, 0, -3), (6, 0, -3), (9, .3, -1), (12, .57, .6), (15, .52, 0), (18, .5, 0))}
    for t in range(19, 37):
        plates = []
        for i in range(10):
            go = max(0, min(1, (t - 18 - (i // 2) * 1.1) / 9.5))
            go = 1 - (1 - go) ** 3 * (1 - go * 1.9)     # past its place, and back
            a, b = sheath(i), around(i, out=5 * sin(pi * min(1, go)))
            plates.append(tuple(x + (y - x) * go for x, y in zip(a, b)))
        poses[t] = {"placas": plates}
    return poses


def float_(p):
    return {"placas": [around(i, 1 + .03 * sin(2 * pi * (p + i * .1)), .7 * sin(2 * pi * (p + (i // 2) * .21)), .55 * sin(2 * pi * (p + (i // 2) * .37 + (i % 2) * .5)),
                              3 * cos(2 * pi * (p + (i // 2) * .37 + (i % 2) * .5))) for i in range(10)]}


def shatter():
    poses = {}
    for t in range(0, 23):
        plates = []
        for i in range(10):
            side, k = 1 - 2 * (i % 2), i // 2
            x, f, h, turned, lean, _, _ = around(i)
            far, spin = 1 - (1 - t / 22) ** 2.2, t / 22
            speed = 34 + 9 * ((i * 7) % 5)
            plates.append((x + sin(radians(turned)) * speed * far, f + cos(radians(turned)) * speed * far, h + (14 + 5 * ((i * 3) % 4)) * spin * 1.6 - 34 * spin ** 2,
                           turned + side * (150 + 60 * k) * spin, lean + (260 - 70 * k) * spin, side * (90 + 50 * ((i * 3) % 4)) * spin, 1 - max(0, (t - 9) / 13) ** 1.4))
        poses[t] = {"placas": plates}
    return poses


CLIPS = {
    # ---- standing and moving
    "guardia": {"ticks": 60, "loop": True, "poses": {
        0: {},
        30: {"cadera": (0, .2, -1.65, -24, 5, 0), "pecho": (-9, 6.5, 0), "espada": (-1.5, 5.5, 12.1, 8, 36, 0)},
        60: GUARD}},
    "reposo": {"ticks": 80, "loop": True, "poses": {
        0: REST,
        40: {"cadera": (.3, 0, -.3, 2, 0, 0), "pecho": (-2, 1.5, 0), "mirada": (3, 1, 0), "espada": (-6.5, .4, 10.8, -4, -62, 0), "manoL": (6.5, .4, 10.8)},
        80: REST}},
    "avanza": {"ticks": 20, "loop": True, "marks": {"zancada": 15}, "aire": .5, "poses": cycle(20, walk)},
    "costado": {"ticks": 20, "loop": True, "marks": {"zancada": 7}, "poses": cycle(20, sidestep)},
    "corre": {"ticks": 12, "loop": True, "marks": {"zancada": 35}, "aire": 2.4, "poses": cycle(12, run)},

    # ---- attacks
    "combo": {"ticks": 48, "marks": {"corte 1": 11, "corte 2": 21, "corte 3": 35, "encadena": 41}, "poses": {
        0: {},
        4: {"raiz": (0, 0, 0), "cadera": (-.4, -1.4, -1.9, -48, 0, 0), "pecho": (-24, -3, 0), "espada": (-5.4, 1.5, 19.5, 30, 104, 0)},
        7: {"raiz": (0, 1, 0), "cadera": (-.4, -1.6, -2.1, -52, -1, 0), "pecho": (-30, -5, 0), "espada": (-5.8, -.5, 20.5, 34, 126, 0),
            "pieR": (-2.6, -3.6, 0, -38, 12)},
        9: {"raiz": (0, 5, 0), "cadera": (0, 0, -1.7, -22, 6, 0), "pecho": (-10, 6, 0), "espada": (-3, 5.5, 19.5, 28, 72, 0), "pieR": (-2.5, 4, 2.2, -20, 26)},
        11: {"raiz": (0, 10, 0), "cadera": (0, .8, -1.9, 10, 9, 0), "pecho": (14, 9, 0), "espada": (.6, 8, 14.2, 24, 4, 0), "pieR": (-2.4, 14, .6, -6, -8)},
        13: {"raiz": (0, 12, 0), "cadera": (0, 1, -2.4, 24, 10, 0), "pecho": (26, 12, 0), "espada": (4.6, 5, 9.6, 58, -28, 0),
             "pieR": (-2.4, 15.6, 0, -4, 0), "pieL": (1.8, 3.2, 0, 4, 30), "mirada": (4, 6, 0)},
        16: {"cadera": (0, .6, -2.5, 36, 7, 0), "pecho": (32, 8, 0), "espada": (6, 2.6, 11.4, 112, -8, 64), "pieL": (1.8, 4.2, .2, 6, 38), "mirada": (0, 4, 0)},
        18: {"raiz": (0, 14, 0), "cadera": (0, .4, -2.2, 30, 6, 0), "pecho": (28, 6, 0), "espada": (5.8, 3.6, 12.6, 96, 2, 90), "pieL": (1.9, 12, 2.2, 4, 24)},
        21: {"raiz": (0, 21, 0), "cadera": (0, .8, -1.9, -8, 7, 0), "pecho": (-10, 7, 0), "espada": (0, 8.6, 14.2, 4, 7, 90), "pieL": (1.8, 25, .4, -2, -6)},
        23: {"raiz": (0, 23, 0), "cadera": (0, .6, -1.9, -34, 5, 0), "pecho": (-28, 4, 0), "espada": (-5.6, 5, 16.4, -76, 18, 82),
             "pieL": (1.8, 26.4, 0, -4, 0), "pieR": (-2.4, 15.6, 0, -14, 26), "mirada": (-3, 3, 0)},
        27: {"raiz": (0, 24, 0), "cadera": (0, -.4, -2.6, -22, -3, 0), "pecho": (-14, -7, 0), "espada": (-2.6, 3.6, 23, -14, 108, 0),
             "pieR": (-2.4, 16.4, 0, -20, 34), "mirada": (0, 0, 0)},
        31: {"raiz": (0, 31, 0), "cadera": (0, 0, 1.6, -8, -4, 0), "pecho": (-4, -12, 0), "espada": (0, 3.6, 24.6, 0, 134, 0), "codoR": (16, 2, 20), "codoL": (16, 2, 20),
             "pieL": (1.9, 32, 2.4, 0, 20), "pieR": (-2.3, 25, 3, -14, 40)},
        33: {"raiz": (0, 36, 0), "cadera": (0, .4, .6, -2, 8, 0), "pecho": (0, 4, 0), "espada": (0, 7.4, 22, 0, 62, 0), "pieL": (1.9, 41, 1.6, 0, -4), "pieR": (-2.3, 32, 1.6, -18, 26)},
        35: {"raiz": (0, 39, 0), "cadera": (0, .6, -2.9, 2, 14, 0), "pecho": (2, 20, 0), "espada": (0, 8.8, 9.6, 0, -13, 0), "codoR": (16, -9, 8), "codoL": (16, -9, 8),
             "pieL": (2, 43.6, 0, 2, 0), "pieR": (-2.6, 34.4, 0, -30, 18), "mirada": (0, 8, 0)},
        37: {"cadera": (0, .6, -3.3, 2, 16, 0), "pecho": (2, 23, 0), "espada": (0, 8.6, 9.2, 0, -14, 0)},
        41: {"raiz": (0, 40, 0), "cadera": (0, .4, -2.7, -6, 12, 0), "pecho": (-2, 16, 0), "espada": (-.6, 7.8, 10.2, 2, 4, 0), "mirada": (0, 4, 0)},
        48: guard(40)}},
    "estocada": {"ticks": 38, "marks": {"sale": 15, "llega": 20, "encadena": 31}, "poses": {
        0: {},
        5: {"cadera": (0, -1.2, -2.5, -56, 2, 0), "pecho": (-22, 0, 0), "mirada": (0, 3, 0), "espada": (-6, -1.6, 17.4, 8, 3, 76), "manoL": (-.6, 8.4, 17),
            "codoL": (10, 4, 4), "cejas": (10, -.1)},
        13: {"cadera": (0, -2, -3.1, -64, 4, 0), "pecho": (-26, 1, 0), "espada": (-6.2, -3.4, 17.4, 8, 1, 90), "manoL": (-1.2, 8.6, 17), "pieR": (-2.6, -4.4, 0, -50, 0)},
        15: {"raiz": (0, 4, 0), "cadera": (0, 0, -2.8, -44, 18, 0), "pecho": (-16, 8, 0), "espada": (-5, 2, 17, 5, 0, 90), "manoL": (1, 7.6, 16.4), "pieR": (-2.4, -2, .4, -30, 40)},
        17: {"raiz": (0, 56, 0), "cadera": (0, 2, -2.4, -14, 30, 0), "pecho": (8, 8, 0), "mirada": (0, 6, 0), "espada": (-1.6, 10, 16, 1, 0, 90), "manoL": (6, -3, 15.4), "codoL": (12, -12, 12),
             "pieR": (-2.2, 58, 1.8, -8, 6), "pieL": (1.8, 48, 1.2, 6, 58)},
        20: {"raiz": (0, 112, 0), "cadera": (0, 1.4, -3.2, -2, 26, 0), "pecho": (14, 8, 0), "espada": (-1.2, 11, 14.8, 0, 0, 90), "manoL": (6.6, -4.4, 14.6),
             "pieR": (-2.2, 117.6, 0, -4, 0), "pieL": (1.8, 105.4, 0, 10, 46)},
        24: {"raiz": (0, 117, 0), "cadera": (0, .8, -3.4, -4, 22, 0), "pecho": (12, 8, 0), "espada": (-1.4, 10.6, 14.4, 0, 1, 90),
             "pieR": (-2.2, 121.6, 0, -4, 0), "pieL": (1.8, 110.4, 0, 8, 40)},
        31: {"raiz": (0, 118, 0), "cadera": (0, .2, -2, -16, 9, 0), "pecho": (-2, 6, 0), "mirada": (0, 3, 0), "espada": (-1.8, 6.6, 12.8, 6, 24, 40), "manoL": (.4, 5.4, 12),
             "pieR": (-2.4, 117.2, .8, -24, 12), "pieL": (1.8, 115.6, .8, 0, 16)},
        38: guard(118)}},
    "martillo": {"ticks": 56, "viento": ((6, 30, .8),), "tiembla": (("pecho", 9, 27, .7), ("pecho", 30, 42, .8)), "marks": {"suelta": 29, "encadena": 48}, "poses": {
        0: {},
        4: {"cadera": (0, -.6, -2.1, -44, 5, 0), "pecho": (-22, 4, 0), "espada": (-6, 3.4, 13.4, -76, 12, 70)},
        9: {"cadera": (0, -1.6, -2.9, -66, 8, 0), "pecho": (-34, 6, 0), "mirada": (0, 4, 0), "espada": (-5.8, -2.4, 12, -156, -4, 90), "pieR": (-2.8, -4.4, 0, -60, 0), "cejas": (10, -.1)},
        18: {"cadera": (0, -2, -3.3, -70, 9, 0), "pecho": (-37, 7, 0), "espada": (-5.4, -3.2, 12.2, -166, -2, 90)},
        26: {"cadera": (0, -2.4, -3.6, -76, 10, 0), "pecho": (-40, 8, 0), "espada": (-5, -4, 12.4, -174, -1, 90)},
        27.6: {"raiz": (0, 3, 0), "cadera": (0, -.6, -2.8, -40, 11, 0), "pecho": (-20, 8, 0), "espada": (-6.6, 2.6, 13, -96, -2, 90), "pieR": (-2.6, 2, 1.8, -30, 20)},
        29: {"raiz": (0, 8, 0), "cadera": (0, 1, -2.6, 8, 13, 0), "pecho": (10, 9, 0), "espada": (-.2, 9.6, 14, 0, 1, 90), "pieR": (-2.4, 13, 0, -6, 0), "pieL": (1.8, 3.2, 0, 6, 20)},
        32: {"raiz": (0, 5, 0), "cadera": (0, -.6, -3, 14, 4, 0), "pecho": (12, 0, 0), "espada": (0, 8.6, 15, 2, 9, 90), "pieR": (-2.4, 9.4, 0, -6, -10), "pieL": (1.8, .4, 0, 8, 0)},
        38: {"raiz": (0, -4, 0), "cadera": (0, -.2, -3.1, 12, 8, 0), "pecho": (10, 5, 0), "espada": (0, 8.8, 14, 1, 3, 90), "pieR": (-2.4, .4, 0, -6, 0), "pieL": (1.8, -8, 0, 8, 0)},
        44: {"cadera": (0, 0, -2.9, 9, 8, 0), "pecho": (7, 6, 0), "espada": (-.2, 8.4, 13.6, 2, 6, 80)},
        48: {"raiz": (0, -5, 0), "cadera": (0, 0, -2.2, -8, 6, 0), "pecho": (-2, 5, 0), "espada": (-1, 6.6, 12.8, 6, 24, 40), "pieR": (-2.4, -2.6, 1.4, -24, 14), "pieL": (1.8, -5, .6, 0, 10)},
        56: guard(-5)}},
    "excalibur": {"ticks": 160, "viento": ((26, 121, 1), (119, 150, .7)), "tiembla": (("pecho", 60, 117, .8), ("pecho", 122, 146, 1.1)), "marks": {"alza": 30, "fija": 98, "suelta": 121, "termina": 146}, "poses": {
        0: {},
        12: {"cadera": (0, 0, -.6, -4, 0, 0), "pecho": (0, 0, 0), "mirada": (0, 12, 0), "espada": (0, 6.6, 14, 0, 88, 90), "parpados": .9, "cejas": (0, 0),
             "pieR": (-2.2, -1.2, 0, -16, 0), "pieL": (2.2, 1.2, 0, 10, 0)},
        22: {"cadera": (0, 0, -.5, -2, 0, 0), "pecho": (0, 1, 0), "mirada": (0, 14, 0), "espada": (0, 6.4, 14.4, 0, 90, 90), "parpados": 1},
        30: {"cadera": (0, -.2, -.3, 0, -2, 0), "pecho": (0, -5, 0), "mirada": (0, 0, 0), "espada": (0, 5, 22, 0, 92, 40), "parpados": .4, "codoR": (16, 2, 20), "codoL": (16, 2, 20)},
        38: {"cadera": (0, -.4, -.1, 0, -4, 0), "pecho": (0, -9, 0), "mirada": (0, -10, 0), "espada": (0, 3.8, 25.4, 0, 94, 0), "parpados": 0, "cejas": (8, 0)},
        70: {"cadera": (0, -.5, -.2, 0, -4, 0), "pecho": (0, -10, 0), "mirada": (0, -6, 0), "espada": (0, 3.6, 25.6, 0, 96, 0)},
        88: {"cadera": (0, -.6, -.2, 0, -5, 0), "pecho": (0, -11, 0), "mirada": (0, -2, 0), "espada": (0, 3.4, 25.7, 0, 98, 0), "pieL": (2.2, 1.2, 0, 10, 0)},
        # A step, and the ground answers when the foot lands: that is when the beam is aimed.
        94: {"cadera": (.3, .2, -.2, 0, -6, 0), "pecho": (0, -12, 0), "espada": (0, 3.4, 25.9, 0, 102, 0), "pieL": (2.2, 3.6, 3.4, 8, -14)},
        98: {"cadera": (0, 1.2, -1.7, 0, -3, 0), "pecho": (0, -10, 0), "mirada": (0, 4, 0), "espada": (0, 4.2, 24.4, 0, 98, 0), "pieL": (2.2, 5, 0, 4, 0), "cejas": (10, -.1)},
        104: {"cadera": (0, .6, -1.2, 0, -5, 0), "pecho": (0, -12, 0), "mirada": (0, 2, 0), "espada": (0, 3.6, 25, 0, 102, 0)},
        115: {"cadera": (0, -.4, -1.7, -6, -8, 0), "pecho": (0, -15, 0), "mirada": (0, 3, 0), "espada": (0, 3.6, 23.6, 0, 130, 0), "pieL": (2.2, 5, 0, 4, 0)},
        118: {"raiz": (0, 5, 0), "cadera": (0, .4, -1.6, -2, 6, 0), "pecho": (0, 4, 0), "espada": (0, 7.4, 22, 0, 60, 0), "pieL": (2.1, 9, 1.4, 2, -6), "pieR": (-2.4, 0, .4, -26, 40)},
        121: {"raiz": (0, 9, 0), "cadera": (0, 1, -3, 2, 13, 0), "pecho": (2, 15, 0), "mirada": (0, 5, 0), "espada": (0, 9.8, 13, 0, 0, 0), "codoR": (16, -9, 8), "codoL": (16, -9, 8),
              "pieL": (2, 13.4, 0, 2, 0), "pieR": (-2.4, 3.6, 0, -30, 34)},
        124: {"raiz": (0, 7, 0), "cadera": (0, .2, -3.2, 2, 9, 0), "pecho": (2, 11, 0), "espada": (0, 9, 13.4, 0, 3, 0), "pieL": (2, 11.4, 0, 2, 0), "pieR": (-2.4, 1.6, 0, -30, 24)},
        144: {"raiz": (0, 3, 0), "cadera": (0, .4, -3.1, 2, 10, 0), "pecho": (2, 12, 0), "espada": (0, 9.2, 13, 0, 1, 0), "pieL": (2, 7.4, 0, 2, 0), "pieR": (-2.4, -2.2, 0, -30, 18)},
        150: {"cadera": (0, 0, -2.6, -6, 12, 0), "pecho": (0, 16, 0), "mirada": (0, 16, 0), "espada": (-.8, 7.4, 10.6, 2, -8, 0), "cejas": (0, 0)},
        160: {**guard(3), "cejas": (6, 0)}}},

    # ---- defence
    "para": {"ticks": 10, "poses": {
        0: {},
        3: {"cadera": (0, -.4, -2.2, 6, 3, 0), "pecho": (10, 2, 0), "mirada": (0, 3, 0), "espada": (3.6, 7, 12.6, -50, 50, 90), "cejas": (10, -.1)},
        10: {"cadera": (0, -.6, -2.4, 8, 3, 0), "pecho": (12, 2, 0), "espada": (3.6, 7, 12.8, -51, 51, 90)}}},
    "desvia": {"ticks": 12, "poses": {
        0: {"cadera": (0, -.6, -2.4, 8, 3, 0), "pecho": (12, 2, 0), "espada": (3.6, 7, 12.8, -51, 51, 90), "cejas": (10, -.1)},
        2: {"raiz": (0, -3, 0), "cadera": (0, -1, -2.8, 12, -4, 0), "pecho": (14, -5, 0), "espada": (3.2, 5, 14, -44, 62, 90), "pieL": (1.8, 1.6, .4, -4, -8), "pieR": (-2.6, -6, 0, -38, 0)},
        5: {"raiz": (0, -4, 0), "pieL": (1.8, -.6, 0, -4, 0), "pieR": (-2.6, -7.6, 0, -38, 0), "cadera": (0, .6, -2.2, -16, 8, 0), "pecho": (-22, 8, 0), "espada": (-4.6, 7, 15.6, -62, 30, 90)},
        12: guard(-4)}},
    "esquiva": {"ticks": 13, "marks": {"salta": 2, "cae": 8}, "poses": {
        0: {},
        2: {"cadera": (0, .6, -3.2, -30, 12, 0), "pecho": (-10, 12, 0), "espada": (-2.5, 5.5, 11.5, -10, 30, 0)},
        5: {"raiz": (0, -18, 0), "cadera": (0, -1, 1.2, -36, -12, 0), "pecho": (-14, -6, 0), "mirada": (0, 4, 0), "espada": (-3.4, 3, 13.6, -30, 10, 40),
            "pieR": (-2.8, -20, 2.4, -46, 20), "pieL": (2, -10, 3.4, -4, -20)},
        8: {"raiz": (0, -32, 0), "cadera": (0, -.4, -3.2, -34, 6, 0), "pecho": (-12, 8, 0), "espada": (-3.4, 5, 10.6, -22, 14, 30), "pieR": (-2.8, -36.6, 0, -46, 0), "pieL": (2, -28.4, 0, -6, 0)},
        13: guard(-34)}},

    # ---- phases
    "avalon": {"ticks": 36, "viento": ((7, 32, .5),), "marks": {"aparece": 7, "abre": 18}, "poses": {
        0: {},
        7: {"cadera": (0, 0, -.7, -6, 0, 0), "pecho": (4, 0, 0), "mirada": (0, 14, 0), "espada": (-6, 1.8, 11.6, -24, -20, 0), "manoL": (-1, 5, 17), "codoL": (12, 2, 8), "parpados": .9,
            "pieR": (-2.2, -2, 0, -24, 0), "pieL": (2.2, 1.6, 0, 4, 0), "cejas": (0, 0)},
        14: {"cadera": (0, -.4, -.6, -10, -1, 0), "pecho": (-6, -2, 0), "espada": (-6.2, 1, 11.4, -28, -20, 0), "manoL": (0, 5.4, 18), "parpados": 1},
        18: {"cadera": (0, .4, -1.2, 4, 4, 0), "pecho": (-14, 5, 0), "mirada": (0, 2, 0), "espada": (-6.6, .4, 12, -40, -14, 0), "manoL": (3.4, 9.4, 19.4), "parpados": 0, "cejas": (9, 0)},
        28: {"cadera": (0, .5, -1.4, 4, 5, 0), "pecho": (-14, 6, 0), "manoL": (3.4, 9.5, 19)},
        36: GUARD}},
    "quiebra": {"ticks": 50, "tiembla": (("pecho", 14, 34, .5),), "marks": {"cae": 13, "levanta": 38}, "poses": {
        0: {},
        3: {"raiz": (0, 5, 0), "cadera": (0, 1.6, -1.6, -10, 10, 0), "pecho": (0, -20, 0), "mirada": (0, -26, 0), "espada": (-7.4, 2, 17, -64, 24, 0), "manoL": (7.4, 1.6, 17),
            "pieR": (-2.5, 0, .8, -30, 46), "cejas": (-8, .1), "parpados": .4},
        8: {"raiz": (0, 11, 0), "cadera": (0, .8, -1.8, -6, 16, 0), "pecho": (2, 10, 0), "mirada": (0, 18, 0), "espada": (-3, 7.6, 15, -10, -40, 0), "manoL": (4, 5.4, 13), "pieR": (-2.4, 6, 1.2, -10, 30)},
        13: {**kneel(14), "pecho": (4, 18, 0), "mirada": (0, 30, 0), "espada": (-1.4, 7.2, 13.4, 0, -84, 0), "manoL": (1.6, 7.6, 13.4), "parpados": .9},
        24: {"cadera": (0, 0, -2.7, -6, 8, 0), "pecho": (4, 22, 0), "mirada": (0, 34, 0), "espada": (-1.4, 7.2, 13, 0, -84, 0), "manoL": (1.6, 7.6, 13)},
        34: {"cadera": (0, 0, -2.4, -6, 6, 0), "pecho": (4, 15, 0), "mirada": (0, 12, 0), "espada": (-1.4, 7.2, 13.4, 0, -84, 0), "manoL": (1.6, 7.6, 13.4), "parpados": .2, "cejas": (8, 0)},
        42: {"cadera": (0, .4, -1.8, -16, 8, 0), "pecho": (-4, 8, 0), "mirada": (0, 4, 0), "espada": (-2, 6.2, 13, 2, -10, 0), "manoL": None, "pieR": (-2.4, 9.6, .8, -30, 30), "rodillaR": None, "parpados": 0},
        50: guard(14)}},

    # ---- entrance and exits
    "llegada": {"ticks": 80, "viento": ((0, 30, .5),), "marks": {"levanta": 26, "ojos": 40, "guardia": 58}, "poses": {
        0: {**kneel(), "pecho": (2, 16, 0), "mirada": (0, 34, 0), "espada": (0, 6.8, 13.6, 0, -88, 0), "clavada": False, "parpados": 1, "cejas": (0, 0)},
        22: {"cadera": (0, 0, -2.5, -6, 6, 0), "pecho": (2, 14, 0), "mirada": (0, 32, 0)},
        34: {"cadera": (0, .6, -1.2, -4, 6, 0), "pecho": (0, 8, 0), "mirada": (0, 22, 0), "espada": (0, 6.6, 15.4, 0, -88, 0), "pieR": (-2, -2.4, .6, -10, 30), "rodillaR": None, "pieL": (2.2, 2.4, 0, 6, 0)},
        42: {"cadera": (0, 0, -.3, 0, 0, 0), "pecho": (0, 0, 0), "mirada": (0, 6, 0), "espada": (0, 6.4, 16, 0, -88, 0), "pieR": (-2, 0, 0, -12, 0), "pieL": (2, .6, 0, 8, 0), "parpados": .9},
        47: {"mirada": (0, -2, 0), "pecho": (0, -2, 0), "parpados": 0, "cejas": (5, 0)},
        54: {"cadera": (0, 0, -.4, 0, 0, 0), "pecho": (0, -2, 0), "mirada": (0, 0, 0), "espada": (0, 6.4, 16, 0, -88, 0)},
        60: {"cadera": (0, -.4, -1.2, -18, 0, 0), "pecho": (-20, -2, 0), "espada": (-5.4, 4.6, 14.6, -74, -14, 0), "pieR": (-2.4, -2.6, .8, -30, 14)},
        66: {"cadera": (0, .3, -1.9, -26, 7, 0), "pecho": (-8, 8, 0), "espada": (-1.4, 6.6, 13.6, 4, 46, 0), "pieR": (-2.6, -3.6, 0, -38, 0), "pieL": (1.8, 3.2, 0, -4, 0)},
        80: GUARD}},
    "desenvaina": {"ticks": 30, "marks": {"aparece": 8}, "poses": {
        0: REST,
        8: {"cadera": (0, -.6, -1.5, 22, 5, 0), "pecho": (24, 6, 0), "mirada": (0, 4, 0), "espada": (4.6, 4.4, 11.6, 150, -20, 0), "manoL": (6.2, 2, 11.4), "pieR": (-2.2, -.6, 0, -10, 0), "pieL": (1.8, 2, 0, 8, 0), "cejas": (6, 0)},
        13: {"cadera": (0, .4, -1.7, -8, 7, 0), "pecho": (-8, 6, 0), "espada": (-1, 8.6, 15, 10, 6, 90), "manoL": (6, 0, 14)},
        17: {"cadera": (0, .2, -1.8, -30, 5, 0), "pecho": (-26, 3, 0), "espada": (-6.6, 4.4, 16.4, -80, 16, 80), "pieR": (-2.6, -3.6, 0, -38, 0), "pieL": (1.8, 3.2, 0, -4, 0)},
        23: {"pecho": (-12, 4, 0), "espada": (-3.4, 5.6, 14, -20, 46, 20), "manoL": (.6, 5.4, 12.6)},
        30: GUARD}},
    "guarda": {"ticks": 20, "marks": {"desaparece": 9}, "poses": {
        0: {},
        9: {"cadera": (0, 0, -.8, -10, 0, 0), "pecho": (-10, 0, 0), "mirada": (0, 8, 0), "espada": (-6, 3, 12, -30, -24, 0), "manoL": (5, 2.4, 12), "pieR": (-2, -1.4, 0, -20, 0), "pieL": (1.8, 1.4, 0, 4, 0), "cejas": (0, 0)},
        20: REST}},
    "victoria": {"ticks": 60, "poses": {
        0: {},
        10: {"cadera": (-.8, 0, -.5, -8, 0, -3), "pecho": (-4, 2, 3), "mirada": (0, 10, 0), "espada": (-6.4, 1.6, 11.4, -20, -24, 0), "manoL": (5.6, 2, 12), "pieR": (-2, -1, 0, -20, 0), "pieL": (2.4, 1.8, 0, 14, 0), "cejas": (0, .1)},
        20: {"pecho": (-8, 8, 3), "mirada": (-6, 22, 0), "manoL": (.8, 5.4, 22.6), "codoL": (9, 3, 6), "parpados": 1},
        28: {"mirada": (8, 24, 0)}, 35: {"mirada": (-8, 24, 0)}, 42: {"mirada": (0, 24, 0)},
        50: {"pecho": (-4, 3, 2), "mirada": (0, 4, 0), "manoL": (5, 4, 13), "parpados": .2},
        60: {"cadera": (0, 0, -.2, 0, 0, 0), "pecho": (0, 0, 0), "mirada": (0, 3, 0), "manoL": (6.4, .3, 11), "parpados": 0}}},
    "derrota": {"ticks": 88, "marks": {"rodilla": 26, "alza": 44, "disuelve": 58}, "poses": {
        0: {},
        3: {"raiz": (0, -2, 0), "cadera": (0, -.8, -1.2, -16, -8, 0), "pecho": (4, -14, 0), "mirada": (0, -16, 0), "espada": (-5.2, 3, 14.6, -34, 30, 0), "manoL": (6, 2, 15), "parpados": .7, "cejas": (-8, .1)},
        5: {"pieR": (-2.4, -10, 1.4, -26, 14), "pieL": (1.9, 1.6, .6, -2, -14)},
        10: {"raiz": (0, -10, 0), "cadera": (0, -.4, -1.4, -6, 6, 0), "pecho": (4, 10, 0), "mirada": (0, 14, 0), "espada": (-3.6, 6.4, 13.4, -12, -12, 0), "manoL": (3.6, 5, 13), "pieR": (-2.4, -14, 0, -20, 0), "pieL": (2, -6.4, 0, 4, 0)},
        17: {"raiz": (0, -11, 0), "cadera": (0, .4, -1.7, -4, 10, 0), "pecho": (2, 16, 0), "mirada": (0, 22, 0), "espada": (-.6, 7.4, 15, 0, -70, 0), "manoL": (.8, 7, 14.4)},
        26: {**kneel(-11), "pecho": (2, 20, 0), "mirada": (0, 32, 0), "espada": (0, 7.2, 13.6, 0, -86, 0), "manoL": None, "parpados": 1, "cejas": (-4, .1)},
        36: {"cadera": (0, 0, -2.6, -6, 8, 0), "pecho": (2, 23, 0), "mirada": (0, 34, 0), "espada": (0, 7.2, 13.2, 0, -86, 0)},
        50: {"cadera": (0, 0, -2.4, -6, 4, 0), "pecho": (0, 10, 0), "mirada": (0, 0, 0), "espada": (0, 7.2, 13.6, 0, -86, 0), "parpados": .25, "cejas": (-3, .2)},
        58: {"pecho": (0, 6, 0), "mirada": (0, -6, 0), "parpados": .35},
        74: {"pecho": (0, 2, 0), "mirada": (0, -16, 0), "parpados": 1},
        88: {"pecho": (0, 1, 0), "mirada": (0, -18, 0)}}},

    # ---- Avalon, on top of whatever she is doing
    "vaina_abre": {"ticks": 36, "marks": {"abre": 18}, "poses": unfold()},
    "vaina": {"ticks": 60, "loop": True, "poses": cycle(60, float_)},
    "vaina_rompe": {"ticks": 22, "poses": shatter()},
}
