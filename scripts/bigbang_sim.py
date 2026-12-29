"""Big Bang / Fin del Espacio: weightless blast simulation, rendered to frames for the in-game flipbook.

blender -b --factory-startup -P bigbang_sim.py -- <work folder> <resolution> <pixels> <samples> [frame,frame,...]

A resolution of 0 skips the simulation and renders the one already baked.

The gas starts as a tiny ball that tears itself apart in every direction and cools from white gold to violet and deep blue.
"""
import bpy, sys, os, math
from mathutils import Vector

work, res, pixels, samples = sys.argv[sys.argv.index("--") + 1:][:4]
rest = sys.argv[sys.argv.index("--") + 5:]
res, pixels, samples = int(res), int(pixels), int(samples)
END = 60
SIDE = 6.0
BAKED = os.path.join(work, "bang_baked.blend")
wanted = [int(x) for x in rest[0].split(",")] if rest else range(1, END + 1)

if res:
    bpy.ops.wm.read_factory_settings(use_empty=True)
else:
    bpy.ops.wm.open_mainfile(filepath=BAKED)
scene = bpy.context.scene
scene.frame_start, scene.frame_end = 1, END
scene.render.fps = 24


def ball(name, radius, at):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=4, radius=radius, location=at)
    o = bpy.context.object
    o.name = name
    o.hide_render = True
    return o


def key(owner, path, pairs):
    for frame, value in pairs:
        setattr(owner, path, value)
        owner.keyframe_insert(path, frame=frame)


def emitter(o, fuel, heat, normal, push, until, noise=1.0, start=1):
    o.modifiers.new("fluid", "FLUID").fluid_type = "FLOW"
    f = o.modifiers["fluid"].flow_settings
    f.flow_type, f.flow_behavior = "BOTH", "INFLOW"
    f.fuel_amount, f.temperature, f.density = fuel, heat, 1.0
    f.subframes = 3
    f.surface_distance = .6
    f.use_initial_velocity = True
    f.velocity_normal = normal
    f.velocity_coord = push
    tex = bpy.data.textures.new(o.name, "CLOUDS")
    tex.noise_scale, tex.noise_depth = .30 * noise, 4
    tex.contrast, tex.intensity = 3.2, .95
    f.use_texture, f.noise_texture, f.texture_size = True, tex, 1.0
    key(f, "texture_offset", [(1, 0.0), (END, 9.0)])
    key(f, "use_inflow", [(max(1, start - 1), start <= 1), (start, True), (until, True), (until + 1, False)])


def simulate():
    bpy.ops.mesh.primitive_cube_add(size=1)
    domain = bpy.context.object
    domain.name = "domain"
    domain.scale = (SIDE, SIDE, SIDE)
    bpy.ops.object.transform_apply(location=False, scale=True)
    domain.modifiers.new("fluid", "FLUID").fluid_type = "DOMAIN"
    d = domain.modifiers["fluid"].domain_settings
    d.domain_type = "GAS"
    d.resolution_max = res
    d.cache_directory = os.path.join(work, "cache_bang")
    d.cache_type = "ALL"
    d.cache_data_format = "OPENVDB"
    d.cache_frame_start, d.cache_frame_end = 1, END
    d.use_adaptive_domain = False
    d.use_adaptive_timesteps = True
    d.cfl_condition, d.timesteps_max, d.timesteps_min = 4, 6, 1
    d.use_dissolve_smoke, d.dissolve_speed, d.use_dissolve_smoke_log = True, 95, True
    # No up or down: only its own pressure moves this gas.
    d.alpha, d.beta, d.vorticity, d.burning_rate = 0, 0, .40, .55
    d.flame_smoke, d.flame_vorticity = 1.0, .7
    d.flame_max_temp, d.flame_ignition = 2.4, 1.2
    d.time_scale = 1.15
    emitter(ball("heart", .30, (0, 0, 0)), 1.9, 2.4, 9.0, (0, 0, 0), 4)
    for i in range(64):
        z = 1 - 2 * (i + .5) / 64
        a, r = i * 2.39996, math.sqrt(1 - z * z)
        way = Vector((math.cos(a) * r, math.sin(a) * r, z))
        fast = 7.0 + 11.0 * (.5 + .5 * math.sin(i * 4.7)) ** 2
        emitter(ball("jet%d" % i, .055 + .06 * (.5 + .5 * math.sin(i * 3.3)), way * .34), 1.6, 2.2, 1.2, way * fast, 3 + i % 5, .5, 1 + i % 2)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(work, "bang.blend"))
    bpy.context.view_layer.objects.active = domain
    domain.select_set(True)
    print("BAKE", bpy.ops.fluid.bake_all(), flush=True)
    bpy.ops.wm.save_as_mainfile(filepath=BAKED)
    return domain


domain = simulate() if res else bpy.data.objects["domain"]

# ---- material
mat = bpy.data.materials.new("nebula")
if hasattr(mat, "use_nodes"):
    mat.use_nodes = True
domain.data.materials.clear()
domain.data.materials.append(mat)
t = mat.node_tree
t.nodes.clear()


def N(kind, **values):
    n = t.nodes.new(kind)
    for a, b in values.items():
        setattr(n, a, b)
    return n


def maths(op, a, b=0.0, clamp=False):
    n = N("ShaderNodeMath", operation=op, use_clamp=clamp)
    for i, v in enumerate((a, b)):
        if isinstance(v, (int, float)):
            n.inputs[i].default_value = v
        else:
            t.links.new(v, n.inputs[i])
    return n.outputs[0]


out, vol = N("ShaderNodeOutputMaterial"), N("ShaderNodeVolumePrincipled")
t.links.new(vol.outputs[0], out.inputs["Volume"])
density = N("ShaderNodeAttribute", attribute_name="density").outputs["Fac"]
flame = N("ShaderNodeAttribute", attribute_name="flame").outputs["Fac"]
vol.inputs["Density Attribute"].default_value = ""
vol.inputs["Color"].default_value = (.05, .035, .11, 1)

# Fine threads on top of the simulated shapes. They travel outwards with the gas.
place = N("ShaderNodeTexCoord").outputs["Object"]
grown = N("ShaderNodeValue")
ray = N("ShaderNodeVectorMath", operation="NORMALIZE")
t.links.new(place, ray.inputs[0])
slow = N("ShaderNodeVectorMath", operation="SCALE")
t.links.new(place, slow.inputs[0])
t.links.new(grown.outputs[0], slow.inputs["Scale"])
shrink = N("ShaderNodeVectorMath", operation="ADD")
t.links.new(ray.outputs[0], shrink.inputs[0])
t.links.new(slow.outputs[0], shrink.inputs[1])
threads = N("ShaderNodeTexNoise")
threads.inputs["Scale"].default_value, threads.inputs["Detail"].default_value = 4.4, 9
threads.inputs["Roughness"].default_value, threads.inputs["Distortion"].default_value = .62, .9
t.links.new(shrink.outputs[0], threads.inputs["Vector"])
grain = threads.outputs[0]
ridge = maths("POWER", maths("SUBTRACT", 1.0, maths("MULTIPLY", maths("ABSOLUTE", maths("SUBTRACT", grain, .5)), 7.0), True), 2.0)

thin = N("ShaderNodeValue")
body = maths("MULTIPLY", maths("POWER", density, 1.25), maths("ADD", .06, maths("MULTIPLY", ridge, 4.2)))
t.links.new(maths("ADD", maths("MULTIPLY", body, thin.outputs[0]), maths("MULTIPLY", flame, 1.6)), vol.inputs["Density"])

# Colour goes by distance to the middle and by how much the gas still burns.
reach = N("ShaderNodeVectorMath", operation="LENGTH")
t.links.new(place, reach.inputs[0])
cool, burn = N("ShaderNodeValue"), N("ShaderNodeValue")
warmth = maths("ADD", maths("MULTIPLY", flame, 1.1),
               maths("SUBTRACT", cool.outputs[0], maths("ADD", maths("MULTIPLY", reach.outputs["Value"], .20), maths("MULTIPLY", maths("SUBTRACT", grain, .5), 1.1))), True)
ramp = N("ShaderNodeValToRGB")
stops = [(0, (.05, .16, 1, 1)), (.20, (.20, .12, 1, 1)), (.40, (.55, .10, 1, 1)), (.58, (1, .14, .60, 1)),
         (.76, (1, .42, .24, 1)), (1, (1, .86, .58, 1))]
while len(ramp.color_ramp.elements) < len(stops):
    ramp.color_ramp.elements.new(.5)
for e, (at, color) in zip(ramp.color_ramp.elements, stops):
    e.position, e.color = at, color
t.links.new(warmth, ramp.inputs[0])
t.links.new(ramp.outputs[0], vol.inputs["Emission Color"])
shine = maths("MULTIPLY", body, burn.outputs[0])
t.links.new(maths("ADD", maths("MULTIPLY", maths("POWER", flame, 1.5), maths("ADD", 1.2, maths("MULTIPLY", ridge, 7.0))), shine), vol.inputs["Emission Strength"])

# ---- picture
scene.render.engine = "CYCLES"
world = bpy.data.worlds.new("void")
scene.world = world
if hasattr(world, "use_nodes"):
    world.use_nodes = True
for n in world.node_tree.nodes:
    if n.type == "BACKGROUND":
        n.inputs[1].default_value = 0
for old in [o for o in bpy.data.objects if o.type == "CAMERA"]:
    bpy.data.objects.remove(old)
cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam"))
scene.collection.objects.link(cam)
scene.camera = cam
away = 24.0
cam.location = (0, -away, 0)
cam.rotation_euler = (math.pi / 2, 0, 0)
cam.data.lens_unit = "FOV"
cam.data.angle = 2 * math.atan(SIDE / 2 / away)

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
c.volume_bounces, c.max_bounces = 1, 2
c.volume_step_rate = 1
scene.render.film_transparent = True
scene.render.resolution_x = scene.render.resolution_y = pixels
scene.render.image_settings.file_format = "OPEN_EXR"
scene.render.image_settings.color_mode = "RGBA"
scene.render.image_settings.color_depth = "16"
scene.view_settings.view_transform = "Raw"

frames = os.path.join(work, "frames_bang")
os.makedirs(frames, exist_ok=True)
for f in wanted:
    scene.frame_set(f)
    old = f / END
    # The camera is far away and flat, so the picture is the same from every side of the world.
    grown.outputs[0].default_value = .8 / (.35 + 2.4 * (1 - math.exp(-old * 3.2)))
    cool.outputs[0].default_value = 1.30 * math.exp(-old * 1.35)
    thin.outputs[0].default_value = 6 * math.exp(-old * .3)
    burn.outputs[0].default_value = 7.5 + 9 * math.exp(-f / 7)
    scene.render.filepath = os.path.join(frames, "bang%04d.exr" % f)
    bpy.ops.render.render(write_still=True)
print("RENDERED", flush=True)
