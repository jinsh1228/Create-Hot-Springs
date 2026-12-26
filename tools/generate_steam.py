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


# Each end has two possible wave patterns. Neighbours use the same one at their shared edge.
def ripples(x, y, tick, end):
    phase = math.tau * tick / 32
    edge = abs(x - 7.5) / 4.5
    along = math.tau * (y - tick) / 32 + end * 2.4
    bend = .9 * math.sin(x * .94 + phase + end) + .75 * edge
    return (math.sin(4 * along + bend + .4 * x) + .7 * math.cos(7 * along - x * 1.25 - phase)
            + .6 * math.sin(3 * along + x * 1.7 + phase) + .45 * math.cos(5 * along + 2 * phase + x * 2) * edge)


strip = Image.new('RGBA', (64, 1024))
for tick in range(32):
    for variant in range(4):
        for offset, length in [(0, 16), (16, 14)]:
            for y in range(length):
                t = (y + .5) / length
                mix = t * t * (3 - 2 * t)
                for x in range(3, 13):
                    a = ripples(x, y, tick, variant >> 1)
                    b = ripples(x, y - length, tick, variant & 1)
                    wave = ((1 - mix) * a + mix * b) * (1 + mix * (1 - mix))
                    value = max(42, min(255, 158 + 25 * round(2.6 * wave)))
                    alpha = min(80, 27 + round(23 * abs(wave)))
                    strip.putpixel((12 * variant + x - 2, tick * 32 + offset + y), (value, value, value, alpha))

# Small bubbles at gates, outside bends and the foot of a slope.
rng = random.Random(1933)
for i in range(13):
    x, y, age = rng.randrange(2, 14), rng.randrange(1, 9), rng.randrange(16)
    for tick in range(16):
        t = (age + tick) % 16
        alpha = round(60 * math.sin(math.pi * t / 16))
        strip.putpixel((48 + x, 16 * tick + y + t // 3), (221, 238, 243, alpha))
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
