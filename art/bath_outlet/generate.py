"""Rebuild the stone, rock and wooden bath outlets: block model, blockstate, item model, recipe, drop and mining tag.

The stone outlets use vanilla polished stones and need Create; the rock outlet uses the boulder textures of art/japanese_materials and does not.
The wood, the end grain of the cedar log and the boards of the box come from tools/generate_textures.py.
"""
import json
from pathlib import Path

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
assets = root / 'assets/japanese_hot_springs'
data = root / 'data/japanese_hot_springs'
MOD = 'japanese_hot_springs'
model = f'{MOD}:block/bath_outlet'


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def box(a, b, name):
    return {'name': name, 'from': a, 'to': b, 'faces': {f: {'texture': '#stone'} for f in ('north', 'east', 'south', 'west', 'up', 'down')}}


# Running north (the water leaves through the north face): a roof slab over the back half and a back wall; two cheeks that step down toward
# the front like the sloped sides of a stone yuguchi; a floor with a raised step that the water pours over. Keep in step with NozzleBlock.Kind.OUTLET.
ELEMENTS = [
    box([0, 0, 12], [16, 11, 16], 'back'),
    box([0, 11, 5], [16, 16, 16], 'roof'),
    box([0, 0, 6], [3, 11, 12], 'cheek_left_high'),
    box([0, 0, 2], [3, 7, 6], 'cheek_left_mid'),
    box([0, 0, 0], [3, 3, 2], 'cheek_left_low'),
    box([13, 0, 6], [16, 11, 12], 'cheek_right_high'),
    box([13, 0, 2], [16, 7, 6], 'cheek_right_mid'),
    box([13, 0, 0], [16, 3, 2], 'cheek_right_low'),
    box([3, 0, 0], [13, 2, 12], 'floor'),
    box([3, 2, 6], [13, 3, 12], 'step'),
]

def turned(a, b, name, texture='#stone'):
    """A box laid along the cut corner's face, turned 45 degrees about the middle of that face, which is at x 13, z 3 for the north-east cut."""
    e = box(a, b, name)
    for face in e['faces'].values():
        face['texture'] = texture
        # Explicit texture coordinates: the automatic ones would run past the texture where a piece reaches beyond x 16.
        face['uv'] = [3, 3, 11, 11]
    e['rotation'] = {'angle': -45, 'axis': 'y', 'origin': [13, 8, 3]}
    return e


# The corner outlet (湯口B), cut at its north-east corner: the water leaves to the north-east, so its two back faces are the south and west ones.
# The body is two boxes, with a slab along the 45-degree cut face made of a post each side, a sill, a lintel and the shoulders of an arch round the
# mouth (5 px wide, 7 px tall), with a dark recess behind it. Keep in step with NozzleBlock.Kind.CORNER.
face_z = 3
depth = 4.24
CORNER_ELEMENTS = [
    box([0, 0, 0], [10, 16, 16], 'body_west'),
    box([10, 0, 6], [16, 16, 16], 'body_east'),
    turned([8.76, 0, face_z], [10.5, 16, face_z + depth], 'post_left'),
    turned([15.5, 0, face_z], [17.24, 16, face_z + depth], 'post_right'),
    turned([10.5, 0, face_z], [15.5, 3, face_z + depth], 'sill'),
    turned([10.5, 10, face_z], [15.5, 16, face_z + depth], 'lintel'),
    turned([10.5, 9, face_z], [11.5, 10, face_z + depth], 'shoulder_left'),
    turned([14.5, 9, face_z], [15.5, 10, face_z + depth], 'shoulder_right'),
    turned([10.5, 3, face_z + 2.4], [15.5, 9, face_z + depth], 'recess', '#dark'),
]

STONES = ['andesite', 'granite', 'diorite']
loot = data / 'loot_table/blocks'
tag = root / 'data/minecraft/tags/block/mineable/pickaxe.json'
tags = json.loads(tag.read_text(encoding='utf-8'))
for corner in (False, True):
    for stone in STONES:
        base = 'corner_bath_outlet' if corner else 'bath_outlet'
        name = base if stone == 'andesite' else f'{stone}_{base}'
        texture = f'minecraft:block/polished_{stone}'
        textures = {'stone': texture, 'particle': texture}
        if corner:
            textures['dark'] = 'minecraft:block/polished_blackstone'
        block = {'credit': 'Japanese Hot Springs', 'textures': textures, 'elements': CORNER_ELEMENTS if corner else ELEMENTS}
        write(assets / f'models/block/{name}.json', block)
        write(assets / f'blockstates/{name}.json', {'variants': {
            'facing=' + k: ({'model': f'{MOD}:block/{name}', 'y': y} if y else {'model': f'{MOD}:block/{name}'})
            for k, y in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()}})
        write(assets / f'models/item/{name}.json', {'parent': f'{MOD}:block/{name}', 'display': {'gui': {'rotation': [30, 225, 0], 'scale': [.8, .8, .8], 'translation': [0, -1, 0]}}})
        # Needs Create: its pipes are the only way to feed it.
        write(data / f'recipe/{name}.json', {
            'neoforge:conditions': [{'type': 'neoforge:mod_loaded', 'modid': 'create'}],
            'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['PC', 'PP'] if corner else ['PCP', 'PPP'],
            'key': {'P': {'item': f'minecraft:polished_{stone}'}, 'C': {'item': 'minecraft:copper_ingot'}},
            'result': {'id': f'{MOD}:{name}', 'count': 1}})
        (loot / f'{name}.json').write_text((loot / 'bath_drain.json').read_text(encoding='utf-8').replace('bath_drain', name), encoding='utf-8')
        if f'{MOD}:{name}' not in tags['values']:
            tags['values'].append(f'{MOD}:{name}')


def rock(a, b, name, turn=None, faces=('north', 'east', 'south', 'west', 'up', 'down')):
    """A weathered stone, mossy on top. A turned stone leans a little, so that the heap does not read as masonry."""
    e = {'name': name, 'from': a, 'to': b, 'faces': {f: {'texture': '#top' if f == 'up' else '#side'} for f in faces}}
    if turn:
        axis, angle = turn
        e['rotation'] = {'angle': angle, 'axis': axis, 'origin': [(p + q) / 2 for p, q in zip(a, b)]}
        for f, face in e['faces'].items():
            w, h = {'x': (2, 1), 'y': (0, 2), 'z': (0, 1)}[{'north': 'z', 'south': 'z', 'east': 'x', 'west': 'x', 'up': 'y', 'down': 'y'}[f]]
            face['uv'] = [0, 0, min(16, b[w] - a[w]), min(16, b[h] - a[h])]
    return e


# The rock outlet, running north: two boulders with a cleft between them, a capstone over it and a flat lip that the water runs out over.
# Keep in step with NozzleBlock.Kind.ROCK.
ROCK_ELEMENTS = [
    rock([5, 0, 9], [11, 14, 16], 'back'),
    rock([0, 0, 3], [5, 10, 16], 'left'),
    rock([11, 0, 1], [16, 12, 16], 'right'),
    rock([2, 8, 5], [14, 13, 16], 'cap'),
    rock([4, 13, 8], [12, 16, 15], 'top', ('y', 22.5)),
    rock([4, 0, 0], [12, 4, 9], 'lip'),
    rock([-.5, 0, .5], [4, 5, 5], 'foot_left', ('y', -22.5)),
    rock([0, 9, 7], [5, 12, 14], 'shoulder_left', ('z', 22.5)),
    rock([12, 11, 4], [16, 14, 11], 'shoulder_right', ('y', -22.5)),
    rock([12, 0, -.5], [15.5, 3.5, 3], 'foot_right', ('y', 45)),
    {'name': 'cleft', 'from': [5, 4, 8.9], 'to': [11, 8, 9], 'faces': {'north': {'texture': '#dark', 'uv': [2, 2, 8, 6]}}},
]
textures = {'side': f'{MOD}:block/boulder_side', 'top': f'{MOD}:block/boulder_top', 'dark': 'minecraft:block/polished_deepslate',
            'particle': f'{MOD}:block/boulder_side'}
name = 'rock_bath_outlet'
write(assets / f'models/block/{name}.json', {'credit': 'Japanese Hot Springs', 'textures': textures, 'elements': ROCK_ELEMENTS})
write(assets / f'blockstates/{name}.json', {'variants': {
    'facing=' + k: ({'model': f'{MOD}:block/{name}', 'y': y} if y else {'model': f'{MOD}:block/{name}'})
    for k, y in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()}})
write(assets / f'models/item/{name}.json', {'parent': f'{MOD}:block/{name}', 'display': {'gui': {'rotation': [30, 225, 0], 'scale': [.62, .62, .62]}}})
write(data / f'recipe/{name}.json', {
    'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['RC', 'RR'],
    'key': {'R': {'item': f'{MOD}:bath_boulder'}, 'C': {'item': 'minecraft:copper_ingot'}},
    'result': {'id': f'{MOD}:{name}', 'count': 1}})
(loot / f'{name}.json').write_text((loot / 'bath_drain.json').read_text(encoding='utf-8').replace('bath_drain', name), encoding='utf-8')
if f'{MOD}:{name}' not in tags['values']:
    tags['values'].append(f'{MOD}:{name}')
write(here / 'rock_bath_outlet.model.json', {'credit': 'Japanese Hot Springs', 'textures': textures, 'elements': ROCK_ELEMENTS})
write(tag, tags)
write(here / 'bath_outlet.model.json', {'credit': 'Japanese Hot Springs', 'elements': ELEMENTS})


def timber(name, a, b, material, ends=None, top=None):
    part = box(a, b, name)
    for side, face in part['faces'].items():
        face['texture'] = '#' + (ends if ends and side in ('north', 'south') else material)
        if top and side == 'up':
            face['texture'] = '#' + top
        if ends and side in ('up', 'down') and not top:
            face['rotation'] = 90
    return part


def board(parts, name, a, b, *textures):
    parts.append(timber(name + '_left', a, b, *textures))
    parts.append(timber(name + '_right', [16 - b[0], *a[1:]], [16 - a[0], *b[1:]], *textures))


def wooden(name, elements, materials, ingredient, pattern):
    textures = {key: f'{MOD}:block/{value}' for key, value in materials.items()}
    textures['particle'] = textures['wood']
    for texture in materials.values():
        png = f'{texture}.png'
        (here / png).write_bytes((assets / 'textures/block' / png).read_bytes())
    block = {'credit': 'Japanese Hot Springs', 'textures': textures, 'elements': elements}
    write(here / f'{name}.model.json', block)
    write(assets / f'models/block/{name}.json', block)
    write(assets / f'blockstates/{name}.json', {'variants': {
        'facing=' + k: ({'model': f'{MOD}:block/{name}', 'y': y} if y else {'model': f'{MOD}:block/{name}'})
        for k, y in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()}})
    write(assets / f'models/item/{name}.json', {'parent': f'{MOD}:block/{name}', 'display': {'gui': {'rotation': [30, 225, 0], 'translation': [0, 2, 0], 'scale': [.65, .65, .65]}}})
    write(data / f'recipe/{name}.json', {
        'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern,
        'key': {'W': {'item': f'{MOD}:{ingredient}'}, 'C': {'item': 'minecraft:copper_ingot'}},
        'result': {'id': f'{MOD}:{name}', 'count': 1}})
    (loot / f'{name}.json').write_text((loot / 'bath_drain.json').read_text(encoding='utf-8').replace('bath_drain', name), encoding='utf-8')
    if f'{MOD}:{name}' not in tags['values']:
        tags['values'].append(f'{MOD}:{name}')


tag = root / 'data/minecraft/tags/block/mineable/axe.json'
tags = json.loads(tag.read_text(encoding='utf-8'))
masu = [
    timber('plinth', [1, 0, 2], [15, 2, 16], 'cedar'),
    timber('bottom', [0, 2, 2], [16, 4, 16], 'wood'),
    timber('lip', [3, 2, 0], [13, 4, 2], 'wood'),
    timber('sill', [4, 4, 0], [12, 5, 4], 'heart'),
    timber('lintel', [0, 10, 14], [16, 16, 16], 'cedar'),
]
board(masu, 'side', [0, 4, 2], [2, 10, 14], 'wood', 'end', 'heart')
board(masu, 'front', [2, 4, 2], [4, 10, 4], 'wood', None, 'heart')
board(masu, 'back', [0, 4, 14], [3, 10, 16], 'cedar')
board(masu, 'cheek', [3, 4, 0], [4, 7, 2], 'heart')
for h in (4, 8):
    board(masu, f'tenon_{h}', [0, h, 1.75], [2, h + 1, 2], 'wood')
board(masu, 'pin', [2, 8, 1.75], [3, 9, 2], 'copper')
wooden('hinoki_masu', masu, {'wood': 'masu_boards', 'heart': 'stripped_hinoki_log', 'end': 'stripped_hinoki_log_top',
                             'cedar': 'spout_cedar', 'copper': 'copper_hoop'}, 'hinoki_planks', ['W W', 'WCW'])

log = [
    timber('foot', [4, 0, 0], [12, 1, 16], 'wood', 'end'),
    timber('lower', [2, 1, 0], [14, 3, 16], 'wood', 'end'),
    timber('bed', [1, 3, 0], [15, 4, 16], 'wood', 'end', 'heart'),
    timber('collar', [0, 12, 14], [16, 16, 16], 'wood'),
]
board(log, 'flank', [0, 4, 0], [4, 10, 16], 'wood', 'end', 'heart')
board(log, 'shoulder', [1, 10, 0], [4, 12, 16], 'wood', 'end', 'heart')
board(log, 'rim', [2, 12, 0], [4, 13, 14], 'wood', 'end', 'heart')
board(log, 'hollow', [4, 4, 0], [5, 7, 16], 'heart', 'end', 'heart')
board(log, 'band', [-.25, 4, 10], [0, 10, 12], 'copper')
board(log, 'clasp', [2, 13, 10], [4, 13.25, 12], 'copper')
board(log, 'strap', [.75, 10, 10], [1, 12, 12], 'copper')
board(log, 'cap', [1.75, 12, 10], [2, 13, 12], 'copper')
wooden('log_spout', log, {'wood': 'spout_cedar', 'heart': 'stripped_sugi_log', 'end': 'spout_end', 'copper': 'copper_hoop'},
       'sugi_log', ['CW', ' W'])
write(tag, tags)
