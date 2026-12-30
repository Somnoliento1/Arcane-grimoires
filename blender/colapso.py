"""blender --background --python colapso.py -- mobs.json colapso-gravitacional.blend [cuerpos | mob ...]

Colapso Gravitacional Supremo: the player puts both hands forward and closes them slowly. The gravity at both sides of the enemies
closes with them, until it crushes them, and a last movement of the hands throws them against the ground. Without mobs it writes the
caster, the camera and the two halves of gravity. With `cuerpos`, or with some names, it writes what every body does in between.

The whole scene is one stretch, `escena`, and every shot has its own marker. It is seen here with the enemies LEJOS blocks away and
ALTO blocks up: the game fits it to where they really are. The shape of each half goes next to the .blend file: valva.json.

A body has `flota` (a loop, while it is dragged), `aprieta` (from a bit before the two halves touch it until the hands meet) and
`preso` (a loop, until it hits the ground). How it lands is the one of Presión de 100G.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
import bmesh
from mathutils import Matrix, Vector

import esqueletos
from estructuras import Fall, bipedo
from orbita import Orbita
from presion import GIRO, fly, quiet
from rig import tidy_view

# As in GravityCollapse, in ticks: the hands are open and the ground lets go, they begin to close, both halves touch the enemies, the
# hands meet, they go up and down, the enemies leave and hit the ground, and the end.
AGARRA, CIERRA, TOCA, JUNTA, ALZA, BAJA, SUELTA, CHOCA, FIN = 12, 26, 56, 78, 83, 87, 90, 95, 116
CORTES = (0, 14, 28, 56, 78, 90)
LEJOS, ALTO = 10, 4.2

# --- Every body ----------------------------------------------------------------------------------------------------

ANTES = 4                                       # how long before the two halves touch it a body braces itself
APRIETA, PRESO = 16, 16 + JUNTA - TOCA + ANTES
BUCLE = 16
ULTIMO = PRESO + BUCLE


def squeezed(t, dance):
    """It is held from both sides: it pushes against them with everything it has, and loses."""
    rig, kind, f = t.rig, dance.__name__, APRIETA
    legs, arms = [l for l in rig.limbs if not l.hand], [l for l in rig.limbs if l.hand]
    soft, low = kind == 'gelatina', len(legs) > 2
    big = kind in ('coloso', 'wyvern')
    much = .6 if big else 1
    # Turns from one side to the other, looking for a way out, and is left with its head thrown back.
    for k, tilt, roll, turn in ((0, -4, 0, 0), (3, 3, 7, 6), (6, 8, -5, -5), (10, 2, 6, 5), (14, -5, -5, -4), (18, -9, 4, 3), (22, -13, -2, -2), (24, -10, 1, 0), (26, -15, 0, 0)):
        t.body(f + k, 0, .02 * k / 26, (tilt * (.5 if low else 1) - (8 * k / 26 if low else 0), roll * much, turn * much))
    for k, nod, side in ((0, -10, 0), (3, 6, -22), (6, 4, 24), (9, 0, -20), (13, -8, 18), (17, -20, -14), (21, -28, 10), (24, -24, 5), (26, -32, 9)):
        t.head(f + k, nod * (.6 if low else 1), 0, side * much)
    for limb in arms:
        s = limb.side
        late = 1 if s > 0 else 0
        # The palms against both walls, the elbows give in, and the arms end folded over the chest.
        for k, swing, out, bend in ((0, 60, 40, 20), (3, 14, 82, 12), (6, 16, 78, 26), (9, 20, 70, 40), (11, 18, 72, 34), (14, 30, 46, 78), (16, 28, 50, 72), (19, 44, 20, 104), (22, 46, 2, 118), (24, 44, 6, 112), (26, 50, -10, 122)):
            t.arm(limb.tag, f + k + (late if 0 < k < 26 else 0), swing + 6 * s, out * (.8 if big else 1), bend)
        t.grip(limb, f, 0)
    for i, limb in enumerate(legs):
        hip = limb.points[0] / t.L
        inward, middle = -hip.x * .75, -(hip.y - rig.hips.y / t.L) * .35 if low else 0
        up = .16 + .10 * (i % 2)
        if limb.single:
            # Stiff ones, like those of a spider, close over the body.
            foot = limb.points[2] / t.L
            t.key(limb.target, f, (0, 0, .4))
            for k, much_ in ((3, -.10), (6, .15), (10, .3), (14, .5), (20, .8), (26, .95)):
                t.key(limb.target, f + k + i % 3 * .5 * (k < 26), (-foot.x * much_ * .8, -foot.y * much_ * .5, .3 + .5 * max(0, much_)))
            continue
        side = 1 if (i % 2 == 0) else -1
        t.key(limb.target, f, (limb.side * .10, side * .2, .16), (20, 0, 0))
        t.key(limb.target, f + 3, (limb.side * .34, side * .10, .12), (10, 0, 0))
        t.key(limb.target, f + 7, (limb.side * .24, -side * .30, .26), (24, 0, 0))
        t.key(limb.target, f + 11, (limb.side * .22, side * .26, .20), (24, 0, 0))
        t.key(limb.target, f + 16, (inward * .5, middle - side * .16, up + .1), (28, 0, 0))
        t.key(limb.target, f + 21, (inward * .9, middle + side * .10, up), (32, 0, 0))
        t.key(limb.target, f + 26, (inward, middle - side * .05, up + .04), (34, 0, 0))
    if 'arms' in rig.parts:
        for k, a in ((0, -30), (3, -52), (6, -34), (10, -58), (14, -30), (20, -16), (26, -10)):
            t.key('arms', f + k, rot=(a, 0, 0))
    for i, p in enumerate([p for p in rig.parts if 'wing' in p and not p.endswith(('tip', 'hand', 'fore'))]):
        side = -1 if 'right' in p or '_r_' in p else 1
        end = {'murcielago': 142, 'duende': 128, 'fantasma': 215, 'abeja': 98}.get(kind, 0)
        for k, open_ in ((0, 60), (3, 88), (7, 40), (11, 70), (16, (70 + end) / 2), (21, end * 1.05), (26, end)):
            turn = {'ave': (0, -side * open_, 0), 'abeja': (0, -side * open_, 0), 'murcielago': (0, 0, side * open_ * .6), 'duende': (0, 0, side * open_ * .6), 'fantasma': (0, -side * open_ * .4, 0)}.get(kind)
            if turn:
                t.key(p, f + k, rot=turn)
    if kind == 'wyvern':
        # Its wings are what is between it and the walls.
        for p in rig.parts:
            if p.startswith('wing_') and p.endswith(('upper', 'fore')):
                side = -1 if '_r_' in p else 1
                for k, a in ((0, 0), (4, -14), (8, 22), (11, 14), (17, 52), (21, 48), (26, 62)):
                    t.key(p, f + k, rot=(0, side * a * (1 if p.endswith('upper') else .5), 0))
    for i, p in enumerate([p for p in rig.parts if 'tail' in p.split('/')[-1]]):
        for k, a, b in ((0, 20, 0), (4, 34, 20), (8, 10, -22), (12, 30, 18), (18, -10, -10), (26, -24 if not i else -30, 0)):
            t.key(p, f + k, rot=(a, 0, b * (1 + .3 * i)))
    for i, p in enumerate([p for p in rig.parts if 'tentacle' in p]):
        at = rig.object.data.bones['m.' + p].head_local
        far = math.hypot(at.x, at.y) or 1
        for k, a in ((0, 50), (4, 70), (10, 24), (18, -6), (26, -14)):
            turn = Matrix.Rotation(math.radians(a), 3, Vector((at.y / far, -at.x / far, 0)))
            t.key(p, f + k, rot=[math.degrees(x) for x in turn.to_euler('XYZ')])
    if soft:
        for k, wide, tall in ((0, 1, 1.1), (4, .96, 1.12), (12, 1.05, 1.1), (26, 1.08, 1.16)):
            t.key('cuerpo', f + k, (0, 0, 0), (0, 0, 0), (1, wide, tall))
    elif kind == 'rastrero':
        for i, p in enumerate(rig.parts):
            for k, a in ((0, 14), (4, -18), (8, 18), (13, -14), (19, 8), (26, 3)):
                t.key(p, f + k, rot=(0, 0, a * math.cos(i * 1.4)))
    # The loop: only the trembling is left, and a last kick. It closes.
    for curve in t.curves():
        curve.keyframe_points.insert(ULTIMO, curve.evaluate(PRESO))
    t.tremble('cuerpo', 'rotation_euler', 1, 1.6 * much, PRESO, ULTIMO, 5, fade=1); t.tremble('cuerpo', 'rotation_euler', 0, 1.3, PRESO, ULTIMO, 4, fade=1)
    t.tremble('cabeza', 'rotation_euler', 2, 3.2 * much, PRESO, ULTIMO, 6, fade=1); t.tremble('cabeza', 'rotation_euler', 0, 2.2, PRESO, ULTIMO, 5, fade=1)
    t.tremble('cuerpo', 'rotation_euler', 1, 1.2 * much, APRIETA + 8, PRESO, 9, fade=6)
    for i, limb in enumerate(legs):
        if not limb.single:
            t.tremble(limb.target, 'location', 1, .035, PRESO, ULTIMO, 5, phase=i * 1.7, fade=1)
    for limb in arms:
        t.tremble(limb.upper, 'rotation_euler', 0, 2.4, PRESO, ULTIMO, 6, phase=limb.side, fade=1)


def cuerpo(t, dance, options):
    """The whole timeline of one mob."""
    for bone in ('cuerpo', 'cabeza'):
        t.key(bone, 0, (0, 0, 0), (0, 0, 0))
    for limb in t.rig.limbs:
        if limb.hand:
            t.arm(limb.tag, 0, 0)
        else:
            t.key(limb.target, 0, (0, 0, 0), None if limb.single else (0, 0, 0))
    if 'arms' in t.rig.parts:
        t.key('arms', 0, rot=(0, 0, 0))
    if dance.__name__ == 'gelatina':
        t.key('cuerpo', 0, scale=(1, 1, 1))
    fly(t, dance)
    squeezed(t, dance)
    quiet(t)
    if dance.__name__ == 'resiste' and not options.get('armed', True):
        t.key('excalibur', 0, scale=(.001, .001, .001))
    return None


# --- The two halves of gravity -------------------------------------------------------------------------------------

def plates():
    """One half, around the -x axis and one block wide: plates between two angles from the middle, and between two around it."""
    yield 0, 17, 0, 360
    for i in range(8):
        yield 19.5, 39, i * 45 + 1.8, i * 45 + 43.2
    for i in range(12):
        yield 41.5, 61, i * 30 + 1.1 + 15, i * 30 + 28.9 + 15


def half():
    """@return the triangles of one half, and the same thing as a mesh"""
    out, whole = [], bmesh.new()
    spot = lambda a, b, far: Vector((-math.cos(a) * far + .42, math.sin(a) * math.sin(b) * far, math.sin(a) * math.cos(b) * far * 1.08))
    for number, (low, high, start, stop) in enumerate(plates()):
        shape = bmesh.new()
        around = 8 if low == 0 else 2 if high < 40 else 2
        layers = []
        for far in (1, .94):
            if low == 0:
                rows = [[spot(math.radians(high), math.radians(22.5 + 45 * i), far) for i in range(8)]]
            else:
                rows = [[spot(math.radians(a), math.radians(start + (stop - start) * i / around), far) for i in range(around + 1)] for a in (low, high)]
            layers.append([[shape.verts.new(v) for v in row] for row in rows])
        if low == 0:
            outer, inner = layers[0][0], layers[1][0]
            shape.faces.new(outer); shape.faces.new(list(reversed(inner)))
            for i in range(8):
                shape.faces.new((outer[i], inner[i], inner[(i + 1) % 8], outer[(i + 1) % 8]))
        else:
            for layer in layers:
                for i in range(around):
                    shape.faces.new((layer[0][i], layer[0][i + 1], layer[1][i + 1], layer[1][i]))
            for row in (0, 1):
                for i in range(around):
                    shape.faces.new((layers[0][row][i], layers[0][row][i + 1], layers[1][row][i + 1], layers[1][row][i]))
            for end in (0, around):
                shape.faces.new((layers[0][0][end], layers[0][1][end], layers[1][1][end], layers[1][0][end]))
        bmesh.ops.recalc_face_normals(shape, faces=shape.faces)
        edges = [e for e in shape.edges if e.calc_face_angle(0) > .7]
        made = bmesh.ops.bevel(shape, geom=edges, offset=.016, offset_type='OFFSET', segments=1, profile=.5, affect='EDGES', clamp_overlap=True)
        thin = set(made['faces'])
        bmesh.ops.recalc_face_normals(shape, faces=shape.faces)
        shape.normal_update()
        faces = []
        for face in shape.faces:
            corners = []
            for v in face.verts:
                # Round, although it is made of flat plates.
                sphere = Vector((v.co.x - .42, v.co.y, v.co.z)).normalized()
                smooth = sphere if face.normal.dot(sphere) > .6 else -sphere if face.normal.dot(sphere) < -.6 else face.normal
                corners.append([*v.co, *smooth, 1 if face in thin else 0])
            for i in range(1, len(corners) - 1):
                faces += corners[0] + corners[i] + corners[i + 1]
        out.append({'n': f'placa {number}', 'desde': round(low / 61 * 6, 1), 'v': [round(x, 3) for x in faces]})
        flat = bpy.data.meshes.new('placa')
        shape.to_mesh(flat); shape.free()
        whole.from_mesh(flat)
        bpy.data.meshes.remove(flat)
    return out, whole


# --- The caster ----------------------------------------------------------------------------------------------------

def pieces(rig):
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    core = (0, -LEJOS, ALTO)
    for name, at, above, size in (('nucleo', core, None, 1.2), ('grupo', core, 'nucleo', 1), ('valva.R', core, 'nucleo', .8), ('valva.L', core, 'nucleo', .8), ('camara', (0, 0, 0), None, .3), ('mira', (0, 0, 0), None, .2)):
        rig.control(name, at, above, size)
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    names = ('nucleo', 'grupo', 'valva.R', 'valva.L', 'camara', 'mira')
    for name in names:
        rig.pose[name].rotation_mode = 'XYZ'
    data, whole = half()
    glass = bpy.data.materials.new('fuerza')
    glass.diffuse_color = (.68, .47, .93, .3)
    for side, name in ((-1, 'valva.R'), (1, 'valva.L')):
        mesh = bpy.data.meshes.new(name)
        shape = whole.copy()
        for v in shape.verts:
            v.co = Vector((-side * v.co.x * 1.6, v.co.y * 1.6 - LEJOS, v.co.z * 1.6 + ALTO))
        shape.to_mesh(mesh); shape.free()
        mesh.materials.append(glass)
        thing = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(thing)
        thing.vertex_groups.new(name=name).add(range(len(mesh.vertices)), 1, 'REPLACE')
        thing.parent = rig.object
        thing.modifiers.new('esqueleto', 'ARMATURE').object = rig.object
        rig.object.data.bones[name].use_deform = True
        for frame, off in ((0, True), (AGARRA - 1, True), (AGARRA, False), (CHOCA + 1, True)):
            thing.hide_render = off
            thing.keyframe_insert('hide_render', frame=frame)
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
    info['mob'] = 'colapso'
    # The game copies these from the part they cover.
    info['fuera'] = [p for p in rig.parts if p in ('hat', 'ear', 'jacket', 'cloak') or p.endswith(('_sleeve', '_pants'))]
    info['raiz'], info['cadera'] = 'raiz', 'cuerpo'
    info['bloques'] = {'nucleo': 'core', 'grupo': 'group', 'valva.R': 'half', 'camara': 'camera', 'mira': 'aim'}
    rig.object['arcane'] = json.dumps(info)
    return data


class Colapso(Orbita):
    """Places in pixels, angles in degrees. Forward is -y and the right hand is at -x."""

    def shot(self, frame, at, to, ease=None, way='AUTO'):
        """The camera. In blocks: to the right, ahead and up."""
        for bone, (right, ahead, up) in (('camara', at), ('mira', to)):
            self.key(bone, frame, (-right * 16, -ahead * 16, up * 16), ease=ease, way=way)

    def hands(self, frame, apart, ahead, up, skew=0., ease=None, way='AUTO'):
        """Both hands. @param apart from the middle to each of them, ahead and up, in blocks @param skew how much higher the right one is"""
        for tag, side in (('R', -1), ('L', 1)):
            limb = self.limb(tag, True)
            rest = self.rig.object.data.bones[limb.target].head_local
            to = (side * apart, -ahead, up - side * skew)
            self.key(limb.target, frame, [(a - b) * 16 for a, b in zip(to, rest)], ease=ease, way=way)
            self.key(limb.upper, frame, rot=(-70, 0, side * 8)); self.key(limb.lower, frame, rot=(-20, 0, 0))
            self.grip(limb, frame, 1)

    def elbows(self, frame, wide, low):
        """Where they point. @param wide and low in blocks away from where they rest"""
        for tag, side in (('R', -1), ('L', 1)):
            self.key(self.limb(tag, True).target + '.guia', frame, (side * wide * 16, 0, low * 16))


def caster(t):
    t.stand(0, FIN)
    # Lets the arms fall back, and throws both hands forward: from here on it is holding something enormous.
    t.elbows(0, 1.2, -.4); t.elbows(FIN, 1.2, -.4)
    t.body(4, 0, -2.6, (13, 0, 0)); t.head(4, -8); t.feet(3, .6, 0)
    for s in 'RL':
        t.arm(s, 4, -36, 16, 26)
    t.hands(8, .50, .34, 1.08); t.hands(AGARRA, .80, .34, 1.62, ease='BACK', way='EASE_OUT')
    t.body(8, 0, -1.2, (2, 0, 0)); t.body(AGARRA, 0, -1.0, (-9, 0, 0)); t.head(8, 4); t.head(AGARRA, 14)
    def feet(f, wide, step):
        t.key('pie.R', f, (-wide, step, 0), (0, 0, -10)); t.key('pie.L', f, (wide, -step, 0), (0, 0, 8))
    feet(9, 1.8, 0); feet(13, 2.2, 3.4)
    t.hands(16, .76, .37, 1.68, .02); t.hands(20, .79, .36, 1.70, -.02); t.hands(CIERRA, .77, .38, 1.72)
    t.body(18, .1, -1.6, (-6, 0, 1)); t.body(CIERRA, 0, -1.8, (-4, 0, 0)); t.head(18, 10, 0, -2); t.head(CIERRA, 9)
    # Slowly. Twice what is in between pushes the hands apart again.
    for k, apart, ahead, up, skew in ((32, .68, .42, 1.75, .02), (37, .56, .47, 1.77, -.02), (39.5, .585, .46, 1.77, .025), (45, .43, .51, 1.78, -.015), (48, .375, .52, 1.78, .02), (50, .40, .52, 1.78, -.025), (TOCA, .235, .55, 1.78, 0)):
        t.hands(k, apart, ahead, up, skew)
    for k, sit, lean, turn in ((32, -2.2, 0, 1), (37, -2.6, 3, -1.5), (39.5, -2.3, 1, 1.5), (45, -3.1, 6, -1), (48, -3.3, 7, 2), (50, -3.0, 5, -2), (TOCA, -3.7, 9, 0)):
        t.body(k, 0, sit, (lean, turn * .6, turn))
        t.head(k, 8 - lean * .9, 0, -turn * 1.4)
    # It is between them: now every bit costs a lot.
    shake = 1
    for k, apart in ((57.5, .262), (60, .250), (62, .262), (64.5, .240), (66.5, .250), (69, .226), (71, .236), (73.5, .212), (75.5, .220)):
        shake = -shake
        t.hands(k, apart, .58 - .01 * shake, 1.34 + .012 * shake, .018 * shake)
        t.body(k, .1 * shake, -4.0 - .5 * (k - TOCA) / 20 + .15 * shake, (11 + 5 * (k - TOCA) / 20 + shake, shake, 1.6 * shake)); t.head(k, -4 - 4 * (k - TOCA) / 20 + 2 * shake, 0, -2 * shake)
    # The palms meet.
    t.hands(JUNTA, .127, .60, 1.24, ease='EXPO', way='EASE_IN'); t.body(JUNTA, 0, -4.6, (18, 0, 0)); t.head(JUNTA, -10)
    t.hands(JUNTA + 1.5, .127, .55, 1.19); t.hands(JUNTA + 3, .127, .58, 1.23)
    t.body(JUNTA + 1.5, 0, -3.8, (12, 0, 0)); t.body(JUNTA + 3, 0, -4.0, (13, 0, 0)); t.head(JUNTA + 2, -2); t.head(JUNTA + 4, -7)
    # Over the head with everything in between, and down.
    t.hands(ALZA - 1, .127, .54, 1.16); t.body(ALZA - 1, 0, -4.4, (14, 0, 0))
    t.hands(BAJA - 1.5, .127, .24, 1.96); t.hands(BAJA, .127, .12, 2.02); t.body(BAJA - 1, 0, .6, (-13, 0, 0)); t.body(BAJA, 0, .8, (-16, 0, 0)); t.head(BAJA, 18)
    t.hands(BAJA + 1.6, .127, .64, 1.62); t.hands(BAJA + 3, .127, .74, .92, ease='QUAD', way='EASE_IN'); t.hands(SUELTA + 1.5, .127, .60, .42, ease='BACK', way='EASE_OUT')
    t.body(BAJA + 1.6, 0, -1.4, (14, 0, 0)); t.body(SUELTA + 1, 0, -5.8, (52, 0, 0), ease='BACK', way='EASE_OUT'); t.head(BAJA + 2, 2); t.head(SUELTA + 1, -34)
    feet(BAJA, 2.2, 3.4); feet(SUELTA + 1, 2.8, 4.6); feet(106, 2.8, 4.6)
    # It feels the blow in the ground, and gets up without hurry.
    t.body(CHOCA - 1, 0, -5.4, (49, 0, 0)); t.body(CHOCA + 1, 0, -6.2, (54, 0, 0)); t.body(CHOCA + 4, 0, -5.2, (48, 0, 0)); t.body(103, 0, -5.0, (46, 0, 0)); t.head(CHOCA + 1, -28); t.head(CHOCA + 4, -36); t.head(103, -34)
    t.hands(CHOCA + 1, .13, .60, .38); t.hands(CHOCA + 4, .14, .58, .48); t.hands(103, .18, .56, .52)
    t.body(110, 0, -1.8, (15, 0, 0)); t.head(110, -8); feet(112, .8, .8)
    for s in 'RL':
        t.arm(s, 110, 34, 8, 30)
    t.elbows(AGARRA, 1.6, .2); t.elbows(TOCA, 1.5, -.3); t.elbows(JUNTA, 1.6, -.2); t.elbows(SUELTA, 1.4, .1)


def halves(t):
    """How far each half is from the middle, in blocks from where it ends, and how the enemies in between are pressed."""
    for k, far, deep in ((0, 5.4, 1), (AGARRA, 5.4, 1), (CIERRA, 5.2, 1), (32, 4.6, 1), (37, 3.7, 1), (39.5, 3.9, 1), (45, 2.7, 1), (48, 2.1, 1), (50, 2.3, 1), (TOCA, .62, 1), (57.5, .74, 1.04), (62, .60, .96), (64.5, .64, .98), (69, .44, .88), (71, .49, .90), (JUNTA - 2.5, .32, .8),
                         (JUNTA, .07, .5), (JUNTA + 2, .12, .56), (JUNTA + 4, .07, .52), (ALZA, .08, .52), (SUELTA, .07, .5), (CHOCA, .07, .5), (FIN, .07, .5)):
        for name, side in (('valva.R', -1), ('valva.L', 1)):
            t.key(name, k, (side * far * 16, 0, 0), (0, 0, 0), (deep, 1, 1), ease='EXPO' if k == JUNTA - 2.5 else None, way='EASE_IN')
    for k, up in ((0, -ALTO + .98), (AGARRA, -ALTO + .98), (AGARRA + 3, -ALTO + 1.7), (22, -ALTO + 1.9), (TOCA - 4, 0), (TOCA, 0), (ALZA, -.05), (BAJA, .5), (SUELTA, .55), (CHOCA, -ALTO + .7), (FIN, -ALTO + .7)):
        t.key('nucleo', k, (0, 0, up * 16), (0, 0, 0), ease='QUAD' if k == SUELTA else None, way='EASE_IN')
    for k, wide in ((0, 1), (TOCA, 1), (60, .92), (64.5, .84), (66, .87), (69, .76), (71, .79), (JUNTA - 2.5, .68), (JUNTA, .40), (JUNTA + 2, .47), (JUNTA + 4, .42), (SUELTA, .44), (CHOCA, .44), (CHOCA + 1, 1), (FIN, 1)):
        t.key('grupo', k, (0, 0, 0), (0, 0, 0), (wide, 1 + (1 - wide) * .22, 1 + (1 - wide) * .22))


def camera(t):
    """Six shots, and then back to the eyes of the player."""
    a, b, c, d, e, g = CORTES
    # The hands come towards whoever looks.
    t.shot(a, (1.5, 2.3, 1.0), (0, .2, 1.25)); t.shot(a + 8, (1.1, 2.15, 1.15), (0, .3, 1.4)); t.shot(b - 1, (.95, 2.0, 1.2), (0, .3, 1.5), ease='CONSTANT')
    # From the ground, next to the enemies.
    t.shot(b, (3.3, LEJOS + 5.6, .35), (-.3, LEJOS - 1, 1.9)); t.shot(c - 1, (2.7, LEJOS + 6.4, .4), (-.2, LEJOS - 1, 2.7), ease='CONSTANT')
    # Between the hands: the game leaves the head out.
    t.shot(c, (0, -.42, 1.60), (0, LEJOS, ALTO - .8)); t.shot(d - 1, (0, -.26, 1.56), (0, LEJOS, ALTO - .3), ease='CONSTANT')
    # From behind them, with the caster at the back.
    t.shot(d, (1.7, LEJOS + 5.2, ALTO - .7), (0, LEJOS - 1, ALTO - .1)); t.shot(e - 1, (1.1, LEJOS + 4.0, ALTO - .5), (0, LEJOS - 1, ALTO), ease='CONSTANT')
    # The palms, from the side: they meet, go up and come down.
    t.shot(e, (1.75, 1.35, 1.45), (0, .42, 1.25)); t.shot(ALZA, (1.8, 1.2, 1.25), (0, .36, 1.3)); t.shot(BAJA, (2.0, 1.15, .9), (0, .2, 1.6)); t.shot(g - 1, (2.1, 1.2, .85), (0, .34, 1.15), ease='CONSTANT')
    # And the blow.
    t.shot(g, (6.4, LEJOS - 3.2, 1.6), (0, LEJOS, 3.0)); t.shot(CHOCA, (6.3, LEJOS - 3.2, 2.0), (0, LEJOS, .8)); t.shot(101, (6.0, LEJOS - 3.6, 4.0), (0, LEJOS, .1)); t.shot(107, (5.6, LEJOS - 4.2, 4.8), (0, LEJOS, 0)); t.shot(FIN, (4.4, LEJOS - 6.8, 4.6), (0, LEJOS, .3))


def enemy(rig, data):
    """A zombie to be crushed, which is not exported."""
    zombie, unit = esqueletos.skeleton('zombie', 'zombie', bipedo, data)
    thing = zombie.object
    del thing['arcane']
    bpy.context.view_layer.update()
    thing.parent, thing.parent_type, thing.parent_bone = rig.object, 'BONE', 'grupo'
    bone = rig.object.data.bones['grupo']
    thing.matrix_parent_inverse = (rig.object.matrix_world @ bone.matrix_local @ Matrix.Translation((0, bone.length, 0))).inverted()
    # Its back to the caster, so that its face can be seen while it is crushed.
    thing.matrix_basis = Matrix.Translation((0, -LEJOS, ALTO - .98))
    t = Fall(zombie, unit)
    t.trunk = lambda g: g not in zombie.free
    cuerpo(t, bipedo, {})
    # The same clips, one after the other and at their time.
    move = TOCA - ANTES - APRIETA
    for curve in t.curves():
        loop = [(k, curve.evaluate(1 + k % GIRO)) for k in range(0, TOCA - ANTES - AGARRA + 1, 2)]
        rest = curve.evaluate(0)
        late = [(k, curve.evaluate(k)) for k in range(APRIETA, PRESO + 1)] + [(PRESO + k, curve.evaluate(PRESO + k % BUCLE)) for k in range(1, CHOCA - JUNTA + 1)]
        for wave in list(curve.modifiers):
            curve.modifiers.remove(wave)
        for i in reversed(range(len(curve.keyframe_points))):
            curve.keyframe_points.remove(curve.keyframe_points[i], fast=True)
        for frame, value in [(0, rest), (AGARRA - 1, rest)] + [(AGARRA + 2 + k, v) for k, v in loop if AGARRA + 2 + k < TOCA - ANTES - 1] + [(k + move, v) for k, v in late] + [(CHOCA + 2, rest), (FIN, rest)]:
            curve.keyframe_points.insert(frame, value)


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    data = json.load(open(args[0]))
    if len(args) > 2:
        import construir
        marks = [('flota', 1), ('flota fin', 1 + GIRO), ('aprieta', APRIETA), ('preso', PRESO)]
        construir.build(args[1], data, [] if args[2] == 'cuerpos' else args[2:], cuerpo, marks, ULTIMO)
        sys.exit()
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start, scene.frame_end = 20, 0, FIN
    rig, _ = esqueletos.skeleton('player', 'player', bipedo, data)
    shell = pieces(rig)
    with open(os.path.join(os.path.dirname(os.path.abspath(args[1])), 'valva.json'), 'w') as file:
        json.dump(shell, file, ensure_ascii=False, separators=(',', ':'))
    scene.timeline_markers.new('escena', frame=0)
    scene.timeline_markers.new('escena fin', frame=FIN)
    for i, cut in enumerate(CORTES):
        scene.timeline_markers.new(f'toma {i + 1}', frame=cut)
    t = Colapso(rig, 1 / 16)
    caster(t)
    halves(t)
    camera(t)
    enemy(rig, data)
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
