"""Which body every mob has, and how it falls under Pulso de Peso. One choreography per kind of body."""
import math
import re

from mathutils import Quaternion, Vector

from anim import AGUANTA, CAE, CEDE, FIN, GOLPE, SUBE, SUELO, Take, hold
from rig import Limb

VUELTA = CAE + AGUANTA


# --- Skeletons -----------------------------------------------------------------------------------------------------

def two(names, tag, fold, **more):
    """Right and left limbs. @param names with {} where right or left goes"""
    return [Limb(tag + s, [n.format(w) for n in names], fold, -1 if s == 'R' else 1, **more)
            for s, w in (('R', 'right'), ('L', 'left'))]


def biped(parts, base='', arms='{}_arm', **more):
    def also(name): return [p for p in (name,) if p in parts]
    limbs = []
    for s, w in (('R', 'right'), ('L', 'left')):
        limbs.append(Limb(s, [f'{base}{w}_leg'], 1, -1 if s == 'R' else 1, also=also(f'{w}_pants')))
    for s, w in (('R', 'right'), ('L', 'left')):
        arm = arms.format(w)
        if arm in parts:
            limbs.append(Limb(s, [arm], -1, -1 if s == 'R' else 1, also=also(f'{w}_sleeve'), hand=True))
    return limbs


def quadruped(parts, base='', back=-1):
    limbs = []
    for place, tag, fold in (('front', 'D', 1), ('mid', 'M', 1), ('hind', 'T', back)):
        for s, w in (('R', 'right'), ('L', 'left')):
            name = f'{base}{w}_{place}_leg'
            if name in parts:
                limbs.append(Limb(tag + s, [name], fold, -1 if s == 'R' else 1, place,
                                  also=[p for p in (f'{w}_{place}_baby_leg',) if p in parts]))
    return limbs


# --- Choreographies ------------------------------------------------------------------------------------------------

class Fall(Take):
    """@param side which knee gives in first"""

    def at(self, bone, frame, x=None, y=None, z=None, rot=None, ease=None, way='AUTO'):
        """A control at a place in legs, measured from the feet of the mob. What is left out stays where it rests."""
        if bone not in self.rig.pose:
            return
        rest = self.rig.object.data.bones[bone].head_local / self.L
        goal = [rest[i] if v is None else v for i, v in enumerate((x, y, z))]
        self.key(bone, frame, loc=[g - r for g, r in zip(goal, rest)], rot=rot, ease=ease, way=way)

    def body(self, frame, y=0, z=0, rot=(0, 0, 0), x=0, ease=None, way='AUTO', scale=None):
        self.key('cuerpo', frame, (x, y, z), rot, scale, ease, way)

    def head(self, frame, x=0, y=0, z=0, loc=None): self.key('cabeza', frame, loc, (x, y, z))

    def still(self, *bones, frames=(0,)):
        for bone in bones:
            for frame in frames:
                self.key(bone, frame, (0, 0, 0), (0, 0, 0))

    def limb(self, tag, hand=False):
        return next((l for l in self.rig.limbs if l.tag == tag and l.hand == hand), None)

    def arm(self, tag, frame, swing, out=0, bend=0):
        """The arm hangs free. @param swing forward, in degrees"""
        limb = self.limb(tag, True)
        if not limb:
            return
        self.key(limb.upper, frame, rot=(-swing, 0, -limb.side * out))
        if not limb.single:
            self.key(limb.lower, frame, rot=(-bend, 0, 0))
        self.grip(limb, frame, 0)

    def plant(self, tag, frame, x, y, z=.03, bend=28, grip=1, rot=None):
        """The hand is somewhere and stays there."""
        limb = self.limb(tag, True)
        if not limb:
            return
        self.at(limb.target, frame, x, y, z, rot=rot)
        self.key(limb.upper, frame, rot=(-20, 0, -limb.side * 8))
        self.key(limb.lower, frame, rot=(-bend, 0, 0))
        self.grip(limb, frame, grip)

    def loop(self):
        hold(self, None, [(CAE, VUELTA)])

    def rest(self, frame=FIN):
        hold(self, None, [(0, frame)])


def bipedo(t, both=True):
    """Drops on one knee, holds on with a hand on the other, and ends on all fours."""
    arm = t.limb('R', True)
    reach = (arm.points[0].z - arm.points[2].z) / t.L if arm else .8
    chest = (arm.points[0].z - t.rig.hips.z) / t.L if arm else .8
    wide = abs(arm.points[2].x) / t.L if arm else .4
    # Lean until both hands reach the ground.
    low = .5
    lean = math.degrees(math.acos(max(-.2, min(.96, (reach * .93 - low) / chest))))
    ahead = chest * math.sin(math.radians(lean))

    t.still('cuerpo', 'cabeza', 'pie.R', 'pie.L')
    t.body(2, 0, -.10, (9, 0, 2))
    t.body(GOLPE, -.04, -.46, (22, 3, -7), ease='BACK', way='EASE_OUT')
    t.body(7, -.03, -.43, (24, 3, -7))
    t.body(11, -.06, -.34, (7, -2, -4))
    t.body(CEDE, -.04, -.41, (18, 2, -3), ease='QUAD', way='EASE_IN')
    t.body(SUELO, .12, -.50, (lean + 5, 0, 0), ease='BACK', way='EASE_OUT')
    t.body(CAE, .12, -.49, (lean + 1, 0, 0))
    t.head(1, 4); t.head(3, 34); t.head(6, 20, 0, -8); t.head(11, -26, 0, 4); t.head(CEDE, -8); t.head(SUELO, -14); t.head(20, 18); t.head(CAE, 12)

    t.key('pie.R', 1, (0, 0, .0)); t.key('pie.R', GOLPE, (0, .78, .15), (55, 0, 0)); t.key('pie.R', FIN - SUBE, (0, .78, .15), (55, 0, 0))
    t.key('pie.L', 2, (0, -.05, .06)); t.key('pie.L', GOLPE, (.04, -.42, 0), (0, 0, 0)); t.key('pie.L', CEDE + 1, (.04, -.42, 0), (0, 0, 0))
    t.key('pie.L', SUELO, (.06, .70, .15), (55, 0, 0)); t.key('pie.L', VUELTA, (.06, .70, .15), (55, 0, 0))

    for s, side in (('R', -1), ('L', 1)):
        t.arm(s, 0, 0); t.arm(s, 2, -12, 14, 10)
    t.arm('R', GOLPE + 1, 30, 10, 18); t.arm('R', 8, 14, 8, 30); t.arm('R', 12, 26, 14, 55); t.arm('R', CEDE + 1, 60, 16, 30)
    t.plant('L', 7, .30, -.42, .62, bend=60); t.plant('L', CEDE, .30, -.42, .60, bend=60)
    for s, side in (('R', -1), ('L', 1)):
        t.plant(s, SUELO, side * (wide + .05), -ahead - .02, .04)
        t.plant(s, CAE, side * (wide + .05), -ahead - .02, .04)
    # A cape falls over the back and hangs behind.
    for f, a in ((0, 0), (CEDE, 0), (SUELO, -52), (CAE, -46), (VUELTA + 9, -14)):
        t.key('capa_baja', f, rot=(a, 0, 0))
    # Tries to push the ground away, gets a hand off it, and one elbow gives in.
    t.body(30, .14, -.44, (lean - 9, 0, 3)); t.head(30, -34, 0, 5)
    t.body(36, .14, -.45, (lean - 6, 0, 2)); t.head(37, -26, 0, -4)
    t.body(41, .06, -.55, (lean + 11, 9, -6)); t.head(42, 30, 0, -9)
    t.body(47, .10, -.51, (lean + 5, 4, -3)); t.head(49, 16, 0, -3)
    t.plant('R', 38, -wide - .05, -ahead - .02, .04); t.plant('R', 42, -wide - .28, -ahead - .16, .04); t.plant('R', 50, -wide - .05, -ahead - .02, .04)
    t.loop()

    # Gets a foot under itself and pushes with the hand on the knee.
    up = VUELTA
    t.key('pie.L', up + 5, (.04, -.30, .10), (0, 0, 0)); t.key('pie.L', up + 7, (.04, -.40, 0), (0, 0, 0)); t.key('pie.L', up + 15, (.02, -.36, 0))
    t.key('pie.R', up + 9, (0, .74, .13), (50, 0, 0)); t.key('pie.R', up + 15, (0, .30, .04), (20, 0, 0))
    t.body(up + 5, .10, -.47, (lean - 14, 0, 2)); t.body(up + 9, -.02, -.42, (30, 0, -5)); t.body(up + 15, -.06, -.13, (30, 0, -3))
    t.head(up + 5, -20); t.head(up + 9, 4); t.head(up + 15, -6)
    t.plant('R', up + 4, -wide - .05, -ahead - .02, .04); t.arm('R', up + 9, 24, 10, 26); t.arm('R', up + 15, 16, 8, 14)
    t.plant('L', up + 3, wide + .05, -ahead - .02, .04); t.plant('L', up + 8, .30, -.42, .62, bend=60); t.plant('L', up + 12, .28, -.38, .72, bend=60); t.arm('L', up + 17, 14, 8, 20)
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 0, 1.3, 5, 14, 4); t.tremble('cuerpo', 'rotation_euler', 1, 1.1, 5, 14, 3)
    t.tremble('cuerpo', 'rotation_euler', 0, 1.0, CAE, VUELTA, 13); t.tremble('cuerpo', 'rotation_euler', 1, .9, CAE, VUELTA, 9)
    t.tremble('cabeza', 'rotation_euler', 2, 2.0, CAE, VUELTA, 11)


def resiste(t, armed=True):
    """Someone who can bear it. It never touches the ground: it takes the blow in a lunge, stands up against the weight and shakes it off.
    @param armed True with a sword, 'vara' with something as long as itself, which it leans on, or False"""
    t.still('cuerpo', 'cabeza', 'pie.R', 'pie.L')
    t.key('pie.L', 1, (0, 0, 0)); t.key('pie.L', 3, (.04, -.34, .12)); t.key('pie.L', 5, (.10, -.52, 0)); t.key('pie.L', VUELTA + 10, (.10, -.52, 0))
    t.key('pie.R', 2, (0, 0, 0)); t.key('pie.R', 5, (-.06, .52, .05)); t.key('pie.R', VUELTA + 8, (-.06, .52, .05))
    low, high = (-.44, 25), (-.20, 11)
    for f, y, (z, lean), side in ((2, 0, (-.08, 6), 0), (5, -.04, (-.42, 24), -5), (10, -.06, (-.25, 12), -3), (CEDE, -.06, (-.28, 14), -3), (SUELO, -.05, (-.50, 31), -6), (CAE, -.05, low, -5),
                                  (27, -.06, (-.36, 20), -4), (33, -.08, high, -2), (39, -.07, (-.27, 15), -4), (45, -.08, (-.18, 9), -2), (52, -.08, (-.19, 10), -2)):
        t.body(f, y, z, (lean, 0, side), ease='BACK' if f == 5 else None, way='EASE_OUT' if f == 5 else 'AUTO')
    # The eyes stay on the enemy.
    for f, nod in ((1, 2), (4, 26), (9, -12), (CEDE, -14), (SUELO, 6), (CAE, -16), (33, -17), (39, -10), (45, -18), (52, -17)):
        t.head(f, nod, 0, 4 if f in (4, SUELO, 39) else 0)
    grip = t.rig.pose[t.rig.tool].constraints['agarre'] if armed else None

    def sword(frame, tilt, turn=0, held=1):
        """@param tilt how far the tip points down @param held 0 while it only follows the hand"""
        t.key('herramienta', frame, rot=(tilt, 0, turn))
        grip.influence = held
        grip.keyframe_insert('influence', frame=frame)

    up = VUELTA
    if armed == 'vara':
        # The staff stays upright at its side, and it hangs from it. The other hand pushes on the knee.
        spot = (-.56, -.50, .98)
        sword(0, 0, held=0); sword(1, 0, held=0); sword(5, 3); sword(CEDE, 1); sword(SUELO, 7); sword(CAE, 5); sword(33, 1); sword(39, 4); sword(45, 0); sword(52, 1)
        t.arm('R', 0, 0); t.arm('R', 2, 10, 12, 14)
        for f in (5, up + 7):
            t.plant('R', f, *spot, bend=60)
    elif armed:
        # The sword goes into the ground and both hands hold on to it.
        right, left = (-.10, -.80, 1.52), (.10, -.62, 1.66)
        sword(0, 0, held=0); sword(1, 0, held=0); sword(4, -34); sword(7, 50); sword(up + 6, 50); sword(up + 9, 22, -10); sword(up + 13, 6, -104); sword(up + 17, 12, -70, held=.7); sword(FIN, 0, held=0)
        t.arm('R', 0, 0); t.arm('R', 1, 4, 6, 6); t.arm('R', 4, 62, 4, 62); t.arm('L', 0, 0); t.arm('L', 1, 4, 6, 6); t.arm('L', 4, 50, -10, 50)
        for f in (7, up + 6):
            t.plant('R', f, *right, bend=70); t.plant('L', f, *left, bend=70)
        t.arm('R', up + 9, 48, 6, 40); t.arm('R', up + 13, 24, 72, 8); t.arm('R', up + 17, 10, 34, 12)
        t.arm('L', up + 9, 30, 0, 50); t.arm('L', up + 13, -18, 30, 26); t.arm('L', up + 17, -6, 14, 16)
    if armed is not True:
        # One hand pushes on the knee until it can do without.
        t.key('excalibur', 0, scale=(.001, .001, .001))
        for f, swing, out, bend in () if armed else ((0, 0, 0, 0), (2, -12, 16, 12), (5, -26, 34, 34), (10, 6, 28, 78), (CEDE, 8, 28, 84), (SUELO, -10, 40, 60), (CAE, -4, 34, 74), (33, 10, 26, 92), (39, 2, 30, 84), (45, 12, 25, 96), (52, 10, 26, 92),
                                    (up + 6, 20, 24, 104), (up + 11, -22, 62, 16), (up + 16, -8, 22, 14)):
            t.arm('R', f, swing, out, bend)
        t.arm('L', 0, 0); t.arm('L', 2, 8, 12, 14)
        for f in (6, CEDE, SUELO, CAE):
            t.plant('L', f, .30, -.56, .70, bend=60)
        for f, swing, out, bend in ((31, 12, 24, 88), (39, 6, 28, 82), (45, 14, 24, 96), (52, 10, 26, 90)):
            t.arm('L', f, swing, out, bend)
        t.plant('L', 58, .30, -.56, .70, bend=60)
    t.loop()
    if armed == 'vara':
        sword(up + 7, 0); sword(up + 14, 0, held=0)
        t.arm('R', up + 14, 8, 10, 16)
    if armed is not True:
        t.arm('L', up + 6, 20, 24, 100); t.arm('L', up + 11, -22, 62, 16); t.arm('L', up + 16, -8, 22, 14)
    t.body(up + 2, -.05, -.36, (19, 0, -4)); t.body(up + 6, -.06, -.15, (11, 0, -3)); t.body(up + 11, 0, -.02, (-7, 0, -14 if armed is True else 0), ease='BACK', way='EASE_OUT'); t.body(up + 17, 0, -.03, (2, 0, -4 if armed is True else 0))
    t.head(up + 2, -14); t.head(up + 6, -17); t.head(up + 11, -6, 0, 10 if armed is True else 0); t.head(up + 17, 0, 0, 2)
    t.key('pie.R', up + 14, (-.02, .20, .10)); t.key('pie.R', up + 17, (0, 0, 0)); t.key('pie.L', up + 15, (.05, -.24, .09)); t.key('pie.L', up + 19, (0, 0, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 0, .9, 6, 17, 4); t.tremble('cuerpo', 'rotation_euler', 0, 1.0, CAE, VUELTA, 14); t.tremble('cuerpo', 'rotation_euler', 1, .8, CAE, VUELTA, 9)
    t.tremble('cabeza', 'rotation_euler', 2, 1.2, CAE, VUELTA, 12)


def brazos_cruzados(t):
    """Without free hands: both knees, and then the forehead against the ground over the folded arms."""
    t.still('cuerpo', 'cabeza', 'pie.R', 'pie.L', 'arms')
    t.body(2, 0, -.10, (8, 0, 0)); t.body(GOLPE + 1, .06, -.48, (14, 0, 0), ease='BACK', way='EASE_OUT')
    t.body(11, .06, -.45, (3, 4, 0)); t.body(CEDE, .06, -.47, (12, -3, 0), ease='QUAD', way='EASE_IN')
    t.body(SUELO + 1, .30, -.56, (74, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, .30, -.56, (74, 0, 0))
    t.head(1, 3); t.head(3, 32); t.head(7, 12); t.head(11, -28); t.head(CEDE + 1, -10); t.head(SUELO + 1, 2); t.head(CAE, 6)
    for s, d in (('R', 0), ('L', 1)):
        t.key('pie.' + s, 1 + d, (0, 0, 0)); t.key('pie.' + s, GOLPE + d, (0, .74, .15), (55, 0, 0)); t.key('pie.' + s, VUELTA + 6 * d, (0, .74, .15), (55, 0, 0))
    t.key('arms', GOLPE, rot=(-10, 0, 0)); t.key('arms', 9, rot=(14, 0, 0)); t.key('arms', CEDE, rot=(4, 0, 0)); t.key('arms', SUELO, rot=(-12, 0, 0)); t.key('arms', CAE, rot=(-8, 0, 0))
    # Rocks from side to side and only manages to lift its face.
    t.body(31, .27, -.53, (64, 6, 0)); t.head(31, -26, 0, 6); t.body(38, .28, -.54, (67, -5, 0)); t.head(38, -18, 0, -8)
    t.body(43, .30, -.56, (76, 0, 0), ease='QUAD', way='EASE_IN'); t.head(44, 8)
    t.loop()
    up = VUELTA
    t.body(up + 7, .10, -.50, (30, 0, 0)); t.body(up + 11, .02, -.44, (16, 0, -3)); t.body(up + 17, -.02, -.12, (14, 0, 0))
    t.head(up + 6, -14); t.head(up + 12, 6); t.head(up + 17, 2)
    t.key('pie.L', up + 11, (.03, -.36, 0), (0, 0, 0)); t.key('pie.L', up + 17, (.02, -.24, 0)); t.key('pie.R', up + 12, (0, .7, .14), (50, 0, 0)); t.key('pie.R', up + 18, (0, .12, .02), (10, 0, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.1, 5, 14, 4); t.tremble('cuerpo', 'rotation_euler', 1, .9, CAE, VUELTA, 11)
    t.tremble('cabeza', 'rotation_euler', 2, 1.6, CAE, VUELTA, 13)


def coloso(t, lean=30, low=.52):
    """Too heavy to kneel: it falls on its fists, and the arms are what gives in."""
    arm = t.limb('R', True)
    wide, shoulder = abs(arm.points[2].x) / t.L, (arm.points[0].z - t.rig.hips.z) / t.L
    ahead = shoulder * math.sin(math.radians(lean)) + .12
    t.still('cuerpo', 'cabeza', 'pie.R', 'pie.L')
    t.body(3, 0, -.08, (6, 0, 0)); t.body(6, -.05, -.26, (lean * .8, 5, 0), ease='BACK', way='EASE_OUT'); t.body(11, -.02, -.18, (lean * .55, -3, 0))
    t.body(CEDE, -.02, -.24, (lean * .7, 0, 0), ease='QUAD', way='EASE_IN'); t.body(SUELO, .04, -low + .02, (lean + 9, 0, 0), ease='BACK', way='EASE_OUT'); t.body(CAE, .04, -low, (lean + 6, 0, 0))
    t.head(2, 4); t.head(5, 28); t.head(11, -20); t.head(CEDE, 0); t.head(SUELO + 1, 34); t.head(CAE, 24)
    t.key('pie.R', 2, (0, 0, 0)); t.key('pie.R', 6, (-.04, .22, 0)); t.key('pie.R', CEDE, (-.04, .22, 0)); t.key('pie.R', SUELO, (-.05, .74, .14), (45, 0, 0)); t.key('pie.R', VUELTA + 6, (-.05, .74, .14), (45, 0, 0))
    t.key('pie.L', 3, (0, 0, .05)); t.key('pie.L', 6, (.04, -.30, 0)); t.key('pie.L', VUELTA + 14, (.04, -.30, 0))
    for s, side in (('R', -1), ('L', 1)):
        t.arm(s, 0, 0); t.arm(s, 3, 26, 8, 12)
        t.plant(s, 6 + (s == 'L'), side * (wide + .08), -ahead, .05, bend=20); t.plant(s, CEDE, side * (wide + .08), -ahead, .05, bend=20)
        t.plant(s, SUELO, side * (wide + .30), -ahead - .06, .05, bend=40); t.plant(s, CAE, side * (wide + .30), -ahead - .06, .05, bend=40)
    # Pushes like a jack, one fist after the other.
    t.body(29, .02, -low + .13, (lean - 6, 6, 4)); t.head(29, -8, 0, 8); t.body(35, .02, -low + .15, (lean - 9, -5, -4)); t.head(35, -22, 0, -5)
    t.body(41, .05, -low - .03, (lean + 12, 5, 0), ease='BACK', way='EASE_OUT'); t.head(42, 40)
    t.loop()
    up = VUELTA
    t.body(up + 7, .02, -.34, (lean, 4, 0)); t.body(up + 13, 0, -.18, (lean * .7, -3, 0)); t.head(up + 7, -10); t.head(up + 13, 6)
    t.key('pie.R', up + 12, (-.04, .16, .03), (10, 0, 0))
    for s, side in (('R', -1), ('L', 1)):
        t.plant(s, up + 9 + 2 * (s == 'L'), side * (wide + .16), -ahead - .02, .05, bend=30); t.arm(s, up + 15 + 2 * (s == 'L'), 12, 5, 10)
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, .9, 6, 15, 4); t.tremble('cuerpo', 'rotation_euler', 0, .8, CAE, VUELTA, 12); t.tremble('cabeza', 'rotation_euler', 2, 1.2, CAE, VUELTA, 9)


def zancudo(t):
    """Enderman: legs and arms too long to kneel. They fold sideways and it ends up like a spider."""
    t.still('cuerpo', 'cabeza', 'pie.R', 'pie.L')
    t.body(2, 0, -.05, (4, 0, 0)); t.body(6, .03, -.34, (12, 5, 0), ease='BACK', way='EASE_OUT'); t.body(11, .0, -.26, (-6, -4, 0))
    t.body(CEDE, .02, -.34, (10, 0, 0), ease='QUAD', way='EASE_IN'); t.body(SUELO + 1, .08, -.72, (58, 0, 0), ease='BACK', way='EASE_OUT'); t.body(CAE, .08, -.71, (54, 0, 0))
    t.head(1, 4); t.head(4, 40); t.head(7, 22, 0, 10); t.head(11, -30, 0, -6); t.head(CEDE, -5); t.head(SUELO + 1, 30, 0, 22); t.head(CAE, 8, 0, 26)
    for s, side in (('R', -1), ('L', 1)):
        t.key('pie.' + s, 2, (0, 0, 0)); t.key('pie.' + s, 6, (side * .16, .10 * side, 0)); t.key('pie.' + s, CEDE, (side * .16, .10 * side, 0))
        t.key('pie.' + s, SUELO + 1, (side * .30, .34, 0)); t.key('pie.' + s, VUELTA + 4, (side * .30, .34, 0))
        t.arm(s, 0, 0); t.arm(s, 3, -8, 10, 6); t.arm(s, 8, 16, 14, 40); t.arm(s, CEDE + 1, 50, 20, 30)
        t.plant(s, SUELO + 1, side * .52, -.62, .02, bend=60); t.plant(s, CAE, side * .52, -.62, .02, bend=60)
    # Twitches with its head and drags one hand after the other.
    t.head(28, -6, 0, 24); t.head(29, -20, 0, -18); t.head(35, -24, 0, -14); t.head(36, 14, 0, 12); t.head(43, 30, 0, 6)
    t.body(30, .06, -.62, (44, 6, 0)); t.body(37, .06, -.63, (46, -6, 0)); t.body(42, .08, -.74, (62, 0, 0))
    t.plant('R', 32, -.52, -.62, .02, bend=60); t.plant('R', 35, -.40, -.78, .10, bend=60); t.plant('R', 38, -.44, -.84, .02, bend=60); t.plant('R', 48, -.52, -.62, .02, bend=60)
    t.loop()
    up = VUELTA
    t.body(up + 8, .04, -.44, (30, 0, 0)); t.body(up + 15, 0, -.16, (12, 3, 0)); t.head(up + 8, 10, 0, 8); t.head(up + 15, 14)
    for s, side in (('R', -1), ('L', 1)):
        t.key('pie.' + s, up + 12, (side * .12, .12, 0)); t.plant(s, up + 5, side * .50, -.60, .02, bend=60); t.arm(s, up + 12, 26, 10, 34); t.arm(s, up + 17, 8, 6, 14)
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.0, 6, 15, 5); t.tremble('cuerpo', 'rotation_euler', 1, .8, CAE, VUELTA, 14); t.tremble('cabeza', 'rotation_euler', 1, 2.4, CAE, VUELTA, 17)


def cuadrupedo(t, nod=12, splay=.16, roll=0, haunch=6):
    """The front knees go first with the rump still up. Then the back gives in and the belly hits the ground.
    @param nod where the head ends, in degrees. A long neck is part of the head and falls with it"""
    drop = t.rig.belly / t.L
    front = [l for l in t.rig.limbs if l.place != 'hind']
    hind = [l for l in t.rig.limbs if l.place == 'hind']
    span = abs(hind[0].points[0].y - front[0].points[0].y) / t.L
    tilt = math.degrees(math.atan2(.5, span))
    t.still('cuerpo', 'cabeza', *(l.target for l in t.rig.limbs))
    t.body(2, 0, -.04, (3, 0, 0)); t.body(GOLPE + 1, .03, -.26, (tilt + 4, 3, 0), ease='BACK', way='EASE_OUT'); t.body(8, .02, -.24, (tilt, -2, 0))
    t.body(12, .0, -.17, (tilt * .7, 2, 0)); t.body(CEDE, .02, -.24, (tilt, 0, 0), ease='QUAD', way='EASE_IN')
    t.body(SUELO, 0, -drop, (0, roll, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (0, roll, 0))
    whip, lift = nod > 30, nod - (52 if nod > 30 else 44)
    t.head(1, 3); t.head(4, 30 - tilt); t.head(12, -24 - tilt); t.head(CEDE + 1, -8 - tilt); t.head(SUELO, -18); t.head(21 if whip else 20, nod + (7 if whip else 4)); t.head(CAE, nod)
    for limb in front:
        d = 0 if limb.side < 0 else 1
        late = 2 if limb.place == 'mid' else 0
        t.key(limb.target, 1 + d + late, (0, 0, 0)); t.key(limb.target, GOLPE + d + late, (limb.side * .03, .52, .12)); t.key(limb.target, CEDE + 1, (limb.side * .03, .52, .12))
        t.key(limb.target, SUELO, (limb.side * (splay + .1), -.72, .15)); t.key(limb.target, CAE, (limb.side * (splay + .1), -.74, .15)); t.key(limb.target, VUELTA, (limb.side * (splay + .1), -.74, .15))
    for limb in hind:
        d = 0 if limb.side < 0 else 1
        t.key(limb.target, 6 + d, (0, 0, 0)); t.key(limb.target, 9 + d, (limb.side * .06, .08, 0)); t.key(limb.target, CEDE, (limb.side * .06, .08, 0))
        t.key(limb.target, SUELO, (limb.side * (splay + .2), -.52, .15)); t.key(limb.target, VUELTA, (limb.side * (splay + .2), -.52, .15))
    # Lifts its head and chest once, paws at the ground, and drops them again.
    t.body(29, 0, -drop + .10, (-haunch, roll - 3, 0)); t.head(29, lift, 0, 6); t.body(36, 0, -drop + .11, (-haunch - 1, roll + 3, 0)); t.head(35, lift - 4, 0, -8)
    t.body(41, 0, -drop, (1, roll, 0), ease='BOUNCE', way='EASE_OUT'); t.head(40, lift + 14); t.head(44, nod + 5); t.head(47, nod)
    for limb in front[:2]:
        d = 0 if limb.side < 0 else 4
        x = limb.side * (splay + .1)
        t.key(limb.target, 27 + d, (x, -.74, .15)); t.key(limb.target, 30 + d, (x * .8, -.52, .24)); t.key(limb.target, 33 + d, (x, -.80, .15)); t.key(limb.target, 46, (x, -.74, .15))
    t.loop()
    t.settle((SUELO, CAE, 41, VUELTA), only=t.trunk)
    # Four-legged animals get up rump first.
    up = VUELTA
    for limb in hind:
        t.key(limb.target, up + 5 + (limb.side > 0), (limb.side * .06, .04, 0))
    for limb in front:
        d = 0 if limb.side < 0 else 3
        t.key(limb.target, up + 7, (limb.side * .03, .50, .12)); t.key(limb.target, up + 10 + d, (limb.side * .03, .46, .12)); t.key(limb.target, up + 13 + d, (0, -.10, .12)); t.key(limb.target, up + 15 + d, (0, 0, 0))
    t.body(up + 6, .02, -.30, (tilt, 0, 0)); t.body(up + 11, .02, -.24, (tilt * .9, 3, 0)); t.body(up + 17, 0, -.06, (2, 0, 0))
    t.head(up + 6, -10 - tilt); t.head(up + 12, 2 - tilt); t.head(up + 17, 8)
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, .9, 5, 15, 4); t.tremble('cuerpo', 'rotation_euler', 1, .5, CAE, VUELTA, 11); t.tremble('cabeza', 'rotation_euler', 2, 1.6, CAE, VUELTA, 13)


def agazapado(t):
    """Cats, wolves and foxes: pressed flat from the front like when they stalk, with the rump last."""
    drop = t.rig.belly / t.L
    front, hind = [l for l in t.rig.limbs if l.place == 'front'], [l for l in t.rig.limbs if l.place == 'hind']
    tail = [b for b in ('tail', 'tail1', 'body/tail') if b in t.rig.pose]
    t.still('cuerpo', 'cabeza', *tail, *(l.target for l in t.rig.limbs))
    t.body(2, 0, -.05, (4, 0, 0)); t.body(GOLPE + 1, .02, -.42, (17, 0, 0), ease='BACK', way='EASE_OUT'); t.body(11, .02, -.33, (13, 4, 0)); t.body(CEDE, .02, -.40, (17, 0, 0), ease='QUAD', way='EASE_IN')
    t.body(SUELO, 0, -drop, (0, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (0, 0, 0))
    t.head(1, 4); t.head(4, 24); t.head(11, -40, 0, 8); t.head(CEDE, -20); t.head(SUELO, -10); t.head(CAE, 6)
    for limb in front:
        d = limb.side > 0
        t.key(limb.target, 1 + d, (0, 0, 0)); t.key(limb.target, GOLPE + d, (limb.side * .08, -.62, .06)); t.key(limb.target, CEDE, (limb.side * .08, -.62, .06)); t.key(limb.target, SUELO, (limb.side * .22, -.80, .10)); t.key(limb.target, VUELTA, (limb.side * .22, -.80, .10))
    for limb in hind:
        t.key(limb.target, 5, (0, 0, 0)); t.key(limb.target, CEDE, (limb.side * .05, -.05, 0)); t.key(limb.target, SUELO, (limb.side * .34, -.46, .08)); t.key(limb.target, VUELTA, (limb.side * .34, -.46, .08))
    for b in tail:
        t.key(b, 4, rot=(-34, 0, 0)); t.key(b, 11, rot=(-20, 0, 14)); t.key(b, SUELO, rot=(-30, 0, 0)); t.key(b, CAE, rot=(8, 0, 0)); t.key(b, 30, rot=(-6, 0, 16)); t.key(b, 36, rot=(-6, 0, -16)); t.key(b, 43, rot=(8, 0, 0))
    # Crawls on the spot.
    t.body(28, 0, -drop + .08, (-7, 0, 5)); t.body(34, 0, -drop + .07, (-6, 0, -5)); t.body(40, 0, -drop, (0, 0, 0)); t.head(28, -30, 0, -6); t.head(34, -32, 0, 6); t.head(41, 9)
    for limb in front:
        d = 0 if limb.side < 0 else 5
        t.key(limb.target, 24 + d, (limb.side * .22, -.80, .10)); t.key(limb.target, 27 + d, (limb.side * .20, -.50, .20)); t.key(limb.target, 30 + d, (limb.side * .24, -.92, .10)); t.key(limb.target, 42, (limb.side * .22, -.80, .10))
    t.loop()
    t.settle((SUELO, CAE, 40, VUELTA), only=t.trunk)
    up = VUELTA
    t.body(up + 7, .05, -.28, (14, 0, 0)); t.body(up + 13, .0, -.10, (6, 0, 0)); t.head(up + 7, -16); t.head(up + 14, 8, 0, 9); t.head(up + 17, 6, 0, -9)
    for limb in t.rig.limbs:
        t.key(limb.target, up + (6 if limb.place == 'hind' else 11) + (limb.side > 0), (0, -.05 if limb.place == 'front' else 0, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.2, 5, 15, 5); t.tremble('cuerpo', 'rotation_euler', 1, .9, CAE, VUELTA, 15); t.tremble('cabeza', 'rotation_euler', 1, 1.6, CAE, VUELTA, 12)


def creeper(t):
    """No arms to stop the fall: the legs slip apart and it goes down on its face."""
    t.still('cuerpo', 'cabeza', *(l.target for l in t.rig.limbs))
    t.body(2, 0, -.10, (-3, 0, 0)); t.body(5, .05, -.38, (-9, 4, 0), ease='BACK', way='EASE_OUT'); t.body(9, 0, -.36, (13, -5, 0)); t.body(12, .02, -.36, (-5, 3, 0)); t.body(CEDE, -.05, -.36, (12, 0, 0), ease='QUAD', way='EASE_IN')
    t.body(SUELO + 1, -.55, -.42, (84, 0, 7), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, -.55, -.42, (84, 0, 7))
    t.head(1, 4); t.head(4, 36); t.head(8, -8); t.head(12, 20); t.head(CEDE + 1, -30); t.head(SUELO + 1, -34); t.head(CAE, -16)
    for limb in t.rig.limbs:
        y = -1 if limb.place == 'front' else 1
        t.key(limb.target, 1, (0, 0, 0)); t.key(limb.target, 5, (limb.side * .34, y * .46, .12)); t.key(limb.target, CEDE, (limb.side * .34, y * .46, .12))
        # On the ground the front feet stay under it and the back ones hang in the air.
        t.key(limb.target, SUELO + 1, (limb.side * .30, .10 if y < 0 else 1.15, .22 if y < 0 else .75)); t.key(limb.target, VUELTA, (limb.side * .30, .10 if y < 0 else 1.15, .22 if y < 0 else .75))
        if y > 0:
            for i, f in enumerate((27, 30, 33, 36, 39)):
                t.key(limb.target, f, (limb.side * .30, 1.15, .75 + (.28 if (i % 2 == 0) == (limb.side < 0) else -.22)))
            t.key(limb.target, 44, (limb.side * .30, 1.15, .75))
    t.body(29, -.50, -.40, (66, 0, 9)); t.body(35, -.50, -.40, (69, 0, 3)); t.body(39, -.55, -.42, (85, 0, 7), ease='BOUNCE', way='EASE_OUT'); t.head(29, -34, 0, 8); t.head(35, -38, 0, -8); t.head(41, -12)
    t.loop()
    t.settle((SUELO + 1, CAE, 39, VUELTA), only=t.trunk_and_head)
    up = VUELTA
    t.body(up + 6, -.40, -.36, (58, 0, 4)); t.body(up + 12, .02, -.34, (-9, 3, 0)); t.body(up + 17, 0, -.10, (5, 0, 0)); t.head(up + 5, -36); t.head(up + 11, 16); t.head(up + 16, -6)
    for limb in t.rig.limbs:
        y = -1 if limb.place == 'front' else 1
        t.key(limb.target, up + 10, (limb.side * .28, y * .40, .10))
    t.rest()
    t.tremble('cabeza', 'rotation_euler', 2, 2.2, 5, 15, 4); t.tremble('cuerpo', 'rotation_euler', 1, 1.6, CAE, VUELTA, 13)


def arana(t):
    """Eight legs slide out until the belly touches the ground, and scrabble by turns without lifting it."""
    drop = t.rig.belly / t.L
    legs = t.rig.limbs
    t.still('cuerpo', 'cabeza', 'body1', *(l.target for l in legs))
    t.body(2, 0, -.10, (3, 0, 0)); t.body(6, 0, -drop * .62, (8, 5, 0), ease='BACK', way='EASE_OUT'); t.body(11, 0, -drop * .42, (-3, -5, 0)); t.body(CEDE, 0, -drop * .55, (0, 0, 0), ease='QUAD', way='EASE_IN')
    t.body(SUELO, 0, -drop, (0, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (0, 0, 0))
    t.head(2, 5); t.head(6, 18); t.head(11, -16); t.head(CEDE, 0); t.head(SUELO, 14); t.head(CAE, 8)
    t.key('body1', 6, rot=(-10, 0, 0)); t.key('body1', 11, rot=(9, 0, 0)); t.key('body1', SUELO, rot=(-6, 0, 0)); t.key('body1', CAE, rot=(0, 0, 0))
    for i, limb in enumerate(legs):
        hip, _, foot = limb.points
        out = (foot - hip) / t.L; out.z = 0; out.normalize()
        far, late = .34, i % 3
        ground = -foot.z / t.L + .06
        t.key(limb.target, 1, (0, 0, 0)); t.key(limb.target, 5 + late * .5, (out.x * .2, out.y * .2, ground)); t.key(limb.target, 11, (out.x * .12, out.y * .12, ground))
        rest = (out.x * far, out.y * far, ground)
        t.key(limb.target, SUELO, rest); t.key(limb.target, CAE, rest)
        for turn in range(2):                                     # by turns, like something stuck to the floor
            f = CAE + 3 + (i * 5) % 8 * 1.5 + turn * 14
            t.key(limb.target, f, rest); t.key(limb.target, f + 2, (out.x * .1, out.y * .1 - .12, ground + .42)); t.key(limb.target, f + 4, (out.x * .42, out.y * .42 + .1, ground)); t.key(limb.target, f + 7, rest)
    t.body(31, 0, -drop + .10, (-6, 4, 0)); t.body(38, 0, -drop + .08, (-4, -5, 0)); t.body(43, 0, -drop, (0, 0, 0)); t.head(30, -18, 0, 10); t.head(37, -14, 0, -10); t.head(44, 10)
    t.loop()
    t.settle((SUELO, CAE, 43, VUELTA), only=t.trunk)
    up = VUELTA
    t.body(up + 7, 0, -drop * .5, (-7, 4, 0)); t.body(up + 13, 0, -drop * .2, (5, -3, 0)); t.head(up + 7, -12); t.head(up + 13, 6)
    for i, limb in enumerate(legs):
        t.key(limb.target, up + 4 + i, (0, 0, .1)); t.key(limb.target, up + 7 + i, (0, 0, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.4, 6, 15, 5); t.tremble('cuerpo', 'rotation_euler', 1, .9, CAE, VUELTA, 15)



def mimico(t):
    """A book on four legs: they slide out from under it, the lid slams shut and it does not manage to open it again."""
    drop, legs = t.rig.belly / t.L, t.rig.limbs
    t.still('cuerpo', 'jaw', 'tongue', *(l.target for l in legs))
    lid = lambda f, a, side=0, **ease: t.key('jaw', f, rot=(a, 0, side), **ease)
    t.body(2, 0, -.10, (3, 0, 0)); t.body(6, 0, -drop * .62, (8, 6, 0), ease='BACK', way='EASE_OUT'); t.body(11, 0, -drop * .36, (-4, -6, 0)); t.body(CEDE, 0, -drop * .5, (0, 0, 0), ease='QUAD', way='EASE_IN')
    t.body(SUELO, 0, -drop, (0, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (0, 0, 0))
    lid(2, -26); lid(5, 0); lid(9, -34, 3); lid(CEDE, -28); lid(SUELO - 1, 0); lid(SUELO + 1, -7); lid(SUELO + 3, 0); lid(CAE, 0)
    for f, a in ((3, 0), (9, 14), (CEDE, 8), (SUELO, 0), (CAE, 0)):
        t.key('tongue', f, rot=(a, 0, 0))
    for i, limb in enumerate(legs):
        hip, _, foot = limb.points
        out = (foot - hip) / t.L; out.z = 0; out.normalize()
        far, late = .30, i % 3
        t.key(limb.target, 1, (0, 0, 0)); t.key(limb.target, 5 + late * .5, (out.x * .16, out.y * .3, 0)); t.key(limb.target, 11, (out.x * .10, out.y * .2, 0))
        rest = (out.x * far, out.y * far * 2, 0)
        t.key(limb.target, SUELO, rest); t.key(limb.target, CAE, rest)
        for turn in range(2):                                     # by turns, like something stuck to the floor
            f = CAE + 3 + i * 1.7 + turn * 14
            t.key(limb.target, f, rest); t.key(limb.target, f + 2, (out.x * .1, out.y * .1 - .10, .34)); t.key(limb.target, f + 4, (out.x * .36, out.y * .8 + .08, 0)); t.key(limb.target, f + 7, rest)
    # It pushes the lid from inside, and it falls again.
    t.body(31, 0, -drop + .10, (-6, 4, 0)); t.body(38, 0, -drop + .08, (-4, -5, 0)); t.body(43, 0, -drop, (0, 0, 0))
    lid(26, 0); lid(31, -15, 2); lid(34, 0); lid(38, -19, -2); lid(43, 0)
    t.loop()
    t.settle((SUELO, CAE, 43, VUELTA), only=t.trunk)
    up = VUELTA
    t.body(up + 7, 0, -drop * .5, (-7, 4, 0)); t.body(up + 13, 0, -drop * .2, (5, -3, 0)); lid(up + 6, -30); lid(up + 13, -6)
    for i, limb in enumerate(legs):
        t.key(limb.target, up + 4 + i, (0, 0, .1)); t.key(limb.target, up + 7 + i, (0, 0, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.4, 6, 15, 5); t.tremble('cuerpo', 'rotation_euler', 1, .9, CAE, VUELTA, 15); t.tremble('m.jaw', 'rotation_euler', 0, .8, CAE, VUELTA, 17)


def ave(t):
    """Chickens and parrots: the thin legs fold at once, and the wings are left open on the ground."""
    drop = t.rig.belly / t.L
    wings = [(b, -1 if 'right' in b else 1) for b in ('right_wing', 'left_wing')]
    t.still('cuerpo', 'cabeza', 'pie.R', 'pie.L', *(b for b, _ in wings))
    t.body(2, 0, -.05, (6, 0, 0)); t.body(4, 0, -drop, (10, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(11, 0, -drop * .55, (-10, 5, 0)); t.body(CEDE, 0, -drop * .75, (-4, -4, 0), ease='QUAD', way='EASE_IN')
    t.body(SUELO, 0, -drop, (15, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (14, 0, 0))
    t.head(1, 6); t.head(4, 38); t.head(10, -20); t.head(CEDE, 0); t.head(SUELO, 48); t.head(CAE, 42)
    for s, side in (('R', -1), ('L', 1)):
        t.key('pie.' + s, 1, (0, 0, 0)); t.key('pie.' + s, 4, (side * .14, -.24, .08)); t.key('pie.' + s, VUELTA + 5, (side * .14, -.24, .08))
    for b, side in wings:
        for f, a in ((1, 0), (3, 75), (6, 40), (8, 105), (10, 45), (12, 100), (CEDE, 60), (SUELO, 88), (CAE, 82), (27, 80), (29, 120), (31, 72), (33, 118), (35, 72), (37, 112), (41, 84)):
            t.key(b, f, rot=(0, -side * a, 0))
    t.body(29, 0, -drop + .12, (4, 5, 0)); t.body(33, 0, -drop + .15, (2, -6, 0)); t.body(39, 0, -drop, (15, 0, 0)); t.head(30, -8, 0, 8); t.head(35, -12, 0, -10); t.head(41, 44)
    t.loop()
    t.settle((4, SUELO, CAE, 39, VUELTA), only=t.trunk)
    up = VUELTA
    t.body(up + 8, 0, -drop * .5, (4, 4, 0)); t.body(up + 14, 0, -drop * .1, (-3, 0, 0)); t.head(up + 8, 6); t.head(up + 14, -8)
    for b, side in wings:
        for f, a in ((up + 5, 70), (up + 8, 95), (up + 11, 40), (up + 14, 60)):
            t.key(b, f, rot=(0, -side * a, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.6, 4, 14, 5); t.tremble('cuerpo', 'rotation_euler', 1, 1.2, CAE, VUELTA, 16)


def zancas(t):
    """Striders: two stout legs that open to the sides until the body drops between them."""
    drop = t.rig.belly / t.L
    hair = [(p, -1 if 'right' in p else 1) for p in t.rig.parts if 'bristle' in p]
    t.still('cuerpo', 'pie.R', 'pie.L', *(p for p, _ in hair))
    t.body(2, 0, -.06, (4, 0, 0)); t.body(5, 0, -.42, (8, 7, 0), ease='BACK', way='EASE_OUT'); t.body(11, 0, -.32, (-5, -6, 0)); t.body(CEDE, 0, -.42, (4, 0, 0), ease='QUAD', way='EASE_IN')
    t.body(SUELO, 0, -drop, (10, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (9, 0, 0))
    for s, side in (('R', -1), ('L', 1)):
        t.key('pie.' + s, 1, (0, 0, 0)); t.key('pie.' + s, 5, (side * .18, -.06, 0)); t.key('pie.' + s, CEDE, (side * .18, -.06, 0)); t.key('pie.' + s, SUELO, (side * .62, -.30, .06)); t.key('pie.' + s, VUELTA, (side * .62, -.30, .06))
    for i, (p, side) in enumerate(hair):
        for f, a in ((3, -26), (6, 30), (11, -8), (SUELO, -34), (20, 40), (CAE, 30), (32, 4), (42, 38)):
            t.key(p, f + i % 3, rot=(0, -side * -a, 0))
    t.body(29, 0, -drop + .10, (-3, 6, 0)); t.body(35, 0, -drop + .10, (-4, -6, 0)); t.body(41, 0, -drop, (11, 0, 0))
    t.loop()
    t.settle((SUELO, CAE, 41, VUELTA), only=t.trunk)
    up = VUELTA
    t.body(up + 8, 0, -.40, (4, -5, 0)); t.body(up + 15, 0, -.10, (-3, 3, 0))
    for s, side in (('R', -1), ('L', 1)):
        t.key('pie.' + s, up + (6 if side < 0 else 9), (side * .10, 0, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.0, 5, 15, 4); t.tremble('cuerpo', 'rotation_euler', 1, .8, CAE, VUELTA, 12)


def murcielago(t):
    """Bats: they drop on their face with the wings open and flap against the ground."""
    t.still('cuerpo', 'cabeza')
    t.body(3, 0, -.05, (20, 6, 0)); t.body(6, 0, -.30, (84, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -.30, (84, 0, 0))
    t.head(3, 18); t.head(6, -40); t.head(12, -66); t.head(SUELO, -34); t.head(CAE, -44)
    for p in t.rig.parts:
        if 'wing' in p:
            side, tip = -1 if 'right' in p else 1, p.endswith('tip')
            for f, a in ((0, 0), (3, 50), (6, 0), (8, 34), (10, 0), (12, 30), (SUELO, -4), (CAE, 0), (27, 0), (29, 46), (31, 0), (33, 42), (35, 0), (37, 36), (40, 0)):
                t.key(p, f, rot=(0, 0, side * (a * .7 if tip else a)))
    t.body(30, 0, -.30, (72, 7, 0)); t.body(35, 0, -.30, (74, -7, 0)); t.body(40, 0, -.30, (86, 0, 0)); t.head(31, -70); t.head(42, -36)
    t.loop()
    t.settle((6, SUELO, CAE, 40, VUELTA), only=t.trunk_and_head)
    t.body(VUELTA + 10, 0, .10, (40, 0, 0)); t.head(VUELTA + 10, -20)
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.6, CAE, VUELTA, 15)


def fantasma(t):
    """Phantoms: they fall flat like a sheet and only the tips of the wings and the tail still answer."""
    drop = t.rig.belly / t.L
    t.still('cuerpo', *(p for p in t.rig.parts if 'wing' in p or 'tail' in p or 'head' in p))
    t.body(3, 0, -.05, (14, 0, 0)); t.body(6, 0, -drop, (0, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(11, 0, -drop, (-6, 0, 0)); t.body(SUELO, 0, -drop, (0, 0, 0)); t.body(CAE, 0, -drop, (0, 0, 0))
    t.body(30, 0, -drop, (-9, 4, 0)); t.body(36, 0, -drop, (-7, -4, 0)); t.body(41, 0, -drop, (0, 0, 0))
    for p in t.rig.parts:
        side = -1 if 'right' in p else 1
        if 'wing' in p:
            tip = p.endswith('tip')
            for f, a in ((3, -36), (6, 7), (9, -14), (11, 8), (SUELO, 5), (CAE, 5), (28, -26 if tip else -5), (33, 7), (38, -24 if tip else -6), (43, 5)):
                t.key(p, f, rot=(0, side * a, 0))
        elif 'tail' in p:
            for f, a in ((3, -22), (7, 8), (12, -16), (SUELO, 6), (CAE, 4), (30, -20), (36, 4), (40, -14), (44, 5)):
                t.key(p, f, rot=(a, 0, 0))
        elif p.endswith('head'):
            for f, a in ((3, 14), (6, 6), (12, -26), (SUELO, 8), (CAE, 6), (30, -32), (36, -24), (42, 9)):
                t.key(p, f, rot=(a, 0, 0))
    t.loop()
    t.settle((6, 11, SUELO, CAE, 30, 36, 41, VUELTA), only=lambda g: 'wing' not in g and 'tail' not in g)
    t.body(VUELTA + 10, 0, -drop * .4, (-14, 0, 0))
    t.rest()


def abeja(t):
    """Bees: belly down, legs open, wings buzzing in bursts."""
    t.still('cuerpo', *(p for p in t.rig.parts if 'wing' in p or 'leg' in p or 'antenna' in p))
    drop = t.rig.belly / t.L
    t.body(2, 0, -.04, (12, 0, 0)); t.body(5, 0, -drop, (6, 4, 0), ease='BOUNCE', way='EASE_OUT'); t.body(11, 0, -drop + .12, (-10, -6, 0)); t.body(CEDE, 0, -drop + .06, (0, 5, 0)); t.body(SUELO, 0, -drop, (0, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (0, 0, 0))
    t.body(30, 0, -drop + .14, (-12, 7, 0)); t.body(35, 0, -drop + .14, (-10, -7, 0)); t.body(40, 0, -drop, (2, 0, 0))
    for p in t.rig.parts:
        side = -1 if 'right' in p else 1
        if 'wing' in p:
            beats = [(3, 30), (5, 0)] + [(6 + i, 38 if i % 2 else 4) for i in range(8)] + [(SUELO, -6), (CAE, -4), (26, -4)] + [(27 + i, 40 if i % 2 else 4) for i in range(11)] + [(41, -4)]
            for f, a in beats:
                t.key(p, f, rot=(0, -side * a, 0))
        elif 'leg' in p:
            for f, a in ((4, 0), (6, -42), (SUELO, -72), (VUELTA, -72)):
                t.key(p, f, rot=(a if 'back' not in p else -a, 0, 0))
        elif 'antenna' in p:
            for f, a in ((3, -14), (6, 40), (11, 10), (SUELO, 52), (CAE, 44), (32, 10), (42, 48)):
                t.key(p, f, rot=(a, 0, 0))
    t.loop()
    t.settle((5, SUELO, CAE, 40, VUELTA), only=t.trunk)
    t.body(VUELTA + 11, 0, .06, (8, 0, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.4, CAE, VUELTA, 14)


def duende(t):
    """Allays and vexes: small bodies that end stretched out face down with the wings flat."""
    t.still('cuerpo', 'cabeza', *(p for p in t.rig.parts if 'wing' in p or 'arm' in p))
    t.body(3, 0, 0, (26, 0, 0)); t.body(6, 0, -.1, (50, 6, 0), ease='BACK', way='EASE_OUT'); t.body(11, 0, 0, (30, -5, 0)); t.body(CEDE, 0, -.05, (48, 0, 0), ease='QUAD', way='EASE_IN'); t.body(SUELO, 0, -.4, (88, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -.4, (88, 0, 0))
    t.head(2, 20); t.head(6, 6); t.head(11, -48); t.head(CEDE, -20); t.head(SUELO, -30); t.head(CAE, -14)
    t.body(30, 0, -.4, (70, 5, 0)); t.body(36, 0, -.4, (73, -5, 0)); t.body(41, 0, -.4, (89, 0, 0)); t.head(30, -58, 0, 8); t.head(36, -52, 0, -8); t.head(43, -10)
    for p in t.rig.parts:
        side = -1 if 'right' in p else 1
        if 'arm' in p:
            for f, a in ((4, 20), (11, -50), (SUELO, -150), (CAE, -142), (30, -110), (36, -120), (42, -146), (VUELTA, -142)):
                t.key(p, f, rot=(a, 0, side * 12))
        elif 'wing' in p:
            for f, a in ((3, 24), (6, -8), (8, 28), (10, -8), (12, 24), (SUELO, 46), (CAE, 40), (28, 40), (30, 0), (32, 34), (34, 0), (36, 30), (41, 42)):
                t.key(p, f, rot=(0, 0, side * a))
    t.loop()
    t.settle((SUELO, CAE, 30, 36, 41, VUELTA), only=t.trunk_and_head)
    t.body(VUELTA + 11, 0, .1, (30, 0, 0)); t.head(VUELTA + 11, -16)
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.8, CAE, VUELTA, 14)


def blaze(t):
    """Blazes come apart: the rods clatter down in a circle around the head and rattle there."""
    rods = [p for p in t.rig.parts if p.startswith('part')]
    head_drop = (t.rig.belly_of('head') - .02) / t.L
    t.still('cuerpo', 'cabeza', *rods)
    t.body(2, 0, .05, (0, 0, 0), ease='QUAD', way='EASE_IN'); t.body(6, 0, -head_drop, (0, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(11, 0, -head_drop + .16, (0, 0, 0)); t.body(CEDE, 0, -head_drop + .12, (0, 0, 0), ease='QUAD', way='EASE_IN'); t.body(SUELO, 0, -head_drop, (0, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -head_drop, (0, 0, 0))
    t.head(2, -6); t.head(6, 16, 0, 5); t.head(11, -14, 0, -6); t.head(SUELO, 14, 0, 7); t.head(CAE, 10, 0, 6); t.head(31, -14, 0, -6); t.head(37, -10, 0, 8); t.head(43, 12, 0, 6)
    t.body(30, 0, -head_drop + .16); t.body(36, 0, -head_drop + .13); t.body(41, 0, -head_drop, ease='BOUNCE', way='EASE_OUT')
    for i, p in enumerate(rods):
        rest = t.rig.object.data.bones['m.' + p].head_local
        angle = 2 * math.pi * (i * 5 % 12) / 12 + .2
        ring = .52 + .16 * (i % 3)
        goal = (math.cos(angle) * ring - rest.x, math.sin(angle) * ring - rest.y, .07 - rest.z)
        # Laid out by hand: the rod points away from the head.
        flat = Vector((0, 0, -1)).rotation_difference(Vector((math.cos(angle), math.sin(angle), 0))).to_euler('XYZ')
        spin = tuple(math.degrees(a) for a in flat)
        goal = tuple(g / t.L for g in goal)
        late = i % 4
        t.key(p, 1 + late * .5, (0, 0, .04), (0, 0, 0), ease='QUAD', way='EASE_IN')
        t.key(p, 6 + late, goal, spin, ease='BOUNCE', way='EASE_OUT'); t.key(p, 12 + late, goal, spin)
        for f in (26 + i % 5, 35 + i % 6):
            t.key(p, f, goal, spin); t.key(p, f + 2, (goal[0], goal[1], goal[2] + .12 + .03 * (i % 3)), (spin[0] + 9, spin[1] - 7, spin[2] + 14)); t.key(p, f + 4, goal, spin, ease='BOUNCE', way='EASE_OUT')
        t.key(p, VUELTA + i % 5, goal, spin)
    t.loop()
    t.body(VUELTA + 12, 0, -head_drop * .3)
    t.rest()


def tentaculos(t):
    """Ghasts and squids: the body spreads on the ground and the tentacles slide out from under it."""
    arms = [p for p in t.rig.parts if 'tentacle' in p]
    drop = t.rig.belly_of('body') / t.L
    t.still('cuerpo', *arms)
    for f in (0,):
        t.key('cuerpo', f, scale=(1, 1, 1))
    for f, z, flat, tilt in ((3, .02, .96, 0), (6, -drop, 1.12, 5), (9, -drop, 1.02, -3), (CEDE, -drop, 1.05, 3), (SUELO, -drop, 1.22, 0), (20, -drop, 1.12, 0), (CAE, -drop, 1.15, 0),
                             (29, -drop, 1.04, 3), (35, -drop, 1.05, -3), (41, -drop, 1.19, 0), (45, -drop, 1.13, 0)):
        t.body(f, 0, z, (tilt, tilt * .6, 0), scale=(flat, flat, 2 - flat * 1.02 if flat > 1 else 1.05))
    for i, p in enumerate(arms):
        at = t.rig.object.data.bones['m.' + p].head_local
        x, y = at.x, at.y
        size = math.hypot(x, y) or 1
        x, y = (x / size, y / size) if size > .02 and math.hypot(at.x, at.y) > .01 else (0, -1)
        for f, a in ((2, -10), (6, 60), (9, 48), (CEDE, 60), (SUELO, 88), (CAE, 84), (27 + i % 5, 84), (31 + i % 5, 58), (35 + i % 5, 88), (43, 84)):
            t.key(p, f, rot=[math.degrees(b) for b in Quaternion((y, -x, 0), math.radians(a)).to_euler('XYZ')])
    t.loop()
    t.settle((6, 9, CEDE, SUELO, 20, CAE, 29, 35, 41, 45, VUELTA), only=lambda g: 'tentacle' not in g)
    t.key('cuerpo', VUELTA + 10, (0, 0, 0), (0, 0, 0), (.97, .97, 1.05))
    t.rest()


def gelatina(t):
    """Slimes: a puddle that keeps trying to be a cube."""
    t.still('cuerpo'); t.key('cuerpo', 0, scale=(1, 1, 1))
    for f, s in ((2, .92), (5, 1.42), (7, 1.24), (9, 1.36), (12, 1.18), (CEDE, 1.22), (SUELO - 1, 1.62), (20, 1.46), (CAE, 1.52), (27, 1.50), (32, 1.22), (34, 1.30), (36, 1.22), (40, 1.60), (43, 1.48), (46, 1.54), (50, 1.52), (VUELTA, 1.52)):
        t.key('cuerpo', f, scale=(s, s * (1 + .03 * math.sin(f)), 1 / s ** 1.7), rot=(0, 0, 0))
    t.loop()
    for f, s in ((6, 1.2), (10, .82), (14, 1.10), (18, .97)):
        t.key('cuerpo', VUELTA + f, scale=(s, s, 1 / s ** 1.7))
    t.rest()


def pez(t):
    """Fish: they slap the ground with the tail until they have no strength left."""
    t.still('cuerpo', *(p for p in t.rig.parts if 'tail' in p or 'fin' in p or p in ('body_back', 'body/tail'))); t.key('cuerpo', 0, scale=(1, 1, 1))
    tail = [p for p in t.rig.parts if p in ('tail', 'tail_fin', 'body_back', 'body_back/back_fin', 'body/tail', 'body/tail/tail_fin', 'back_fin')]
    fins = [p for p in t.rig.parts if 'fin' in p and p not in tail]
    for f, s in ((3, .95), (5, 1.16), (11, 1.04), (SUELO, 1.22), (CAE, 1.14), (32, 1.05), (41, 1.18), (VUELTA, 1.14)):
        t.key('cuerpo', f, rot=(0, 0, 0), scale=(1 / s if t.rig.name in ('cod', 'salmon', 'tropical_fish_small') else s, 1, 1 / s))
    for p in tail:
        for f, a in ((2, 10), (4, -44), (6, 40), (8, -36), (10, 30), (12, -20), (SUELO, 26), (CAE, 14), (27, 14), (29, -46), (31, 38), (33, -40), (35, 26), (38, -8), (43, 14)):
            t.key(p, f, rot=(0, 0, a) if 'dolphin' != t.rig.name else (a * .7, 0, 0))
    for p in fins:
        side = -1 if 'right' in p else 1
        for f, a in ((4, 26), (9, -20), (SUELO, 34), (CAE, 28), (31, -14), (35, 30), (42, 28)):
            t.key(p, f, rot=(0, -side * a * (.3 if 'top' in p else 1), 0))
    t.loop()
    t.rest()


def guardian(t):
    """Guardians: the spines go back in, they roll on one side and the tail goes limp."""
    body = 'head'
    spikes = [p for p in t.rig.parts if 'spike' in p]
    tail = [p for p in t.rig.parts if 'tail' in p]
    t.still('cuerpo', *spikes, *tail)
    t.body(3, 0, 0, (6, 0, 0)); t.body(6, 0, 0, (7, 4, 0), ease='BACK', way='EASE_OUT'); t.body(11, 0, 0, (-7, -4, 0)); t.body(SUELO, 0, 0, (9, 7, 0), ease='BACK', way='EASE_OUT'); t.body(CAE, 0, 0, (8, 6, 0)); t.body(30, 0, 0, (-6, 3, 0)); t.body(36, 0, 0, (-5, -4, 0)); t.body(42, 0, 0, (9, 6, 0))
    middle = Vector((0, 0, .5))
    for p in spikes:
        way = (t.rig.object.data.bones['m.' + p].head_local - middle).normalized()
        for f, a in ((3, .1), (6, -.28), (11, -.06), (SUELO, -.42), (CAE, -.40), (30, -.12), (36, -.18), (42, -.42), (VUELTA, -.40)):
            t.key(p, f, tuple(way * a))
    for i, p in enumerate(tail):
        for f, a in ((3, 20), (7, -26), (12, 10), (SUELO + 1, -34), (CAE, -26), (31, 8), (37, 2), (43, -28)):
            t.key(p, f + i, rot=(a * (1 if i == 0 else .5), 0, 0))
    t.loop()
    t.settle((6, 11, SUELO, CAE, 30, 36, 42, VUELTA), only=lambda g: 'spike' not in g and 'tail' not in g)
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.0, CAE, VUELTA, 11)


def rastrero(t):
    """Silverfish and endermites: pressed one ring after the other."""
    rings = sorted((p for p in t.rig.parts), key=lambda p: t.rig.object.data.bones['m.' + p].head_local.y)
    for i, p in enumerate(rings):
        z = t.rig.object.data.bones['m.' + p].head_local.z / t.L
        t.key(p, 0, (0, 0, 0), (0, 0, 0), (1, 1, 1))
        for f, s, a in ((2, 1.05, 0), (4, .60, 6), (7, .78, -6), (11, .92, 9), (CEDE, .8, -5), (SUELO, .42, 0), (CAE, .5, 0), (25, .5, 0), (29, .88, 16), (33, .5, -14), (37, .84, 14), (41, .46, 0), (VUELTA - 7, .5, 0)):
            t.key(p, f + i * .6, (0, 0, -(1 - s) * z), (0, 0, a if i % 2 else -a), (1 + (1 - s) * .4, 1 + (1 - s) * .15, s))
    t.loop()
    t.rest()


def aplastado(t, flat=.82, neck=(24, -20)):
    """Low animals with short legs: turtles, frogs, rabbits... The legs open and the body is left like a rug."""
    legs = [p for p in t.rig.parts if re.search(r'(leg|arm|haunch|foot|hand|flipper)$', p) and not re.search(r'(leg|arm|haunch)/', p)]
    t.still('cuerpo', 'cabeza', *legs); t.key('cuerpo', 0, scale=(1, 1, 1))
    drop = t.rig.belly / t.L
    down, up_ = neck
    for f, z, s, tilt in ((2, -.2, 1, 3), (5, -1, flat, 0), (8, -.7, .95, -4), (11, -.5, .97, 4), (CEDE, -.8, .94, 0), (SUELO, -1, flat - .1, 0), (20, -1, flat + .06, 0), (CAE, -1, flat, 0), (29, -.7, .95, 5), (35, -.7, .96, -5), (40, -1, flat - .07, 0), (45, -1, flat, 0)):
        t.body(f, 0, z * drop, (-tilt if z > -.9 else 0, tilt, 0), scale=(2 - s, 1 + (1 - s) * .5, s), ease='BOUNCE' if f in (5, SUELO, 40) else None, way='EASE_OUT')
    for f, a in ((1, 0), (4, down), (11, up_), (CEDE, 0), (SUELO + 1, down), (CAE, down * .7), (30, up_), (36, up_), (42, down)):
        t.head(f, a, 0, 8 if f == 30 else -8 if f == 36 else 0)
    for i, p in enumerate(legs):
        at = t.rig.object.data.bones['m.' + p].head_local
        side, ahead = (-1 if at.x < 0 else 1), 'front' in p or 'arm' in p
        far = max(t.rig.verts[p], key=lambda v: (v - at).length) - at
        if abs(far.z) < math.hypot(far.x, far.y):                  # a flipper, already lying on the ground
            side, ahead = side * -.1, not ahead
        for f, a in ((1, 0), (5, 48), (11, 30), (SUELO, 74), (CAE, 70), (26 + i, 70), (29 + i, 40), (32 + i, 78), (42, 70)):
            t.key(p, f, rot=(-a * .4 if ahead else a * .5, -side * a, 0))
    t.loop()
    t.settle((5, SUELO, 20, CAE, 40, 45, VUELTA), only=t.trunk)
    t.body(VUELTA + 10, 0, -.3 * drop, (0, 0, 0), scale=(.98, .98, 1.05)); t.head(VUELTA + 10, up_)
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, 1.2, CAE, VUELTA, 13)


def shulker(t):
    """Shulkers: the lid is slammed shut and only manages to open a crack."""
    t.still('head', 'lid', 'base'); t.key('lid', 0, scale=(1, 1, 1))
    for f, z, a in ((2, .06, 0), (4, -.04, 0), (7, .10, 14), (9, .02, 9), (12, .16, 22), (CEDE, .10, 16), (SUELO, -.09, 0), (20, -.03, 0), (CAE, -.05, 0), (28, .14, 16), (30, .04, 12), (33, .18, 24), (35, .06, 20), (38, .16, 12), (41, -.09, 0), (44, -.05, 0)):
        t.key('lid', f, (0, 0, z), (0, 0, a), (1.03, 1.03, 1 + min(0, z)), ease='QUAD' if z > 0 and a else None, way='EASE_IN'); t.key('head', f, (0, 0, min(0, z) * 2), (0, 0, a * .5))
    for f, s in ((0, 1), (4, .94), (12, 1), (SUELO, .88), (CAE, .93), (33, .98), (41, .88), (45, .93), (VUELTA, .93)):
        t.key('base', f, scale=(2 - s, 2 - s, s))
    t.loop()
    t.key('lid', VUELTA + 9, (0, 0, .22), (0, 0, 30), (1, 1, 1))
    t.rest()


def golem_nieve(t):
    """Snow golems: the snowballs are packed one into the other and the arms hang."""
    t.still('cuerpo', 'cabeza', 'upper_body', 'lower_body', 'right_arm', 'left_arm')
    for p in ('upper_body', 'lower_body'):
        t.key(p, 0, scale=(1, 1, 1))
    for f, s, tilt in ((3, .93, 4), (6, .72, 9), (11, .84, -6), (CEDE, .78, 4), (SUELO, .52, 15), (20, .60, 12), (CAE, .57, 13), (30, .72, -3), (36, .70, 2), (41, .52, 15), (46, .57, 13)):
        fat = 1 + (1 - s) * .45
        t.key('lower_body', f, rot=(0, 0, 0), scale=(fat, fat, s))
        low, high = .75, 1.1
        t.key('upper_body', f, (0, -math.radians(tilt) * .2, -(1 - s) * low / t.L), (tilt, tilt * .3, 0), (fat * .96, fat * .96, s * .92 + .08))
        z = -((1 - s) * high + (1 - s) * .55) / t.L
        t.key('cuerpo', f, (0, 0, 0), (0, 0, 0))
        t.head(f, tilt * 1.7, 0, 4 if f == 30 else -4, loc=(0, -math.radians(tilt) * .9, z))
        for b, side in (('right_arm', -1), ('left_arm', 1)):
            t.key(b, f, (0, -math.radians(tilt) * .5, z * .82), (tilt, -side * -(1 - s) * 70, 0))
    t.loop()
    t.rest()


def brisa(t):
    """Breezes: the head is pushed down through its own wind and the rods stop turning."""
    t.still('cuerpo', 'cabeza', 'body/rods')
    drop = t.rig.belly_of('body/head') / t.L
    t.body(3, 0, .05, (0, 0, 0)); t.body(6, 0, -drop * .7, (12, 6, 0), ease='BACK', way='EASE_OUT'); t.body(11, 0, -drop * .45, (-8, -5, 0)); t.body(CEDE, 0, -drop * .6, (0, 0, 0), ease='QUAD', way='EASE_IN'); t.body(SUELO, 0, -drop, (8, 5, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (6, 4, 0))
    t.body(30, 0, -drop * .82, (-8, -4, 0)); t.body(36, 0, -drop * .84, (-6, 5, 0)); t.body(41, 0, -drop, (8, 4, 0))
    t.head(6, 20); t.head(11, -18); t.head(SUELO, 14); t.head(CAE, 10); t.head(31, -24, 0, 9); t.head(37, -18, 0, -9); t.head(43, 13)
    for f, a in ((6, 50), (SUELO, 82), (CAE, 80), (32, 60), (42, 82)):
        t.key('body/rods', f, (0, 0, .1), (0, 0, a))
    t.loop()
    t.rest()


def tunica(t):
    """Somebody in a robe: the same fall as anyone else, but the cloth stays on the ground and folds."""
    bipedo(t)
    cloth = [p for p in ('skirt', 'right-leg', 'left-leg') if p in t.rig.parts]
    import bpy
    keep = []
    for f in range(0, FIN + 1):
        bpy.context.scene.frame_set(f)
        keep.append((f, t.rig.pose['cuerpo'].location.copy() / t.L))
    for f, at in keep:
        if f % 2 == 0 or f in (GOLPE + 1, SUELO - 1, SUELO + 1):
            s = max(.3, 1 + at.z)
            for p in cloth:
                t.key(p, f, (at.x, at.y * .6, at.z), (0, 0, 0), (1 + (1 - s) * .5, 1 + (1 - s) * .8, s))


def wyvern(t):
    """The wyvern: the legs give in, it props itself on its wings, and the neck and the tail whip the ground."""
    neck = [f'cuello.{i}' for i in range(1, 5)]
    tail = [f'tail_{i}' for i in range(1, 10)]
    wings = [p for p in t.rig.parts if re.fullmatch(r'wing_[rl]_(upper|fore|hand|tip)', p)]
    t.still('cuerpo', 'cabeza', 'jaw', *neck, *tail, *wings, *(l.target for l in t.rig.limbs))
    drop = t.rig.belly / t.L
    t.body(3, 0, -.06, (3, 0, 0)); t.body(6, 0, -.36, (9, 4, 0), ease='BACK', way='EASE_OUT'); t.body(11, 0, -.24, (-3, -4, 0)); t.body(CEDE, 0, -.36, (4, 0, 0), ease='QUAD', way='EASE_IN'); t.body(SUELO, 0, -drop, (2, 0, 0), ease='BOUNCE', way='EASE_OUT'); t.body(CAE, 0, -drop, (1, 0, 0))
    t.body(30, 0, -drop + .12, (-5, 4, 0)); t.body(36, 0, -drop + .12, (-5, -4, 0)); t.body(41, 0, -drop, (2, 0, 0), ease='BOUNCE', way='EASE_OUT')
    for limb in t.rig.limbs:
        t.key(limb.target, 2, (0, 0, 0)); t.key(limb.target, 6, (limb.side * .16, -.05, 0)); t.key(limb.target, CEDE, (limb.side * .16, -.05, 0)); t.key(limb.target, SUELO, (limb.side * .42, -.28, 0)); t.key(limb.target, VUELTA, (limb.side * .42, -.28, 0))
    # The neck bends in an S: down from the shoulders and flat again before the head, which carries on from its last joint.
    down, up_ = (34, 20, -8, -20), VUELTA + 9
    for i, b in enumerate(neck):
        for f, bend in ((3, (-4, -4, -4, -4)), (6, (12, 11, 9, 5)), (11, (-10, -10, -8, -4)), (CEDE, (4, 2, 0, 0)), (SUELO + 1, (36, 21, -8, -21)),
                        (30, (10, -6, -14, -8)), (36, (14, -2, -12, -6)), (43, (37, 21, -8, -21)), (50, down), (up_, (6, -4, -10, -4)), (up_ + 7, (-4, -4, -2, 0))):
            t.key(b, f + i * .5, rot=(bend[i], 0, 5 if f == 30 else -5 if f == 36 else 0))
        t.key(b, CAE, rot=(down[i], 0, 0))
    for f, a in ((4, 12), (7, -24), (12, 6), (CEDE, -10), (SUELO, -34), (CAE, -24), (31, -14), (37, -16), (43, -32), (50, -24), (up_ + 2, -4), (up_ + 8, 6)):
        t.head(f, a, 0, 8 if f == 31 else -8 if f == 37 else 0)
    for f, a in ((4, 0), (10, 26), (CEDE, 20), (SUELO, 4), (CAE, 6), (27, 6), (31, 34), (38, 30), (43, 4)):
        t.key('jaw', f, rot=(a, 0, 0))
    for i, b in enumerate(tail):
        for f, a in ((4, -7), (8, 6), (13, -5), (SUELO, -8), (CAE, 2.5), (30, -4), (36, 3), (40, -5), (45, 2.5)):
            t.key(b, f + i * .7, rot=(a, 0, (6 if f in (30, 40) else -6 if f == 36 else 0)))
    for p in wings:
        side = 1 if t.rig.object.data.bones['m.' + p].head_local.x > 0 else -1
        kind = p.split('_')[2]
        droop = {'upper': (-34, 26, 6, 40, 34, 8), 'fore': (18, 20, 34, -8, -4, 30), 'hand': (22, 14, 26, 10, 12, 22), 'tip': (14, 8, 12, 4, 6, 12)}[kind]
        for f, a in zip((3, 6, 11, SUELO, CAE, 31), droop):
            t.key(p, f, rot=(0, side * a, 0))
        t.key(p, 36, rot=(0, side * droop[5] * .8, 0)); t.key(p, 42, rot=(0, side * droop[3], 0)); t.key(p, 47, rot=(0, side * droop[4], 0))
    t.loop()
    t.settle((SUELO, CAE, 41, VUELTA), only=lambda g: g in ('m.body', 'm.chest_flex', 'm.hips_flex'))
    up = VUELTA
    t.body(up + 10, 0, -.30, (-3, 3, 0)); t.body(up + 16, 0, -.06, (2, 0, 0))
    for limb in t.rig.limbs:
        t.key(limb.target, up + 8 + 2 * (limb.side > 0), (0, 0, 0))
    t.rest()
    t.tremble('cuerpo', 'rotation_euler', 1, .7, CAE, VUELTA, 9)


# --- What the odd ones are made of ---------------------------------------------------------------------------------

FORMAS = {
    'murcielago': lambda p: dict(unit=.4, hips=(0, 0, .28)),
    'fantasma': lambda p: dict(unit=.5, hips=(0, 0, 1.5), head=None, floor=21),
    'abeja': lambda p: dict(unit=.4, hips=(0, 0, .3), head=None),
    'duende': lambda p: dict(unit=.4, hips=(0, 0, .2), follow={'root': 'cuerpo'}),
    'blaze': lambda p: dict(unit=.75, hips=(0, 0, 1.5), follow={k: 'raiz' for k in p if k.startswith('part')}),
    'tentaculos': lambda p: dict(unit=.75, hips=(0, 0, .4), follow={}),
    'gelatina': lambda p: dict(unit=.5, hips=(0, 0, 0)),
    'pez': lambda p: dict(unit=.4, hips=(0, 0, .1), head=None),
    'guardian': lambda p: dict(unit=.5, hips=(0, 0, .5), head=None),
    'rastrero': lambda p: dict(unit=.2, hips=(0, 0, 0)),
    'aplastado': lambda p: dict(unit=.3),
    'shulker': lambda p: dict(unit=.5, hips=(0, 0, 0), head=None),
    'golem_nieve': lambda p: dict(unit=.75, hips=(0, 0, 0)),
    'brisa': lambda p: dict(unit=.75, hips=(0, 0, .8)),
}


def spider(parts):
    limbs = []
    for i, place in enumerate(('front', 'middle_front', 'middle_hind', 'hind')):
        for s, w in (('R', 'right'), ('L', 'left')):
            limbs.append(Limb(f'{i + 1}{s}', [f'{w}_{place}_leg'], 1, -1 if s == 'R' else 1, place, single=True))
    return limbs


def person(legs, arms):
    """@param legs and arms the parts of the right one and of the left one"""
    return lambda parts: ([Limb(s, chain, 1, 0) for s, chain in zip('RL', legs)] + [Limb(s, chain, -1, 0, hand=True) for s, chain in zip('RL', arms)])


GEO_RIGS = {
    'goblin': dict(limbs=person((['femoral2', 'perina3', 'pie2'], ['femoral', 'perina2', 'pie']), (['brazo2', 'antebrazo2', 'mano2'], ['brazo1', 'antebrazo', 'mano'])), head='Cabeza'),
    'gnome_engineer': dict(limbs=person((['pierna_d', 'bota_d'], ['pierna_i', 'bota_i']), (['brazo_d', 'antebrazo_d'], ['brazo_i', 'antebrazo_i'])), head='cabeza'),
    'skeleton_gladiator': dict(limbs=person((['pierna_der', 'pantorrilla_der', 'pie_der'], ['pierna_izq', 'pantorrilla_izq', 'pie_izq']),
                                            (['brazo_der', 'antebrazo_der'], ['brazo_izq', 'antebrazo_izq'])), head='cabeza'),
    'mago_corrupto': dict(limbs=person((), (['right-arm2', 'right-forearm'], ['left-arm', 'left-forearm'])), head='head', hips=(0, .04, 9.9 / 16),
                          follow={'skirt': 'raiz', 'skirt2': 'raiz', 'right-leg': 'raiz', 'left-leg': 'raiz'}),
    'saber': dict(limbs=person((['right-leg', 'right-knee'], ['left-leg', 'left-knee']), (['right-arm', 'right-forearm'], ['left-arm', 'left-forearm'])), head='head', tool='excalibur'),
    'horned_yeti': dict(limbs=person((['pierna_der', 'canilla_der', 'pie_der'], ['pierna_izq', 'canilla_izq', 'pie_izq']),
                                     (['brazo_der', 'antebrazo_der', 'mano_der'], ['brazo_izq', 'antebrazo_izq', 'mano_izq'])), head='cabeza'),
    'wyvern': dict(limbs=person((['leg_r_thigh', 'leg_r_shin', 'leg_r_foot'], ['leg_l_thigh', 'leg_l_shin', 'leg_l_foot']), ()), head='head',
                   neck=('neck_base', 'neck_1', 'neck_2', 'neck_3')),
}
GEO_RIGS['goblin_shaman'] = GEO_RIGS['goblin']
GEO_RIGS['gladiator_champion'] = GEO_RIGS['skeleton_gladiator']
# The guardians have the same bones, so they share the clip.
GEO_RIGS['guardian_elemental'] = dict(file='guardian/ignar', limbs=person((['pierna_d', 'espinilla_d'], ['pierna_i', 'espinilla_i']), (['brazo_d', 'antebrazo_d'], ['brazo_i', 'antebrazo_i'])),
                                      head='cabeza', tool='arma')
GEO_RIGS['terracotta_colossus'] = dict(limbs=person((['thigh_r', 'shin_r', 'foot_r'], ['thigh_l', 'shin_l', 'foot_l']), (['arm_r', 'fore_r', 'hand_r'], ['arm_l', 'fore_l', 'hand_l'])), head='head')
# Its legs come out sideways, with the knee up.
GEO_RIGS['grimoire_mimic'] = dict(limbs=lambda parts: [Limb(tag, [leg, leg + '_shin'], -1, 0, place) for tag, leg, place in
                                                       (('1R', 'leg_fl', 'front'), ('1L', 'leg_fr', 'front'), ('2R', 'leg_bl', 'hind'), ('2L', 'leg_br', 'hind'))], hips=(0, 0, 6.4 / 16))
GEO_RIGS['saber_desarmada'] = dict(GEO_RIGS['saber'], file='saber')
