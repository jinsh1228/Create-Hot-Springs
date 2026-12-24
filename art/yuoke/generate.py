"""Textures and models of the bath pail (yuoke) and of the ladle laid down.

Run from the repository root. The wood and copper are those of art/bath_furnishings/generate.py.
"""
import random
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[1] / 'tools'))
from block_art import ASSETS, NS, TURN, Art, Tile, box, pal, write  # noqa: E402

art = Art(HERE)
ladle_art = Art(HERE.parent / 'sauna_ladle')
WOOD, PALE, HOOP, WATER = 'tub_staves', 'pale_wood', 'copper_hoop', 'tub_water'


def water():
    """Still water seen from above: a clear blue with a few short glints at uneven places."""
    rng = random.Random(11)
    c = pal(('3f86b8', '4f97c6', '5fa8d4', '78bce0', 'b8e2f2'))
    t = Tile(w=16)
    for y in range(16):
        for x in range(16):
            t[x, y] = c[2 if rng.random() < .8 else 1]
    for x, y, n in ((3, 4, 3), (10, 6, 2), (6, 10, 2), (11, 12, 3), (2, 13, 2)):
        for i in range(n):
            t[x + i, y] = c[4 if i == 0 else 3]
    return t


art.texture(WATER, water())


def ring(tex, cx, cz, half, out, y1, y2, thick):
    """An eight-sided ring: four straight walls of 2 * half and a short piece in each corner."""
    r = half + out
    boxes = [box(tex, cx - half, y1, cz - r, cx + half, y2, cz - r + thick), box(tex, cx - half, y1, cz + r - thick, cx + half, y2, cz + r),
             box(tex, cx - r, y1, cz - half, cx - r + thick, y2, cz + half), box(tex, cx + r - thick, y1, cz - half, cx + r, y2, cz + half)]
    for x in (-1, 1):
        for z in (-1, 1):
            px, pz = cx + x * half, cz + z * half
            boxes.append(box(tex, px - .7, y1, pz - .7, px + .7, y2, pz + .7))
    return boxes


def pail(full):
    """A round pail of staves with two copper hoops and one stave standing up as its handle, on the side of whoever set it down."""
    boxes = [box(WOOD, 4, 0, 4, 12, 1, 12)] + ring(WOOD, 8, 8, 3.4, 1.6, 0, 6, 1)
    boxes += ring(HOOP, 8, 8, 3.4, 1.75, 1.2, 1.9, .3) + ring(HOOP, 8, 8, 3.4, 1.75, 4.4, 5.1, .3)
    # The handle: a tall stave with a grip across its head.
    boxes += [box(PALE, 7, 6, 3, 9, 10, 4), box(PALE, 5.6, 9, 2.8, 10.4, 10.6, 4.2)]
    if full:
        boxes.append(box(WATER, 4, 4.4, 4, 12, 4.6, 12, skip=('down', 'north', 'south', 'west', 'east')))
    return boxes


def ladle(full):
    """The ladle laid down: a round cup of hinoki with a copper hoop, its long handle towards whoever set it down."""
    cz = 11.5
    boxes = [box(PALE, 6, 0, cz - 2, 10, .6, cz + 2)] + ring(PALE, 8, cz, 1.7, .8, 0, 3.4, .7)
    boxes += ring(HOOP, 8, cz, 1.7, .95, 1.6, 2.2, .25)
    boxes.append(box(PALE, 7.5, 2.2, 1, 8.5, 3.2, cz - 2.4))
    if full:
        boxes.append(box(WATER, 6.2, 2.4, cz - 1.8, 9.8, 2.6, cz + 1.8, skip=('down', 'north', 'south', 'west', 'east')))
    return boxes


art.model('yuoke', pail(False))
art.model('yuoke_filled', pail(True))
ladle_art.model('sauna_ladle', ladle(False))
ladle_art.model('sauna_ladle_filled', ladle(True))


def turned(model, facing):
    return {'model': f'{NS}:block/{model}', **({'y': TURN[facing]} if TURN[facing] else {})}


write(ASSETS / 'blockstates/yuoke.json', {'variants': {
    f'facing={facing},water={held}': turned('yuoke' if held == 'none' else 'yuoke_filled', facing)
    for facing in TURN for held in ('none', 'cold', 'hot')}})
write(ASSETS / 'blockstates/sauna_ladle.json', {'variants': {
    f'facing={facing},water={pours}': turned('sauna_ladle_filled' if pours else 'sauna_ladle', facing)
    for facing in TURN for pours in range(5)}})
view = {'gui': {'rotation': [30, 225, 0], 'translation': [0, 1.5, 0], 'scale': [.95, .95, .95]},
        'ground': {'translation': [0, 3, 0], 'scale': [.4, .4, .4]},
        'fixed': {'translation': [0, 1.5, 0], 'scale': [.7, .7, .7]},
        'thirdperson_righthand': {'rotation': [60, 45, 0], 'translation': [0, 2.5, 1], 'scale': [.5, .5, .5]},
        'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 3, 0], 'scale': [.55, .55, .55]}}
write(ASSETS / 'models/item/yuoke.json', {'parent': f'{NS}:block/yuoke', 'display': view,
      'overrides': [{'predicate': {f'{NS}:filled': 1}, 'model': f'{NS}:item/yuoke_filled'}]})
write(ASSETS / 'models/item/yuoke_filled.json', {'parent': f'{NS}:block/yuoke_filled', 'display': view})
