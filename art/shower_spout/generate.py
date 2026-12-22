"""Rebuild the shower spout (打たせ湯の注ぎ口) of every wood: the block model (a straight pipe open at the front), the blockstates, item models, recipes, drops, mining tag and names.

The textures are the vanilla ones the flume of the same wood uses (planks, stripped log, stripped log end), so no PNG is made here.
"""
import json
import sys
from pathlib import Path

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
assets = root / 'assets/japanese_hot_springs'
data = root / 'data/japanese_hot_springs'
sys.path.insert(0, str(here.parents[1] / 'tools'))
from generate_flumes import WOODS, block_name  # noqa: E402

MOD = 'japanese_hot_springs'


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def box(a, b, name, texture):
    return {'name': name, 'from': a, 'to': b, 'faces': {face: {'texture': texture} for face in ('north', 'east', 'south', 'west', 'up', 'down')}}


# Running north: an open-topped channel of the flume's height (floor 2 px, walls 7 px above it, inner width 6 px) that ends square at the front.
# Its back meets a flume's end (whose inner width is 10 px), so from above the water runs on from the flume into the narrower channel.
ELEMENTS = [
    box([3, 0, 0], [13, 2, 16], 'floor', '#planks'),
    box([3, 2, 0], [5, 9, 16], 'wall_left', '#wood'),
    box([11, 2, 0], [13, 9, 16], 'wall_right', '#wood'),
]
write(assets / 'models/block/shower_spout_base.json', {'credit': 'Japanese Hot Springs', 'elements': ELEMENTS})
write(here / 'shower_spout.model.json', {'credit': 'Japanese Hot Springs', 'elements': ELEMENTS})

rotations = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
loot_source = (data / 'loot_table/blocks/bath_drain.json').read_text(encoding='utf-8')
names_en, names_ja = {}, {}
for wood, (planks, stripped, end, bark, colors) in WOODS.items():
    name = block_name(wood, 'shower_spout')
    model = f'{MOD}:block/{name}'
    write(assets / f'models/block/{name}.json', {
        'parent': f'{MOD}:block/shower_spout_base',
        'textures': {'particle': f'minecraft:block/{stripped}', 'wood': f'minecraft:block/{stripped}', 'planks': f'minecraft:block/{planks}'}})
    write(assets / f'blockstates/{name}.json', {'variants': {
        'facing=' + key: ({'model': model, 'y': y} if y else {'model': model}) for key, y in rotations.items()}})
    write(assets / f'models/item/{name}.json', {'parent': model, 'display': {'gui': {'rotation': [30, 225, 0], 'scale': [1.1, 1.1, 1.1], 'translation': [0, -1, 0]}}})
    write(data / f'recipe/{name}.json', {'type': 'minecraft:crafting_shaped', 'pattern': ['PPP', 'S  '],
          'key': {'P': {'item': f'minecraft:{planks}'}, 'S': {'item': f'minecraft:{wood}_slab'}}, 'result': {'id': f'{MOD}:{name}', 'count': 2}})
    (data / f'loot_table/blocks/{name}.json').write_text(loot_source.replace('bath_drain', name), encoding='utf-8')

# The mining tag lists every wood.
tag = root / 'data/minecraft/tags/block/mineable/axe.json'
tag_data = json.loads(tag.read_text(encoding='utf-8'))
values = [v for v in tag_data['values'] if 'shower_spout' not in v]
values += [f'{MOD}:{block_name(w, "shower_spout")}' for w in WOODS]
tag_data['values'] = values
write(tag, tag_data)
