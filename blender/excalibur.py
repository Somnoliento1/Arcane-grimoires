"""blender --background --python excalibur.py -- mobs.json excalibur.blend carpeta

Excalibur in the hands of a player: both hands lift it over the head, a foot comes forward while the light gathers, and the sword
comes down until it points at the enemy. Every stretch of the timeline is one animation, from the marker with its name to the one
that ends in "fin". `filo` is the sword: how much it turns around the hand, which the game adds to how it is always held.
It writes excalibur.json in the folder, so exportar.py is not needed for this one.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Vector

import esqueletos
import exportar
from estructuras import bipedo
from planetario import Planetario
from rig import tidy_view

# As in ExcaliburItem and ExcaliburWielder: whole on tick 40, and the sword is down before tick 3 of the blow.
TRAMOS = (('carga', 40), ('sostiene', 12), ('suelta', 30))
CAIDA = 3


def pieces(rig):
    """A sword in the right hand. Its bone only turns around the hand."""
    limb = rig.limbs[[(l.tag, l.hand) for l in rig.limbs].index(('R', True))]
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    lower = rig.edit[limb.lower]
    hand = lower.head.lerp(lower.tail, 1)
    # Where the game holds things: ten pixels under the shoulder, and two in front.
    grip = (hand.x, -2 / 16, 12 / 16)
    rig.control('filo', grip, None, .4)
    rig.edit['filo'].parent = lower
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    rig.pose['filo'].rotation_mode = 'ZYX'
    steel = bpy.data.materials.new('luz')
    steel.diffuse_color = (1, .85, .35, 1)
    x, y, z = grip
    mesh = bpy.data.meshes.new('espada')
    points, faces = [], []
    for (wide, thick), (a, b) in (((.09, .03), (.25, 1.4)), ((.2, .04), (.18, .25)), ((.03, .03), (-.15, .18))):
        n = len(points)
        points += [(x + p * thick, y - r, z + q * wide) for r in (a, b) for p in (-1, 1) for q in (-1, 1)]
        faces += [[n + i for i in f] for f in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3))]
    mesh.from_pydata(points, [], faces)
    mesh.materials.append(steel)
    sword = bpy.data.objects.new('espada', mesh)
    bpy.context.scene.collection.objects.link(sword)
    sword.vertex_groups.new(name='filo').add(range(len(points)), 1, 'REPLACE')
    sword.parent = rig.object
    sword.modifiers.new('esqueleto', 'ARMATURE').object = rig.object
    rig.object.data.bones['filo'].use_deform = True
    info = json.loads(rig.object['arcane'])
    info['mob'] = 'excalibur'
    # The game copies these from the part they cover.
    info['fuera'] = [p for p in rig.parts if p in ('hat', 'ear', 'jacket', 'cloak') or p.endswith(('_sleeve', '_pants'))]
    info['raiz'], info['cadera'], info['bloques'] = 'raiz', 'cuerpo', {}
    rig.object['arcane'] = json.dumps(info)


class Espada(Planetario):
    """The hands go to the hilt wherever it is, and `filo` is worked out at the end so that the sword points where it is told."""
    def __init__(self, *args):
        super().__init__(*args)
        self.leans = []

    def both(self, frame, ahead, up, lean, right=.03):
        """@param ahead and up where the hilt is, in blocks from the feet
        @param lean how far the sword is from pointing up, in degrees: backwards is less than nothing and 90 is to the front"""
        self.leans.append((frame, lean))
        a = math.radians(lean)
        for tag, down, elbow in (('R', 0, 14), ('L', .17, 20)):
            self.arm(tag, frame, 100, 0, elbow)
            self.hold(tag, frame, -right, -(ahead - math.sin(a) * down), up - math.cos(a) * down)

    def free(self, frame):
        """The arms hang, with the sword as it is always held."""
        self.leans.append((frame, 90))
        for tag in 'RL':
            self.arm(tag, frame, 0, 0, 0)

    def edge(self):
        """Turns the sword in the hand on every frame: first around the forearm and then up and down."""
        scene, limb = bpy.context.scene, self.limb('R', True)
        rest = self.rig.object.data.bones[limb.lower].matrix_local.to_3x3()
        keys = sorted(self.leans)
        for frame in range(scene.frame_end + 1):
            scene.frame_set(frame)
            i = max(1, next((n for n, k in enumerate(keys) if k[0] >= frame), len(keys) - 1))
            (t0, a), (t1, b) = keys[i - 1], keys[i]
            x = max(0, min(1, (frame - t0) / (t1 - t0)))
            lean = math.radians(a + (b - a) * x * x * (3 - 2 * x))
            turned = self.rig.object.pose.bones[limb.lower].matrix.to_3x3() @ rest.inverted()
            way = turned.inverted() @ Vector((0, -math.sin(lean), math.cos(lean)))
            # In the hand, as the game holds things: x to the left, y to the front and z up the arm.
            x, y, z = -way.x, -way.y, way.z
            self.key('filo', frame, rot=(-math.degrees(math.atan2(z, y)), 0, -math.degrees(math.asin(max(-1, min(1, x))))), ease='LINEAR')


def dance(t):
    at, frame = {}, 0
    for name, length in TRAMOS:
        at[name] = frame
        bpy.context.scene.timeline_markers.new(name, frame=frame)
        bpy.context.scene.timeline_markers.new(name + ' fin', frame=frame + length)
        frame += length + 3
    bpy.context.scene.frame_end = frame - 3
    t.root(0); t.root(frame - 3)

    f = at['carga']
    t.stand(f); t.free(f)
    # Low, with both hands, and up in one go.
    t.body(f + 3, .1, -1.4, (9, 0, 6)); t.head(f + 3, 10); t.both(f + 3, .62, 1.1, 14); t.feet(f + 3, .8, -.6)
    t.body(f + 7, -.3, .2, (-6, 0, 2)); t.head(f + 7, -6); t.both(f + 7, .56, 1.62, -2)
    t.body(f + 11, -.5, .3, (-10, 0, 0)); t.head(f + 11, -12); t.both(f + 11, .22, 1.94, -12); t.feet(f + 11, 1, -.8)
    t.body(f + 14, -.4, 0, (-8, 0, 0)); t.head(f + 14, -8); t.both(f + 14, .26, 1.88, -8)
    t.body(f + 21, -.4, -.3, (-7, 0, 0)); t.head(f + 21, 2); t.both(f + 21, .26, 1.87, -8)
    # The foot comes forward and lands.
    t.key('pie.R', f + 23, (-1.2, .9, 0), (0, 0, 0)); t.key('pie.L', f + 23, (1.2, -.9, 0), (0, 0, 0))
    t.body(f + 26, -.2, .3, (-10, 0, 3)); t.both(f + 26, .22, 1.94, -13); t.head(f + 26, -2)
    t.key('pie.R', f + 26.5, (-1.4, 1.6, 0), (0, 0, 0)); t.key('pie.L', f + 26.5, (1.3, -3.2, 3), (-16, 0, 0))
    t.key('pie.R', f + 29, (-1.6, 2.8, 0), (0, 0, 0)); t.key('pie.L', f + 29, (1.4, -4.4, 0), (0, 0, 0))
    t.body(f + 30, .5, -2, (0, 0, 0)); t.both(f + 30, .36, 1.7, -3); t.head(f + 30, 6)
    t.body(f + 34, .2, -1.5, (-6, 0, 0)); t.both(f + 34, .28, 1.8, -10); t.head(f + 34, 2)

    def ready(k, more=0.):
        t.body(k, .1 + .1 * more, -1.6 - .15 * more, (-8 + more, .8 * more, 0)); t.head(k, 3 - more)
        t.both(k, .26 - .01 * more, 1.8 + .012 * more, -11 - 1.2 * more)
        t.key('pie.R', k, (-1.6, 2.8, 0), (0, 0, 0)); t.key('pie.L', k, (1.4, -4.4, 0), (0, 0, 0))
    ready(f + 40)

    # It is heavy.
    f = at['sostiene']
    for k, more in ((0, 0), (2, 1), (4, -.7), (6, .8), (8, -1), (10, .6), (12, 0)):
        ready(f + k, more)

    f = at['suelta']
    ready(f)
    t.body(f + .8, -.5, -.8, (-15, 0, 0)); t.both(f + .8, .1, 1.92, -24); t.head(f + .8, 0)
    t.body(f + 2, .8, -2.2, (10, 0, 0)); t.both(f + 2, .85, 1.55, 42); t.head(f + 2, -8)

    def pointing(k, more=0., lean=22):
        t.body(k, 1.2, -3.2 - .3 * more, (lean + more, 0, 0)); t.head(k, -lean + 2)
        t.both(k, .98 - .01 * more, 1.06 - .012 * more, 90 + more)
        t.key('pie.R', k, (-1.8, 5, 1), (24, 0, 0)); t.key('pie.L', k, (1.5, -5.2, 0), (0, 0, 0))
    pointing(f + CAIDA, 2, 26)
    # The light pushes back.
    for k, more in ((4.5, -4), (6, 1), (8, -2), (10, 1.4), (12, -1.4), (14, 1), (16, -.6), (18, .4), (21, 0)):
        pointing(f + k, more, 20)
    t.body(f + 25, .4, -1.6, (8, 0, 0)); t.head(f + 25, -6); t.both(f + 25, .7, .95, 85)
    t.key('pie.R', f + 25, (-1.2, 2.4, 0), (6, 0, 0)); t.key('pie.L', f + 25, (1.2, -2.6, 0), (0, 0, 0))
    t.stand(f + 30); t.free(f + 30)
    t.edge()
    return at


def main(rig, folder):
    """The same file that exportar.py writes, with how the sword turns as one more part: `rz` first, and then `rx`."""
    exportar.main(folder)
    path = os.path.join(folder, 'excalibur.json')
    clip = json.load(open(path))
    scene = bpy.context.scene
    rig.object.hide_viewport = False
    turns = {'rx': [], 'rz': []}
    for frame in range(scene.frame_end + 1):
        scene.frame_set(frame)
        around = rig.object.pose.bones['filo'].rotation_euler
        turns['rx'].append(-math.degrees(around.x))
        turns['rz'].append(math.degrees(around.z))
    clip['parts']['sword'] = {channel: exportar.thin(values, .3) for channel, values in turns.items()}
    json.dump(clip, open(path, 'w'), separators=(',', ':'))
    index = os.path.join(folder, 'index.json')
    if os.path.exists(index):
        os.remove(index)


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    data = json.load(open(args[0]))
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start = 20, 0
    rig, _ = esqueletos.skeleton('player', 'player', bipedo, data)
    pieces(rig)
    dance(Espada(rig, 1 / 16))
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
    main(rig, args[2])
