"""Generate CHS bath diffuser block resources."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1] / 'src/main/resources'
assets = root / 'assets/japanese_hot_springs'
data = root / 'data/japanese_hot_springs'
model = 'japanese_hot_springs:block/vibra'
item = 'japanese_hot_springs:vibra'


def write(file, value):
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(value, indent=2) + '\n')


write(assets / 'blockstates/vibra.json', {'variants': {
    'enabled=true': {'model': model}, 'enabled=false': {'model': model + '_off'}}})
for suffix in ('', '_off'):
    write(assets / f'models/block/vibra{suffix}.json', {
        'parent': 'minecraft:block/cube_bottom_top', 'textures': {
            'side': model + '_side', 'top': model + suffix, 'bottom': model + '_side'}})
write(assets / 'models/item/vibra.json', {'parent': model})
write(data / 'recipe/vibra.json', {'type': 'minecraft:crafting_shaped', 'category': 'redstone',
    'pattern': ['III', 'CBC', ' R '],
    'key': {k: {'item': 'minecraft:' + v} for k, v in
            dict(I='iron_nugget', C='copper_ingot', B='soul_sand', R='redstone').items()},
    'result': {'id': item, 'count': 1}})
write(data / 'loot_table/blocks/vibra.json', json.loads(
    (data / 'loot_table/blocks/bath_drain.json').read_text().replace('bath_drain', 'vibra')))
tag = root / 'data/minecraft/tags/block/mineable/pickaxe.json'
mining = json.loads(tag.read_text())
if item not in mining['values']:
    mining['values'].append(item)
    write(tag, mining)
write(assets / 'particles/vibra_bubble.json', {'textures': ['minecraft:bubble']})
