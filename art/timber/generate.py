"""Build with Python + Pillow and the local Minecraft 1.21.1 client jar."""
import json
import re
import sys
import zipfile
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'tools'))
from roughness import roughen  # noqa: E402

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
mod = 'japanese_hot_springs'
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


# Each digit is a pigment, dark to light. Grain runs across the rows.
PLANKS = """
3333444443333223
4433322333443334
3322223343334443
1111011112111111
4455544443333444
3333443222344453
4443333334444334
1111111111101111
3334433333444333
3222333433332222
3333344432223333
1211111011111111
4443333344445554
3333445443333443
4433333334443334
1111111112111111
"""
FIBRE = """
3344443333344433
3333333443333333
2223333333322222
3333222222233333
4444333333344444
3444554444443333
3333444444333333
2223333333322222
3322223332233333
4433322123344444
3444332234444333
3334443333344433
2223333444333332
3332223333322233
4443333334444444
3333334444333333
"""
BARK = """
1112222111111011
3444333223333333
3344454333444433
3222333433322223
1101112222111101
3332221111223333
4444333333444444
3334554444333333
2223333333222112
1011112222110111
2333321111233332
3334443333344443
4322333455443334
1111223333222211
2333311111233322
3444443333344433
"""
END = """
3333444333444333
3444444444444443
3422222222222243
3424444444444243
3424333333334243
3424322222234243
3424324444234243
3424324114234243
3424324114234243
3424324444234243
3424322222234243
3424333333334243
3424444444444243
3422222222222243
3444444444444443
3344433344433333
"""


def timber_tiles(species, wood, bark):
    dest = root / 'assets' / mod / 'textures/block'
    dest.mkdir(exist_ok=True, parents=True)
    wood, bark = [[tuple(bytes.fromhex(c)) for c in palette.split()] for palette in (wood, bark)]
    hinoki = species == 'hinoki'

    def tile(name, grid, palette, vertical=False, rim=False):
        image = Image.new('RGB', (16, 16))
        rows = grid.split()
        assert len(rows) == 16 and all(len(row) == 16 for row in rows)
        for y in range(16):
            for x in range(16):
                u, v = (y, x) if vertical else (x, y)
                if hinoki:
                    u = 15 - u
                    v = (v + (5 if vertical else 8)) % 16 if grid != END else 15 - v
                shade = int(rows[v][u])
                if rim and min(x, y, 15-x, 15-y) == 0:
                    color = bark[int(BARK.split()[v][u])]
                else:
                    color = palette[shade]
                image.putpixel((x, y), color)
        for folder in (here, dest):
            roughen(image, name).save(folder / (name + '.png'))

    tile(species + '_planks', PLANKS, wood)
    log = species + '_log'
    tile(log, BARK, bark, vertical=True)
    tile('stripped_' + log, FIBRE, wood, vertical=True)
    tile(log + '_top', END, wood, rim=True)
    tile('stripped_' + log + '_top', END, wood)
    # The foliage and sapling PNGs in art/timber are independent source art.
    for suffix in ('_leaves.png', '_sapling.png'):
        name = species + suffix
        (dest / name).write_bytes((here / name).read_bytes())


timber_tiles('sugi', '855438 935f43 a97351 b67f5c be8864 c8916c',
             '432d25 50362a 604133 704d3c 7e5944 89634b')
timber_tiles('hinoki', 'aa875a b59467 caa878 d6b788 dec092 e6ca9d',
             '4b3829 594431 6b5139 7a5e43 876b4b 927957')
