"""Rebuild the shower spout (打たせ湯の注ぎ口) of every wood: the block model (a straight pipe open at the front), the blockstates, item models, recipes, drops, mining tag and names.

The textures are the vanilla ones the flume of the same wood uses (planks, stripped log, stripped log end), so no PNG is made here.
"""
import json
import sys
from pathlib import Path

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
assets = root / 'assets/create_hot_springs'
data = root / 'data/create_hot_springs'
sys.path.insert(0, str(here.parents[1] / 'tools'))
from generate_flumes import WOODS, block_name  # noqa: E402

MOD = 'create_hot_springs'


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def box(a, b, name, texture):
    return {'name': name, 'from': a, 'to': b, 'faces': {face: {'texture': texture} for face in ('north', 'east', 'south', 'west', 'up', 'down')}}


# Running north: the back plate (south side, meets a flume's end or a Create pipe), then a tube of 1 px walls whose front (north) is open,
# and a wider lip around the mouth. The inside is 4 x 4 px, so the stream leaves straight out of the front.
ELEMENTS = [
    box([3, 3, 14], [13, 13, 16], 'plate', '#planks'),
    box([5, 10, 2], [11, 11, 14], 'pipe_top', '#wood'),
    box([5, 5, 2], [11, 6, 14], 'pipe_bottom', '#wood'),
    box([5, 6, 2], [6, 10, 14], 'pipe_left', '#wood'),
    box([10, 6, 2], [11, 10, 14], 'pipe_right', '#wood'),
    box([4, 10, 0], [12, 12, 2], 'lip_top', '#planks'),
    box([4, 4, 0], [12, 6, 2], 'lip_bottom', '#planks'),
    box([4, 6, 0], [6, 10, 2], 'lip_left', '#planks'),
    box([10, 6, 0], [12, 10, 2], 'lip_right', '#planks'),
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
