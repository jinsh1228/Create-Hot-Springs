"""Export the 16px bucket of hot spring water. Needs Pillow."""
import json
from pathlib import Path
from PIL import Image

here = Path(__file__).resolve().parent
assets = here.parents[1] / 'src/main/resources/assets/japanese_hot_springs'
# Steel (k darkest to o brightest), the milky blue water (B, b, q) and its steam (s, v).
palette = dict(k='2f3338', d='5a6067', m='8b9299', l='b9bfc4', o='e4e8ea', B='c4e2ec', b='96c4d6', q='6c96aa', s='f2f6f7', v='d5dfe3')

# Steam curls up from the brim, which tells it from a water bucket at a glance.
rows = """
.....s....s.....
....sv...sv.....
....vs...vs.....
.....vs...vs....
...kkkkkkkkkk...
..kBBbBBBbBBBk..
.koqbBBbbBBbqdk.
.kookkkkkkkkddk.
.kkloolllmmddkk.
..kkoollmmmdkk..
...kolllmmddk...
...kollmmmddk...
...kkolmmddkk...
....klmmmddk....
....kkmmddkk....
.....kkkkkk.....
""".strip().splitlines()
assert len(rows) == 16 and all(len(row) == 16 for row in rows)
image = Image.new('RGBA', (16, 16))
image.putdata([tuple(bytes.fromhex(palette[ch] + 'ff')) if ch != '.' else (0, 0, 0, 0) for row in rows for ch in row])
image.save(here / 'hot_spring_water_bucket.png')
image.save(assets / 'textures/item/hot_spring_water_bucket.png')
model = assets / 'models/item/hot_spring_water_bucket.json'
model.write_text(json.dumps({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'japanese_hot_springs:item/hot_spring_water_bucket'}}, indent=2) + '\n')
(here / 'hot_spring_water_bucket.model.json').write_text(model.read_text())
