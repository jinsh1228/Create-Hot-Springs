"""Textures, models, block states, recipes, drops and names of the noren (the curtains of a bathhouse door).

Run from the repository root after art/bath_furnishings/generate.py, whose bamboo pole these hang from.

Every block of a row is one cloth, 15/16 of a block wide, so that a small gap is left between two cloths. Its texture is CLOTH pixels wide, an even
number, so that a mark can stand exactly in its middle. The mark stands in the middle of
the row: on the middle cloth ("whole"), or, when the middle falls on a gap, half on each of the two cloths beside it ("left" and "right" as
seen from the front). NorenBlock finds the middle; here every part of the mark gets a texture of its own.
"""
import random
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[1] / 'tools'))
from block_art import ASSETS, DATA, NS, TURN, Art, Tile, box, build, drops, moved, pal, rgb, shapeless, tag, translate, write  # noqa: E402

art = Art(HERE)
CLOTH = 14
WIDE = 15
WHITE = 'f3ead2'
BLUE = ('10202f', '17324a', '1f4560', '2c5c78', '46799a', '7ba3b8')

# ---- Marks: an even number of pixels wide with a middle stroke of two, so that a gap cuts them exactly in half ------------------------------------
MEN = ('.##########.',
       '.##..##..##.',
       '.##########.',
       '.##..##..##.',
       '.##########.',
       '.....##.....',
       '############',
       '....##....##',
       '..###.....##',
       '###.....###.')
WOMEN = ('.....##.....',
         '....##......',
         '############',
         '...##...##..',
         '...##...##..',
         '..###..##...',
         '....####....',
         '.....####...',
         '..###..###..',
         '###......##.')
ONSEN = ('.....#......',
        '..#..#..#...',
        '...#..#..#..',
        '...#..#..#..',
        '#.#..#..#..#',
        '#.#..#..#..#',
        '#..#..#..#.#',
        '##........##',
        '.###....###.',
        '...######...')
LONG_MEN = ('.##########.',
            '.##..##..##.',
            '.##..##..##.',
            '.##########.',
            '.##..##..##.',
            '.##..##..##.',
            '.##########.',
            '.....##.....',
            '############',
            '.....##...##',
            '....##....##',
            '...##.....##',
            '.###.....##.',
            '##.....###..')
LONG_WOMEN = ('.....##.....',
              '.....##.....',
              '....##......',
              '############',
              '...##...##..',
              '...##...##..',
              '..##....##..',
              '..##...##...',
              '...##.##....',
              '....####....',
              '.....####...',
              '..###..###..',
              '###......##.')
LONG_ONSEN = ('.....#......',
             '.....##.....',
             '..#...#..#..',
             '..##..#..##.',
             '...#.##...#.',
             '#.##.#...##.',
             '#.#..##..#.#',
             '#.....#....#',
             '##........##',
             '###......###',
             '.##########.',
             '...######...')
# The character yu, hot water, as a bathhouse hangs it: its downstroke is the middle stroke that the gap cuts.
YU = ('.....##.....',
      '##...##.....',
      '##.#####....',
      '####.##.##..',
      '###..##..##.',
      '##...##...##',
      '##...##...##',
      '##...##..##.',
      '##.#######..',
      '....##......',
      '..###.......')
LONG_YU = ('.....##.....',
           '.....##.....',
           '##...##.....',
           '##...##.....',
           '##.#####....',
           '####.##.##..',
           '###..##..##.',
           '##...##...##',
           '##...##...##',
           '##...##...##',
           '##...##..##.',
           '##.#######..',
           '.....##.....',
           '....##......',
           '..###.......')
MARKS = {'men': (MEN, LONG_MEN), 'women': (WOMEN, LONG_WOMEN), 'onsen': (ONSEN, LONG_ONSEN), 'yu': (YU, LONG_YU)}


# ---- Cloth ---------------------------------------------------------------------------------------------------------------------------------
def cloth(palette, height, seed):
    """Hand-dyed hemp: deep at the pole, washed out at the hem, with loops over the pole."""
    rng = random.Random(seed)
    c = pal(palette)
    t = Tile(w=16, h=height)
    hem = height - 1 if height == 16 else height - 2
    for x in range(CLOTH):
        thread = rng.choice((0, 0, 0, 1, -1))
        for y in range(hem + 1):
            depth = 1.3 + y / hem * 2 + thread * .5 + (.6 if (x + y) % 2 and rng.random() < .3 else 0)
            t[x, y] = c[max(0, min(4, int(depth)))]
        t[x, hem - 1] = c[5]
        t[x, hem] = c[1]
        if x % 4 > 1:
            t[x, 0] = t[x, 1] = (0, 0, 0, 0)
    return t


def marked(plain, mark, part):
    """The cloth with the whole mark, or with one half of it running up to the gap."""
    t = plain.copy()
    wide = len(mark[0])
    # A short mark begins right below the pole, which hides the first three pixels.
    top = 3 if plain.h == 16 else (31 - len(mark)) // 2
    left = {'whole': (CLOTH - wide) // 2, 'left': CLOTH - wide // 2, 'right': -(wide // 2)}[part]
    for y, row in enumerate(mark):
        assert len(row) == wide, row
        for x, bit in enumerate(row):
            if bit == '#' and 0 <= left + x < CLOTH:
                t[left + x, top + y] = rgb(WHITE)
    return t


def save(name, tile):
    """A long cloth is cut at the edge between its two blocks."""
    if tile.h == 16:
        art.texture(name, tile)
    else:
        art.texture(name + '_upper', tile.crop(0, 0))
        art.texture(name + '_lower', tile.crop(0, 16))


COLORS = {'blue': (BLUE, 2), 'red': ('vermilion', 3)}
# block -> (color, mark, Japanese, English, dye)
NOREN = {'men_noren': ('blue', 'men', '青{}のれん（男）', "Blue {}Noren (Men's Bath)", 'blue_dye'),
         'noren': ('blue', 'onsen', '青{}のれん（温泉マーク）', 'Blue {}Noren (Hot Spring)', 'stick'),
         'women_noren': ('red', 'women', '赤{}のれん（女）', "Red {}Noren (Women's Bath)", 'red_dye'),
         'red_noren': ('red', 'onsen', '赤{}のれん（温泉マーク）', 'Red {}Noren (Hot Spring)', 'stick'),
         'yu_noren': ('blue', 'yu', '青{}のれん（ゆ）', 'Blue {}Noren (Yu)', 'paper'),
         'red_yu_noren': ('red', 'yu', '赤{}のれん（ゆ）', 'Red {}Noren (Yu)', 'paper')}
for long in (False, True):
    for color, (palette, seed) in COLORS.items():
        plain = cloth(palette, 32 if long else 16, seed)
        save(('long_' if long else '') + color + '_noren_plain', plain)
        for name, row in NOREN.items():
            if row[0] == color:
                for part in ('whole', 'left', 'right'):
                    save(f"{'long_' if long else ''}{name}_{part}", marked(plain, MARKS[row[1]][long], part))


# ---- Models --------------------------------------------------------------------------------------------------------------------------------
WOOD = 'black_lacquer'
POLE = [box('bamboo_culms', 0, 13.5, 13.7, 16, 15.2, 15.3, along='x'), box(WOOD, 1.5, 13.3, 13.5, 2.3, 15.4, 16), box(WOOD, 13.7, 13.3, 13.5, 14.5, 15.4, 16)]
SWING = {'none': 0, 'front': 22.5, 'back': -22.5}


def hanging(part, swing, front='front', back='back'):
    """The cloth of one block. It swings about the pole, which for the lower half of a long one lies in the block above."""
    low = 1 if part == 'lower' else 0
    rows = 16 - low
    skip = {'short': ('up',), 'upper': ('up', 'down'), 'lower': ('up',)}[part]
    turn = ('x', SWING[swing], (8, 30.4 if part == 'lower' else 14.4, 14.5)) if SWING[swing] else None
    edge = (0, rows - 1, CLOTH, rows)
    return [box(front, .5, low, 14.2, .5 + WIDE, 16, 14.8, skip=skip, faces={'south': back}, turn=turn,
                uv={'north': (0, 0, CLOTH, rows), 'south': (0, 0, CLOTH, rows), 'west': (CLOTH - 1, 0, CLOTH, rows), 'east': (0, 0, 1, rows), 'down': edge})]


def template(part, swing):
    obj = build(hanging(part, swing) + (POLE if part != 'lower' else []), 'cutout')
    obj['textures']['particle'] = '#front'
    del obj['textures']['front'], obj['textures']['back']
    return obj


for part in ('short', 'upper', 'lower'):
    for swing in SWING:
        name = f'template_noren_{part}_{swing}'
        for folder in (HERE / 'models', ASSETS / 'models/block'):
            write(folder / (name + '.json'), template(part, swing))


def cloth_texture(name, color, long, part, half):
    base = ('long_' if long else '') + (f'{color}_noren_plain' if part == 'none' else f'{name}_{part}')
    return f'{NS}:block/{base}' + (f'_{half}' if long else '')


def view(scale, y):
    """As a block is shown, but smaller: a long noren is two blocks high."""
    return {'gui': {'rotation': [30, 225, 0], 'translation': [0, y, 0], 'scale': [scale] * 3}, 'ground': {'translation': [0, 3, 0], 'scale': [.2] * 3},
            'fixed': {'scale': [.4] * 3}, 'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [.3] * 3},
            'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [.3] * 3}, 'firstperson_lefthand': {'rotation': [0, 225, 0], 'scale': [.3] * 3}}


BEHIND = {'none': 'none', 'whole': 'whole', 'left': 'right', 'right': 'left'}
items = {}
for long in (False, True):
    for base, (color, mark, jp, en, dye) in NOREN.items():
        name = ('long_' if long else '') + base
        items[name] = (jp.format('の長' if long else ''), en.format('Long ' if long else ''))
        variants = {}
        for half in (('upper', 'lower') if long else ('short',)):
            for part in BEHIND:
                for swing in SWING:
                    model = f"{name}{'_' + half if long else ''}_{part}" + ('' if swing == 'none' else '_' + swing)
                    write(ASSETS / 'models/block' / (model + '.json'), {'parent': f'{NS}:block/template_noren_{half}_{swing}', 'textures': {
                        'front': cloth_texture(base, color, long, part, half), 'back': cloth_texture(base, color, long, BEHIND[part], half)}})
                    for side, y in TURN.items():
                        state = f'facing={side},' + (f'half={half},' if long else '') + f'part={part},swing={swing}'
                        variants[state] = {'model': f'{NS}:block/{model}', 'y': y}
        write(ASSETS / 'blockstates' / (name + '.json'), {'variants': variants})
        if long:
            boxes = []
            for half, dy in (('upper', 8), ('lower', -8)):
                texture = f'{name}_whole_{half}'
                boxes += moved(hanging(half, 'none', texture, texture) + (POLE if half == 'upper' else []), dy=dy, dz=-6.5)
            art.model(name, boxes, 'cutout', view(.42, 0), item=True)
        else:
            texture = f'{name}_whole'
            art.model(name, moved(POLE + hanging('short', 'none', texture, texture), dz=-6.5), 'cutout', item=True)
        drops(name, **({'half': 'lower'} if long else {}))
        shapeless(name, 2, *[f'{color}_wool'] * (2 if long else 1), 'white_dye', dye)

tag('block/mineable/axe', items)
translate(items)
write(HERE / 'catalog.json', {name: list(pair) for name, pair in items.items()})
