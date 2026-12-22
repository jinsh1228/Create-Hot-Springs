"""Seeded, 16 px mineral crust and sinter throat."""
from pathlib import Path
from PIL import Image
import random

here = Path(__file__).parent
out = here.parents[1]/'src/main/resources/assets/japanese_hot_springs/textures/block'
rng = random.Random(692)
for top in (True, False):
    img = Image.new('RGB', (16,16))
    for x in range(16):
        for y in range(16):
            d = ((x-7.5)**2+(y-7.5)**2)**.5 + rng.uniform(-.65,.65) if top else 8-y*.12+rng.uniform(-.7,.7)
            palette = ['#142025','#28434a','#596455','#987349','#c99b51','#e3d092','#eee4ca','#dad0bb','#aca698','#77746b']
            img.putpixel((x,y),tuple(bytes.fromhex(palette[min(9,int(d))][1:])))
    for path in (here,out):
        img.save(path/('geyser_top.png' if top else 'geyser.png'))
