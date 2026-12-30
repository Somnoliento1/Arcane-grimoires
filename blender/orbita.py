"""blender --background --python orbita.py -- mobs.json orbita-defensiva.blend

Órbita Defensiva: the player tears six blocks out of the ground and makes them go around. Every stretch of the timeline is
one animation, from the marker with its name to the one that ends in "fin". The ones that repeat start and end alike.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy

import esqueletos
from estructuras import Fall, bipedo
from rig import tidy_view

TRAMOS = (('arranca', 28), ('gira', 48), ('tiembla', 12), ('lanza', 12), ('cubre', 10))
# As in StoneOrbit: how many, how far from the middle and how high, in blocks, and how much they turn per tick.
PIEDRAS, RADIO, ALTO, GIRO = 6, 1.55, 1.05, .13
SIZES = (.5, .42, .47, .53, .4, .45)
ORIGEN = 1.95                               # how far from the middle they come out
VUELTA = 2 * math.pi / PIEDRAS * 2          # what they have turned when they are all in place


def ring(rig):
    """Six cubes around a bone that turns. Stone 0 starts in front, and the rest follow towards the right hand."""
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    rig.control('giro', (0, 0, ALTO), None, .5)
    spots = []
    for i in range(PIEDRAS):
        a = 2 * math.pi * i / PIEDRAS
        spots.append((-math.sin(a) * RADIO, -math.cos(a) * RADIO, ALTO))
        rig.control(f'bloque.{i}', spots[i], 'giro', .3)
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    rig.pose['giro'].rotation_mode = 'XYZ'
    for i, (x, y, z) in enumerate(spots):
        name, h = f'bloque.{i}', SIZES[i] / 2
        rig.pose[name].rotation_mode = 'XYZ'
        mesh = bpy.data.meshes.new(name)
        corners = [(x + p, y + q, z + r) for p in (-h, h) for q in (-h, h) for r in (-h, h)]
        mesh.from_pydata(corners, [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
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
    info = json.loads(rig.object['arcane'])
    info['mob'] = 'orbita'
    # The game copies these from the part they cover.
    info['fuera'] = [p for p in rig.parts if p in ('hat', 'ear', 'jacket', 'cloak') or p.endswith(('_sleeve', '_pants'))]
    info['raiz'] = 'raiz'
    info['cadera'] = 'cuerpo'
    info['bloques'] = {'giro': 'ring', **{f'bloque.{i}': f'stone_{i}' for i in range(PIEDRAS)}}
    rig.object['arcane'] = json.dumps(info)


class Orbita(Fall):
    """Places in pixels, angles in degrees. Forward is -y and the right hand is at -x."""

    def stone(self, i, frame, out=0., up=0., rot=(0, 0, 0), ease=None, way='AUTO'):
        """@param out and up away from its place in the ring, in blocks"""
        a = 2 * math.pi * i / PIEDRAS
        self.key(f'bloque.{i}', frame, (-math.sin(a) * out * 16, -math.cos(a) * out * 16, up * 16), rot, ease=ease, way=way)

    def spin(self, frame, angle): self.key('giro', frame, rot=(0, 0, -math.degrees(angle)), ease='LINEAR')

    def feet(self, frame, wide=0., step=0.):
        self.key('pie.R', frame, (-wide, -step, 0), (0, 0, 0))
        self.key('pie.L', frame, (wide, step, 0), (0, 0, 0))

    def stand(self, *frames):
        for frame in frames:
            self.body(frame); self.head(frame); self.feet(frame)
            for s in 'RL':
                self.arm(s, frame, 0, 0, 0)


def turned(frame):
    """How much the ring has turned: it starts still and ends at the pace that it keeps."""
    length = TRAMOS[0][1]
    t = frame / length
    rest = GIRO * length
    # Hermite from 0 (still) to VUELTA (at the final pace).
    return VUELTA * (3 * t * t - 2 * t ** 3) + rest * (t ** 3 - t * t)


def drift(i, turn):
    """Where a stone floats while it goes around, for a turn of the loop from 0 to 1."""
    w = lambda size, ahead=0., times=1: size * math.sin(2 * math.pi * (turn * times + ahead))
    p = i * .37
    way = 1 if i % 2 else -1
    return dict(out=w(.05, p + .2), up=w(.07, p), rot=(way * 360 * turn + 24 * i, w(16, p + .1), way * (20 + 50 * i)))


def dance(t):
    at, frame = {}, 0
    for name, length in TRAMOS:
        at[name] = frame
        bpy.context.scene.timeline_markers.new(name, frame=frame)
        bpy.context.scene.timeline_markers.new(name + ' fin', frame=frame + length)
        frame += length + 3
    bpy.context.scene.frame_end = frame - 3
    long = dict(TRAMOS)

    # --- The stones ---
    f = at['arranca']
    for k in range(0, long['arranca'] + 1, 2):
        t.spin(f + k, turned(k))
    for i in range(PIEDRAS):
        d, home = i * .8, drift(i, 0)
        x, y, z = home['rot']
        under, wide = -ALTO - SIZES[i] / 2 - .04, ORIGEN - RADIO
        t.stone(i, f, wide, under)
        t.stone(i, f + 4, wide, under)
        # The ground holds on to it for a moment, then lets go.
        t.stone(i, f + 5 + d, wide, under + .1, (5, -4, 0)); t.stone(i, f + 6.5 + d, wide, under + .07, (-5, 5, 2))
        t.stone(i, f + 8 + d, wide + .03, under + .16, (8, 4, -3)); t.stone(i, f + 9 + d, wide + .05, under + .34, (6, -6, -2))
        t.stone(i, f + 14 + d, wide + .16, .34, (x * .3 + 14, y * .5 - 10, z * .3))
        t.stone(i, f + 19 + d, -.09, -.08, (x * .75, y * .8 + 6, z * .8))
        t.stone(i, f + 28, **home)

        for name, steps in (('gira', 12), ('tiembla', 12)):
            for k in range(steps + 1):
                turn = k / steps
                now = drift(i, turn if name == 'gira' else 0)
                if name == 'tiembla':
                    # The gravity that holds them gives in: they sag and jerk.
                    w = lambda size, ahead=0., times=1: size * math.sin(2 * math.pi * (turn * times + ahead + i * .23))
                    now = dict(out=now['out'] + w(.05, .1, 3), up=now['up'] - .12 + w(.07, 0, 2) + w(.03, .3, 5),
                               rot=[a + b for a, b in zip(now['rot'], (w(14, .1, 2), w(12, .4, 3), w(8, .2, 2)))])
                t.stone(i, at[name] + round(long[name] * turn), **now)
        for name in ('lanza', 'cubre'):
            for k in (0, long[name]):
                t.stone(i, at[name] + k, **home)
    end = turned(long['arranca'])
    for name in ('gira', 'tiembla', 'lanza', 'cubre'):
        t.spin(at[name], end); t.spin(at[name] + long[name], end + GIRO * long[name])

    # --- The caster ---
    t.stand(f, f + 28, *(at[n] + k for n in ('gira', 'tiembla') for k in (0, long[n])))
    # Grabs hold of the ground without touching it, strains, and heaves it up.
    t.body(f + 3, .3, -3.4, (15, 0, 0)); t.body(f + 6, .9, -6.2, (31, 2, -3)); t.body(f + 8, .8, -5.9, (28, -2, 2)); t.body(f + 10, .3, -2.4, (8, 0, 0))
    t.body(f + 13, -.6, .3, (-13, 0, 0)); t.body(f + 16, -.5, -.6, (-10, 0, 10)); t.body(f + 20, .1, -1.6, (3, 0, -24)); t.body(f + 24, .1, -.8, (2, 0, 7))
    t.head(f + 3, 4); t.head(f + 6, -14); t.head(f + 8, -8); t.head(f + 13, -16); t.head(f + 16, -10, 0, -8); t.head(f + 20, 2, 0, 18); t.head(f + 24, 0, 0, -5)
    t.feet(f + 4, 1.6, 1); t.feet(f + 20, 1.6, 1); t.feet(f + 24, .8, .4)
    for s in 'RL':
        a = s == 'R'
        t.arm(s, f + 3, 20, 20, 24); t.arm(s, f + 6, 44, 26, 8); t.arm(s, f + 8, 40, 32, 16); t.arm(s, f + 10, 66, 14, 46)
        t.arm(s, f + 13, 146, -24, 24); t.arm(s, f + 16, 160, -40, 10)
        # Both arms sweep towards the same side, and that sets the ring going.
        t.arm(s, f + 20, 34 if a else 72, 74 if a else 20, 14); t.arm(s, f + 24, 10 if a else 26, 40 if a else 26, 20)

    # Throws with the right hand. The game mirrors it for the other one. The block leaves on the frame of LANZA.
    f = at['lanza']
    t.stand(f, f + 12)
    t.body(f + 2, .5, -1.1, (-7, 0, -28)); t.body(f + 4, -.4, -1.7, (14, 0, 26)); t.body(f + 7, -.2, -1.3, (12, 0, 21))
    t.head(f + 2, 5, 0, 22); t.head(f + 4, -10, 0, -20); t.head(f + 7, -8, 0, -16)
    t.feet(f + 2, .6, -1.8); t.feet(f + 7, .6, -1.8)
    t.arm('R', f + 2, 118, -52, 82); t.arm('R', f + 4, 98, 4, 4); t.arm('R', f + 7, 76, 6, 8)
    t.arm('L', f + 2, 66, 8, 30); t.arm('L', f + 4, -26, 22, 36); t.arm('L', f + 7, -18, 20, 30)

    # Braces while a block takes the hit.
    f = at['cubre']
    t.stand(f, f + 10)
    t.body(f + 2, .9, -2.2, (-6, 0, -18)); t.body(f + 5, .6, -1.7, (1, 0, -14))
    t.head(f + 2, 14, 0, 14); t.head(f + 5, 7, 0, 11)
    t.feet(f + 2, .8, -1.2); t.feet(f + 5, .8, -1.2)
    t.arm('L', f + 2, 98, -26, 74); t.arm('L', f + 5, 88, -22, 66); t.arm('R', f + 2, -20, 26, 40); t.arm('R', f + 5, -12, 20, 34)


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    data = json.load(open(args[0]))
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start = 20, 0
    rig, _ = esqueletos.skeleton('player', 'player', bipedo, data)
    ring(rig)
    dance(Orbita(rig, 1 / 16))
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
