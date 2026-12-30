"""Keyframes with the few words the choreographies need."""
import math

import bpy
from mathutils import Euler, Matrix, Vector

# The clip: it falls, holds the weight for as long as it lasts, and gets up. In frames, which are game ticks.
CAE, AGUANTA, SUBE = 22, 40, 22
FIN = CAE + AGUANTA + SUBE
GOLPE, CEDE, SUELO = 4, 14, 18


class Take:
    """Writes keys on a rig. Lengths are shares of the leg, so the same choreography fits every size."""

    def __init__(self, rig, unit=None):
        self.rig = rig
        self.L = unit or rig.leg
        rig.object.animation_data_create()
        action = bpy.data.actions.new(rig.name)
        rig.object.animation_data.action = action
        self.action = action

    def curves(self):
        slot = self.rig.object.animation_data.action_slot
        for layer in self.action.layers:
            for strip in layer.strips:
                bag = strip.channelbag(slot)
                if bag:
                    yield from bag.fcurves

    def name(self, bone): return bone if bone in self.rig.pose else 'm.' + bone

    def key(self, bone, frame, loc=None, rot=None, scale=None, ease=None, way='AUTO'):
        """@param loc in legs, from where the control rests. @param rot degrees around the axes of the world"""
        bone = self.name(bone)
        if bone not in self.rig.pose:
            return self
        b = self.rig.pose[bone]
        paths = []
        if loc is not None:
            b.location = Vector(loc) * self.L
            paths.append('location')
        if rot is not None:
            b.rotation_euler = Euler([math.radians(a) for a in rot])
            paths.append('rotation_euler')
        if scale is not None:
            b.scale = scale
            paths.append('scale')
        for path in paths:
            b.keyframe_insert(path, frame=frame)
            if ease:
                for curve in self.curves():
                    if curve.data_path == f'pose.bones["{bone}"].{path}':
                        for point in curve.keyframe_points:
                            if abs(point.co.x - frame) < .01:
                                point.interpolation, point.easing = ease, way
        return self

    def grip(self, limb, frame, amount):
        """How far the hand or foot is held by its control instead of turning with the arm."""
        bone = self.rig.pose[limb.upper if limb.single else limb.lower]
        hold = bone.constraints['agarre']
        hold.influence = amount
        hold.keyframe_insert('influence', frame=frame)

    def tremble(self, bone, path, axis, amount, start, stop, waves, phase=0, fade=4):
        """A sine on top of the keys. It makes whole turns, so the part that repeats still closes."""
        bone = self.name(bone)
        for curve in self.curves():
            if curve.data_path == f'pose.bones["{bone}"].{path}' and curve.array_index == axis:
                wave = curve.modifiers.new('FNGENERATOR')
                wave.use_additive = True
                wave.function_type = 'SIN'
                wave.amplitude = math.radians(amount) if path == 'rotation_euler' else amount * self.L
                wave.phase_multiplier = 2 * math.pi * waves / (stop - start)
                wave.phase_offset = phase - wave.phase_multiplier * start
                wave.use_restricted_range = True
                wave.frame_start, wave.frame_end = start, stop
                wave.blend_in = wave.blend_out = fade

    def settle(self, frames, margin=.004, only=None, sink=0):
        """Moves the body up or down so that it rests exactly on the ground on the given frames."""
        scene = bpy.context.scene
        for frame in frames:
            for _ in range(3):
                scene.frame_set(frame)
                low = self.lowest(only) - self.rig.floor
                body = self.rig.pose['cuerpo']
                if abs(low - margin + sink) < .002:
                    break
                body.location.z += margin - sink - low
                body.keyframe_insert('location', index=2, frame=frame)

    def lowest(self, only=None):
        deps = bpy.context.evaluated_depsgraph_get()
        shape = self.rig.mesh.evaluated_get(deps)
        mesh = shape.to_mesh()
        low = min((v.co.z for v, g in zip(mesh.vertices, self.rig.groups) if only is None or only(g)), default=0)
        shape.to_mesh_clear()
        return low


def hold(take, bones, pairs):
    """Copies the keys of one frame to others, for poses that must repeat."""
    for curve in take.curves():
        name = curve.data_path.split('"')[1]
        if bones is not None and name not in bones:
            continue
        for source, target in pairs:
            curve.keyframe_points.insert(target, curve.evaluate(source))
