"""Draws the forbidden page and the relic of each ninth technique, and writes their models, recipes and texts.

Usage:
  python scripts/secret_assets.py [preview.png]
Needs Pillow. The heart of the Rupture, relic of Stellar Void, keeps its own drawing and texts.
"""
import json
import sys
from pathlib import Path

from PIL import Image

RES = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS, DATA = RES / "assets/arcane_grimoires", RES / "data/arcane_grimoires"

# book: (relic, colours from dark to light, two vanilla ingredients: the four corners and the middle)
BOOKS = {
    "ash_flame": ("primal_ember", "3A0F0A 8E1F0A E8541A FFA63A FFF0B0", "blaze_rod", "netherite_scrap"),
    "cutting_gale": ("sky_feather", "1E4A44 3F8C7C 8FD9BE CFF5E4 FFFFFF", "wind_charge", "breeze_rod"),
    "primordial_stone": ("amber_heart", "3A2410 7A4A1C C98528 F2B94A FFEDB0", "amethyst_shard", "ancient_debris"),
    "abyssal_tides": ("trench_pearl", "08243A 125A78 2BADD2 86E4F2 F2FFFF", "prismarine_crystals", "heart_of_the_sea"),
    "crimson_lightning": ("thunder_horn", "3A0612 8E1024 E8283E FF7A86 FFE4E6", "redstone_block", "lightning_rod"),
    "thornwood": ("devouring_seed", "14290E 2F5A1C 5FA336 A8DE62 F0FFC0", "sweet_berries", "wither_rose"),
    "eternal_winter": ("frost_tear", "1C3E66 3F7FB8 86C8F0 C8EEFF FFFFFF", "blue_ice", "diamond"),
    "phantom_steel": ("kingless_hilt", "22263A 4A5270 8E98BC CBD3F0 FFFFFF", "iron_block", "netherite_ingot"),
    "shadow_eclipse": ("umbral_eye", "120A1E 34204E 6A4298 A67AD8 ECD8FF", "echo_shard", "wither_skeleton_skull"),
    "stellar_void": ("rift_heart", "160E33 382A78 6E58D0 AC98FF F0ECFF", "ender_eye", "nether_star"),
    "eternal_clock": ("stopped_gear", "3A2A10 7A5A22 C09438 E8C475 FFF4C8", "clock", "recovery_compass"),
    "sovereign_gravity": ("moon_shard", "28143E 543078 8E5AC4 C79AF0 F8ECFF", "shulker_shell", "lodestone"),
}
# 1 to 5 are the colours of the grimoire, o is the outline, the rest is in EXTRA.
EXTRA = {" ": None, "o": "0E080E", "r": "C22038", "k": "2A2230", "w": "F6F2E6", "g": "D9A93C", "G": "8A6420", "b": "5A3A22", "s": "6E6A74", "S": "A6A2AE"}
PAPER = {"p": "4A382B", "q": "6E5440", "t": "957456", "u": "B8946E"}

PAGE = [
    "   oooooooooo   ",
    "  otuuttuuttto  ",
    " otuutttuuuttqo ",
    " ouu33333333tqo ",
    " outttttttttqqo ",
    " ottt.......tqo ",
    " ouut.......tqo ",
    " ottt.......tqo ",
    " outt.......qqo ",
    " ottt.......tqo ",
    " ouuttttttttqpo ",
    " otu3rr33r3tqqo ",
    " ottuttttttqqpo ",
    "  oqt33r33tqpo  ",
    "   oqqoqqqopo   ",
    "    oo oooo     ",
]
SIGILS = {   # 7 by 5, in the middle of the page
    "ash_flame": ["...4...", "..34...", ".3453..", ".34543.", "..333.."],
    "cutting_gale": [".3333..", "....33.", "4444433", "....3..", ".333..."],
    "primordial_stone": ["...3...", "..343..", ".34543.", "3444443", "2222222"],
    "abyssal_tides": ["..33...", ".3..3..", "3....33", ".44.4..", "4..4.44"],
    "crimson_lightning": ["...44..", "..44...", ".44443.", "...43..", "..43..."],
    "thornwood": ["3..3..3", ".3.4.3.", "..343..", ".3.4.3.", "...3..."],
    "eternal_winter": ["3..4..3", ".3.4.3.", "4445444", ".3.4.3.", "3..4..3"],
    "phantom_steel": ["...4...", "...4...", "...4...", ".33333.", "...2..."],
    "shadow_eclipse": ["..333..", ".32...3", ".3.....", ".32...3", "..333.."],
    "stellar_void": ["...4...", "..343..", "3445443", "..343..", "...4..."],
    "eternal_clock": [".33333.", "3..4..3", "3..44.3", "3.....3", ".33333."],
    "sovereign_gravity": ["..333..", ".34443.", "5555555", ".34443.", "..333.."],
}
RELICS = {
    "primal_ember": ["                ", "       o        ", "      o3o  o    ", "   o  o34oo3o   ", "  o3o o343o3o   ", "  o33oo3443o    ", "  o343o3443o o  ", "   o34344543o3o ", "   o3445543433o ", "  o34455554433o ", "  o34555554432o ", "  o33455544322o ", "   o234443322o  ", "    o2233221o   ", "     o11111o    ", "      ooooo     "],
    "sky_feather": ["            ooo ", "          oo44o ", "        oo3445o ", "       o334455o ", "      o3344545o ", "     o3344554o  ", "    o33445544o  ", "    o3445443o   ", "   o3345443o    ", "   o334344oo    ", "   o343433o     ", "   o3433oo      ", "   o32oo        ", "  o2o           ", " o2o            ", "  o             "],
    "amber_heart": ["                ", "   ooo    ooo   ", "  oSSSo  osSSo  ", " oSs33oooo33Sso ", " oS33443s34433o ", " os34454334443o ", " o3345554s443so ", " os344544443sso ", "  os33s44433so  ", "  oss34443s3o   ", "   oss3443so    ", "    os33sso     ", "     os3so      ", "      oso       ", "       o        ", "                "],
    "trench_pearl": ["                ", "     oooooo     ", "   oo334433oo   ", "  o3344455433o  ", "  o3445555443o  ", " o334455554332o ", " o334445544332o ", " o233444443322o ", " o223333333222o ", " ok2223333222ko ", "  okk222222kko  ", " ooskkkkkkkkSoo ", " osSsssssssSsso ", "  osSsSsSsSso   ", "   oosssssoo    ", "     ooooo      "],
    "thunder_horn": ["  oo            ", " o4o            ", " o45o      oo   ", " o345o    o5o   ", " o3345o  o54o   ", "  o3344oo45o    ", "  o23344443o    ", "   o2334454oo   ", "   ok233344 45o ", "    ok2233345o  ", "     okk22333o  ", "    oGgkk222o   ", "   oGggGokkko   ", "   ogGGo ooo    ", "    ooo         ", "                "],
    "devouring_seed": ["       oo       ", "      o33o      ", "   o  o34o  o   ", "  o3oo3443oo3o  ", "  o233444332o   ", "   o2rrrrrr2o   ", "  o2rwrwrwrr2o  ", " o23rrkkkkrr32o ", " o234rkkkkr432o ", " o23rrkkkkrr32o ", "  o2rrwrwrwr2o  ", "   o2rrrrrr2o   ", "  o322444223o   ", "   oo122221oo   ", "     o1111o     ", "      oooo      "],
    "frost_tear": ["       oo       ", "       o4o      ", "      o45o      ", "      o345o     ", "     o3455o     ", "     o34454o    ", "    o334554o    ", "    o3345543o   ", "   o23344543o   ", "   o233445443o  ", "  o2234455433o  ", "  o2233455433o  ", "  o2223344332o  ", "   o122333221o  ", "    oo11221oo   ", "      ooooo     "],
    "kingless_hilt": ["            oo  ", "           o5o  ", "     oo   o45o  ", "    ogo  o34o   ", "    oggoo34o    ", "     oGgg3o     ", "      oGggo     ", "      obGggo    ", "     ob3oGggo   ", "    ob3o oGgo   ", "   ob3o   oo    ", "  ob3o          ", " oGgo           ", " og4go          ", " oGgo           ", "  oo            "],
    "umbral_eye": ["                ", "      oooo      ", "    oo2222oo    ", "   o22333322o   ", "  o2334444332o  ", " o233444444332o ", "o1234wwkkww4321o", "o123wwwkkwww321o", "o123wwwkkwww321o", "o1234wwkkww4321o", " o123344443321o ", "  o1223333221o  ", "   o11222211o   ", "  o2oo1111oo2o  ", "  oo  oooo  oo  ", "                "],
    "stopped_gear": ["      oooo      ", "   oo o34o oo   ", "  o34oo34oo43o  ", "  o3344554433o  ", "   o44333344o   ", " ooo43o  o34ooo ", "o3443o k  o3443o", "o4553  kk  3554o", "o3443      3443o", " ooo43o  o34ooo ", "   o44333344o   ", "  o2344554432o  ", "  o23oo34oo32o  ", "   oo o23o oo   ", "      oooo      ", "                "],
    "moon_shard": ["                ", "     ooooo      ", "   oo44454oo    ", "  o4445554o     ", " o443345o   o   ", " o43344o   o5o  ", "o44344o   o45o  ", "o4334o   o344o  ", "o3443o   o33o   ", "o33443o   oo    ", " o33443ooooo    ", " o2334434432o   ", "  o223333322o   ", "   oo22222oo    ", "     ooooo      ", "                "],
}

# relic name, lore, technique, boss with its article; in en_us, es_es. es_ar only changes what is in ARGENTINE.
TEXTS = {
    "ash_flame": (("Primal Ember", "It was burning before there was a sun.", "Bird of the End", "the Volcanic Salamander"),
                  ("Ascua Primigenia", "Ya ardía antes de que hubiera un sol.", "Ave del Fin", "la Salamandra Volcánica")),
    "cutting_gale": (("Feather of the Broken Sky", "It falls upwards when nobody is looking.", "Eye of the Broken Sky", "the Storm Roc"),
                     ("Pluma del Cielo Roto", "Cae hacia arriba cuando nadie la mira.", "Ojo del Cielo Roto", "el Roc de la Tormenta")),
    "primordial_stone": (("Amber Heart", "Something inside is still closing its fists.", "Hands of the Titan", "the Amber Titan"),
                         ("Corazón de Ámbar", "Algo adentro sigue cerrando los puños.", "Manos del Titán", "el Titán de Ámbar")),
    "abyssal_tides": (("Pearl of the Trench", "Whatever kept it had eight arms.", "Embrace of the Kraken", "the Abyssal Leviathan"),
                      ("Perla de la Fosa", "Lo que la cuidaba tenía ocho brazos.", "Abrazo del Kraken", "el Leviatán Abisal")),
    "crimson_lightning": (("Thunder Horn", "It hums before each storm.", "Lance of the Last Judgment", "the Thunder Behemoth"),
                          ("Cuerno del Trueno", "Zumba antes de cada tormenta.", "Lanza del Juicio Final", "el Behemot del Trueno")),
    "thornwood": (("Devouring Seed", "Do not water it.", "Devouring Rose", "the Thorn Hydra"),
                  ("Semilla Devoradora", "Mejor no regarla.", "Rosa Devoradora", "la Hidra de Espinas")),
    "eternal_winter": (("Frost Tear", "The dragon only cried once.", "Frost Cathedral", "the Frost Dragon"),
                       ("Lágrima de Escarcha", "El dragón solo lloró una vez.", "Catedral de Escarcha", "el Dragón de Escarcha")),
    "phantom_steel": (("Kingless Hilt", "The blade is still up there, waiting.", "Sword of the Fallen King", "Saber"),
                      ("Empuñadura Sin Rey", "La hoja sigue allá arriba, esperando.", "Espada del Rey Caído", "Saber")),
    "shadow_eclipse": (("Umbral Eye", "It only blinks in the dark.", "Jaws of the Night", "the Eclipse Wolf"),
                       ("Ojo Umbrío", "Solo parpadea a oscuras.", "Fauces de la Noche", "el Lobo del Eclipse")),
    "stellar_void": ((None, None, None, "the Herald of the Rupture"), (None, None, None, "el Heraldo de la Ruptura")),
    "eternal_clock": (("Stopped Gear", "It marks the hour at which everything ends.", "The Last Hour", "the Sphinx of Time"),
                      ("Engranaje Detenido", "Marca la hora en que todo termina.", "Última Hora", "la Esfinge del Tiempo")),
    "sovereign_gravity": (("Moon Shard", "It weighs more every night.", "Fall of the Moon", "the Sovereign of the Abyss"),
                          ("Fragmento de Luna", "Cada noche pesa más.", "Caída de la Luna", "el Soberano del Abismo")),
}
COMMON = {
    "en_us": {
        "item.arcane_grimoires.forbidden_page": "Forbidden Page: %s",
        "item.arcane_grimoires.forbidden_page.lore": "It was guarded by %s.",
        "item.arcane_grimoires.forbidden_page.use": "Use it to learn how to craft: %s.",
        "item.arcane_grimoires.secret_relic.use": "Use it with %s active, at level %s, to learn its hidden ninth technique.",
        "message.arcane_grimoires.secret.read": "You already know how to craft it: %s.",
        "message.arcane_grimoires.secret.recipe": "The page reveals a forbidden recipe: %s. It holds the ninth technique of %s.",
        "message.arcane_grimoires.secret.sealed": "You do not know this recipe. First read: %s.",
        "message.arcane_grimoires.secret.bearer": "It only answers with %s active.",
        "message.arcane_grimoires.secret.level": "It does not answer yet. You need level %s.",
        "message.arcane_grimoires.secret.known": "You already know %s.",
        "message.arcane_grimoires.secret.learned": "Ninth technique learned: %s. Cast it with %s.",
        "message.arcane_grimoires.secret.forgotten": "Ninth technique forgotten: %s.",
        "gui.arcane_grimoires.secret.craft": "Ninth technique: ???  ·  Craft: %s",
        "jei.arcane_grimoires.forbidden_page": "The boss of its grimoire always drops one for each player nearby. Reading it unlocks the recipe of the item that teaches the hidden ninth technique.",
        "jei.arcane_grimoires.secret_relic": "It can only be crafted after reading the forbidden page of its grimoire. It teaches the hidden ninth technique to a level 100 bearer.",
    },
    "es_es": {
        "item.arcane_grimoires.forbidden_page": "Página prohibida: %s",
        "item.arcane_grimoires.forbidden_page.lore": "La guardaba %s.",
        "item.arcane_grimoires.forbidden_page.use": "Úsala para aprender a craftear: %s.",
        "item.arcane_grimoires.secret_relic.use": "Úsalo con %s activo, en nivel %s, para aprender su novena técnica oculta.",
        "message.arcane_grimoires.secret.read": "Ya sabes craftearlo: %s.",
        "message.arcane_grimoires.secret.recipe": "La página revela una receta prohibida: %s. Guarda la novena técnica de %s.",
        "message.arcane_grimoires.secret.sealed": "No conoces esta receta. Primero lee: %s.",
        "message.arcane_grimoires.secret.bearer": "Solo responde con %s activo.",
        "message.arcane_grimoires.secret.level": "Todavía no responde. Necesitas nivel %s.",
        "message.arcane_grimoires.secret.known": "Ya conoces %s.",
        "message.arcane_grimoires.secret.learned": "Novena técnica aprendida: %s. Lánzala con %s.",
        "message.arcane_grimoires.secret.forgotten": "Novena técnica olvidada: %s.",
        "gui.arcane_grimoires.secret.craft": "Novena técnica: ???  ·  Craftea: %s",
        "jei.arcane_grimoires.forbidden_page": "El jefe de su grimorio siempre suelta una para cada jugador cercano. Al leerla se desbloquea la receta del ítem que enseña la novena técnica oculta.",
        "jei.arcane_grimoires.secret_relic": "Solo se puede craftear después de leer la página prohibida de su grimorio. Enseña la novena técnica oculta a un portador de nivel 100.",
    },
}
ARGENTINE = {
    "item.arcane_grimoires.forbidden_page.use": "Usala para aprender a craftear: %s.",
    "item.arcane_grimoires.secret_relic.use": "Usalo con %s activo, en nivel %s, para aprender su novena técnica oculta.",
    "message.arcane_grimoires.secret.read": "Ya sabés craftearlo: %s.",
    "message.arcane_grimoires.secret.sealed": "No conocés esta receta. Primero leé: %s.",
    "message.arcane_grimoires.secret.level": "Todavía no responde. Necesitás nivel %s.",
    "message.arcane_grimoires.secret.known": "Ya conocés %s.",
    "message.arcane_grimoires.secret.learned": "Novena técnica aprendida: %s. Lanzala con %s.",
    "gui.arcane_grimoires.secret.craft": "Novena técnica: ???  ·  Crafteá: %s",
}
# Older texts that change: the sealed page now speaks of forms, and the heart has to be crafted.
CHANGED = {
    "en_us": {"item.arcane_grimoires.sealed_page.use": "Use it at level %s to open the forbidden form of a technique of your active grimoire.",
              "jei.arcane_grimoires.rift_heart": "It can only be crafted after reading the forbidden page of Stellar Void, which the Herald of the Rupture always drops. It teaches the secret technique of Stellar Void to whoever bears that grimoire."},
    "es_es": {"item.arcane_grimoires.sealed_page.use": "Úsala con nivel %s para abrir la forma prohibida de una técnica del grimorio activo.",
              "message.arcane_grimoires.page.opened": "Forma prohibida: %s. Para dominarla, derrota %s enemigos con %s. Un jefe vale por cinco.",
              "jei.arcane_grimoires.rift_heart": "Solo se puede craftear después de leer la página prohibida del Vacío Estelar, que siempre suelta el Heraldo de la Ruptura. Enseña la técnica secreta de Vacío Estelar a quien porte ese grimorio."},
    "es_ar": {"item.arcane_grimoires.sealed_page.use": "Usala con nivel %s para abrir la forma prohibida de una técnica del grimorio activo.",
              "message.arcane_grimoires.page.opened": "Forma prohibida: %s. Para dominarla, derrotá %s enemigos con %s. Un jefe vale por cinco.",
              "jei.arcane_grimoires.rift_heart": "Solo se puede craftear después de leer la página prohibida del Vacío Estelar, que siempre suelta el Heraldo de la Ruptura. Enseña la técnica secreta de Vacío Estelar a quien porte ese grimorio."},
}


def rgba(code):
    return (0, 0, 0, 0) if code is None else tuple(bytes.fromhex(code)) + (255,)


def draw(rows, shades, more=()):
    colors = {**EXTRA, **dict(more), **{str(i + 1): shade for i, shade in enumerate(shades.split())}}
    assert len(rows) == 16 and all(len(row) == 16 for row in rows), [(i, len(row)) for i, row in enumerate(rows) if len(row) != 16]
    image = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, letter in enumerate(row):
            image.putpixel((x, y), rgba(colors[letter]))
    return image


def page(book, shades):
    rows = [list(row) for row in PAGE]
    for y, line in enumerate(SIGILS[book]):
        for x, letter in enumerate(line):
            rows[5 + y][4 + x] = letter if letter != "." else "t"
    return draw(["".join(row).replace(".", "t") for row in rows], shades, PAPER.items())


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def item(name, image):
    image.save(ASSETS / f"textures/item/{name}.png", optimize=True)
    write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"arcane_grimoires:item/{name}"}})


def recipe(relic, corner, core):
    write(DATA / f"recipe/{relic}.json", {
        "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["CSC", "MXA", "CSC"],
        "key": {"C": {"item": f"minecraft:{corner}"}, "S": {"item": "arcane_grimoires:high_magic_stone"}, "X": {"item": f"minecraft:{core}"},
                "M": {"item": "arcane_grimoires:mana_essence"}, "A": {"item": "arcane_grimoires:affinity_essence"}},
        "result": {"id": f"arcane_grimoires:{relic}", "count": 1}})


def texts(language):
    path = ASSETS / f"lang/{language}.json"
    lines = path.read_text(encoding="utf-8").rstrip().removesuffix("}").rstrip().split("\n")
    spanish = language != "en_us"
    common = dict(COMMON["es_es" if spanish else "en_us"])
    if language == "es_ar":
        common.update(ARGENTINE)
    new = {}
    known = json.loads(path.read_text(encoding="utf-8"))
    title = common.pop("item.arcane_grimoires.forbidden_page")
    for book, (relic, *_) in BOOKS.items():
        name, lore, technique, boss = TEXTS[book][1 if spanish else 0]
        new[f"item.arcane_grimoires.forbidden_page_{book}"] = title % known[f"book.arcane_grimoires.{book}"]
        new[f"secret.arcane_grimoires.{book}.boss"] = boss
        if name:
            new[f"item.arcane_grimoires.{relic}"] = name
            new[f"item.arcane_grimoires.{relic}.lore"] = lore
            new[f"secret.arcane_grimoires.{book}"] = technique
    new.update(common)
    new.update(CHANGED[language])
    # One text for each line: what exists is replaced in its place, and the rest goes at the end.
    for key, value in new.items():
        line = f"  {json.dumps(key)}: {json.dumps(value, ensure_ascii=False)}"
        at = next((i for i, old in enumerate(lines) if old.startswith(f"  {json.dumps(key)}:")), None)
        if at is None:
            lines[-1] = lines[-1].rstrip(",") + ","
            lines.append(line)
        else:
            lines[at] = line + ("," if lines[at].endswith(",") else "")
    text = "\n".join(lines) + "\n}\n"
    json.loads(text)
    path.write_text(text, encoding="utf-8", newline="\n")


images = []
for book, (relic, shades, corner, core) in BOOKS.items():
    images.append(page(book, shades))
    item(f"forbidden_page_{book}", images[-1])
    recipe(relic, corner, core)
    if relic in RELICS:
        images.append(draw(RELICS[relic], shades))
        item(relic, images[-1])
    else:
        images.append(Image.open(ASSETS / f"textures/item/{relic}.png").convert("RGBA"))
for language in ("en_us", "es_es", "es_ar"):
    texts(language)

if len(sys.argv) > 1:
    zoom = 6
    sheet = Image.new("RGBA", (12 * 17 * zoom, 2 * 17 * zoom), (139, 139, 139, 255))
    for i, image in enumerate(images):
        big = image.resize((16 * zoom, 16 * zoom), Image.NEAREST)
        sheet.alpha_composite(big, (i // 2 * 17 * zoom, i % 2 * 17 * zoom))
    sheet.save(sys.argv[1])
