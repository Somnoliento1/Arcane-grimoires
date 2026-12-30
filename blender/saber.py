"""Saber's whole fight, animated in Blender and exported for GeckoLib.

    python blender/saber.py [--blend file.blend] [--preview folder] [names...]

The poses are in saber_clips.py. Here is the rig that holds them: the sword leads and both arms follow it by inverse
kinematics, the legs hang from the hips and look for their foot, the head turns by itself, and skirt and hair swing on
their own. Every clip goes to assets/arcane_grimoires/saber/, one tick per frame, and SaberRig.java plays them.
"""
import argparse
import json
import math
import pathlib
import sys

import bpy
from mathutils import Euler, Matrix, Quaternion, Vector

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from exportar import CHANNELS, SLACK, thin
from rig import GEO, turn
from saber_clips import CLIPS, GUARD

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/arcane_grimoires"
MODEL, TEXTURE, OUT = ASSETS / "geo/saber.geo.json", ASSETS / "textures/entity/saber.png", ASSETS / "saber"
FPS = 20
BACK = GEO.inverted()
SWORD = "excalibur"
GRIP = Vector((0, -5, 13)) / 16                         # where the sword is held in the rest pose of the rig
REACH = .99                                             # of a limb: from there on the shoulder goes along, or the heel comes up
TOE, HEEL = Vector((0, -3.8, 0)) / 16, Vector((0, 2, 0)) / 16
SIDES = {"R": ("right", -1), "L": ("left", 1)}
# Parts that hang from a control of their own, instead of the one that holds their parent.
FREE = {"eyebrow-right": "ceja.R", "eyebrow-left": "ceja.L", "eyelid right": "parpado.R", "eyelid left": "parpado.L",
        "pupil-right": "pupila.R", "pupil-left": "pupila.L", "right hair": "mechon.R", "left hair": "mechon.L",
        "hair-bang": "flequillo", "ahoge": "ahoge", "skirt-front": "falda.F", "skirt-back": "falda.B",
        "skirt right": "falda.R", "skirt left": "falda.L"}
HOLDERS = {"root": "raiz", "body": "cadera", "torso": "pecho", "head": "cabeza", "right-arm": "brazo.R", "right-forearm": "antebrazo.R",
           "left-arm": "brazo.L", "left-forearm": "antebrazo.L", "right-leg": "muslo.R", "right-knee": "pierna.R", "right-foot": "bota.R",
           "left-leg": "muslo.L", "left-knee": "pierna.L", "left-foot": "bota.L", SWORD: "espada", **FREE}
# Avalon, which has clips of its own because she fights behind it.
PLATES = [f"avalon_{i}" for i in range(10)]
HOLDERS |= {"avalon": "raiz", **{name: f"placa.{i}" for i, name in enumerate(PLATES)}}
# The game moves these by itself, unless a clip asks for them.
FACE = {"eyelid right": "parpados", "eyelid left": "parpados", "pupil-right": "pupilas", "pupil-left": "pupilas"}


def px(x, f, h):
    """To her left, to the front and up, in pixels."""
    return Vector((x, -f, h)) / 16


def spin(giro=0, frente=0, lado=0):
    """First leans to the front and to her left, then turns to her left."""
    return Euler((math.radians(frente), math.radians(lado), math.radians(giro)), "XYZ")


def aim(az, el, roll=0):
    """Where a blade that rests to the front points: to her left, up, and turned around itself."""
    return (Matrix.Rotation(math.radians(az), 4, "Z") @ Matrix.Rotation(math.radians(-el), 4, "X") @ Matrix.Rotation(math.radians(roll), 4, "Y")).to_quaternion()


class Part:
    def __init__(self, bone, parent):
        px_, py, pz = bone.get("pivot", (0, 0, 0))
        rx, ry, rz = (math.radians(a) for a in bone.get("rotation", (0, 0, 0)))
        self.name, self.parent, self.pivot, self.rest = bone["name"], parent, Vector((-px_, py, pz)), Vector((-rx, -ry, rz))
        local = Matrix.Translation(self.pivot) @ turn(*self.rest) @ Matrix.Translation(-self.pivot)
        self.world = parent.world @ local if parent else local
        self.faces = [face for cube in bone.get("cubes", ()) for face in quads(cube)]


def quads(cube):
    """Corners and texture of the six faces of a cube, laid out the way GeckoLib does."""
    ox, oy, oz = cube["origin"]
    sx, sy, sz = cube["size"]
    grow = cube.get("inflate", 0)
    low, high = (-ox - sx - grow, oy - grow, oz - grow), (-ox + grow, oy + sy + grow, oz + sz + grow)
    place = Matrix.Identity(4)
    if cube.get("rotation"):
        cx, cy, cz = cube.get("pivot", (0, 0, 0))
        ax, ay, az = (math.radians(a) for a in cube["rotation"])
        place = Matrix.Translation((-cx, cy, cz)) @ turn(-ax, -ay, az) @ Matrix.Translation((cx, -cy, -cz))
    corner = {(a, b, c): place @ Vector(((low, high)[a][0], (low, high)[b][1], (low, high)[c][2])) for a in (0, 1) for b in (0, 1) for c in (0, 1)}
    faces = {"west": ((0, 1, 1), (0, 1, 0), (0, 0, 0), (0, 0, 1)), "east": ((1, 1, 0), (1, 1, 1), (1, 0, 1), (1, 0, 0)),
             "north": ((0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0)), "south": ((1, 1, 1), (0, 1, 1), (0, 0, 1), (1, 0, 1)),
             "up": ((0, 1, 1), (1, 1, 1), (1, 1, 0), (0, 1, 0)), "down": ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1))}
    for side, corners in faces.items():
        if side in cube["uv"]:
            (u, v), (du, dv) = cube["uv"][side]["uv"], cube["uv"][side]["uv_size"]
            yield [corner[c] for c in corners], ((u + du, v), (u, v), (u, v + dv), (u + du, v + dv))


def load():
    parts, waiting = {}, list(json.loads(MODEL.read_text())["minecraft:geometry"][0]["bones"])
    while waiting:
        bone = waiting.pop(0)
        if bone.get("parent") and bone["parent"] not in parts:
            waiting.append(bone)
        else:
            parts[bone["name"]] = Part(bone, parts.get(bone.get("parent")))
    return parts


class Saber:
    def __init__(self):
        bpy.ops.wm.read_factory_settings(use_empty=True)
        self.scene = bpy.context.scene
        self.scene.render.fps = FPS
        self.parts = load()
        # The world matrix of every part in the rest pose of the rig, which only for the sword is not that of the model.
        self.rest = {n: GEO @ p.world @ BACK for n, p in self.parts.items()}
        hilt = Matrix.Translation(-(GEO @ self.parts[SWORD].pivot))
        self.rest[SWORD] = Matrix.Translation(GRIP) @ Matrix.Rotation(math.radians(90), 4, "X") @ hilt
        self.rest |= {name: Matrix.Identity(4) for name in PLATES}          # looking to the front
        self.holder = {}
        for name, part in self.parts.items():
            self.holder[name] = HOLDERS.get(name) or self.holder[part.parent.name]
        self.build()
        self.skin()

    def spot(self, part, pivot=None):
        """Where a part of the model turns, in the rest pose."""
        return GEO @ (self.parts[part].parent.world if self.parts[part].parent else Matrix.Identity(4)) @ (pivot or self.parts[part].pivot)

    # ---- rig

    def build(self):
        self.object = bpy.data.objects.new("saber", bpy.data.armatures.new("saber"))
        self.scene.collection.objects.link(self.object)
        bpy.context.view_layer.objects.active = self.object
        bpy.ops.object.mode_set(mode="EDIT")
        self.edit = self.object.data.edit_bones
        self.control("raiz", (0, 0, 0), None, .5)
        self.control("cadera", px(0, 0, 9), "raiz", .4)
        self.control("pecho", self.spot("torso"), "cadera", .4)
        self.control("mirada", px(0, 0, 21), "raiz", .5)
        self.control("cabeza", self.spot("head"), "pecho", .3)
        self.control("espada", GRIP, None, .3)
        self.control("puno.R", GRIP + px(0, .7, 0), "espada", .1)
        self.control("puno.L", GRIP + px(0, -1.5, 0), "espada", .1)
        for side, (word, sign) in SIDES.items():
            shoulder, elbow = self.spot(f"{word}-arm"), self.spot(f"{word}-forearm")
            # The point of the hand that holds the hilt.
            hand = GEO @ self.parts[f"{word}-forearm"].world @ Vector((-sign * 5, 11, .5))
            self.control("hombro." + side, shoulder, "pecho", .15)
            self.segment("brazo." + side, shoulder, elbow, "hombro." + side)
            self.segment("antebrazo." + side, elbow, hand, "brazo." + side)
            self.control("mano." + side, hand, "pecho", .15)
            self.control("codo." + side, px(sign * 16, -9, 8), "pecho", .1)
            hip, knee, ankle = (self.spot(f"{word}-{part}") for part in ("leg", "knee", "foot"))
            sole = Vector((ankle.x, ankle.y, 0))
            self.segment("muslo." + side, hip, knee, "cadera")
            self.segment("pierna." + side, knee, ankle, "muslo." + side)
            self.control("bota." + side, ankle, "pierna." + side, .15)
            self.control("pie." + side, sole, None, .2)
            self.control("suela." + side, sole, "pie." + side, .15)
            self.control("tobillo." + side, ankle, "suela." + side, .1)
            self.control("rodilla." + side, knee + px(0, 16, 0), None, .1)
        for i, name in enumerate(PLATES):
            self.control(f"placa.{i}", GEO @ self.parts[name].pivot, "raiz", .1)
        for part, bone in FREE.items():
            if bone not in self.edit:
                self.control(bone, self.spot(part), self.holder[self.parts[part].parent.name], .1)
        for name in self.parts:
            self.control("m." + name, self.rest[name] @ GEO @ self.parts[name].pivot, self.holder[name], .06)
        bpy.ops.object.mode_set(mode="OBJECT")
        self.pose, self.folds, self.hems = self.object.pose.bones, {}, {}
        for bone in self.pose:
            bone.rotation_mode = "XYZ"
        self.pose["espada"].rotation_mode = "QUATERNION"
        self.hold("cabeza", "COPY_ROTATION", "mirada")
        carried = self.hold("espada", "CHILD_OF", "pecho")
        carried.inverse_matrix = self.object.data.bones["pecho"].matrix_local.inverted()
        for side in SIDES:
            self.hold("mano." + side, "COPY_LOCATION", "puno." + side)
            length = sum(self.object.data.bones[b + side].length for b in ("brazo.", "antebrazo."))
            near = self.hold("hombro." + side, "LIMIT_DISTANCE", "mano." + side)
            near.limit_mode, near.distance = "LIMITDIST_INSIDE", length * REACH
            self.limb("brazo." + side, "antebrazo." + side, "mano." + side, "codo." + side, -1)
            self.limb("muslo." + side, "pierna." + side, "tobillo." + side, "rodilla." + side, 1)
            self.hold("bota." + side, "COPY_ROTATION", "suela." + side)

    def control(self, name, at, parent, size):
        bone = self.edit.new(name)
        bone.head = at
        bone.tail = Vector(at) + Vector((0, size, 0))   # so that its axes are those of the world
        bone.roll = 0
        bone.use_deform = name.startswith("m.")
        if parent:
            bone.parent = self.edit[parent]

    def segment(self, name, start, stop, parent):
        bone = self.edit.new(name)
        bone.head, bone.tail = start, stop
        bone.align_roll(Vector((1, 0, 0)).cross((Vector(stop) - Vector(start)).normalized()))
        bone.parent = self.edit[parent]
        bone.use_deform = False

    def hold(self, bone, kind, target):
        rule = self.pose[bone].constraints.new(kind)
        rule.target, rule.subtarget, rule.name = self.object, target, "agarre"
        return rule

    def limb(self, upper, lower, target, pole, fold):
        rule = self.hold(lower, "IK", target)
        rule.chain_count, rule.iterations, rule.use_stretch = 2, 500, False
        rule.pole_target, rule.pole_subtarget, rule.pole_angle = self.object, pole, math.radians(-90 * fold)
        upper, lower = self.pose[upper], self.pose[lower]
        lower.lock_ik_y = lower.lock_ik_z = upper.lock_ik_y = True
        lower.use_ik_limit_x = True
        lower.ik_min_x, lower.ik_max_x = (-.02, 2.75) if fold > 0 else (-2.75, .02)
        self.folds[lower.name] = .35 * fold             # the solver needs to know where the joint goes

    def skin(self):
        points, faces, uvs, groups = [], [], [], []
        for name, part in self.parts.items():
            for corners, texture in part.faces:
                faces.append(tuple(range(len(points), len(points) + 4)))
                points += [self.rest[name] @ GEO @ c for c in corners]
                uvs += [(u / 512, 1 - v / 512) for u, v in texture]
                groups += [name] * 4
        self.corners = {n: [Vector(p) for p, g in zip(points, groups) if g == n] for n in self.parts}
        mesh = bpy.data.meshes.new("saber")
        mesh.from_pydata(points, [], faces)
        layer = mesh.uv_layers.new(name="UVMap")
        for i, uv in enumerate(uvs):
            layer.data[i].uv = uv
        self.mesh = bpy.data.objects.new("saber.malla", mesh)
        self.scene.collection.objects.link(self.mesh)
        for name in self.parts:
            mine = [i for i, g in enumerate(groups) if g == name]
            if mine:
                self.mesh.vertex_groups.new(name="m." + name).add(mine, 1, "REPLACE")
        self.mesh.parent = self.object
        self.mesh.modifiers.new("esqueleto", "ARMATURE").object = self.object
        material = bpy.data.materials.new("saber")
        material.use_nodes = True
        image = material.node_tree.nodes.new("ShaderNodeTexImage")
        image.image, image.interpolation = bpy.data.images.load(str(TEXTURE)), "Closest"
        material.node_tree.nodes.active = image
        mesh.materials.append(material)

    def world(self, name):
        """World matrix of a part on the current frame, for points in the space of the model at rest."""
        return self.pose["m." + name].matrix @ self.object.data.bones["m." + name].matrix_local.inverted() @ self.rest[name]

    def lowest(self, name):
        move = self.pose["m." + name].matrix @ self.object.data.bones["m." + name].matrix_local.inverted()
        return min((move @ c).z for c in self.corners[name])

    # ---- poses

    def key(self, bone, tick, at=None, rotation=None, scale=None):
        bone = self.pose[bone]
        if at is not None:
            bone.location = at
            bone.keyframe_insert("location", frame=tick)
        if rotation is not None:
            channel = "rotation_quaternion" if bone.rotation_mode == "QUATERNION" else "rotation_euler"
            setattr(bone, channel, rotation)
            bone.keyframe_insert(channel, frame=tick)
        if scale is not None:
            bone.scale = scale
            bone.keyframe_insert("scale", frame=tick)

    def animate(self, name):
        clip = CLIPS[name]
        self.object.animation_data_create()
        action = bpy.data.actions.new(name)
        action.use_fake_user = True
        self.object.animation_data.action = action
        for bone in self.pose:
            bone.location, bone.scale, bone.rotation_euler = (0, 0, 0), (1, 1, 1), (self.folds.get(bone.name, 0), 0, 0)
            bone.rotation_quaternion = (1, 0, 0, 0)
            if bone.name.startswith("placa"):
                bone.scale = [.001] * 3
        pose, before = dict(GUARD), None
        for tick, change in sorted(clip["poses"].items()):
            pose = {**pose, **change}
            before = self.put(tick, pose, before)
        for curve in curves(action, self.object):
            for point in curve.keyframe_points:
                point.interpolation = "BEZIER"
                point.handle_left_type = point.handle_right_type = "AUTO_CLAMPED"
        for bone, start, end, degrees in clip.get("tiembla", ()):
            for curve in curves(action, self.object):
                if curve.data_path == f'pose.bones["{bone}"].rotation_euler':
                    noise = curve.modifiers.new("NOISE")
                    noise.strength, noise.scale, noise.phase = math.radians(degrees) * 2, 2.1, curve.array_index * 17.3 + 5
                    noise.use_restricted_range = True
                    noise.frame_start, noise.frame_end, noise.blend_in, noise.blend_out = start, end, 5, 3
        self.scene.frame_start, self.scene.frame_end = 0, clip["ticks"]
        self.plant(clip["ticks"])
        self.swing(clip["ticks"], clip.get("loop", False))
        return action

    def put(self, tick, pose, before):
        x, f, h, *turned = (*pose["raiz"], 0, 0, 0)[:6]
        root = Matrix.LocRotScale(px(x, f, h), spin(*turned), None)
        self.key("raiz", tick, px(x, f, h), spin(*turned))
        x, f, h, *turned = (*pose["cadera"], 0, 0, 0)[:6]
        rest = self.object.data.bones
        lift = Matrix.Translation(rest["cadera"].head_local)
        hips = root @ Matrix.Translation(px(x, f, h)) @ lift @ spin(*turned).to_matrix().to_4x4() @ lift.inverted()
        self.key("cadera", tick, px(x, f, h), spin(*turned))
        lift = Matrix.Translation(rest["pecho"].head_local)
        chest = hips @ lift @ spin(*pose["pecho"]).to_matrix().to_4x4() @ lift.inverted()
        self.key("pecho", tick, rotation=spin(*pose["pecho"]))
        self.key("mirada", tick, rotation=spin(*pose["mirada"]))
        x, f, h, *pointing = pose["espada"]
        wanted = root @ Matrix.LocRotScale(px(x, f, h), aim(*pointing), None)
        free = pose["clavada"]
        own = wanted if free else chest.inverted() @ wanted
        at, facing, _ = own.decompose()
        if before and before.dot(facing) < 0:
            facing = -facing
        # Without a parent and with its axes along those of the world, the pose of the bone is this one.
        self.key("espada", tick, at - GRIP, facing)
        rule = self.pose["espada"].constraints["agarre"]
        rule.influence = 0 if free else 1
        rule.keyframe_insert("influence", frame=tick)
        for side, (word, sign) in SIDES.items():
            hand, rule = pose["mano" + side], self.pose["mano." + side].constraints["agarre"]
            rule.influence = 1 if hand is None else 0
            rule.keyframe_insert("influence", frame=tick)
            spot = chest.inverted() @ root @ px(*hand) if hand else Vector(rest["mano." + side].head_local)
            self.key("mano." + side, tick, spot - rest["mano." + side].head_local)
            elbow = pose["codo" + side]
            self.key("codo." + side, tick, px(sign * elbow[0], elbow[1], elbow[2]) - rest["codo." + side].head_local)
            x, f, h, way, heel = (*pose["pie" + side], 0)[:5]
            foot = px(x, f, h)
            self.key("pie." + side, tick, foot - rest["pie." + side].head_local, spin(way))
            self.key("suela." + side, tick, rotation=spin(0, heel))
            hip = hips @ rest["muslo." + side].head_local
            ahead = pose["rodilla" + side] or (math.sin(math.radians(way)), math.cos(math.radians(way)), .15)
            self.key("rodilla." + side, tick, (hip + foot) / 2 + px(*ahead) * 20 - rest["rodilla." + side].head_local)
            brow, lid, look = pose["cejas"], pose["parpados"], pose["pupilas"]
            self.key("ceja." + side, tick, px(0, 0, brow[1]), (0, math.radians(-sign * brow[0]), 0))
            self.key("parpado." + side, tick, scale=(1, 1, 1 + 6.5 * lid))
            self.key("pupila." + side, tick, px(look[0], 0, look[1]))
        for i, (x, f, h, giro, frente, lado, size) in enumerate(pose["placas"] or ()):
            self.key(f"placa.{i}", tick, px(x, f, h) - rest[f"placa.{i}"].head_local, spin(giro, frente, lado), [max(size, .001)] * 3)
        return facing

    def plant(self, ticks):
        """The heel of a foot that is left behind goes up, or the toes of one in front, when the leg does not reach the
        ground otherwise. What touches it stays where it was."""
        steps = {side: [] for side in SIDES}
        for tick in range(ticks + 1):
            self.scene.frame_set(tick)
            for side in SIDES:
                foot, hip = self.pose["pie." + side].matrix, self.pose["muslo." + side].matrix.translation
                sole, ankle = (self.object.data.bones[b + side].head_local for b in ("suela.", "tobillo."))
                most = sum(self.object.data.bones[b + side].length for b in ("muslo.", "pierna.")) * REACH
                heel = self.pose["suela." + side].rotation_euler.x
                while True:
                    tilt, touch = Matrix.Rotation(heel, 3, "X"), TOE if heel > 0 else HEEL
                    at = touch - tilt @ touch
                    if not -.6 < heel < 1.25 or (foot @ (at + tilt @ (ankle - sole)) - hip).length <= most:
                        break
                    heel += .01 if (foot.inverted() @ hip).y < 0 else -.01
                steps[side].append((at, heel))
        for side in SIDES:
            for tick, (at, heel) in enumerate(steps[side]):
                self.key("suela." + side, tick, at, (heel, 0, 0))

    def swing(self, ticks, loop):
        """Skirt and hair: each piece looks for where gravity and the legs leave it, and arrives late."""
        around = 3 if loop else 1
        thighs, heads, hips = [], [], []
        # Wind that comes up from the ground around her.
        gust = [0.] * (ticks + 1)
        for start, end, strength in CLIPS[self.object.animation_data.action.name].get("viento", ()):
            for i in range(ticks + 1):
                gust[i] = max(gust[i], strength * max(0, min(1, (i - start) / 7, (end - i) / 5)))
        for tick in range(ticks + 1):
            self.scene.frame_set(tick)
            hip = self.pose["cadera"].matrix @ self.object.data.bones["cadera"].matrix_local.inverted()
            hips.append(hip)
            heads.append(self.pose["cabeza"].matrix @ self.object.data.bones["cabeza"].matrix_local.inverted())
            legs = []
            for side in SIDES:
                a, b = (hip.inverted() @ self.pose[b + side].matrix.translation for b in ("muslo.", "pierna."))
                c = hip.inverted() @ self.pose["pierna." + side].tail
                legs.append((a, b, c))
            thighs.append(legs)
        speed = lambda list_, point: [((list_[min(i + 1, ticks)] @ point) - (list_[max(i - 1, 0)] @ point)) / (min(i + 1, ticks) - max(i - 1, 0) or 1) for i in range(ticks + 1)]
        if loop:
            def speed(list_, point):
                return [((list_[(i + 1) % ticks] @ point) - (list_[(i - 1) % ticks] @ point)) / 2 for i in range(ticks + 1)]
        pushes = {"falda": speed(hips, px(0, 0, 5)), "pelo": speed(heads, px(0, 2, 24))}
        # Air that comes against her in the clips where she runs without leaving the place.
        advance = px(0, CLIPS[self.object.animation_data.action.name].get("aire", 0), 0)
        panels = {"falda.F": (Vector((0, -1, 0)), "x", 1), "falda.B": (Vector((0, 1, 0)), "x", -1),
                  "falda.R": (Vector((-1, 0, 0)), "y", -1), "falda.L": (Vector((1, 0, 0)), "y", 1)}
        for bone, (out, axis, sign) in panels.items():
            angle, rate, track = 0, 0, []
            for lap in range(around):
                for i in range(ticks + 1 if lap == around - 1 else ticks):
                    # The legs hold it up, and the hem stays behind when the hips go.
                    floor = max(self.push(points, out) for points in thighs[i])
                    down = (hips[i].inverted().to_3x3() @ Vector((0, 0, -1)))
                    hang = math.degrees(math.atan2(down.dot(out), -down.z))
                    drag = hips[i].inverted().to_3x3() @ (pushes["falda"][i] + advance)
                    aimed = hang * .75 - drag.dot(out) * 16 * 9 + max(0, drag.length * 16 * 2.5)
                    aimed += gust[i] * (17 + 9 * math.sin(i * 1.15 + ord(bone[-1])) + 5 * math.sin(i * 2.3 + ord(bone[-1]) * 2))
                    rate = rate * .62 + (max(aimed, floor) - angle) * .30
                    angle += rate
                    if angle < floor:
                        angle, rate = floor, max(rate, 0)
                    angle = min(max(angle, self.hem(bone, out, hips[i])), 105)
                    if lap == around - 1:
                        track.append(angle)
            for tick, value in enumerate(track):
                self.key(bone, tick, rotation=[math.radians(-value * sign) if a == axis else 0 for a in "xyz"])
        hair = {"mechon.R": (7, 1), "mechon.L": (7, 1), "flequillo": (1.5, .4), "ahoge": (12, 1.6)}
        for bone, (most, loose) in hair.items():
            state, rates, track = [0, 0], [0, 0], []
            for lap in range(around):
                for i in range(ticks + 1 if lap == around - 1 else ticks):
                    own = heads[i].inverted().to_3x3()
                    down = own @ Vector((0, 0, -1)) if bone != "ahoge" else Vector((0, 0, -1))
                    drag = own @ (pushes["pelo"][i] + advance)
                    way = 1 if bone != "ahoge" else -1
                    hang = (math.degrees(math.atan2(-down.y, -down.z)) * .6 + drag.y * 16 * 5 * way, math.degrees(math.atan2(down.x, -down.z)) * .6 - drag.x * 16 * 5 * way)
                    flutter = (8 + 9 * math.sin(i * 1.4 + len(bone)), 7 * math.sin(i * 1.9 + ord(bone[-1])))
                    for a in (0, 1):
                        rates[a] = rates[a] * .72 + ((hang[a] + gust[i] * flutter[a]) * loose - state[a]) * .26
                        state[a] = max(-most * 5, min(most * 5, state[a] + rates[a]))
                    if lap == around - 1:
                        track.append(tuple(state))
            for tick, (x, y) in enumerate(track):
                x = max(x, -8) if bone.startswith("mechon") else x      # not into the face
                self.key(bone, tick, rotation=(math.radians(-x), math.radians(-y), 0))
        for curve in curves(self.object.animation_data.action, self.object):
            if curve.data_path.split('"')[1] in {**panels, **hair, "suela.R": 0, "suela.L": 0}:
                for point in curve.keyframe_points:
                    point.interpolation = "LINEAR"

    def hem(self, bone, out, hips):
        """Angle that a panel of the skirt needs so that its hem does not go through the floor."""
        if bone not in self.hems:
            part = next(p for p, b in FREE.items() if b == bone)
            top = self.object.data.bones[bone].head_local
            self.hems[bone] = top, [c for c in self.corners[part] if c.z < 6 / 16]
        top, corners = self.hems[bone]
        axis = out.cross(Vector((0, 0, 1)))
        for angle in range(0, 100, 2):
            tilt = Matrix.Rotation(math.radians(angle), 3, axis)
            if min((hips @ (top + tilt @ (c - top))).z for c in corners) > .004:
                return angle
        return 100

    def push(self, points, out):
        """Angle that a panel of the skirt needs so that a leg does not go through it."""
        hip, knee, sole = points
        # How far from the middle each panel starts, and how much it already opens at rest.
        base, open_ = (3.5, 12) if out.x else (2.2, 8)
        waist, most = px(0, 0, 10) + out * (base / 16), 0
        for joint, thick in ((hip.lerp(knee, .45), 2), (hip.lerp(knee, .7), 2), (knee, 2.1), (knee.lerp(sole, .4), 2)):
            off = joint + out * (thick / 16) - waist
            deep, far = -off.z, off.dot(out)
            if deep < .52 and far > 0:                      # below that there is no skirt
                most = max(most, math.degrees(math.atan2(far, deep)) - open_)
        return most

    # ---- export

    def sample(self, name):
        clip = CLIPS[name]
        frames, before = [], {}
        worst, reach, slack = (0, "", 0), (0, "", 0), (0, "", 0)
        for tick in range(clip["ticks"] + 1):
            self.scene.frame_set(tick)
            worlds, frame = {}, {}
            # The game moves her to the front by itself, so the clip stays with her.
            ahead = self.pose["raiz"].location.y
            stay = Matrix.Translation((0, -ahead, 0))
            for part in self.parts.values():
                worlds[part.name] = world = BACK @ stay @ self.world(part.name) @ GEO
                local = worlds[part.parent.name].inverted() @ world if part.parent else world
                size = local.to_scale()
                euler = local.to_quaternion().to_euler("XYZ", before.get(part.name, Euler(part.rest)))
                before[part.name] = euler
                offset = local @ part.pivot - part.pivot
                frame[part.name] = (-offset.x, offset.y, offset.z, *(math.degrees(a) for a in euler), *size)
            frame["avance"] = (0, 0, -ahead * 16, 0, 0, 0, 1, 1, 1)
            frames.append(frame)
            for part in self.parts:
                if self.corners[part] and part not in (SWORD, "right-knee", "left-knee"):    # a shin ends inside its boot
                    worst = max(worst, (-self.lowest(part) * 16, part, tick))
            for side in SIDES:
                at_rest = self.object.data.bones["hombro." + side].head_local
                chest = self.pose["pecho"].matrix @ self.object.data.bones["pecho"].matrix_local.inverted()
                reach = max(reach, ((self.pose["hombro." + side].matrix.translation - chest @ at_rest).length * 16, side, tick))
                slack = max(slack, ((self.pose["antebrazo." + side].tail - self.pose["mano." + side].head).length * 16, "mano." + side, tick))
                if self.pose["pie." + side].head.z < .02:
                    slack = max(slack, ((self.pose["pierna." + side].tail - self.pose["tobillo." + side].head).length * 16, "pie." + side, tick))
        report = lambda most: f"{most[0]:.1f}" + (f" ({most[1]} at {most[2]})" if most[0] > .05 else "")
        print(f"{name}: {clip['ticks']} ticks, pixels under the floor {report(worst)}, shoulders out {report(reach)}, loose {report(slack)}")
        return frames


def curves(action, holder):
    """F-curves of an action, which live in a slot since Blender 4.4."""
    if hasattr(action, "layers") and action.layers:
        return list(action.layers[0].strips[0].channelbag(holder.animation_data.action_slot).fcurves)
    return list(action.fcurves)


def export(name, frames, pivots):
    clip, parts = CLIPS[name], {}
    shield = any(pose.get("placas") for pose in clip["poses"].values())
    asked = {key for pose in clip["poses"].values() for key in pose if pose[key] != GUARD[key]}
    for part in frames[0]:
        if part in FACE and FACE[part] not in asked or (part in PLATES or part == "avalon") != shield:
            continue
        entry = {}
        for i, channel in enumerate(CHANNELS[:9]):
            track = thin([frame[part][i] for frame in frames], SLACK[channel])
            if track != (1 if channel[0] == "s" else 0):
                entry[channel] = track
        if entry:
            parts[part] = {**entry, "pivot": round(pivots[part].y, 2)} if part in pivots else entry
    lines = ",\n".join(f"  {json.dumps(p)}: {json.dumps(e, separators=(',', ':'))}" for p, e in parts.items())
    OUT.mkdir(exist_ok=True)
    marks = json.dumps({**clip.get("marks", {}), "fin": clip["ticks"]}, ensure_ascii=False)
    (OUT / f"{name}.json").write_text(f'{{"marks": {marks}, "parts": {{\n{lines}\n}}}}\n', encoding="utf-8", newline="\n")


def preview(saber, name, folder, count=10, size=260, views=((-38, 12), (-90, 4)), frames=None):
    from PIL import Image, ImageDraw
    scene = saber.scene
    if "camara" not in bpy.data.objects:
        camera = bpy.data.objects.new("camara", bpy.data.cameras.new("camara"))
        scene.collection.objects.link(camera)
        scene.camera, camera.data.lens = camera, 60
        scene.render.engine = "BLENDER_WORKBENCH"
        shading = scene.display.shading
        shading.light, shading.color_type, shading.show_cavity, shading.show_shadows = "STUDIO", "TEXTURE", True, True
        scene.display.render_aa = "FXAA"
        scene.view_settings.view_transform, scene.view_settings.exposure = "Standard", .9
        scene.render.resolution_x = scene.render.resolution_y = size
        world = bpy.data.worlds.new("mundo")
        world.color = (.2, .25, .32)
        scene.world = world
        ground = bpy.data.meshes.new("suelo")
        ground.from_pydata([(-9, -9, 0), (9, -9, 0), (9, 9, 0), (-9, 9, 0)], [], [(0, 1, 2, 3)])
        floor = bpy.data.objects.new("suelo", ground)
        scene.collection.objects.link(floor)
        plain = bpy.data.materials.new("suelo")
        plain.diffuse_color = (.25, .27, .25, 1)
        ground.materials.append(plain)
    camera = bpy.data.objects["camara"]
    ticks = CLIPS[name]["ticks"]
    frames = frames or sorted({round(i * ticks / (count - 1)) for i in range(count)})
    sheet = Image.new("RGB", (size * len(frames), size * len(views)))
    draw = ImageDraw.Draw(sheet)
    for row, (yaw, pitch) in enumerate(views):
        away = Matrix.Rotation(math.radians(yaw), 3, "Z") @ Matrix.Rotation(math.radians(-pitch), 3, "X") @ Vector((0, -1, 0))
        for i, tick in enumerate(frames):
            scene.frame_set(tick)
            middle = Vector((0, saber.pose["raiz"].location.y, .95))
            camera.location = middle + away * 5.2
            camera.rotation_euler = (middle - camera.location).to_track_quat("-Z", "Y").to_euler()
            scene.render.filepath = str(folder / "cuadro.png")
            bpy.ops.render.render(write_still=True)
            sheet.paste(Image.open(folder / "cuadro.png").convert("RGB"), (size * i, size * row))
            draw.text((size * i + 4, size * row + 3), f"{name} {tick}" if not i else str(tick), fill=(255, 255, 255))
    sheet.save(folder / f"{name}.png")


def main():
    options = argparse.ArgumentParser()
    options.add_argument("names", nargs="*")
    options.add_argument("--blend")
    options.add_argument("--preview")
    options.add_argument("--frames")
    options.add_argument("--views", default="-38,12/-90,4")
    options.add_argument("--size", type=int, default=260)
    options.add_argument("--dry", action="store_true")
    options = options.parse_args(sys.argv[1:])
    saber = Saber()
    for name in options.names or CLIPS:
        saber.animate(name)
        frames = saber.sample(name)
        if not options.dry:
            export(name, frames, {n: p.pivot for n, p in saber.parts.items()})
        if options.preview:
            folder = pathlib.Path(options.preview)
            folder.mkdir(parents=True, exist_ok=True)
            preview(saber, name, folder, size=options.size, views=[tuple(map(float, v.split(","))) for v in options.views.split("/")],
                    frames=[int(f) for f in options.frames.split(",")] if options.frames else None)
    if options.blend:
        bpy.ops.file.pack_all()
        bpy.ops.wm.save_as_mainfile(filepath=str(pathlib.Path(options.blend).resolve()), compress=True)


if __name__ == "__main__":
    main()
