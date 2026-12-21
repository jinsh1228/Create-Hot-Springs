"""Rebuild the bath outlet (吐水口): the block model, blockstate, item model, recipe (needs Create), drop and mining tag.

The texture is vanilla polished andesite (grey granite-like speckle), so no PNG is made here.
"""
import json
from pathlib import Path

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
assets = root / 'assets/create_hot_springs'
data = root / 'data/create_hot_springs'
MOD = 'create_hot_springs'
model = f'{MOD}:block/bath_outlet'


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def box(a, b, name):
    return {'name': name, 'from': a, 'to': b, 'faces': {f: {'texture': '#stone'} for f in ('north', 'east', 'south', 'west', 'up', 'down')}}


# Running north (the water leaves through the north face): a roof slab over the back half and a back wall; two cheeks that step down toward
# the front like the sloped sides of a stone yuguchi; a floor with a raised step that the water pours over. Keep in step with NozzleBlock.Kind.OUTLET.
ELEMENTS = [
    box([0, 0, 12], [16, 11, 16], 'back'),
    box([0, 11, 5], [16, 16, 16], 'roof'),
    box([0, 0, 6], [3, 11, 12], 'cheek_left_high'),
    box([0, 0, 2], [3, 7, 6], 'cheek_left_mid'),
    box([0, 0, 0], [3, 3, 2], 'cheek_left_low'),
    box([13, 0, 6], [16, 11, 12], 'cheek_right_high'),
    box([13, 0, 2], [16, 7, 6], 'cheek_right_mid'),
    box([13, 0, 0], [16, 3, 2], 'cheek_right_low'),
    box([3, 0, 0], [13, 2, 12], 'floor'),
    box([3, 2, 6], [13, 3, 12], 'step'),
]

def turned(a, b, name, texture='#stone'):
    """A box laid along the cut corner's face, turned 45 degrees about the middle of that face, which is at x 13, z 3 for the north-east cut."""
    e = box(a, b, name)
    for face in e['faces'].values():
        face['texture'] = texture
        # Explicit texture coordinates: the automatic ones would run past the texture where a piece reaches beyond x 16.
        face['uv'] = [3, 3, 11, 11]
    e['rotation'] = {'angle': -45, 'axis': 'y', 'origin': [13, 8, 3]}
    return e


# The corner outlet (湯口B), cut at its north-east corner: the water leaves to the north-east, so its two back faces are the south and west ones.
# The body is two boxes, with a slab along the 45-degree cut face made of a post each side, a sill, a lintel and the shoulders of an arch round the
# mouth (5 px wide, 7 px tall), with a dark recess behind it. Keep in step with NozzleBlock.Kind.CORNER.
face_z = 3
depth = 4.24
CORNER_ELEMENTS = [
    box([0, 0, 0], [10, 16, 16], 'body_west'),
    box([10, 0, 6], [16, 16, 16], 'body_east'),
    turned([8.76, 0, face_z], [10.5, 16, face_z + depth], 'post_left'),
    turned([15.5, 0, face_z], [17.24, 16, face_z + depth], 'post_right'),
    turned([10.5, 0, face_z], [15.5, 3, face_z + depth], 'sill'),
    turned([10.5, 10, face_z], [15.5, 16, face_z + depth], 'lintel'),
    turned([10.5, 9, face_z], [11.5, 10, face_z + depth], 'shoulder_left'),
    turned([14.5, 9, face_z], [15.5, 10, face_z + depth], 'shoulder_right'),
    turned([10.5, 3, face_z + 2.4], [15.5, 9, face_z + depth], 'recess', '#dark'),
]

STONES = ['andesite', 'granite', 'diorite']
loot = data / 'loot_table/blocks'
tag = root / 'data/minecraft/tags/block/mineable/pickaxe.json'
tags = json.loads(tag.read_text(encoding='utf-8'))
for corner in (False, True):
    for stone in STONES:
        base = 'corner_bath_outlet' if corner else 'bath_outlet'
        name = base if stone == 'andesite' else f'{stone}_{base}'
        texture = f'minecraft:block/polished_{stone}'
        textures = {'stone': texture, 'particle': texture}
        if corner:
            textures['dark'] = 'minecraft:block/polished_blackstone'
        block = {'credit': 'Japanese Hot Springs', 'textures': textures, 'elements': CORNER_ELEMENTS if corner else ELEMENTS}
        write(assets / f'models/block/{name}.json', block)
        write(assets / f'blockstates/{name}.json', {'variants': {
            'facing=' + k: ({'model': f'{MOD}:block/{name}', 'y': y} if y else {'model': f'{MOD}:block/{name}'})
            for k, y in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()}})
        write(assets / f'models/item/{name}.json', {'parent': f'{MOD}:block/{name}', 'display': {'gui': {'rotation': [30, 225, 0], 'scale': [.8, .8, .8], 'translation': [0, -1, 0]}}})
        # Needs Create: its pipes are the only way to feed it.
        write(data / f'recipe/{name}.json', {
            'neoforge:conditions': [{'type': 'neoforge:mod_loaded', 'modid': 'create'}],
            'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['PC', 'PP'] if corner else ['PCP', 'PPP'],
            'key': {'P': {'item': f'minecraft:polished_{stone}'}, 'C': {'item': 'minecraft:copper_ingot'}},
            'result': {'id': f'{MOD}:{name}', 'count': 1}})
        (loot / f'{name}.json').write_text((loot / 'bath_drain.json').read_text(encoding='utf-8').replace('bath_drain', name), encoding='utf-8')
        if f'{MOD}:{name}' not in tags['values']:
            tags['values'].append(f'{MOD}:{name}')
write(tag, tags)
write(here / 'bath_outlet.model.json', {'credit': 'Japanese Hot Springs', 'elements': ELEMENTS})
