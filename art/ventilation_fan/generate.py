"""Rebuild the six-direction fan and its animated 16 px grille."""
import json
import math
from pathlib import Path
from PIL import Image

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
assets = root / 'assets/japanese_hot_springs'
data = root / 'data/japanese_hot_springs'
model = 'japanese_hot_springs:block/ventilation_fan'


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + '\n')


image = Image.new('RGB', (16, 128))
for frame in range(8):
    for x in range(16):
        for y in range(16):
            u, v = x - 7.5, y - 7.5
            radius = math.hypot(u, v)
            phase = (math.atan2(v, u) * 2 / math.pi - frame / 8 + radius / 16) % 1
            color = '#293137'
            if radius > 7:
                color = ['#78483a', '#d88960', '#eda975'][(x + y) % 3]
                if min(x, y, 15 - x, 15 - y) == 0:
                    color = '#603b32'
                elif x in (1, 14) and y in (1, 14):
                    color = '#434547'
            elif radius > 6:
                color = '#515b5e'
            elif radius < 1.65:
                color = '#f2af70'
            elif phase < .47:
                color = '#d0dfd8' if phase < .25 else '#86b3aa'
            if radius < 6 and y in (4, 11):
                color = '#697878'
            image.putpixel((x, y + 16 * frame), tuple(bytes.fromhex(color[1:])))
texture = assets / 'textures/block/ventilation_fan.png'
image.save(texture)
image.save(here / texture.name)
write(texture.with_suffix('.png.mcmeta'), {'animation': {'frametime': 2}})
rotations = dict(north=(0, 0), south=(0, 180), east=(0, 90), west=(0, 270), up=(270, 0), down=(90, 0))
write(assets / 'blockstates/ventilation_fan.json', {'variants': {
    'facing=' + key: dict(model=model, x=x, y=y) for key, (x, y) in rotations.items()}})
block = dict(parent='minecraft:block/orientable', textures=dict(front=model,
             side='minecraft:block/cut_copper', top='minecraft:block/cut_copper'))
write(assets / 'models/block/ventilation_fan.json', block)
write(here / 'ventilation_fan.json', block)
write(assets / 'models/item/ventilation_fan.json', dict(parent=model, display=dict(gui=dict(rotation=[30, 225, 0], scale=[.625, .625, .625]))))
for path, keys, rows in [('recipe', ['iron_ingot', 'copper_ingot', 'redstone'], [' I ', 'ICI', ' R '])]:
    write(data / path / 'ventilation_fan.json', dict(type='minecraft:crafting_shaped', pattern=rows,
          key={k: dict(item='minecraft:' + v) for k, v in zip('ICR', keys)},
          result=dict(id='japanese_hot_springs:ventilation_fan', count=1)))
loot = data / 'loot_table/blocks'
write(loot / 'ventilation_fan.json', json.loads((loot / 'bath_drain.json').read_text().replace('bath_drain', 'ventilation_fan')))
