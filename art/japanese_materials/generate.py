"""Textures, models, block states, recipes, drops, tags and names of the Japanese materials.

Run from the repository root: python3 art/japanese_materials/generate.py (needs Pillow). The surfaces are in textures.py; the
furnishings that came earlier are in art/bath_furnishings.
"""
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parents[1] / 'tools'), str(HERE)]
import textures as T  # noqa: E402
from block_art import (ASSETS, NS, TURN, Art, Tile, box, disc, drops, grain, mirrored, moved, pal, rgb, shaped, shapeless, stonecut,  # noqa: E402
                       tag, translate, write)

art = Art(HERE)
names = {}
groups = {'axe': [], 'pickaxe': [], 'hoe': [], 'shovel': []}
bath_walls = []


def ref(name):
    return name if ':' in name else f'{NS}:block/{name}'


def add(name, japanese, english, tool=None, bath=False):
    names[name] = (japanese, english)
    if tool:
        groups[tool].append(name)
    if bath:
        bath_walls.append(name)


def state(name, variants):
    write(ASSETS / 'blockstates' / (name + '.json'), {'variants': variants})


def item(name, parent=None):
    write(ASSETS / 'models/item' / (name + '.json'), {'parent': ref(parent or name)})


def facing(name, variants=(('', ''),), base=0):
    """Block states of something that faces a way. variants: (state suffix, model suffix)."""
    out = {}
    for side, y in TURN.items():
        for key, suffix in variants:
            entry = {'model': ref(name + suffix)}
            if (y + base) % 360:
                entry['y'] = (y + base) % 360
            out[f'facing={side}' + (',' + key if key else '')] = entry
    state(name, out)


def view(scale, y=0, x=0):
    """How a model bigger or smaller than a block sits in a slot and in the hand."""
    return {'gui': {'rotation': [30, 225, 0], 'translation': [x, y, 0], 'scale': [scale] * 3},
            'fixed': {'translation': [0, y, 0], 'scale': [scale * .85] * 3},
            'ground': {'translation': [0, 2, 0], 'scale': [scale * .45] * 3},
            'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [scale * .6] * 3},
            'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [scale * .65] * 3},
            'firstperson_lefthand': {'rotation': [0, 225, 0], 'scale': [scale * .65] * 3}}


def cube(name, side=None, top=None, bottom=None):
    side = side or name
    textures = {'particle': ref(side), 'side': ref(side), 'top': ref(top or side), 'bottom': ref(bottom or top or side)}
    model = {'parent': 'minecraft:block/cube_all', 'textures': {'all': ref(side)}}
    if top:
        model = {'parent': 'minecraft:block/cube_bottom_top', 'textures': textures}
    write(ASSETS / 'models/block' / (name + '.json'), model)
    item(name)
    drops(name)


STAIR_Y = {'east': 0, 'south': 90, 'west': 180, 'north': 270}


def stair_states(name, lock):
    out = {}
    for side, turn in STAIR_Y.items():
        for half in ('bottom', 'top'):
            for shape in ('straight', 'inner_left', 'inner_right', 'outer_left', 'outer_right'):
                kind = shape.split('_')[0]
                y = turn + (90 if half == 'top' and shape.endswith('right') else 0) - (90 if half == 'bottom' and shape.endswith('left') else 0)
                entry = {'model': ref(name + ('' if kind == 'straight' else '_' + kind))}
                if half == 'top':
                    entry['x'] = 180
                if y % 360:
                    entry['y'] = y % 360
                if lock and len(entry) > 1:
                    entry['uvlock'] = True
                out[f'facing={side},half={half},shape={shape}'] = entry
    state(name, out)


def slab(name, base, japanese, english, tool, textures, bath=False):
    add(name, japanese, english, tool)
    for suffix, parent in (('', 'slab'), ('_top', 'slab_top')):
        write(ASSETS / 'models/block' / (name + suffix + '.json'), {'parent': 'minecraft:block/' + parent, 'textures': textures})
    state(name, {'type=bottom': {'model': ref(name)}, 'type=top': {'model': ref(name + '_top')}, 'type=double': {'model': ref(base)}})
    item(name)
    drops(name, type='double')
    shaped(name, 6, ['BBB'], B=f'{NS}:{base}')
    for kind in ('block', 'item'):
        tag(kind + '/slabs', [name])


def family(base, ja, en, tool, stem=None, side=None, top=None, stairs=True):
    """The stairs and the slab of a block."""
    stem = stem or base
    textures = {'side': ref(side or base), 'top': ref(top or side or base), 'bottom': ref(top or side or base)}
    name = stem + '_stairs'
    add(name, ja + 'の階段', en + ' Stairs', tool)
    for suffix, parent in (('', 'stairs'), ('_inner', 'inner_stairs'), ('_outer', 'outer_stairs')):
        write(ASSETS / 'models/block' / (name + suffix + '.json'), {'parent': 'minecraft:block/' + parent, 'textures': textures})
    stair_states(name, True)
    finish_stairs(name, base)
    slab(stem + '_slab', base, ja + 'のハーフブロック', en + ' Slab', tool, textures)
    if tool == 'pickaxe':
        stonecut(name, base, 1)
        stonecut(stem + '_slab', base, 2)


def finish_stairs(name, base):
    item(name)
    drops(name)
    shaped(name, 4, ['B  ', 'BB ', 'BBB'], B=f'{NS}:{base}')
    for kind in ('block', 'item'):
        tag(kind + '/stairs', [name])


# ---- Shared surfaces -------------------------------------------------------------------------------------------------------------------
art.texture('aged_wood', grain('aged', 1))
art.texture('aged_boards', T.boards('aged', 3))
art.texture('pale_wood', grain('hinoki', 2))
art.texture('black_lacquer', T.lacquer('lacquer'))
art.texture('red_lacquer', T.lacquer('vermilion'))
art.texture('brass', T.metal('brass', 1))
art.texture('old_steel', T.metal('steel', 3))
art.texture('washi', T.washi())
WOOD, BOARDS, PALE, BLACK, RED, BRASS, STEEL, PAPER = ('aged_wood', 'aged_boards', 'pale_wood', 'black_lacquer', 'red_lacquer', 'brass',
                                                    'old_steel', 'washi')


# ---- Sliding doors -------------------------------------------------------------------------------------------------------------------
art.texture('pattern_glass', T.pattern_glass())
for name, sheet in zip(('fusuma', 'pine_fusuma'), T.fusuma_sheet()):
    art.texture(name + '_top', sheet.crop(0, 0))
    art.texture(name + '_bottom', sheet.crop(0, 16))


def upright(x1, y1, z1, x2, y2, z2, tex=WOOD):
    return box(tex, x1, y1, z1, x2, y2, z2, along='y')


def rail(x1, y1, z1, x2, y2, z2, tex=WOOD):
    return box(tex, x1, y1, z1, x2, y2, z2, along='x')


def leaf(kind):
    """A door leaf two blocks high and two pixels thick around z = 0, with its grip on the side away from x = 0."""
    out = []
    if kind == 'shoji_door':
        out += [upright(0, 1, -1, 2, 31, 1), upright(14, 1, -1, 16, 31, 1), rail(2, 1, -1, 14, 3, 1), rail(2, 28, -1, 14, 31, 1)]
        out += [box(BOARDS, 2, 3, -.5, 14, 7, .5), rail(2, 7, -.9, 14, 8, .9), box(PAPER, 2, 8, -.35, 14, 28, .35)]
        out += [upright(x, 8, -.7, x + 1, 28, .7) for x in (5, 10)]
        out += [rail(2, y, -.8, 14, y + 1, .8) for y in (12, 17, 22)]
        out += [box(BLACK, 14.5, 13, -1.05, 15.5, 16, 1.05)]
    elif kind.endswith('fusuma'):
        out += [upright(0, 1, -1, 1, 31, 1, BLACK), upright(15, 1, -1, 16, 31, 1, BLACK), rail(1, 1, -1, 15, 2, 1, BLACK),
                rail(1, 30, -1, 15, 31, 1, BLACK)]
        out += [box(kind + '_bottom', 1, 2, -.7, 15, 16, .7, uv={f: (1, 0, 15, 14) for f in ('north', 'south')}),
                box(kind + '_top', 1, 16, -.7, 15, 30, .7, uv={f: (1, 2, 15, 16) for f in ('north', 'south')})]
        out += [box(BLACK, 11, 12, -.95, 14, 15, .95), box(BRASS, 12, 13, -1.1, 13, 14, 1.1)]
    elif kind == 'lattice_door':
        out += [upright(0, 1, -1, 2, 31, 1), upright(14, 1, -1, 16, 31, 1), rail(2, 1, -1, 14, 4, 1), rail(2, 29, -1, 14, 31, 1)]
        out += [upright(x, 4, -.8, x + 1, 29, .8) for x in (3.5, 5.5, 7.5, 9.5, 11.5)]
        out += [rail(2, y, -.5, 14, y + 1, .5) for y in (10, 22)]
        out += [box(BLACK, 14.5, 13, -1.05, 15.5, 16, 1.05)]
    else:
        out += [upright(0, 1, -1, 2, 31, 1), upright(14, 1, -1, 16, 31, 1), rail(2, 1, -1, 14, 3, 1), rail(2, 29, -1, 14, 31, 1)]
        out += [box(BOARDS, 2, 3, -.5, 14, 9, .5), rail(2, 9, -.9, 14, 10, .9), box('pattern_glass', 2, 10, -.3, 14, 29, .3)]
        out += [upright(7.5, 10, -.7, 8.5, 29, .7)] + [rail(2, y, -.7, 14, y + 1, .7) for y in (16, 23)]
        out += [box(BRASS, 14.5, 12, -1.1, 15.5, 16, 1.1)]
    return out


def halves(boxes):
    """Cuts a two block high model into its lower and upper block."""
    lower, upper = [], []
    for b in boxes:
        (x1, y1, z1), (x2, y2, z2) = b['a'], b['b']
        if y1 < 16:
            lower.append(dict(b, b=(x2, min(y2, 16), z2)))
        if y2 > 16:
            upper.append(moved_up(dict(b, a=(x1, max(y1, 16), z1))))
    return lower, upper


def moved_up(b):
    return dict(b, a=(b['a'][0], b['a'][1] - 16, b['a'][2]), b=(b['b'][0], b['b'][1] - 16, b['b'][2]))


def door(name, japanese, english):
    add(name, japanese, english, 'axe')
    render = 'translucent' if name == 'sliding_door' else 'cutout'
    whole = leaf(name)
    variants = {}
    for right in (False, True):
        for opened in (False, True):
            for rear in (False, True):
                boxes = mirrored(whole) if right else whole
                # An open leaf stands beside its frame, two pixels of it still showing.
                shift = (14 if right else -14) if opened else 0
                for half, part in zip(('lower', 'upper'), halves(boxes)):
                    track = [rail(0, 0, 5, 16, 1, 11)] if half == 'lower' else [rail(0, 15, 5, 16, 16, 11)]
                    # Shut leaves stand in one plane in the middle; only an open one moves into a groove beside it.
                    groove = opened and rear
                    depth = (10 if rear else 6) if opened else 8
                    model = f'{name}_{half}_{"right" if right else "left"}' + ('_open' if opened else '') + ('_rear' if groove else '')
                    art.model(model, track + moved(part, dx=shift, dz=depth), render, ao=not opened, keep=not (right or opened))
                    for side, y in TURN.items():
                        entry = {'model': ref(model)}
                        if y:
                            entry['y'] = y
                        variants[f'facing={side},half={half},hinge={"right" if right else "left"},open={str(opened).lower()},'
                                 f'rear={str(rear).lower()}'] = entry
    state(name, variants)
    art.model(name, moved(whole, dz=8), render, view(.42, -3.2), item=True)
    drops(name, half='lower')


door('shoji_door', '障子', 'Shoji Door')
door('fusuma', '襖', 'Fusuma')
door('pine_fusuma', '松の襖', 'Pine Fusuma')
door('lattice_door', '格子戸', 'Lattice Door')
door('sliding_door', '引き戸', 'Sliding Glass Door')
DOORS = ['shoji_door', 'fusuma', 'pine_fusuma', 'lattice_door', 'sliding_door']
shaped('shoji_door', 2, ['SPS', 'SPS', 'SPS'], S='stick', P='paper')
shaped('fusuma', 2, ['SPS', 'PBP', 'SPS'], S='stick', P='paper', B='blue_dye')
shapeless('pine_fusuma', 1, f'{NS}:fusuma', 'gold_nugget', 'green_dye')
shaped('lattice_door', 2, ['SLS', 'S S', 'SLS'], S='stick', L='#minecraft:planks')
shaped('sliding_door', 2, ['LGL', 'LGL', 'LLL'], L='#minecraft:planks', G='glass_pane')
for kind in ('block', 'item'):
    tag(kind + '/wooden_doors', DOORS)
tag('block/mob_interactable_doors', DOORS)


def panel(name, japanese, english, boxes):
    add(name, japanese, english, 'axe')
    art.model(name, boxes, 'cutout')
    facing(name)
    item(name)
    drops(name)


border = [upright(0, 0, 7, 1, 16, 9), upright(15, 0, 7, 16, 16, 9), rail(1, 0, 7, 15, 1, 9), rail(1, 15, 7, 15, 16, 9)]
panel('shoji_window', '障子窓', 'Shoji Window', border + [box(PAPER, 1, 1, 7.65, 15, 15, 8.35)]
      + [upright(x, 1, 7.3, x + 1, 15, 8.7) for x in (5, 10)] + [rail(1, y, 7.2, 15, y + 1, 8.8) for y in (5, 10)])
panel('lattice_window', '格子窓', 'Lattice Window', border + [upright(x, 1, 7.2, x + 1, 15, 8.8) for x in (2.5, 4.5, 6.5, 8.5, 10.5, 12.5)]
      + [rail(1, 7.5, 7.5, 15, 8.5, 8.5)])
shaped('shoji_window', 4, ['SSS', 'SPS', 'SSS'], S='stick', P='paper')
shaped('lattice_window', 4, ['SSS', 'S S', 'SSS'], S='stick')


# ---- Tatami --------------------------------------------------------------------------------------------------------------------------
art.texture('tatami_top', T.tatami_top(False))
art.texture('tatami_side', T.tatami_side())
art.texture('ryukyu_tatami_top', T.ryukyu_top(False))
art.texture('ryukyu_tatami_cross', T.ryukyu_top(True))
add('tatami', '畳', 'Tatami', 'hoe')
add('ryukyu_tatami', '琉球畳', 'Ryukyu Tatami', 'hoe')
cube('tatami', 'tatami_side', 'tatami_top', 'aged_boards')
# The folded end of the texture is at its south; "facing" is the side of the folded end.
facing('tatami', base=180)
cube('ryukyu_tatami', 'tatami_side', 'ryukyu_tatami_top', 'aged_boards')
cube('ryukyu_tatami_cross', 'tatami_side', 'ryukyu_tatami_cross', 'aged_boards')
for unused in (ASSETS / 'models/item/ryukyu_tatami_cross.json', ASSETS.parents[1] / f'data/{NS}/loot_table/blocks/ryukyu_tatami_cross.json'):
    unused.unlink()
state('ryukyu_tatami', {'crosswise=false': {'model': ref('ryukyu_tatami')}, 'crosswise=true': {'model': ref('ryukyu_tatami_cross')}})
shaped('tatami', 4, ['WWW', 'WWW', 'TBT'], W='wheat', T='string', B='blue_dye')
shaped('ryukyu_tatami', 4, ['WWW', 'WWW', 'TTT'], W='wheat', T='string')


# ---- Tiled roofs ---------------------------------------------------------------------------------------------------------------------
def roof(prefix, color, ja, en):
    tiles = prefix + 'roof_tiles'
    top, side, edge, end = (f'{color}_top', f'{color}_side', f'{color}_edge', f'{color}_round')
    art.texture(top, T.kawara_top(color))
    art.texture(side, T.kawara_side(color))
    art.texture(edge, T.kawara_edge(color))
    art.texture(end, T.round_end(color))
    art.texture(color + '_demon', T.demon(color))
    add(tiles, ja + '瓦屋根', en + 'Roof Tiles', 'pickaxe')
    cube(tiles, side, top, side)
    state(tiles, {'': {'model': ref(tiles)}})

    def body(x1, y1, z1, x2, y2, z2, along):
        """A block of bedded tiles whose upper face shows the courses running the way the roof falls."""
        lid = box(top, x1, y2 - .01, z1, x2, y2, z2, along=along, skip=('north', 'south', 'east', 'west', 'down'))
        return [box(side, x1, y1, z1, x2, y2, z2, skip=('up',)), lid]

    def roll(along, at, low, high, y, cap=True):
        """A round rib down the slope, and the round tile that closes it at the eave."""
        a = (low, y, at, high, y + 1, at + 3) if along == 'x' else (at, y, low, at + 3, y + 1, high)
        out = [box(top, *a, along=along)]
        if cap:
            c = (low - 1.2, y - 2, at, low, y + 1, at + 3) if along == 'x' else (at, y - 2, low - 1.2, at + 3, y + 1, low)
            out.append(box(side, *c, faces={'west' if along == 'x' else 'north': end}, uv={'west' if along == 'x' else 'north': (0, 0, 3, 3)}))
        return out

    def lip(along, low, a, b, y):
        c = (low - .8, y - 2, a, low, y, b) if along == 'x' else (a, y - 2, low - .8, b, y, low)
        return [box(edge, *c)]

    straight = body(0, 0, 0, 16, 8, 16, 'x') + body(8, 8, 0, 16, 16, 16, 'x')
    for low, y in ((0, 8), (8, 16)):
        straight += lip('x', low, 0, 16, y)
        for at in (3, 11):
            straight += roll('x', at, low, low + 8, y)
    corner = [box(top, -2, 8, 2.5, 10, 9.7, 5.5, along='x', turn=('y', -45, (4, 8, 4))),
              box(top, 6, 16, 10.5, 18, 17.7, 13.5, along='x', turn=('y', -45, (12, 16, 12)))]
    outer = body(0, 0, 0, 16, 8, 16, 'x') + body(8, 8, 8, 16, 16, 16, 'x') + corner
    outer += lip('x', 0, 0, 16, 8) + lip('z', 0, 0, 16, 8) + lip('x', 8, 8, 16, 16) + lip('z', 8, 8, 16, 16)
    outer += roll('x', 11, 0, 8, 8) + roll('z', 11, 0, 8, 8)
    inner = body(0, 0, 0, 16, 8, 16, 'x') + body(8, 8, 0, 16, 16, 16, 'x') + body(0, 8, 8, 8, 16, 16, 'z')
    inner += lip('x', 8, 0, 8, 16) + lip('z', 8, 0, 8, 16)
    inner += roll('x', 3, 8, 16, 16) + roll('z', 3, 8, 16, 16)
    valley = [box(edge, 6, 16, 11, 18, 16.6, 13, along='x', turn=('y', -45, (12, 16, 12)))]
    stairs = prefix + 'roof_tile_stairs'
    add(stairs, ja + '瓦屋根の階段', en + 'Roof Tile Stairs', 'pickaxe')
    art.model(stairs, straight)
    art.model(stairs + '_outer', outer)
    art.model(stairs + '_inner', inner + valley)
    stair_states(stairs, False)
    finish_stairs(stairs, tiles)
    slab(prefix + 'roof_tile_slab', tiles, ja + '瓦屋根のハーフブロック', en + 'Roof Tile Slab', 'pickaxe',
         {'side': ref(side), 'top': ref(top), 'bottom': ref(side)})

    ridge = lambda z1: [box(side, 3, 0, z1, 13, 2, 16), box(side, 4, 2, z1, 12, 4, 16), box(top, 5, 4, z1, 11, 7, 16, uv={'up': (2, 0, 8, 16 - z1)}),  # noqa: E731
                        box(top, 6, 7, z1, 10, 8, 16, uv={'up': (2, 0, 6, 16 - z1)}), box(side, 4.6, 4, 11, 11.4, 7.4, 13)]
    name = prefix + 'ridge_tile'
    add(name, ja + '棟瓦', en + 'Ridge Tile', 'pickaxe')
    art.model(name, ridge(0))
    state(name, {'axis=z': {'model': ref(name)}, 'axis=x': {'model': ref(name), 'y': 90}})
    item(name)
    drops(name)
    name = prefix + 'onigawara'
    face = color + '_demon'
    add(name, ja + '鬼瓦', en + 'Onigawara', 'pickaxe')
    art.model(name, ridge(4) + [box(face, 1, 0, 1, 15, 11, 4), box(face, 3, 11, 1.5, 13, 14, 4), box(face, 2, 11, 2, 4, 16, 4),
                                box(face, 12, 11, 2, 14, 16, 4), box(face, 6, 5, 0, 10, 8, 1), box(face, 3, 9, .4, 7, 10, 1), box(face, 9, 9, .4, 13, 10, 1),
                                box(face, 2, 2.5, .5, 14, 3.5, 1), box(side, 0, 0, .5, 16, 1.5, 4.5)])
    facing(name)
    item(name)
    drops(name)
    full = f'{NS}:{tiles}'
    if prefix:
        shaped(tiles, 8, ['TTT', 'TDT', 'TTT'], T=f'{NS}:roof_tiles', D='red_dye' if prefix == 'red_' else 'green_dye')
    else:
        shaped(tiles, 8, ['BBB', 'BCB', 'BBB'], B='brick', C='#minecraft:coals')
    shaped(prefix + 'ridge_tile', 4, [' T ', 'TTT'], T=full)
    shaped(prefix + 'onigawara', 2, ['T T', 'TTT'], T=full)
    stonecut(stairs, tiles, 1)
    stonecut(prefix + 'roof_tile_slab', tiles, 2)
    stonecut(prefix + 'ridge_tile', tiles, 1)
    stonecut(prefix + 'onigawara', tiles, 1)


roof('', 'kawara', '', '')
roof('red_', 'red_kawara', '赤', 'Red ')
roof('green_', 'green_kawara', '緑釉', 'Green ')


# ---- Walls ---------------------------------------------------------------------------------------------------------------------------
def solid(name, tile, ja, en, tool, stem=None, bath=False, steps=True):
    art.texture(name, tile)
    add(name, ja, en, tool, bath)
    cube(name)
    state(name, {'': {'model': ref(name)}})
    if steps:
        family(name, ja, en, tool, stem)


solid('shikkui', T.plaster(), '漆喰', 'Shikkui Plaster', 'pickaxe')
solid('namako_wall', T.namako(), 'なまこ壁', 'Namako Wall', 'pickaxe', steps=False)
solid('yakisugi', T.yakisugi(), '焼杉板', 'Yakisugi Boards', 'axe')
shapeless('shikkui', 8, 'clay_ball', 'clay_ball', 'sand', 'sand', 'bone_meal', 'bone_meal', 'wheat')
shaped('namako_wall', 9, ['PKP', 'KPK', 'PKP'], P=f'{NS}:shikkui', K=f'{NS}:roof_tiles')
shaped('yakisugi', 8, ['SSS', 'SCS', 'SSS'], S=f'{NS}:sugi_planks', C='#minecraft:coals')


# ---- Lamps and umbrellas ---------------------------------------------------------------------------------------------------------------
def chochin(name, tile, ja, en, dye):
    art.texture(name, tile)
    add(name, ja, en)

    def body(up):
        glow = dict(light=12)
        return moved([box(name, 3, 4, 3, 13, 11, 13, **glow), box(name, 4, 2, 4, 12, 4, 12, **glow), box(name, 4, 11, 4, 12, 13, 12, **glow),
                      box(BLACK, 5, 1, 5, 11, 2, 11), box(BLACK, 5, 13, 5, 11, 14, 11)], dy=up)

    art.model(name + '_ceiling', body(0) + [box(BLACK, 7.5, 14, 7.5, 8.5, 16, 8.5)])
    art.model(name + '_floor', body(1) + [box(BLACK, 4, 0, 4, 12, 1, 12), box(BLACK, 7, 1, 7, 9, 2, 9), box(BRASS, 6.5, 15, 7.5, 9.5, 15.6, 8.5)])
    art.model(name + '_wall', body(0) + [box(BLACK, 7.5, 14, 7.5, 8.5, 15, 16), box(BLACK, 6.5, 12, 15, 9.5, 16, 16), box(BLACK, 7.5, 12, 14, 8.5, 14, 15)])
    facing(name, [(f'mount={m}', '_' + m) for m in ('ceiling', 'floor', 'wall')])
    item(name, name + '_ceiling')
    drops(name)
    shaped(name, 2, ['PDP', 'PTP', 'PSP'], P='paper', D=dye, T='torch', S='stick')


chochin('red_chochin', T.lantern(('6d1f1e', '8e2b27', 'b03a30', 'cb5140', 'de6f56'), 'f6e6c4', 'yu'), '赤提灯', 'Red Paper Lantern', 'red_dye')
chochin('white_chochin', T.lantern('washi', '8e2b27', 'bath'), '白提灯', 'White Paper Lantern', 'black_dye')

art.texture('andon_paper', T.andon_paper())
add('andon', '行灯', 'Andon Lamp', 'axe')
andon = [box(BLACK, 2, 0, 2, 14, 1, 14), box('andon_paper', 4, 2, 4, 12, 13, 12, light=13)]
andon += [box(WOOD, x, 1, z, x + 1, 14, z + 1, along='y') for x in (3, 12) for z in (3, 12)]
for y in (1, 13):
    andon += [rail(4, y, z, 12, y + 1, z + 1) for z in (3, 12)] + [box(WOOD, x, y, 4, x + 1, y + 1, 12, along='z') for x in (3, 12)]
andon += [rail(4, 8.5, z, 12, 9, z + .5) for z in (3.5, 12)] + [box(WOOD, x, 8.5, 4, x + .5, 9, 12, along='z') for x in (3.5, 12)]
andon += [box(BLACK, 3, 14, 7.5, 4, 16, 8.5), box(BLACK, 12, 14, 7.5, 13, 16, 8.5), box(BLACK, 4, 15, 7.5, 12, 16, 8.5)]
art.model('andon', andon)
state('andon', {'': {'model': ref('andon')}})
item('andon')
drops('andon')
shaped('andon', 2, ['SPS', 'PTP', 'SSS'], S='stick', P='paper', T='torch')


def wagasa(name, palette, ring, ja, en, dye):
    art.texture(name, T.umbrella(palette, ring))
    add(name, ja, en, 'axe')
    boxes = [box(PALE, 7.5, 1, 7.5, 8.5, 31, 8.5, along='y'), box(BLACK, 7, 12, 7, 9, 14, 9), box(BLACK, 5, 0, 5, 11, 1, 11), box(BLACK, 6.5, 1, 6.5, 9.5, 3, 9.5)]
    for radius, low, high in ((16, 24, 25.2), (13, 25.2, 26.6), (10, 26.6, 28), (6, 28, 29.4), (3, 29.4, 30.6)):
        boxes += disc(name, radius, low, high, span=32)
    # Bamboo ribs under the paper, from the runner on the pole to the rim.
    boxes += [box(PALE, 0, 23, 7.5, 16, 24, 8.5, along='x'), box(PALE, 7.5, 23, 0, 8.5, 24, 16, along='z'), box(BLACK, 6.5, 22, 6.5, 9.5, 24, 9.5),
              box(BLACK, 7, 30.6, 7, 9, 32, 9)]
    art.model(name, boxes, ao=False)
    art.model(name, boxes, display=view(.36, -2.8), item=True)
    state(name, {'': {'model': ref(name)}})
    drops(name)
    shaped(name, 1, ['PPP', 'PDP', ' S '], P='paper', D=dye, S='stick')


wagasa('red_wagasa', 'vermilion', False, '赤い和傘', 'Red Paper Umbrella', 'red_dye')
wagasa('indigo_wagasa', 'indigo', True, '蛇の目傘', 'Bullseye Paper Umbrella', 'blue_dye')


# ---- Room furniture ------------------------------------------------------------------------------------------------------------------
CUSHIONS = {
    'crimson': ('vermilion', '紅の座布団', 'Crimson Zabuton', 'red_wool'), 'indigo': ('indigo', '藍の座布団', 'Indigo Zabuton', 'blue_wool'),
    'mustard': (('6d4f1f', '8a6728', 'a98235', 'c29c4b', 'd8b96c', 'e9d196'), '芥子の座布団', 'Mustard Zabuton', 'yellow_wool'),
    'moss': (('2d3b26', '3f5033', '556a43', '6d8357', '899e70', 'a9ba8d'), '苔色の座布団', 'Moss Zabuton', 'green_wool')}
for color, (palette, ja, en, wool) in CUSHIONS.items():
    name = color + '_zabuton'
    art.texture(name, T.zabuton(palette))
    add(name, ja, en)
    tassels = [box(PAPER, x, .5, z, x + 1, 1.5, z + 1) for x in (.5, 14.5) for z in (.5, 14.5)]
    art.model(name, [box(name, 1, 0, 1, 15, 2, 15), box(name, 2, 2, 2, 14, 3, 14)] + tassels)
    facing(name)
    item(name)
    drops(name)
    shapeless(name, 1, wool, 'string', 'feather')


def table_top():
    """A round table top: rubbed grain inside a worn, darker rim."""
    t = Tile(w=32, h=32)
    wood = grain('aged', 77, h=32)
    more = grain('aged', 78, h=32)
    c = pal('aged')
    for y in range(32):
        for x in range(32):
            r = ((x - 15.5) ** 2 + (y - 15.5) ** 2) ** .5
            t[x, y] = c[5] if 8 < r < 9 else c[2] if r >= 9 else (wood if x < 16 else more)[x % 16, y]
    return t


art.texture('chabudai_top', table_top())
add('chabudai', 'ちゃぶ台', 'Chabudai', 'axe')
table = disc('chabudai_top', 10, 7, 8.5, span=32) + disc('chabudai_top', 7, 5.5, 7, span=32)
table += [box(WOOD, x, 0, z, x + 2, 5.5, z + 2, along='y') for x in (3, 11) for z in (3, 11)]
table += [box(WOOD, 5, 2, 7.5, 11, 3, 8.5, along='x')]
table[-1:] = [rail(5, 3, z, 11, 4, z + 1) for z in (3.5, 11.5)]
art.model('chabudai', table, ao=False)
art.model('chabudai', table, display=view(.6, 1), item=True)
facing('chabudai')
drops('chabudai')
shaped('chabudai', 1, ['LLL', 'S S'], L='#minecraft:planks', S='stick')

art.texture('futon_quilt', T.quilt())
art.texture('futon_cotton', T.cotton())
add('futon', '布団', 'Futon')
Q, C = 'futon_quilt', 'futon_cotton'
foot = [box(C, .5, 0, 0, 15.5, 3, 15.5), box(Q, 0, 3, 0, 16, 7, 15), box(Q, 1, 7, 0, 15, 8, 14), box(Q, 0, 1, 0, .5, 3, 15), box(Q, 15.5, 1, 0, 16, 3, 15)]
head = [box(C, .5, 0, .5, 15.5, 3, 16), box(Q, 0, 3, 10, 16, 7, 16), box(Q, 1, 7, 11, 15, 8, 16), box(C, 0, 3, 7, 16, 7, 10), box(C, 1, 7, 7.5, 15, 8, 11),
        box(Q, 0, 1, 10, .5, 3, 16), box(Q, 15.5, 1, 10, 16, 3, 16), box(C, 4, 3, 1.5, 12, 6, 6), box('indigo_zabuton', 3.4, 3.2, 2, 4.4, 5.8, 5.5),
        box('indigo_zabuton', 11.6, 3.2, 2, 12.6, 5.8, 5.5)]
art.model('futon_foot', foot)
art.model('futon_head', head)


def mound(tex, z1, z2, short=(0, 0)):
    """The quilt over a sleeper, a step narrower at each height. short: how much sooner the two upper steps end."""
    return [box(tex, 0, 3, z1, 16, 8.5, z2), box(tex, 1, 8.5, z1, 15, 9.5, z2 - short[0]), box(tex, 3, 9.5, z1, 13, 10.5, z2 - short[1])]


# While someone sleeps the quilt rises over the body, the turned-down edge lies under the chin and the pillow is pressed flat.
# The sleeper is drawn 5 pixels lower than on a bed (client/FutonSleep), so change the two together.
foot_occupied = mound(Q, 0, 16, short=(.5, 3)) + [box(C, .5, 0, 0, 15.5, 3, 15.5), box(Q, 0, 1, 0, .5, 3, 15), box(Q, 15.5, 1, 0, 16, 3, 15)]
head_occupied = [box(C, .5, 0, .5, 15.5, 3, 16)] + mound(C, 9.5, 12) + mound(Q, 12, 16) + [
    box(Q, 0, 1, 10, .5, 3, 16), box(Q, 15.5, 1, 10, 16, 3, 16), box(C, 4, 3, 1.5, 12, 4.5, 6), box('indigo_zabuton', 3.4, 3.2, 2, 4.4, 4.3, 5.5),
    box('indigo_zabuton', 11.6, 3.2, 2, 12.6, 4.3, 5.5)]
art.model('futon_foot_occupied', foot_occupied)
art.model('futon_head_occupied', head_occupied)
art.model('futon', moved(head, dz=-8) + moved(foot, dz=8), display=view(.45, 1), item=True)
facing('futon', [(f'occupied={occupied},part={part}', f'_{part}{suffix}') for part in ('foot', 'head')
                 for occupied, suffix in (('false', ''), ('true', '_occupied'))])
drops('futon', part='head')
shaped('futon', 1, ['RRR', 'WWW'], R='red_wool', W='white_wool')
tag('block/beds', ['futon'])
tag('item/beds', ['futon'])


# ---- Bath tiles ----------------------------------------------------------------------------------------------------------------------
WHITE = ('b9bdb4', 'cfd2c8', 'e2e4da', 'eef0e7', 'f9faf3')
solid('hexagon_tile', T.hexagon(WHITE, ('1b2b4b', '253c63', '33507c', '4b6b97', '7391b3'), '9a9c93'), '六角形タイル', 'Hexagon Tile', 'pickaxe', bath=True)
solid('aqua_hexagon_tile', T.hexagon(('6f9da0', '86b1b2', '9fc5c3', 'b7d6d2', 'd3e8e3'), WHITE, '8a9b98'), '水色の六角形タイル', 'Aqua Hexagon Tile', 'pickaxe', bath=True)
solid('rose_hexagon_tile', T.hexagon(('b98583', 'cb9b97', 'dbb2ab', 'e8c8bf', 'f3ddd4'), ('6b2a30', '82383c', '984a4a', 'ae605c', 'c67d78'), 'a39389'),
      '桃色の六角形タイル', 'Rose Hexagon Tile', 'pickaxe', bath=True)
MILK = ('e4e6da', 'f6f7ee', 'bcc1b6')
solid('mosaic_tile', T.mosaic((('2f5f8a', '4f86ad', '214767'), ('6fa3b8', '97c4d0', '4f8199'), MILK, ('3f7f86', '66a5a6', '2b5c64')), 'aeb2a8', 5),
      'モザイクタイル', 'Mosaic Tile', 'pickaxe', bath=True)
solid('green_mosaic_tile', T.mosaic((('4c7a5b', '729d7b', '355a43'), ('8fae8b', 'b3cba9', '6d8c6b'), MILK, ('b3a45c', 'd0c37f', '8d7f40')), 'adb0a2', 8),
      '緑のモザイクタイル', 'Green Mosaic Tile', 'pickaxe', bath=True)
solid('rose_mosaic_tile', T.mosaic((('a4524d', 'c4766b', '7d3a39'), ('d3a08e', 'e8c3b2', 'ad7c6d'), MILK, ('7d6257', '9d8072', '5d463e')), 'b3aa9d', 11),
      '小豆色のモザイクタイル', 'Rose Mosaic Tile', 'pickaxe', bath=True)
for name, dye in (('hexagon_tile', 'blue_dye'), ('aqua_hexagon_tile', 'light_blue_dye'), ('rose_hexagon_tile', 'pink_dye')):
    shaped(name, 8, ['TTT', 'TDT', 'TTT'], T='white_terracotta', D=dye)
for name, dye in (('mosaic_tile', 'cyan_dye'), ('green_mosaic_tile', 'lime_dye'), ('rose_mosaic_tile', 'orange_dye')):
    shaped(name, 8, ['TTT', 'TDT', 'TTT'], T='white_terracotta', D=dye)


# ---- Stone ---------------------------------------------------------------------------------------------------------------------------
solid('mikage_stone', T.granite(30), '御影石', 'Mikage Granite', 'pickaxe', bath=True)
solid('polished_mikage_stone', T.polished_granite(), '磨かれた御影石', 'Polished Mikage Granite', 'pickaxe', bath=True)
solid('river_stones', T.rounded_stones(5, 8, T.RIVER, '474b48', '55663f'), '丸石の岩材', 'Rounded River Stones', 'pickaxe', 'river_stone', bath=True)
shaped('mikage_stone', 4, ['DG', 'GD'], D='diorite', G='granite')
shaped('polished_mikage_stone', 4, ['MM', 'MM'], M=f'{NS}:mikage_stone')
stonecut('polished_mikage_stone', 'mikage_stone', 1)
shaped('river_stones', 4, ['CG', 'GC'], C='cobblestone', G='gravel')


def rim_side():
    t = T.granite(33)
    c = pal(('6b6c70', 'dddad6', 'c3c1bf'))
    smooth = T.granite(31, 1)
    for x in range(16):
        for y in range(5):
            t[x, y] = smooth[x, y]
        t[x, 0] = c[1]
        t[x, 1] = c[2] if x % 5 else c[1]
        t[x, 5] = c[0]
    return t


def rim_top():
    t = T.granite(31, 1)
    c = pal(('9b9b9d', 'e4e1dd'))
    for i in range(1, 15):
        t[i, 1] = t[1, i] = c[1]
        t[i, 14] = t[14, i] = c[0]
    return t


art.texture('natural_stone_top', T.rounded_stones(17, 7, T.FLAT, '5f5b51'))
art.texture('natural_stone_side', T.stacked_stone())
art.texture('mikage_rim_top', rim_top())
art.texture('mikage_rim_side', rim_side())
for name, side, top, ja, en in (('natural_stone_bath_rim', 'natural_stone_side', 'natural_stone_top', '天然石の浴槽縁', 'Natural Stone Bath Rim'),
                                ('mikage_bath_rim', 'mikage_rim_side', 'mikage_rim_top', '御影石の浴槽縁', 'Mikage Granite Bath Rim')):
    add(name, ja, en, 'pickaxe', True)
    cube(name, side, top, 'mikage_stone' if 'mikage' in name else side)
    state(name, {'': {'model': ref(name)}})
shaped('natural_stone_bath_rim', 6, ['SCS', 'CSC'], S='stone', C='cobblestone')
shaped('mikage_bath_rim', 6, ['PPP', 'MMM'], P=f'{NS}:polished_mikage_stone', M=f'{NS}:mikage_stone')


def rock(top):
    """One weathered boulder: broad planes of light, a rough grain, and moss where rain lies. No near-black lines: they look like cracks."""
    t = Tile(w=16)
    c = pal(('3d4242', '525857', '676d6a', '7c817c', '939790', 'abada4'))
    import random
    rng = random.Random(9 if top else 4)
    for y in range(16):
        for x in range(16):
            plane = 4 if top else (4 if (x + y) % 23 < 7 else 3 if (x * 2 + y) % 19 < 11 else 2)
            t[x, y] = c[max(1, plane - (1 if rng.random() < .22 else 0) - (1 if not top and y > 11 else 0))]
    moss = pal(('4b5d35', '55683b', '6f8349', '8c9c5c'))
    for x, y, w, h in ((1, 1, 4, 3), (9, 9, 5, 3), (12, 2, 3, 2)) if top else ((0, 0, 5, 2), (9, 0, 4, 1), (13, 0, 3, 3)):
        for j in range(h):
            for i in range(w):
                if rng.random() < .85:
                    t[x + i, y + j] = moss[rng.choice((1, 2, 2, 3)) if j < h - 1 else 0]
    return t


art.texture('boulder_side', rock(False))
art.texture('boulder_top', rock(True))
add('bath_boulder', '露天風呂の岩', 'Open-Air Bath Boulder', 'pickaxe', True)
R = dict(faces={'up': 'boulder_top'})
art.model('bath_boulder', [box('boulder_side', 0, 0, 0, 16, 13, 16, **R), box('boulder_side', 1, 13, 2, 14, 16, 15, **R),
                           box('boulder_side', 2, 16, 4, 10, 19, 13, **R), box('boulder_side', 10, 16, 7, 14, 17.5, 14, **R),
                           box('boulder_side', -1, 1, 3, 0, 9, 12), box('boulder_side', 16, 0, 5, 17, 8, 14), box('boulder_side', 4, 0, -1, 13, 7, 0),
                           box('boulder_side', 2, 2, 16, 11, 10, 17)])
facing('bath_boulder')
item('bath_boulder')
drops('bath_boulder')
shapeless('bath_boulder', 2, f'{NS}:river_stones', f'{NS}:river_stones', 'mossy_cobblestone')


# ---- Washing place and changing room ---------------------------------------------------------------------------------------------------
def hung(name, boxes, ja, en, tool, variants=(('', ''),), render=None, forward=7):
    """Something fixed to the wall behind it. Its item stands in the middle of the slot."""
    add(name, ja, en, tool)
    facing(name, variants)
    art.model(name, boxes, render)
    art.model(name, moved(boxes, dz=-forward), render, item=True)
    drops(name)


art.texture('wash_mirror', T.mirror())
hung('wash_mirror', [box('wash_mirror', 0, 0, 15, 16, 16, 16, uv={'north': (0, 0, 16, 16)}), box(STEEL, 0, 0, 12, 16, 1, 15, along='x')],
     '洗い場の鏡', 'Washing Place Mirror', 'pickaxe')
shapeless('wash_mirror', 2, 'glass_pane', 'iron_ingot', '#minecraft:planks')

art.texture('faucet_stream', T.water_stream())
art.texture('hot_mark', Tile('b34538').rect(5, 5, 10, 10, 'e9dfc4'))
art.texture('cold_mark', Tile('33507c').rect(5, 5, 10, 10, 'e9dfc4'))
faucet = [box(STEEL, 2, 8, 15, 14, 12, 16, along='x'), box(STEEL, 3, 9, 13, 13, 11, 15, along='x'), box(STEEL, 7, 9.5, 8, 9, 11, 13, along='z'),
          box(BRASS, 7, 8, 8, 9, 9.5, 10)]
for x, mark in ((3, 'hot_mark'), (11, 'cold_mark')):
    faucet += [box(STEEL, x + .5, 9.5, 12, x + 1.5, 10.5, 13), box(BRASS, x, 9, 11, x + 2, 11, 12, faces={'north': mark}, uv={'north': (3, 3, 13, 13)}),
               box(BRASS, x - .7, 9.6, 11.2, x + 2.7, 10.4, 11.8), box(BRASS, x + .6, 8.3, 11.2, x + 1.4, 11.7, 11.8)]
hung('wash_faucet', faucet, '固定式蛇口', 'Fixed Bath Faucet', 'pickaxe', [('open=false', ''), ('open=true', '_open')], forward=4)
art.model('wash_faucet_open', faucet + [box('faucet_stream', 7.4, 0, 8.4, 8.6, 8, 9.6)], 'translucent')
shapeless('wash_faucet', 2, 'copper_ingot', 'iron_ingot', 'red_dye', 'blue_dye')

art.texture('locker_enamel', T.enamel())
for name, front, side, ja, en in (('clothes_locker', T.locker_front, 'locker_enamel', '脱衣所のロッカー', 'Changing Room Locker'),
                                  ('shoe_locker', T.shoe_front, WOOD, '靴箱', 'Shoe Locker')):
    for opened in (False, True):
        art.texture(name + ('_open' if opened else '_front'), front(opened))
        write(ASSETS / 'models/block' / (name + ('_open' if opened else '') + '.json'), {
            'parent': 'minecraft:block/orientable', 'textures': {'top': ref(side), 'side': ref(side), 'front': ref(name + ('_open' if opened else '_front'))}})
    add(name, ja, en, 'pickaxe' if name == 'clothes_locker' else 'axe')
    facing(name, [('open=false', ''), ('open=true', '_open')])
    item(name)
    drops(name)
shaped('clothes_locker', 1, ['IGI', 'ICI'], I='iron_ingot', G='green_dye', C='chest')
shaped('shoe_locker', 1, ['LTL', 'LCL'], L='#minecraft:planks', T='stick', C='chest')


# ---- Signs -------------------------------------------------------------------------------------------------------------------------
def sign(name, rows, size, ja, en):
    low, high = 8 - size / 2, 8 + size / 2
    whole = {'north': (0, 0, 16, 16)}
    for on in (True, False):
        suffix = '' if on else '_off'
        panel, mark = T.onsen_sign(rows, size, on)
        art.texture(f'{name}_panel{suffix}', panel)
        art.texture(f'{name}_mark{suffix}', mark)
        glow = 13 if on else 0
        boxes = [box(WOOD, low, low, 13.5, high, high, 16, uv={f: (0, 0, 16, 2.5) for f in ('up', 'down', 'west', 'east')}, skip=('north',)),
                 box(f'{name}_panel{suffix}', low, low, 13.5, high, high, 14, uv=whole, skip=('up', 'down', 'west', 'east', 'south'), light=glow),
                 box(f'{name}_mark{suffix}', low, low, 13, high, high, 13.4, uv=whole, skip=('up', 'down', 'west', 'east', 'south'), light=glow)]
        art.model(name + suffix, boxes, 'cutout', ao=False)
        if on:
            art.model(name, moved(boxes, dz=-6), 'cutout', view(.36 if size == 32 else .625), item=True)
    add(name, ja, en, 'axe')
    facing(name, [('lit=true', ''), ('lit=false', '_off')])
    drops(name)


sign('onsen_sign', T.onsen_mark(), 16, '温泉マークの看板', 'Onsen Sign')
sign('large_onsen_sign', T.big_onsen_mark(), 32, '大きな温泉マークの看板', 'Large Onsen Sign')
shaped('onsen_sign', 1, ['SRS', 'PLP', 'SSS'], S='stick', R='red_dye', P='paper', L='glowstone_dust')
shaped('large_onsen_sign', 1, ['NN', 'NN'], N=f'{NS}:onsen_sign')

for tool, blocks in groups.items():
    if blocks:
        tag('block/mineable/' + tool, blocks)
tag('block/bath_walls', bath_walls, NS)
translate(names)
write(HERE / 'catalog.json', {name: list(pair) for name, pair in names.items()})
print(len(names), 'blocks')
