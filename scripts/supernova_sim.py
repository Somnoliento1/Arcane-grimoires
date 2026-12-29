"""Supernova explosion: fire and smoke simulation, rendered to frames for the in-game flipbook.

blender -b --factory-startup -P supernova_sim.py -- <hero|burst> <work folder> <resolution> <pixels> <samples> [step]

A resolution of 0 skips the simulation and renders the one already baked.

Every frame is rendered twice, once lit by the sky and once by its own fire, so the game can tint the smoke with the time of day.
"""
import bpy, sys, os, math
from mathutils import Vector

kind, work, res, pixels, samples = sys.argv[sys.argv.index("--") + 1:][:5]
rest = sys.argv[sys.argv.index("--") + 6:]
res, pixels, samples = int(res), int(pixels), int(samples)
step = int(rest[0]) if rest else 1
hero = kind == "hero"
END = 72 if hero else 44
SIDE, TALL = (6.4, 7.4) if hero else (3.2, 3.2)

if res:
    bpy.ops.wm.read_factory_settings(use_empty=True)
else:
    bpy.ops.wm.open_mainfile(filepath=os.path.join(work, kind + "_baked.blend"))
scene = bpy.context.scene
scene.frame_start, scene.frame_end = 1, END
scene.render.fps = 24


def ball(name, radius, at, squash=1.0):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=4, radius=radius, location=at)
    o = bpy.context.object
    o.name = name
    o.scale.z = squash
    o.hide_render = True
    return o


def key(owner, path, pairs):
    for frame, value in pairs:
        setattr(owner, path, value)
        owner.keyframe_insert(path, frame=frame)


def emitter(o, fuel, heat, speed, until, noise=1.0, start=1):
    o.modifiers.new("fluid", "FLUID").fluid_type = "FLOW"
    f = o.modifiers["fluid"].flow_settings
    f.flow_type, f.flow_behavior = "BOTH", "INFLOW"
    f.fuel_amount, f.temperature, f.density = fuel, heat, 1.0
    f.subframes = 2
    f.surface_distance = .6
    f.use_initial_velocity = True
    f.velocity_normal = speed[0]
    f.velocity_coord = (0, 0, speed[1])
    tex = bpy.data.textures.new(o.name, "CLOUDS")
    tex.noise_scale, tex.noise_depth = .38 * noise, 3
    tex.contrast, tex.intensity = 2.6, 1.0
    f.use_texture, f.noise_texture, f.texture_size = True, tex, 1.0
    key(f, "texture_offset", [(1, 0.0), (END, 9.0)])
    key(f, "use_inflow", [(max(1, start - 1), start <= 1), (start, True), (until, True), (until + 1, False)])


def simulate():
    bpy.ops.mesh.primitive_cube_add(size=1, location=(0, 0, TALL / 2 - .12 if hero else 0))
    domain = bpy.context.object
    domain.name = "domain"
    domain.scale = (SIDE, SIDE, TALL)
    bpy.ops.object.transform_apply(location=False, scale=True)
    domain.modifiers.new("fluid", "FLUID").fluid_type = "DOMAIN"
    d = domain.modifiers["fluid"].domain_settings
    d.domain_type = "GAS"
    d.resolution_max = res
    d.cache_directory = os.path.join(work, "cache_" + kind)
    d.cache_type = "ALL"
    d.cache_data_format = "OPENVDB"
    d.cache_frame_start, d.cache_frame_end = 1, END
    d.use_adaptive_domain = False
    d.use_adaptive_timesteps = True
    d.cfl_condition, d.timesteps_max, d.timesteps_min = 4, 5, 1
    d.use_dissolve_smoke, d.dissolve_speed, d.use_dissolve_smoke_log = True, (150 if hero else 70), True
    d.flame_smoke, d.flame_vorticity = 1.0, .5
    d.flame_max_temp, d.flame_ignition = 2.6, 1.3

    if hero:
        d.alpha, d.beta, d.vorticity, d.burning_rate = .06, 1.45, .13, .17
        d.time_scale = 1.1
        d.use_collision_border_bottom = True
        emitter(ball("heart", 1.05, (0, 0, .62), .75), 2.0, 2.6, (3.4, 2.2), 6)
        emitter(ball("stem", .50, (0, 0, .30), .6), .38, 1.9, (.5, 3.4), 40, .7, 7)
        emitter(ball("skirt", 1.35, (0, 0, .10), .16), .5, 1.2, (2.8, .2), 12, .6, 2)
        for i in range(9):
            a = i * 2.39996
            r = .95 + .20 * math.sin(i * 5.1)
            emitter(ball("lobe%d" % i, .46 + .12 * math.sin(i * 3.3), (math.cos(a) * r, math.sin(a) * r, .55 + .5 * (i % 3) / 2)),
                    1.7, 2.4, (4.2, 1.2), 5, .8)
    else:
        d.alpha, d.beta, d.vorticity, d.burning_rate = .15, .75, .2, .8
        emitter(ball("heart", .45, (0, 0, -.35)), 1.5, 2.2, (3.4, .5), 4)
        for i in range(5):
            a = i * 2.39996
            emitter(ball("lobe%d" % i, .24, (math.cos(a) * .4, math.sin(a) * .4, -.35 + .35 * math.sin(i * 2.3))),
                    1.2, 2.2, (3.6, .6), 3, .7)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(work, kind + ".blend"))
    bpy.context.view_layer.objects.active = domain
    domain.select_set(True)
    print("BAKE", bpy.ops.fluid.bake_all(), flush=True)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(work, kind + "_baked.blend"))
    return domain


domain = simulate() if res else bpy.data.objects["domain"]

# ---- material
mat = bpy.data.materials.new("fire")
if hasattr(mat, "use_nodes"):
    mat.use_nodes = True
domain.data.materials.append(mat)
t = mat.node_tree
t.nodes.clear()
N = lambda kind, **k: (lambda n: ([setattr(n, a, b) for a, b in k.items()], n)[1])(t.nodes.new(kind))
out, vol = N("ShaderNodeOutputMaterial"), N("ShaderNodeVolumePrincipled")
t.links.new(vol.outputs[0], out.inputs["Volume"])
density, flame = N("ShaderNodeAttribute", attribute_name="density"), N("ShaderNodeAttribute", attribute_name="flame")
vol.inputs["Color"].default_value = (.30, .245, .225, 1)
vol.inputs["Anisotropy"].default_value = .15
vol.inputs["Density Attribute"].default_value = ""


def maths(op, a, b):
    n = N("ShaderNodeMath", operation=op)
    for i, v in enumerate((a, b)):
        if isinstance(v, (int, float)):
            n.inputs[i].default_value = v
        else:
            t.links.new(v, n.inputs[i])
    return n.outputs[0]


thick = maths("MULTIPLY", maths("POWER", density.outputs["Fac"], 1.3), 17.0 if hero else 42.0)
t.links.new(maths("ADD", thick, maths("MULTIPLY", flame.outputs["Fac"], 11.0)), vol.inputs["Density"])
core, rage = N("ShaderNodeValue"), N("ShaderNodeValue")
ramp = N("ShaderNodeValToRGB")
stops = [(0, (0, 0, 0, 1)), (.10, (.10, .004, .001, 1)), (.30, (.72, .055, .004, 1)), (.55, (1, .22, .014, 1)),
         (.80, (1, .50, .08, 1)), (1, (1, .80, .36, 1))]
while len(ramp.color_ramp.elements) < len(stops):
    ramp.color_ramp.elements.new(.5)
for e, (at, color) in zip(ramp.color_ramp.elements, stops):
    e.position, e.color = at, color
t.links.new(maths("MAXIMUM", maths("MULTIPLY", flame.outputs["Fac"], .72), maths("MULTIPLY", maths("GREATER_THAN", core.outputs[0], .001), .30)), ramp.inputs[0])
t.links.new(ramp.outputs[0], vol.inputs["Emission Color"])
fire = maths("MULTIPLY", maths("POWER", flame.outputs["Fac"], 1.7), 26.0)
# The dense heart of the cap keeps glowing through the cracks while it cools.
coals = maths("MULTIPLY", maths("POWER", density.outputs["Fac"], 3.6), core.outputs[0])
power = maths("MULTIPLY", maths("ADD", fire, coals), rage.outputs[0])

# ---- light
scene.render.engine = "CYCLES"
world = bpy.data.worlds.new("sky")
scene.world = world
if hasattr(world, "use_nodes"):
    world.use_nodes = True
back = next((n for n in world.node_tree.nodes if n.type == "BACKGROUND"), None)
if back is None:
    back = world.node_tree.nodes.new("ShaderNodeBackground")
    end = world.node_tree.nodes.new("ShaderNodeOutputWorld")
    world.node_tree.links.new(back.outputs[0], end.inputs[0])
back.inputs[0].default_value, back.inputs[1].default_value = (.80, .86, 1, 1), .62
sun = bpy.data.objects.new("sun", bpy.data.lights.new("sun", "SUN"))
sun.data.energy, sun.data.angle = 5.2, .12
sun.rotation_euler = (math.radians(38), math.radians(14), math.radians(-32))
scene.collection.objects.link(sun)

cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam"))
scene.collection.objects.link(cam)
scene.camera = cam
size = 7.2 if hero else 2.5
middle = Vector((0, 0, size / 2 - .12 if hero else 0))
away = 26.0
cam.location = middle + Vector((0, -away, 0))
cam.rotation_euler = (math.pi / 2, 0, 0)
cam.data.lens_unit = "FOV"
cam.data.angle = 2 * math.atan(size / 2 / away)

prefs = bpy.context.preferences.addons["cycles"].preferences
prefs.compute_device_type = "OPTIX"
prefs.get_devices()
for dev in prefs.devices:
    dev.use = dev.type == "OPTIX"
c = scene.cycles
c.device = "GPU"
c.samples = samples
c.use_denoising = True
c.use_adaptive_sampling = True
c.volume_bounces, c.max_bounces = 5, 6
c.volume_step_rate = 1
scene.render.film_transparent = True
scene.render.resolution_x = scene.render.resolution_y = pixels
scene.render.image_settings.file_format = "OPEN_EXR"
scene.render.image_settings.color_mode = "RGBA"
scene.render.image_settings.color_depth = "16"
scene.view_settings.view_transform = "Raw"

frames = os.path.join(work, "frames_" + kind)
os.makedirs(frames, exist_ok=True)
for f in range(1, END + 1, step):
    scene.frame_set(f)
    young = max(0, 1 - f / 16) if hero else max(0, 1 - f / 8)
    rage.outputs[0].default_value = 1 + 5 * young ** 1.4
    old = min(1, max(0, (f - 14) / 46 if hero else f / 26))
    core.outputs[0].default_value = 62 * (1 - old) ** 1.8
    for part in ("smoke", "fire"):
        sky = part == "smoke"
        for link in list(vol.inputs["Emission Strength"].links):
            t.links.remove(link)
        if not sky:
            t.links.new(power, vol.inputs["Emission Strength"])
        vol.inputs["Emission Strength"].default_value = 0
        sun.hide_render = not sky
        back.inputs[1].default_value = .62 if sky else 0
        scene.render.filepath = os.path.join(frames, "%s%04d.exr" % (part, f))
        bpy.ops.render.render(write_still=True)
print("RENDERED", flush=True)
