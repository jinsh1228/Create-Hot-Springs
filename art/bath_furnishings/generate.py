"""Sources for the onsen furnishings. Run with Python 3 and Pillow."""
import json
from pathlib import Path
from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1] / 'src/main/resources'
NS = 'create_hot_springs'
A = ROOT/'assets'/NS
D = ROOT/'data'/NS
def write(p,data):
    p.parent.mkdir(exist_ok=True,parents=True)
    p.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')

def texture(name,im):
    im.save(HERE/(name+'.png'))
    im.save(A/'textures/block'/(name+'.png'))

cloth=Image.new('RGB',(16,16),'#203657')
draw=ImageDraw.Draw(cloth)
for x in range(16):
    draw.line((x,0,x,15),['#1c3051','#284368','#30496a','#243b60','#294164'][x%5])
draw.line((0,14,15,14),'#b8d2d0')
for y,row in enumerate(['......##...','##....##...','##..######.','##.##.##.##','####..##.##','###...##.##','##..######.','##...##....','....##.....'],3):
    for x,pixel in enumerate(row,2):
        if pixel=='#':draw.point((x,y),'#fff0cd')
texture('noren',cloth)
m=Image.new('RGB',(16,16),'#8ecbd4')
d=ImageDraw.Draw(m)
d.rectangle((0,6,15,10),'#f4d2a0')
d.ellipse((10,1,14,5),'#e85c40')
for y in range(4,11):
    d.line((max(0,6-(y-4)),y,min(15,8+(y-4)),y),'#faf5db' if y<7 else '#4f789a')
for x,y in [(4,7),(6,7),(7,8),(9,7),(10,7)]:d.point((x,y),'#f6f3de')
d.rectangle((0,11,15,15),'#216183')
for x,y,w in [(2,12,5),(10,13,3),(6,14,4),(9,11,4)]:d.line((x,y,x+w,y),'#7fc8cb')
for x,y in [(0,6),(1,9),(2,11),(15,8),(14,9),(13,10),(12,10)]:
    d.rectangle((x,y,x,11),'#1c4a45')
texture('fuji_mural',m)
clock=Image.new('RGB',(16,16),'#633b25')
d=ImageDraw.Draw(clock)
d.ellipse((1,1,14,14),'#fff4d4')
for x,y in [(7,2),(7,12),(2,7),(12,7)]:d.rectangle((x,y,x+1,y+1),'#906047')
d.line((7,4,7,8,10,9),'#322836',2)
d.rectangle((7,7,8,8),'#cb4128')
texture('bath_clock',clock)
w=Image.new('RGB',(16,16))
for y in range(16):
    for x in range(16):
        w.putpixel((x,y),[(161,104,48),(218,163,86),(237,192,123),(188,132,65)][(x+2*(y//2))%4 if y%2 else (x+1)%4])
texture('wicker',w)

def box(tex,x,y,z,X,Y,Z):
    return dict(start=[x,y,z],end=[X,Y,Z],tex=tex)
def model(name,boxes):
    faces='down up north south east west'.split()
    textures={'particle':'#'+boxes[0]['tex']}
    elements=[]
    for b in boxes:
        t=b['tex']
        textures[t]=(NS if t in ['sugi_planks','hinoki_planks','noren','men_noren','women_noren','fuji_mural','bath_clock','wicker'] else 'minecraft')+':block/'+t
        fs={f:{'texture':'#'+t} for f in faces}
        if t in ['bath_clock','fuji_mural']:
            for f in ('north','south'):fs[f]['uv']=[0,0,16,16]
        if t.endswith('noren'):
            lo,hi=b['start'][0],b['end'][0]
            fs['north']['uv']=[16-hi,0,16-lo,16]
            fs['south']['uv']=[lo,0,hi,16]
        elements.append({'from':b['start'],'to':b['end'],'faces':fs})
    obj={'parent':'minecraft:block/block','textures':textures,'elements':elements}
    write(HERE/(name+'.model.json'),obj)
    write(A/'models/block'/(name+'.json'),obj)

S='sugi_planks'
H='hinoki_planks'
B='bamboo_block'
T='stripped_bamboo_block'
R='dark_oak_planks'
G='andesite'
P='polished_andesite'
items={}
def add(name,jp,en,recipe,boxes,count=1,active=None):
    items[name]=(jp,en,recipe,count)
    model(name,boxes)
    if active:model(name+'_open',active)
    variants={}
    for i,dir in enumerate(['north','east','south','west']):
        for op in ([False,True] if active else [False]):
            key='facing='+dir+(',open='+str(op).lower() if active else '')
            variants[key]={'model':NS+':block/'+name+('_open' if op else ''),'y':i*90}
    write(A/'blockstates'/(name+'.json'),{'variants':variants})
    write(A/'models/item'/(name+'.json'),{'parent':NS+':block/'+name})
    write(D/'loot_table/blocks'/(name+'.json'),{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':NS+':'+name}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
    ingredients=[{'tag':v[1:]} if v.startswith('#') else {'item':'minecraft:'+v} for v in recipe.split()]
    write(D/'recipe'/(name+'.json'),{'type':'minecraft:crafting_shapeless','category':'building','ingredients':ingredients,'result':{'id':NS+':'+name,'count':count}})

rail=box(R,0,14,14,16,16,16)
add('noren','湯のれん','Bathhouse Noren','blue_wool white_dye stick',[rail,box('noren',0,3,14,7.9,14,15),box('noren',8.1,3,14,16,14,15)],2,
    [rail,box('noren',0,4,13,5,14,14),box('noren',11,4,13,16,14,14)])
for name, jp, en, recipe, shades, glyph in [
    ('men_noren','男湯のれん',"Men's Bath Noren",'blue_wool white_dye blue_dye',
     ['#16324b','#204366','#204060','#265070'],
     ['111111111','100010001','111111111','100010001','111111111','000100000','111111111','000100001','001000001','110000110']),
    ('women_noren','女湯のれん',"Women's Bath Noren",'red_wool white_dye red_dye',
     ['#892837','#a63143','#9c2534','#b4424a'],
     ['000010000','000100000','000100000','111111111','001000100','010001000','011001000','000110000','001001100','110000011'])
]:
    panel=Image.new('RGB',(16,16))
    d=ImageDraw.Draw(panel)
    for x in range(16):
        d.line((x,0,x,15),shades[x%4])
    d.line((0,14,15,14),'#edd8b0')
    for y,row in enumerate(glyph,2):
        for x,bit in enumerate(row,3):
            if bit=='1':
                d.point((x,y),'#fff7da')
    texture(name,panel)
    add(name,jp,en,recipe,[rail,box(name,0,1,14,7.9,14,15),box(name,8.1,1,14,16,14,15)],2,
        [rail,box(name,0,2,13,5,14,14),box(name,11,2,13,16,14,14)])
add('bamboo_blind','すだれ','Bamboo Blind','bamboo bamboo string',[rail]+[box(T,0,i,14,16,i+1.45,15) for i in range(0,14,2)]+[box(R,x,0,14.5,x+.6,14,15.5) for x in (2,13)],2)
add('bamboo_fence','竹垣','Bamboo Screen','bamboo_block stick string',[box(B,i,0,13,i+1.95,16,15) for i in range(0,16,2)]+[box(R,0,i,12,16,i+1.5,16) for i in (3,12)],3)
add('stone_lantern','石灯籠','Stone Lantern','andesite andesite lantern',[box(G,3,0,3,13,2,13),box(P,6,2,6,10,6,10),box(G,3,6,3,13,7,13),box('shroomlight',5,7,5,11,12,11)]+[box(P,x,7,z,x+2,12,z+2) for x in(4,10) for z in(4,10)]+[box(G,1,12,1,15,13,15),box(P,3,13,3,13,14,13),box(G,6,14,6,10,16,10)])
add('duckboard','すのこ','Slatted Bath Mat','#minecraft:wooden_slabs stick stick',[box(S,x,0,0,x+2,1,16) for x in (2,12)]+[box(H,0,1,i,16,2,i+3.4) for i in range(0,16,4)],3)
add('bath_stool','風呂椅子','Bath Stool','#minecraft:wooden_slabs stick stick stick',[box(H,3,6,3,13,8,13),box(S,4,0,4,6,6,12),box(S,10,0,4,12,6,12),box(H,6,3,7,10,5,9)])
def vessel(a,b,texture):
    return [box(texture,a,0,a,16-a,1,16-a),box(texture,a,1,a,16-a,b,a+1),box(texture,a,1,15-a,16-a,b,16-a),box(texture,a,1,a+1,a+1,b,15-a),box(texture,15-a,1,a+1,16-a,b,15-a)]
add('wooden_tub','木桶','Wooden Wash Bucket','#minecraft:planks iron_nugget iron_nugget',vessel(3,7,H)+[box(R,2.9,2,2.9,13.1,2.8,13.1)])
add('dressing_basket','脱衣籠','Changing Basket','bamboo bamboo bamboo string string',vessel(1,8,'wicker'))
add('yumori_basket','湯守の採取籠','Yumori Collection Basket','bamboo bamboo iron_ingot string',vessel(1,8,'wicker')+[box(R,1,6,1,15,7,2),box(R,1,6,14,15,7,15),box('calcite',3,1,3,13,6,13),box('iron_block',5,6,4,11,7,6)])
add('fuji_mural','富士山の壁画','Mount Fuji Mural','painting blue_dye red_dye',[box(R,0,0,15,16,16,16),box('fuji_mural',0,0,14,16,16,15)])
add('bath_clock','浴場時計','Bathhouse Clock','clock #minecraft:planks',[box('bath_clock',3,3,14,13,13,16)])
add('bath_counter','番台','Bathhouse Counter','bell #minecraft:planks #minecraft:planks',[box(S,1,0,1,15,13,15),box(R,0,0,0,16,2,16),box(R,0,13,0,16,15,16),box(H,3,5,.75,13,10,1)])
base=[box(G,1,0,1,15,2,15),box(B,4,2,7,6,10,9),box(B,10,2,7,12,10,9),box(R,3,7,7,13,8,8)]
def arm(tipped):
    return [box(T,6,6+i*(1 if tipped else -1)+(0 if tipped else 3),1+i*3.5,10,9+i*(1 if tipped else -1)+(0 if tipped else 3),4.5+i*3.5) for i in range(4)]
add('shishi_odoshi','鹿威し','Deer Scarer','bamboo_block bamboo stone',[*base,*arm(False)],active=[*base,*arm(True)])
for tool in ['axe','pickaxe']:
    p=ROOT/'data/minecraft/tags/block/mineable'/(tool+'.json')
    tag=json.loads(p.read_text())
    for name in items:
        if (name=='stone_lantern')==(tool=='pickaxe') and NS+':'+name not in tag['values']:
            tag['values'].append(NS+':'+name)
    write(p,tag)
for index,lang in enumerate(['ja_jp','en_us']):
    p=A/'lang'/(lang+'.json')
    data=json.loads(p.read_text())
    for key,names in items.items():
        data['block.'+NS+'.'+key]=names[index]
    write(p,data)
write(HERE/'catalog.json',items)
