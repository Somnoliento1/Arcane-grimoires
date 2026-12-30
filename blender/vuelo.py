"""blender --background --python vuelo.py -- mobs.json vuelo-gravitacional.blend

Vuelo Gravitacional: the player over two blocks that carry the feet like lifts. Every stretch of the timeline is one
animation, from the marker with its name to the one that ends in "fin". The ones that repeat start and end alike.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Matrix, Vector

import esqueletos
from estructuras import Fall, bipedo
from rig import tidy_view

SIZE, STANCE = .47, .262                # edge of a block, and how far each one is from the middle
TRAMOS = (('despega', 18), ('quieto', 48), ('avanza', 32), ('retrocede', 32), ('costado', 32), ('sube', 16), ('baja', 24),
          ('tiembla', 12), ('cae', 24), ('aterriza', 12), ('desciende', 48), ('posa', 16))


def blocks(rig):
    """A bone and a cube under each foot. The foot belongs to its block."""
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    for s, side in (('R', -1), ('L', 1)):
        rig.control('bloque.' + s, (side * STANCE, 0, -SIZE / 2), 'raiz', .3)
        rig.edit['pie.' + s].parent = rig.edit['bloque.' + s]
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    h = SIZE / 2
    for s, side in (('R', -1), ('L', 1)):
        rig.pose['bloque.' + s].rotation_mode = 'XYZ'
        mesh = bpy.data.meshes.new('bloque.' + s)
        corners = [(side * STANCE + x, y, -h + z) for x in (-h, h) for y in (-h, h) for z in (-h, h)]
        mesh.from_pydata(corners, [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
        for name, tone in (('tierra', (.36, .25, .17, 1)), ('pasto', (.35, .55, .25, 1))):
            material = bpy.data.materials.get(name) or bpy.data.materials.new(name)
            material.diffuse_color = tone
            mesh.materials.append(material)
        mesh.polygons[5].material_index = 1
        cube = bpy.data.objects.new('bloque.' + s, mesh)
        bpy.context.scene.collection.objects.link(cube)
        cube.vertex_groups.new(name='bloque.' + s).add(range(8), 1, 'REPLACE')
        cube.parent = rig.object
        cube.modifiers.new('esqueleto', 'ARMATURE').object = rig.object
        rig.object.data.bones['bloque.' + s].use_deform = True
    info = json.loads(rig.object['arcane'])
    info['mob'] = 'vuelo'
    # The game copies these from the part they cover.
    info['fuera'] = [p for p in rig.parts if p in ('hat', 'ear', 'jacket', 'cloak') or p.endswith(('_sleeve', '_pants'))]
    info['raiz'] = 'raiz'
    info['cadera'] = 'cuerpo'
    info['bloques'] = {'bloque.R': 'right_block', 'bloque.L': 'left_block'}
    rig.object['arcane'] = json.dumps(info)


class Vuelo(Fall):
    """Places in pixels, angles in degrees. Forward is -y and the right hand is at -x."""

    def foot(self, s, frame, z=0, y=0, x=0, rot=(0, 0, 0), step=(0, 0, 0)):
        """@param step the foot itself, away from the middle of its block"""
        side = -1 if s == 'R' else 1
        self.key('bloque.' + s, frame, (x, y, z), rot)
        self.key('pie.' + s, frame, (side * (STANCE * 16 - 1.9) + step[0], step[1], step[2]), (0, 0, 0))

    def lean(self, frame, x=0, y=0): self.key('raiz', frame, (0, 0, 0), (x, y, 0))

    def wave(self, start, length, pose, steps=8):
        """@param pose what to do on one frame, given a function that goes up and down once per turn"""
        for i in range(steps + 1):
            turn = i / steps
            pose(start + round(length * turn), lambda size, ahead=0., times=1: size * math.sin(2 * math.pi * (turn * times + ahead)))


def fly(t):
    at, frame = {}, 0
    for name, length in TRAMOS:
        at[name] = frame
        bpy.context.scene.timeline_markers.new(name, frame=frame)
        bpy.context.scene.timeline_markers.new(name + ' fin', frame=frame + length)
        frame += length + 3
    bpy.context.scene.frame_end = frame - 3

    def quieto(f, w):
        t.lean(f, 1 + w(1, .1), w(1.2, .3))
        t.body(f, .2, -1.9 + w(.45, .55), (5 + w(1.6, .05), w(2, .3), -10 + w(1.5, .2)), x=w(.4, .25))
        t.head(f, -4 + w(1.6, .4), w(-1.5, .3), 9 + w(1.5, .7))
        t.foot('R', f, w(.6), 1.5 + w(.3, .2), 0, (w(3, .15), w(3, .3), 4 + w(2, .1)))
        t.foot('L', f, w(.6, .45), -1.5 + w(.3, .6), 0, (w(3, .6), w(3, .8), -3 + w(2, .5)))
        t.arm('R', f, 6 + w(5, .1), 17 + w(4, .85), 20 + w(5, 0)); t.arm('L', f, 12 + w(5, .55), 20 + w(4, .3), 26 + w(5, .45))

    def avanza(f, w):
        t.lean(f, 18 + w(.8), w(1.4, .3))
        t.body(f, -.3, -3.1 + w(.35, .5), (9 + w(1.4, .1), w(2, .25), -15 + w(1.5, .2)), x=w(.3, .25))
        t.head(f, -23 + w(1.4, .5), 0, 14 + w(1, .4))
        t.foot('R', f, -.3 + w(.45), 2.6 + w(.35, .3), .2, (-6 + w(3, .2), w(3, .4), 5))
        t.foot('L', f, .4 + w(.45, .4), -2.6 + w(.35, .7), -.2, (-6 + w(3, .7), w(3, .9), -4))
        # The arms are left behind and flap in the wind.
        t.arm('R', f, -30 + w(5, .1), 20 + w(4, 0, 2), 14 + w(7, .15, 2)); t.arm('L', f, -22 + w(5, .4), 24 + w(4, .4, 2), 18 + w(7, .55, 2))

    def retrocede(f, w):
        t.lean(f, -13 + w(.8), w(1.4, .3))
        t.body(f, 1.1, -3.4 + w(.35, .5), (17 + w(1.4, .1), w(2, .25), -7), x=w(.3, .25))
        t.head(f, 3 + w(1.4, .5), 0, 7)
        t.foot('R', f, w(.45), 1.9, .1, (7 + w(3, .2), w(3, .4), 3)); t.foot('L', f, w(.45, .4), -1.9, -.1, (7 + w(3, .7), w(3, .9), -3))
        t.arm('R', f, 40 + w(5, .1), 14 + w(4, .8), 26 + w(6, .15)); t.arm('L', f, 48 + w(5, .5), 18 + w(4, .3), 30 + w(6, .6))

    def costado(f, w):
        """Towards the right hand. The game mirrors it for the other side."""
        t.lean(f, 2, -16 + w(1))
        t.body(f, .2, -3 + w(.35, .5), (6 + w(1.4, .1), 7 + w(1.6, .25), -8), x=.7 + w(.3, .25))
        t.head(f, -5 + w(1.4, .5), 7, 5)
        t.foot('R', f, -.9 + w(.4), 1.6, -.5, (w(3, .2), -5 + w(3, .4), 6)); t.foot('L', f, .9 + w(.4, .4), -1.6, .4, (w(3, .7), -5 + w(3, .9), 2))
        t.arm('R', f, 14 + w(4, .1), 10 + w(3, .8), 36 + w(5, .15)); t.arm('L', f, 6 + w(5, .5), 54 + w(6, .3), 16 + w(6, .6))

    def sube(f, w):
        """Like two pistons: one block pushes while the other one gets ready."""
        punch = lambda ahead: w(2.9, ahead) + w(.7, ahead * 2 + .1, 2)
        t.lean(f, 3, w(1.6, .02))
        t.body(f, -.1, -3.9 + w(.45, .1, 2), (7 + w(2, .15, 2), w(4, .05), -6 + w(5, .1)), x=w(.8, .02) * -1)
        t.head(f, -15 + w(2, .35, 2), w(-3, .1), 6 + w(-4, .15))
        t.foot('R', f, punch(0), 1.3, 0, (w(3, .3), w(-3, .1), 3)); t.foot('L', f, punch(.5), -1.3, 0, (w(3, .8), w(-3, .1), -3))
        t.arm('R', f, 4 + w(-14, .05), 14 + w(3, .2, 2), 34 + w(9, .1)); t.arm('L', f, 4 + w(14, .05), 14 + w(3, .2, 2), 34 + w(-9, .1))

    def baja(f, w):
        t.lean(f, w(1.5, .2), w(2, .45))
        t.body(f, .2, -1.2 + w(.3, .3), (-2 + w(1.6, .1), w(3, .4), -5), x=w(.4, .4))
        t.head(f, 17 + w(2, .5), w(-2, .4), 5)
        t.foot('R', f, -.3 + w(.6, .1), 1.2, .3, (w(6, .2), w(5, .4), 5 + w(3, .3))); t.foot('L', f, -.1 + w(.6, .5), -1.2, -.3, (w(6, .7), w(5, .9), -5 + w(3, .8)))
        # The arms brake the way down.
        t.arm('R', f, 8 + w(7, .2), 76 + w(8, .1), 20 + w(7, .3)); t.arm('L', f, 8 + w(7, .7), 80 + w(8, .55), 24 + w(7, .8))

    def tiembla(f, w):
        """About to give way: the blocks jerk and it is all about not falling off."""
        t.lean(f, w(2.2, .1, 2), w(3, .3))
        t.body(f, .3, -4.1 + w(.7, .2, 2), (15 + w(4, .1), w(6, .35), -6 + w(5, .1)), x=w(1, .3))
        t.head(f, 20 + w(4, .4, 2), w(-6, .4), 6 + w(6, .1))
        t.foot('R', f, w(.9, 0, 3) + w(.7, .2), 1.8, w(.4, .1, 2), (w(8, .1, 3), w(8, .4, 2), 4 + w(5, .3, 2)))
        t.foot('L', f, w(.9, .4, 3) + w(.7, .6), -1.8, w(.4, .6, 2), (w(8, .6, 3), w(8, .1, 2), -4 + w(5, .8, 2)))
        t.arm('R', f, 18 + w(26, .1), 58 + w(18, .35), 34 + w(12, .2)); t.arm('L', f, 18 + w(-26, .1), 58 + w(-18, .35), 34 + w(12, .7))

    def cae(f, w):
        """Nothing under the feet any more."""
        t.lean(f, 0, 0)
        t.body(f, 0, 0, (13 + w(4, .1), w(5, .3), w(8, .2)))
        t.head(f, 22 + w(4, .4), w(-4, .3), w(-7, .2))
        step = lambda ahead: (0, w(4.6, ahead) - .5, 1.9 + w(1.7, ahead + .22))
        t.foot('R', f, 0, 0, 0, step=step(0)); t.foot('L', f, 0, 0, 0, step=step(.5))
        t.arm('R', f, 30 + w(48, .1), 88 + w(22, .35), 22 + w(12, .2)); t.arm('L', f, 30 + w(-48, .1), 92 + w(-22, .35), 22 + w(12, .7))

    def desciende(f, w):
        """The time is up. The blocks come down like a feather, from side to side, and the arms keep the balance."""
        t.lean(f, 1 + w(2.5, .3), w(7))
        t.body(f, .2, -1.7 + w(.6, .1, 2), (4 + w(2, .35), w(-4, .04), -8 + w(5, .2)), x=w(.8, .5))
        t.head(f, 15 + w(3, .4), w(-4, .06), 6 + w(-5, .22))
        t.foot('R', f, w(.9, .04), 1.3, 0, (w(4, .3), w(6, .08), 4 + w(4, .25))); t.foot('L', f, w(-.9, .04), -1.3, 0, (w(4, .4), w(6, .12), -4 + w(4, .3)))
        t.arm('R', f, 8 + w(6, .25), 60 + w(14, .06), 18 + w(8, .3)); t.arm('L', f, 8 + w(6, .35), 64 + w(-14, .1), 20 + w(-8, .3))

    for name, length in TRAMOS:
        pose = locals().get(name)
        if pose:
            t.wave(at[name], length, pose, 12 if name == 'tiembla' else 8)

    # Takes off: the push of the blocks folds the legs, then it stretches, overshoots and finds its balance.
    f = at['despega']
    for k in (0, 18):
        t.lean(f + k, 0 if k == 0 else 1.6, 0 if k == 0 else 1.1)
    t.lean(f + 4, -3, 0); t.lean(f + 9, 4, -3); t.lean(f + 13, -2, 3)
    t.body(f, 0, -.6, (3, 0, 0)); t.body(f + 2, .7, -4.6, (21, 0, -3)); t.body(f + 4, .8, -5.7, (25, 2, -5)); t.body(f + 7, .3, -3.6, (10, -2, -8))
    t.body(f + 10, 0, -.7, (-5, -4, -9), x=-.5); t.body(f + 14, .3, -2.7, (10, 4, -11), x=.5)
    t.head(f, 0); t.head(f + 2, 14); t.head(f + 4, 24, 0, 4); t.head(f + 7, 2, 0, 7); t.head(f + 10, -14, 3, 8); t.head(f + 14, 3, -3, 10)
    t.foot('R', f, 0, 0); t.foot('L', f, 0, 0)
    t.foot('R', f + 3, .7, .5, 0, (4, 3, 2)); t.foot('L', f + 3, -.5, -.4, 0, (-4, 2, 0)); t.foot('R', f + 7, -.8, 1.2, 0, (-6, -5, 4)); t.foot('L', f + 7, 1.1, -1.1, 0, (5, -4, -2))
    t.foot('R', f + 11, 1, 1.5, 0, (5, 5, 5)); t.foot('L', f + 11, -.9, -1.4, 0, (-5, 6, -4)); t.foot('R', f + 15, -.5, 1.5, 0, (-2, -2, 4)); t.foot('L', f + 15, .7, -1.5, 0, (3, 1, -3))
    for s in 'RL':
        a = s == 'R'
        t.arm(s, f, 0, 4, 4); t.arm(s, f + 3, -24, 30, 12); t.arm(s, f + 5, -30, 24 if a else 32, 10); t.arm(s, f + 8, 12, 14, 34)
        t.arm(s, f + 11, 18, 66 if a else 58, 22); t.arm(s, f + 15, 14 if a else 4, 24 if a else 36, 30)
    for bone in ('cuerpo', 'cabeza', 'pie.R', 'pie.L', 'bloque.R', 'bloque.L', 'brazo.R', 'brazo.L', 'antebrazo.R', 'antebrazo.L'):
        copy(t, bone, at['quieto'], f + 18)

    # Lands on the ground with what is left of the fall.
    f = at['aterriza']
    t.lean(f, 0, 0); t.lean(f + 12, 0, 0)
    t.body(f, .8, -4.6, (24, 0, 0)); t.body(f + 2, 1, -6, (31, 2, -3)); t.body(f + 6, .5, -3.4, (16, -1, -2)); t.body(f + 12, 0, 0, (0, 0, 0))
    t.head(f, 16); t.head(f + 3, 10); t.head(f + 7, -8); t.head(f + 12, 0)
    for s, side in (('R', -1), ('L', 1)):
        for k, y in ((0, 1.6), (6, 1.4), (12, 0)):
            t.foot(s, f + k, 0, 0, 0, step=(-side * (STANCE * 16 - 1.9) * (k / 12) + (0 if k else 0), -side * y, 0))
        t.arm(s, f, 24, 50, 20); t.arm(s, f + 3, 34, 28, 26); t.arm(s, f + 7, 4, 14, 24); t.arm(s, f + 12, 0, 0, 0)

    # Steps off the blocks while they crumble. There is no blow to take.
    f = at['posa']
    t.lean(f, 0, 0); t.lean(f + 16, 0, 0)
    t.body(f, .2, -1.8, (5, 0, -6)); t.body(f + 4, .5, -3.3, (13, 1, -4)); t.body(f + 10, .1, -.9, (3, 0, -1)); t.body(f + 16, 0, 0, (0, 0, 0))
    t.head(f, 15, 0, 5); t.head(f + 4, 17, 0, 3); t.head(f + 10, -4); t.head(f + 16, 0)
    for s, side, late in (('R', -1, 0), ('L', 1, 3)):
        for k, there, y, z in ((0, 0, 1.3, 0), (4 + late, 0, 1.3, 0), (7 + late, .6, .5, .9), (10 + late, 1, 0, 0), (16, 1, 0, 0)):
            t.foot(s, f + k, 0, 0, 0, step=(-side * (STANCE * 16 - 1.9) * there, -side * y, z))
        t.arm(s, f, 8, 58, 18); t.arm(s, f + 4, 14, 40, 26); t.arm(s, f + 10, 2, 12, 14); t.arm(s, f + 16, 0, 0, 0)


def copy(t, bone, source, target):
    for curve in t.curves():
        if curve.data_path.startswith(f'pose.bones["{bone}"]'):
            curve.keyframe_points.insert(target, curve.evaluate(source))


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    data = json.load(open(args[0]))
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start = 20, 0
    rig, _ = esqueletos.skeleton('player', 'player', bipedo, data)
    blocks(rig)
    fly(Vuelo(rig, 1 / 16))
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
