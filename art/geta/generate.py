"""Textures, item model, recipe and names of the geta: on the feet (32x32, laid out for GetaModel) and the item.

Run from the repository root: python3 art/geta/generate.py (needs Pillow).
"""
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parents[1] / 'tools')]
from block_art import ASSETS, DATA, NS, Tile, translate, write  # noqa: E402

WOOD, LIGHT, DARK, SHADOW = 'b98d5c', 'cfa674', '8f6a42', '2a2019'
THONG, THONG_DARK = 'b3303c', '7f2230'


def worn():
    t = Tile(None, 32, 32)
    # The board, 4x1x6: its top at (6, 0), its underside beside it and its edges below.
    t.rect(6, 0, 9, 5, WOOD).rect(7, 0, 7, 5, LIGHT).rect(10, 0, 13, 5, DARK).rect(0, 6, 19, 6, WOOD).rect(6, 6, 9, 6, LIGHT)
    # The hole of the thong, ahead of the toes (the front of the board is the lower edge of its top).
    t.rect(7, 5, 8, 5, THONG_DARK)
    # The two teeth, 4x1x1.
    for u in (0, 10):
        t.rect(u + 1, 7, u + 8, 7, DARK).rect(u, 8, u + 9, 8, DARK)
    # Between them it is dark.
    t.rect(0, 9, 15, 13, SHADOW)
    # The thong on the foot, 4x2x4: along both sides towards the toes, where it meets.
    for u in (0, 1, 10, 11):
        t[u, 21] = THONG
    for u in (2, 3, 8, 9):
        t[u, 20] = THONG
    t.rect(4, 20, 7, 20, THONG).rect(5, 21, 6, 21, THONG_DARK)
    return t


# A pair seen from above, toes up. w wood, l light, d edge, t thong, k its knot.
PAIR = ('................',
        '..wwww....wwww..',
        '.wwllwd..wwllwd.',
        '.wlkkwd..wlkkwd.',
        '.wtkktd..wtkktd.',
        '.wtlltd..wtlltd.',
        '.twlwwt..twlwwt.',
        '.twlwwt..twlwwt.',
        '.twlwwt..twlwwt.',
        '.wwlwwd..wwlwwd.',
        '.wwlwwd..wwlwwd.',
        '.wwlwwd..wwlwwd.',
        '.wwlwwd..wwlwwd.',
        '.dwwwdd..dwwwdd.',
        '..dddd....dddd..',
        '................')

item = Tile().draw(0, 0, PAIR, {'w': WOOD, 'l': LIGHT, 'd': DARK, 't': THONG, 'k': THONG_DARK})
for tile, own, game in ((worn(), 'geta_worn', 'entity/clothing/geta'), (item, 'geta', 'item/geta')):
    for path in (HERE / (own + '.png'), ASSETS / 'textures' / (game + '.png')):
        path.parent.mkdir(parents=True, exist_ok=True)
        tile.im.save(path)
write(ASSETS / 'models/item/geta.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}:item/geta'}})
write(DATA / 'recipe/geta.json', {
    'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': ['S S', 'W W'],
    'key': {'S': {'item': 'minecraft:string'}, 'W': {'tag': 'minecraft:wooden_slabs'}}, 'result': {'id': f'{NS}:geta', 'count': 1}})
translate({'geta': ('下駄', 'Geta')}, kind='item')
