"""How a player stands in the clashes with the corrupted scribe, animated in Blender and exported for Player Animation Library.

    python blender/choques.py [--blend file.blend] [--preview folder] [names...]

Same rig, keys and export as crimson.py and the same swings as tide.py. All of them repeat for as long as the clash lasts: who
pushes trembles, who is in the water drifts, and who is in the stopped instant only tries to move.
"""
import crimson
import tide
from crimson import R, L, H, W, B, RL, LL

GUARD = {R: (-86, -16, 0), L: (-78, 30, 0), W: (16, -12, 0), B: (4, 0, 0), H: (-12, 12, 0), RL: (34, 0, 6), LL: (-30, 0, -6)}
PUSH = {R: (-90, -12, 0), L: (-90, 12, 0), W: (18, 0, 0), B: (6, 0, 0), H: (-16, 0, 0), RL: (40, 0, 8), LL: (-26, 0, -8)}
SUNK = {R: (-68, 10, 46), L: (-68, -10, -46), W: (8, 0, 0), B: (0, 0, 0), H: (-14, 0, 0), RL: (-28, 0, 8), LL: (14, 0, -8)}
CAUGHT = {R: (-150, 0, 16), L: (-58, 26, -12), W: (-14, 10, 0), B: (-4, 0, 0), H: (-26, -8, 0), RL: (26, 0, 9), LL: (-22, 0, -9)}

tide.LOOPS = {"clash_guard", "clash_beams", "clash_bubble", "clash_instant"}
tide.SWINGS = {
    "clash_guard": [(R, 0, 2.6, 4, 0, None, None), (L, 0, 2.6, 4, .4, None, None), (W, 0, 3, 24, 0, None, None), (W, 1, 2, 6, 0, None, None)],
    "clash_beams": [(R, 0, 2.2, 3, 0, None, None), (L, 0, 2.2, 3, .5, None, None), (R, 1, 2, 4, 0, None, None), (L, 1, 2, 4, .5, None, None), (W, 0, 4, 24, 0, None, None)],
    "clash_bubble": [(R, 0, 16, 24, 0, None, None), (L, 0, 16, 24, .5, None, None), (R, 2, 12, 12, 0, None, None), (L, 2, 12, 12, .5, None, None), (RL, 0, 18, 24, .2, None, None), (LL, 0, 18, 24, .7, None, None), (W, 2, 6, 48, 0, None, None)],
    "clash_instant": [(R, 0, 1, 3, 0, None, None), (L, 0, 1, 3, .5, None, None)],
}
crimson.CLIPS = {
    "clash_guard": (24, {0: GUARD, 24: GUARD}, {}, None),
    "clash_beams": (24, {0: PUSH, 24: PUSH}, {}, None),
    "clash_bubble": (48, {0: SUNK, 48: SUNK}, {}, None),
    "clash_instant": (24, {0: CAUGHT, 24: CAUGHT}, {}, None),
}

if __name__ == "__main__":
    crimson.main()
