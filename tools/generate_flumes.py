#!/usr/bin/env python3
"""Generate the flow devices and their art records from pixel geometry."""
import json
from pathlib import Path
import struct
import zlib

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / 'src/main/resources'
MOD = 'create_hot_springs'
ASSETS = RES / 'assets' / MOD
DATA = RES / 'data' / MOD
ART = ROOT / 'art'
DIRECTIONS = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
TEXTURES = {
    'wood': 'stripped_spruce_log', 'end': 'stripped_spruce_log_top',
    'planks': 'spruce_planks', 'bark': 'spruce_log', 'iron': 'iron_block', 'dark': 'polished_blackstone',
    'copper': 'copper_block', 'cut': 'cut_copper', 'brick': 'bricks',
    'fire': 'furnace_front', 'fire_on': 'furnace_front_on',
}


# The woods a flume is built from: vanilla texture names (planks, stripped log side, stripped log end, unstripped log side), the planks and slab
# items of the recipe, and the flat colours of the art previews. Spruce is the original flume and keeps the plain ids; the others are prefixed
# (birch_flume ...). The last texture is the inlay (arrows, straps, lid battens): the log's bark, except for acacia, whose grey bark would read as
# metal, so it takes the brown end grain. Keep the list in step with FlumeWood.java.
WOODS = {
    'spruce': ('spruce_planks', 'stripped_spruce_log', 'stripped_spruce_log_top', 'spruce_log', None),
    'oak': ('oak_planks', 'stripped_oak_log', 'stripped_oak_log_top', 'oak_log',
            ((162, 130, 78), (177, 144, 86), (189, 152, 90), (109, 85, 50))),
    'birch': ('birch_planks', 'stripped_birch_log', 'stripped_birch_log_top', 'birch_log',
              ((192, 175, 121), (196, 176, 118), (205, 186, 128), (215, 213, 205))),
    'jungle': ('jungle_planks', 'stripped_jungle_log', 'stripped_jungle_log_top', 'jungle_log',
               ((160, 115, 81), (171, 132, 84), (181, 139, 89), (85, 67, 25))),
    'acacia': ('acacia_planks', 'stripped_acacia_log', 'stripped_acacia_log_top', 'acacia_log_top',
               ((168, 90, 50), (166, 91, 51), (176, 98, 56), (150, 88, 55))),
    'dark_oak': ('dark_oak_planks', 'stripped_dark_oak_log', 'stripped_dark_oak_log_top', 'dark_oak_log',
                 ((66, 43, 20), (65, 44, 23), (74, 52, 28), (60, 46, 26))),
    'mangrove': ('mangrove_planks', 'stripped_mangrove_log', 'stripped_mangrove_log_top', 'mangrove_log',
                 ((117, 54, 48), (119, 54, 53), (128, 62, 58), (84, 66, 36))),
    'cherry': ('cherry_planks', 'stripped_cherry_log', 'stripped_cherry_log_top', 'cherry_log',
               ((226, 178, 172), (215, 145, 148), (222, 160, 160), (54, 33, 44))),
    'bamboo': ('bamboo_planks', 'stripped_bamboo_block', 'stripped_bamboo_block_top', 'bamboo_block',
               ((194, 173, 80), (193, 173, 80), (200, 181, 95), (119, 144, 23))),
    'crimson': ('crimson_planks', 'stripped_crimson_stem', 'stripped_crimson_stem_top', 'crimson_stem',
                ((101, 48, 70), (137, 57, 90), (147, 66, 100), (92, 25, 29))),
    'warped': ('warped_planks', 'stripped_warped_stem', 'stripped_warped_stem_top', 'warped_stem',
               ((43, 104, 99), (58, 142, 140), (68, 152, 150), (53, 43, 64))),
}


def block_name(wood, device):
    return device if wood == 'spruce' else f'{wood}_{device}'


def dump(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def box(elements, start, end, material, **faces):
    textures = {direction: {'texture': '#' + faces.get(direction, material)}
                for direction in ('north', 'south', 'west', 'east', 'up', 'down')}
    elements.append({'from': list(start), 'to': list(end), 'faces': textures})
    return elements[-1]


def arrow(elements, direction):
    # Eight pixels of unstripped log are inlaid to point toward each outlet; leave the junction clear.
    pixels = [(7, 4), (8, 4), (6, 5), (9, 5), (7, 5), (8, 5), (7, 6), (8, 6)]
    for x, z in pixels:
        if direction == 'west':
            x, z = z, 15 - x
        elif direction == 'east':
            x, z = 15 - z, x
        box(elements, (x, 2, z), (x + 1, 2.0625, z + 1), 'bark')


OPENINGS = ('open_front', 'open_back', 'incoming_left', 'incoming_right')


def flume(mask):
    elements = []
    # A square floor and four solid corner posts give every mouth the same
    # ten-pixel clear width, including at a bend or four-way junction.
    box(elements, (0, 0, 0), (16, 2, 16), 'planks')
    for x in (0, 13):
        for z in (0, 13):
            box(elements, (x, 2, z), (x + 3, 9, z + 3), 'wood', up='end')
    for bit, (start, end) in enumerate((
            ((3, 2, 0), (13, 9, 3)), ((3, 2, 13), (13, 9, 16)),
            ((0, 2, 3), (3, 9, 13)), ((13, 2, 3), (16, 9, 13)))):
        if not mask & (1 << bit):
            box(elements, start, end, 'wood', up='end')
    return elements


def arrows(branch):
    elements = []
    for direction, enabled in (
            ('north', branch != 4), ('west', branch in (1, 3, 4)),
            ('east', branch in (2, 3, 4))):
        if enabled:
            arrow(elements, direction)
    return elements


def slope(rise, base, mask, stepped=False):
    """A slope's flat model, at its low end. The game lifts it into a ramp by shearing its vertices (SlopeModel.java), so the ramp is exact
    and smooth and the model keeps a handful of elements. With stepped=True the incline is cut into one-pixel treads instead: that is only the
    shape of the art preview, which cannot shear."""
    elements = []
    # Two straps of unstripped log wrap the walls, a pixel from each end. An end that is not open gets a one-pixel board across it.
    spans = [(i, i + 1) for i in range(16)] if stepped else [(0, 1), (1, 2), (2, 14), (14, 15), (15, 16)]
    for z0, z1 in spans:
        y = base + z0 * rise / 15 if stepped else base
        strap = z0 in (1, 14)
        pieces = [(0, 3, 2, 9, 'wood'), (13, 16, 2, 9, 'wood')]
        if stepped:
            pieces.append((0, 16, 0, 2, 'planks'))
        if (z0 == 0 and not mask & 1) or (z1 == 16 and not mask & 2):
            pieces.append((3, 13, 2, 9, 'wood'))
        for x0, x1, bottom, top, texture in pieces:
            if bottom and strap:
                texture = 'bark'
            part = box(elements, (x0, y + bottom, z0), (x1, y + top, z1), texture)
            for face in ('north', 'south'):
                part['faces'][face]['uv'] = [x0, 16 - top, x1, 16 - bottom]
            for face in ('east', 'west'):
                part['faces'][face]['uv'] = [z0, 16 - top, z1, 16 - bottom]
    if not stepped:
        box(elements, (0, base, 0), (16, base + 2, 16), 'planks')
    return elements


def gate(opening):
    elements = []
    # A simple wooden stop board spanning a short open trough.
    box(elements, (0, 0, 0), (16, 2, 16), 'planks')
    for x in (0, 14):
        box(elements, (x, 2, 0), (x + 2, 8, 9), 'wood', up='end')
        box(elements, (x, 2, 9), (x + 2, 16, 16), 'wood', up='end')
    lower = 2 + opening * 2
    board = box(elements, (2, lower, 9), (14, lower + 14, 11), 'planks', up='end')
    for face in ('north', 'south'):
        board['faces'][face]['uv'] = [2, 2, 14, 16]
    for face in ('east', 'west'):
        board['faces'][face]['uv'] = [9, 2, 11, 16]
    return elements


def heater(lit):
    elements = []
    box(elements, (0, 0, 0), (16, 1, 16), 'dark')
    box(elements, (0, 1, 0.25), (16, 6, 16), 'brick')
    panel = box(elements, (3, 1, 0), (13, 6, 0.25), 'dark', north='fire_on' if lit else 'fire')
    panel['faces']['north']['uv'] = [3, 9, 13, 14]
    box(elements, (1, 6, 1), (15, 7, 15), 'dark')
    box(elements, (3, 7, 2), (13, 8, 14), 'cut')
    box(elements, (2, 8, 3), (14, 12, 13), 'copper')
    box(elements, (3, 12, 3), (13, 13, 13), 'cut')
    for z in (4, 11):
        box(elements, (1.75, 8, z), (2, 12, z + 1), 'iron')
        box(elements, (14, 8, z), (14.25, 12, z + 1), 'iron')
        box(elements, (2, 12, z), (14, 12.25, z + 1), 'iron')
    for z0, z1 in ((1, 3), (13, 15)):
        box(elements, (6, 7, z0), (10, 10, z1), 'cut')
    for z0, z1 in ((0, 1), (15, 16)):
        for x0, y0, x1, y1 in ((5, 6, 11, 7), (5, 10, 11, 11),
                                (5, 7, 6, 10), (10, 7, 11, 10)):
            box(elements, (x0, y0, z0), (x1, y1, z1), 'iron')
        face_z = z0 + .5
        box(elements, (6, 7, face_z), (10, 10, face_z + .125), 'dark')
    # Outlet direction marker and a chimney with a genuinely open square mouth.
    box(elements, (7, 11, 0), (9, 11.25, 1), 'copper')
    box(elements, (10, 13, 9), (14, 14, 13), 'dark')
    for start, end in [((10, 14, 9), (11, 16, 13)), ((13, 14, 9), (14, 16, 13)),
                       ((11, 14, 9), (13, 16, 10)), ((11, 14, 12), (13, 16, 13))]:
        box(elements, start, end, 'iron')
    return elements


def model(elements, particle):
    material_names = {face['texture'][1:] for element in elements for face in element['faces'].values()}
    return {'parent': 'minecraft:block/block', 'textures': {
        'particle': 'minecraft:block/' + TEXTURES[particle],
        **{name: 'minecraft:block/' + TEXTURES[name] for name in sorted(material_names)},
    }, 'elements': elements}


WRITTEN = []


def write_model(device, name, elements, particle):
    value = model(elements, particle)
    WRITTEN.append((device, name))
    dump(ASSETS / 'models/block' / (name + '.json'), value)
    dump(ART / device / (name + '.model.json'), value)


def variants(device, property_name, states):
    value = {}
    for facing, angle in DIRECTIONS.items():
        for state, name in states.items():
            entry = {'model': f'{MOD}:block/{name}'}
            if angle:
                entry['y'] = angle
            suffix = f',{property_name}={state}' if property_name else ''
            value[f'facing={facing}' + suffix] = entry
    dump(ASSETS / 'blockstates' / (device + '.json'), {'variants': value})
    dump(ASSETS / 'models/item' / (device + '.json'), {'parent': f'{MOD}:block/{device}'})


def recipe(device, pattern, key, count=1):
    dump(DATA / 'recipe' / (device + '.json'), {
        'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern,
        'key': key, 'result': {'id': f'{MOD}:{device}', 'count': count},
    })
    dump(DATA / 'loot_table/blocks' / (device + '.json'), {
        'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [
            {'type': 'minecraft:item', 'name': f'{MOD}:{device}'}], 'conditions': [
                {'condition': 'minecraft:survives_explosion'}]}],
        'random_sequence': f'{MOD}:blocks/{device}',
    })


def mining_tag(tool, devices):
    path = RES / 'data/minecraft/tags/block/mineable' / (tool + '.json')
    value = json.loads(path.read_text(encoding='utf-8'))
    for device in devices:
        name = f'{MOD}:{device}'
        if name not in value['values']:
            value['values'].append(name)
    dump(path, value)


# Original flat-colour orthographic art previews. The game uses vanilla textures.
PALETTE = {'wood': (137, 98, 57), 'end': (173, 128, 76), 'planks': (158, 111, 65), 'bark': (96, 72, 42),
           'iron': (177, 181, 182), 'dark': (58, 56, 60), 'copper': (184, 94, 57),
           'cut': (210, 123, 75), 'brick': (146, 71, 56), 'fire': (48, 42, 38),
           'fire_on': (255, 130, 28)}


def preview(path, elements, fit=False):
    size = 128
    pixels = bytearray([235, 230, 218] * size * size)
    depths = [-1000.0] * (size * size)
    # Camera looking from the northwest above. Rasterize three visible faces.
    def project_raw(point):
        x, y, z = point
        return (64 + (x - z) * 3.4, 79 - (x + z - 16) * 1.7 - y * 3.8, y - x - z)

    scale = 1
    center_x, center_y = size / 2, size / 2
    if fit:
        from itertools import product
        corners = [project_raw(point) for element in elements
                   for point in product(*zip(element['from'], element['to']))]
        left, right = min(p[0] for p in corners), max(p[0] for p in corners)
        top, bottom = min(p[1] for p in corners), max(p[1] for p in corners)
        scale = min(1, (size - 12) / max(right - left, bottom - top))
        center_x, center_y = (left + right) / 2, (top + bottom) / 2

    def project(point):
        x, y, depth = project_raw(point)
        return (size / 2 + (x - center_x) * scale,
                size / 2 + (y - center_y) * scale, depth)

    for element in elements:
        x0, y0, z0 = element['from']
        x1, y1, z1 = element['to']
        faces = {
            'up': ((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)),
            'north': ((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)),
            'west': ((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)),
        }
        for direction, corners in faces.items():
            points = [project(corner) for corner in corners]
            shade = {'up': 1.0, 'north': .87, 'west': .68}[direction]
            color = bytes(round(c * shade) for c in PALETTE[element['faces'][direction]['texture'][1:]])
            a, b, _, d = points
            ux, uy = b[0] - a[0], b[1] - a[1]
            vx, vy = d[0] - a[0], d[1] - a[1]
            determinant = ux * vy - uy * vx
            for py in range(max(0, int(min(p[1] for p in points))), min(size, int(max(p[1] for p in points)) + 1)):
                for px in range(max(0, int(min(p[0] for p in points))), min(size, int(max(p[0] for p in points)) + 1)):
                    dx, dy = px + .5 - a[0], py + .5 - a[1]
                    u = (dx * vy - dy * vx) / determinant
                    v = (ux * dy - uy * dx) / determinant
                    if 0 <= u <= 1 and 0 <= v <= 1:
                        depth = a[2] + u * (b[2] - a[2]) + v * (d[2] - a[2])
                        index = py * size + px
                        if depth >= depths[index]:
                            depths[index] = depth
                            pixels[index * 3:index * 3 + 3] = color
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    rows = b''.join(b'\0' + pixels[y * size * 3:(y + 1) * size * 3] for y in range(size))
    path.write_bytes(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', size, size, 8, 2, 0, 0, 0))
                     + chunk(b'IDAT', zlib.compress(rows)) + chunk(b'IEND', b''))


def opening_states(mask, properties):
    return {prop: str(bool(mask & (1 << bit))).lower()
            for bit, prop in enumerate(properties)}


def model_entry(name, angle):
    entry = {'model': f'{MOD}:block/{name}'}
    if angle:
        entry['y'] = angle
    return entry


def generate_straight():
    parts = []
    for mask in range(16):
        name = f'flume_mask_{mask}'
        elements = flume(mask)
        write_model('flume', name, elements, 'wood')
        preview(ART / 'flume' / (name + '.png'), elements)
        for facing, angle in DIRECTIONS.items():
            parts.append({'when': {'facing': facing, **opening_states(mask, OPENINGS)},
                          'apply': model_entry(name, angle)})
    for branch in range(5):
        name = f'flume_arrow_{branch}'
        elements = arrows(branch)
        write_model('flume', name, elements, 'wood')
        for facing, angle in DIRECTIONS.items():
            parts.append({'when': {'facing': facing, 'branch': str(branch)},
                          'apply': model_entry(name, angle)})
    # The inventory shows an open, straight trough with its direction inlay.
    elements = flume(3) + arrows(0)
    write_model('flume', 'flume', elements, 'wood')
    preview(ART / 'flume/flume.png', elements)
    dump(ASSETS / 'blockstates/flume.json', {'multipart': parts})
    dump(ASSETS / 'models/item/flume.json', {'parent': f'{MOD}:block/flume'})


def generate_slopes():
    full = 'sloped_flume'
    half = 'half_sloped_flume'
    for device, configurations in ((full, [(full, 16, 0)]),
                                   (half, [(half, 8, 0), (half + '_upper', 8, 8)])):
        states = {}
        for name, rise, base in configurations:
            for mask in range(4):
                model_name = name if mask == 3 else f'{name}_mask_{mask}'
                write_model(device, model_name, slope(rise, base, mask), 'wood')
                preview(ART / device / (model_name + '.png'), slope(rise, base, mask, stepped=True), fit=True)
                for facing, angle in DIRECTIONS.items():
                    properties = {'facing': facing, **opening_states(mask, OPENINGS[:2])}
                    if device == half:
                        properties['upper'] = str(bool(base)).lower()
                    key = ','.join(f'{prop}={value}' for prop, value in properties.items())
                    states[key] = model_entry(model_name, angle)
        dump(ASSETS / 'blockstates' / (device + '.json'), {'variants': states})
        dump(ASSETS / 'models/item' / (device + '.json'), {'parent': f'{MOD}:block/{device}'})


def generate_paddle():
    # Original 16-pixel wooden blade, beveled edges, and a narrow angled handle.
    rows = (
        '................', '..........dd....', '.........dhld...',
        '........dhhld...', '.......dhmhld...', '......dhmmld....',
        '.....dhmmld.....', '.....dhlld......', '......ddm.......',
        '.....dmd........', '....dmd.........', '...dmd..........',
        '..dmd...........', '.dmd............', '..d.............',
        '................',
    )
    palette = {'.': (0, 0, 0, 0), 'd': (88, 53, 29, 255),
               'm': (151, 102, 56, 255), 'h': (204, 155, 91, 255),
               'l': (173, 120, 65, 255)}
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    pixels = b''.join(b'\0' + bytes(c for pixel in row for c in palette[pixel]) for row in rows)
    png = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 16, 16, 8, 6, 0, 0, 0))
           + chunk(b'IDAT', zlib.compress(pixels)) + chunk(b'IEND', b''))
    path = ASSETS / 'textures/item/flume_paddle.png'
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(png)
    art = ART / 'flume_paddle'
    art.mkdir(parents=True, exist_ok=True)
    (art / 'flume_paddle.png').write_bytes(png)
    dump(ASSETS / 'models/item/flume_paddle.json', {
        'parent': 'minecraft:item/handheld', 'textures': {'layer0': f'{MOD}:item/flume_paddle'},
    })
    dump(DATA / 'recipe/flume_paddle.json', {
        'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': [' P', 'S '],
        'key': {'P': {'tag': 'minecraft:planks'}, 'S': {'item': 'minecraft:stick'}},
        'result': {'id': f'{MOD}:flume_paddle', 'count': 1},
    })


FLUME_DEVICES = ('flume', 'sloped_flume', 'half_sloped_flume')


def generate_wood(wood):
    """Recipes, loot tables, mining tags and (but for spruce, the original) models, states and previews of the flumes of one wood."""
    planks, stripped, end, bark, colors = WOODS[wood]
    item = lambda device: {'item': f'{MOD}:{block_name(wood, device)}'}
    # No iron: boards of the wood and one slab of it, as for the other wooden fittings.
    recipe(block_name(wood, 'flume'), ['P P', 'PSP'], {
        'P': {'item': f'minecraft:{planks}'}, 'S': {'item': f'minecraft:{wood}_slab'}}, 4)
    recipe(block_name(wood, 'sloped_flume'), ['F'], {'F': item('flume')})
    recipe(block_name(wood, 'half_sloped_flume'), ['S'], {'S': item('sloped_flume')}, 2)
    dump(DATA / 'recipe' / (block_name(wood, 'flume_from_halves') + '.json'), {
        'type': 'minecraft:crafting_shapeless', 'category': 'misc',
        'ingredients': [item('half_sloped_flume')] * 2,
        'result': {'id': f'{MOD}:{block_name(wood, "flume")}', 'count': 1},
    })
    mining_tag('axe', [block_name(wood, device) for device in FLUME_DEVICES])
    if wood == 'spruce':
        return
    textures = {name: 'minecraft:block/' + texture for name, texture in
                (('particle', stripped), ('wood', stripped), ('end', end), ('planks', planks), ('bark', bark))}
    for device, name in WRITTEN:
        if device in FLUME_DEVICES:
            dump(ASSETS / 'models/block' / f'{wood}_{name}.json', {'parent': f'{MOD}:block/{name}', 'textures': textures})
    for device in FLUME_DEVICES:
        states = (ASSETS / 'blockstates' / f'{device}.json').read_text(encoding='utf-8')
        states = states.replace(f'"{MOD}:block/', f'"{MOD}:block/{wood}_')
        (ASSETS / 'blockstates' / f'{wood}_{device}.json').write_text(states, encoding='utf-8')
        dump(ASSETS / 'models/item' / f'{wood}_{device}.json', {'parent': f'{MOD}:block/{wood}_{device}'})
    # The art record shows each wood's flume in flat colours of that wood.
    saved = {key: PALETTE[key] for key in ('planks', 'wood', 'end', 'bark')}
    PALETTE.update(dict(zip(('planks', 'wood', 'end', 'bark'), colors)))
    preview(ART / 'flume' / f'{wood}_flume.png', flume(3) + arrows(0))
    PALETTE.update(saved)


def main():
    for device, property_name, states, geometry, particle in (
        ('sluice_gate', 'opening', {str(i): 'sluice_gate' if i == 0 else f'sluice_gate_{i}' for i in range(5)}, gate, 'wood'),
        ('spring_heater', 'lit', {'false': 'spring_heater', 'true': 'spring_heater_lit'}, heater, 'brick'),
    ):
        for state, name in states.items():
            elements = geometry(state == 'true' if property_name == 'lit' else int(state))
            write_model(device, name, elements, particle)
            preview(ART / device / (name + '.png'), elements)
        variants(device, property_name, states)
    plank = {'tag': 'minecraft:planks'}
    iron = {'item': 'minecraft:iron_ingot'}
    recipe('sluice_gate', ['IPI', 'PSP', 'PPP'], {'I': iron, 'P': plank, 'S': {'item': 'minecraft:stick'}})
    recipe('spring_heater', [' I ', 'CCC', 'BFB'], {'I': iron, 'C': {'item': 'minecraft:copper_ingot'},
        'B': {'item': 'minecraft:bricks'}, 'F': {'item': 'minecraft:furnace'}})
    generate_straight()
    generate_slopes()
    generate_paddle()
    mining_tag('axe', ['sluice_gate'])
    mining_tag('pickaxe', ['spring_heater'])
    for wood in WOODS:
        generate_wood(wood)


if __name__ == '__main__':
    main()
