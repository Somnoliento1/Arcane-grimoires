"""blender archivo.blend --background --python exportar.py -- carpeta

From inside Blender (Scripting tab, Run Script) it writes to a folder called `exportado` next to the .blend file.

Writes what the mod plays: for every mob, how each part of its model sits inside its parent on every tick.
Positions in pixels, angles in degrees, `bend` folds a limb in one piece at `knee` pixels from its pivot.
A track is a number when it never moves, otherwise frame, value, frame, value... with straight lines in between.
"""
import json
import math
import os
import sys

import bpy
from mathutils import Euler, Matrix, Vector

CHANNELS = ('x', 'y', 'z', 'rx', 'ry', 'rz', 'sx', 'sy', 'sz', 'bend')
SLACK = dict.fromkeys(('x', 'y', 'z'), .03) | dict.fromkeys(('rx', 'ry', 'rz', 'bend'), .3) | dict.fromkeys(('sx', 'sy', 'sz'), .004)
VANILLA = Matrix(((1, 0, 0, 0), (0, 0, 1, 0), (0, -1, 0, 24), (0, 0, 0, 16)))
GEO = Matrix(((-1, 0, 0, 0), (0, 0, 1, 0), (0, 1, 0, 0), (0, 0, 0, 16)))
SPACES = [m * (1 / 16) for m in (VANILLA, GEO)]
for m in SPACES:
    m[3][3] = 1


def read(rig, frames, scene):
    """@return part -> channel -> one value per frame, and how much the worst part had to be skewed to be exact"""
    info = json.loads(rig['arcane'])
    space = SPACES[info['geo']]
    back = space.inverted()
    parts = info['partes']
    rest = {}
    for part in parts:
        local = Matrix(part['local'])
        rest[part['n']] = rest[part['padre']] @ local if part['padre'] else local
    bones = {b.name: b.matrix_local.inverted() for b in rig.data.bones}
    out = {p['n']: {c: [] for c in CHANNELS} for p in parts}
    before = {}
    worst = 0
    for part in parts:
        local = Matrix(part['local'])
        before[part['n']] = local.to_euler('XYZ')
    loose = {info['raiz']: 'root', info['cadera']: 'hips', **info['bloques']} if 'raiz' in info else {}
    for name in loose.values():
        out[name] = {c: [] for c in CHANNELS}
        before[name] = Euler()
    for frame in frames:
        scene.frame_set(frame)
        posed = {}
        ground = Matrix.Identity(4)
        if loose:
            # The game leans the ground and lowers the hips itself, so everything else is measured from there.
            up = SPACES[1]
            moved = {bone: up.inverted() @ rig.pose.bones[bone].matrix @ bones[bone] @ up for bone in loose}
            root = moved[info['raiz']]
            hips = Matrix.Translation((root.inverted() @ moved[info['cadera']] @ (up.inverted() @ rig.data.bones[info['cadera']].head_local))
                                      - up.inverted() @ rig.data.bones[info['cadera']].head_local)
            for bone, name in loose.items():
                above = rig.data.bones[bone].parent
                local, pivot = moved[bone], up.inverted() @ rig.data.bones[bone].head_local
                if above and above.name in moved:
                    local = moved[above.name].inverted() @ local
                if bone == info['raiz']:
                    local, pivot = root, Vector()
                elif bone == info['cadera']:
                    local = hips
                euler = before[name] = local.to_quaternion().to_euler('XYZ', before[name])
                for channel, value in zip(CHANNELS, [*(local @ pivot - pivot), *(math.degrees(a) for a in euler), *local.to_scale(), 0]):
                    out[name][channel].append(value)
            ground = (up @ root @ hips @ up.inverted()).inverted()
        for part in parts:
            name = part['n']
            world = back @ ground @ rig.pose.bones['m.' + name].matrix @ bones['m.' + name] @ space @ rest[name]
            posed[name] = world
            local = posed[part['padre']].inverted() @ world if part['padre'] else world
            at, turn, size = local.decompose()
            euler = before[name] = turn.to_euler('XYZ', before[name])
            flat = Matrix.LocRotScale(None, turn, size).to_3x3()
            worst = max(worst, max(abs(a - b) for x, y in zip(flat, local.to_3x3()) for a, b in zip(x, y)))
            if info['geo']:
                pivot = Vector(part['pivote'])
                at = local @ pivot - pivot
                at.x = -at.x
            values = [*at, *(math.degrees(a) for a in euler), *size, 0]
            if part['dobla']:
                upper, lower = (rig.pose.bones[b].matrix @ bones[b] for b in part['dobla'])
                # The fold happens around the part's own X axis.
                own = space @ rest[name]
                fold = (own.inverted() @ upper.inverted() @ lower @ own).to_3x3()
                values[-1] = math.degrees(math.atan2(fold[2][1], fold[1][1]))
            for channel, value in zip(CHANNELS, values):
                out[name][channel].append(value)
    knees = {p['n']: p['rodilla'] for p in parts if p['dobla']}
    return info, out, knees, worst


def thin(values, slack):
    """Leaves out the frames that a straight line already gives."""
    if max(values) - min(values) < slack:
        return round(values[0], 2)
    keep = {0, len(values) - 1}
    todo = [(0, len(values) - 1)]
    while todo:
        a, b = todo.pop()
        far, at = 0, None
        for i in range(a + 1, b):
            off = abs(values[a] + (values[b] - values[a]) * (i - a) / (b - a) - values[i])
            if off > far:
                far, at = off, i
        if far > slack:
            keep.add(at)
            todo += [(a, at), (at, b)]
    digits = 3 if slack < .01 else 2 if slack < .1 else 1
    return [v for i in sorted(keep) for v in (i, round(values[i], digits))]


def same(a, b):
    return a.keys() == b.keys() and all(abs(x - y) < SLACK[c] * 3 for p in a for c in CHANNELS for x, y in zip(a[p][c], b[p][c]))


def main(folder):
    scene = bpy.context.scene
    marks = {m.name: m.frame for m in sorted(scene.timeline_markers, key=lambda m: m.frame)} | {'fin': scene.frame_end}
    frames = range(scene.frame_end + 1)
    os.makedirs(folder, exist_ok=True)
    index, written = {}, []
    # Everything else would be evaluated on every frame too.
    rigs = sorted((o for o in bpy.data.objects if 'arcane' in o), key=lambda o: list(bpy.data.objects).index(o))
    for o in bpy.data.objects:
        o.hide_viewport = True
    for rig in rigs:
        rig.hide_viewport = False
        info, tracks, knees, worst = read(rig, frames, scene)
        rig.hide_viewport = True
        name = info['mob']
        twin = next((n for n, g, t in written if g == info['geo'] and same(t, tracks)), None)
        if twin:
            index[name] = twin
            continue
        written.append((name, info['geo'], tracks))
        index[name] = name
        parts, pivots = {}, {p['n']: p['pivote'][1] for p in info['partes']}
        for part, channels in tracks.items():
            if part in info.get('fuera', ()):
                continue
            entry = {}
            for channel, values in channels.items():
                track = thin(values, SLACK[channel])
                if track != (1 if channel[0] == 's' else 0):
                    entry[channel] = track
            if part in knees and 'bend' in entry:
                entry['knee'] = round(knees[part], 2)
            if info['geo']:
                entry['pivot'] = round(pivots[part], 2)     # to fit the young ones
            parts[part] = entry
        lines = ',\n'.join(f'  {json.dumps(p)}: {json.dumps(e, separators=(",", ":"))}' for p, e in parts.items())
        mine = {mark: frame for mark, frame in marks.items() if not info.get('sin') or not mark.startswith(info['sin'])}
        with open(os.path.join(folder, name + '.json'), 'w', newline='\n') as file:
            file.write(f'{{"marks": {json.dumps(mine)}, "parts": {{\n{lines}\n}}}}\n')
        if worst > .02:
            print(f'{name}: sesgo {worst:.3f}')
    return index


if __name__ == '__main__':
    target = sys.argv[sys.argv.index('--') + 1] if '--' in sys.argv else bpy.path.abspath('//exportado')
    index = main(target)
    path = os.path.join(target, 'index.json')
    if len(index) == 1 and not os.path.exists(path):
        sys.exit()
    old = json.load(open(path)) if os.path.exists(path) else {}
    index = json.loads(bpy.context.scene.get('alias', '{}')) | index
    with open(path, 'w', newline='\n') as file:
        json.dump(dict(sorted({**old, **index}.items())), file, indent=1)
        file.write('\n')
    print(len(index), 'mobs,', len(set(index.values())), 'animaciones')
