"""blender --background --python planetario.py -- mobs.json lanzamiento-planetario.blend

Lanzamiento Planetario: the player sinks a fist into the ground and pulls it out covered in stone. The next plain blow is a
scene of its own: a leap, a hammer blow on the head, and the enemy is driven into the ground like a nail. Every stretch of the
timeline is one animation, from the marker with its name to the one that ends in "fin". The camera of the scene is here too.
The zombie is only there to be hit: the game gives what happens to `enemigo` to whoever it is.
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
from orbita import Orbita
from rig import tidy_view

# In "golpe bajo" the fist ends on the ground, for those who are not tall enough to be hit on the head.
TRAMOS = (('imbuye', 26), ('golpe', 46), ('golpe bajo', 46), ('clavado', 60))
# As in Imbue: the tick in which the fist takes the stone, the one of the blow, how far away the enemy is and how tall, in blocks.
TOMA, GOLPE, LEJOS, TALLA = 13, 22, 2.4, 1.95
# Where each shot of the camera starts, in ticks of the blow.
CORTES = (0, 9, 21)
TROZOS = 5
SIZES = (.34, .28, .4, .3, .36)
PUNO = (-.28, -.62, .16)                    # where the fist touches the ground


def place(i):
    """Where a stone comes from, around the fist."""
    a = 2 * math.pi * (i + .3) / TROZOS
    out = .62 + .16 * (i % 2)
    return PUNO[0] - math.sin(a) * out, PUNO[1] - math.cos(a) * out


def pieces(rig):
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    for i in range(TROZOS):
        rig.control(f'trozo.{i}', (*place(i), 0), None, .2)
    rig.control('enemigo', (0, -LEJOS, 0), None, .5)
    rig.control('camara', (0, 0, 0), None, .3)
    rig.control('mira', (0, 0, 0), None, .2)
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    for name in ('enemigo', 'camara', 'mira', *(f'trozo.{i}' for i in range(TROZOS))):
        rig.pose[name].rotation_mode = 'XYZ'
    for i in range(TROZOS):
        name, (x, y), h = f'trozo.{i}', place(i), SIZES[i] / 2
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata([(x + p, y + q, r) for p in (-h, h) for q in (-h, h) for r in (-h, h)], [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
        for label, color in (('tierra', (.36, .25, .17, 1)), ('pasto', (.35, .55, .25, 1))):
            material = bpy.data.materials.get(label) or bpy.data.materials.new(label)
            material.diffuse_color = color
            mesh.materials.append(material)
        mesh.polygons[5].material_index = 1
        cube = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(cube)
        cube.vertex_groups.new(name=name).add(range(8), 1, 'REPLACE')
        cube.parent = rig.object
        cube.modifiers.new('esqueleto', 'ARMATURE').object = rig.object
        rig.object.data.bones[name].use_deform = True
    # To look through it: numpad 0.
    lens = bpy.data.cameras.new('escena')
    lens.sensor_fit, lens.angle = 'VERTICAL', math.radians(62)
    view = bpy.data.objects.new('escena', lens)
    bpy.context.scene.collection.objects.link(view)
    bpy.context.scene.camera = view
    for kind, bone in (('COPY_LOCATION', 'camara'), ('TRACK_TO', 'mira')):
        rule = view.constraints.new(kind)
        rule.target, rule.subtarget = rig.object, bone
    view.constraints[1].track_axis, view.constraints[1].up_axis = 'TRACK_NEGATIVE_Z', 'UP_Y'
    info = json.loads(rig.object['arcane'])
    info['mob'] = 'planetario'
    # The game copies these from the part they cover.
    info['fuera'] = [p for p in rig.parts if p in ('hat', 'ear', 'jacket', 'cloak') or p.endswith(('_sleeve', '_pants'))]
    info['raiz'], info['cadera'] = 'raiz', 'cuerpo'
    info['bloques'] = {'enemigo': 'victim', 'camara': 'camera', 'mira': 'aim', **{f'trozo.{i}': f'stone_{i}' for i in range(TROZOS)}}
    rig.object['arcane'] = json.dumps(info)


class Planetario(Orbita):
    """Places in pixels, angles in degrees. Forward is -y and the right hand is at -x."""

    def root(self, frame, ahead=0., up=0., ease=None, way='AUTO'):
        """@param ahead and up in blocks"""
        self.key('raiz', frame, (0, -ahead * 16, up * 16), (0, 0, 0), ease=ease, way=way)

    def shot(self, frame, at, to, ease=None, way='AUTO'):
        """The camera. In blocks: to the right, ahead and up."""
        for bone, (right, ahead, up) in (('camara', at), ('mira', to)):
            self.key(bone, frame, (-right * 16, -ahead * 16, up * 16), ease=ease, way=way)

    def stone(self, i, frame, at, rot=(0, 0, 0), size=1., ease=None, way='AUTO'):
        """@param at place, in blocks"""
        x, y = place(i)
        self.key(f'trozo.{i}', frame, ((at[0] - x) * 16, (at[1] - y) * 16, at[2] * 16), rot, (size,) * 3, ease, way)

    def fist(self, frame, x, y, z, grip=1):
        """The right hand holds on to a place, in blocks."""
        limb = self.limb('R', True)
        rest = self.rig.object.data.bones[limb.target].head_local
        self.key(limb.target, frame, [(a - b) * 16 for a, b in zip((x, y, z), rest)])
        self.grip(limb, frame, grip)

    def tuck(self, frame, right, left):
        """Feet in the air. @param right and left back and up, in pixels, and how much the toes point down"""
        for s, (y, z, x) in (('R', right), ('L', left)):
            self.key('pie.' + s, frame, (0, y, z), (x, 0, 0))


def imbue(t, f):
    """Winds up, punches the ground, and pulls the fist out with the stones on it."""
    t.stand(f, f + 26)
    t.body(f + 3, .3, .4, (-9, 0, -20)); t.head(f + 3, 12, 0, 12); t.feet(f + 3, .6, .5)
    t.arm('R', f + 3, 128, 26, 88); t.arm('L', f + 3, 44, 16, 24)
    t.body(f + 4.5, .3, .2, (-11, 0, -24)); t.arm('R', f + 4.5, 140, 24, 96)
    # Into the ground. It holds there while the ground gives in around it.
    down = (54, 0, 15)
    t.body(f + 7, .8, -6.4, down, ease='BACK', way='EASE_OUT'); t.body(f + 9, .8, -6.1, (52, 0, 14)); t.body(f + 11, .8, -6.5, (55, 1, 16)); t.body(f + TOMA, .8, -6.2, (53, -1, 14))
    t.head(f + 7, -26, 0, -8); t.head(f + TOMA, -20, 0, -6)
    t.key('pie.R', f + 7, (-1.4, 6, 1.6), (38, 0, 0)); t.key('pie.R', f + TOMA + 1, (-1.4, 6, 1.6), (38, 0, 0)); t.key('pie.L', f + 7, (1.2, -4.2, 0), (0, 0, 0)); t.key('pie.L', f + TOMA + 2, (1.2, -4.2, 0), (0, 0, 0))
    t.arm('R', f + 7, 70, 2, 4); t.arm('L', f + 7, -28, 34, 34); t.arm('L', f + TOMA, -22, 38, 42)
    t.fist(f + 4.5, *PUNO, 0); t.fist(f + 6.5, *PUNO); t.fist(f + TOMA, *PUNO); t.arm('R', f + TOMA, 74, 2, 6); t.fist(f + TOMA, *PUNO); t.fist(f + TOMA + 1.5, *PUNO, 0)
    # Rips it out and closes it in front of the face.
    t.arm('R', f + TOMA + 2, 60, 4, 34); t.body(f + TOMA + 2, .4, -3.4, (22, 0, 4))
    t.body(f + TOMA + 4, -.4, .2, (-10, 0, -8)); t.head(f + TOMA + 4, 8, 0, -4); t.arm('R', f + TOMA + 4, 88, -4, 78); t.arm('L', f + TOMA + 4, 8, 26, 30)
    t.body(f + TOMA + 5.5, .2, -1.4, (6, 0, -4)); t.arm('R', f + TOMA + 5.5, 74, -6, 92); t.body(f + TOMA + 7.5, 0, -.8, (2, 0, -5)); t.arm('R', f + TOMA + 8, 72, -4, 86); t.head(f + TOMA + 8, 4, 0, -4)
    t.feet(f + TOMA + 4, 1.2, 1); t.feet(f + TOMA + 8, 1.2, 1)
    for i in range(TROZOS):
        x, y = place(i)
        under, way, d = -SIZES[i] / 2 - .03, 1 if i % 2 else -1, i * .35
        t.stone(i, f, (x, y, under)); t.stone(i, f + 6, (x, y, under))
        t.stone(i, f + 7.2, (x + (x - PUNO[0]) * .2, y + (y - PUNO[1]) * .2, .22 + .08 * (i % 3)), (way * 24, 16, way * 10))
        t.stone(i, f + 8.6 + d, (x + (x - PUNO[0]) * .1, y + (y - PUNO[1]) * .1, .5 + .12 * (i % 3)), (way * 70, 40, way * 45), .95)
        t.stone(i, f + 10.6 + d, (PUNO[0] + (x - PUNO[0]) * .35, PUNO[1] + (y - PUNO[1]) * .35, .34), (way * 150, 70, way * 90), .6, ease='QUAD', way='EASE_IN')
        t.stone(i, f + 11.4 + d, PUNO, (way * 170, 80, way * 100), .03)
        t.stone(i, bpy.context.scene.frame_end, PUNO, (way * 170, 80, way * 100), .03)


def blow(t, f, low=False):
    t.stand(f, f + 46)
    # Gathers.
    t.body(f + 3, .2, -2.6, (12, 0, -16)); t.body(f + 6, .6, -5.4, (26, 0, -30)); t.body(f + 7, .6, -5.6, (27, 0, -31))
    t.head(f + 3, -6, 0, 10); t.head(f + 6, -20, 0, 24)
    t.arm('R', f + 3, -34, 12, 44); t.arm('R', f + 6, -58, 14, 66); t.arm('L', f + 3, 48, 2, 30); t.arm('L', f + 6, 66, -6, 40)
    t.feet(f + 3, .8, .6); t.feet(f + 6, 1.4, 2); t.feet(f + 7.5, 1.4, 2)
    # Up, with the fist behind the head.
    t.body(f + 9, -.4, 1.2, (-4, 0, -14)); t.body(f + 13, -.7, 1.4, (-20, 0, -20)); t.body(f + 17, -.9, 1.2, (-30, 0, -28)); t.body(f + 19, -.9, 1.1, (-33, 0, -31))
    t.head(f + 9, -10, 0, 10); t.head(f + 13, 16, 0, 14); t.head(f + 17, 30, 0, 22); t.head(f + 19, 34, 0, 24)
    t.arm('R', f + 9.5, 60, 12, 30); t.arm('R', f + 13, 168, -10, 34); t.arm('R', f + 17, 196, -30, 58); t.arm('R', f + 19, 202, -32, 66)
    t.arm('L', f + 9.5, 92, 10, 20); t.arm('L', f + 13, 104, 20, 14); t.arm('L', f + 17, 88, 28, 18); t.arm('L', f + 19, 92, 26, 14)
    t.tuck(f + 9.5, (2.5, .6, 40), (.5, .8, 30)); t.tuck(f + 13, (4.5, 3.2, 62), (-1.6, 4.4, 8)); t.tuck(f + 19, (5.4, 4.4, 74), (-2.4, 5.2, 4))
    # Down.
    t.body(f + 21, .3, .2, (14, 0, 6)); t.body(f + GOLPE, .8, -.6, (42, 0, 24))
    t.head(f + 21, -4, 0, -4); t.head(f + GOLPE, -20, 0, -18)
    t.arm('R', f + 21, 138, 0, 26); t.arm('R', f + GOLPE, 80, -6, 4); t.arm('L', f + 21, 20, 30, 24); t.arm('L', f + GOLPE, -34, 36, 36)
    t.tuck(f + GOLPE, (5.6, 1.4, 46), (-3.4, 1.2, -6))
    lean, sit, arm = ((54, 0, 28), -6.6, 86) if low else ((38, 0, 24), -2.2, 101)
    for k, more in ((24, 0), (26, -1), (28, 1), (31, 0)):
        t.body(f + k, .8, sit - (.3 if k == 24 else 0), (lean[0] + more * 1.5, more, lean[2]))
        t.arm('R', f + k, arm - more * 1.5, -6, 3); t.arm('L', f + k, -40 + more * 3, 40, 34); t.head(f + k, -24 + more * 2, 0, -20)
    for k in (24, 31.5):
        t.key('pie.R', f + k, (-1.4, 6.4, 1.4), (40, 0, 0)); t.key('pie.L', f + k, (1.4, -4.6, 0), (0, 0, 0))
    # And back to where it was.
    t.body(f + 33, .5, -5, (30, 0, 12)); t.arm('R', f + 33, 62, 4, 20); t.arm('L', f + 33, -10, 24, 30)
    t.body(f + 36, -.4, .8, (-8, 0, 0)); t.arm('R', f + 36, 24, 40, 24); t.arm('L', f + 36, 24, 42, 24); t.head(f + 36, 6)
    t.tuck(f + 36, (-1, 2.4, 14), (1, 2.8, 20))
    t.body(f + 40, .4, -3.6, (16, 0, -4)); t.arm('R', f + 40, 14, 20, 34); t.arm('L', f + 40, 26, 22, 30); t.head(f + 40, -10); t.feet(f + 39.5, 1.2, 1.2); t.feet(f + 42, 1.2, 1.2)
    # Where it is meanwhile. The game makes it fit the enemy.
    t.root(f); t.root(f + 7); t.root(f + 10, .3, 1.2); t.root(f + 13, .75, 2.3); t.root(f + 17, 1.15, 2.85); t.root(f + 19, 1.28, 2.82, ease='QUAD', way='EASE_IN')
    t.root(f + GOLPE, 1.55, 0 if low else 1.35, ease='LINEAR'); t.root(f + 24, 1.55 if low else 1.4, 0); t.root(f + 32.5, 1.55 if low else 1.4, 0); t.root(f + 36, .8, .85); t.root(f + 40); t.root(f + 46)


def camera(t, f):
    """Three shots, and then back to the eyes of the player."""
    a, b, c = (f + k for k in CORTES)
    t.shot(a, (1.85, -2.1, .95), (.1, 1.5, 1.25)); t.shot(b - 1, (1.3, -1.5, .55), (.05, 1.3, 1.35), ease='CONSTANT')
    t.shot(b, (1.45, 3.6, .8), (.05, .8, 2.5)); t.shot(b + 2, (1.43, 3.55, .85), (.05, .85, 3.2)); t.shot(b + 6, (1.4, 3.4, 1.1), (.05, 1.05, 3.4)); t.shot(c - 1, (1.25, 3.2, 1.4), (.05, 1.25, 3.5), ease='CONSTANT')
    t.shot(c, (3.0, 2.2, 1.15), (0, 1.9, 1.95)); t.shot(c + 1, (3.05, 2.15, 1.05), (0, 2, 1.5)); t.shot(c + 3, (3.15, 2.0, .9), (0, 2.05, .8)); t.shot(f + 32, (3.5, 1.5, 1.15), (0, 1.95, .75)); t.shot(f + 36, (3.5, .3, 1.9), (0, 1.3, 1.2)); t.shot(f + 40, (2.6, -1.2, 2.4), (0, 1.7, .8)); t.shot(f + 46, (1.6, -2.4, 2.6), (0, 2.2, .7))


def nail(t, f, until=60):
    """From the blow: a block into the ground, held there, and out again."""
    def k(frame, up=0., rot=(0, 0, 0), wide=1., tall=1.):
        if frame <= until:
            t.key('enemigo', f + frame, (0, 0, up * 16), rot, (wide, wide, tall), ease='CONSTANT' if frame == until else None)
    k(0); k(1, -.55, (5, 0, 0), 1.12, .82); k(2, -1.02, (8, 0, -2), 1.14, .8); k(4, -.93, (3, 0, 2), .94, 1.08); k(6, -1.02, (6, 0, -1), 1.05, .95); k(9, -1, (4, 0, 1))
    # It tries to get out, and falls back.
    k(18, -1, (4, 0, 1)); k(21, -.95, (-2, 0, 6)); k(24, -.99, (3, 0, 7)); k(27, -.94, (0, 0, -7)); k(29, -1, (5, 0, -4)); k(36, -1, (5, 0, 0))
    k(39, -1.03, (9, 0, 0), 1.05, .94); k(43, -.42, (-5, 0, 3), .97, 1.05); k(46, -.4, (5, 0, -3), 1.02, .98); k(50, .1, (-3, 0, 0), .98, 1.03); k(54, 0, (3, 0, 0), 1.03, .97); k(60)


def enemy(rig, data, at):
    """A zombie to be hit, which is not exported."""
    zombie, _ = esqueletos.skeleton('zombie', 'zombie', bipedo, data)
    thing = zombie.object
    del thing['arcane']
    bpy.context.view_layer.update()
    thing.parent, thing.parent_type, thing.parent_bone = rig.object, 'BONE', 'enemigo'
    bone = rig.object.data.bones['enemigo']
    tail = rig.object.matrix_world @ bone.matrix_local @ Matrix.Translation((0, bone.length, 0))
    thing.matrix_parent_inverse = tail.inverted()
    thing.matrix_basis = Matrix.Translation((0, -LEJOS, 0)) @ Matrix.Rotation(math.pi, 4, 'Z')
    t = Fall(zombie, 1 / 16)
    t.still('pie.R', 'pie.L')
    def arms(frame, swing, out=3, bend=6):
        for s in 'RL':
            t.arm(s, frame, swing, out, bend)
    def calm(frame):
        t.body(frame); t.head(frame); arms(frame, 86)
    calm(at['imbuye'])
    for name, hit in (('golpe', GOLPE), ('golpe bajo', GOLPE), ('clavado', 0)):
        f = at[name] + hit
        calm(at[name]); calm(f)
        t.body(f + 2, .4, -3, (20, 0, 5)); t.head(f + 2, 30); arms(f + 2, 40, 40, 20); t.body(f + 6, .2, -2, (12, 0, 4)); t.head(f + 6, 22, 0, 6); arms(f + 6, 58, 26, 30)
        if name != 'clavado':
            t.body(f + 24, .2, -2, (12, 0, 4)); arms(f + 24, 58, 26, 30)
    f = at['clavado']
    t.body(f + 36, .2, -2, (12, 0, 4)); arms(f + 36, 58, 26, 30); calm(f + 50); calm(f + 60)


def dance(t):
    at, frame = {}, 0
    for name, length in TRAMOS:
        at[name] = frame
        bpy.context.scene.timeline_markers.new(name, frame=frame)
        bpy.context.scene.timeline_markers.new(name + ' fin', frame=frame + length)
        frame += length + 3
    bpy.context.scene.frame_end = frame - 3
    for i, cut in enumerate(CORTES):
        bpy.context.scene.timeline_markers.new(f'toma {i + 1}', frame=at['golpe'] + cut)
    imbue(t, at['imbuye'])
    t.root(0); t.root(26)
    for name in ('golpe', 'golpe bajo'):
        blow(t, at[name], name != 'golpe')
        camera(t, at[name])
        t.key('enemigo', at[name], (0, 0, 0), (0, 0, 0), (1, 1, 1)); nail(t, at[name] + GOLPE, 24)
    nail(t, at['clavado'])
    t.stand(at['clavado'], at['clavado'] + 60)
    t.root(at['clavado']); t.root(at['clavado'] + 60)
    return at


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    data = json.load(open(args[0]))
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start = 20, 0
    rig, _ = esqueletos.skeleton('player', 'player', bipedo, data)
    pieces(rig)
    enemy(rig, data, dance(Planetario(rig, 1 / 16)))
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
