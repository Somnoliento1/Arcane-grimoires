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
from rig import tidy_view


def build(out, data, wanted, perform, marks, last):
    """Every mob in one file. @param perform animates one of them: its rig, the choreography of its body and the options of that"""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.fps, scene.frame_start, scene.frame_end = 20, 0, last
    for name, frame in marks:
        scene.timeline_markers.new(name, frame=frame)
    rows = {}
    for name, (source, dance, options) in table.TODOS.items():
        if wanted and name not in wanted:
            continue
        start = time.time()
        rig, unit = skeleton(name, source, dance, data)
        take = Fall(rig, unit)
        take.trunk = lambda g, r=rig: g not in r.free
        take.trunk_and_head = lambda g, r=rig: g not in r.free or r.head and g.startswith('m.' + r.head)
        never = perform(take, dance, options)
        if never:
            # The marks that this body has no poses for.
            rig.object['arcane'] = json.dumps(json.loads(rig.object['arcane']) | {'sin': never})
        rows.setdefault(dance.__name__, []).append(rig.object)
        print(f'{name}: {len(list(take.curves()))} curvas, {time.time() - start:.1f} s', flush=True)
    # A collection for each kind of body, all on shelves as wide as the eye can take in, with the biggest ones at the back.
    sizes = {}
    for kind, rigs in rows.items():
        group = bpy.data.collections.new(kind)
        scene.collection.children.link(group)
        for rig in rigs:
            mesh = bpy.data.objects[rig.name + '.malla']
            sizes[rig] = [max(abs(c[i]) for c in mesh.bound_box) + .4 for i in range(2)]
            for thing in (rig, mesh):
                scene.collection.objects.unlink(thing)
                group.objects.link(thing)
            rig.show_name = True
    shelves = [[]]
    for rig in sorted(sizes, key=lambda r: max(sizes[r]) > 2.2):
        if sum(2 * sizes[r][0] for r in shelves[-1]) > 26:
            shelves.append([])
        shelves[-1].append(rig)
    back = 0
    for shelf in shelves:
        deep = max(sizes[r][1] for r in shelf)
        across = -sum(sizes[r][0] for r in shelf)
        for rig in shelf:
            rig.location = (across + sizes[rig][0], back + deep, 0)
            across += 2 * sizes[rig][0]
        back += 2 * deep
    text = bpy.data.texts.new('exportar.py')
    text.write(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'exportar.py')).read())
    scene['alias'] = json.dumps(table.ALIAS)
    scene.frame_set(0)
    tidy_view()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(out), compress=True)


if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    build(args[1], json.load(open(args[0])), args[2:], lambda take, dance, options: dance(take, **options),
          (('cae', 0), ('aguanta', CAE), ('se levanta', CAE + AGUANTA)), FIN)
