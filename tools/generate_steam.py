"""Small feathered vapour sprites for the vanilla translucent particle atlas."""
from pathlib import Path
import json
import math
import random
from PIL import Image

root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/japanese_hot_springs'
(root / 'textures/particle').mkdir(parents=True, exist_ok=True)
(root / 'particles').mkdir(exist_ok=True)
textures = []
for i in range(4):
    name = f'steam_{i}'
    textures.append('japanese_hot_springs:' + name)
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

# Three blocks of falling, aerated water: streaks of every length and torn patches of white froth, each with a tail above it. It is periodic from
# top to bottom and sinks three pixels a frame. Nothing in it repeats within less than twelve, or its fall would look like a standstill or a rise.
TALL = 48
rng = random.Random(951)
streaks = [[(rng.choice((1, 2, 3, 4)), rng.random(), rng.uniform(.4, 1)) for _ in range(3)] for _ in range(16)]
patches = [(rng.uniform(0, 16), rng.uniform(0, TALL), rng.uniform(.8, 1.7), rng.uniform(6, 17), rng.uniform(.5, 1)) for _ in range(17)]
tile = Image.new('RGBA', (16, TALL))
for x in range(16):
    weights = sum(weight for _, _, weight in streaks[x])
    for y in range(TALL):
        streak = .5 + .5 * sum(weight * math.sin(2 * math.pi * (turns * y / TALL + phase)) for turns, phase, weight in streaks[x]) / weights
        patch = 0
        for px, py, wide, tail, strength in patches:
            across = min(abs(x - px), 16 - abs(x - px)) / wide
            above = (py - y) % TALL
            below = (y - py) % TALL
            along = above / tail if above < below else below / 1.6
            patch = max(patch, strength * math.exp(-across * across - along * along))
        froth = min(1, .06 * rng.random() + .45 * streak ** 1.5 + .6 * patch)
        # Neutral luminance only; the colour (and the milky whitening with the fall) comes from the renderer.
        value = int(196 + 59 * froth)
        tile.putpixel((x, y), (value, value, value, int(215 + 40 * froth)))
strip = Image.new('RGBA', (16, TALL * 16))
from PIL import ImageChops
for i in range(16):
    strip.paste(ImageChops.offset(tile, 0, 3 * i), (0, TALL * i))
path = root / 'textures/block/thermal_cascade.png'
strip.save(path)
path.with_suffix('.png.mcmeta').write_text('{"animation":{"frametime":1,"width":16,"height":48}}\n')

# Four metres of glints and broken wakes in a ten-pixel trough. Leave a margin for the moving window in FlumeCurrent.
rng = random.Random(1933)
tile = Image.new('RGBA', (16, 64))
for x in range(3, 13):
    for y in range(64):
        ripple = math.sin(2 * math.pi * (3 * y / 64 + x * .21)) + math.cos(2 * math.pi * (5 * y / 64 - x * .17))
        tile.putpixel((x, y), (153, 219, 235, round(34 + 11 * ripple)))
for x, y, length in [(3, 6, 8), (7, 4, 4), (10, 11, 7), (5, 16, 6), (12, 21, 9), (8, 24, 9), (4, 30, 8),
                     (10, 35, 5), (6, 39, 6), (12, 46, 7), (3, 48, 5), (8, 51, 8), (5, 57, 6), (11, 63, 9)]:
    side = 1 if x < 8 else -1
    for i in range(length):
        tail = i / length
        alpha = round((1 - tail) * rng.uniform(110, 164) + 20)
        tile.putpixel((x, (y - i) % 64), (236, 251, 255, alpha))
        if i < length // 2:
            tile.putpixel((x + side, (y - i - 1) % 64), (201, 239, 250, alpha // 2))
    if rng.random() < .7:
        tile.putpixel((x + side, (y + 2) % 64), (247, 255, 255, rng.randint(105, 185)))
strip = Image.new('RGBA', (16, 96))
for offset in (-56, 8, 72):
    strip.paste(tile, (0, offset))
strip.save(root / 'textures/block/flume_current.png')

# The churned surface under a fall of a hot river: a web of white foam, closed in some places and torn open in others. The bubbles drift on
# closed paths, so the sixteen frames loop. One tile covers two blocks each way and repeats in both directions.
rng = random.Random(977)
bubbles = [(rng.uniform(0, 32), rng.uniform(0, 32), rng.random(), rng.random(), rng.uniform(.75, 1.5)) for _ in range(46)]
patches = [(rng.uniform(0, 32), rng.uniform(0, 32), rng.uniform(2.5, 5)) for _ in range(9)]
grain = [[rng.random() for _ in range(32)] for _ in range(32)]


def around(a, b):
    return min(abs(a - b), 32 - abs(a - b))


strip = Image.new('RGBA', (32, 512))
for frame in range(16):
    turn = 2 * math.pi * frame / 16
    now = [((x + 1.4 * math.cos(turn + 6.28 * a)) % 32, (y + 1.4 * math.sin(turn + 6.28 * b)) % 32, r) for x, y, a, b, r in bubbles]
    for x in range(32):
        for y in range(32):
            gaps = sorted(math.hypot(around(x, a), around(y, b)) / r for a, b, r in now)
            web = math.exp(-((gaps[1] - gaps[0]) / .75) ** 2)
            closed = max(math.exp(-(around(x, a) ** 2 + around(y, b) ** 2) / (r * r)) for a, b, r in patches)
            white = min(1, .3 + .55 * web + .55 * closed + .22 * (grain[x][y] - .5))
            value = round(222 + 33 * white)
            strip.putpixel((x, y + 32 * frame), (value, value, value, round(255 * white)))
path = root / 'textures/block/stream_foam.png'
strip.save(path)
path.with_suffix('.png.mcmeta').write_text('{"animation":{"frametime":3,"interpolate":true}}\n')

(root / 'particles/plume.json').write_text((root / 'particles/steam.json').read_text())
drop = Image.new('RGBA', (16, 16))
for x in range(16):
    for y in range(16):
        r = ((x - 7.5) / 5.7) ** 2 + ((y - 7.5) / 7.8) ** 2
        if r < 1:
            drop.putpixel((x, y), (255, 255, 255, 250) if x + y < 13 else (193, 232, 255, 185))
drop.save(root / 'textures/particle/spray.png')
(root / 'particles/spray.json').write_text(json.dumps({'textures': ['japanese_hot_springs:spray']}) + '\n')
