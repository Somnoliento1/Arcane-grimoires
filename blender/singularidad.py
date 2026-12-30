"""blender --background --python singularidad.py -- mobs.json singularidad-personal.blend

Singularidad Personal: the player tears six blocks out of the ground, crushes them between the hands until all that is left is
a black point, sends it overhead and pulls everything down. Every stretch of the timeline is one animation, from the marker
with its name to the one that ends in "fin". The ones that repeat start and end alike.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy

import esqueletos
from estructuras import bipedo
from orbita import Orbita
from rig import tidy_view

TRAMOS = (('arranca', 28), ('flota', 48), ('tiembla', 12), ('hunde', 10), ('apaga', 14))
# As in GravityWell: the tick in which the zone opens, how high the point stays and how far away the blocks come from, in blocks.
ABRE, ALTO, ORIGEN = 16, 2.7, 2.3
PIEDRAS = 6
SIZES = (.5, .42, .47, .53, .4, .45)
MANOS = (0, -.92, 1.22)                     # between the hands
NADA = .03                                  # the smallest that anything gets, so that it can still be measured


def place(i):
    """Where a block comes from. Stone 0 starts in front, a bit to the right, and the rest follow towards the right hand."""
    a = 2 * math.pi * (i + .5) / PIEDRAS
    return -math.sin(a) * ORIGEN, -math.cos(a) * ORIGEN


def pieces(rig):
    bpy.context.view_layer.objects.active = rig.object
    bpy.ops.object.mode_set(mode='EDIT')
    rig.edit = rig.object.data.edit_bones
    rig.control('nucleo', (0, 0, ALTO), None, .5)
    rig.control('disco', (0, 0, ALTO), 'nucleo', .8)
    for i in range(PIEDRAS):
        rig.control(f'piedra.{i}', (*place(i), 0), None, .3)
    bpy.ops.object.mode_set(mode='OBJECT')
    rig.pose = rig.object.pose.bones
    spots = [(f'piedra.{i}', (*place(i), 0), (SIZES[i] / 2,) * 3, ('tierra', (.36, .25, .17, 1))) for i in range(PIEDRAS)]
    spots += [('nucleo', (0, 0, ALTO), (.17, .17, .17), ('nada', (.01, 0, .02, 1)))]
    spots += [('disco', (.42 * math.cos(a), .42 * math.sin(a), ALTO), (.05, .05, .03), ('luz', (.68, .47, .93, 1))) for a in (math.pi * k / 5 for k in range(10))]
    for name in ('nucleo', 'disco', *(f'piedra.{i}' for i in range(PIEDRAS))):
        rig.pose[name].rotation_mode = 'XYZ'
    for name, (x, y, z), (a, b, c), (tone_name, tone) in spots:
        mesh = bpy.data.meshes.new(name)
        corners = [(x + p, y + q, z + r) for p in (-a, a) for q in (-b, b) for r in (-c, c)]
        mesh.from_pydata(corners, [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
        for label, color in ((tone_name, tone), ('pasto', (.35, .55, .25, 1))):
            material = bpy.data.materials.get(label) or bpy.data.materials.new(label)
            material.diffuse_color = color
            mesh.materials.append(material)
        mesh.polygons[5].material_index = 1 if name.startswith('piedra') else 0
        cube = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(cube)
        cube.vertex_groups.new(name=name).add(range(8), 1, 'REPLACE')
        cube.parent = rig.object
        cube.modifiers.new('esqueleto', 'ARMATURE').object = rig.object
        rig.object.data.bones[name].use_deform = True
    info = json.loads(rig.object['arcane'])
    info['mob'] = 'singularidad'
    # The game copies these from the part they cover.
    info['fuera'] = [p for p in rig.parts if p in ('hat', 'ear', 'jacket', 'cloak') or p.endswith(('_sleeve', '_pants'))]
    info['raiz'] = 'raiz'
    info['cadera'] = 'cuerpo'
    info['bloques'] = {'nucleo': 'core', 'disco': 'disc', **{f'piedra.{i}': f'stone_{i}' for i in range(PIEDRAS)}}
    rig.object['arcane'] = json.dumps(info)


class Singularidad(Orbita):
    """Places in pixels, angles in degrees. Forward is -y and the right hand is at -x."""

    def core(self, frame, at=(0, 0, ALTO), size=1., flat=0., rot=(0, 0, 0), ease=None, way='AUTO'):
        """@param at place, in blocks @param flat how squashed it is"""
        x, y, z = at
        wide = size * (1 + flat * .5)
        self.key('nucleo', frame, (x * 16, y * 16, (z - ALTO) * 16), rot, (wide, wide, size * (1 - flat)), ease, way)

    def disc(self, frame, x=14, y=-9): self.key('disco', frame, rot=(x, y, 0))

    def rock(self, i, frame, at, rot=(0, 0, 0), size=1., ease=None, way='AUTO'):
        """@param at place, in blocks"""
        x, y = place(i)
        self.key(f'piedra.{i}', frame, ((at[0] - x) * 16, (at[1] - y) * 16, at[2] * 16), rot, (size,) * 3, ease, way)


def dance(t):
    at, frame = {}, 0
    for name, length in TRAMOS:
        at[name] = frame
        bpy.context.scene.timeline_markers.new(name, frame=frame)
        bpy.context.scene.timeline_markers.new(name + ' fin', frame=frame + length)
        frame += length + 3
    bpy.context.scene.frame_end = frame - 3
    long = dict(TRAMOS)
    f = at['arranca']

    # --- The blocks: out of the ground, around the caster and into the hands ---
    for i in range(PIEDRAS):
        x, y = place(i)
        d, under = i * .35, -SIZES[i] / 2 - .04
        way = 1 if i % 2 else -1
        t.rock(i, f, (x, y, under)); t.rock(i, f + 1.5 + d * .4, (x, y, under))
        t.rock(i, f + 2.3 + d * .4, (x, y, under + .1), (6, -5, 0)); t.rock(i, f + 3 + d * .4, (x, y, under + .06), (-6, 5, 0))
        # They do not come straight: they fall towards the hands while they go around.
        turn = math.radians(38)
        side = (x * math.cos(turn) - y * math.sin(turn), x * math.sin(turn) + y * math.cos(turn))
        t.rock(i, f + 6 + d, (side[0] * .72 + MANOS[0] * .28, side[1] * .72 + MANOS[1] * .28, .85 + .12 * (i % 3)), (way * 60, 30, way * 40))
        close = 2 * math.pi * (i + .5) / PIEDRAS + turn + .9
        ring = (MANOS[0] - math.sin(close) * .34, MANOS[1] - math.cos(close) * .2, MANOS[2] + .26 * math.cos(close * 2))
        t.rock(i, f + 8.6 + d * .7, ring, (way * 130, 60, way * 95), .8)
        # Crushed.
        t.rock(i, f + 10.6 + d * .4, tuple(a + (b - a) * .35 for a, b in zip(MANOS, ring)), (way * 200, 90, way * 150), .4)
        t.rock(i, f + 12, MANOS, (way * 260, 120, way * 190), NADA, ease='CONSTANT')
        t.rock(i, bpy.context.scene.frame_end, MANOS, (way * 260, 120, way * 190), NADA)

    # --- The point ---
    t.core(f, MANOS, NADA); t.core(f + 9, MANOS, NADA); t.core(f + 10.5, MANOS, .75, rot=(0, 0, 60))
    t.core(f + 11.5, MANOS, 1.5, rot=(0, 0, 120)); t.core(f + 12.5, MANOS, .8, .1, rot=(0, 0, 170))
    t.core(f + 14, (0, -.18, ALTO + .22), 1, -.25, (0, 0, 260)); t.core(f + ABRE - 1, (0, 0, ALTO + .3), 1.1, 0, (0, 0, 300))
    # This is when everything starts to weigh.
    t.core(f + ABRE, (0, 0, ALTO - .28), 1.35, .42, (0, 0, 330)); t.core(f + ABRE + 3, (0, 0, ALTO + .1), .92, -.12, (0, 0, 352)); t.core(f + ABRE + 6, (0, 0, ALTO - .04), 1.05, .04, (0, 0, 360))
    t.core(f + long['arranca'], rot=(0, 0, 360))
    # What goes around it leans. The game makes it turn.
    for name, length in TRAMOS:
        t.disc(at[name]); t.disc(at[name] + length)
    t.disc(f + 12, 70, 30); t.disc(f + ABRE - 1, 34, -20); t.disc(f + ABRE + 1, 0, 0); t.disc(f + ABRE + 5, 22, -14)

    g = at['flota']
    for k in range(13):
        w = lambda size, ahead=0., times=1: size * math.sin(2 * math.pi * (k / 12 * times + ahead))
        t.core(g + k * 4, (w(.05, .25), w(.04, 0, 2), ALTO + w(.08)), 1 + w(.04, .1, 3), 0, (w(9, .2), w(9, .45), 360 * k / 12))
        t.disc(g + k * 4, 14 + w(5), -9 + w(5, 0, 2))
    g = at['tiembla']
    for k in range(13):
        w = lambda size, ahead=0., times=1: size * math.sin(2 * math.pi * (k / 12 * times + ahead))
        t.core(g + k, (w(.05, .1, 3), w(.05, .4, 2), ALTO - .1 + w(.06, .2, 4)), .95 + w(.16, 0, 3), w(.1, .3, 2), (w(14, .1, 2), w(14, .4, 3), 30 * k))
    # Something came in and is brought down.
    g = at['hunde']
    t.core(g); t.core(g + 1, (0, 0, ALTO + .08), 1.05, -.12, ease='QUAD', way='EASE_IN'); t.core(g + 3, (0, 0, ALTO - .32), 1.25, .45, ease='BACK', way='EASE_OUT')
    t.core(g + 6, (0, 0, ALTO + .06), .95, -.1); t.core(g + 10)
    t.disc(g + 3, 2, 0); t.disc(g + 6, 20, -13)
    # It gives back what it swallowed, and closes.
    g = at['apaga']
    t.core(g); t.core(g + 3, (0, 0, ALTO + .06), .7, -.1); t.core(g + 6, (0, 0, ALTO), 1.7, .1, ease='QUAD', way='EASE_IN'); t.core(g + 9, (0, 0, ALTO), NADA); t.core(g + 14, (0, 0, ALTO), NADA)

    # --- The caster ---
    t.stand(f, f + 28, *(at[n] + k for n in ('flota', 'tiembla', 'hunde', 'apaga') for k in (0, long[n])))
    # Reaches out low, calls the ground and closes the hands on it.
    t.body(f + 3, .2, -2.8, (13, 0, 0)); t.body(f + 6, -.2, -1.2, (-4, 0, 0)); t.body(f + 9, .5, -2.4, (12, 0, 4)); t.body(f + 10, .5, -2.7, (14, 0, -4)); t.body(f + 11, .5, -2.9, (16, 0, 3)); t.body(f + 12, .4, -2.5, (13, 0, 0))
    t.head(f + 3, 2); t.head(f + 6, -4); t.head(f + 9, 12); t.head(f + 11, 16); t.head(f + 12, 10)
    t.feet(f + 3, 1.2, .8); t.feet(f + 12, 1.2, .8)
    for s in 'RL':
        a = 1 if s == 'R' else -1
        t.arm(s, f + 3, 8, 52, 16); t.arm(s, f + 6, 46, 62, 20)
        t.arm(s, f + 9, 74, 4, 44); t.arm(s, f + 10, 77, -4, 47 + a * 5); t.arm(s, f + 11, 75, -11, 50 - a * 5); t.arm(s, f + 12, 78, -8, 46)
        # Up with it, and everything down.
        t.arm(s, f + 14, 168, -6, 14); t.arm(s, f + ABRE - 1, 174, -4, 8)
        t.arm(s, f + ABRE, 96, 22, 6); t.arm(s, f + ABRE + 1, 16, 38, 6, ); t.arm(s, f + ABRE + 3, 4, 44, 10); t.arm(s, f + ABRE + 6, 8, 38, 14)
    t.body(f + 14, -.5, .3, (-11, 0, 0)); t.body(f + ABRE - 1, -.5, .5, (-13, 0, 0))
    t.body(f + ABRE + 1, .6, -4.6, (24, 0, 0), ease='BACK', way='EASE_OUT'); t.body(f + ABRE + 3, .5, -4.2, (21, 0, 0)); t.body(f + ABRE + 6, .3, -3, (13, 0, 0))
    t.head(f + 14, -22); t.head(f + ABRE - 1, -26); t.head(f + ABRE + 1, 6); t.head(f + ABRE + 3, -14); t.head(f + ABRE + 6, -10)
    t.feet(f + 14, 1, .6); t.feet(f + ABRE, 1.9, 1.1); t.feet(f + ABRE + 6, 1.9, 1.1)
    # Closes the fist over it.
    g = at['apaga']
    t.body(g + 4, -.2, -.6, (-5, 0, 10)); t.head(g + 4, -16, 0, -6); t.arm('R', g + 4, 158, 8, 18); t.arm('R', g + 6, 162, 4, 40); t.arm('L', g + 4, 8, 14, 18)
    t.body(g + 9, .2, -1.1, (6, 0, -4)); t.head(g + 9, 2); t.arm('R', g + 9, 60, 14, 50); t.arm('L', g + 9, 4, 10, 14)


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    data = json.load(open(args[0]))
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start = 20, 0
    rig, _ = esqueletos.skeleton('player', 'player', bipedo, data)
    pieces(rig)
    dance(Singularidad(rig, 1 / 16))
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
