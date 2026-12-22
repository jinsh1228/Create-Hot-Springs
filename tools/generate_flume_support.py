#!/usr/bin/env python3
"""Generate the timber flume trestle and its art previews: two slim posts on copper-shod stones, tied by a through beam, under a bracketed cradle."""
from generate_flumes import (
    ART, ASSETS, MOD, PALETTE, TEXTURES, box, dump, preview, recipe, write_model,
)

DEVICE = 'flume_support'
TEXTURES.update(post='stripped_dark_oak_log', post_end='stripped_dark_oak_log_top', tie='stripped_spruce_log', tie_end='stripped_birch_log_top',
                copper='exposed_copper', stone='polished_andesite', stone_top='smooth_stone')
PALETTE.update(post=(65, 44, 23), post_end=(74, 52, 28), tie=(116, 90, 53), tie_end=(205, 186, 128), copper=(161, 125, 103), stone=(132, 134, 133),
               stone_top=(158, 158, 158))
LEFT = 2
RIGHT = 11


def trestle(footing, cap):
    """The frame across a flume that runs north to south."""
    elements = []
    bottom = 2 if footing else 0
    top = 12 if cap else 16
    for x in (LEFT, RIGHT):
        box(elements, (x, bottom, 6.5), (x + 3, top, 9.5), 'post', up='post_end', down='post_end')
        if footing:
            # A dressed stone below each post, and a copper shoe against the wet.
            box(elements, (x - 1.5, 0, 5), (x + 4.5, 1, 11), 'stone', up='stone_top')
            box(elements, (x - 1, 1, 5.5), (x + 4, 2, 10.5), 'stone', up='stone_top')
            box(elements, (x - .25, 2, 6.25), (x + 3.25, 4, 9.75), 'copper')
    # The tie runs through both posts and shows its pale ends.
    box(elements, (0, 7, 7), (16, 9, 9), 'tie', west='tie_end', east='tie_end')
    if cap:
        # Stepped braces, the crossbeam with undercut ends, and a boat-shaped bracket along the flume over each post.
        for x, w in ((LEFT + 3, 2), (RIGHT - 2, 2)):
            box(elements, (x, 10, 7), (x + w, 12, 9), 'tie')
        box(elements, (1, 12, 6), (15, 14, 10), 'post', west='post_end', east='post_end')
        box(elements, (0, 13, 6.25), (16, 14, 9.75), 'copper')
        for x in (LEFT, RIGHT):
            box(elements, (x, 14, 3), (x + 3, 15, 13), 'tie', north='tie_end', south='tie_end')
            box(elements, (x, 15, 0), (x + 3, 16, 16), 'tie', north='tie_end', south='tie_end')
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
        write_model(DEVICE, name, elements, 'post')
        preview(ART / DEVICE / f'{name}.png', elements)
        variants[f'axis=x,part={part}'] = {'model': f'{MOD}:block/{name}', 'y': 90}
        variants[f'axis=z,part={part}'] = {'model': f'{MOD}:block/{name}'}

    dump(ASSETS / 'blockstates' / f'{DEVICE}.json', {'variants': variants})
    dump(ASSETS / 'models/item' / f'{DEVICE}.json', {'parent': f'{MOD}:block/{DEVICE}'})
    recipe(DEVICE, ['PPP', 'S S', 'CCC'], {
        'P': {'tag': 'minecraft:planks'},
        'S': {'item': 'minecraft:stick'},
        'C': {'item': 'minecraft:cobblestone'},
    }, count=4)


if __name__ == '__main__':
    main()
