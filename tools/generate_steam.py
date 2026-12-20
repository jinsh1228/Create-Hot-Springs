"""Small feathered vapour sprites for the vanilla translucent particle atlas."""
from pathlib import Path
import json
import math
import random
from PIL import Image

root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_hot_springs'
(root / 'textures/particle').mkdir(parents=True, exist_ok=True)
(root / 'particles').mkdir(exist_ok=True)
textures = []
for i in range(4):
    name = f'steam_{i}'
    textures.append('create_hot_springs:' + name)
    rng = random.Random(914 + i)
    lobes = [(rng.uniform(-3, 3), rng.uniform(-3, 3), rng.uniform(2, 4)) for _ in range(7)]
    img = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            a, b = x - 7.5, y - 7.5
            fog = sum(math.exp(-((a-u)**2 + (b-v)**2) / (r*r)) for u, v, r in lobes)
            edge = max(0, 1 - (a*a + b*b) / 52)
            alpha = min(245, round((fog * 69 + 38) * edge * rng.uniform(.84, 1.12)))
            img.putpixel((x, y), (250, 253, 255, alpha))
    img.save(root / f'textures/particle/{name}.png')
(root / 'particles/steam.json').write_text(json.dumps({'textures': textures}, indent=2) + '\n')

# A 16x16 tile of aerated ribbons. A descending loop keeps motion continuous between UV tiles.
tile = Image.new('RGBA', (16, 16))
rng = random.Random(951)
for x in range(16):
    for y in range(16):
        warp = .62 * math.sin(y * math.pi / 8 + x * .45)
        shine = .5 + .5 * math.sin((x + warp) * 2.36)
        froth = min(1, .26 * rng.random() + .55 * shine ** 3 + .24 * (x % 5 == 2))
        # Neutral luminance only. Colour comes from the actual mineral analysis, including dilution.
        value = int(157 + 98*froth)
        tile.putpixel((x, y), (value, value, value, int(210 + 45*froth)))
strip = Image.new('RGBA', (16, 256))
from PIL import ImageChops
for i in range(16):
    strip.paste(ImageChops.offset(tile, 0, -i), (0, 16 * i))
path = root / 'textures/block/thermal_cascade.png'
strip.save(path)
path.with_suffix('.png.mcmeta').write_text('{"animation":{"frametime":1,"interpolate":true}}\n')

(root / 'particles/plume.json').write_text((root / 'particles/steam.json').read_text())
drop = Image.new('RGBA', (16, 16))
for x in range(16):
    for y in range(16):
        r = ((x - 7.5) / 5.7) ** 2 + ((y - 7.5) / 7.8) ** 2
        if r < 1:
            drop.putpixel((x, y), (255, 255, 255, 250) if x + y < 13 else (193, 232, 255, 185))
drop.save(root / 'textures/particle/spray.png')
(root / 'particles/spray.json').write_text(json.dumps({'textures': ['create_hot_springs:spray']}) + '\n')
