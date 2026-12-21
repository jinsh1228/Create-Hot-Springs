#!/usr/bin/env python3
"""Generate the wooden flume trestle states and dedicated art previews."""
from generate_flumes import (
    ART, ASSETS, MOD, PALETTE, TEXTURES, box, dump, preview, recipe, write_model,
)

DEVICE = 'flume_support'
TEXTURES['stone'] = 'stone_bricks'
TEXTURES['stone_top'] = 'smooth_stone'
PALETTE['stone'] = (112, 112, 108)
PALETTE['stone_top'] = (154, 153, 146)


def trestle(footing, cap):
    elements = []
    bottom = 3 if footing else 0
    top = 13 if cap else 16
    for x in (2, 11):
        for z in (2, 11):
            box(elements, (x, bottom, z), (x + 3, top, z + 3),
                'wood', up='end', down='end')
    for edge in (2, 11):
        box(elements, (5, 4, edge), (11, 6, edge + 3), 'planks')
        box(elements, (edge, 4, 5), (edge + 3, 6, 11), 'planks')
        for step in range(3):
            offset = 5 + 2 * step
            height = 6 + 2 * step
            box(elements, (offset, height, edge),
                (offset + 2, height + 3, edge + 3), 'planks')
            box(elements, (edge, height, offset),
                (edge + 3, height + 3, offset + 2), 'planks')
    if footing:
        box(elements, (1, 0, 1), (15, 2, 15), 'stone', up='stone_top')
        box(elements, (2, 2, 2), (14, 3, 14), 'stone_top')
    if cap:
        box(elements, (2, 13, 2), (14, 14, 14), 'wood', up='end')
        box(elements, (0, 14, 0), (16, 16, 16), 'planks')
    return elements


def main():
    variants = {}
    for part, footing, cap in (
        ('single', True, True),
        ('base', True, False),
        ('middle', False, False),
        ('top', False, True),
    ):
        name = DEVICE if part == 'single' else f'{DEVICE}_{part}'
        elements = trestle(footing, cap)
        write_model(DEVICE, name, elements, 'wood')
        preview(ART / DEVICE / f'{name}.png', elements)
        variants[f'part={part}'] = {'model': f'{MOD}:block/{name}'}

    dump(ASSETS / 'blockstates' / f'{DEVICE}.json', {'variants': variants})
    dump(ASSETS / 'models/item' / f'{DEVICE}.json', {'parent': f'{MOD}:block/{DEVICE}'})
    recipe(DEVICE, ['PPP', 'S S', 'CCC'], {
        'P': {'tag': 'minecraft:planks'},
        'S': {'item': 'minecraft:stick'},
        'C': {'item': 'minecraft:cobblestone'},
    }, count=4)


if __name__ == '__main__':
    main()
