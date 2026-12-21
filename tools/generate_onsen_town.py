"""Build the town's single rotatable template. Run from the repository root."""
import struct
from pathlib import Path
from make_ponder_structures import Structure, TAG_COMPOUND
from make_test_structure import TAG_INT, TAG_STRING, TAG_LIST, compound, int_list, named, string

mod = 'create_hot_springs:'
cells = {}


def put(x, y, z, name, **state):
    assert -8 <= x <= 48 and -28 <= z <= 48 and 0 <= y <= 15
    cells[x+8, y, z+28] = (name if ':' in name else 'minecraft:' + name, state)


def box(x1, y1, z1, x2, y2, z2, name, **state):
    for x in range(x1, x2 + 1):
        for y in range(y1, y2 + 1):
            for z in range(z1, z2 + 1):
                put(x, y, z, name, **state)


def villager(x, z, job='minecraft:none'):
    x += 8
    z += 28
    data = compound([named(TAG_STRING, 'type', string('minecraft:plains')),
                     named(TAG_STRING, 'profession', string(job)), named(TAG_INT, 'level', struct.pack('>i', 1))])
    nbt = compound([named(TAG_STRING, 'id', string('minecraft:villager')), named(TAG_COMPOUND, 'VillagerData', data)])
    return compound([named(TAG_LIST, 'pos', bytes([6]) + struct.pack('>iddd', 3, x + .5, 4, z + .5)),
                     named(TAG_LIST, 'blockPos', int_list([x, 4, z])), named(TAG_COMPOUND, 'nbt', nbt)])


box(-8, 0, -8, 48, 2, 48, 'stone_bricks')
box(-8, 3, -8, 48, 3, 48, 'grass_block')
box(-8, 4, -8, 48, 14, 48, 'air')
for x in range(-8, 49):
    for z in range(-8, 49):
        if 10 <= x <= 30 or 13 <= z <= 18 or 30 <= z <= 42:
            put(x, 3, z, 'polished_andesite' if x % 4 and z % 4 else 'stone_bricks')


def inn(cx, cz, side, shop):
    face = 'east' if side == 1 else 'west'
    roof = 'deepslate_tile_stairs' if shop else ('dark_prismarine_stairs' if cz == 5 else
            'mud_brick_stairs' if side == 1 else 'polished_blackstone_brick_stairs')
    plaster = 'white_terracotta' if shop else ('calcite' if cz == 5 else
              'smooth_sandstone' if side == 1 else 'white_concrete')
    box(cx-5, 3, cz-5, cx+5, 3, cz+5, mod+'hinoki_planks')
    for i in range(-5, 6):
        for end in (-5, 5):
            for x, z in [(cx+i, cz+end), (cx+end, cz+i)]:
                box(x, 4, z, x, 7, z, plaster)
                if i in (-5, 0, 5):
                    box(x, 4, z, x, 7, z, mod+'sugi_log')
                elif abs(i) in (2, 3):
                    box(x, 5, z, x, 6, z, 'glass')
                put(x, 7, z, 'dark_oak_planks')
    for dz in (-1, 0, 1):
        x = cx+side*5
        box(x, 4, cz+dz, x, 6, cz+dz, 'air')
        put(x, 6, cz+dz, mod+'noren', facing=face)
        put(x+side, 4, cz+dz, mod+'duckboard', facing=face)
    for dz in (-4, 4):
        put(cx+6*side, 6, cz+dz, 'chain')
        put(cx+6*side, 5, cz+dz, 'lantern', hanging='true')
        put(cx, 4, cz+dz, mod+'dressing_basket')
    for i in range(7):
        for direction, sign in [('south', -1), ('north', 1)]:
            box(cx-6, 8+i, cz+sign*(6-i), cx+6, 8+i, cz+sign*(6-i), roof, facing=direction)
        for end in (-5, 5):
            box(cx+end, 8+i, cz-5+i, cx+end, 8+i, cz+5-i, 'smooth_sandstone')
    box(cx-6, 13, cz, cx+6, 13, cz, 'deepslate_tiles')
    box(cx-6, 14, cz, cx+6, 14, cz, 'polished_blackstone_slab')
    box(cx-4, 8, cz-4, cx+4, 8, cz+4, mod+'sugi_planks')
    put(cx, 7, cz, 'lantern', hanging='true')
    put(cx-4*side, 6, cz, mod+'bath_clock', facing=face)
    if shop:
        for i in range(-2, 3):
            if i == 0:
                put(cx, 4, cz, mod+'bath_counter', facing=face)
            else:
                put(cx, 4, cz+i, 'dark_oak_planks')
            if i:
                put(cx, 5, cz+i, mod+('wooden_tub' if i < 0 else 'dressing_basket'))
    else:
        for dz in (-3, 3):
            put(cx+6*side, 6, cz+dz, mod+('bamboo_blind' if cz == 5 else 'bath_clock' if side == 1 else 'fuji_mural'), facing=face)
        for i in (-3, 0, 3):
            for j, part in [(4, 'head'), (3, 'foot')]:
                put(cx-j*side, 4, cz+i, 'red_bed', facing='west' if side == 1 else 'east', part=part)
            put(cx+side, 4, cz+i, mod+'bath_stool', facing=face)


for cx, side in [(3, 1), (37, -1)]:
    inn(cx, 5, side, cx == 3)
    inn(cx-3*side, 24, side, False)

# Public bathhouse. The staggered screen separates the locker area from the baths.
box(12, 3, 18, 28, 3, 30, mod+'hinoki_planks')
for x in (12, 20, 28):
    box(x, 4, 18, x, 8, 30, mod+'sugi_planks')
for z in (18, 30):
    box(12, 4, z, 28, 8, z, 'white_terracotta')
    for x in range(12, 29, 4):
        box(x, 4, z, x, 8, z, mod+'sugi_log')
for i in range(7):
    for z, face in [(17+i, 'south'), (31-i, 'north')]:
        box(12, 9+i//2, z, 28, 9+i//2, z, 'deepslate_tile_slab', type='top' if i%2 else 'bottom')
box(12, 12, 24, 28, 12, 24, 'deepslate_tiles')
for x in (12, 20, 28):
    for z in range(18, 31):
        box(x, 9, z, x, 12-abs(24-z)//2, z, 'dark_oak_planks')
for cx, curtain in [(16, 'men_noren'), (24, 'women_noren')]:
    box(cx-2, 4, 19, cx+2, 4, 23, mod+'hinoki_planks')
    box(cx-1, 4, 20, cx+1, 4, 22, 'air')
    put(cx, 4, 19, mod+'bath_spout', facing='south')
    put(cx, 6, 19, mod+'fuji_mural', facing='south')
    box(cx-3, 4, 25, cx+1, 7, 25, mod+'sugi_planks')
    box(cx-1, 4, 30, cx+1, 6, 30, 'air')
    box(cx-1, 5, 30, cx+1, 5, 30, mod+curtain, facing='south')
    box(cx-1, 6, 30, cx+1, 6, 30, 'dark_oak_planks')
    box(cx-1, 4, 27, cx+1, 4, 29, mod+'duckboard')
    for z in (26, 27, 28):
        put(cx-3, 4, z, mod+'dressing_basket')
    put(cx, 6, 26, mod+'bath_clock', facing='south')
    put(cx+3, 4, 22, mod+'bath_stool')
    put(cx+3, 4, 21, mod+'wooden_tub')
    put(cx-3, 4, 24, 'water_cauldron', level='3')
    for z in (21, 28):
        box(cx, 8, z, cx, 10, z, 'dark_oak_planks')
        put(cx, 7, z, 'lantern', hanging='true')
    for x in (cx-2, cx+2):
        put(x, 4, 31, mod+'stone_lantern')
        box(x, 5, 30, x, 8, 30, mod+'sugi_log')
        put(x, 7, 18, 'glass')

# Screened rock baths, each entered from its own washing area.
tags = {}


def marker(x, y, z, lane, **values):
    tags[x+8, y, z+28] = compound([named(TAG_INT, k, struct.pack('>i', v))
                                  for k, v in dict(town_line=lane, **values).items()])


def intake(x, y, z, lane, head=False):
    dx, dy, dz = 16 + lane*4 - x, 4 - y, 13 - z
    packed = ((dx & 0x3ffffff) << 38) | ((dz & 0x3ffffff) << 12) | (dy & 4095)
    tags[x+8, y, z+28] = compound([named(TAG_INT, 'town_line', struct.pack('>i', lane)),
                                   named(TAG_INT, 'town_intake', struct.pack('>i', (-1 if head else 1)*(lane+1))),
                                   named(4, 'town_offset', struct.pack('>Q', packed))])


for x in (16, 24):
    intake(x, 4, 19, 0)


for side in (-1, 1):
    inner = 20+7*side
    wall = 20+8*side
    outer = 20+12*side
    face = 'east' if side > 0 else 'west'
    lo, hi = sorted((inner, outer))
    box(wall, 4, 19, wall, 8, 24, 'air')
    box(lo, 3, 19, hi, 4, 23, 'andesite')
    box(lo+1, 4, 20, hi-1, 4, 22, 'air')
    put(inner, 4, 21, mod+'bath_spout', facing=face)
    intake(inner, 4, 21, 1)
    box(outer, 5, 19, outer, 7, 23, mod+'bamboo_fence', facing=face)
    box(lo, 5, 19, hi, 7, 19, mod+'sugi_planks')
    box(lo, 4, 25, hi, 7, 25, mod+'sugi_planks')
    box(outer, 4, 24, outer, 7, 24, mod+'sugi_log')
    put(inner, 5, 20, mod+'stone_lantern')
    put(inner, 4, 24, mod+'duckboard')
    box(wall, 7, 19, wall, 8, 25, mod+'sugi_log', axis='z')

# Separate source chambers on a raised stone terrace. Only the aqueduct extends beyond the town.
box(14, 0, -28, 25, 10, -24, 'stone_bricks')
box(14, 11, -28, 25, 11, -24, mod+'hinoki_planks')
box(14, 12, -28, 25, 15, -24, 'air')
box(14, 4, 13, 25, 4, 16, 'stone_bricks')
for lane, x in enumerate((16, 20, 24)):
    put(x, 11, -27, mod+'spring_vent', facing='south')
    intake(x, 11, -27, lane, True)
    box(x-1, 11, -26, x, 11, -25, 'air')
    put(x, 11, -24, mod+'sluice_gate', facing='south', opening='4')
    for i in range(36):
        y, z = 11 - i//6, i-23
        if z < -8:
            box(x-1, y-1, z, x+1, 15, z, 'air')
        if i%6 in (0, 5):
            box(x, 0 if z < -8 else 4, z, x, y-1, z, mod+'sugi_log')
        put(x, y-1, z, mod+'sugi_planks')
        put(x, y, z, mod+'flume', facing='south', branch='1', open_front='true', open_back='true')
        marker(x, y, z, lane, town_segment=i, ManualPorts=1)
    put(x, 4, 13, mod+'bath_spout', facing='south')
    box(x-1, 4, 14, x, 4, 15, 'air')
    put(x, 3, 13, 'copper_block')
    marker(x, 3, 13, lane, town_heat=1)
box(26, 4, 13, 29, 4, 16, mod+'hinoki_planks')
box(27, 4, 14, 28, 4, 15, 'air')
put(27, 4, 16, mod+'bath_spout', facing='north')
intake(27, 4, 16, 2)
for x in (27, 28):
    put(x, 4, 12, mod+'bath_stool')
for x in (15, 25):
    for z in (0, 4, 8, 12):
        put(x, 4, z, mod+'stone_lantern')
    box(x, 4, 5, x, 4, 7, mod+'bamboo_fence', facing='east' if x == 15 else 'west')

# Timber storefront and lit eaves. Keep a sheltered approach on each side.
box(12, 8, 31, 28, 8, 31, 'dark_oak_planks')
for x in (12, 16, 20, 24, 28):
    put(x, 7, 31, 'lantern', hanging='true')
for x in (11, 29):
    for z in (26, 30):
        put(x, 4, z, 'flowering_azalea_leaves', persistent='true')
for x in (8, 32):
    box(x-2, 3, 23, x+2, 3, 25, 'stone_bricks')
    box(x, 4, 26, x, 4, 29, 'azalea_leaves', persistent='true')
for x in (13, 27):
    for z in (-3, 8):
        box(x-1, 3, z-1, x+1, 3, z+1, 'moss_block')
        box(x-1, 4, z-1, x+1, 4, z+1, 'flowering_azalea_leaves', persistent='true')
        put(x, 5, z, mod+'stone_lantern')

# Canal, three timber bridges, riverside promenade and cherry trees.
box(-7, 2, 35, 47, 3, 38, 'water')
for x in (3, 20, 37):
    box(x-2, 3, 34, x+2, 3, 39, 'mangrove_planks')
    for edge in (x-2, x+2):
        box(edge, 4, 34, edge, 4, 39, 'mangrove_fence', north='true', south='true')
        for z in (34, 39):
            put(edge, 5, z, 'lantern')
for x in (-4, 10, 14, 26, 30, 44):
    for z in (34, 39):
        for i in range(3):
            box(x-2+i//2, 7+i, z-2+i//2, x+2-i//2, 7+i, z+2-i//2, 'cherry_leaves', persistent='true')
        box(x, 4, z, x, 7, z, 'cherry_log')
for x in (3, 37):
    box(x-3, 3, 13, x+3, 3, 15, 'water')
    put(x, 3, 16, mod+'shishi_odoshi')
    box(x-3, 4, 12, x+3, 4, 12, mod+'bamboo_fence')
    for dx in (-2, 2):
        put(x+dx, 4, 16, mod+'stone_lantern')

# Street stalls and a covered resting place overlooking the water.
for cx, material, job in [(9, 'red_wool', 'smoker'), (31, 'cyan_wool', 'barrel'), (20, 'green_wool', None)]:
    box(cx-4, 3, 42, cx+4, 3, 47, mod+'sugi_planks')
    for x in (cx-3, cx+3):
        for z in (43, 46):
            box(x, 4, z, x, 6, z, mod+'sugi_log')
    for x in range(cx-4, cx+5):
        box(x, 7, 42, x, 7, 47, material if x % 2 else 'white_wool')
    put(cx, 6, 43, 'lantern', hanging='true')
    if job:
        box(cx-2, 4, 43, cx+2, 4, 43, 'dark_oak_planks')
        put(cx, 4, 43, job)
        put(cx+2, 5, 43, 'cake' if job == 'smoker' else mod+'wooden_tub')
        box(cx-2, 4, 46, cx+2, 5, 46, mod+'bamboo_fence')
    else:
        for x in range(cx-2, cx+3):
            put(x, 4, 45, mod+'bath_stool')

put(13, 4, 2, mod+'yumori_basket', facing='east')
template = Structure(57, 16, 77)
for pos, (block, state) in sorted(cells.items(), key=lambda entry: entry[0][1]):
    template.block(*pos, block, **state)
out = Path('src/main/resources/data/create_hot_springs/structure/onsen_town.nbt')
out.write_bytes(template.encode([villager(2, 5, mod+'banto'), villager(37, 5), villager(0, 24),
                                 villager(12, 2, mod+'yumori'), villager(9, 44, 'minecraft:butcher'), villager(31, 44, 'minecraft:fisherman')], tags))
