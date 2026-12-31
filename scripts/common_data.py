"""Everything about the common dungeons, those without a boss, that is data and not code: creatures, portals, biomes, entrances, chests and texts.
To add a creature, write it in its list here and run: python scripts/common_data.py"""
import copy
import json
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS, DATA = RES / "assets/arcane_grimoires", RES / "data/arcane_grimoires"
ID = "arcane_grimoires:"

# Creatures, fog, music, particle of the air, treasure of its chests and biomes of its entrance.
COMMON = {
    "catacombs": ("zombie skeleton husk bogged", 0x20261C, "overworld.deep_dark", "ash", [("bone", 3, 8), ("iron_ingot", 2, 6), ("emerald", 1, 4)],
                  "plains forest birch_forest flower_forest dark_forest swamp taiga old_growth_birch_forest meadow"),
    "mine": ("zombie skeleton spider cave_spider creeper", 0x1E1A16, "overworld.dripstone_caves", "white_ash", [("coal", 4, 12), ("raw_iron", 3, 9), ("raw_gold", 2, 6), ("diamond", 1, 2)],
             "windswept_hills windswept_gravelly_hills windswept_forest windswept_savanna badlands wooded_badlands savanna taiga old_growth_spruce_taiga old_growth_pine_taiga stony_peaks"),
    "warren": (f"{ID}goblin {ID}goblin_shaman spider zombie", 0x2A2414, "overworld.lush_caves", "mycelium", [("bread", 2, 5), ("leather", 2, 6), ("gold_ingot", 2, 6), ("emerald", 2, 5)],
               "plains sunflower_plains forest jungle sparse_jungle bamboo_jungle savanna savanna_plateau cherry_grove desert"),
}
# Dungeon, its subtitle and the captain of its last horde.
ES = {
    "catacombs": ("Catacumbas olvidadas", "Los muertos no saben que lo están", "Capitán de las Catacumbas"),
    "mine": ("Mina perdida", "Algo siguió cavando", "Capataz de la Mina"),
    "warren": ("Madriguera de goblins", "Huele a problemas", "Jefazo de la Madriguera"),
}
EN = {
    "catacombs": ("Forgotten Catacombs", "The dead do not know they are", "Captain of the Catacombs"),
    "mine": ("Lost Mine", "Something kept digging", "Foreman of the Mine"),
    "warren": ("Goblin Warren", "It smells like trouble", "Big Boss of the Warren"),
}
# Texts in Argentina, in Spain and in English.
WORDS = {
    "goal": ("Conseguí todos los sellos para abrir el portón del jefe. Sellos: %s/%s. El portal de atrás te lleva de vuelta.",
             "Consigue todos los sellos para abrir el portón del jefe. Sellos: %s/%s. El portal de atrás te lleva de vuelta.",
             "Earn every seal to open the gate of the boss. Seals: %s/%s. The portal behind you leads back."),
    "goal.common": ("Conseguí todos los sellos para abrir la última sala. Sellos: %s/%s. El portal de atrás te lleva de vuelta.",
                    "Consigue todos los sellos para abrir la última sala. Sellos: %s/%s. El portal de atrás te lleva de vuelta.",
                    "Earn every seal to open the last room. Seals: %s/%s. The portal behind you leads back."),
    "seal": ("Sello %s de %s", "Sello %s de %s", "Seal %s of %s"),
    "gate.sub.common": ("Adentro espera una horda", "Dentro espera una horda", "A horde waits inside"),
    "horde": ("¡Resistí tres oleadas!", "¡Resiste tres oleadas!", "Survive three waves!"),
    "closing.common": ("Esta dungeon ya está superada. Se cierra en %s min.", "Esta dungeon ya está superada. Se cierra en %s min.", "This dungeon is already cleared. It closes in %s min."),
}


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def write(path, body):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(body, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def full(name):
    return name if ":" in name else "minecraft:" + name


def chests(name, treasure):
    for rich in ("", "_rich"):
        body = copy.deepcopy(read(DATA / f"loot_table/chests/dungeon_salamander{rich}.json"))
        body["random_sequence"] = f"{ID}chests/dungeon_{name}{rich}"
        first = body["pools"][0]
        own = {"minecraft:magma_cream", "minecraft:blaze_powder", "minecraft:quartz", "minecraft:netherite_scrap"}
        first["entries"] = [entry for entry in first["entries"] if entry["name"] not in own] + [
            {"type": "minecraft:item", "name": full(thing), "weight": 9,
             "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}]} for thing, low, high in treasure]
        # Below those of any boss.
        first["rolls"] = {"type": "minecraft:uniform", "min": 2 if rich else 3, "max": 4}
        if rich:
            body["pools"][-1]["conditions"][0]["chance"] = .04
        write(DATA / f"loot_table/chests/dungeon_{name}{rich}.json", body)


states = read(ASSETS / "blockstates/boss_portal.json")
for name, (creatures, fog, music, air, treasure, biomes) in COMMON.items():
    write(DATA / f"tags/entity_type/dungeon/{name}.json", {"replace": False, "values": [full(each) for each in creatures.split()]})
    for closed in ("", "_closed"):
        for axis in "xz":
            model = read(ASSETS / f"models/block/boss_portal_herald{closed}_{axis}.json")
            write(ASSETS / f"models/block/boss_portal_{name}{closed}_{axis}.json", json.loads(json.dumps(model).replace("boss_portal_herald", "boss_portal_" + name)))
            states["variants"][f"axis={axis},kind={name},open={'false' if closed else 'true'}"] = {"model": f"{ID}block/boss_portal_{name}{closed}_{axis}"}
    biome = read(DATA / "worldgen/biome/dungeon_herald.json")
    effects = biome["effects"]
    effects["fog_color"] = effects["sky_color"] = fog
    effects["particle"]["options"]["type"] = "minecraft:" + air
    effects["music"]["sound"] = "minecraft:music." + music
    write(DATA / f"worldgen/biome/dungeon_{name}.json", biome)
    gate = read(DATA / "worldgen/structure/rupture_sanctuary.json")
    gate["kind"], gate["biomes"] = name, f"#{ID}has_structure/{name}_gate"
    write(DATA / f"worldgen/structure/{name}_gate.json", gate)
    write(DATA / f"tags/worldgen/biome/has_structure/{name}_gate.json", {"replace": False, "values": [full(each) for each in biomes.split()]})
    chests(name, treasure)
write(ASSETS / "blockstates/boss_portal.json", states)
write(DATA / "worldgen/structure_set/common_gates.json", {"structures": [{"structure": f"{ID}{name}_gate", "weight": 1} for name in COMMON],
      "placement": {"type": "minecraft:random_spread", "spacing": 18, "separation": 8, "salt": 902417355, "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 5}}})

for index, language in enumerate(("es_ar", "es_es", "en_us")):
    path = ASSETS / f"lang/{language}.json"
    strings = read(path)
    for key, texts in WORDS.items():
        strings["message.arcane_grimoires.dungeon." + key] = texts[index]
    for name, (place, sub, captain) in (EN if index == 2 else ES).items():
        strings[f"message.arcane_grimoires.dungeon.{name}"] = place
        strings[f"message.arcane_grimoires.dungeon.{name}.sub"] = sub
        strings[f"message.arcane_grimoires.dungeon.{name}.elite"] = captain
    write(path, strings)
print("ok")
