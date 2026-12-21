"""Build with Python + Pillow and the local Minecraft 1.21.1 client jar."""
import json
import random
import re
import sys
import zipfile
from pathlib import Path
from PIL import Image, ImageDraw

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
mod = 'create_hot_springs'
jar = zipfile.ZipFile(sys.argv[1])


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + '\n')


def template(path, species, target=None):
    # Follow the vanilla blockstate rotations, drops, and recipe conventions.
    raw = jar.read(path).decode()
    raw = re.sub(r'minecraft:((?:block/)?(?:stripped_)?)spruce_(?!foliage_placer)', mod + r':\1' + species + '_', raw)
    obj = json.loads(raw)
    dest = target or path.replace('/minecraft/', '/' + mod + '/').replace('spruce_', species + '_')
    if '/models/block/' in path and path.endswith(('sapling.json', 'leaves.json')):
        obj['render_type'] = 'minecraft:cutout_mipped' if 'leaves' in path else 'minecraft:cutout'
    if '/configured_feature/' in dest:
        tree = obj['config']
        crown = tree['foliage_placer']
        # Preserve a clear trunk below the crown and make cedar taller and narrower.
        tree['trunk_placer'].update(base_height=8 if species == 'sugi' else 6, height_rand_a=1, height_rand_b=0)
        if species == 'sugi':
            crown.update(radius=2, offset=1, trunk_height=2)
        else:
            crown.update(radius=2, height=5)
    write(root / dest, obj)
    if "/models/block/" in path:
        write(here / "models" / Path(dest).name, obj)


def timber(species, flower, tree):
    for block in ['spruce_' + s for s in ('log','wood','stairs','slab','planks','sapling','leaves')] + ['stripped_spruce_log','stripped_spruce_wood']:
        for folder in ('assets/minecraft/blockstates/', 'assets/minecraft/models/item/', 'data/minecraft/loot_table/blocks/'):
            template(folder + block + '.json', species)
        recipe = 'data/minecraft/recipe/' + block + '.json'
        if recipe in jar.namelist():
            template(recipe, species)
        for suffix in ('', '_horizontal', '_inner', '_outer', '_top'):
            model = 'assets/minecraft/models/block/' + block + suffix + '.json'
            if model in jar.namelist():
                template(model, species)
    data = 'data/' + mod + '/'
    template('data/minecraft/worldgen/configured_feature/' + tree + '.json', species,
             data + 'worldgen/configured_feature/' + species + '.json')
    name = mod + ':' + species
    write(root / (data + 'recipe/' + species + '_sapling.json'), {
        'type':'minecraft:crafting_shapeless', 'ingredients':[{'item':'minecraft:spruce_sapling'}, {'item':'minecraft:' + flower}],
        'result':{'id':name + '_sapling'}})
    for kind in ('block','item'):
        write(root / (data + 'tags/' + kind + '/' + species + '_logs.json'),
              {'values':[mod + ':' + prefix + species + '_' + part for prefix in ('','stripped_') for part in ('log','wood')]})


for kind in ('block','item'):
    for tag, suffix in [('planks','planks'), ('wooden_stairs','stairs'), ('wooden_slabs','slab'),
                        ('leaves','leaves'), ('saplings','sapling'), ('logs_that_burn','logs')]:
        prefix = ('#' if suffix == 'logs' else '') + mod + ':'
        write(root / ('data/minecraft/tags/' + kind + '/' + tag + '.json'),
              {'values':[prefix + species + '_' + suffix for species in ('sugi','hinoki')]})


timber('sugi', 'poppy', 'spruce')
timber('hinoki', 'dandelion', 'pine')


def textures(species, wood, bark, leaf):
    rng = random.Random(species)
    wood, bark, leaf = [['#' + c for c in p.split()] for p in (wood, bark, leaf)]
    image = Image.new('RGBA', (16,16))
    pen = ImageDraw.Draw(image)

    def save(name):
        for folder in (here, root / 'assets' / mod / 'textures/block'):
            folder.mkdir(exist_ok=True, parents=True)
            image.save(folder / (name + '.png'))
        image.paste((0,0,0,0), (0,0,16,16))

    for stripped in (False, True):
        name = ('stripped_' if stripped else '') + species + '_log'
        palette = wood if stripped else bark
        for x in range(16):
            base = rng.choice([2,3,3,4] if stripped else [0,1,2,2,3,4])
            for y in range(16):
                if rng.random() < .2:
                    base = max(int(stripped), min(5,base + rng.choice([-1,1])))
                pen.point((x,y),palette[base])
        save(name)
        for y in range(16):
            for x in range(16):
                dx, dy = abs(x-7), abs(y-8)
                ring = int(max(dx,dy) + .23*min(dx,dy))
                i = [1,3,2,4,3,4,3,5,4,5][ring]
                if not stripped and min(x,y,15-x,15-y) < 1:
                    color = rng.choice(bark[1:4])
                else:
                    color = wood[min(5,i + (rng.random()<.13))]
                pen.point((x,y),color)
        save(name + '_top')
    for row in range(4):
        y = row*4
        for j in range(4):
            base = [5,3,3,1][j]
            for x in range(16):
                if x == 0 or rng.random() < .31:
                    shade = max(0,min(5,base+rng.choice([-1,0,0,1])))
                pen.point((x,y+j),wood[shade])
        joint = (3,12,6,15)[row]
        pen.line((joint,y,joint,y+2),wood[1])
        pen.point((joint-1,y+1),wood[4])
    save(species + '_planks')
    for y in range(16):
        for x in range(16):
            if rng.random() > .18:
                pen.point((x,y),rng.choice(leaf[:3]))
    for _ in range(22):
        x,y = rng.randrange(16),rng.randrange(16)
        pen.line((x-1,y+1,x+1,y-1),rng.choice(leaf[2:]))
    save(species + '_leaves')
    pen.rectangle((7,6,8,15),bark[2])
    pen.line((8,8,8,15),bark[4])
    for y,w in [(11,6),(8,5),(5,3),(2,1)]:
        for x in range(-w,w+1):
            h = y + (abs(x)//2 if species == 'sugi' else abs(x)//4)
            pen.line((7+x,h,7+x,h-2),rng.choice(leaf[0:3]))
            pen.point((7+x,h-2),rng.choice(leaf[3:]))
    save(species + '_sapling')


textures('sugi', '804027 9f5034 bb6946 cc8056 d88d60 eba877',
         '3c211b 522d22 653825 79432c 8c5539 a06743', '142f2e 1b4036 275345 396955 58845c')
textures('hinoki', 'ae7846 c38e59 dda96c e9bf83 f2ce93 ffe3b0',
         '4c3626 614632 775539 886443 a27d55 b4936a', '21392a 314c30 3c6039 538047 779d59')
