"""Regenerate the flume accessories and their editable 16-pixel artwork."""
import json
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
MOD = 'japanese_hot_springs'
ASSETS = ROOT / 'src/main/resources/assets' / MOD
DATA = ROOT / 'src/main/resources/data' / MOD
COLORS = dict(zip('kiscbgwlt', ['332527','60636b','b3c3cb','efffff','814628','bb7038','e0a85f','ffdb92','574337']))

def write(name, rows, pattern, keys, count, description, notes=''):
    assert len(rows) == 16 and all(len(row) == 16 for row in rows)
    art = ROOT / 'art' / name
    art.mkdir(parents=True, exist_ok=True)
    image = Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows):
        for x, color in enumerate(row):
            if color != '.':
                image.putpixel((x,y), tuple(bytes.fromhex(COLORS[color])) + (255,))
    image.save(art / (name + '.png'))
    image.save(ASSETS / 'textures/item' / (name + '.png'))
    model = {'parent': 'minecraft:item/' + ('handheld' if count == 1 else 'generated'),
             'textures': {'layer0': f'{MOD}:item/{name}'}}
    recipe = {'type':'minecraft:crafting_shaped', 'category':'misc','pattern':pattern,'key':keys,
              'result':{'id':f'{MOD}:{name}', 'count':count}}
    for path, data in [(ASSETS/'models/item'/f'{name}.json',model),(art/f'{name}.json',model),
                       (DATA/'recipe'/f'{name}.json',recipe)]:
        path.write_text(json.dumps(data,indent=2)+'\n')
    (art/'README.md').write_text(f'# {description}\n\n16×16 px。手持ちアイテムのためブロックとの接続面はありません。制作済み。\n\n編集元は [生成スクリプト](../../tools/generate_flume_items.py) の色記号とパレットです。リポジトリ直下で `python3 tools/generate_flume_items.py` を実行すると、このフォルダーのPNG、モデルとゲーム用データを更新します。\n\n![原寸]({name}.png)\n{notes}')

write('flume_wrench', [
'..........kk....',
'.........kck....',
'........kcck...k',
'........kcsikkkc',
'........kcsssssk',
'........kissssk.',
'.......kcsikkk..',
'......kcsik.....',
'.....kgsik......',
'....klbgk.......',
'...klwgk........',
'..klbgk.........',
'.klwgk..........',
'kcsik...........',
'ksik............',
'.kk.............'], [' I ', ' II','S  '], {'I':{'item':'minecraft:iron_ingot'},'S':{'item':'minecraft:stick'}}, 1,
'湯どい用接続レンチ（鉄のあごと革巻き色の柄）')
write('flume_lid', [
'................',
'.........kk.....',
'.......kklwkk...',
'.....kklwtggwkk.',
'...kklwtggwttwgk',
'.kklwtggkkwlgbbk',
'klwtggwksskgbgk.',
'kwggwkkskkbggk..',
'kbwkkwgblwgkk...',
'.kbwgtlwgkk.....',
'..kbwlwgkk......',
'...kbwgkk.......',
'....kbkk........',
'.....kk.........',
'................',
'................'], [' S ', 'PPP','WWW'], {'S':{'item':'minecraft:stick'},'P':{'tag':'minecraft:wooden_slabs'},'W':{'tag':'minecraft:wool'}}, 3,
'湯どいの保温ぶた（木の板と取っ手）',
'''
## 湯どいにかぶせた姿

湯どいに載せたふたは、アイテムの絵ではなく、その湯どいの木材のテクスチャで描きます（`ChannelRenderer`）。板はその木材の板材（`<木材>_planks`）を水の流れに沿って並べ、横木2本（幅3ピクセル、高さ1ピクセル、上流の縁から2と11ピクセル）は皮付きの原木（`<木材>_log`）です。釘は打たず、金属は使いません。したがって、トウヒの湯どいにはトウヒ色、ダークオークの湯どいにはダークオーク色のふたが付きます。

アイテムの絵はどの木材でも同じです。外したふたは、どの湯どいから外しても1種類のふたに戻ります。
''')

def rake_rows():
    """A wooden rake: a diagonal handle and a head of four teeth, drawn pixel by pixel."""
    rows = [['.'] * 16 for _ in range(16)]
    def px(x, y, c):
        if 0 <= x < 16 and 0 <= y < 16 and rows[y][x] == '.':
            rows[y][x] = c
    # Head: a bar across the top with four teeth pointing up.
    for x in range(7, 16):
        px(x, 4, 'w')
        px(x, 5, 'g')
        px(x, 6, 'k')
    px(6, 4, 'k'); px(6, 5, 'k'); px(6, 6, 'k')
    for x in (8, 10, 12, 14):
        px(x, 2, 'l'); px(x, 3, 'g')
        px(x, 1, 'k')
    for x in (7, 9, 11, 13, 15):
        px(x, 3, 'k'); px(x, 2, 'k')
    # Handle: two pixels wide, running down to the lower left.
    for i in range(9):
        px(8 - i, 7 + i, 'g')
        px(7 - i, 7 + i, 'b')
        px(9 - i, 7 + i, 'k')
        px(6 - i, 7 + i, 'k')
    return [''.join(row) for row in rows]


write('yunohana_rake', rake_rows(), ['PPP', ' S ', ' S '], {'P': {'tag': 'minecraft:planks'}, 'S': {'item': 'minecraft:stick'}}, 1,
'湯の花かき（木の柄と四本歯の熊手）',
'''
## 使い方

湯の花がたまった平らな湯どいを右クリックすると、湯の花をまとめて取れます（1回で耐久を1使います。耐久は128）。素手では取れません。
''')

def scraper_rows():
    """A flat iron blade that widens to a straight, bright edge, on a wooden handle; drawn along the diagonal."""
    fill = {}
    for y in range(16):
        for x in range(16):
            along = x + 15 - y
            across = x - (15 - y)
            if 3 <= along <= 15 and abs(across) <= 1:
                fill[x, y] = 'w' if across < 0 else 'b' if across > 0 else 'g'
            elif 16 <= along <= 24 and abs(across) <= (along - 14) * .75:
                fill[x, y] = 'c' if along >= 22 else 'i' if along <= 17 or across >= along - 18 else 's'
    rows = [['.'] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if (x, y) in fill:
                rows[y][x] = fill[x, y]
            elif any(near in fill for near in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1))):
                rows[y][x] = 'k'
    return [''.join(row) for row in rows]


write('mineral_scraper', scraper_rows(), ['II', ' S'], {'I': {'item': 'minecraft:iron_ingot'}, 'S': {'item': 'minecraft:stick'}}, 1,
'析出こそぎ（鉄のへらと木の柄）',
'''
## 使い方

湯どい・吐水口・湯口・浴槽の縁や壁に付いた析出を右クリックすると、1回で1段階こそぎ落とします（1回で耐久を1使います。耐久は256。鉄インゴットで修理できます）。[温泉成分の付着と析出](../../docs/flumes.md#析出をこそぎ落とす)
''')

# The lid laid on a flume has no texture of its own: ChannelRenderer draws it from the vanilla planks and log textures of the flume's wood.
