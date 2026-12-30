"""blender --background --python presion.py -- mobs.json presion-de-100g.blend [cuerpos | mob ...]

Presión de 100G: down is wherever the caster looks. Without mobs it writes the caster and the slab of ground that stands up to stop
the enemies. With `cuerpos`, or with some names, it writes how every body falls and is crushed.

A body has the wall as its floor: the game turns it, so here it always falls towards the ground of the scene. Its timeline is
`vuela` (a loop while it falls), and then `choca`, `aguanta` (a loop) and `suelta`, once for those that end on their face (`frente`)
and once more for the ones that can also end on their back (`espalda`). Frame 0 is the model at rest.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Euler, Matrix, Vector

import esqueletos
import mobs as table
from anim import CAE, FIN
from estructuras import VUELTA, Fall, bipedo
from rig import tidy_view

# --- Every body ----------------------------------------------------------------------------------------------------

GIRO = 12                                                   # ticks of the loop in the air
CHOCA, CONTACTO, AGUANTE, SUELTA = 16, 7, 40, 16            # when it hits, and how long it takes to be flat, stays there and gets up
OTRA = 84                                                   # where the second landing begins
GOLPES = (3, 13, 23, 33)                                    # every beat of the weight, counted from `aguanta`
EMPIEZA = 15                                                # frame of the animation of Pulso de Peso in which the body goes down for good
TENDIDOS = ('bipedo', 'resiste', 'brazos_cruzados', 'coloso', 'zancudo', 'tunica')     # bodies that are stretched out against a wall


def recut(t):
    """Keeps only the last part of the way that the body falls under Pulso de Peso, a little earlier, and gets it up faster."""
    move = CHOCA - EMPIEZA
    def later(f):
        return f + move if f <= VUELTA else VUELTA + move + (f - VUELTA) * SUELTA / (FIN - VUELTA)
    for curve in t.curves():
        still = curve.evaluate(0)
        curve.keyframe_points.insert(EMPIEZA, curve.evaluate(EMPIEZA))
        for i in reversed(range(len(curve.keyframe_points))):
            if curve.keyframe_points[i].co.x < EMPIEZA - .01:
                curve.keyframe_points.remove(curve.keyframe_points[i], fast=True)
        for point in reversed(curve.keyframe_points):
            for spot in (point.handle_right, point.co, point.handle_left):
                spot.x = later(spot.x)
        curve.update()
        for wave in list(curve.modifiers):
            if wave.frame_end <= EMPIEZA + 3:
                curve.modifiers.remove(wave)
                continue
            wave.phase_offset -= wave.phase_multiplier * move
            wave.frame_start, wave.frame_end = max(CHOCA, wave.frame_start + move), wave.frame_end + move
        for f in (0, 1, GIRO + 1):
            curve.keyframe_points.insert(f, still)


def quiet(t):
    """What only moves in the air rests everywhere else."""
    for curve in t.curves():
        frames = [p.co.x for p in curve.keyframe_points]
        still = 1 if curve.data_path.endswith('scale') else 0
        if min(frames) > .5:
            curve.keyframe_points.insert(0, still)
        if max(frames) < CHOCA:
            curve.keyframe_points.insert(CHOCA, still)


def fly(t, dance):
    """It kicks and waves about, feet first."""
    rig, kind = t.rig, dance.__name__
    legs, arms = [l for l in rig.limbs if not l.hand], [l for l in rig.limbs if l.hand]
    wings = [p for p in rig.parts if 'wing' in p and not p.endswith(('tip', 'hand', 'fore'))]
    tails = [p for p in rig.parts if 'tail' in p.split('/')[-1]]
    tentacles = [p for p in rig.parts if 'tentacle' in p]
    big = kind in ('coloso', 'wyvern')
    for k in range(0, GIRO + 1, 2):
        f, a = 1 + k, 2 * math.pi * k / GIRO
        if kind not in ('gelatina', 'rastrero', 'shulker'):
            t.body(f, 0, .03 * math.sin(2 * a), (-9 + 6 * math.sin(a), 5 * math.sin(a + 1), (4 if big else 7) * math.cos(a)))
            t.head(f, -16 + 10 * math.sin(a + .6), 0, 9 * math.sin(a + 2))
        for limb in legs:
            b = a + (math.pi if limb.side > 0 else 0) + (1.3 if limb.place == 'hind' else 0)
            if limb.single:
                hip, _, foot = limb.points
                out = (foot - hip) / t.L
                b += foot.y * 2
                t.key(limb.target, f, (out.x * -.05, .1 * math.sin(b), .5 + .3 * math.sin(b)))
            elif len(legs) > 2:
                t.key(limb.target, f, (limb.side * .08, .40 * math.sin(b), .22 + .16 * math.cos(b)))
            else:
                t.key(limb.target, f, (limb.side * .10, -.08 + (.34 if big else .46) * math.sin(b), .26 + .16 * math.cos(b)))
        for limb in arms:
            b = a + (2.4 if limb.side > 0 else 0)
            t.arm(limb.tag, f, 158 + 20 * math.sin(b), 22 + 12 * math.cos(b), 30 + 20 * math.sin(b + 1))
        t.key('arms', f, rot=(-34 + 16 * math.sin(a), 0, 0)) if 'arms' in rig.parts else None
        for i, p in enumerate(wings):
            side, open_ = -1 if 'right' in p or '_r_' in p else 1, 62 + 40 * math.sin(a * 2 + i)
            if kind in ('ave', 'abeja'):
                t.key(p, f, rot=(0, -side * open_, 0))
            elif kind in ('murcielago', 'duende'):
                t.key(p, f, rot=(0, 0, side * open_ * .6))
            elif kind == 'fantasma':
                t.key(p, f, rot=(0, -side * open_ * .4, 0))
        for i, p in enumerate(tails):
            t.key(p, f, rot=((12 if i else 24) * math.sin(a - i * .8) + (0 if i else 14), 0, 9 * math.cos(a - i * .8)))
        for i, p in enumerate(tentacles):
            at = rig.object.data.bones['m.' + p].head_local
            far = math.hypot(at.x, at.y) or 1
            turn = Matrix.Rotation(math.radians(62 + 16 * math.sin(a + i)), 3, Vector((at.y / far, -at.x / far, 0)))
            t.key(p, f, rot=[math.degrees(x) for x in turn.to_euler('XYZ')])
        if kind == 'gelatina':
            t.key('cuerpo', f, (0, 0, 0), (6 * math.sin(a), 6 * math.cos(a), 0), (.88, .88, 1.28 + .06 * math.sin(2 * a)))
        elif kind == 'rastrero':
            for i, p in enumerate(rig.parts):
                t.key(p, f, rot=(0, 0, 20 * math.sin(a + i * .9)))
    for limb in arms:
        t.grip(limb, 0, 0)


class Tendido(Fall):
    """Stretched out against what stopped it, on its back (`way` -1) or on its face (1)."""

    def lie(self, frame, way, up=0., arch=0., roll=0., turn=0.):
        """@param up away from the wall, in legs @param arch how far the shoulders come off it, in degrees"""
        self.at('cuerpo', frame, 0, way * self.off, self.thick + up, rot=(way * (90 - arch) - self.lean, roll, turn))

    def reach(self, tag, frame, out, bend=0., lift=0.):
        """The arm along the wall. @param out from hanging by the side, in degrees @param bend in the plane of the wall @param lift off it"""
        limb = self.limb(tag, True)
        if not limb:
            return
        way = self.way
        self.key(limb.upper, frame, rot=(way * lift, limb.side * way * -90 if bend else 0, -limb.side * out))
        if not limb.single:
            self.key(limb.lower, frame, rot=(-abs(bend), 0, 0))
        self.grip(limb, frame, 0)

    def foot(self, tag, frame, out, down=1., lift=0.):
        """@param out to the side and @param down along the body, in legs from the hips"""
        side = -1 if tag == 'R' else 1
        hip = abs(self.limb(tag).points[0].x) / self.L
        self.at('pie.' + tag, frame, side * (hip + out), self.way * (self.off + down), self.sole + lift)


def stretched(t, start, way, dance, seed):
    """@param start frame of the blow"""
    rig = t.rig
    t.way = way
    hips = rig.hips.z / t.L
    t.off = -((rig.height - rig.hips.z) / t.L - hips) / 2 * -1      # the middle of the body, over the place where it hits
    body = [v.y for p, vs in rig.verts.items() if t.trunk('m.' + p) for v in vs]
    t.thick, t.sole = max(.12, (max(body) - rig.hips.y if way < 0 else rig.hips.y - min(body)) / t.L), .13
    # The ones that are all chest lie on their back only if it goes into the wall.
    deep = way < 0 and max(body) - min(body) > .5 * rig.height
    t.lean, sink = (20, .13 * rig.height) if deep else (0, 0)
    flat, free_at, end = start + CONTACTO, start + CONTACTO + AGUANTE, start + CONTACTO + AGUANTE + SUELTA
    legs = 'pie.R' in rig.pose
    long = [min(1.0, hips * .97)] * 2

    t.lie(flat, way)
    bpy.context.scene.frame_set(flat)
    t.thick -= (t.lowest(t.trunk) - rig.floor + sink) / t.L

    # The feet hit first and everything else comes down after them.
    t.body(start, 0, -.18, (way * 8, 0, 0)); t.body(start + 1, way * -.10, -.46, (way * 34, 0, 4 * seed)); t.lie(start + 3, way, -.02, -3, turn=3 * seed)
    t.lie(start + 5, way, .10, 9, turn=3 * seed); t.lie(flat, way, 0, 0, turn=3 * seed)
    t.head(start, -20); t.head(start + 2, way * -34); t.head(start + 3, way * 14); t.head(start + 5, way * -16); t.head(flat, 0 if way < 0 else -4, 0, 0 if way < 0 else 58 * seed)
    pose = dict(R=(112, 24), L=(136, 0)) if way < 0 else dict(R=(134, 30), L=(82, 84))
    if seed < 0:
        pose = dict(R=pose['L'], L=pose['R'])
    for i, s in enumerate('RL'):
        out, bend = pose[s]
        t.arm(s, start, 150, 26, 24); t.arm(s, start + 1, 120, 40, 20)
        t.reach(s, start + 3, out, bend, -2); t.reach(s, start + 5 + i, out - 6, bend, 16); t.reach(s, flat, out, bend, 0)
    wide = dict(R=.34, L=.46) if way < 0 else dict(R=.26, L=.55)
    down = dict(R=long[0], L=long[1] if way < 0 else .74)
    if legs:
        for i, s in enumerate('RL'):
            side = -1 if s == 'R' else 1
            t.key('pie.' + s, start, (side * .05, 0, .02)); t.key('pie.' + s, start + 1, (side * .12, way * .10, 0))
            t.foot(s, start + 3, wide[s] + .05, down[s]); t.foot(s, start + 5, wide[s], down[s] - .05, .20); t.foot(s, flat, wide[s], down[s])
    # It tries to come off the wall, and on every beat the weight slams it back.
    for n, beat in enumerate(GOLPES):
        top, hit = flat + beat - 1, flat + beat + 1
        side = 1 if n % 2 else -1
        much = (1, .8, .9, .55)[n]
        t.lie(top - 1, way, .05 * much, (13 if way > 0 else 10) * much, 5 * side * much, 3 * seed + 2 * side); t.lie(hit, way, -.03, -2, 0, 3 * seed); t.lie(hit + 3, way, 0, 1, 0, 3 * seed)
        if way < 0:
            t.head(top - 1, 34 * much, 0, 10 * side); t.head(hit, -7, 0, 14 * side); t.head(hit + 3, 0, 0, 16 * side * (n < 3))
        else:
            t.head(top - 1, -30 * much, 0, 50 * seed); t.head(hit, 4, 0, 62 * seed); t.head(hit + 3, -4, 0, 58 * seed)
        for s in 'RL':
            out, bend = pose[s]
            mine = 1 if (s == 'R') == (side < 0) else .35
            t.reach(s, top, out - 10 * mine, bend + (12 * mine if bend else 0), 26 * mine * much); t.reach(s, hit, out + 3, bend, -2); t.reach(s, hit + 3, out, bend, 1)
            if legs:
                t.foot(s, top, wide[s], down[s] - .06 * mine, .16 * mine * much); t.foot(s, hit, wide[s] + .02, down[s]); t.foot(s, hit + 3, wide[s], down[s])
    if 'arms' in rig.parts:
        t.key('arms', start, rot=(-34, 0, 0)); t.key('arms', start + 3, rot=(-8, 0, 0)); t.key('arms', start + 5, rot=(-40, 0, 0)); t.key('arms', flat, rot=(-14, 0, 0))
        for beat in GOLPES:
            t.key('arms', flat + beat - 1, rot=(-34, 0, 0)); t.key('arms', flat + beat + 1, rot=(-6, 0, 0)); t.key('arms', flat + beat + 4, rot=(-14, 0, 0))
    ends = [flat] + [flat + b + d for b in GOLPES for d in (1, 4)]
    t.settle(ends, only=t.trunk, sink=sink)
    # The loop closes.
    for curve in t.curves():
        curve.keyframe_points.insert(free_at - 1, curve.evaluate(flat))
    t.tremble('cuerpo', 'rotation_euler', 1, .9, flat, free_at - 1, 15, fade=2); t.tremble('cabeza', 'rotation_euler', 0, 1.6, flat, free_at - 1, 11, fade=2)

    # Lands in a heap and gets up.
    t.body(free_at, .10, -.52, (44, 0, 5 * seed)); t.body(free_at + 4, .05, -.44, (34, 0, -4 * seed)); t.body(free_at + 10, -.04, -.14, (20, 0, -3 * seed)); t.body(end, 0, 0)
    t.head(free_at, 18); t.head(free_at + 4, -14); t.head(free_at + 8, -6, 0, 12 * seed); t.head(free_at + 11, 4, 0, -12 * seed); t.head(end)
    for s, side in (('R', -1), ('L', 1)):
        t.arm(s, free_at, 50 if side == seed else 24, 14, 26); t.arm(s, free_at + 4, 46 if side == seed else 14, 12, 34); t.arm(s, free_at + 10, 14, 10, 18); t.arm(s, end, 0, 0, 0)
        if legs:
            step = side == seed
            t.key('pie.' + s, free_at, (side * .05, -.30 if step else .52, 0 if step else .08), (0 if step else 35, 0, 0))
            t.key('pie.' + s, free_at + 6, (side * .04, -.28 if step else .46, 0 if step else .06), (0 if step else 30, 0, 0)); t.key('pie.' + s, free_at + 13, (0, 0, .02), (0, 0, 0)); t.key('pie.' + s, end, (0, 0, 0), (0, 0, 0))
    if 'arms' in rig.parts:
        t.key('arms', free_at, rot=(-10, 0, 0)); t.key('arms', end, rot=(0, 0, 0))


def dress(t, last):
    """The robe of the mage follows its hips, and is pressed flat with it."""
    cloth = [p for p in ('skirt', 'skirt2', 'right-leg', 'left-leg') if p in t.rig.parts]
    bone, kept = t.rig.pose['cuerpo'], []
    for f in range(0, last + 1):
        bpy.context.scene.frame_set(f)
        kept.append((f, bone.location.copy(), bone.rotation_euler.to_matrix()))
    for curve in list(t.curves()):
        if any(f'"m.{p}"' in curve.data_path for p in cloth):
            for i in reversed(range(len(curve.keyframe_points))):
                curve.keyframe_points.remove(curve.keyframe_points[i], fast=True)
    for f, at, turn in kept:
        flat = 1 - abs(turn[2][2])
        for p in cloth:
            off = t.rig.object.data.bones['m.' + p].head_local - t.rig.hips
            moved = at + turn @ off - off
            low = max(.3, 1 + min(0, at.z) / t.L) if flat < .5 else 1
            t.key(p, f, tuple(moved / t.L), [math.degrees(a) for a in turn.to_euler('XYZ')], (1 + (1 - low) * .5, 1 + (1 - low) * .8, low), ease='LINEAR')


def sword(t, armed=True):
    """It follows the hand through the air, and against the wall it is pressed flat."""
    if not armed:
        t.key('excalibur', 0, scale=(.001, .001, .001))
        return
    grip = t.rig.pose[t.rig.tool].constraints['agarre']
    def held(frame, much):
        grip.influence = much
        grip.keyframe_insert('influence', frame=frame)
    held(0, 0)
    # A blade points ahead of the hand, and a staff goes through it.
    down = (90, 0) if armed == 'vara' else (0, 90)
    for start, turn in ((CHOCA, -28), (OTRA, 152)):
        flat, free_at = start + CONTACTO, start + CONTACTO + AGUANTE
        held(start, 0); held(start + 3, 1); held(free_at + 1, 1); held(free_at + 8, 0)
        t.key('herramienta', start, rot=(*down, turn - 14)); t.key('herramienta', flat, rot=(*down, turn)); t.key('herramienta', free_at - 1, rot=(*down, turn))
        for beat in GOLPES:
            t.key('herramienta', flat + beat - 1, rot=(down[0] - 9, down[1], turn + 4)); t.key('herramienta', flat + beat + 1, rot=(*down, turn))


def cuerpo(t, dance, options):
    """The whole timeline of one mob. @return what it has no poses for: only some can also end on their back"""
    kind = dance.__name__
    if kind in TENDIDOS:
        t.__class__ = Tendido
        for bone in ('cuerpo', 'cabeza', 'pie.R', 'pie.L', 'arms'):
            t.key(bone, 0, (0, 0, 0) if bone != 'arms' else None, (0, 0, 0))
        for limb in t.rig.limbs:
            if limb.hand:
                t.arm(limb.tag, 0, 0)
        fly(t, dance)
        stretched(t, CHOCA, 1, dance, 1)
        stretched(t, OTRA, -1, dance, -1)
        if kind == 'tunica':
            dress(t, OTRA + CONTACTO + AGUANTE + SUELTA)
        if kind == 'resiste':
            sword(t, **options)
        return None
    dance(t, **options)
    recut(t)
    fly(t, dance)
    quiet(t)
    return 'espalda'


# --- The caster and the slab ----------------------------------------------------------------------------------------

FILAS = 6
LEJOS = -5
TRAMOS = (('levanta', 14), ('aguanta', 20), ('baja', 18),
          ('lanza', 14), ('aprieta lanza', 20), ('suelta lanza', 10), ('alza', 14), ('aprieta alza', 20), ('suelta alza', 10), ('hunde', 14), ('aprieta hunde', 20), ('suelta hunde', 10))


def slab(rig):
    """Three columns of ground, hinged where the enemies are going to hit: the game repeats the one in the middle."""
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    rig.control('losa', (0, LEJOS, 0), None, 1)
    spots = {f'fila{r}.{s}': (x, LEJOS - r - .5, -.5, f'r{r}_{n}') for r in range(FILAS) for x, s, n in ((-1, 'izq', 'l'), (0, 'med', 'm'), (1, 'der', 'r'))}
    # Seen from the enemies, that look at it from here, the right hand is at -x.
    spots = {k: (-x, y, z, part) for k, (x, y, z, part) in spots.items()}
    for name, (x, y, z, part) in spots.items():
        rig.control(name, (x, y, z), 'losa', .3)
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    rig.pose['losa'].rotation_mode = 'XYZ'
    for name, (x, y, z, part) in spots.items():
        rig.pose[name].rotation_mode = 'XYZ'
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata([(x + p, y + q, z + r) for p in (-.5, .5) for q in (-.5, .5) for r in (-.5, .5)], [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
        for tone_name, tone in (('tierra', (.36, .25, .17, 1)), ('pasto', (.35, .55, .25, 1))):
            material = bpy.data.materials.get(tone_name) or bpy.data.materials.new(tone_name)
            material.diffuse_color = tone
            mesh.materials.append(material)
        mesh.polygons[5].material_index = 1
        cube = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(cube)
        cube.vertex_groups.new(name=name).add(range(8), 1, 'REPLACE')
        cube.parent = rig.object
        cube.modifiers.new('esqueleto', 'ARMATURE').object = rig.object
        rig.object.data.bones[name].use_deform = True
    return {'losa': 'slab', **{name: part for name, (x, y, z, part) in spots.items()}}


class Presion(Fall):
    """Places in pixels, angles in degrees. Forward is -y and the right hand is at -x."""

    def stand(self, *frames):
        for frame in frames:
            self.body(frame); self.head(frame)
            for s in 'RL':
                self.key('pie.' + s, frame, (0, 0, 0), (0, 0, 0)); self.arm(s, frame, 0, 0, 0)

    def row(self, r, frame, up=0., ahead=0., lean=0., spread=0., twist=0., **more):
        """One row of blocks. @param up out of the slab and @param ahead away from the hinge, in blocks @param lean in degrees @param spread of the sides"""
        for i, s in enumerate(('izq', 'med', 'der')):
            side = i - 1
            self.key(f'fila{r}.{s}', frame, (-side * spread * 16, -ahead * 16, up * 16 * (1 if side else .8)), (-lean, -side * lean * .4, twist * (side or .4)), **more)


def losa(t, at):
    up, hold, down = at['levanta'], at['aguanta'], at['baja']
    # Opens like a trapdoor that somebody kicks from below: slow while the ground still holds it, and then further than it should.
    for f, a in ((up, 0), (up + 1, -1.5), (up + 2, 2), (up + 4, 9), (up + 7, 47), (up + 9, 84), (up + 11, 101), (up + 13, 87), (up + 14, 90), (hold, 90), (hold + 5, 90.8), (hold + 10, 90), (hold + 15, 89.2), (hold + 20, 90),
                 (down, 90), (down + 2, 94), (down + 5, 74), (down + 8, 32), (down + 10, 0), (down + 12, 4.5), (down + 14, 0), (down + 15, 1.2), (down + 16, 0), (down + 18, 0)):
        t.key('losa', f, (0, 0, 0), (-a, 0, 0), ease='QUAD' if f == down + 8 else None, way='EASE_IN')
    loose = lambda r: dict(up=.03 + .10 * math.sin(r * 2.3) ** 2, ahead=.02 * r, lean=3.5 * math.sin(r * 1.9), spread=.03 + .02 * (r % 2), twist=3 * math.sin(r * 2.7))
    for r in range(FILAS):
        far = r / (FILAS - 1)
        t.row(r, up)
        # The ground shudders, and the end is left behind while the rest already goes up.
        t.row(r, up + 1, .05 * (r % 2)); t.row(r, up + 2, .02 + .06 * ((r + 1) % 2), lean=3 * (-1) ** r); t.row(r, up + 4, -.02 - .05 * far, lean=-4 * far)
        t.row(r, up + 7, -.12 * far - .02, .05 * far, -11 * far, .02); t.row(r, up + 10, -.05 * far, .08 * far, -4 * far, .05)
        t.row(r, up + 12, .10 + .16 * far, .06 * far, 10 * far, .05, 2)
        for f in (up + 14, hold, hold + 20, down):
            t.row(r, f, **loose(r))
        for k in (5, 10, 15):
            now, w = loose(r), math.sin(2 * math.pi * k / 20 + r * 1.3) - math.sin(r * 1.3)
            now['up'] += .02 * w; now['lean'] += 1.1 * w
            t.row(r, hold + k, **now)
        t.row(r, down + 5, .10 * far, .04 * far, 9 * far, .03); t.row(r, down + 9, .14 * far, .02, 5 * far, .02); t.row(r, down + 10, 0, 0, 0, 0)
        # The blow runs through it from the hinge to the end.
        late = far * 1.6
        t.row(r, down + 11.6 + late, .16 + .10 * (r % 2), 0, 5 * (-1) ** r, .02); t.row(r, down + 14 + late, 0, 0, 0, 0); t.row(r, down + 18)


def gesto(t, at):
    """The right hand decides where down is, and closes to press."""
    t.stand(0, at['baja'] + 18)
    go, press, free = at['lanza'], at['aprieta lanza'], at['suelta lanza']
    # Winds up over the shoulder and pushes the whole world away with the palm.
    t.stand(go)
    def feet(f, wide, step):
        t.key('pie.R', f, (-wide, step, 0), (0, 0, 0)); t.key('pie.L', f, (wide, -step, 0), (0, 0, 0))
    t.body(go + 3, -.6, -1.2, (-8, 0, -34)); t.head(go + 3, 4, 0, 30); t.arm('R', go + 3, 62, 34, 104); t.arm('L', go + 3, 64, -8, 30)
    t.body(go + 5, 0, -1.4, (2, 0, -22)); t.arm('R', go + 5, 84, 14, 70)
    t.body(go + 7, 1.1, -2.3, (13, 0, 27), ease='BACK', way='EASE_OUT'); t.head(go + 7, -8, 0, -24); t.arm('R', go + 7, 96, -6, 2); t.arm('L', go + 7, -26, 20, 40)
    feet(go + 2, .6, 0); feet(go + 6, 1.7, 3.0); feet(free + 2, 1.7, 3.0)
    def push(f, shake=0.):
        t.body(f, .9 + shake * .12, -2.1 + shake * .16, (10 + shake * 1.3, 0, 23 + shake * 2)); t.head(f, -6 - shake, 0, -21 - shake)
        t.arm('R', f, 91 + shake * 3, -5 + shake * 1.6, 12 + shake * 5); t.arm('L', f, -18 - shake * 2, 22 + shake, 46 + shake * 4)
    # The hand closes: from here on it crushes them.
    t.body(go + 10, .8, -1.9, (8, 0, 21)); t.arm('R', go + 10, 88, -3, 22); t.head(go + 10, -5, 0, -20); t.arm('L', go + 10, -16, 23, 50)
    press_all(t, push, go + 14, press, free)
    t.body(free + 4, .1, -.7, (0, 0, 8)); t.arm('R', free + 4, 52, 22, 24); t.arm('L', free + 4, -4, 12, 20); t.head(free + 4, 0, 0, -6); feet(free + 8, .2, .3)
    t.stand(free + 10)

    go, press, free = at['alza'], at['aprieta alza'], at['suelta alza']
    # Scoops them off the ground and holds them against the sky. Whoever does this is already looking up.
    t.stand(go)
    t.body(go + 3, .8, -4.2, (24, 0, -16)); t.head(go + 3, 4, 0, 12); t.arm('R', go + 3, 8, 16, 34); t.arm('L', go + 3, 28, 12, 40)
    t.body(go + 7, -.8, .2, (-13, 0, 14), ease='BACK', way='EASE_OUT'); t.head(go + 7, 26, 0, -8); t.arm('R', go + 7, 176, -4, 4); t.arm('L', go + 7, -22, 24, 26)
    feet(go + 3, 1.4, .8); feet(free + 2, 1.4, .8)
    def lift(f, shake=0.):
        t.body(f, -.5 + shake * .1, -.7 + shake * .2, (-9 + shake * 1.2, 0, 10 + shake * 1.6)); t.head(f, 24 - shake, 0, -7)
        t.arm('R', f, 168 + shake * 3, -3 + shake, 16 + shake * 5); t.arm('L', f, -14 - shake * 2, 24 + shake, 38 + shake * 4)
    t.body(go + 10, -.6, -.5, (-10, 0, 11)); t.arm('R', go + 10, 164, 0, 24)
    press_all(t, lift, go + 14, press, free)
    t.body(free + 4, 0, -.4, (0, 0, 3)); t.arm('R', free + 4, 80, 26, 20); t.arm('L', free + 4, -4, 12, 16); t.head(free + 4, -4)
    t.stand(free + 10)

    go, press, free = at['hunde'], at['aprieta hunde'], at['suelta hunde']
    # Brings the raised hand down to the ground.
    t.stand(go)
    t.body(go + 4, -.7, .2, (-14, 0, -12)); t.head(go + 4, 8, 0, 8); t.arm('R', go + 4, 172, 6, 40); t.arm('L', go + 4, 50, 14, 36)
    t.body(go + 7, .9, -5.6, (35, 0, 12), ease='BACK', way='EASE_OUT'); t.head(go + 7, -24, 0, -8); t.arm('R', go + 7, 40, 4, 0); t.arm('L', go + 7, -30, 26, 20)
    feet(go + 3, .4, 0); feet(go + 6, 1.8, 2.4); feet(free + 2, 1.8, 2.4)
    def sink(f, shake=0.):
        t.body(f, .8 + shake * .1, -5 + shake * .2, (31 + shake * 1.2, 0, 10 + shake * 1.5)); t.head(f, -20 - shake, 0, -7)
        t.arm('R', f, 36 + shake * 2.4, 5 + shake, 9 + shake * 4); t.arm('L', f, -22 - shake * 2, 26 + shake, 32 + shake * 4)
    t.body(go + 10, .8, -4.8, (29, 0, 9)); t.arm('R', go + 10, 34, 6, 14)
    press_all(t, sink, go + 14, press, free)
    t.body(free + 5, 0, -1.2, (6, 0, 2)); t.arm('R', free + 5, 18, 12, 14); t.arm('L', free + 5, -4, 12, 16); t.head(free + 5, -4)
    t.stand(free + 10)


def press_all(t, pose, *still):
    first, press, free = still
    for f in (first, press, press + 20, free):
        pose(f)
    for k, shake in ((2, .5), (4, -.5), (6, .8), (8, -.5), (10, 1), (12, -.7), (14, .5), (16, -.8), (18, .5)):
        pose(press + k, shake)


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    data = json.load(open(args[0]))
    if len(args) > 2:
        import construir
        last = OTRA + CONTACTO + AGUANTE + SUELTA
        marks = [('vuela', 1), ('vuela fin', 1 + GIRO)]
        for name, start in (('frente', CHOCA), ('espalda', OTRA)):
            marks += [(f'{name} choca', start), (f'{name} aguanta', start + CONTACTO), (f'{name} suelta', start + CONTACTO + AGUANTE)]
        construir.build(args[1], data, [] if args[2] == 'cuerpos' else args[2:], cuerpo, marks, last)
        sys.exit()
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start = 20, 0
    rig, _ = esqueletos.skeleton('player', 'player', bipedo, data)
    blocks = slab(rig)
    info = json.loads(rig.object['arcane'])
    info['mob'] = 'plunge'
    # The game copies these from the part they cover.
    info['fuera'] = [p for p in rig.parts if p in ('hat', 'ear', 'jacket', 'cloak') or p.endswith(('_sleeve', '_pants'))]
    info['raiz'], info['cadera'], info['bloques'] = 'raiz', 'cuerpo', blocks
    rig.object['arcane'] = json.dumps(info)
    at, frame = {}, 0
    for name, length in TRAMOS:
        at[name] = frame
        scene.timeline_markers.new(name, frame=frame)
        scene.timeline_markers.new(name + ' fin', frame=frame + length)
        frame += length + 3
    scene.frame_end = frame - 3
    t = Presion(rig, 1 / 16)
    losa(t, at)
    gesto(t, at)
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
