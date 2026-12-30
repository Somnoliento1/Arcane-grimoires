"""blender --background --python inversion.py -- mobs.json inversion-de-gravedad.blend

Inversión de Gravedad: the player tears the ground out from under an enemy, holds it up in the air and throws it back down.
The game puts together an island of any size with these pieces: every block at the rim moves like the one here that is on the
same side. Every stretch of the timeline is one animation, from the marker with its name to the one that ends in "fin".
The zombie is only there to be stood on.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Matrix

import esqueletos
from estructuras import Fall, bipedo
from rig import tidy_view

TRAMOS = (('levanta', 20), ('sostiene', 20), ('tira', 24), ('esquirla', 16))
# As in RaisedGround: how high it goes, in blocks, and the ticks in which it breaks loose, is all the way up, starts to fall and hits.
ALTO, SUELTA, ARRIBA, CAE, GOLPE = 5, 6, 18, 3, 8
VAIVEN, IMPULSO = .016, .05
LEJOS = -6                                  # where the island is, in front of the caster
SIDES = [(0, -1), (-1, -1), (-1, 0), (-1, 1), (0, 1), (1, 1), (1, 0), (1, -1)]      # from the front towards the right hand
UNDER = [(0, 0), (0, -1), (-1, 0), (0, 1), (1, 0)]
SHARDS = [(-.55, -.3), (.5, .1), (-.1, .55)]


def height(name, k):
    """Part of the way up, the same as RaisedGround.height."""
    if name == 'levanta':
        t = max(0, min(1, (k - SUELTA) / (ARRIBA - SUELTA)))
        return t * t * (3 - 2 * t)
    if name == 'sostiene':
        return 1 + VAIVEN * math.sin(2 * math.pi * k / 20)
    if name == 'tira':
        if k < CAE:
            return 1 + IMPULSO * math.sin(math.pi / 2 * k / CAE)
        return max(0, (1 + IMPULSO) * (1 - ((k - CAE) / (GOLPE - CAE)) ** 2))
    return 1


def pieces(rig):
    """The ground under the enemy: nine blocks, five more below and one at the bottom."""
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    rig.control('isla', (0, LEJOS, 0), None, .8)
    spots = {'centro': ((0, LEJOS, -.5), 1, 'center')}
    for i, (x, y) in enumerate(SIDES):
        spots[f'borde.{i}'] = ((x, LEJOS + y, -.5), 1, f'edge_{i}')
    for i, (x, y) in enumerate(UNDER):
        spots[f'bajo.{i}'] = ((x * .9, LEJOS + y * .9, -1.5), .96, f'under_{i}')
    spots['punta'] = ((0, LEJOS, -2.4), .8, 'tip')
    for i, (x, y) in enumerate(SHARDS):
        spots[f'esquirla.{i}'] = ((x, LEJOS + y, -.3), .2, f'shard_{i}')
    for name, (at, size, part) in spots.items():
        rig.control(name, at, 'isla', .3)
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    rig.pose['isla'].rotation_mode = 'XYZ'
    for name, ((x, y, z), size, part) in spots.items():
        rig.pose[name].rotation_mode = 'XYZ'
        h, tall = size / 2, 2.1 if part.startswith('shard') else 1
        mesh = bpy.data.meshes.new(name)
        corners = [(x + p, y + q, z + r * tall) for p in (-h, h) for q in (-h, h) for r in (-h, h)]
        mesh.from_pydata(corners, [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
        for tone_name, tone in (('tierra', (.36, .25, .17, 1)), ('pasto', (.35, .55, .25, 1))):
            material = bpy.data.materials.get(tone_name) or bpy.data.materials.new(tone_name)
            material.diffuse_color = tone
            mesh.materials.append(material)
        if part == 'center' or part.startswith('edge'):
            mesh.polygons[5].material_index = 1
        cube = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(cube)
        cube.vertex_groups.new(name=name).add(range(8), 1, 'REPLACE')
        cube.parent = rig.object
        cube.modifiers.new('esqueleto', 'ARMATURE').object = rig.object
        rig.object.data.bones[name].use_deform = True
    info = json.loads(rig.object['arcane'])
    info['mob'] = 'inversion'
    # The game copies these from the part they cover.
    info['fuera'] = [p for p in rig.parts if p in ('hat', 'ear', 'jacket', 'cloak') or p.endswith(('_sleeve', '_pants'))]
    info['raiz'], info['cadera'] = 'raiz', 'cuerpo'
    info['bloques'] = {'isla': 'island', **{name: part for name, (at, size, part) in spots.items()}}
    rig.object['arcane'] = json.dumps(info)


class Inversion(Fall):
    """Places in pixels, angles in degrees. Forward is -y and the right hand is at -x."""

    def feet(self, frame, wide=0., step=0., heel=0.):
        self.key('pie.R', frame, (-wide, -step, heel), (0, 0, 0))
        self.key('pie.L', frame, (wide, step, heel), (0, 0, 0))

    def stand(self, *frames):
        for frame in frames:
            self.body(frame); self.head(frame); self.feet(frame)
            for s in 'RL':
                self.arm(s, frame, 0, 0, 0)

    def strain(self, frame, shake=0.):
        """Holds up the ground: both hands under it, and the back against the weight."""
        shake *= 1.9
        self.body(frame, .3 + shake * .1, -1.1 + shake * .22, (-7 + shake * 1.4, 0, shake * 1.6)); self.head(frame, 1 - shake, 0, -shake * 1.4)
        self.feet(frame, 1.5, -1)
        self.arm('R', frame, 96 + shake * 2.6, -16 + shake, 34 - shake * 5); self.arm('L', frame, 102 - shake * 2.2, -18 - shake, 28 + shake * 5)

    def rim(self, i, frame, out=0., up=0., lean=0., turn=0., ease=None, way='AUTO'):
        """@param out and up in blocks. @param lean inwards, in degrees"""
        x, y = SIDES[i]
        far = math.hypot(x, y)
        x, y = x / far, y / far
        # Leans around the line that joins it to its neighbours.
        self.key(f'borde.{i}', frame, (x * out * 16, y * out * 16, up * 16), (-y * lean, x * lean, turn), ease=ease, way=way)


def dance(t):
    at, frame = {}, 0
    scene = bpy.context.scene
    for name, length in TRAMOS:
        at[name] = frame
        scene.timeline_markers.new(name, frame=frame)
        scene.timeline_markers.new(name + ' fin', frame=frame + length)
        frame += length + 3
    scene.frame_end = frame - 3
    long = dict(TRAMOS)

    # --- The island as a whole ---
    lean = {'levanta': {0: (0, 0), 6: (0, 0), 9: (-6, 4), 13: (4, -5), 17: (-2, 2), 20: (0, 0)},
            'sostiene': {0: (0, 0), 5: (1.4, -1), 10: (0, 1.4), 15: (-1.4, 0), 20: (0, 0)},
            'tira': {0: (0, 0), 3: (2, -2), 6: (-3, 3), 8: (0, 0), 24: (0, 0)}, 'esquirla': {0: (0, 0), 16: (0, 0)}}
    for name, length in TRAMOS:
        for k in range(length + 1):
            t.key('isla', at[name] + k, (0, 0, height(name, k) * ALTO * 16), ease='LINEAR')
        for k, (x, y) in lean[name].items():
            t.key('isla', at[name] + k, rot=(x, y, 0))

    # --- Its pieces ---
    up, hold, down, fly = (at[n] for n in ('levanta', 'sostiene', 'tira', 'esquirla'))
    # The rim curls up around the enemy.
    bowl = lambda i: dict(out=-.02, up=.17 + .07 * math.sin(i * 2.4), lean=11 + 4 * math.sin(i * 1.7), turn=2.5 * math.sin(i * 3.1))
    for i in range(8):
        odd = i % 2
        t.rim(i, up)
        # The ground shudders, first on one side and then on the other.
        t.rim(i, up + 2, .01, .03 + .04 * odd, -3 + 5 * odd); t.rim(i, up + 4, .02, .09 - .05 * odd, 4 - 7 * odd); t.rim(i, up + 6, .02, .05 + .05 * odd, -2)
        # Its own weight holds it back at first, and then carries it further than the rest.
        t.rim(i, up + 10 + odd, .05, -.24, -11, 2); t.rim(i, up + 15, .0, .12, 5); t.rim(i, up + 18, -.05, .3 + .05 * odd, 18, 3 * math.sin(i * 3.1))
        for f in (up + 20, hold, hold + 20, down, fly, fly + 16):
            t.rim(i, f, **bowl(i))
        for k in (5, 10, 15):
            now, w = bowl(i), math.sin(2 * math.pi * k / 20 + i * 1.3) - math.sin(i * 1.3)
            t.rim(i, hold + k, now['out'], now['up'] + .035 * w, now['lean'] + 1.8 * w, now['turn'])
        t.rim(i, down + 3, -.03, .1, 8)
        # It falls faster than its rim, and the blow makes it jump.
        t.rim(i, down + 7, .03, .34, 16); t.rim(i, down + 8, .02, .0, 0)
        t.rim(i, down + 11 + odd, .06, .3 + .08 * odd, -13 + 3 * odd, 4 * math.sin(i * 3.1)); t.rim(i, down + 15 + odd, .02, 0, 0)
        t.rim(i, down + 17 + odd, .01, .06, -3); t.rim(i, down + 20, 0, 0, 0); t.rim(i, down + 24)
    calm = (0, 0, 0)
    t.key('centro', up, calm, calm)
    t.key('centro', up + 3, (0, 0, .5), (1.5, 0, 0)); t.key('centro', up + 5, (0, 0, .2), (-1.5, 1, 0))
    for f in (up + 8, up + 20, hold, hold + 20, down, down + 8, fly, fly + 16):
        t.key('centro', f, calm, calm)
    t.key('centro', down + 11, (0, 0, 2.4), (2, 1, 0)); t.key('centro', down + 14, calm, calm); t.key('centro', down + 24, calm, calm)
    for i, (x, y) in enumerate([*UNDER, (0, 0)]):
        name, deep = (f'bajo.{i}', 1) if i < 5 else ('punta', 2)
        loose = 1.2 * deep + .5 * (i % 2)
        hang = lambda k=0.: ((x * .5, y * .5, -loose - .5 * math.sin(2 * math.pi * (k + i * .21)) + .5 * math.sin(2 * math.pi * i * .21)),
                             (3 * deep * (math.sin(2 * math.pi * (k + i * .33)) - math.sin(2 * math.pi * i * .33)) - 4 * y, 4 * x, 0))
        t.key(name, up, calm, calm); t.key(name, up + 6, calm, calm)
        t.key(name, up + 10 + deep, (x * 1.5, y * 1.5, -3.4 * deep), (-12 * y, 12 * x, 4 * deep)); t.key(name, up + 17, (0, 0, .4), (4 * y, -4 * x, 0))
        for f in (up + 20, hold, hold + 20, down, fly, fly + 16):
            t.key(name, f, *hang())
        for k in (5, 10, 15):
            t.key(name, hold + k, *hang(k / 20))
        t.key(name, down + 6, (0, 0, 2 * deep), calm); t.key(name, down + 8, calm, calm); t.key(name, down + 24, calm, calm)

    # --- What it shoots at the enemy. The game sends out as many as it takes. ---
    for i in range(len(SHARDS)):
        name, tall, d = f'esquirla.{i}', (3.6, 3.1, 4.1)[i], i * 1.
        hidden = ((0, 0, 0), (0, 0, 0))
        for f in (up, hold, down, fly):
            t.key(name, f, *hidden)
        turn = (170, -140, 200)[i]
        t.key(name, fly + 1, (0, 0, -1.5), calm)
        t.key(name, fly + 3, (0, 0, tall * 6), (6, -5, turn * .3), ease='LINEAR')
        t.key(name, fly + 5, (.2, .1, tall * 10.5), (12, -9, turn * .55)); t.key(name, fly + 8, (.6, .4, tall * 14), (30, -20, turn * .8))
        t.key(name, fly + 12, (1.2, .7, tall * 16), (75, -40, turn)); t.key(name, fly + 16, (1.8, 1, tall * 15.4), (140, -70, turn * 1.2))

    # --- The caster ---
    t.stand(up)
    # Digs the hands in, pulls until it gives, and heaves it over the head.
    t.body(up + 2, .3, -2.6, (17, 0, 0)); t.body(up + 5, .9, -6.4, (37, 0, 0)); t.body(up + 6, .9, -6, (34, 2, 2)); t.body(up + 7, .9, -6.2, (36, -2, -2))
    t.body(up + 10, .5, -3.6, (15, 0, 0)); t.body(up + 14, -.4, -.2, (-10, 0, 0)); t.body(up + 17, -.5, -.3, (-13, 0, 0))
    t.head(up + 2, -8); t.head(up + 5, -27); t.head(up + 7, -24); t.head(up + 10, -18); t.head(up + 14, -6); t.head(up + 17, -4)
    t.feet(up + 4, 1.5, -1); t.feet(up + 14, 1.5, -1)
    for s in 'RL':
        t.arm(s, up + 2, 24, 10, 18); t.arm(s, up + 5, 54, 6, 4); t.arm(s, up + 6, 50, 7, 10); t.arm(s, up + 7, 53, 6, 5)
        t.arm(s, up + 10, 70, 2, 26); t.arm(s, up + 14, 134, -22, 18); t.arm(s, up + 17, 124, -20, 24)
    for f in (up + 20, hold, hold + 20, down, fly, fly + 16):
        t.strain(f)
    for k, shake in ((2, .5), (4, -.6), (6, .8), (8, -.4), (10, .9), (12, -.8), (14, .5), (16, -.7), (18, .6)):
        t.strain(hold + k, shake)
    # Lifts it a little more to throw it down with both hands.
    t.body(down + 3, -.6, .5, (-19, 0, 0)); t.body(down + 6, .3, -2.6, (20, 0, 0)); t.body(down + 8, .9, -5.4, (45, 0, 0)); t.body(down + 10, .9, -5, (42, 0, 0))
    t.body(down + 13, .7, -4.2, (35, 0, 0)); t.body(down + 18, .1, -.8, (6, 0, 0))
    t.head(down + 3, 8); t.head(down + 6, -10); t.head(down + 8, -30); t.head(down + 13, -26); t.head(down + 18, -4)
    t.feet(down + 3, 1.5, -1, .4); t.feet(down + 6, 1.8, -1.4); t.feet(down + 13, 1.8, -1.4); t.feet(down + 19, .4, -.3)
    for s in 'RL':
        t.arm(s, down + 3, 168, -24, 22); t.arm(s, down + 6, 108, -4, 6); t.arm(s, down + 8, 34, 9, 6); t.arm(s, down + 10, 28, 11, 10)
        t.arm(s, down + 13, 32, 12, 14); t.arm(s, down + 18, 8, 6, 8)
    t.stand(down + 21, down + 24)


def passenger(rig, data):
    """A zombie on top, which is not exported."""
    zombie, unit = esqueletos.skeleton('zombie', 'zombie', bipedo, data)
    thing = zombie.object
    del thing['arcane']
    bpy.context.view_layer.update()
    thing.parent, thing.parent_type, thing.parent_bone = rig.object, 'BONE', 'isla'
    bone = rig.object.data.bones['isla']
    tail = rig.object.matrix_world @ bone.matrix_local @ Matrix.Translation((0, bone.length, 0))
    thing.matrix_parent_inverse = tail.inverted()
    thing.matrix_basis = Matrix.Translation((0, LEJOS, 0)) @ Matrix.Rotation(math.pi, 4, 'Z')
    t, start = Fall(zombie, 1 / 16), {n: sum(l + 3 for _, l in TRAMOS[:i]) for i, (n, l) in enumerate(TRAMOS)}
    def arms(frame, swing, out=3, bend=6):
        for s in 'RL':
            t.arm(s, frame, swing, out, bend)
    def calm(frame, x=0):
        t.body(frame, 0, 0, (x, 0, 0)); t.head(frame); arms(frame, 86)
    up, hold, down = start['levanta'], start['sostiene'], start['tira']
    t.still('pie.R', 'pie.L')
    calm(up); calm(up + 5); t.body(up + 9, .6, -3.6, (16, 0, 4)); t.head(up + 9, 12); arms(up + 9, 54, 22, 20); t.body(up + 15, -.4, 0, (-7, 0, -3)); arms(up + 15, 70, 34, 10)
    calm(up + 20); calm(hold)
    for k in (3, 9, 15):
        t.body(hold + k, -.4, -.6, (-9, 0, 6 if k == 9 else -6)); t.head(hold + k, -12, 0, 8 if k == 9 else -8); arms(hold + k, 72, 22, 14); calm(hold + k + 3)
    calm(hold + 20); calm(down); t.body(down + 6, 0, 1.6, (-8, 0, 0)); arms(down + 6, 150, 26, 6)
    t.body(down + 9, .8, -6.6, (44, 0, 0)); t.head(down + 9, 26); arms(down + 9, 40, 20, 8)
    t.body(down + 14, .8, -6, (40, 0, 0)); arms(down + 14, 46, 18, 12); calm(down + 24); calm(start['esquirla']); calm(start['esquirla'] + 16)


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    data = json.load(open(args[0]))
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start = 20, 0
    rig, _ = esqueletos.skeleton('player', 'player', bipedo, data)
    pieces(rig)
    dance(Inversion(rig, 1 / 16))
    passenger(rig, data)
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
