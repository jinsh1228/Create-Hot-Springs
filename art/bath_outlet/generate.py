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


# Running north (the water leaves through the north face): a block whose back half is solid and whose front half is cut through by a water
# channel 8 px wide, under a roof slab, between two cheeks. Keep in step with NozzleBlock.Kind.OUTLET.
ELEMENTS = [
    box([0, 0, 8], [16, 16, 16], 'back'),
    box([0, 0, 0], [4, 12, 8], 'cheek_left'),
    box([12, 0, 0], [16, 12, 8], 'cheek_right'),
    box([4, 0, 0], [12, 2, 8], 'floor'),
    box([0, 12, 0], [16, 16, 8], 'roof'),
]
STONES = ['andesite', 'granite', 'diorite']
loot = data / 'loot_table/blocks'
tag = root / 'data/minecraft/tags/block/mineable/pickaxe.json'
tags = json.loads(tag.read_text(encoding='utf-8'))
for stone in STONES:
    name = 'bath_outlet' if stone == 'andesite' else f'{stone}_bath_outlet'
    texture = f'minecraft:block/polished_{stone}'
    block = {'credit': 'Japanese Hot Springs', 'textures': {'stone': texture, 'particle': texture}, 'elements': ELEMENTS}
    write(assets / f'models/block/{name}.json', block)
    write(assets / f'blockstates/{name}.json', {'variants': {
        'facing=' + k: ({'model': f'{MOD}:block/{name}', 'y': y} if y else {'model': f'{MOD}:block/{name}'})
        for k, y in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()}})
    write(assets / f'models/item/{name}.json', {'parent': f'{MOD}:block/{name}', 'display': {'gui': {'rotation': [30, 225, 0], 'scale': [.8, .8, .8], 'translation': [0, -1, 0]}}})
    # Needs Create: its pipes are the only way to feed it.
    write(data / f'recipe/{name}.json', {
        'neoforge:conditions': [{'type': 'neoforge:mod_loaded', 'modid': 'create'}],
        'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['PCP', 'PPP'],
        'key': {'P': {'item': f'minecraft:polished_{stone}'}, 'C': {'item': 'minecraft:copper_ingot'}},
        'result': {'id': f'{MOD}:{name}', 'count': 1}})
    (loot / f'{name}.json').write_text((loot / 'bath_drain.json').read_text(encoding='utf-8').replace('bath_drain', name), encoding='utf-8')
    if f'{MOD}:{name}' not in tags['values']:
        tags['values'].append(f'{MOD}:{name}')
write(tag, tags)
write(here / 'bath_outlet.model.json', {'credit': 'Japanese Hot Springs', 'elements': ELEMENTS})
