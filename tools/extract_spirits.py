"""Export the twelve supplied Blockbench projects. Run with Python 3, no dependencies."""
from pathlib import Path
import base64
import json
import struct

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/arcane_grimoires"
SOURCES = """abyssal_tides ash_flame crimson_lightning cutting_gale eternal_clock eternal_winter
phantasmal_steel primordial_rock shadow_eclipse sovereign_gravity star_void thornwood""".split()
IDS = {"primordial_rock": "primordial_stone", "star_void": "stellar_void",
       "phantasmal_steel": "phantom_steel"}


def point(v):
    return [-v[0], v[1], v[2]]


def rotation(v):
    return [-v[0], -v[1], v[2]]


def cube(src):
    lo, hi = src["from"], src["to"]
    result = {"origin": [-hi[0], lo[1], lo[2]],
              "size": [round(b-a, 6) for a, b in zip(lo, hi)], "uv": {}}
    if "rotation" in src:
        result.update(pivot=point(src["origin"]), rotation=rotation(src["rotation"]))
    if "inflate" in src:
        result["inflate"] = src["inflate"]
    for side, face in src["faces"].items():
        assert face["texture"] == 0 and not face.get("rotation")
        x, y, u, v = face["uv"]
        if side in ("up", "down"):
            x, y, u, v = u, v, x, y
        result["uv"][side] = {"uv": [x, y], "uv_size": [u-x, v-y]}
    return result


def export(name):
    data = json.loads((ROOT / "preview_pets" / (name+".bbmodel")).read_text(encoding="utf-8-sig"))
    ident = IDS.get(name, name)
    texture, = data["textures"]
    png = base64.b64decode(texture["source"].split(",", 1)[1], validate=True)
    assert png.startswith(b"\x89PNG") and struct.unpack(">II", png[16:24]) == (64, 64)
    elements = {c["uuid"]: c for c in data["elements"]}
    bones, names = [], {}

    def visit(group, parent=None):
        bone = dict(name=group["name"], pivot=point(group["origin"]))
        if parent:
            bone["parent"] = parent
        if "rotation" in group:
            bone["rotation"] = rotation(group["rotation"])
        bones.append(bone)
        names[group["uuid"]] = group["name"]
        for child in group["children"]:
            if isinstance(child, str):
                bone.setdefault("cubes", []).append(cube(elements.pop(child)))
            else:
                visit(child, group["name"])

    for group in data["outliner"]:
        visit(group)
    assert not elements and len(set(names.values())) == len(bones)
    desc = dict(identifier="geometry.spirit."+ident, texture_width=64, texture_height=64,
                visible_bounds_width=3, visible_bounds_height=3, visible_bounds_offset=[0, .5, 0])
    geo = {"format_version": "1.12.0", "minecraft:geometry": [dict(description=desc, bones=bones)]}
    clips = {}
    for clip in data["animations"]:
        tracks = {}
        for uid, track in clip["animators"].items():
            for key in track["keyframes"]:
                channel = key["channel"]
                assert channel in ("position", "rotation") and key["interpolation"] == "catmullrom"
                value, = key["data_points"]
                vec = [value[k] for k in "xyz"]
                vec = rotation(vec) if channel == "rotation" else point(vec)
                frames = tracks.setdefault(names[uid], {}).setdefault(channel, {})
                frames[str(key["time"])] = dict(post=vec, lerp_mode="catmullrom")
        clips[clip["name"]] = dict(loop=clip["loop"] == "loop", animation_length=clip["length"], bones=tracks)
    assert set(clips) == {"idle", "walk"}
    for path, contents in [(f"geo/spirits/{ident}.geo.json", geo),
                           (f"animations/spirits/{ident}.animation.json", dict(format_version="1.8.0", animations=clips)),
                           (f"textures/entity/spirits/{ident}.png", png)]:
        dest = ASSETS / path
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(contents if isinstance(contents, bytes) else (json.dumps(contents, indent=2)+"\n").encode())
    print(ident, len(data["elements"]), "cubes", len(bones), "bones")


if __name__ == "__main__":
    for source in SOURCES:
        export(source)
