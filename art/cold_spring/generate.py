"""Rebuild the cold mineral spring (冷鉱泉の湧き水): textures, block model, blockstate, item model and mining tag.

Needs Pillow. Run from the checkout: python3 art/cold_spring/generate.py
"""
import json
import random
from pathlib import Path

from PIL import Image

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
assets = root / 'assets/japanese_hot_springs'
MOD = 'japanese_hot_springs'
NAME = 'cold_spring'

ROCK = [(74, 80, 82), (88, 94, 95), (102, 108, 108), (117, 122, 121), (132, 137, 134)]
MOSS = [(58, 78, 38), (74, 98, 46), (92, 118, 56), (112, 138, 70)]


def field(rng, cells):
    """A smooth random field over 16 by 16 pixels that joins at its edges, from 0 to 1."""
    grid = [[rng.random() for _ in range(cells)] for _ in range(cells)]
    out = [[0.0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            u, v = x * cells / 16, y * cells / 16
            i, j = int(u), int(v)
            a, b = u - i, v - j
            a, b = a * a * (3 - 2 * a), b * b * (3 - 2 * b)
            top = grid[j][i] * (1 - a) + grid[j][(i + 1) % cells] * a
            low = grid[(j + 1) % cells][i] * (1 - a) + grid[(j + 1) % cells][(i + 1) % cells] * a
            out[y][x] = top * (1 - b) + low * b
    return out


def rock(seed, moss, wet=0.0):
    """Weathered stone, darker where it is wet, with moss in uneven patches that hang from above."""
    rng = random.Random(seed)
    broad, fine, green = field(rng, 3), field(rng, 7), field(rng, 4)
    image = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            tone = .55 * broad[y][x] + .45 * fine[y][x] - wet * .22 + rng.uniform(-.09, .09)
            colour = ROCK[max(0, min(4, int(tone * 5.4)))]
            if green[y][x] + rng.uniform(-.1, .1) > 1 - moss * (1.25 - .5 * y / 15):
                colour = MOSS[max(0, min(3, int((fine[y][x] + rng.uniform(-.2, .2)) * 4)))]
            image.putpixel((x, y), colour + (255,))
    return image


def dark():
    """The inside of the cleft."""
    rng = random.Random(5)
    image = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            image.putpixel((x, y), rng.choice([(24, 28, 31), (30, 35, 38), (30, 35, 38), (38, 44, 47)]) + (255,))
    return image


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


for name, image in {'cold_spring_rock': rock(17, .30), 'cold_spring_wet': rock(29, .24, .75), 'cold_spring_top': rock(43, .62),
                    'cold_spring_cleft': dark()}.items():
    image.save(here / f'{name}.png')
    image.save(assets / f'textures/block/{name}.png')


def box(a, b, name, side='#rock', turn=None, **only):
    e = {'name': name, 'from': a, 'to': b, 'faces': {}}
    for f in ('north', 'east', 'south', 'west', 'up', 'down'):
        w, h = {'n': (b[0] - a[0], b[1] - a[1]), 'e': (b[2] - a[2], b[1] - a[1]), 'u': (b[0] - a[0], b[2] - a[2])}[
            'n' if f in ('north', 'south') else 'e' if f in ('east', 'west') else 'u']
        # Each stone shows its own part of the texture, never past its edge.
        u, v = (a[0] * 1.0 + a[2]) % max(.01, 16.01 - w), (16 - b[1]) % max(.01, 16.01 - h)
        e['faces'][f] = {'uv': [round(n, 2) for n in (u, v, u + min(16, w), v + min(16, h))],
                         'texture': only.get(f, '#top' if f == 'up' else side)}
    if turn:
        e['rotation'] = {'angle': turn[1], 'axis': turn[0], 'origin': [(p + q) / 2 for p, q in zip(a, b)]}
    return e


# Running north: a block of the mountainside with a cleft in its face. The water wells up at the back of the cleft and runs out over its sill.
# A few loose stones and tufts of moss lean out of the face. Keep in step with NozzleBlock.Kind.SPRING.
ELEMENTS = [
    box([0, 0, 0], [5, 16, 16], 'left'),
    box([11, 0, 0], [16, 16, 16], 'right'),
    box([5, 0, 0], [11, 4, 16], 'sill', '#wet', up='#wet'),
    box([5, 4, 7], [11, 16, 16], 'back', '#rock', north='#cleft'),
    box([5, 10, 0], [11, 16, 7], 'lintel', down='#cleft'),
    box([4, 2.5, -1], [12, 4, 1], 'lip', '#wet', up='#wet'),
    box([1.5, 3, -1.6], [5.4, 8.5, 1.4], 'stone_left', '#rock', ('y', 22.5)),
    box([10.8, 1, -1.8], [14.8, 6.5, 1.2], 'stone_right', '#rock', ('y', -22.5)),
    box([3.5, 9.6, -1.4], [10.5, 12.8, 1], 'brow', '#rock', ('z', -22.5)),
    box([5.5, 0, -.8], [10, 2.6, 1], 'under', '#wet', ('x', 22.5)),
]
TEXTURES = {key: f'{MOD}:block/cold_spring_{key}' for key in ('rock', 'wet', 'top', 'cleft')} | {'particle': f'{MOD}:block/cold_spring_rock'}
model = {'credit': 'Japanese Hot Springs', 'parent': 'minecraft:block/block', 'textures': TEXTURES, 'elements': ELEMENTS}
write(assets / f'models/block/{NAME}.json', model)
write(here / f'{NAME}.model.json', model)
write(assets / f'blockstates/{NAME}.json', {'variants': {
    'facing=' + k: ({'model': f'{MOD}:block/{NAME}', 'y': y} if y else {'model': f'{MOD}:block/{NAME}'})
    for k, y in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()}})
write(assets / f'models/item/{NAME}.json', {'parent': f'{MOD}:block/{NAME}', 'display': {
    'gui': {'rotation': [30, 45, 0], 'scale': [.58, .58, .58]}}})
tag = root / 'data/minecraft/tags/block/mineable/pickaxe.json'
tags = json.loads(tag.read_text(encoding='utf-8'))
if f'{MOD}:{NAME}' not in tags['values']:
    tags['values'].append(f'{MOD}:{NAME}')
    write(tag, tags)
