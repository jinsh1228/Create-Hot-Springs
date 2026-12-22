"""Run from repository root. Yuzu tree, fruit and bath assets."""
import json
from pathlib import Path
from random import Random
from PIL import Image

root = Path('src/main/resources')
mod = 'japanese_hot_springs'
ns = mod + ':'
assets = root / 'assets' / mod
data = root / 'data' / mod

def put(path, obj):
    path.parent.mkdir(exist_ok=True, parents=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + '\n')

def copy(parent, path):
    src = parent / (path + '.json')
    put(parent / (path.replace('sugi', 'yuzu') + '.json'), json.loads(src.read_text().replace('sugi_', 'yuzu_')))

for suffix in ('leaves', 'sapling', 'log'):
    for part in ('models/block', 'models/item', 'blockstates'):
        copy(assets, f'{part}/sugi_{suffix}')
    copy(data, 'loot_table/blocks/sugi_' + suffix)
    for kind in ('item','block'):
        tag = {'log':'logs_that_burn','sapling':'saplings','leaves':'leaves'}[suffix]
        path = root / 'data/minecraft/tags' / kind / (tag + '.json')
        obj = json.loads(path.read_text())
        entry = ns + 'yuzu_' + suffix
        if entry not in obj['values']:
            obj['values'].append(entry)
        put(path, obj)
copy(assets, 'models/block/sugi_log_horizontal')
put(assets/'models/item/yuzu.json',dict(parent='minecraft:item/generated', textures=dict(layer0=ns+'item/yuzu')))
put(assets/'blockstates/yuzu_leaves.json',dict(variants={'ripe='+k:dict(model=ns+'block/yuzu_leaves'+suffix)
     for k,suffix in [('true','_ripe'),('false','')]}))
put(assets/'models/block/yuzu_leaves_ripe.json',dict(parent='minecraft:block/leaves', textures={'all':ns+'block/yuzu_leaves_ripe'},render_type='minecraft:cutout_mipped'))
for path, ingredients, result, count in [('yuzu_sapling',['minecraft:oak_sapling','minecraft:dandelion'],ns+'yuzu_sapling',1),
                                         ('yuzu_planks',[ns+'yuzu_log'],'minecraft:oak_planks',4)]:
    put(data/f'recipe/{path}.json',dict(type='minecraft:crafting_shapeless',ingredients=[dict(item=v) for v in ingredients],result=dict(id=result,count=count)))
tree = json.loads((data/'worldgen/configured_feature/sugi.json').read_text().replace('sugi_', 'yuzu_'))
cfg = tree['config']
cfg['trunk_placer'].update(base_height=4)
cfg['foliage_placer'] = dict(type='minecraft:blob_foliage_placer',radius=2,offset=0,height=3)
cfg['foliage_provider'] = dict(type='minecraft:weighted_state_provider',entries=[
    dict(weight=w,data={'Name':ns+'yuzu_leaves','Properties':{'ripe':r}}) for w,r in [(1,'true'),(4,'false')]])
put(data/'worldgen/configured_feature/yuzu.json',tree)
put(data/'worldgen/placed_feature/yuzu.json',dict(feature=ns+'yuzu',placement=[
    dict(type='minecraft:rarity_filter',chance=8),dict(type='minecraft:in_square'),
    dict(type='minecraft:heightmap',heightmap='OCEAN_FLOOR'),
    dict(type='minecraft:block_predicate_filter',predicate=dict(type='minecraft:would_survive',state={'Name':ns+'yuzu_sapling'})),
    dict(type='minecraft:biome')]))
put(data/'neoforge/biome_modifier/yuzu.json',dict(type='neoforge:add_features',biomes=['minecraft:forest','minecraft:flower_forest','minecraft:birch_forest'],features=ns+'yuzu',step='vegetal_decoration'))

rng = Random(1888)
def save(im, name):
    im.save(assets / 'textures' / (name+'.png'))

def rgb(code):
    return tuple(bytes.fromhex(code))+(255,)

def paint(rows, palette):
    im = Image.new('RGBA',(16,16))
    for y,row in enumerate(rows):
        for x,c in enumerate(row):
            if c != '.':
                im.putpixel((x,y),rgb(palette[int(c)]))
    return im

greens = ['233e25','305629','42732f','669139','8eae49','66402b','946439','c0894b']
gold = ['874817','c67c17','e9a620','f8c82c','ffe055','ffef90','416330','7b9e39','654426']
save(paint([
'................','........8..6666.','.......88.6776..','.......866666...',
'.....000800.....','...0034463200...','..034455443320..','.03455444433320.',
'.03454443433420.','.03444434333220.','.02343433323210.','.02333323222110.',
'..012232222110..','...0012111100...','.....000000.....','................'],gold),'item/yuzu')
save(paint([
'................','.....03.........','.....024...0340.','......127.0230..',
'..043..16.210...','...023.56.0.....','....01656..0340.','.034..157.0320..',
'..0230167610....','...010.67..0340.','.....655601320..','......567610....',
'.......56.......','.......57.......','.......56.......','......0560......'],greens),'block/yuzu_sapling')
leaf=Image.new('RGBA',(16,16))
for _ in range(99):
    x,y=rng.randrange(16),rng.randrange(16)
    sign=rng.choice([-1,1])
    base=rng.choice([0,0,1,1,2])
    for i,j,k in ((0,0,2),(1,0,1),(0,1,1),(1,1,0),(2,1,0)):
        leaf.putpixel(((x+i*sign)%16,(y+j)%16),rgb(greens[base+k]))
save(leaf,'block/yuzu_leaves')
for x,y in ((3,4),(11,10)):
    for j,row in enumerate(('.44.','4543','3322','.21.')):
        for i,c in enumerate(row):
            if c!='.':
                leaf.putpixel((x+i,y+j),rgb(gold[int(c)]))
save(leaf,'block/yuzu_leaves_ripe')
for end in (False,True):
    im=Image.new('RGBA',(16,16))
    for x in range(16):
        t=rng.randint(0,2)
        for y in range(16):
            if rng.random()<.18:
                t=rng.randint(0,2)
            d=min(x,y,15-x,15-y)
            k=(t+(x%3==0)) if not end or d==0 else [0,4,5,4,6,5,6,4][d]
            im.putpixel((x,y),rgb(['45382b','554231','684f36','785f41','b17f4e','c99861','d5ad71'][k]))
    save(im,'block/yuzu_log'+('_top' if end else ''))
