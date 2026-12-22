"""Herbal bath assets. Run with python3 tools/generate_spa.py."""
import json
from pathlib import Path
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1]
mod = 'japanese_hot_springs'
assets = root / 'src/main/resources/assets' / mod
data = root / 'src/main/resources/data' / mod

def write(p, obj):
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(obj, indent=2, ensure_ascii=False)+'\n')

def save(im, group, name, folder=None):
    for out in (assets/'textures'/group,root/'art'/(folder or name)):
        out.mkdir(parents=True,exist_ok=True)
        im.save(out/(name+'.png'))

def new():
    global im, d
    im=Image.new('RGBA',(16,16))
    d=ImageDraw.Draw(im)

def leaf(x,y):
    d.polygon([(x,y),(x+1,y-4),(x+6,y-6),(x+5,y-1)],'#244e38')
    d.polygon([(x+1,y-1),(x+2,y-4),(x+5,y-5),(x+4,y-2)],'#78b554')
    d.line((x,y,x+4,y-4),'#daef85')

new()
for x in range(16):
    for y in range(16):
        im.putpixel((x,y),[(232,201,145,255),(210,175,119,255),(249,224,167,255),(186,143,90,255)][(x*3+y*7+x*y)%4])
d.rectangle((0,12,15,13),'#936436')
leaf(5,10)
save(im,'block','herb_bag')
new()
d.ellipse((1,5,14,15),'#764629')
d.ellipse((2,5,13,13),'#aa6632')
d.ellipse((2,4,13,11),'#542d23')
d.ellipse((3,4,12,10),'#e1dac1')
d.ellipse((5,2,11,8),'#fff8df')
d.line((3,7,6,8,10,5),'#b0ccc0')
d.line((4,13,9,13),'#efad5a')
leaf(9,6)
save(im,'item','yunohana_paste')
new()
for x,y in [(3,6),(8,5),(13,7)]:
    d.line([(x, y+4),(x-1,y+3),(x-1,y+1),(x+1,y-1),(x+1,y-3),(x,y-4)],'#4a552b',3)
    d.line([(x,y+4),(x,y+1),(x+1,y-1),(x,y-4)],'#bfd34c')
d.ellipse((3,12,13,15),'#728336')
save(im,'mob_effect','body_odor')
new()
leaf(2,13)
leaf(8,12)
for x,y in [(5,4),(12,3),(6,13)]:
    d.line((x-2,y,x+2,y),'#ebffd2')
    d.line((x,y-2,x,y+2),'#ebffd2')
    d.point((x,y),'#fce25b')
save(im,'mob_effect','fragrance')
new()
for x,y in [(7,3),(3,6),(11,6),(5,11),(10,11)]:
    d.ellipse((x-3,y-3,x+3,y+3),'#ffe5ee','#c95e85')
    d.ellipse((x-1,y-1,x+1,y+1),'#f2a4ba')
d.ellipse((5,5,10,10),'#f3a54b')
d.rectangle((7,6,8,8),'#fff4a0')
save(im,'mob_effect','beauty')

parts=[]
def box(a,b,texture):
    parts.append(dict(**{'from':a,'to':b},faces={face:{'texture':'#'+texture} for face in ('up','down','north','south','east','west')}))
box([3,0,3],[13,8,13],'cloth')
box([4,8,4],[12,10,12],'cloth')
box([5,10,5],[11,12,11],'tie')
box([4,12,4],[12,14,12],'cloth')
box([5,14,5],[9,16,9],'green')
box([9,14,8],[12,15,11],'green')
box([7,10,3],[9,12,5],'tie')
model=dict(parent='minecraft:block/block',textures=dict(particle='#cloth',cloth=mod+':block/herb_bag',tie='minecraft:block/spruce_planks',green='minecraft:block/lime_wool'),elements=parts)
write(assets/'models/block/herb_bag.json',model)
write(root/'art/herb_bag/herb_bag.json',model)
write(assets/'blockstates/herb_bag.json',{'variants':{'':{'model':mod+':block/herb_bag'}}})
write(assets/'models/item/herb_bag.json',dict(parent=mod+':block/herb_bag'))
paste=dict(parent='minecraft:item/generated',textures=dict(layer0=mod+':item/yunohana_paste'))
write(assets/'models/item/yunohana_paste.json',paste)
write(root/'art/yunohana_paste/yunohana_paste.json',paste)
write(data/'loot_table/blocks/herb_bag.json',dict(type='minecraft:block',pools=[dict(rolls=1,entries=[dict(type='minecraft:item',name=mod+':herb_bag')],conditions=[dict(condition='minecraft:survives_explosion')])]))
for name,items in [('herb_bag',['minecraft:string','minecraft:white_wool','minecraft:fern','minecraft:dandelion']),('yunohana_paste',[mod+':yunohana','minecraft:honey_bottle','minecraft:clay_ball'])]:
    write(data/'recipe'/(name+'.json'),dict(type='minecraft:crafting_shapeless',category='misc',ingredients=[dict(item=i) for i in items],result=dict(id=mod+':'+name,count=1)))
for name,title in [('herb_bag','ハーブ袋（幅10、高さ16。湯船の内側に設置）'),('yunohana_paste','湯の花のペースト（手持ち用）'),('beauty','美肌'),('fragrance','良い香り'),('body_odor','体臭')]:
    (root/'art'/name/'README.md').write_text(f'# {title}\n\n16×16 px。制作済み。[編集元](../../tools/generate_spa.py)をリポジトリ直下から実行するとゲーム用データも更新されます。\n\n![原寸]({name}.png)\n')
