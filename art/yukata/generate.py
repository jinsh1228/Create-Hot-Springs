"""Textures, item models, recipes and names of the yukata: the cloth as it lies on the body (64x64, laid out for YukataModel) and the item.

Run from the repository root: python3 art/yukata/generate.py (needs Pillow).
"""
import random
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parents[1] / 'tools')]
from block_art import ASSETS, DATA, NS, Tile, translate, write  # noqa: E402

# cloth, its shade, the pattern's colours, neckband, obi (body and line), carpet and dye of the recipe, names
YUKATA = {
    'striped_yukata': dict(cloth='efece2', shade='d3d0ca', marks=('3d659f', '6f92bf'), neck='2f5189', obi=('27406f', '4d6da0'),
                           carpet='white', dye='blue', names=('縞の浴衣', 'Striped Yukata')),
    'indigo_yukata': dict(cloth='2f4f83', shade='243e6b', marks=('e4e9ef', '8fa9cb'), neck='223a66', obi=('d9d2bd', 'b3a98f'),
                          carpet='blue', dye='white', names=('藍の浴衣', 'Indigo Yukata')),
    'sakura_yukata': dict(cloth='f1cdd3', shade='dcaeb8', marks=('fdf6f4', 'd3637c'), neck='e3a3b1', obi=('a92f45', 'cf5b6b'),
                          carpet='pink', dye='red', names=('桜の浴衣', 'Sakura Yukata')),
    'matsuba_yukata': dict(cloth='55785a', shade='436148', marks=('b9cda0', '7f9f78'), neck='395440', obi=('c39a45', '94712d'),
                           carpet='green', dye='yellow', names=('松葉の浴衣', 'Pine Needle Yukata')),
}


def cloth(name, look, w, h, seed):
    """The bare cloth with its pattern, w pixels around the body or a limb."""
    t = Tile(look['cloth'], w, h)
    one, two = look['marks']
    rng = random.Random(f'{name} {seed}')
    if name == 'striped_yukata':
        # A broad and a thin stripe by turns.
        for x in range(w):
            if x % 4 == 1:
                t.rect(x, 0, x, h - 1, one if x % 8 == 1 else two)
        return t
    # Loose motifs: places as far from each other as chance finds them, so that no rows show.
    motif = {'indigo_yukata': ('.a.', 'aba', '.a.'), 'sakura_yukata': ('.a.', 'aba', '.a.'), 'matsuba_yukata': ('a.a', 'b.b', '.b.')}[name]
    placed = []
    for _ in range(400):
        x, y = rng.randrange(w), rng.randrange(-1, h - 1)
        if all(min(abs(x - i), w - abs(x - i)) + abs(y - j) >= 5 for i, j in placed):
            placed.append((x, y))
    for number, (x, y) in enumerate(placed):
        rows = motif if number % 3 else {'indigo_yukata': ('a',), 'sakura_yukata': ('ab',), 'matsuba_yukata': ('ab', 'b.')}[name]
        for dy, row in enumerate(rows):
            for dx, char in enumerate(row):
                if char != '.' and 0 <= y + dy < h:
                    t[(x + dx) % w, y + dy] = one if char == 'a' else two
    return t


def worn(name, look):
    sheet = Tile(None, 64, 64)

    def wrap(u, v, w, h, d, seed, hem=True):
        """Lays cloth around the four sides of a box and plain cloth on its ends."""
        side = cloth(name, look, 2 * (w + d), h, seed)
        for x in range(side.w):
            if hem:
                side[x, h - 1] = look['shade']
            # The sides and the back turn away from the light a little.
            if x < d or d + w <= x < 2 * d + w:
                for y in range(h):
                    side.tint(x, y, .94)
        sheet.paste(side, u, v + d)
        sheet.rect(u + d, v, u + d + w - 1, v + d - 1, look['cloth'])
        # The lower end is an opening, dark inside.
        sheet.rect(u + d + w, v, u + d + 2 * w - 1, v + d - 1, look['neck'])

    # Body. The front starts at (4, 4); its left is the wearer's right.
    wrap(0, 0, 8, 12, 4, 'body', hem=False)
    neck, shade = look['neck'], look['shade']
    # The wearer's right side goes under, so its neckband ends where the left one crosses it.
    for x, y in ((2, 0), (2, 1), (2, 2), (3, 2), (3, 3)):
        sheet[4 + x, 4 + y] = neck
    # The wearer's left side lies on top: from the shoulder down to the obi, like the long stroke of a y.
    for y, (left, right) in enumerate(((5, 5), (5, 5), (4, 5), (4, 4), (3, 4), (3, 3), (2, 3), (2, 2))):
        sheet.rect(4 + left, 4 + y, 4 + right, 4 + y, neck)
        # No pattern right beside the band, or it would look frayed.
        sheet[4 + right + 1, 4 + y] = look['cloth']
        if y > 3:
            sheet[4 + left - 1, 4 + y] = shade
    for x, y in ((3, 0), (4, 0), (3, 1), (4, 1)):
        sheet.px[4 + x, 4 + y] = (0, 0, 0, 0)
    # The neckband goes round the nape, and the neck comes out of the top.
    sheet.rect(4 + 2, 1, 4 + 5, 3, neck)
    sheet.rect(16 + 2, 4, 16 + 5, 4, neck)

    # The obi, tied at the back.
    body, line = look['obi']
    sheet.rect(24, 4, 47, 6, body).rect(24, 5, 47, 5, line).rect(28, 0, 43, 3, body)
    sheet.rect(48, 2, 61, 4, body).rect(50, 0, 59, 1, body)
    sheet.rect(57, 2, 61, 2, line)
    sheet[59, 3] = sheet[59, 4] = shade_of(body)

    wrap(0, 16, 4, 9, 4, 'sleeve')
    wrap(16, 16, 4, 5, 2, 'pouch')
    wrap(0, 32, 4, 9, 4, 'leg')
    wrap(16, 32, 8, 9, 2, 'front')
    wrap(36, 32, 8, 9, 2, 'back')
    # The edge of the upper side runs on down the front of the skirt.
    sheet.rect(18 + 2, 34, 18 + 2, 42, neck).rect(18 + 1, 34, 18 + 1, 42, shade)
    return sheet


def shade_of(color):
    return tuple(round(int(color[i:i + 2], 16) * .75) for i in (0, 2, 4)) + (255,)


# The robe laid out as on a hanger. n neckband, i the inside of the back, x cloth, s shade, o obi, l its line.
ITEM = ('.....nnnnnn.....',
        '..xxxxniinxxxx..',
        '.xxxxxniinxxxxx.',
        '.xxxxxxnnxxxxxx.',
        '.xxxxxxnnxxxxxx.',
        '.xxxsxsnxxxsxxx.',
        '.xxxsxsnxxxsxxx.',
        '.xxxsoooooosxxx.',
        '.ssssllllllssss.',
        '....soooooos....',
        '....xsnxxxxx....',
        '....xsnxxxxx....',
        '....xsnxxxxx....',
        '....xsnxxxxx....',
        '....xsnxxxxx....',
        '....ssssssss....')


def item(name, look):
    t = Tile()
    print_ = cloth(name, look, 16, 16, 'item')
    colors = {'n': look['neck'], 'i': look['shade'], 's': look['shade'], 'o': look['obi'][0], 'l': look['obi'][1]}
    for y, row in enumerate(ITEM):
        for x, char in enumerate(row):
            if char == 'x':
                t[x, y] = print_[x, y]
            elif char != '.':
                t[x, y] = colors[char]
    return t


for name, look in YUKATA.items():
    for tile, own, game in ((worn(name, look), name + '_worn', 'entity/clothing/' + name), (item(name, look), name, 'item/' + name)):
        for path in (HERE / (own + '.png'), ASSETS / 'textures' / (game + '.png')):
            path.parent.mkdir(parents=True, exist_ok=True)
            tile.im.save(path)
    write(ASSETS / 'models/item' / (name + '.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}:item/{name}'}})
    write(DATA / 'recipe' / (name + '.json'), {
        'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': ['C C', 'CDC', 'CCC'],
        'key': {'C': {'item': f'minecraft:{look["carpet"]}_carpet'}, 'D': {'item': f'minecraft:{look["dye"]}_dye'}},
        'result': {'id': f'{NS}:{name}', 'count': 1}})
translate({name: look['names'] for name, look in YUKATA.items()}, kind='item')
