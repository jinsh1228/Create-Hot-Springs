"""Generate 16px enamel, drilled metal and a mud splash icon, plus the two valve positions."""
from pathlib import Path
from PIL import Image, ImageDraw
import json

here = Path(__file__).resolve().parent
assets = here.parents[1] / 'src/main/resources/assets/japanese_hot_springs'

def save(im, folder, name):
    im.save(here / (name+'.png'))
    im.save(assets / 'textures' / folder / (name+'.png'))

def model(path, data):
    (assets / (path+'.json')).write_text(json.dumps(data, indent=2)+'\n')

metal = Image.new('RGB',(16,16))
for x in range(16):
    for y in range(16):
        v = [107,147,184,197,210,169,142,128][x%8] + (x*5+y*7)%11
        metal.putpixel((x,y),(v-12,v,v+5))
save(metal,'block','shower')
plate = Image.new('RGB',(16,16),'#8a9a9c')
draw = ImageDraw.Draw(plate)
for x in range(2,15,3):
    for y in range(2,15,3):
        draw.point((x,y),'#303d49')
        draw.point((x,y+1),'#ccdada')
save(plate,'block','shower_face')
mud = Image.new('RGBA',(16,16))
d = ImageDraw.Draw(mud)
d.polygon([(2,12),(1,9),(4,10),(5,6),(7,9),(11,5),(11,10),(14,9),(12,13),(8,14),(4,14)],'#563931')
d.polygon([(3,12),(6,9),(8,10),(10,8),(10,11),(12,11),(7,13)],'#ad7950')
for x,y in [(3,4),(7,2),(13,6),(6,11)]:
    d.rectangle((x,y,x+1,y+1),'#d4a774')
    d.point((x,y+1),'#966443')
save(mud,'mob_effect','muddy')
variants={}
for opened in (False,True):
    name='shower_on' if opened else 'shower'
    parts=[]
    def box(a,b,t='metal',spray=False):
        parts.append({'from':a,'to':b,'faces':{f:{'texture':'#face' if spray and f=='down' else '#'+t,'uv':[0,0,16,16]} for f in ['up','down','north','east','south','west']}})
    box([5,0,15],[11,15,16])
    box([7,3,13],[9,14,15],'copper')
    box([7,13,7],[9,15,14])
    box([6,11,6],[10,13,10],'copper')
    box([3,9,3],[13,11,13],'metal',True)
    box([6,1,11],[10,5,15])
    box([7,0,10],[9,6,11],'copper') if opened else box([5,2,10],[11,4,11],'copper')
    model('models/block/'+name,{'parent':'minecraft:block/block','textures':{'particle':'#metal','metal':'japanese_hot_springs:block/shower','face':'japanese_hot_springs:block/shower_face','copper':'minecraft:block/copper_block'},'elements':parts})
    for i,side in enumerate(['north','east','south','west']):
        variants[f'facing={side},open={str(opened).lower()}']={'model':'japanese_hot_springs:block/'+name,'y':90*i}
model('blockstates/shower',{'variants':variants})
model('models/item/shower',{'parent':'japanese_hot_springs:block/shower'})
