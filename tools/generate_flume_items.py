"""Regenerate the flume accessories and their editable 16-pixel artwork."""
import json
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
MOD = 'create_hot_springs'
ASSETS = ROOT / 'src/main/resources/assets' / MOD
DATA = ROOT / 'src/main/resources/data' / MOD
COLORS = dict(zip('kiscbgwlt', ['332527','60636b','b3c3cb','efffff','814628','bb7038','e0a85f','ffdb92','574337']))

def write(name, rows, pattern, keys, count, description):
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
    (art/'README.md').write_text(f'# {description}\n\n16×16 px。手持ちアイテムのためブロックとの接続面はありません。制作済み。\n\n編集元は [生成スクリプト](../../tools/generate_flume_items.py) の色記号とパレットです。リポジトリ直下で `python3 tools/generate_flume_items.py` を実行すると、このフォルダーのPNG、モデルとゲーム用データを更新します。\n\n![原寸]({name}.png)\n')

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
'湯どいの保温ぶた（木の板と取っ手）')

# Planks run along the water, with two nailed cross battens.
lid = Image.new('RGB', (16, 16))
for y in range(16):
    for x in range(16):
        c = ['#95613a','#dba663','#d4a064','#bf8950'][x%4]
        if x%4 and (x*17+y*11)%13 < 3:
            c = '#c08d59'
        if y in (0,15):
            c = '#845334'
        if y%9 in (2,3,4):
            c = ['#bc8650','#976339','#623c2a'][y%9-2]
            if x in (1,14) and y%9 == 3:
                c = '#464944'
        lid.putpixel((x,y), tuple(bytes.fromhex(c[1:])))
lid.save(ASSETS / 'textures/block/flume_lid.png')
lid.save(ROOT / 'art/flume_lid/top.png')
