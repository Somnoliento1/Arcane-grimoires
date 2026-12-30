"""Chooses limbs, head and hips for each model."""
import os
import re

import estructuras as e
import rig as rigs
from rig import Limb, Rig

GEOS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/arcane_grimoires/geo')
# Models that only look right after their own idle animation.
IDLE = {'spider', 'cave_spider', 'blaze', 'snow_golem', 'parrot', 'enderman', 'guardian', 'elder_guardian', 'strider', 'phantom', 'allay', 'axolotl',
        'squid', 'glow_squid', 'vex', 'rabbit', 'breeze'}


def skeleton(name, source, dance, data):
    if name in e.GEO_RIGS:
        spec = dict(e.GEO_RIGS[name])
        parts, space = rigs.geo(os.path.join(GEOS, spec.pop('file', name) + '.geo.json'))
        unit = spec.pop('unit', None)
        limbs = spec.pop('limbs')(parts)
        rig = Rig(name, parts, space, limbs, **spec)
        return tag(rig), unit
    parts, space = rigs.vanilla(data[f'minecraft:{source}' if ':' not in source else source], name in IDLE)
    head = next((h for h in ('head', 'bone/body/head', 'head_parts', 'neck', 'root/bone/body/head', 'body/head') if h in parts), None)
    follow = {p: 'cabeza' for p in ('hat', 'ear', 'nose', 'beak', 'red_thing', 'right_ear', 'left_ear') if p in parts} if head else {}
    limbs, neck, hips, unit = [], (), None, None
    kind = dance.__name__
    more = {}
    if kind in ('bipedo', 'zancudo', 'brazos_cruzados'):
        limbs = e.biped(parts)
    elif kind == 'coloso':
        limbs = e.biped(parts, 'bone/', 'bone/body/{}_arm') if name == 'warden' else e.biped(parts)
    elif kind in ('cuadrupedo', 'agazapado'):
        limbs = e.quadruped(parts, 'root/bone/' if name == 'sniffer' else '')
    elif kind == 'creeper':
        limbs, unit = e.quadruped(parts, back=1), .45
    elif kind == 'arana':
        limbs = e.spider(parts)
    elif kind in ('ave', 'zancas'):
        limbs, unit = e.biped(parts), .35 if kind == 'ave' else None
    else:
        spec = e.FORMAS[kind](parts)
        unit = spec.pop('unit', .5)
        limbs, hips, head = spec.pop('limbs', []), spec.pop('hips', None), spec.pop('head', head)
        follow = {**follow, **spec.pop('follow', {})}
        more = spec
    if not head:
        follow = {p: 'cuerpo' if c == 'cabeza' else c for p, c in follow.items()}
    return tag(Rig(name, parts, space, limbs, head=head, hips=hips, follow=follow, **more)), unit


def tag(rig):
    """Bones that do not count as trunk when the belly has to touch the ground."""
    free = {'cabeza'}
    for limb in rig.limbs:
        free |= {limb.upper, limb.lower, *limb.chain, *limb.also}
    def above(path):
        while path in rig.bones:
            if path in free or rig.bones[path] in free:
                return True
            path = rig.bones[path][2:]
        return False
    rig.free = free | {'m.' + p for p in rig.parts if above(p) or re.search('tail|ear$|cola|fald|skirt|bristle', p)}
    return rig
