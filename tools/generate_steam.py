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

# One block of falling, aerated water: fine vertical streaks plus ragged white froth patches. Everything is periodic in y (every column
# loops a whole number of times), so it tiles top to bottom; four frames scrolled four pixels apiece make a fast, steady fall.
tile = Image.new('RGBA', (16, 16))
rng = random.Random(951)
cycles = [1, 1, 2, 1, 1, 2, 1, 1, 1, 2, 1, 1, 2, 1, 1, 1]
phase = [rng.random() for _ in range(16)]
blobs = [(rng.uniform(0, 16), rng.uniform(0, 16), rng.uniform(.8, 1.5)) for _ in range(6)]
for x in range(16):
    for y in range(16):
        streak = .5 + .5 * math.sin(2 * math.pi * (cycles[x] * y / 16 + phase[x]))
        patch = 0
        for bx, by, r in blobs:
            dx = min(abs(x - bx), 16 - abs(x - bx))
            dy = min(abs(y - by), 16 - abs(y - by)) / 5
            patch = max(patch, math.exp(-(dx * dx + dy * dy) / (r * r)))
        froth = min(1, .06 * rng.random() + .6 * streak ** 1.5 + .4 * patch)
        # Neutral luminance only; the colour (and the milky whitening with the fall) comes from the renderer.
        value = int(196 + 59 * froth)
        tile.putpixel((x, y), (value, value, value, int(215 + 40 * froth)))
strip = Image.new('RGBA', (16, 64))
from PIL import ImageChops
for i in range(4):
    strip.paste(ImageChops.offset(tile, 0, 4 * i), (0, 16 * i))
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
