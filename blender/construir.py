"""blender --background --python construir.py -- mobs.json salida.blend [mob ...]"""
import json
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from anim import FIN, CAE, AGUANTA
import mobs as table
from esqueletos import skeleton
from estructuras import Fall

args = sys.argv[sys.argv.index('--') + 1:]
data = json.load(open(args[0]))
wanted = args[2:]

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.fps, scene.frame_start, scene.frame_end = 20, 0, FIN
for name, frame in (('cae', 0), ('aguanta', CAE), ('se levanta', CAE + AGUANTA)):
    scene.timeline_markers.new(name, frame=frame)
place = 0
for name, (source, dance, options) in table.TODOS.items():
    if wanted and name not in wanted:
        continue
    start = time.time()
    rig, unit = skeleton(name, source, dance, data)
    take = Fall(rig, unit)
    take.trunk = lambda g, r=rig: g not in r.free
    take.trunk_and_head = lambda g, r=rig: g not in r.free or r.head and g.startswith('m.' + r.head)
    dance(take, **options)
    # Side by side, in rows of twelve.
    rig.object.location = ((place % 12) * 4.5, (place // 12) * 6, 0)
    place += 1
    print(f'{name}: {len(list(take.curves()))} curvas, {time.time() - start:.1f} s', flush=True)
text = bpy.data.texts.new('exportar.py')
text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
scene['alias'] = json.dumps(table.ALIAS)
scene.frame_set(0)
bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(args[1]), compress=True)
