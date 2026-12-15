"""Blender script: a carved stone castle emblem (keep, two towers, battlements, lit gate) rendered on
a transparent background. Everything is modelled and shaded procedurally, no generated imagery.

blender -b -P tools/logo_stone.py -- <out.png> [samples]
"""
import math
import sys

import bpy
from mathutils import Vector

argv = sys.argv[sys.argv.index("--") + 1:]
OUT = argv[0]
SAMPLES = int(argv[1]) if len(argv) > 1 else 64

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene


def box(x0, x1, z0, z1, depth):
    bpy.ops.mesh.primitive_cube_add(location=((x0 + x1) / 2, 0, (z0 + z1) / 2))
    o = bpy.context.object
    o.scale = ((x1 - x0) / 2, depth, (z1 - z0) / 2)
    bpy.ops.object.transform_apply(scale=True)
    return o


def merlons(x0, x1, z, count, width, height, depth):
    step = (x1 - x0 - width) / (count - 1)
    return [box(x0 + i * step, x0 + i * step + width, z, z + height, depth) for i in range(count)]


def apply(o, mod):
    bpy.context.view_layer.objects.active = o
    bpy.ops.object.modifier_apply(modifier=mod.name)


# --- the solid ---------------------------------------------------------------------------------
parts = [
    box(-1.7, 1.7, 0, 6.3, 0.6),            # keep
    box(-1.95, 1.95, 5.9, 6.5, 0.72),       # keep's corbelled walk
    box(-4.3, -2.5, 0, 4.5, 0.7),           # left tower
    box(2.5, 4.3, 0, 4.5, 0.7),             # right tower
    box(-4.5, -2.3, 4.1, 4.7, 0.82),
    box(2.3, 4.5, 4.1, 4.7, 0.82),
    box(-2.5, -1.7, 0, 2.9, 0.45),          # curtain walls
    box(1.7, 2.5, 0, 2.9, 0.45),
    box(-4.7, 4.7, -0.7, 0.05, 0.9),        # plinth
]
parts += merlons(-1.95, 1.95, 6.5, 4, 0.62, 0.75, 0.72)
parts += merlons(-4.5, -2.3, 4.7, 3, 0.5, 0.65, 0.82)
parts += merlons(2.3, 4.5, 4.7, 3, 0.5, 0.65, 0.82)
parts += [box(-2.3, -1.9, 2.9, 3.35, 0.45), box(1.9, 2.3, 2.9, 3.35, 0.45)]

bpy.ops.object.select_all(action="DESELECT")
for o in parts:
    o.select_set(True)
bpy.context.view_layer.objects.active = parts[0]
bpy.ops.object.join()
castle = bpy.context.object
castle.name = "Castle"

m = castle.modifiers.new("union", "REMESH")
m.mode = "VOXEL"
m.voxel_size = 0.045
apply(castle, m)

# --- openings ----------------------------------------------------------------------------------
holes = []


def arch(cx, width, z0, z1):
    r = width / 2
    a = box(cx - r, cx + r, z0, z1, 2)
    bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=4, location=(cx, 0, z1), rotation=(math.pi / 2, 0, 0), vertices=48)
    holes.extend([a, bpy.context.object])
    return (cx - r, cx + r, z0, z1 + r)


openings = [
    arch(0, 1.5, -0.2, 1.75),
    arch(0, 0.62, 4.2, 4.85),
    arch(-3.4, 0.22, 2.0, 3.0),
    arch(3.4, 0.22, 2.0, 3.0),
]
holes += [box(-3.7, -3.1, 2.62, 2.78, 2), box(3.1, 3.7, 2.62, 2.78, 2)]

for h in holes:
    b = castle.modifiers.new("cut", "BOOLEAN")
    b.operation = "DIFFERENCE"
    b.solver = "EXACT"
    b.object = h
    apply(castle, b)
    h.hide_render = True
    h.hide_viewport = True

m = castle.modifiers.new("again", "REMESH")
m.mode = "VOXEL"
m.voxel_size = 0.04
apply(castle, m)

# Rocky surface, then chiselled into flat facets.
tex = bpy.data.textures.new("rock", "CLOUDS")
tex.noise_scale = 0.55
tex.noise_depth = 3
d = castle.modifiers.new("rock", "DISPLACE")
d.texture = tex
d.strength = 0.13
d.mid_level = 0.5
dec = castle.modifiers.new("chisel", "DECIMATE")
dec.ratio = 0.06
for poly in castle.data.polygons:
    poly.use_smooth = False


# --- materials ---------------------------------------------------------------------------------
def node(nodes, kind, **values):
    n = nodes.new(kind)
    for key, value in values.items():
        if hasattr(n, key):
            setattr(n, key, value)
        else:
            n.inputs[key].default_value = value
    return n


def mix(nodes, links, fac, a, b):
    n = nodes.new("ShaderNodeMix")
    n.data_type = "RGBA"
    colours = [s for s in n.inputs if s.type == "RGBA"]
    factor = [s for s in n.inputs if s.name == "Factor" and s.type == "VALUE"][0]
    for socket, value in ((factor, fac), (colours[0], a), (colours[1], b)):
        if isinstance(value, tuple):
            socket.default_value = value
        else:
            links.new(value, socket)
    return [s for s in n.outputs if s.type == "RGBA"][0]


def stone_material():
    mat = bpy.data.materials.new("Stone")
    mat.use_nodes = True
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    nodes.clear()
    out = node(nodes, "ShaderNodeOutputMaterial")
    bsdf = node(nodes, "ShaderNodeBsdfPrincipled")
    bsdf.inputs["Roughness"].default_value = 0.88
    links.new(bsdf.outputs[0], out.inputs["Surface"])

    coords = node(nodes, "ShaderNodeTexCoord")
    mapping = node(nodes, "ShaderNodeMapping")
    mapping.inputs["Rotation"].default_value = (math.pi / 2, 0, 0)
    links.new(coords.outputs["Object"], mapping.inputs["Vector"])

    bricks = node(nodes, "ShaderNodeTexBrick")
    bricks.inputs["Scale"].default_value = 1.0
    bricks.inputs["Mortar Size"].default_value = 0.018
    bricks.inputs["Brick Width"].default_value = 1.25
    bricks.inputs["Row Height"].default_value = 0.52
    bricks.offset = 0.5
    bricks.inputs["Color1"].default_value = (1, 1, 1, 1)
    bricks.inputs["Color2"].default_value = (0.78, 0.78, 0.78, 1)
    links.new(mapping.outputs[0], bricks.inputs["Vector"])

    noise = node(nodes, "ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 3.5
    noise.inputs["Detail"].default_value = 8
    links.new(coords.outputs["Object"], noise.inputs["Vector"])

    cracks = node(nodes, "ShaderNodeTexVoronoi")
    cracks.feature = "DISTANCE_TO_EDGE"
    cracks.inputs["Scale"].default_value = 0.9
    links.new(coords.outputs["Object"], cracks.inputs["Vector"])
    crack_mask = node(nodes, "ShaderNodeMapRange")
    crack_mask.inputs["From Min"].default_value = 0.0
    crack_mask.inputs["From Max"].default_value = 0.01
    crack_mask.inputs["To Min"].default_value = 1.0
    crack_mask.inputs["To Max"].default_value = 0.0
    links.new(cracks.outputs["Distance"], crack_mask.inputs["Value"])
    gate_noise = node(nodes, "ShaderNodeTexNoise")
    gate_noise.inputs["Scale"].default_value = 1.2
    links.new(coords.outputs["Object"], gate_noise.inputs["Vector"])
    gate = node(nodes, "ShaderNodeMapRange")
    gate.inputs["From Min"].default_value = 0.5
    gate.inputs["From Max"].default_value = 0.56
    links.new(gate_noise.outputs["Fac"], gate.inputs["Value"])
    crack_gated = node(nodes, "ShaderNodeMath", operation="MULTIPLY")
    links.new(crack_mask.outputs["Result"], crack_gated.inputs[0])
    links.new(gate.outputs["Result"], crack_gated.inputs[1])

    # Stone colour: warm grey with blotches, each brick a little different.
    base = mix(nodes, links, noise.outputs["Fac"], (0.36, 0.30, 0.26, 1), (0.62, 0.54, 0.47, 1))
    tinted = nodes.new("ShaderNodeMix")
    tinted.data_type = "RGBA"
    tinted.blend_type = "MULTIPLY"
    [s for s in tinted.inputs if s.name == "Factor" and s.type == "VALUE"][0].default_value = 1.0
    tc = [s for s in tinted.inputs if s.type == "RGBA"]
    links.new(base, tc[0])
    links.new(bricks.outputs["Color"], tc[1])
    tinted_out = [s for s in tinted.outputs if s.type == "RGBA"][0]
    mortar = mix(nodes, links, bricks.outputs["Fac"], tinted_out, (0.13, 0.10, 0.08, 1))
    cracked = mix(nodes, links, crack_gated.outputs[0], mortar, (0.05, 0.04, 0.035, 1))

    # Moss where the stone faces the sky.
    geometry = node(nodes, "ShaderNodeNewGeometry")
    up = node(nodes, "ShaderNodeSeparateXYZ")
    links.new(geometry.outputs["Normal"], up.inputs[0])
    facing = node(nodes, "ShaderNodeMapRange")
    facing.inputs["From Min"].default_value = 0.3
    facing.inputs["From Max"].default_value = 0.85
    links.new(up.outputs["Z"], facing.inputs["Value"])
    moss_noise = node(nodes, "ShaderNodeTexNoise")
    moss_noise.inputs["Scale"].default_value = 5
    moss_noise.inputs["Detail"].default_value = 6
    links.new(coords.outputs["Object"], moss_noise.inputs["Vector"])
    patchy = node(nodes, "ShaderNodeMapRange")
    patchy.inputs["From Min"].default_value = 0.38
    patchy.inputs["From Max"].default_value = 0.6
    links.new(moss_noise.outputs["Fac"], patchy.inputs["Value"])
    moss_amount = node(nodes, "ShaderNodeMath", operation="MULTIPLY")
    links.new(facing.outputs["Result"], moss_amount.inputs[0])
    links.new(patchy.outputs["Result"], moss_amount.inputs[1])
    mossy = mix(nodes, links, moss_amount.outputs[0], cracked, (0.12, 0.22, 0.05, 1))
    links.new(mossy, bsdf.inputs["Base Color"])

    # Bumps: mortar and cracks sink in, the surface is grainy.
    height = node(nodes, "ShaderNodeMath", operation="SUBTRACT")
    height.inputs[0].default_value = 1.0
    links.new(bricks.outputs["Fac"], height.inputs[1])
    height2 = node(nodes, "ShaderNodeMath", operation="SUBTRACT")
    links.new(height.outputs[0], height2.inputs[0])
    links.new(crack_gated.outputs[0], height2.inputs[1])
    grain = node(nodes, "ShaderNodeMath", operation="MULTIPLY_ADD")
    links.new(noise.outputs["Fac"], grain.inputs[0])
    grain.inputs[1].default_value = 0.25
    links.new(height2.outputs[0], grain.inputs[2])
    bump = node(nodes, "ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.2
    bump.inputs["Distance"].default_value = 0.04
    links.new(grain.outputs[0], bump.inputs["Height"])
    links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
    return mat


def flat_material(name, colour, emission=0.0, metallic=0.0, roughness=0.5):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = colour
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    if emission:
        bsdf.inputs["Emission Color"].default_value = colour
        bsdf.inputs["Emission Strength"].default_value = emission
    return mat


castle.data.materials.clear()
castle.data.materials.append(stone_material())
glow = flat_material("Glow", (1.0, 0.22, 0.02, 1), emission=2.2)
iron = flat_material("Iron", (0.08, 0.08, 0.09, 1), metallic=1, roughness=0.45)
flame = flat_material("Flame", (1.0, 0.35, 0.05, 1), emission=6)

# Warm light behind every opening.
for x0, x1, z0, z1 in openings:
    bpy.ops.mesh.primitive_plane_add(location=((x0 + x1) / 2, 0.25, (max(z0, 0) + z1) / 2), rotation=(math.pi / 2, 0, 0))
    p = bpy.context.object
    p.scale = ((x1 - x0) / 2 + 0.1, (z1 - max(z0, 0)) / 2 + 0.1, 1)
    p.data.materials.append(glow)
for x in (-3.4, 3.4):
    bpy.ops.mesh.primitive_plane_add(location=(x, 0.25, 2.7), rotation=(math.pi / 2, 0, 0))
    p = bpy.context.object
    p.scale = (0.4, 0.2, 1)
    p.data.materials.append(glow)

# A portcullis half raised in the gate.
bars = []
for i in range(5):
    x = -0.6 + i * 0.3
    bars.append(box(x - 0.04, x + 0.04, 0.85, 2.3, 0.04))
for z in (1.2, 1.75):
    bars.append(box(-0.72, 0.72, z - 0.04, z + 0.04, 0.04))
for i in range(5):
    x = -0.6 + i * 0.3
    bpy.ops.mesh.primitive_cone_add(radius1=0.06, depth=0.16, location=(x, 0, 0.77), rotation=(math.pi, 0, 0), vertices=8)
    bars.append(bpy.context.object)
for b in bars:
    b.location.y -= 0.2
    b.data.materials.append(iron)

# Two torches beside the gate.
for x in (-1.25, 1.25):
    bracket = box(x - 0.07, x + 0.07, 1.55, 1.95, 0.07)
    bracket.location.y = -0.72
    bracket.data.materials.append(iron)
    bpy.ops.mesh.primitive_ico_sphere_add(radius=0.13, location=(x, -0.74, 2.1), subdivisions=2)
    bpy.context.object.data.materials.append(flame)
    bpy.ops.object.light_add(type="POINT", location=(x, -1.1, 2.15))
    light = bpy.context.object.data
    light.energy = 60
    light.color = (1.0, 0.6, 0.25)
    light.shadow_soft_size = 0.2

bpy.ops.object.light_add(type="POINT", location=(0, -0.2, 1.0))
bpy.context.object.data.energy = 80
bpy.context.object.data.color = (1.0, 0.5, 0.18)


# --- camera and light --------------------------------------------------------------------------
def aim(o, target):
    direction = Vector(target) - o.location
    o.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()


bpy.ops.object.camera_add(location=(-6.5, -27, 1.4))
cam = bpy.context.object
cam.data.lens = 70
aim(cam, (0, 0, 3.15))
scene.camera = cam

for location, energy, colour, size in (((-11, -13, 15), 2300, (1.0, 0.84, 0.66), 5), ((10, 9, 11), 1100, (0.55, 0.7, 1.0), 4), ((6, -14, -2), 160, (0.8, 0.75, 0.9), 8)):
    bpy.ops.object.light_add(type="AREA", location=location)
    lamp = bpy.context.object
    lamp.data.energy = energy
    lamp.data.color = colour
    lamp.data.size = size
    aim(lamp, (0, 0, 3))

world = bpy.data.worlds.new("World")
scene.world = world
world.use_nodes = True
world.node_tree.nodes["Background"].inputs["Color"].default_value = (0.05, 0.05, 0.07, 1)
world.node_tree.nodes["Background"].inputs["Strength"].default_value = 0.2

scene.render.engine = "CYCLES"
scene.cycles.samples = SAMPLES
scene.cycles.use_denoising = True
scene.render.film_transparent = True
scene.render.resolution_x = 1400
scene.render.resolution_y = 1400
scene.view_settings.view_transform = "AgX"
scene.view_settings.look = "AgX - Medium High Contrast"
scene.render.image_settings.file_format = "PNG"
scene.render.image_settings.color_mode = "RGBA"
scene.render.filepath = OUT
bpy.ops.render.render(write_still=True)
