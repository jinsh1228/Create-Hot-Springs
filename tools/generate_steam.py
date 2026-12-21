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

# One block of falling water: vertical streaks that repeat seamlessly top to bottom (each column loops a whole number of times), then four
# frames scrolled down four pixels apiece, so the animation is a fast, steady fall and not a slow wobble.
tile = Image.new('RGBA', (16, 16))
rng = random.Random(951)
cycles = [1, 2, 4, 2, 1, 4, 2, 1, 2, 4, 1, 2, 4, 2, 1, 2]
phase = [rng.random() for _ in range(16)]
for x in range(16):
    for y in range(16):
        streak = .5 + .5 * math.sin(2 * math.pi * (cycles[x] * y / 16 + phase[x]))
        shine = .5 + .5 * math.sin(x * 2.36)
        froth = min(1, .16 * rng.random() + .5 * streak ** 3 + .3 * shine ** 3 + .14 * (x % 5 == 2))
        # Neutral luminance only. Colour comes from the actual mineral analysis, including dilution.
        value = int(165 + 90 * froth)
        tile.putpixel((x, y), (value, value, value, int(218 + 37 * froth)))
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
