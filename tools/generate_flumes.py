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
    'planks': 'spruce_planks', 'iron': 'iron_block', 'dark': 'polished_blackstone',
    'copper': 'copper_block', 'cut': 'cut_copper', 'brick': 'bricks',
    'fire': 'furnace_front', 'fire_on': 'furnace_front_on',
}


def dump(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def box(elements, start, end, material, **faces):
    textures = {direction: {'texture': '#' + faces.get(direction, material)}
                for direction in ('north', 'south', 'west', 'east', 'up', 'down')}
    elements.append({'from': list(start), 'to': list(end), 'faces': textures})
    return elements[-1]


def arrow(elements, direction):
    # Eight inlaid metal pixels point toward each outlet; leave the junction clear.
    pixels = [(7, 4), (8, 4), (6, 5), (9, 5), (7, 5), (8, 5), (7, 6), (8, 6)]
    for x, z in pixels:
        if direction == 'west':
            x, z = z, 15 - x
        elif direction == 'east':
            x, z = 15 - z, x
        box(elements, (x, 2, z), (x + 1, 2.0625, z + 1), 'iron')


def rail(elements, lo, hi, z0, z1):
    # Flush iron bands at the two ends of the rail.
    boundaries = sorted({z0, z1, *(z for z in (1, 2, 14, 15) if z0 < z < z1)})
    for start, end in zip(boundaries, boundaries[1:]):
        material = 'iron' if start in (1, 14) and end == start + 1 else 'wood'
        box(elements, (lo, 2, start), (hi, 9, end), material,
            up='iron' if material == 'iron' else 'end')


def flume(branch):
    elements = []
    forward = branch != 4
    left = branch in (1, 3, 4)
    right = branch in (2, 3, 4)
    box(elements, (1, 0, 0 if forward else 1), (15, 2, 16), 'planks')
    for lo, hi, opened in ((1, 3, left), (13, 15, right)):
        if opened:
            # Branch mouths extend to the block edge and match the 10-pixel clear channel.
            outer_lo, outer_hi = (0, 1) if left and lo == 1 else (15, 16)
            box(elements, (outer_lo, 0, 1), (outer_hi, 2, 15), 'planks')
            rail_segments = [(0 if forward else 1, 3), (13, 16)]
            for z0, z1 in rail_segments:
                rail(elements, lo, hi, z0, z1)
            for z0, z1 in ((1, 3), (13, 15)):
                box(elements, (outer_lo, 2, z0), (outer_hi, 9, z1), 'wood', up='end')
        else:
            rail(elements, lo, hi, 0 if forward else 1, 16)
    if not forward:
        box(elements, (3, 2, 1), (13, 9, 3), 'wood', up='end')
    for direction, opened in [('north', forward), ('west', left), ('east', right)]:
        if opened:
            arrow(elements, direction)
    return elements


def slope(rise, base):
    elements = []
    # One texel per tread. Explicit side UVs keep the high end inside the sprite.
    for z in range(16):
        y = base + z * rise / 16
        strap = z in (1, 14)
        for x0, x1, bottom, top, texture in (
                (1, 15, 0, 2, 'planks'), (1, 3, 2, 9, 'wood'), (13, 15, 2, 9, 'wood')):
            if bottom and strap:
                texture = 'iron'
            part = box(elements, (x0, y + bottom, z), (x1, y + top, z + 1), texture)
            for face in ('north', 'south'):
                part['faces'][face]['uv'] = [x0, 16 - top, x1, 16 - bottom]
            for face in ('east', 'west'):
                part['faces'][face]['uv'] = [z, 16 - top, z + 1, 16 - bottom]
    return elements


def gate(opening):
    elements = []
    box(elements, (0, 0, 3), (16, 2, 13), 'planks')
    for x in (0, 13):
        for y0, y1 in ((3, 12), (13, 16)):
            box(elements, (x, y0, 5), (x + 3, y1, 11), 'wood', up='end')
        for y in (2, 12):
            box(elements, (x, y, 4.75), (x + 3, y + 1, 11.25), 'iron')
    # Front and rear lintels leave a vertical slot for the sliding plank.
    for z in (5, 10):
        box(elements, (3, 14, z), (13, 16, z + 1), 'wood')
    lower = 2 + opening * 1.75
    box(elements, (3, lower, 7), (13, lower + 7, 9), 'planks')
    for y in (lower, lower + 6):
        box(elements, (3, y, 6.75), (13, y + 1, 7), 'iron')
        box(elements, (3, y, 9), (13, y + 1, 9.25), 'iron')
    # Screw stem, bearing and octagonal handwheel with open quadrants.
    if lower + 7 < 14:
        box(elements, (7.5, lower + 7, 7.5), (8.5, 14, 8.5), 'iron')
    box(elements, (7, 13, 4), (9, 15, 7), 'dark')
    for x0, y0, x1, y1 in ((6, 10, 10, 11), (6, 15, 10, 16),
                            (5, 11, 6, 15), (10, 11, 11, 15),
                            (6, 11, 7, 12), (9, 11, 10, 12),
                            (6, 14, 7, 15), (9, 14, 10, 15),
                            (7.5, 11, 8.5, 12.5), (7.5, 13.5, 8.5, 15), (6, 12.5, 10, 13.5)):
        box(elements, (x0, y0, 3), (x1, y1, 4), 'iron')
    box(elements, (7, 12, 2.5), (9, 14, 3), 'copper')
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


def write_model(device, name, elements, particle):
    value = model(elements, particle)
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
PALETTE = {'wood': (137, 98, 57), 'end': (173, 128, 76), 'planks': (158, 111, 65),
           'iron': (177, 181, 182), 'dark': (58, 56, 60), 'copper': (184, 94, 57),
           'cut': (210, 123, 75), 'brick': (146, 71, 56), 'fire': (48, 42, 38),
           'fire_on': (255, 130, 28)}


def preview(path, elements):
    size = 128
    pixels = bytearray([235, 230, 218] * size * size)
    depths = [-1000.0] * (size * size)
    # Camera looking from the northwest above. Rasterize three visible faces.
    def project(point):
        x, y, z = point
        return (64 + (x - z) * 3.4, 79 - (x + z - 16) * 1.7 - y * 3.8, y - x - z)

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


def main():
    for device, property_name, states, geometry, particle in (
        ('flume', 'branch', {str(i): 'flume' if i == 0 else f'flume_{i}' for i in range(5)}, flume, 'wood'),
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
    recipe('flume', ['P P', 'ISI'], {'P': plank, 'I': iron, 'S': {'tag': 'minecraft:wooden_slabs'}}, 4)
    recipe('sluice_gate', ['IPI', 'PSP', 'PPP'], {'I': iron, 'P': plank, 'S': {'item': 'minecraft:stick'}})
    recipe('spring_heater', [' I ', 'CCC', 'BFB'], {'I': iron, 'C': {'item': 'minecraft:copper_ingot'},
        'B': {'item': 'minecraft:bricks'}, 'F': {'item': 'minecraft:furnace'}})
    full = 'sloped_flume'
    half = 'half_sloped_flume'
    for device, name, rise, base in ((full, full, 16, 0), (half, half, 8, 0), (half, half + '_upper', 8, 8)):
        elements = slope(rise, base)
        write_model(device, name, elements, 'wood')
        preview(ART / device / (name + '.png'), elements)
    variants(full, None, {'': full})
    variants(half, 'upper', {'false': half, 'true': half + '_upper'})
    recipe(full, ['F'], {'F': {'item': f'{MOD}:flume'}})
    recipe(half, ['S'], {'S': {'item': f'{MOD}:{full}'}}, 2)
    dump(DATA / 'recipe/flume_from_halves.json', {
        'type': 'minecraft:crafting_shapeless', 'category': 'misc',
        'ingredients': [{'item': f'{MOD}:{half}'}] * 2,
        'result': {'id': f'{MOD}:flume', 'count': 1},
    })
    mining_tag('axe', ['flume', 'sluice_gate', full, half])
    mining_tag('pickaxe', ['spring_heater'])


if __name__ == '__main__':
    main()
