"""python derrumbe.py derrumbe.json            the simulations for the game
   python derrumbe.py - hoja 11/4               some moments of the fourth try of the one of 11 blocks, in hoja0.png, hoja1.png...

How a pillar comes down once Excalibur takes its foot away: a simulation with the rigid bodies of Blender, one for every height.
A pillar is a stack of drums of two by two blocks, over the gap that the beam left. The light drags it along, it leans, and it
breaks while it falls. Blender's X is where the beam goes, and Z is up. One frame is one tick.
It writes, for every height, where each drum is on every tick (hundredths of a block) and how it is turned (thousandths, w x y z).
It needs Blender as a module of Python (pip install bpy).
"""
import json
import math
import os
import random
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor

import bpy
from mathutils import Euler, Matrix, Quaternion, Vector

HUECO = 3          # blocks of the pillar that the beam took away
ALTOS = range(1, 17)
TIEMBLA = 7        # ticks that it leans before it breaks
FIN = 70
GRAVEDAD = 21
INTENTOS = 20      # of each height, and the lowest heap nearest to its foot is kept


def escena():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    s.render.fps, s.frame_start, s.frame_end = 20, 1, FIN + 1
    s.gravity = (0, 0, -GRAVEDAD)
    bpy.ops.rigidbody.world_add()
    s.rigidbody_world.substeps_per_frame, s.rigidbody_world.solver_iterations = 24, 40
    s.rigidbody_world.point_cache.frame_end = FIN + 1
    return s


def bloque(nombre, lados, centro, tipo, roce):
    bpy.ops.mesh.primitive_cube_add(size=1, location=centro)
    o = bpy.context.object
    o.name = nombre
    o.data.transform(Matrix.Diagonal((*lados, 1)))
    bpy.ops.rigidbody.object_add(type=tipo)
    b = o.rigid_body
    b.collision_shape, b.friction, b.restitution, b.use_margin, b.collision_margin = 'BOX', roce, .08, True, .01
    return o


def simular(alto, intento):
    azar = random.Random(alto * 71 + intento * 1009)
    s = escena()
    bloque('piso', (60, 60, 2), (0, 0, -1), 'PASSIVE', 2.6)
    tambores = []
    pie = Vector((0, 0, HUECO))
    # Nearly straight down: the tall ones would reach the next pillar if they leaned like the short ones.
    inclina = math.radians(1 + 24 / (alto + 1))
    for i in range(alto):
        o = bloque(f'tambor{i}', (1.96, 1.96, .985), (0, 0, HUECO + i + .5), 'ACTIVE', .34)
        o.rotation_mode = 'QUATERNION'
        b = o.rigid_body
        b.mass, b.linear_damping, b.angular_damping = 5, .02, .06
        b.use_deactivation = True
        # Every joint opens a bit on its own.
        suelto = Euler((azar.uniform(-.07, .07), azar.uniform(-.07, .07), azar.uniform(-.2, .2)))
        fuera = (azar.uniform(-.3, .3), azar.uniform(-.3, .3))
        for f in range(1, TIEMBLA + 2):
            u = ((f - 1) / TIEMBLA) ** 2.2
            # The foot goes with the beam and the top stays behind, so it folds.
            giro = Euler((azar.uniform(-.004, .004), inclina * u, 0)).to_quaternion()
            hondo = Vector((0, 0, i + .5))
            empuje = Vector(((.55 * math.exp(-i / 3) + fuera[0]) * u, fuera[1] * u, -.25 * u))
            o.location = pie + giro @ hondo + empuje
            o.rotation_quaternion = giro @ Quaternion().slerp(suelto.to_quaternion(), u)
            o.keyframe_insert('location', frame=f)
            o.keyframe_insert('rotation_quaternion', frame=f)
        b.kinematic = True
        b.keyframe_insert('kinematic', frame=1)
        b.kinematic = True
        b.keyframe_insert('kinematic', frame=TIEMBLA)
        b.kinematic = False
        b.keyframe_insert('kinematic', frame=TIEMBLA + 1)
        tambores.append(o)
    cuadros = []
    for f in range(1, FIN + 2):
        s.frame_set(f)
        dg = bpy.context.evaluated_depsgraph_get()
        cuadros.append([o.evaluated_get(dg).matrix_world.copy() for o in tambores])
    return s, tambores, cuadros


def exportar(cuadros):
    """Of the game: x along the beam, y up, z to its right."""
    piezas = []
    for i in range(len(cuadros[0])):
        lugar, giro, antes = [], [], None
        for m in cuadros:
            p, q, _ = m[i].decompose()
            if antes and antes.dot(q) < 0:
                q = -q
            antes = q
            lugar += [round(p.x * 100), round(p.z * 100), round(-p.y * 100)]
            giro += [round(v * 1000) for v in (q.w, q.x, q.z, -q.y)]
        piezas.append({'lugar': lugar, 'giro': giro})
    return piezas


def hoja(s, tambores, cuadros, salida):
    s.render.engine = 'BLENDER_WORKBENCH'
    s.render.resolution_x, s.render.resolution_y = 480, 480
    cam = bpy.data.objects.new('camara', bpy.data.cameras.new('camara'))
    s.collection.objects.link(cam)
    cam.location, s.camera = (3, -26, 7), cam
    cam.rotation_euler = (math.radians(87), 0, math.radians(0))
    cam.data.lens = 40
    for i, f in enumerate((1, 7, 12, 16, 20, 25, 32, 45, 71)):
        s.frame_set(f)
        s.render.filepath = f'{salida}{i}.png'
        bpy.ops.render.render(write_still=True)


def alcance(cuadros):
    return max(math.hypot(*m.translation.xy) for m in cuadros[-1])


def main():
    a = sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else sys.argv[1:]
    if len(a) == 3:
        alto, _, intento = a[2].partition('/')
        s, tambores, cuadros = simular(int(alto), int(intento or 0))
        hoja(s, tambores, cuadros, a[1])
    elif len(a) == 4:
        cuadros = simular(int(a[1]), int(a[2]))[2]
        quieto = max((m.translation - n.translation).length for m, n in zip(cuadros[-1], cuadros[-6]))
        # The top of the heap, half a second before the end: a pillar that lands on its foot and stays does not count.
        monton = max(m.translation.z for m in cuadros[-12])
        json.dump({'nota': alcance(cuadros) + 2 * quieto + 5 * max(0, monton - 1.6), 'lejos': alcance(cuadros), 'monton': monton, 'piezas': exportar(cuadros)}, open(a[0], 'w'))
    else:
        # Blender does not get over a second world of rigid bodies: a process of its own for each.
        with tempfile.TemporaryDirectory() as carpeta, ThreadPoolExecutor(os.cpu_count()) as cola:
            def uno(caso):
                salida = os.path.join(carpeta, '%d-%d' % caso)
                subprocess.run([sys.executable, os.path.abspath(__file__), salida, *map(str, caso), 'uno'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
                return caso, json.load(open(salida))
            clips = {}
            for (alto, intento), clip in cola.map(uno, [(alto, i) for alto in ALTOS for i in range(INTENTOS)]):
                if alto not in clips or clip['nota'] < clips[alto][1]['nota']:
                    clips[alto] = intento, clip
        for alto, (intento, clip) in clips.items():
            print(f"{alto}: intento {intento}, llega a {clip['lejos']:.1f} bloques, montón de {clip['monton'] + .5:.1f}")
        json.dump({'hueco': HUECO, 'fin': FIN, 'altos': {alto: clip['piezas'] for alto, (_, clip) in clips.items()}}, open(a[0], 'w'), separators=(',', ':'))
        return
    # And it falls when it closes.
    sys.stdout.flush()
    os._exit(0)


if __name__ == '__main__':
    main()
