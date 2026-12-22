"""Textures, models, recipes, drops, tags and names of the bath furnishings.

Run from the repository root after art/japanese_materials/generate.py, whose wood, lacquer, paper and metal these share.
"""
import math
import random
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[1] / 'tools'))
from block_art import ASSETS, DATA, NS, TURN, Art, Tile, box, disc, drops, grain, ingredient, mottled, moved, pal, rgb, tag, translate, write  # noqa: E402

art = Art(HERE)
WOOD, BOARDS, PALE, BLACK, BRASS, PAPER = 'aged_wood', 'aged_boards', 'pale_wood', 'black_lacquer', 'brass', 'washi'


# ---- Cloth ---------------------------------------------------------------------------------------------------------------------------
YU = ('......##...', '##....##...', '##..######.', '##.##.##.##', '####..##.##', '###...##.##', '##..######.', '##...##....', '....##.....')
MEN = ('111111111', '100010001', '111111111', '100010001', '111111111', '000100000', '111111111', '000100001', '001000001', '110000110')
WOMEN = ('000010000', '000100000', '000100000', '111111111', '001000100', '010001000', '011001000', '000110000', '001001100', '110000011')


def curtain(palette, glyph, left, top, seed):
    """Hand-dyed hemp: deep at the pole, washed out at the hem, with loops over the pole and a slit between the two halves."""
    rng = random.Random(seed)
    c = pal(palette)
    t = Tile(w=16)
    for x in range(16):
        thread = rng.choice((0, 0, 0, 1, -1))
        for y in range(16):
            depth = 1.3 + y / 15 * 2 + thread * .5 + (.6 if (x + y) % 2 and rng.random() < .3 else 0)
            t[x, y] = c[max(0, min(4, int(depth)))]
        if x % 4 == 3:
            for y in range(2):
                t[x, y] = (0, 0, 0, 0)
    for y, row in enumerate(glyph):
        for x, bit in enumerate(row):
            if bit in '#1':
                t[left + x, top + y] = rgb('f3ead2')
    for x in range(16):
        t[x, 14] = c[5]
        t[x, 15] = c[1]
    for y in range(13, 16):
        t[7, y] = (0, 0, 0, 0)
    return t


art.texture('noren', curtain('indigo', YU, 2, 4, 1))
art.texture('men_noren', curtain(('10202f', '17324a', '1f4560', '2c5c78', '46799a', '7ba3b8'), MEN, 3, 3, 2))
art.texture('women_noren', curtain('vermilion', WOMEN, 3, 3, 3))


# ---- Bamboo and basketwork -----------------------------------------------------------------------------------------------------------
def culms(palette, seed):
    """Upright bamboo, two pixels to the culm, with a pale lit side and a ring at every joint."""
    rng = random.Random(seed)
    c = pal(palette)
    t = Tile(w=16)
    for x in range(0, 16, 2):
        joint = rng.randrange(8)
        tone = rng.choice((0, 0, 1, -1))
        for y in range(16):
            near = (y - joint) % 8
            shade = max(1, min(4, 3 + tone))
            t[x, y] = c[min(5, shade + 1)] if near else c[5]
            t[x + 1, y] = c[shade - 1] if near else c[shade]
            if near == 1:
                t[x, y] = t[x + 1, y] = c[0]
    return t


def blind():
    """Split reeds laid across and sewn with two rows of thread; daylight shows between some of them."""
    rng = random.Random(6)
    c = pal('bamboo')
    t = Tile(w=16)
    for y in range(16):
        for x in range(16):
            t[x, y] = c[(4, 2)[y % 2]] if rng.random() < .82 else c[3]
        if y % 4 == 3:
            for x in range(16):
                if (x * 5 + y) % 9 < 6:
                    t[x, y] = (0, 0, 0, 0)
    for x in (3, 12):
        for y in range(16):
            t[x, y] = pal('aged')[2 if y % 2 else 4]
    for x in range(16):
        t[x, 0] = t[x, 1] = pal(('3f5033', '556a43'))[x % 2]
    return t


def wicker():
    """Woven cane: over two, under two."""
    c = pal(('6b4420', '8e5f2f', 'b17f43', 'c99a58', 'ddb877'))
    t = Tile(w=16)
    for y in range(16):
        for x in range(16):
            over = (x // 2 + y // 2) % 2 == 0
            t[x, y] = c[(4 if y % 2 == 0 else 3) if over else (2 if x % 2 == 0 else 1)]
            if not over and y % 2 == 1 and x % 2:
                t[x, y] = c[0]
    return t


art.texture('bamboo_culms', culms('bamboo', 3))
art.texture('green_culms', culms(('3f4d24', '566732', '6f8242', '889b55', 'a2b36d', 'bcc98c'), 5))
art.texture('bamboo_reeds', blind())
art.texture('wicker', wicker())


# ---- Stone, staves, pictures -----------------------------------------------------------------------------------------------------------
def garden_stone(mossy):
    t = mottled('stone', 8, (3, 3, 4, 2, 2, 5), 44)
    rng = random.Random(3)
    lichen = pal(('5b6a44', '748358', '93a072'))
    for _ in range(26 if mossy else 5):
        x, y = rng.randrange(16), rng.randrange(16)
        for i in range(rng.randint(1, 3)):
            t[x + i, y] = lichen[rng.randrange(3)]
    for x, y in ((3, 4), (4, 5), (11, 9), (12, 10), (12, 11)):
        t[x, y] = pal('stone')[0]
    return t


def staves():
    """The side of a cypress tub: narrow staves and nothing else."""
    t = grain('hinoki', 19)
    for x in range(0, 16, 3):
        for y in range(16):
            t[x, y] = pal('hinoki')[1]
            t[x + 1, y] = pal('hinoki')[5]
    return t


def fuji():
    """The painted wall of a public bath: Fuji across the water, with a pine on the near shore."""
    sky = pal(('5f9fb2', '78b2bd', '98c6c4', 'c3d9c4', 'ead9ae'))
    t = Tile(w=16)
    for y in range(16):
        for x in range(16):
            t[x, y] = sky[min(4, y // 2 if y < 10 else 4)]
    for x, y, w in ((1, 2, 4), (0, 3, 6), (12, 4, 4), (11, 5, 5)):
        for i in range(w):
            t[x + i, y] = rgb('f3ead2')
    for y in range(1, 11):
        half = .9 + (y - 1) ** 1.2 * .5
        for x in range(16):
            d = x + .5 - 9
            if abs(d) < half:
                snow = y < 4 or y == 4 and x % 2 == 0 or y == 5 and x % 4 == 1
                t[x, y] = rgb(('f8f3e2' if d < .6 else 'c6d5da') if snow else ('5679a0' if d < 0 else '3e5d86'))
    for y in range(11, 16):
        for x in range(16):
            t[x, y] = rgb(('2f7288', '3a8094', '2a667d')[(x // 3 + y) % 3])
    for x, y, w in ((8, 11, 5), (5, 12, 3), (12, 13, 4), (7, 14, 5), (3, 15, 3)):
        for i in range(w):
            t[x + i, y] = rgb('8cc4c3' if i % 3 else 'eaf1e4')
    trunk, dark, light = rgb('4a2f20'), rgb('214536'), rgb('44774f')
    for x, y in ((1, 15), (1, 14), (2, 13), (2, 12), (2, 11), (1, 10), (1, 9), (2, 8)):
        t[x, y] = trunk
    for x, y, w in ((0, 7, 4), (1, 6, 2), (0, 9, 3), (2, 10, 4), (0, 12, 2), (3, 11, 2)):
        for i in range(w):
            t[x + i, y] = light if i == 0 or y in (6, 9) else dark
    return t


def clock():
    """The enamelled face of a schoolroom clock, and below it the glass over the pendulum."""
    face = Tile(rgb(pal('aged')[3]))
    wood = grain('aged', 23)
    face.paste(wood)
    cream, ink = rgb('f4ead0'), rgb('2c2326')
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 5.5)
            if r < 4.3:
                face[x, y] = cream if r < 3.8 else rgb('d8c79f')
            elif r < 5.1:
                face[x, y] = pal('brass')[3 if x + y < 13 else 1]
    for x, y in ((7, 2), (8, 2), (7, 9), (8, 9), (4, 5), (4, 6), (11, 5), (11, 6)):
        face[x, y] = rgb('8e2b27')
    for x, y in ((7, 3), (7, 4), (7, 5), (8, 6), (9, 6), (8, 5), (7, 6)):
        face[x, y] = ink
    face.rect(6, 11, 9, 15, rgb('201812'))
    for x, y in ((7, 11), (7, 12), (7, 13)):
        face[x, y] = pal('brass')[1]
    face.rect(7, 13, 8, 14, pal('brass')[3])
    face[7, 13] = pal('brass')[4]
    return face


def fire_window():
    """A stone lantern's paper window with its flame behind it."""
    c = pal(('b06a30', 'd99344', 'f0bc62', 'fbe3a0', 'fff6d6'))
    t = Tile(w=16)
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, (y - 7) * .9)
            t[x, y] = c[4 if r < 1.4 else 3 if r < 2.6 else 2 if r < 3.6 else 1]
    return t


art.texture('garden_stone', garden_stone(False))
art.texture('mossy_garden_stone', garden_stone(True))
art.texture('tub_staves', staves())
art.texture('copper_hoop', mottled(('5e3423', '8a4d31', 'b0683f', 'cc8455', 'e2a578'), 6, (2, 3, 1), 20))
art.texture('fuji_mural', fuji())
art.texture('bath_clock', clock())
art.texture('fire_window', fire_window())
art.texture('straw_rope', mottled(('2a2118', '3b2e20', '51402c', '6b563b'), 2, (1, 2, 0), 30))


# ---- Models ----------------------------------------------------------------------------------------------------------------------------
items = {}


def add(name, jp, en, recipe, boxes, count=1, active=None, render=None, center=0):
    """count: how many a recipe gives; active: the boxes of its open state; center: how far its item is moved off the wall."""
    items[name] = (jp, en, recipe, count)
    art.model(name, boxes, render)
    if active:
        art.model(name + '_open', active, render)
    variants = {}
    for side, y in TURN.items():
        for opened in ((False, True) if active else (False,)):
            variants[f'facing={side}' + (f',open={str(opened).lower()}' if active else '')] = {
                'model': f'{NS}:block/{name}' + ('_open' if opened else ''), 'y': y}
    write(ASSETS / 'blockstates' / (name + '.json'), {'variants': variants})
    if center:
        art.model(name, moved(boxes, dz=-center), render, item=True)
    else:
        write(ASSETS / 'models/item' / (name + '.json'), {'parent': f'{NS}:block/{name}'})
    drops(name)
    write(DATA / 'recipe' / (name + '.json'), {'type': 'minecraft:crafting_shapeless', 'category': 'building',
          'ingredients': [ingredient(i) for i in recipe.split()], 'result': {'id': f'{NS}:{name}', 'count': count}})


def rail(x1, y1, z1, x2, y2, z2, tex=WOOD):
    return box(tex, x1, y1, z1, x2, y2, z2, along='x')


def post(x1, y1, z1, x2, y2, z2, tex=WOOD):
    return box(tex, x1, y1, z1, x2, y2, z2, along='y')


def deep(x1, y1, z1, x2, y2, z2, tex=WOOD):
    return box(tex, x1, y1, z1, x2, y2, z2, along='z')


POLE = [rail(0, 13.5, 13.7, 16, 15.2, 15.3, 'bamboo_culms'), box(BLACK, 1.5, 13.3, 13.5, 2.3, 15.4, 16), box(BLACK, 13.7, 13.3, 13.5, 14.5, 15.4, 16)]


def cloth(tex, parted=False):
    """The curtain hangs from loops over the pole. Parted, its halves are pushed aside and forward."""
    if not parted:
        return [box(tex, 0, 0, 14.2, 16, 16, 14.8, skip=('up', 'down', 'east', 'west'))]
    out = []
    for low, high, at in ((8, 16, 0), (0, 8, 11)):
        # Each half shows all of its own pixels, gathered into five.
        out.append(box(tex, at, 0, 13 if low else 13.4, at + 5, 16, 13.6 if low else 14, skip=('up', 'down', 'east', 'west'),
                       uv={'north': (16 - at - 5, 0, 16 - at, 16), 'south': (at, 0, at + 5, 16)}))
    return out


for name, jp, en, recipe in (('noren', '湯のれん', 'Bathhouse Noren', 'blue_wool white_dye stick'),
                             ('men_noren', '男湯のれん', "Men's Bath Noren", 'blue_wool white_dye blue_dye'),
                             ('women_noren', '女湯のれん', "Women's Bath Noren", 'red_wool white_dye red_dye')):
    add(name, jp, en, recipe, POLE + cloth(name), 2, POLE + cloth(name, True), 'cutout', 6.5)

add('bamboo_blind', 'すだれ', 'Bamboo Blind', 'bamboo bamboo string',
    [rail(0, 15, 14, 16, 16, 15.5, WOOD), box('bamboo_reeds', 0, 0, 14.5, 16, 15, 15, uv={'north': (0, 0, 16, 15), 'south': (0, 0, 16, 15)}),
     rail(0, 0, 14.2, 16, 1, 15.3, 'bamboo_culms'), box('copper_hoop', 3, -.8, 14.6, 4, 0, 14.9), box('copper_hoop', 12, -.8, 14.6, 13, 0, 14.9)],
    2, render='cutout', center=6.5)

fence = [box('bamboo_culms', x, 0, 13.4, x + 2, 16 - (.6 if x % 4 else 0), 15.2) for x in range(0, 16, 2)]
for y in (2.5, 8, 12.5):
    fence += [rail(0, y, 12.6, 16, y + 1.6, 13.4, 'green_culms'), rail(0, y, 15.2, 16, y + 1.6, 16, 'green_culms')]
    fence += [box('straw_rope', x, y - .4, 12.3, x + 1, y + 2, 13.4) for x in (3.5, 11.5)]
    fence += [box('straw_rope', x - .6, y + .3, 12.1, x + 1.6, y + 1.2, 12.6) for x in (3.5, 11.5)]
add('bamboo_fence', '竹垣', 'Bamboo Screen', 'bamboo_block stick string', fence, 3, center=6)

G, M = 'garden_stone', 'mossy_garden_stone'
lantern = [box(M, 2, 0, 2, 14, 1, 14), box(G, 3.5, 1, 3.5, 12.5, 2, 12.5), box(G, 6, 2, 6, 10, 6, 10), box(G, 5.5, 3.5, 5.5, 10.5, 4.3, 10.5),
           box(G, 4, 6, 4, 12, 7, 12), box(M, 3, 7, 3, 13, 7.8, 13), box('fire_window', 5, 7.8, 5, 11, 11.4, 11, light=14)]
lantern += [box(G, x, 7.8, z, x + 1.5, 11.4, z + 1.5) for x in (4.3, 10.2) for z in (4.3, 10.2)]
lantern += [box(G, 7.6, 7.8, 4.6, 8.4, 11.4, 11.4), box(G, 4.6, 7.8, 7.6, 11.4, 11.4, 8.4)]
lantern += [box(M, 1, 11.4, 1, 15, 12.4, 15), box(G, 2.5, 12.4, 2.5, 13.5, 13.4, 13.5), box(M, 4.5, 13.4, 4.5, 11.5, 14.3, 11.5)]
lantern += [box(M, x, 12, z, x + 2, 13.3, z + 2) for x in (.4, 13.6) for z in (.4, 13.6)]
lantern += [box(G, 6.6, 14.3, 6.6, 9.4, 15, 9.4), box(G, 7.2, 15, 7.2, 8.8, 16, 8.8)]
add('stone_lantern', '石灯籠', 'Stone Lantern', 'andesite andesite lantern', lantern)

mat = [deep(x, 0, 0, x + 2, 1, 16) for x in (1.5, 7, 12.5)]
mat += [rail(0, 1, z, 16, 2, z + 2.2, PALE) for z in (.3, 3, 5.7, 8.4, 11.1, 13.5)]
add('duckboard', 'すのこ', 'Slatted Bath Mat', '#minecraft:wooden_slabs stick stick', mat, 3)

stool = [rail(2.5, 6.6, 3, 13.5, 8, 5.9, PALE), rail(2.5, 6.6, 6.4, 13.5, 8, 9.6, PALE), rail(2.5, 6.6, 10.1, 13.5, 8, 13, PALE),
         post(3.5, 0, 3.5, 5, 6.6, 12.5, PALE), post(11, 0, 3.5, 12.5, 6.6, 12.5, PALE), rail(5, 3, 7, 11, 4.4, 9, WOOD),
         deep(3.4, 5.6, 3.3, 5.1, 6.6, 12.7), deep(10.9, 5.6, 3.3, 12.6, 6.6, 12.7)]
add('bath_stool', '風呂椅子', 'Bath Stool', '#minecraft:wooden_slabs stick stick stick', stool)


def round_tub(tex, inner, radius, wall, top, floor=1):
    """A round vessel: a floor and a ring of staves standing on it."""
    out = disc(tex, radius, 0, floor)
    ring = [(-radius, -radius + wall, radius - 1.6), (radius - wall, radius, radius - 1.6)]
    for a, b, half in ring:
        out += [box(tex, 8 - half, floor, 8 + a, 8 + half, top, 8 + b), box(tex, 8 + a, floor, 8 - half, 8 + b, top, 8 + half)]
    for x in (-1, 1):
        for z in (-1, 1):
            cx, cz = 8 + x * (radius - 1.6), 8 + z * (radius - 1.6)
            out.append(box(tex, cx - .7, floor, cz - .7, cx + .7, top, cz + .7))
    return out


def hoop(radius, y, tex='copper_hoop', height=.8):
    half, r = radius - 1.6, radius + .15
    out = [box(tex, 8 - half, y, 8 - r, 8 + half, y + height, 8 - r + .3), box(tex, 8 - half, y, 8 + r - .3, 8 + half, y + height, 8 + r),
           box(tex, 8 - r, y, 8 - half, 8 - r + .3, y + height, 8 + half), box(tex, 8 + r - .3, y, 8 - half, 8 + r, y + height, 8 + half)]
    for x in (-1, 1):
        for z in (-1, 1):
            cx, cz = 8 + x * half, 8 + z * half
            out.append(box(tex, cx - .85, y, cz - .85, cx + .85, y + height, cz + .85))
    return out


add('wooden_tub', '木桶', 'Wooden Wash Bucket', '#minecraft:planks iron_nugget iron_nugget',
    round_tub('tub_staves', 'pale_wood', 5, 1, 6.5) + hoop(5, 1.4) + hoop(5, 4.4))

CANE = 'wicker'


def basket(top):
    out = [box(CANE, 1.5, 0, 1.5, 14.5, 1, 14.5), box(CANE, 1, 1, 1, 15, top, 2), box(CANE, 1, 1, 14, 15, top, 15),
           box(CANE, 1, 1, 2, 2, top, 14), box(CANE, 14, 1, 2, 15, top, 14)]
    out += [rail(.6, top - .6, .6, 15.4, top + .4, 2.2, 'copper_hoop'), rail(.6, top - .6, 13.8, 15.4, top + .4, 15.4, 'copper_hoop'),
            deep(.6, top - .6, 2.2, 2.2, top + .4, 13.8, 'copper_hoop'), deep(13.8, top - .6, 2.2, 15.4, top + .4, 13.8, 'copper_hoop')]
    return out


add('dressing_basket', '脱衣籠', 'Changing Basket', 'bamboo bamboo bamboo string string',
    basket(7.6) + [box('futon_cotton', 2.5, 1, 3, 13.5, 4.4, 13), box('indigo_zabuton', 3, 4.4, 4, 9, 5.6, 12), box('futon_cotton', 9.6, 4.4, 3.6, 13, 6.4, 7),
                   box(CANE, .2, 4, 6, 1, 5.6, 10), box(CANE, 15, 4, 6, 15.8, 5.6, 10)])
add('yumori_basket', '湯守の採取籠', 'Yumori Collection Basket', 'bamboo bamboo iron_ingot string',
    basket(7.6) + [box('yunohana_block', 2, 1, 2, 14, 4, 14), box('yunohana_block', 4, 4, 4, 11, 5.6, 11), box('yunohana_block', 6, 5.6, 5, 9, 6.6, 9),
                   box(BLACK, 10, 4, 3, 13, 5, 6), deep(11, 5, 4, 12, 6, 13), box(CANE, .2, 4, 6, 1, 5.6, 10), box(CANE, 15, 4, 6, 15.8, 5.6, 10)])

add('fuji_mural', '富士山の壁画', 'Mount Fuji Mural', 'painting blue_dye red_dye',
    [box('fuji_mural', 0, 0, 14.6, 16, 16, 15.4, uv={'north': (0, 0, 16, 16), 'south': (0, 0, 16, 16)}), box(BLACK, 0, 0, 15.4, 16, 16, 16)], center=7)
add('bath_clock', '浴場時計', 'Bathhouse Clock', 'clock #minecraft:planks',
    [box('bath_clock', 3, 7, 13.4, 13, 14, 16), box('bath_clock', 4, 6, 13.4, 12, 15, 16), box('bath_clock', 5, 5, 13.4, 11, 16, 16),
     box('bath_clock', 5.5, 0, 14, 10.5, 5, 16), rail(5, 0, 13.7, 11, .7, 16), box(BRASS, 7.5, 15.5, 13, 8.5, 16, 13.4)], center=6.5)

counter = [box(BOARDS, 1, 1, 2, 15, 12, 15), rail(0, 0, 1, 16, 1.6, 16), rail(0, 12, 0, 16, 13.4, 16, WOOD), rail(0, 13.4, 13, 16, 15, 16, WOOD)]
counter += [post(x, 1.6, 1, x + 1.5, 12, 2.5) for x in (.4, 7.25, 14.1)] + [rail(1.9, 6.4, 1.2, 14.1, 7.4, 2.4)]
counter += [box(PAPER, 2, 7.4, 1.7, 14, 12, 2)] + [post(x, 7.4, 1.4, x + .6, 12, 2) for x in (3.9, 5.7, 9.7, 11.6)]
counter += [box(PAPER, 9, 13.4, 3, 14, 14, 8), box(PAPER, 8.6, 13.4, 3.2, 9, 14.2, 7.8, faces={'west': BLACK, 'up': BLACK}),
            box(BLACK, 2, 13.4, 3, 6.5, 13.8, 7), box(BRASS, 3, 13.8, 4, 4, 14.1, 5), box(BRASS, 4.6, 13.8, 4.8, 5.6, 14.1, 5.8),
            box(BLACK, 6.4, 13.4, 9, 9.6, 13.9, 12), box(BRASS, 6.9, 13.9, 9.4, 9.1, 15.2, 11.6), box(BRASS, 7.7, 15.2, 10.2, 8.3, 15.7, 10.8)]
add('bath_counter', '番台', 'Bathhouse Counter', 'bell #minecraft:planks #minecraft:planks', counter)

# The counter of a shop: a cloth hangs down its front, and buns in a tray, a crate of bottles and the till stand on top.
stall = [box(BOARDS, 1, 0, 3, 15, 11.6, 15), rail(0, 11.6, 1, 16, 13, 16, PALE), rail(0, 0, 2.6, 16, 1.2, 16)]
stall += [post(x, 0, 2, x + 1.4, 11.6, 3.4) for x in (0, 14.6)]
stall += [box('indigo_zabuton', 1.4, 3.4, 2, 14.6, 11.6, 2.6), box(PAPER, 5.6, 5, 1.8, 10.4, 9.8, 2), box('red_lacquer', 7, 6.4, 1.7, 9, 8.4, 1.8)]
stall += [box(BLACK, 1, 13, 3, 8, 13.6, 9)] + [box('aged_wood', x, 13.6, z, x + 1.6, 14.8, z + 1.6) for x in (1.7, 3.7, 5.7) for z in (3.7, 6.2)]
stall += [box(BOARDS, 9.6, 13, 3, 15, 14, 7)] + [box(PAPER, x, 14, 4, x + 1.4, 15.6, 6) for x in (10.2, 12, 13.6 - .2)]
stall += [box(BLACK, 10, 13, 9.4, 14.4, 14.8, 13.4), box(BRASS, 11.6, 14.8, 10.8, 12.8, 15.2, 12)]
add('shop_counter', '商店の売り台', 'Shop Counter', 'chest #minecraft:planks blue_wool paper', stall)

base = [box(M, 1, 0, 1, 15, 1.4, 15), box(G, 2, 1.4, 2, 14, 2.4, 14), box(G, 4.5, 2.4, 2, 11.5, 3.6, 6.4),
        post(4, 2.4, 7.2, 5.6, 11, 8.8, 'green_culms'), post(10.4, 2.4, 7.2, 12, 11, 8.8, 'green_culms'), rail(3, 8, 7.6, 13, 8.8, 8.4, 'bamboo_culms'),
        box('straw_rope', 3.7, 7.6, 6.9, 5.9, 9.2, 9.1), box('straw_rope', 10.1, 7.6, 6.9, 12.3, 9.2, 9.1)]


def arm(angle):
    """The tipping bamboo on its pivot, with a dark open mouth."""
    turn = ('x', angle, (8, 8.4, 8))
    return [box('green_culms', 6.4, 7, 2, 9.6, 10, 14.4, along='z', turn=turn), box(BLACK, 7, 7.6, 1.9, 9, 9.4, 2.1, turn=turn),
            box('bamboo_culms', 6.2, 6.8, 6.6, 9.8, 10.2, 7.4, turn=turn), box('bamboo_culms', 6.2, 6.8, 12, 9.8, 10.2, 12.8, turn=turn)]


add('shishi_odoshi', '鹿威し', 'Deer Scarer', 'bamboo_block bamboo stone', base + arm(22.5), active=base + arm(-22.5))

for tool in ('axe', 'pickaxe'):
    tag('block/mineable/' + tool, [name for name in items if (name == 'stone_lantern') == (tool == 'pickaxe')])
translate({name: value[:2] for name, value in items.items()})
write(HERE / 'catalog.json', {name: list(value) for name, value in items.items()})
