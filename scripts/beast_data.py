"""Everything about the ten beasts that is data and not code: portals, items, biomes, structures, loot, advancements and texts.
Run it after changing a table: python scripts/beast_data.py"""
import copy
import json
from pathlib import Path

RES = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS, DATA = RES / "assets/arcane_grimoires", RES / "data/arcane_grimoires"
ID = "arcane_grimoires:"
TIERS = ("common", "rare", "epic", "legendary")

# Tier, weight in the overworld, fog, music, particle of the air, treasure of its chests and biomes of its entrance.
BEASTS = {
    "salamander": (0, 0x3A1408, "nether.basalt_deltas", "ash", [("magma_cream", 2, 5), ("blaze_powder", 2, 5), ("quartz", 4, 10)],
                   "badlands wooded_badlands eroded_badlands desert savanna savanna_plateau"),
    "roc": (0, 0x9CC8C4, "overworld.meadow", "white_ash", [("feather", 4, 10), ("phantom_membrane", 1, 3), ("wind_charge", 2, 6)],
            "windswept_hills windswept_gravelly_hills windswept_forest windswept_savanna meadow cherry_grove stony_peaks sunflower_plains"),
    "titan": (0, 0x4A3A22, "overworld.dripstone_caves", "ash", [("honeycomb", 3, 8), ("raw_iron", 3, 8), ("copper_ingot", 4, 10)],
              "plains forest birch_forest flower_forest windswept_gravelly_hills wooded_badlands"),
    "leviathan": (1, 0x0B3A52, "under_water", "underwater", [("prismarine_shard", 4, 10), ("prismarine_crystals", 3, 8), ("nautilus_shell", 1, 2)],
                  "beach snowy_beach stony_shore swamp mangrove_swamp"),
    "behemoth": (1, 0x3A1216, "nether.crimson_forest", "crimson_spore", [("copper_ingot", 5, 12), ("redstone", 4, 12), ("lightning_rod", 1, 2)],
                 "plains sunflower_plains savanna windswept_savanna taiga"),
    "hydra": (1, 0x24401C, "overworld.lush_caves", "spore_blossom_air", [("slime_ball", 2, 6), ("glow_berries", 4, 10), ("spider_eye", 2, 5)],
              "jungle sparse_jungle bamboo_jungle swamp mangrove_swamp"),
    "dragon": (2, 0x6E92B4, "overworld.frozen_peaks", "snowflake", [("blue_ice", 2, 6), ("lapis_lazuli", 4, 12), ("ender_pearl", 1, 3)],
               "snowy_plains ice_spikes snowy_taiga grove snowy_slopes"),
    "wolf": (2, 0x140A20, "overworld.deep_dark", "reverse_portal", [("amethyst_shard", 3, 8), ("ender_pearl", 1, 3), ("bone", 3, 8)],
             "dark_forest taiga old_growth_pine_taiga old_growth_spruce_taiga snowy_taiga"),
    "sphinx": (3, 0x5A4418, "end", "end_rod", [("lapis_lazuli", 5, 14), ("clock", 1, 1), ("ender_pearl", 2, 4)], "desert badlands eroded_badlands savanna savanna_plateau"),
    "sovereign": (3, 0x280E36, "end", "reverse_portal", [("chorus_fruit", 3, 8), ("crying_obsidian", 1, 4), ("shulker_shell", 1, 1)],
                  "windswept_hills windswept_forest dark_forest meadow old_growth_birch_forest forest plains"),
}

# Entity, subtitle, dungeon, its subtitle, keeper of the third seal, owner of the set, weapon, what the weapon does, bonus of the set, where the portal is.
ES = {
    "salamander": ("Salamandra Volcánica", "La Llama Ceniza tiene hambre", "Caldera de la Salamandra", "El suelo todavía respira", "Guardián de la Ceniza", "de la Salamandra", "Colmillo de Magma",
                   "una línea de fuego que deja el suelo ardiendo", "El fuego y la lava no te hacen daño", "una colina de basalto con luz de brasas, en badlands, desiertos y sabanas"),
    "roc": ("Roc de la Tormenta", "El Vendaval Cortante tiene alas", "Nido de la Tormenta", "El viento sopla desde adentro", "Guardián del Vendaval", "del Roc", "Garras del Roc",
            "cinco plumas afiladas hacia donde mirás", "Saltás más alto y las caídas no te hacen daño", "un círculo de cuarzo y cobre verde, en montañas ventosas, praderas y campos de girasoles"),
    "titan": ("Titán de Ámbar", "La Roca Primordial se levanta", "Cantera del Titán", "Algo enorme durmió acá", "Guardián de la Roca", "del Titán", "Maza de Ámbar",
              "aplasta el suelo y suelta una onda", "Con media vida o menos, Resistencia", "una colina de toba con vetas de ámbar, en llanuras y bosques"),
    "leviathan": ("Leviatán Abisal", "Las Mareas Abisales suben", "Templo Abisal", "El agua se fue, pero volverá", "Guardián de la Marea", "del Leviatán", "Tridente Abisal",
                  "una marejada ancha y larga", "Respirás bajo el agua y nadás como un delfín", "un círculo de prismarina, en playas y pantanos"),
    "behemoth": ("Behemot del Trueno", "El Relámpago Carmesí embiste", "Fragua del Trueno", "Las paredes todavía tienen corriente", "Guardián del Trueno", "del Behemot", "Cuerno del Trueno",
                 "embestís diez bloques hacia adelante", "Tus golpes debilitan 3 s", "un círculo de cobre y ladrillo rojo, en llanuras, sabanas y taigas"),
    "hydra": ("Hidra de Espinas", "El Bosque Espinado tiene tres bocas", "Raíz de la Hidra", "Las raíces se mueven", "Guardián de las Espinas", "de la Hidra", "Colmillo de la Hidra",
              "raíces y veneno donde apuntás", "Con media vida o menos, Regeneración", "una colina de musgo, en junglas y pantanos"),
    "dragon": ("Dragón de Escarcha", "El Invierno Eterno despierta", "Cripta del Invierno", "Ni el eco se anima a volver", "Guardián del Invierno", "del Dragón", "Espada del Invierno",
               "tres alientos de hielo en abanico", "Tus golpes ralentizan 3 s", "una colina de pizarra y hielo azul, en los biomas nevados"),
    "wolf": ("Lobo del Eclipse", "El Eclipse Sombrío tiene colmillos", "Santuario del Eclipse", "La oscuridad te está mirando", "Guardián del Eclipse", "del Eclipse", "Colmillo del Eclipse",
             "aparecés detrás del enemigo y lo desgarrás", "Visión nocturna y Velocidad", "un círculo oscuro con amatista, en bosques oscuros y taigas"),
    "sphinx": ("Esfinge del Tiempo", "El Reloj Eterno hace una pregunta", "Biblioteca del Tiempo", "Ya estuviste acá, mañana", "Guardián de las Horas", "de la Esfinge", "Aguja de la Esfinge",
               "seis campanadas alrededor de donde apuntás y una en el medio. Adelanta 3 s tus recargas", "Cada muerte adelanta 2 s las recargas del grimorio", "un círculo de piedra del End y luz ocre, en desiertos, badlands y sabanas"),
    "sovereign": ("Soberano del Abismo", "La Gravedad Soberana exige rodillas", "Trono del Abismo", "Todo cae hacia adentro", "Guardián del Abismo", "del Soberano", "Cetro del Abismo",
                  "junta a los enemigos donde apuntás y los aplasta", "Resistencia permanente", "un círculo púrpura, en montañas ventosas, praderas, bosques y llanuras"),
}
EN = {
    "salamander": ("Volcanic Salamander", "The Ash Flame is hungry", "Salamander's Caldera", "The ground still breathes", "Keeper of the Ash", "Salamander", "Magma Fang",
                   "a line of fire that leaves the ground burning", "Fire and lava do not hurt you", "a basalt hill lit by embers, in badlands, deserts and savannas"),
    "roc": ("Storm Roc", "The Cutting Gale has wings", "Nest of the Storm", "The wind blows from within", "Keeper of the Gale", "Roc", "Roc Talons",
            "five sharp feathers where you look", "You jump higher and falls do not hurt you", "a circle of quartz and green copper, in windswept hills, meadows and sunflower plains"),
    "titan": ("Amber Titan", "The Primordial Stone rises", "Titan's Quarry", "Something huge slept here", "Keeper of the Stone", "Titan", "Amber Mace",
              "crushes the ground and sends out a wave", "At half health or less, Resistance", "a tuff hill veined with amber, in plains and forests"),
    "leviathan": ("Abyssal Leviathan", "The Abyssal Tides rise", "Abyssal Temple", "The water left, but it will return", "Keeper of the Tide", "Leviathan", "Abyssal Trident",
                  "a wide and long tidal surge", "You breathe underwater and swim like a dolphin", "a prismarine circle, on beaches and in swamps"),
    "behemoth": ("Thunder Behemoth", "The Crimson Lightning charges", "Forge of Thunder", "The walls are still live", "Keeper of the Thunder", "Behemoth", "Thunder Horn",
                 "you charge ten blocks forward", "Your blows weaken for 3 s", "a circle of copper and red brick, in plains, savannas and taigas"),
    "hydra": ("Thorn Hydra", "The Thornwood has three mouths", "Root of the Hydra", "The roots are moving", "Keeper of the Thorns", "Hydra", "Hydra Fang",
              "roots and poison where you aim", "At half health or less, Regeneration", "a mossy hill, in jungles and swamps"),
    "dragon": ("Frost Dragon", "The Eternal Winter awakens", "Crypt of Winter", "Not even the echo dares to return", "Keeper of the Winter", "Dragon", "Winter Sword",
               "three fanned breaths of ice", "Your blows slow for 3 s", "a hill of deepslate and blue ice, in snowy biomes"),
    "wolf": ("Eclipse Wolf", "The Shadow Eclipse has fangs", "Sanctuary of the Eclipse", "The dark is looking at you", "Keeper of the Eclipse", "Eclipse", "Eclipse Fang",
             "you appear behind the enemy and tear at it", "Night Vision and Speed", "a dark circle with amethyst, in dark forests and taigas"),
    "sphinx": ("Sphinx of Time", "The Eternal Clock asks a question", "Library of Time", "You were already here, tomorrow", "Keeper of the Hours", "Sphinx", "Sphinx Needle",
               "six chimes around where you aim and one in the middle. Takes 3 s off your recharges", "Each kill takes 2 s off your grimoire recharges", "a circle of end stone and ochre light, in deserts, badlands and savannas"),
    "sovereign": ("Sovereign of the Abyss", "The Sovereign Gravity demands that you kneel", "Throne of the Abyss", "Everything falls inwards", "Keeper of the Abyss", "Sovereign", "Abyssal Sceptre",
                  "gathers enemies where you aim and crushes them", "Permanent Resistance", "a purple circle, in windswept hills, meadows, forests and plains"),
}
PARTS = {"helmet": ("Yelmo", "Helmet"), "chestplate": ("Coraza", "Chestplate"), "leggings": ("Grebas", "Leggings"), "boots": ("Botas", "Boots")}
# What a Spaniard says otherwise.
SPAIN = {"mirás": "miras", "Saltás": "Saltas", "acá": "aquí", "Respirás": "Respiras", "nadás": "nadas", "embestís": "embistes", "apuntás": "apuntas", "aparecés": "apareces", "desgarrás": "desgarras",
         "Buscá": "Busca", "cruzá": "cruza", "tengas": "tengas", "Podés": "Puedes", "Derrotá": "Derrota", "Pegale": "Pégale"}


def spain(text):
    for here, there in SPAIN.items():
        text = text.replace(here, there)
    return text


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def write(path, body):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(body, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def item(name, low=1, high=1, weight=None):
    entry = {"type": "minecraft:item", "name": name if ":" in name else "minecraft:" + name}
    if weight:
        entry["weight"] = weight
    if high > 1:
        entry["functions"] = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}]
    return entry


def pool(entry, chance=None):
    body = {"rolls": 1}
    if chance:
        body["conditions"] = [{"condition": "minecraft:random_chance", "chance": chance}]
    return {**body, "entries": entry if isinstance(entry, list) else [entry]}


def drops(name, tier):
    stones = [item(ID + "medium_magic_stone", weight=3), item(ID + "high_magic_stone", weight=1)], item(ID + "high_magic_stone"), item(ID + "high_magic_stone", 2, 3), item(ID + "high_magic_stone", 3, 5)
    low, high = ((2, 3), (3, 5), (5, 8), (6, 10))[tier]
    pools = [pool(stones[tier]), pool(item(ID + "mana_essence", low, high)), pool(item(ID + "affinity_essence", low, high)), pool(item(*BEASTS[name][4][0]))]
    pools.append(pool(item(ID + "sealed_page"), (.15, .3)[tier]) if tier < 2 else pool(item(ID + "sealed_page")))
    return {"type": "minecraft:entity", "random_sequence": f"{ID}entities/{name}", "pools": pools}


def chests(name, tier):
    for rich in ("", "_rich"):
        body = copy.deepcopy(read(DATA / f"loot_table/chests/dungeon_herald{rich}.json"))
        body["random_sequence"] = f"{ID}chests/dungeon_{name}{rich}"
        own = {"minecraft:obsidian", "minecraft:ender_pearl", "minecraft:amethyst_shard", "minecraft:crying_obsidian"} | (set() if tier > 1 else {"minecraft:netherite_scrap"})
        first = body["pools"][0]
        first["entries"] = [entry for entry in first["entries"] if entry["name"] not in own] + [item(thing, low, high, 8) for thing, low, high in BEASTS[name][4]]
        # The rarer the grimoire, the fuller its chests.
        low, high = ((3, 5), (4, 6), (4, 7), (5, 8))[tier] if not rich else ((2, 4), (3, 4), (3, 5), (4, 6))[tier]
        first["rolls"] = {"type": "minecraft:uniform", "min": low, "max": high}
        if rich:
            body["pools"][-1]["conditions"][0]["chance"] = (.08, .14, .22, .35)[tier]
        write(DATA / f"loot_table/chests/dungeon_{name}{rich}.json", body)


def deed(name):
    return {"trigger": ID + "deed", "conditions": {"deed": name}}


def advancement(name, parent, icon, frame, experience, requirements=None):
    body = {"parent": ID + parent, "display": {"icon": {"id": ID + icon}, "title": {"translate": f"advancements.arcane_grimoires.{name}.title"},
            "description": {"translate": f"advancements.arcane_grimoires.{name}.description"}, "frame": frame},
            "criteria": {each: deed(each) for each in BEASTS}}
    if requirements:
        body["requirements"] = requirements
    body["rewards"] = {"experience": experience}
    write(DATA / f"advancement/{name}.json", body)


states = read(ASSETS / "blockstates/boss_portal.json")
gladius = read(ASSETS / "models/item/champion_gladius.json")
for name, (tier, fog, music, air, treasure, biomes) in BEASTS.items():
    for closed in ("", "_closed"):
        for axis in "xz":
            model = read(ASSETS / f"models/block/boss_portal_herald{closed}_{axis}.json")
            write(ASSETS / f"models/block/boss_portal_{name}{closed}_{axis}.json", json.loads(json.dumps(model).replace("boss_portal_herald", "boss_portal_" + name)))
            states["variants"][f"axis={axis},kind={name},open={'false' if closed else 'true'}"] = {"model": f"{ID}block/boss_portal_{name}{closed}_{axis}"}
    for part in PARTS:
        write(ASSETS / f"models/item/{name}_{part}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}item/{name}_{part}"}})
        slot = {"helmet": "head", "chestplate": "chest", "leggings": "leg", "boots": "foot"}[part]
        tag = RES / f"data/minecraft/tags/item/{slot}_armor.json"
        body = read(tag)
        if f"{ID}{name}_{part}" not in body["values"]:
            body["values"].append(f"{ID}{name}_{part}")
        write(tag, body)
    write(ASSETS / f"models/item/fang_{name}.json", {**gladius, "textures": {"layer0": f"{ID}item/fang_{name}"}})
    write(ASSETS / f"models/item/{name}_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})
    swords = read(RES / "data/minecraft/tags/item/swords.json")
    if f"{ID}fang_{name}" not in swords["values"]:
        swords["values"].append(f"{ID}fang_{name}")
    write(RES / "data/minecraft/tags/item/swords.json", swords)

    biome = read(DATA / "worldgen/biome/dungeon_herald.json")
    effects = biome["effects"]
    effects["fog_color"] = effects["sky_color"] = fog
    effects["particle"]["options"]["type"] = "minecraft:" + air
    effects["music"]["sound"] = "minecraft:music." + music
    if name == "dragon":
        biome["temperature"] = 0.0
    write(DATA / f"worldgen/biome/dungeon_{name}.json", biome)
    gate = read(DATA / "worldgen/structure/rupture_sanctuary.json")
    gate["kind"], gate["biomes"] = name, f"#{ID}has_structure/{name}_gate"
    write(DATA / f"worldgen/structure/{name}_gate.json", gate)
    write(DATA / f"tags/worldgen/biome/has_structure/{name}_gate.json", {"replace": False, "values": ["minecraft:" + each for each in biomes.split()]})
    chests(name, tier)
    write(DATA / f"loot_table/entities/{name}.json", drops(name, tier))
write(ASSETS / "blockstates/boss_portal.json", states)
write(DATA / "worldgen/structure_set/beast_gates.json", {"structures": [{"structure": f"{ID}{name}_gate", "weight": (10, 6, 4, 2)[beast[0]]} for name, beast in BEASTS.items()],
      "placement": {"type": "minecraft:random_spread", "spacing": 24, "separation": 10, "salt": 1187306429, "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 6}}})
advancement("first_beast", "root", "fang_salamander", "task", 50, [list(BEASTS)])
advancement("all_beasts", "first_beast", "fang_sovereign", "challenge", 500)

RARITY = {"es": ("Común", "Raro", "Épico", "Legendario"), "en": ("Common", "Rare", "Epic", "Legendary")}
for language in ("es_ar", "es_es", "en_us"):
    path = ASSETS / f"lang/{language}.json"
    strings = read(path)
    es = language != "en_us"
    say = spain if language == "es_es" else (lambda text: text)
    put = lambda key, text: strings.__setitem__(key, say(text))
    for name, (who, line, place, sub, keeper, owner, weapon, blow, bonus, where) in (ES if es else EN).items():
        put(f"entity.arcane_grimoires.{name}", who)
        put(f"beast.arcane_grimoires.{name}.subtitle", line)
        put(f"item.arcane_grimoires.{name}_spawn_egg", f"Huevo generador de {who}" if es else f"{who} Spawn Egg")
        for part, words in PARTS.items():
            put(f"item.arcane_grimoires.{name}_{part}", f"{words[0]} {owner}" if es else f"{owner} {words[1]}")
        put(f"item.arcane_grimoires.fang_{name}", weapon)
        put(f"item.arcane_grimoires.fang_{name}.use", f"Clic derecho: {blow}." if es else f"Right click: {blow}.")
        put(f"tooltip.arcane_grimoires.set.{name}", f"Set {owner} (4 piezas)" if es else f"{owner} set (4 pieces)")
        put(f"tooltip.arcane_grimoires.set.{name}.bonus", bonus)
        put(f"message.arcane_grimoires.dungeon.{name}", place)
        put(f"message.arcane_grimoires.dungeon.{name}.sub", sub)
        put(f"message.arcane_grimoires.dungeon.{name}.elite", keeper)
        article = "la " if who.split()[0] in ("Salamandra", "Hidra", "Esfinge") else "el "
        put(f"jei.arcane_grimoires.dungeon_{name}", f"Botín de {who} ({RARITY['es'][BEASTS[name][0]]}), al final de su dungeon. Buscá {where} y cruzá el portal. Cada victoria da dos piezas que todavía no tengas.".replace("de " + who, ("del " if article == "el " else "de la ") + who) if es
            else f"Spoils of the {who} ({RARITY['en'][BEASTS[name][0]]}), at the end of its dungeon. Look for {where}, and cross the portal. Each victory gives two pieces you do not have yet.")
    put("beast.arcane_grimoires.outside", "Solo podés hacerle daño desde adentro de su círculo" if es else "You can only hurt it from inside its circle")
    put("beast.arcane_grimoires.rage", "%s se enfurece" if es else "%s is enraged")
    put("beast.arcane_grimoires.exposed", "¡Bajó la guardia! Recibe un 50% más de daño" if es else "Its guard is down! It takes 50% more damage")
    put("beast.arcane_grimoires.not_now", "No hay ninguna bestia cerca que pueda hacer eso ahora" if es else "No beast nearby can do that now")
    put("advancements.arcane_grimoires.first_beast.title", "La bestia del grimorio" if es else "The beast of the grimoire")
    put("advancements.arcane_grimoires.first_beast.description", "Derrotá a una de las diez bestias de los grimorios. Sus portales están en ruinas y colinas de casi todos los biomas." if es
        else "Defeat one of the ten beasts of the grimoires. Their portals stand in ruins and hills across most biomes.")
    put("advancements.arcane_grimoires.all_beasts.title", "Bestiario completo" if es else "Complete bestiary")
    put("advancements.arcane_grimoires.all_beasts.description", "Derrotá a las diez bestias, desde la Salamandra hasta el Soberano del Abismo." if es else "Defeat all ten beasts, from the Salamander to the Sovereign of the Abyss.")
    if language == "es_es":
        strings["beast.arcane_grimoires.outside"] = "Solo puedes hacerle daño desde dentro de su círculo"
    write(path, strings)
print("ok")