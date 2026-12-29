"""Builds a Blender armature for any mob of the game, with controls that mean the same on all of them.

Scene: 1 unit = 1 block, 20 frames per second (1 frame = 1 tick), mobs look towards -Y and their right side is -X.
Controls (all with world axes): `cuerpo` moves everything, `cabeza` the head, `pie.*` and `mano.*` are the points where
legs and arms are held by inverse kinematics. Every part of the game's model has its own bone, called `m.` and the name of the part.
"""
import json
import math
import re

import bpy
from mathutils import Euler, Matrix, Vector

# Model space is in pixels with y down and the ground at 24.
VANILLA = Matrix(((1, 0, 0, 0), (0, 0, 1, 0), (0, -1, 0, 24), (0, 0, 0, 16))) * (1 / 16)
VANILLA[3][3] = 1
# GeckoLib space is in pixels with y up.
GEO = Matrix(((-1, 0, 0, 0), (0, 0, 1, 0), (0, 1, 0, 0), (0, 0, 0, 16))) * (1 / 16)
GEO[3][3] = 1


def turn(x, y, z):
    return Matrix.Rotation(z, 4, 'Z') @ Matrix.Rotation(y, 4, 'Y') @ Matrix.Rotation(x, 4, 'X')


class Part:
    def __init__(self, name, parent, local, faces, pivot=None):
        self.name, self.parent, self.local, self.faces = name, parent, local, faces
        self.pivot = pivot or Vector()          # GeckoLib only
        self.world = (parent.world if parent else Matrix.Identity(4)) @ local


def vanilla(entry, idle):
    """Parts of a model written by the game. `idle` names the models that are only right after their idle animation."""
    parts = {}
    for path, data in sorted(entry['main']['parts'].items(), key=lambda e: e[0].count('/')):
        x, y, z, rx, ry, rz = (data['idle'] if idle else data['rest'])[:6]
        if idle and abs(ry) < .2 and path.split('/')[-1].startswith('head'):
            ry = 0
        parent = parts.get(path.rpartition('/')[0])
        faces = [[(Vector(v[:3]), v[3:]) for v in quad] for cube in data['cubes'] for quad in cube]
        parts[path] = Part(path, parent, Matrix.Translation((x, y, z)) @ turn(rx, ry, rz), faces)
        parts[path].hidden = data.get('hidden', False)
    return parts, VANILLA


def geo(path):
    """Parts of a Bedrock model, in the space where GeckoLib animates them."""
    bones = json.load(open(path))['minecraft:geometry'][0]['bones']
    parts, waiting = {}, list(bones)
    while waiting:
        bone = waiting.pop(0)
        if bone.get('parent') and bone['parent'] not in parts:
            waiting.append(bone)
            continue
        px, py, pz = bone.get('pivot', (0, 0, 0))
        rx, ry, rz = (math.radians(a) for a in bone.get('rotation', (0, 0, 0)))
        pivot = Vector((-px, py, pz))
        rest = turn(-rx, -ry, rz)
        faces = []
        for cube in bone.get('cubes', ()):
            ox, oy, oz = cube['origin']
            sx, sy, sz = cube['size']
            grow = cube.get('inflate', 0)
            low, high = Vector((-ox - sx - grow, oy - grow, oz - grow)), Vector((-ox + grow, oy + sy + grow, oz + sz + grow))
            place = Matrix.Identity(4)
            if cube.get('rotation'):
                cx, cy, cz = cube.get('pivot', (0, 0, 0))
                ax, ay, az = (math.radians(a) for a in cube['rotation'])
                place = Matrix.Translation((-cx, cy, cz)) @ turn(-ax, -ay, az) @ Matrix.Translation((cx, -cy, -cz))
            corner = [place @ Vector((x, y, z)) for x in (low.x, high.x) for y in (low.y, high.y) for z in (low.z, high.z)]
            for quad in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)):
                faces.append([(corner[i], (0, 0)) for i in quad])
        # The matrix takes points as written in the file, so the pivot is undone at the end.
        parts[bone['name']] = Part(bone['name'], parts.get(bone.get('parent')),
                                   Matrix.Translation(pivot) @ rest @ Matrix.Translation(-pivot), faces, pivot)
        parts[bone['name']].hidden = False
    return parts, GEO


class Limb:
    """@param chain names of the parts: one piece, or upper, lower and maybe foot"""
    def __init__(self, tag, chain, fold, side, place='', also=(), end=None, single=False, hand=False):
        self.tag, self.chain, self.fold, self.side, self.place, self.also = tag, chain, fold, side, place, also
        self.end, self.single, self.hand = end, single, hand

    @property
    def target(self): return ('mano.' if self.hand else 'pie.') + self.tag
    @property
    def upper(self): return ('brazo.' if self.hand else 'muslo.') + self.tag
    @property
    def lower(self): return ('antebrazo.' if self.hand else 'pierna.') + self.tag


SIDE = {'R': -1, 'L': 1}
FOLDED = 2.6                                             # as far as a joint closes


class Rig:
    def __init__(self, name, parts, space, limbs, head=None, neck=(), hips=None, color=None, follow=None, floor=0, tool=None):
        """@param neck the parts between the body and the head, from the body up
        @param tool something in a hand that can also be held against the ground"""
        self.name, self.parts, self.space, self.limbs = name, parts, space, limbs
        self.floor = floor / 16
        self.bones = {}
        self.head = head
        follow = follow or {}
        # Parts without a shape that only group others do not hold anything.
        loose = {p for p, part in parts.items() if not part.faces and part.parent is None or p in ('root/bone',)}
        spots = {}
        for path, part in parts.items():
            spots[path] = space @ part.world @ part.pivot
        held = {}
        for limb in limbs:
            for path in (*limb.chain, *limb.also):
                held[path] = limb
        self.verts = {p: [space @ part.world @ v for face in part.faces for v, _ in face] for p, part in parts.items()}

        for limb in limbs:
            first = limb.chain[0]
            own = [v for p in (limb.chain if len(limb.chain) > 1 else (first,)) for q, vs in self.verts.items() if q == p for v in vs]
            box = lambda i: (min(v[i] for v in own) + max(v[i] for v in own)) / 2
            hip = spots[first].copy()
            if len(limb.chain) == 1:
                if limb.single:                         # a stiff leg that reaches out, like a spider's
                    far = max(own, key=lambda v: (v - hip).length)
                    near = [v for v in own if (v - far).length < .3]
                    limb.points = (hip, None, sum(near, Vector()) / len(near))
                else:
                    x, y = (box(0), hip.y)
                    foot = min(v.z for v in own)
                    limb.points = (Vector((x, y, hip.z)), Vector((x, y, (hip.z + foot) / 2)), Vector((x, y, foot)))
            else:
                knee = spots[limb.chain[1]].copy()
                if limb.end is not None:
                    foot = Vector(limb.end)
                elif len(limb.chain) > 2:
                    foot = spots[limb.chain[2]].copy()
                else:
                    foot = Vector((knee.x, knee.y, min(v.z for v in self.verts[limb.chain[1]])))
                limb.points = (hip, knee, foot)
        legs = [l for l in limbs if l.fold > 0] or limbs
        if hips is None:
            if legs:
                hips = sum((l.points[0] for l in legs), Vector()) / len(legs)
                hips.x = 0
            else:
                everything = [v for vs in self.verts.values() for v in vs]
                hips = Vector((0, 0, min(v.z for v in everything)))
        self.hips = Vector(hips)
        self.leg = max(self.hips.z - self.floor, .05)
        body = [v for p, vs in self.verts.items() if p not in held and p != head and not self.under(p, head) and not self.under_any(p, held) for v in vs]
        self.height = max((v.z for vs in self.verts.values() for v in vs), default=1)
        self.belly = max(0, min((v.z for v in body), default=0) - self.floor)
        self.front = min((v.y for v in body), default=0)
        self.back = max((v.y for v in body), default=0)
        self.width = max((v.x for v in body), default=.3)

        data = bpy.data.armatures.new(name)
        self.object = bpy.data.objects.new(name, data)
        bpy.context.scene.collection.objects.link(self.object)
        bpy.context.view_layer.objects.active = self.object
        bpy.ops.object.mode_set(mode='EDIT')
        self.edit = data.edit_bones
        self.control('raiz', (0, 0, self.floor), None, .5)
        self.control('cuerpo', self.hips, 'raiz', .4)
        parent = 'cuerpo'
        for i, spot in enumerate(neck):
            self.control(f'cuello.{i + 1}', spots[spot], parent, .25)
            parent = f'cuello.{i + 1}'
        if head:
            self.control('cabeza', spots[head], parent, .3)
        for limb in limbs:
            hip, knee, foot = limb.points
            if hip.x:
                limb.side = -1 if hip.x < 0 else 1
            if limb.single:
                self.segment(limb.upper, hip, foot, 'cuerpo')
            else:
                self.segment(limb.upper, hip, knee, 'cuerpo')
                self.segment(limb.lower, knee, foot, limb.upper)
            self.control(limb.target, foot, 'raiz', .2)
            if not limb.single:
                # Where the joint points, a little up for knees and down for elbows, so that it is clear with the limb straight ahead too.
                long, along = (knee - hip).length + (foot - knee).length, (foot - hip).normalized()
                self.control(limb.target + '.guia', hip + (along * -.5 * limb.fold - self.edit[limb.upper].z_axis * limb.fold) * 3 * long, 'cuerpo', .1)
                self.control(limb.target + '.ik', foot, 'raiz', .1)
            if len(limb.chain) > 2:
                self.control('planta.' + limb.target, foot, limb.lower, .15)
        for path, part in parts.items():
            limb = held.get(path)
            if limb and path in limb.chain:
                i = limb.chain.index(path)
                holder = (limb.upper, limb.lower, 'planta.' + limb.target)[i]
            elif limb:
                holder = limb.upper
            elif path == head:
                holder = 'cabeza'
            elif path in neck:
                holder = f'cuello.{neck.index(path) + 1}'
            elif follow and path in follow:
                holder = follow[path]
            elif part.parent and part.parent.name in self.bones and part.parent.name not in loose:
                holder = 'm.' + part.parent.name
            else:
                holder = 'cuerpo'
            self.control('m.' + path, spots[path], holder, .1)
            self.bones[path] = holder
        if tool:
            self.control('herramienta', spots[tool], 'raiz', .3)
        # Joint at rest, to tell the bend apart.
        bpy.ops.object.mode_set(mode='OBJECT')
        self.pose = self.object.pose.bones
        for bone in self.pose:
            bone.rotation_mode = 'XYZ'
        for limb in limbs:
            self.solve(limb)
        if tool:
            hold = self.pose['m.' + tool].constraints.new('COPY_ROTATION')
            hold.target, hold.subtarget, hold.name, hold.influence = self.object, 'herramienta', 'agarre', 0
            self.tool = 'm.' + tool
        self.skin(color)
        self.annotate(held)

    @staticmethod
    def under(path, other): return bool(other) and path.startswith(other + '/')

    def under_any(self, path, held):
        part = self.parts[path].parent
        while part:
            if part.name in held or part.name == self.head:
                return True
            part = part.parent
        return False

    def belly_of(self, path):
        """Height of the lowest corner of one part."""
        return min(v.z for v in self.verts[path]) - self.floor

    def control(self, name, at, parent, size):
        bone = self.edit.new(name)
        bone.head = at
        bone.tail = Vector(at) + Vector((0, size, 0))       # so that its axes are those of the world
        bone.roll = 0
        bone.use_deform = False
        if parent:
            bone.parent = self.edit[parent]
        return bone

    def segment(self, name, start, stop, parent):
        bone = self.edit.new(name)
        bone.head, bone.tail = start, stop
        along = (Vector(stop) - Vector(start)).normalized()
        bone.align_roll(Vector((1, 0, 0)).cross(along) if abs(along.x) < .8 else Vector((0, 0, 1)))
        bone.parent = self.edit[parent]
        bone.use_deform = False

    def solve(self, limb):
        upper = self.pose[limb.upper]
        if limb.single:
            hold = upper.constraints.new('DAMPED_TRACK')
            hold.target, hold.subtarget, hold.track_axis = self.object, limb.target, 'TRACK_Y'
            hold.name = 'agarre'
            return
        lower = self.pose[limb.lower]
        hold = lower.constraints.new('IK')
        hold.name = 'agarre'
        hold.target, hold.subtarget, hold.chain_count, hold.iterations = self.object, limb.target + '.ik', 2, 300
        hold.pole_target, hold.pole_subtarget, hold.pole_angle = self.object, limb.target + '.guia', math.radians(-90 * limb.fold)
        hold.use_stretch = False
        # A foot too close to the hip would leave the solver guessing on every frame.
        hand = self.pose[limb.target + '.ik']
        same = hand.constraints.new('COPY_LOCATION')
        same.target, same.subtarget = self.object, limb.target
        a, b = upper.bone.length, lower.bone.length
        apart = hand.constraints.new('LIMIT_DISTANCE')
        apart.target, apart.subtarget, apart.limit_mode = self.object, limb.upper, 'LIMITDIST_OUTSIDE'
        apart.distance = math.sqrt(a * a + b * b - 2 * a * b * math.cos(math.pi - FOLDED)) * 1.01
        lower.lock_ik_y = lower.lock_ik_z = upper.lock_ik_y = True
        lower.use_ik_limit_x = True
        lower.ik_min_x, lower.ik_max_x = (-.02, FOLDED + .05) if limb.fold > 0 else (-FOLDED - .05, .02)
        lower.rotation_euler.x = .35 * limb.fold             # the solver needs to know where the joint goes
        if len(limb.chain) > 2:
            flat = self.pose['planta.' + limb.target].constraints.new('COPY_ROTATION')
            flat.target, flat.subtarget = self.object, limb.target
            flat.name = 'plana'
            flat.influence = 0 if limb.hand else 1

    def skin(self, color):
        """One mesh, every corner tied to a single bone. Limbs in one piece are cut in half at the joint."""
        points, faces, uvs, groups, tints = [], [], [], [], []
        cut = {}
        for limb in self.limbs:
            if len(limb.chain) == 1 and not limb.single:
                for path in (*limb.chain, *limb.also):
                    cut[path] = limb
        for path, part in self.parts.items():
            if part.hidden:
                continue
            place = self.space @ part.world
            for face in part.faces:
                corners = [(place @ v, Vector(uv)) for v, uv in face]
                pieces = [(corners, 'm.' + path)]
                if path in cut:
                    knee = cut[path].points[1].z
                    pieces = [(self.clip(corners, knee, 1), 'm.' + path), (self.clip(corners, knee, -1), cut[path].lower)]
                for piece, bone in pieces:
                    if len(piece) < 3:
                        continue
                    faces.append(tuple(range(len(points), len(points) + len(piece))))
                    points.extend(p for p, _ in piece)
                    uvs.extend((uv.x, 1 - uv.y) for _, uv in piece)
                    groups.extend([bone] * len(piece))
                    tints.append(path)
        mesh = bpy.data.meshes.new(self.name)
        mesh.from_pydata(points, [], faces)
        layer = mesh.uv_layers.new(name='UVMap')
        for i, uv in enumerate(uvs):
            layer.data[i].uv = uv
        self.mesh = bpy.data.objects.new(self.name + '.malla', mesh)
        bpy.context.scene.collection.objects.link(self.mesh)
        for bone in set(groups):
            group = self.mesh.vertex_groups.new(name=bone)
            group.add([i for i, b in enumerate(groups) if b == bone], 1, 'REPLACE')
            self.object.data.bones[bone].use_deform = True
        self.groups = groups
        self.mesh.parent = self.object
        bend = self.mesh.modifiers.new('esqueleto', 'ARMATURE')
        bend.object = self.object
        self.paint(mesh, tints, color)

    @staticmethod
    def clip(corners, height, keep):
        out = []
        for i, (a, ua) in enumerate(corners):
            b, ub = corners[(i + 1) % len(corners)]
            inside, after = (a.z - height) * keep >= -1e-6, (b.z - height) * keep >= -1e-6
            if inside:
                out.append((a, ua))
            if inside != after:
                t = (height - a.z) / (b.z - a.z)
                out.append((a.lerp(b, t), ua.lerp(ub, t)))
        return out

    def paint(self, mesh, tints, color):
        import colorsys
        import zlib
        names = sorted(set(tints))
        base = color if color is not None else (zlib.crc32(self.name.encode()) % 360) / 360
        for name in names:
            shade = zlib.crc32(name.encode()) % 7 / 7
            red = colorsys.hsv_to_rgb((base + shade * .06) % 1, .45 + .15 * shade, .45 + .4 * shade)
            material = bpy.data.materials.new(f'{self.name}.{name}')
            material.diffuse_color = (*red, 1)
            mesh.materials.append(material)
        for i, name in enumerate(tints):
            mesh.polygons[i].material_index = names.index(name)

    def annotate(self, held):
        """Everything the exporter needs travels inside the file."""
        info = {'mob': self.name, 'geo': self.space is GEO, 'partes': []}
        for path, part in self.parts.items():
            limb = held.get(path)
            bends = bool(limb) and len(limb.chain) == 1 and not limb.single
            info['partes'].append({'n': path, 'padre': part.parent.name if part.parent else None,
                                   'local': [list(r) for r in part.local], 'pivote': list(part.pivot),
                                   'dobla': [limb.upper, limb.lower] if bends else None,
                                   'rodilla': ((limb.points[0] - limb.points[1]).length * 16) if bends else 0})
        self.object['arcane'] = json.dumps(info)


def tidy_view():
    """How the file opens: flat colours, playing back at the speed of the game, and every rig in sight."""
    for screen in bpy.data.screens:
        for area in screen.areas:
            for space in area.spaces:
                if space.type == 'VIEW_3D':
                    space.shading.type, space.shading.color_type = 'SOLID', 'MATERIAL'
                    space.clip_end = 1000
                    corners = [o.matrix_world @ Vector(c) for o in bpy.data.objects if o.type == 'MESH' for c in o.bound_box]
                    low, high = (Vector(f(c[i] for c in corners) for i in range(3)) for f in (min, max))
                    space.region_3d.view_location = (low + high) / 2
                    space.region_3d.view_distance = max(4, (high - low).length * .9)
