"""The table of mobs: which model each one has and which body it falls with."""
from estructuras import *

# clip name (the model's name in the game) -> (entity whose model was read, choreography, options)
HUMANOS = {n: (n, bipedo, {}) for n in ('player', 'zombie', 'husk', 'drowned', 'zombie_villager', 'skeleton', 'stray', 'bogged', 'wither_skeleton',
                                        'piglin', 'piglin_brute', 'zombified_piglin', 'giant')}
VANILLA = {
    **HUMANOS,
    **{n: (n, brazos_cruzados, {}) for n in ('villager', 'wandering_trader', 'witch', 'evoker', 'vindicator', 'pillager', 'illusioner')},
    'iron_golem': ('iron_golem', coloso, {}), 'warden': ('warden', coloso, {}),
    'enderman': ('enderman', zancudo, {}),
    **{n: (n, cuadrupedo, {}) for n in ('cow', 'mooshroom', 'pig', 'sheep', 'goat', 'polar_bear', 'panda', 'hoglin', 'zoglin', 'sniffer')},
    'ravager': ('ravager', cuadrupedo, dict(nod=-12)),
    **{n: (n, agazapado, {}) for n in ('cat', 'ocelot', 'wolf', 'fox')},
    # The head and the long neck are one piece.
    **{n: (n, cuadrupedo, dict(nod=52, splay=.10, haunch=3)) for n in ('horse', 'donkey', 'mule', 'skeleton_horse', 'zombie_horse')},
    **{n: (n, cuadrupedo, dict(nod=70, splay=.10, haunch=3)) for n in ('llama', 'trader_llama')},
    'camel': ('camel', cuadrupedo, dict(nod=34, splay=.10, haunch=3)),
    'creeper': ('creeper', creeper, {}),
    'spider': ('spider', arana, {}), 'cave_spider': ('cave_spider', arana, {}),
    'chicken': ('chicken', ave, {}), 'parrot': ('parrot', ave, {}),
    'strider': ('strider', zancas, {}),
    'bat': ('bat', murcielago, {}), 'phantom': ('phantom', fantasma, {}), 'bee': ('bee', abeja, {}),
    'allay': ('allay', duende, {}), 'vex': ('vex', duende, {}),
    'blaze': ('blaze', blaze, {}), 'breeze': ('breeze', brisa, {}),
    **{n: (n, tentaculos, {}) for n in ('ghast', 'squid', 'glow_squid')},
    'slime': ('slime', gelatina, {}), 'magma_cube': ('magma_cube', gelatina, {}),
    'cod': ('cod', pez, {}), 'salmon': ('salmon', pez, {}), 'tropical_fish_small': ('tropical_fish', pez, {}), 'pufferfish_small': ('pufferfish', pez, {}),
    'dolphin': ('dolphin', pez, {}), 'tadpole': ('tadpole', pez, {}),
    'guardian': ('guardian', guardian, {}), 'elder_guardian': ('elder_guardian', guardian, {}),
    'silverfish': ('silverfish', rastrero, {}), 'endermite': ('endermite', rastrero, {}),
    **{n: (n, aplastado, {}) for n in ('turtle', 'armadillo', 'axolotl', 'frog', 'rabbit')},
    'shulker': ('shulker', shulker, {}), 'snow_golem': ('snow_golem', golem_nieve, {}),
}
PROPIOS = {
    'goblin': ('', bipedo, {}), 'gnome_engineer': ('', bipedo, {}), 'skeleton_gladiator': ('', bipedo, {}), 'saber': ('', resiste, {}), 'saber_desarmada': ('', resiste, dict(armed=False)),
    'goblin_shaman': ('', bipedo, {}), 'gladiator_champion': ('', bipedo, {}), 'guardian_elemental': ('', resiste, dict(armed='vara')),
    'terracotta_colossus': ('', coloso, {}), 'grimoire_mimic': ('', mimico, {}),
    'mago_corrupto': ('', tunica, {}), 'horned_yeti': ('', coloso, {}), 'wyvern': ('', wyvern, {}),
}

TODOS = {**VANILLA, **PROPIOS}

# Other models of the game that are the same body. They take only the movement, not the place of the parts.
ALIAS = {'player_slim': 'player', 'tropical_fish_large': 'tropical_fish_small', 'horse_armor': 'horse', 'wolf_armor': 'wolf'}
