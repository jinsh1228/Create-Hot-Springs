"""Textures, models, recipes, drops, tags and names of the food steamer and of what is cooked in it.

Run from the repository root after art/bath_furnishings/generate.py, whose bamboo and wicker the basket shares.
"""
import random
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[1] / 'tools'))
from block_art import ASSETS, DATA, NS, TURN, Art, Tile, box, disc, drops, ingredient, pal, rgb, shapeless, tag, translate, write  # noqa: E402

art = Art(HERE)


# ---- Block -------------------------------------------------------------------------------------------------------------------------------
def band():
    """The bent wood of a steaming basket: thin strips laid round it, with a rivet of cane where their ends meet."""
    colors = pal(('7d5a30', '9c7440', 'b98f54', 'cfa96c', 'dfc08a', 'ecd5a8'))
    rng = random.Random(4)
    t = Tile(colors[3])
    for y in range(16):
        row = (2, 3, 3, 4, 3, 1)[y % 6]
        x = 0
        while x < 16:
            run = rng.randint(3, 6)
            shade = max(0, min(5, row + rng.choice((-1, 0, 0, 0, 1)) if row > 1 else row))
            for i in range(run):
                t[x + i, y] = colors[shade]
            x += run
    for y in (2, 4, 8, 10):
        t[11, y] = colors[0]
        t[12, y] = colors[1]
    return t


def slats():
    """The floor of the basket: split bamboo with gaps the steam comes through."""
    colors = pal('bamboo')
    rng = random.Random(9)
    t = Tile('3b2c17')
    for x in range(0, 16, 4):
        for y in range(16):
            shade = 3 if rng.random() < .75 else 4
            t[x, y] = colors[shade]
            t[x + 1, y] = colors[min(5, shade + 1)]
            t[x + 2, y] = colors[1]
    for y in (3, 12):
        for x in range(16):
            t[x, y] = colors[1 if x % 4 == 3 else 2]
    return t


art.texture('steamer_band', band())
art.texture('steamer_slats', slats())
BAND, SLATS, WOOD = 'steamer_band', 'steamer_slats', 'aged_wood'


def ring(y1, y2):
    """One round tier, made of eight walls."""
    return [box(BAND, 4, y1, 1, 12, y2, 2.4), box(BAND, 4, y1, 13.6, 12, y2, 15),
            box(BAND, 1, y1, 4, 2.4, y2, 12), box(BAND, 13.6, y1, 4, 15, y2, 12),
            box(BAND, 2, y1, 2, 4.4, y2, 4.4), box(BAND, 11.6, y1, 2, 14, y2, 4.4), box(BAND, 2, y1, 11.6, 4.4, y2, 14), box(BAND, 11.6, y1, 11.6, 14, y2, 14)]


boxes = [box(WOOD, 1, 0, 1, 15, 1, 15)]
boxes += ring(1, 5.4) + ring(5.8, 11)
# The dark joint between the tiers, a cane loop on either side and the slats the food lies on.
boxes += [box('black_lacquer', 2.6, 5.4, 2.6, 13.4, 5.8, 13.4), box(SLATS, 2.2, 7.6, 2.2, 13.8, 8.2, 13.8)]
for x in (.2, 15):
    boxes += [box('bamboo_culms', x, 7, 6, x + .8, 8, 7), box('bamboo_culms', x, 7, 9, x + .8, 8, 10), box('bamboo_culms', x, 8, 6, x + .8, 8.8, 10, along='z')]
art.model('food_steamer', boxes)
write(ASSETS / 'blockstates/food_steamer.json', {'variants': {f'facing={side}': {'model': f'{NS}:block/food_steamer', 'y': y} for side, y in TURN.items()}})
write(ASSETS / 'models/item/food_steamer.json', {'parent': f'{NS}:block/food_steamer'})
drops('food_steamer')
tag('block/mineable/axe', ['food_steamer'])
write(DATA / 'tags/block/steam_sources.json', {'values': [
    f'{NS}:steam_vent', f'{NS}:geyser', 'minecraft:magma_block', '#minecraft:campfires']})
write(DATA / 'recipe/food_steamer.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['SBS', 'BWB', 'SBS'],
      'key': {'S': ingredient('stick'), 'B': ingredient('bamboo'), 'W': ingredient('#minecraft:wooden_slabs')}, 'result': {'id': f'{NS}:food_steamer', 'count': 1}})


# ---- Food --------------------------------------------------------------------------------------------------------------------------------
def item(name, rows, colors):
    assert len(rows) == 16 and all(len(row) == 16 for row in rows), name
    t = Tile()
    t.draw(0, 0, rows, {k: rgb(v) for k, v in colors.items()})
    for folder in (HERE, ASSETS / 'textures/item'):
        t.im.save(folder / (name + '.png'))
    write(ASSETS / 'models/item' / (name + '.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}:item/{name}'}})


item('manju_dough', [
    '................',
    '................',
    '................',
    '................',
    '.....kkkkkk.....',
    '...kkeeeeddkk...',
    '..keeffeeeeddk..',
    '..kefffeeeeedk..',
    '.keeffeeeeeeddk.',
    '.keeeeeebbeeddk.',
    '.kdeeeebbbbeddk.',
    '.kddeeeebbeedck.',
    '..kdddeeeeddck..',
    '...kkcddddckk...',
    '.....kkkkkk.....',
    '................'],
    {'k': '7a6244', 'c': 'b79c70', 'd': 'cdb58a', 'e': 'e0cda6', 'f': 'f1e5c8', 'b': '59302a'})
item('onsen_manju', [
    '................',
    '................',
    '................',
    '.....kkkkkk.....',
    '...kkbbbbaakk...',
    '..kbbccbbbbaak..',
    '.kbbccrbrbrbaak.',
    '.kbccbrbrbrbbak.',
    '.kbcbbbrbrbrbak.',
    '.kbbbrbbbbbrbak.',
    '.kabbrrbbbrrbak.',
    '.kaabbrrrrrbaak.',
    '..kaabbbbbbaak..',
    '..pkkaaaaaakkp..',
    '..pwwkkkkkkwwp..',
    '...pppppppppp...'],
    {'k': '3a1c12', 'a': '6e3a22', 'b': '8f5230', 'c': 'b57848', 'r': 'e6c9a0', 'w': 'f3ead6', 'p': 'cdbfa0'})
item('steamed_egg', [
    '................',
    '................',
    '................',
    '......kkkk......',
    '.....keeeek.....',
    '....keffeedk....',
    '....keffeedk....',
    '...keefeeeedk...',
    '.g.keeeeeeddk.g.',
    '.gbkeeeseeddkbg.',
    '..gbkeeeedckbg..',
    '.bggbkkkkkkbggb.',
    '..bggbbggbbggb..',
    '...bbggggggbb...',
    '.....bbbbbb.....',
    '................'],
    {'k': '6b5137', 'c': 'b5865c', 'd': 'cb9d70', 'e': 'dfb98c', 'f': 'f3d8b4', 's': 'b98a5e', 'g': 'c7ab62', 'b': '856a34'})
item('steamed_vegetables', [
    '................',
    '................',
    '........gg......',
    '......ggGg.gg...',
    '...ooo.gGgGg....',
    '..oOOoo.gGg.pp..',
    '..oOoooyyy.pPPp.',
    '...ooyyYYyypPpp.',
    '..kkyyYYyyyppkk.',
    '.kuuyyyyyyypuuk.',
    '.kuuuuuuuuuuuuk.',
    '..kuUUUUUUUUuk..',
    '...kuuuuuuuuk...',
    '....kkuuuukk....',
    '......kkkk......',
    '................'],
    {'k': '46301d', 'u': '7d5a36', 'U': '97714a', 'o': 'd9742a', 'O': 'f2994a', 'y': 'd8b55c', 'Y': 'f0d68b', 'g': '4d8a3a', 'G': '77b352',
     'p': '8e2f4c', 'P': 'b94c6a'})
GLASS = {'k': '4f6470', 'g': 'b5cdd4', 'h': 'e6f3f5', 'c': 'e8c66b', 'C': 'f6e09a', 'd': 'cfa548', 'b': '6e3515', 'B': '94521f', 'w': 'f7ecc6', 'W': 'fdf7e0', 'e': 'e3d3a0'}
BOTTLE = [
    '................',
    '................',
    '....kkkkkkkk....',
    '....khgggggk....',
    '....kkkkkkkk....',
    '...khggggggkk...',
    '...kh1111112k...',
    '...kh1111112k...',
    '...kh3333334k...',
    '...kh3533334k...',
    '...kh3533334k...',
    '...kh3333334k...',
    '...kh3333334k...',
    '...kg4444444k...',
    '....kkkkkkkk....',
    '................']


def bottle(name, top, top_dark, body, shine, body_dark):
    rows = [row.replace('1', top).replace('2', top_dark).replace('3', body).replace('5', shine).replace('4', body_dark) for row in BOTTLE]
    item(name, rows, GLASS)


bottle('custard_mix', 'W', 'w', 'w', 'W', 'e')
bottle('steamed_pudding', 'B', 'b', 'c', 'C', 'd')


# ---- Recipes ------------------------------------------------------------------------------------------------------------------------------
def steamed(name, source, xp, ticks=200):
    write(DATA / 'recipe' / (name + '.json'), {'type': f'{NS}:steaming', 'category': 'food', 'ingredient': ingredient(source),
          'result': {'id': f'{NS}:{name}', 'count': 1}, 'experience': xp, 'cookingtime': ticks})


shapeless('manju_dough', 4, 'wheat', 'wheat', 'sugar', 'cocoa_beans', category='misc')
shapeless('custard_mix', 2, 'egg', f'{NS}:bottled_milk', 'sugar', 'glass_bottle', category='misc')
steamed('onsen_manju', f'{NS}:manju_dough', .1)
steamed('steamed_egg', 'egg', .1)
steamed('steamed_vegetables', f'#{NS}:steamable_vegetables', .1)
steamed('steamed_pudding', f'{NS}:custard_mix', .2, 300)
write(DATA / 'tags/item/steamable_vegetables.json', {'values': [
    'minecraft:carrot', 'minecraft:potato', 'minecraft:beetroot'] + [
    {'id': '#c:crops/' + crop, 'required': False} for crop in ('carrot', 'potato', 'beetroot', 'cabbage', 'onion', 'tomato', 'eggplant', 'corn')]})
write(DATA.parent / 'c/tags/item/foods.json', {'values': [f'{NS}:{v}' for v in ('onsen_manju', 'steamed_egg', 'steamed_vegetables', 'steamed_pudding')]})
translate({'food_steamer': ('蒸籠', 'Food Steamer')})
translate({'manju_dough': ('まんじゅうの生地', 'Manju Dough'), 'onsen_manju': ('温泉まんじゅう', 'Onsen Manju'), 'steamed_egg': ('地獄蒸し卵', 'Hell-Steamed Egg'),
           'steamed_vegetables': ('地獄蒸し野菜', 'Hell-Steamed Vegetables'), 'custard_mix': ('プリン液', 'Custard Mix'),
           'steamed_pudding': ('地獄蒸しプリン', 'Hell-Steamed Pudding')}, 'item')
