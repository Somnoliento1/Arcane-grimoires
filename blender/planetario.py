"""blender --background --python planetario.py -- mobs.json lanzamiento-planetario.blend

Lanzamiento Planetario: gravity closes around the fist of the player like a gauntlet that cannot be seen, only what it bends. The
next plain blow is a scene of its own: a leap, a hammer blow on the head, and the enemy is driven into the ground like a nail. Every stretch of the
timeline is one animation, from the marker with its name to the one that ends in "fin". The camera of the scene is here too.
The zombie is only there to be hit: the game gives what happens to `enemigo` to whoever it is.
It also writes the shape of the gauntlet, which is the same that the game draws, next to the .blend file: guantelete.json.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
import bmesh
from mathutils import Matrix

import esqueletos
from estructuras import Fall, bipedo
from orbita import Orbita
from rig import tidy_view

# In "golpe bajo" the fist ends on the ground, for those who are not tall enough to be hit on the head.
TRAMOS = (('imbuye', 26), ('golpe', 46), ('golpe bajo', 46), ('clavado', 60))
# As in Imbue: the tick in which the gauntlet is whole, the one of the blow, how far away the enemy is and how tall, in blocks.
TOMA, GOLPE, LEJOS, TALLA = 13, 22, 2.4, 1.95
# Where each shot of the camera starts, in ticks of the blow.
CORTES = (0, 9, 21)
# When each piece of the gauntlet closes around the arm, in ticks of the first stretch.
CIERRA = {'puño': 7, 'muñeca': 9.5, 'antebrazo': 12}


def gauntlet():
    """
    The pieces, in pixels of the arm: x away from the body, y down from the shoulder and z backwards, as in the game.
    @return name, piece and where it is cut from below to above: how wide, how deep and where its middle is
    """
    yield 'puño', 'puño', ((7.3, 2.75, 2.75, 0, 0), (8.1, 3.15, 3.15, 0, 0), (10.6, 3.2, 3.2, 0, 0), (11.5, 2.6, 2.6, 0, 0))
    # Over the back of the hand, and the knuckles below it.
    yield 'dorso', 'puño', ((7.6, .5, 2.1, 3.2, 0), (8.4, .75, 2.5, 3.35, 0), (10.2, .75, 2.4, 3.35, 0), (10.9, .5, 1.9, 3.1, 0))
    for i in range(4):
        z = -2.4 + i * 1.6
        yield f'nudillo {i}', 'puño', ((10.5, .9, .62, 2.35, z), (11.2, 1.05, .7, 2.3, z), (12.1, .75, .5, 2.0, z))
    yield 'pulgar', 'puño', ((8.0, .8, .6, -1.0, -3.2), (8.8, 1.0, .85, -.8, -3.45), (10.3, .95, .8, -.3, -3.4), (10.9, .6, .5, -.1, -3.1))
    yield 'muñeca', 'muñeca', ((5.9, 2.7, 2.7, 0, 0), (6.3, 3.1, 3.1, 0, 0), (7.0, 3.1, 3.1, 0, 0), (7.4, 2.7, 2.7, 0, 0))
    yield 'antebrazo', 'antebrazo', ((3.7, 3.5, 3.5, 0, 0), (4.1, 3.7, 3.7, 0, 0), (5.9, 3.05, 3.05, 0, 0), (6.2, 2.7, 2.7, 0, 0))


def forge(rig):
    """The gauntlet of the right arm: in the file, and next to it as the game reads it."""
    limb = rig.limbs[[(l.tag, l.hand) for l in rig.limbs].index(('R', True))]
    glass = bpy.data.materials.new('fuerza')
    glass.diffuse_color = (.68, .47, .93, .35)
    out = []
    for name, piece, cuts in gauntlet():
        shape = bmesh.new()
        # An octagon at every cut: the corners of the arm, without their edge.
        rings = []
        for y, wide, deep, x, z in cuts:
            c = .34 * min(wide, deep)
            rings.append([shape.verts.new((x + p, y, z + q)) for p, q in ((-wide + c, -deep), (wide - c, -deep), (wide, -deep + c), (wide, deep - c), (wide - c, deep), (-wide + c, deep), (-wide, deep - c), (-wide, -deep + c))])
        shape.faces.new(rings[0])
        shape.faces.new(list(reversed(rings[-1])))
        for a, b in zip(rings, rings[1:]):
            for i in range(8):
                shape.faces.new((a[i], b[i], b[(i + 1) % 8], a[(i + 1) % 8]))
        bmesh.ops.recalc_face_normals(shape, faces=shape.faces)
        flat = set(shape.faces)
        edges = [e for e in shape.edges if e.calc_face_angle(0) > .3]
        made = bmesh.ops.bevel(shape, geom=edges, offset=.13, offset_type='OFFSET', segments=1, profile=.5, affect='EDGES', clamp_overlap=True)
        thin = set(made['faces'])
        bmesh.ops.recalc_face_normals(shape, faces=shape.faces)
        shape.normal_update()
        soft = {v: sum((f.normal * f.calc_area() for f in v.link_faces if f not in thin), v.normal * 1e-4).normalized() for v in shape.verts}
        faces = []
        for face in shape.faces:
            corners = [[*v.co, *(soft[v].lerp(face.normal, .25 if face not in thin else 0).normalized()), 1 if face in thin else 0] for v in face.verts]
            for i in range(1, len(corners) - 1):
                faces += corners[0] + corners[i] + corners[i + 1]
        out.append({'n': name, 'pieza': piece, 'desde': CIERRA[piece], 'v': [round(x, 2) for x in faces]})
        # The same one on the arm of the file. The model has y down and x to the left of whoever wears it.
        for v in shape.verts:
            v.co = ((-6 - v.co.x) / 16, v.co.z / 16, (22 - v.co.y) / 16)
        bmesh.ops.reverse_faces(shape, faces=shape.faces)
        mesh = bpy.data.meshes.new(name)
        shape.to_mesh(mesh)
        shape.free()
        mesh.materials.append(glass)
        thing = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(thing)
        thing.vertex_groups.new(name=limb.lower).add(range(len(mesh.vertices)), 1, 'REPLACE')
        thing.parent = rig.object
        thing.modifiers.new('esqueleto', 'ARMATURE').object = rig.object
        # It closes from further away.
        for frame, size in ((0, 0), (CIERRA[piece] - 2.5, 0), (CIERRA[piece] - 2.4, 1.5), (CIERRA[piece], 1)):
            thing.hide_render = size == 0
            thing.keyframe_insert('hide_render', frame=frame)
    return out


def pieces(rig):
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    rig.control('enemigo', (0, -LEJOS, 0), None, .5)
    rig.control('camara', (0, 0, 0), None, .3)
    rig.control('mira', (0, 0, 0), None, .2)
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    for name in ('enemigo', 'camara', 'mira'):
        rig.pose[name].rotation_mode = 'XYZ'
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
    info['bloques'] = {'enemigo': 'victim', 'camara': 'camera', 'mira': 'aim'}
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

    def hold(self, tag, frame, x, y, z, grip=1):
        """A hand holds on to a place, in blocks."""
        limb = self.limb(tag, True)
        rest = self.rig.object.data.bones[limb.target].head_local
        self.key(limb.target, frame, [(a - b) * 16 for a, b in zip((x, y, z), rest)])
        self.grip(limb, frame, grip)

    def tuck(self, frame, right, left):
        """Feet in the air. @param right and left back and up, in pixels, and how much the toes point down"""
        for s, (y, z, x) in (('R', right), ('L', left)):
            self.key('pie.' + s, frame, (0, y, z), (x, 0, 0))


def imbue(t, f):
    """Puts a fist forward and holds that wrist. All the weight falls on it at once, and the player ends up lifting it."""
    t.stand(f, f + 26)
    # The fist forward, and the other hand to the wrist.
    t.body(f + 3, -.2, -.5, (-6, 0, -12)); t.head(f + 3, 12, 0, 8); t.feet(f + 3, .7, .8)
    t.arm('R', f + 3, 70, -14, 34); t.arm('L', f + 3, 58, -10, 44)
    t.body(f + 5, -.3, -.4, (-8, 0, -14)); t.arm('R', f + 5, 80, -22, 24); t.head(f + 5, 14, 0, 10); t.feet(f + 5, 1, 1.4)
    # It weighs. Every piece that closes takes the fist a bit lower.
    held = [5]
    for k, sit, lean, side, down in ((6.6, -4.6, 34, 1, 46), (8.6, -4.1, 30, -1, 50), (9.8, -5.2, 37, 1, 45), (11.2, -4.7, 34, -1, 48), (12.4, -5.9, 41, 1, 42), (13.6, -5.4, 38, -1, 45)):
        t.body(f + k, .4 + .2 * side, sit, (lean, side * 1.5, -12 + side * 1.5))
        t.head(f + k, -12 - side * 3, 0, 4 * side)
        t.arm('R', f + k, down, -24 + side, 12 + side * 4)
        held.append(k)
    for k in (6.6, 14):
        t.key('pie.R', f + k, (-1.8, 3.4, .5), (14, 0, 0)); t.key('pie.L', f + k, (1.8, -3.6, 0), (0, 0, 0))
    # Up, against all of it, and closes it in front of the face.
    t.body(f + 15.5, .2, -3.4, (20, 0, -8)); t.arm('R', f + 15.5, 58, -20, 44); t.head(f + 15.5, -8, 0, 4)
    t.body(f + 18, -.4, -.2, (-9, 0, -8)); t.arm('R', f + 18, 74, -6, 88); t.arm('L', f + 18, 34, 4, 46); t.head(f + 18, 10, 0, 0)
    t.body(f + 19.2, -.2, -.9, (-3, 0, -6)); t.arm('R', f + 19.2, 66, -8, 96); t.arm('L', f + 19.2, 14, 14, 26)
    t.body(f + 21, -.1, -.6, (-1, 0, -4)); t.arm('R', f + 21, 64, -4, 90); t.arm('L', f + 21, 8, 10, 18); t.head(f + 21, 6, 0, -2)
    t.feet(f + 17.5, 1.2, 1.2); t.feet(f + 21, 1.2, 1.2)
    # The other hand goes wherever that wrist goes.
    lower = t.rig.object.pose.bones[t.limb('R', True).lower]
    for k in (*held, 15.5):
        bpy.context.scene.frame_set(int(f + k), subframe=(f + k) % 1)
        wrist = lower.head.lerp(lower.tail, .55)
        t.arm('L', f + k, 60, -30, 40)
        t.hold('L', f + k, wrist.x + .17, wrist.y + .02, wrist.z + .06)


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
    with open(os.path.join(os.path.dirname(os.path.abspath(args[1])), 'guantelete.json'), 'w') as file:
        json.dump(forge(rig), file, ensure_ascii=False, separators=(',', ':'))
    enemy(rig, data, dance(Planetario(rig, 1 / 16)))
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
