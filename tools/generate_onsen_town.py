"""Build the town's rotatable districts. Run from the repository root."""

import math
import random
import struct
from pathlib import Path
from make_ponder_structures import Structure, TAG_COMPOUND
from make_test_structure import TAG_INT, TAG_STRING, TAG_LIST, compound, int_list, named, string

mod = "create_hot_springs:"
cells = {}


def put(x, y, z, name, **state):
    assert -96 <= x < 96 and -96 <= z < 96 and 0 <= y < 36
    cells[x, y, z] = (name if ":" in name else "minecraft:" + name, state)


def box(x1, y1, z1, x2, y2, z2, name, **state):
    for x in range(x1, x2 + 1):
        for y in range(y1, y2 + 1):
            for z in range(z1, z2 + 1):
                put(x, y, z, name, **state)


def villager(x, y, z, job="minecraft:none"):
    data = compound(
        [
            named(TAG_STRING, "type", string("minecraft:plains")),
            named(TAG_STRING, "profession", string(job)),
            named(TAG_INT, "level", struct.pack(">i", 1)),
        ]
    )
    nbt = compound(
        [named(TAG_STRING, "id", string("minecraft:villager")), named(TAG_COMPOUND, "VillagerData", data)]
    )
    return compound(
        [
            named(TAG_LIST, "pos", bytes([6]) + struct.pack(">iddd", 3, x + 0.5, y, z + 0.5)),
            named(TAG_LIST, "blockPos", int_list([x, y, z])),
            named(TAG_COMPOUND, "nbt", nbt),
        ]
    )


tags = {}


def marker(x, y, z, lane, **values):
    tags[x, y, z] = compound(
        [named(TAG_INT, k, struct.pack(">i", v)) for k, v in dict(town_line=lane, **values).items()]
    )


def intake(x, y, z, lane, head=False):
    dx, dy, dz = -4 + lane * 4 - x, 4 - y, 13 - z
    packed = ((dx & 0x3FFFFFF) << 38) | ((dz & 0x3FFFFFF) << 12) | (dy & 4095)
    tags[x, y, z] = compound(
        [
            named(TAG_INT, "town_line", struct.pack(">i", lane)),
            named(TAG_INT, "town_intake", struct.pack(">i", (-1 if head else 1) * (lane + 1))),
            named(4, "town_offset", struct.pack(">Q", packed)),
        ]
    )


rng = random.Random(54)
residents = []
beam, wood, floor = mod + "sugi_log", mod + "sugi_planks", mod + "hinoki_planks"
trim, roof = "dark_oak_planks", "deepslate_tiles"
stone = "polished_andesite"


def lamp(x, y, z):
    put(x, y, z, "lantern", hanging="true")


def pavilion(x, z, w, d, y, h, wall="calcite", tile=roof):
    # Exposed post and beam frame with clerestories and deep eaves.
    a, b = x - w, x + w
    c, e = z - d, z + d
    top = y + h
    box(a, y, c, b, y, e, floor)
    for i in range(a, b + 1):
        for j in (c, e):
            box(i, y + 1, j, i, top, j, wall)
            box(i, top - 3, j, i, top - 1, j, "glass")
            if (i - a) % 4 == 0 or i == b:
                box(i, y + 1, j, i, top, j, beam)
            put(i, top, j, trim)
    for i in (a, b):
        for j in range(c, e + 1):
            box(i, y + 1, j, i, top, j, wall)
            box(i, top - 3, j, i, top - 1, j, "glass")
            if (j - c) % 4 == 0 or j == e:
                box(i, y + 1, j, i, top, j, beam)
            put(i, top, j, trim)
    for j in range(c - 2, e + 3):
        step = (d + 2 - abs(j - z)) // 2
        box(a - 2, top + step, j, b + 2, top + step, j, tile)
        for i in (a, b):
            box(i, top, j, i, top + step, j, trim if j == z or step < 2 else wall)
        for i in (a - 2, b + 2):
            put(i, top + step + 1, j, "deepslate_tile_slab")
    box(a - 2, top + d // 2 + 2, z, b + 2, top + d // 2 + 2, z, tile)
    for i in range(a + 4, b, 6):
        box(i, top - 1, c, i, top - 1, e, trim)
        for j in range(c + 3, e, 6):
            lamp(i, top - 2, j)


def entry(x, z, y, curtain="noren"):
    box(x - 1, y + 1, z, x + 1, y + 3, z, "air")
    box(x - 1, y + 3, z, x + 1, y + 3, z, mod + curtain, facing="north")
    box(x - 1, y + 4, z, x + 1, y + 4, z, trim)


def tree(x, y, z, pink=False):
    h = rng.randrange(5, 9)
    for i in range(-2, 3):
        r = (4 - abs(i)) if pink else (3 - i // 2 if i % 2 == 0 else 2)
        for u in range(-r, r + 1):
            for v in range(-r, r + 1):
                if u * u + v * v <= r * r + rng.randrange(-1, 3):
                    put(x + u, y + h + i, z + v, "cherry_leaves" if pink else "spruce_leaves", persistent="true")
    box(x, y + 1, z, x, y + h, z, "cherry_log" if pink else "spruce_log")


def inn(cx, cz, side, y, style):
    # Local u measures depth from the street. Gallery faces the river.
    face = "east" if side == 1 else "west"

    def span(u, h, v, U, H, V, name, **state):
        a, b = sorted([cx + side * (9 - u), cx + side * (9 - U)])
        box(a, y + h, cz + v, b, y + H, cz + V, name, **state)

    def at(u, h, v, name, **state):
        span(u, h, v, u, h, v, name, **state)

    n = 2 + style % 3
    plaster = ["white_concrete", "white_terracotta", "calcite", "smooth_sandstone"][style % 4]
    tile = [roof, "polished_blackstone_bricks", "dark_prismarine"][style % 3]
    box(cx - 9, 0, cz - 10, cx + 9, y, cz + 10, "stone_bricks")
    for level in range(n):
        h = level * 5
        span(0, h, -10, 18, h, 10, floor)
        for v in (-10, 10):
            span(0, h + 1, v, 18, h + 4, v, plaster)
            for u in range(0, 19, 3):
                span(u, h + 1, v, u, h + 4, v, beam)
                if u < 18:
                    span(u + 1, h + 2, v, u + 2, h + 3, v, "glass")
        for u in (0, 18):
            span(u, h + 1, -10, u, h + 4, 10, plaster)
            for v in range(-10, 11):
                if v % 5 == 0:
                    span(u, h + 1, v, u, h + 4, v, beam)
                else:
                    span(u, h + 2, v, u, h + 3, v, "glass")
                    if u == 0 and v % 2:
                        span(-1, h + 2, v, -1, h + 3, v, "dark_oak_fence")
        span(-2, h + 4, -11, 0, h + 4, 11, tile)
        if level:
            span(-2, h, -10, -1, h, 10, wood)
            span(-2, h + 1, -10, -2, h + 1, 10, "spruce_fence", north="true", south="true")
            span(0, h + 1, 1, 0, h + 3, 2, "air")
            span(6, h + 1, -9, 6, h + 4, 9, wood)
            for v in (-4, 4):
                span(6, h + 1, v, 6, h + 3, v, "air")
                span(7, h + 1, v - 2, 7, h + 1, v + 2, "green_carpet")
                for i in (11, 13):
                    at(i, h + 1, v, "red_bed", part="foot", facing="south")
                    at(i, h + 1, v + 1, "red_bed", part="head", facing="south")
            span(6, h + 1, 0, 14, h + 4, 0, wood)
            span(14, h + 1, -9, 14, h + 4, 9, plaster)
            span(14, h + 1, 6, 14, h + 3, 8, "air")
            span(15, h, -7, 16, h, -3, "air")
        else:
            span(0, 1, -1, 0, 3, 1, "air")
            span(0, 3, -1, 0, 3, 1, mod + "noren", facing=face)
            span(7, 1, -4, 7, 1, 4, trim)
            at(7, 1, 0, mod + "bath_counter", facing=face)
            residents.append((cx + side, y + 1, cz, mod + "banto"))
            for v in (-7, 7):
                span(3, 1, v, 6, 1, v, "spruce_stairs", facing="south" if v < 0 else "north")
                at(4, 1, v + (-1 if v > 0 else 1), "spruce_slab")
        if level < n - 1:
            for i in range(5):
                span(15, h + i + 1, -7 + i, 16, h + i + 1, -7 + i, "spruce_stairs", facing="south")
        for v in (-8, -3, 3, 8):
            at(-2, h + 3, v, "lantern", hanging="true")
            for u in (3, 10):
                at(u, h + 4, v, "lantern", hanging="true")
        span(0, h + 5, -10, 18, h + 5, 10, trim)
    for i in range(13):
        for v in (-12 + i, 12 - i):
            span(-3, n * 5 + i // 2, v, 20, n * 5 + i // 2, v, tile)
            for u in (0, 18):
                span(u, n * 5, v, u, n * 5 + i // 2, v, beam if v % 5 == 0 else plaster)
            at(-3, n * 5 + i // 2 + 1, v, "deepslate_tile_slab")
    span(-3, n * 5 + 7, 0, 20, n * 5 + 7, 0, tile)
    for v in range(-4, 5):
        span(-4, 4 + (4 - abs(v)) // 2, v, -1, 4 + (4 - abs(v)) // 2, v, tile)
    for v in (-3, 3):
        span(-4, 1, v, -4, 4, v, beam)


def landscape():
    trees = []
    # An uneven wooded boundary leaves pockets of the original terrain intact.
    for x in range(-96, 96):
        for z in range(-96, 96):
            if abs(x) > 85 + 5 * math.sin(z / 9) or abs(z) > 90 + 3 * math.cos(x / 9):
                continue
            ridge = max(0, abs(x) - 36 + 7 * math.sin(z / 11 + x / 12))
            hill = min(12, int(ridge * 0.29), max(0, (89 - abs(x)) // 2), max(0, (90 - abs(z)) // 2))
            y = 3 + hill
            if abs(x) <= 46 and z >= 22:
                y = 3
            box(x, 0, z, x, y - 1, z, "stone")
            put(x, y, z, "grass_block")
            box(x, y + 1, z, x, max(13, y + 4), z, "air")
            if abs(x) > 51 and abs(z) < 90 and rng.random() < 0.036:
                trees.append((x, y, z, rng.random() < 0.27))
    for params in trees:
        tree(*params)

    # River narrows on bends. Both banks have continuous paths to the spring.
    for z in range(-87, -31):
        cx = round(3 * math.sin((z + 34) / 8))
        r = 3 + int(z % 17 < 7)
        box(cx - r - 2, 1, z, cx + r + 2, 3, z, "stone_bricks")
        box(cx - r, 2, z, cx + r, 2, z, "water")
        box(cx - r, 3, z, cx + r, 3, z, "air")
        for side in (-1, 1):
            for i in range(r + 1, 17):
                put(cx + side * i, 3, z, rng.choice([stone, stone, "andesite", "stone_bricks"]))
            if z % 7 == 0:
                put(cx + side * (r + 1), 4, z, mod + "stone_lantern")
    for z in (-80, -56, -38):
        x = round(3 * math.sin((z + 34) / 8))
        box(x - 6, 3, z - 2, x + 6, 3, z + 2, "mangrove_planks")
        for j in (z - 2, z + 2):
            box(x - 6, 4, j, x + 6, 4, j, "mangrove_fence", east="true", west="true")
            for i in (x - 6, x + 6):
                put(i, 5, j, "lantern")
    for x in range(-36, 37):
        for z in range(-33, 24):
            if abs(x) < 13 + 4 * math.cos(z / 6) or (x / 33) ** 2 + ((z - 14) / 14) ** 2 < 1 or z < -24:
                put(x, 3, z, rng.choice([stone, stone, "andesite", "stone_bricks"]))
    for side in (-1, 1):
        # Stone steps lead through a dogleg to a hillside shrine and lookout.
        for i in range(16, 70):
            z = round(12 + 6 * math.sin(i / 7))
            h = 3 + min(8, max(0, (i - 34) // 3))
            x = side * i
            for j in range(z - 3, z + 4):
                box(x, 0, j, x, h, j, "stone_bricks")
                box(x, h + 1, j, x, 20, j, "air")
                if i in range(37, 59, 3):
                    put(x, h, j, "stone_brick_stairs", facing="east" if side > 0 else "west")
                if abs(j - z) == 3 and i % 6 == 0:
                    put(x, h + 1, j, mod + "stone_lantern")
        x = side * 68
        box(x - 9, 0, -2, x + 9, 11, 9, "stone_bricks")
        box(x - 9, 12, -2, x + 9, 27, 9, "air")
        pavilion(x, 3, 7, 5, 11, 6, tile="dark_prismarine")
        box(x - 5, 12, 8, x + 5, 15, 8, "air")
        for i in range(-5, 6, 2):
            put(x + i, 12, 2, mod + "rest_chair", facing="south")
        for j in (-27, -9, 5, 18):
            tree(side * (13 if j < 0 else 16), 3, j, True)
    for k, (x, z) in enumerate([(-23, -72), (20, -71), (-20, -45), (24, -44), (-27, -16), (26, -14)]):
        inn(x, z, 1 if x < 0 else -1, 3, k)
    for x in (-52, 52):
        for z in (-62, -32):
            box(x - 11, 0, z - 12, x + 11, 7, z + 12, "stone_bricks")
            box(x - 12, 8, z - 12, x + 12, 35, z + 12, "air")
            inn(x, z, 1 if x < 0 else -1, 7, 3 if x < 0 else 1)
        for z in range(-75, -3):
            i = 35 + round(math.sin(z / 6))
            h = 3 + min(4, (-z - 4) // 3)
            a, b = sorted((i * (1 if x > 0 else -1), x))
            if abs(z + 62) > 3 and abs(z + 32) > 3:
                a, b = (i - 2, i + 2) if x > 0 else (-i - 2, -i + 2)
            else:
                a, b = (i - 2, 42) if x > 0 else (-42, -i + 2)
            box(a, 0, z, b, h, z, "stone_bricks")
            box(a, h + 1, z, b, h + 3, z, "air")
            if z in (-7, -10, -13, -16):
                box(a, h, z, b, h, z, "stone_brick_stairs", facing="north")


def bathhouse():
    # Entrance hall and tea lounge
    pavilion(0, 32, 34, 8, 3, 9)
    entry(0, 24, 3)
    for x in range(-32, 33, 4):
        lamp(x, 11, 23)
    for x in (-5, 5):
        box(x, 4, 21, x, 10, 21, beam)
    for x in range(-7, 8):
        box(x, 10 + (7 - abs(x)) // 2, 20, x, 10 + (7 - abs(x)) // 2, 26, roof)
    for side in (-1, 1):
        cx = side * 20
        for x in (side * 12, side * 22, side * 30):
            box(x - 3, 4, 26, x + 3, 4, 34, "green_carpet")
            for z in (28, 33):
                box(x - 2, 4, z, x + 2, 4, z, "spruce_stairs", facing="north" if z == 28 else "south")
            box(x - 2, 4, 30, x + 2, 4, 31, "dark_oak_slab")
            put(x, 4, 30, "dark_oak_planks")
            put(x, 5, 30, "potted_azalea_bush")
        box(side * 6, 4, 26, side * 6, 6, 33, "barrel", facing="west" if side > 0 else "east")
        box(side * 5, 4, 35, side * 5, 4, 38, mod + "duckboard")
        # Dressing rooms
        pavilion(cx, 48, 19, 8, 3, 8, wall="smooth_sandstone")
        entry(cx, 40, 3, "men_noren" if side < 0 else "women_noren")
        box(cx - 5, 4, 44, cx + 5, 7, 44, wood)
        put(cx, 6, 43, mod + "bath_clock", facing="north")
        for dx in (-18, 18):
            box(cx + dx, 4, 42, cx + dx, 6, 54, "barrel", facing="east" if dx < 0 else "west")
        for dx in (-12, 0, 12):
            box(cx + dx - 3, 4, 48, cx + dx + 3, 6, 48, "barrel", facing="north")
            box(cx + dx - 3, 4, 49, cx + dx + 3, 4, 49, wood)
            for i in range(-3, 4, 2):
                put(cx + dx + i, 5, 49, mod + "dressing_basket")
            for z in (46, 52):
                box(cx + dx - 2, 4, z, cx + dx + 2, 4, z, "red_sandstone_stairs", facing="north")
        # Bath hall with glass transoms, a tiled basin and mirrored wash stations
        pavilion(cx, 65, 19, 9, 3, 11)
        entry(cx, 56, 3)
        box(cx - 18, 3, 57, cx + 18, 3, 73, "smooth_quartz")
        pool = cx + side * 5
        box(pool - 8, 4, 59, pool + 8, 4, 71, "light_blue_terracotta")
        box(pool - 7, 4, 60, pool + 7, 4, 70, "air")
        put(pool, 4, 71, mod + "bath_spout", facing="north")
        intake(pool, 4, 71, 0)
        for x in range(pool - 7, pool + 8):
            for h in range(5, 10):
                radius = 2 * (9 - h)
                colour = (
                    ("snow_block" if h >= 8 else "blue_terracotta")
                    if abs(x - pool) <= radius
                    else "light_blue_concrete"
                )
                put(x, h, 74, colour)
        for z in range(59, 73, 2):
            x = cx + 17 * side
            put(x, 4, z, "water_cauldron", level="3")
            put(x + side, 6, z, "iron_block")
            put(x - side, 4, z, mod + "bath_stool")
            put(x, 4, z + 1, mod + "wooden_tub")
        # Enclosed 5x4 sauna, plunge pool beside the garden exit
        sx = cx - 13 * side
        box(sx - 4, 4, 57, sx + 4, 8, 64, wood)
        box(sx - 2, 4, 60, sx + 2, 6, 63, "air")
        box(sx - 2, 4, 60, sx + 2, 5, 60, floor)
        box(sx - 2, 4, 61, sx + 2, 4, 61, "spruce_stairs", facing="north")
        put(sx - 2, 4, 62, mod + "sauna_stove", facing="east")
        put(sx + 2, 6, 60, mod + "sauna_thermometer", facing="south")
        put(sx, 7, 62, "shroomlight")
        for i, half in enumerate(("lower", "upper")):
            put(sx, 4 + i, 64, "spruce_door", half=half, facing="north")
        box(sx - 3, 4, 67, sx + 3, 4, 71, stone)
        box(sx - 2, 4, 68, sx + 2, 4, 70, "water")
        entry(cx - 6 * side, 74, 3)
        # Outdoor rock garden
        box(cx - 19, 4, 75, cx - 19, 8, 88, wood)
        box(cx + 19, 4, 75, cx + 19, 8, 88, wood)
        box(cx - 19, 4, 88, cx + 19, 8, 88, wood)
        box(cx - 18, 3, 75, cx + 18, 3, 87, stone)
        box(pool - 8, 4, 76, pool + 8, 4, 86, stone)
        box(pool - 7, 4, 77, pool + 7, 4, 85, "air")
        put(pool, 4, 86, mod + "bath_spout", facing="north")
        intake(pool, 4, 86, 1)
        for z in (77, 80, 83, 86):
            put(sx, 4, z, mod + "rest_chair", facing="east" if side < 0 else "west")
            put(sx - side, 4, z, mod + "stone_lantern")
        for dx in (-17, 17):
            tree(cx + dx, 3, 84, True)
        for x in range(pool - 7, pool + 8):
            box(x, 4, 87, x, rng.randint(4, 7), 87, rng.choice(["polished_tuff", stone, "mossy_cobblestone"]))
        for x in (pool - 7, pool - 1):
            for z in (76, 86):
                box(x, 5, z, x, 9, z, beam)
        for z in range(75, 88):
            h = 10 + (6 - abs(81 - z)) // 2
            box(pool - 8, h, z, pool, h, z, roof)
        put(pool - 4, 10, 76, "chain")
        lamp(pool - 4, 9, 76)


def springs():
    for side in (-1, 1):
        for z in range(-28, 13):
            y = 10 - max(0, z + 23) // 6
            x = side * 6
            box(x, 4, z, x, y - 1, z, "mossy_cobblestone")
            put(x, y, z, "stone_brick_slab")
            if z % 5 == 0:
                put(x, y, z, stone)
                put(x, y + 1, z, mod + "stone_lantern")
            if z < 12:
                box(-5, 4, z, 5, y - 1, z, "tuff")
        for i in range(8):
            x = side * 8
            box(x - 1, 3, -21 - i, x + 1, 3 + i, -21 - i, "stone_bricks")
            box(x - 1, 4 + i, -21 - i, x + 1, 4 + i, -21 - i, "stone_brick_stairs", facing="north")
        x = side * 24
        for i in (-4, 4):
            for z in (3, 7):
                box(x + i, 4, z, x + i, 7, z, beam)
        for z in range(2, 9):
            box(x - 5, 8, z, x + 5, 8, z, ("cyan_wool" if side > 0 else "red_wool") if z % 2 else "white_wool")
        box(x - 4, 4, 7, x + 4, 4, 7, wood)
        put(x, 4, 7, "smoker" if side < 0 else "barrel")
        lamp(x, 7, 7)
        residents.append((x, 4, 6, "minecraft:butcher" if side < 0 else "minecraft:fisherman"))
    box(-10, 4, -30, 10, 10, -29, "stone_bricks")
    put(-8, 4, 2, mod + "yumori_basket", facing="west")
    residents.append((-9, 4, 2, mod + "yumori"))
    box(-6, 0, -28, 5, 10, -24, "stone_bricks")
    box(-6, 11, -28, 5, 11, -24, mod + "hinoki_planks")
    box(-6, 12, -28, 5, 15, -24, "air")
    box(-6, 4, 13, 5, 4, 16, "stone_bricks")
    for lane, x in enumerate((-4, 0, 4)):
        put(x, 11, -27, mod + "spring_vent", facing="south")
        intake(x, 11, -27, lane, True)
        box(x - 1, 11, -26, x, 11, -25, "air")
        put(x, 11, -24, mod + "sluice_gate", facing="south", opening="4")
        for i in range(36):
            y, z = 11 - i // 6, i - 23
            if z < -8:
                box(x - 1, y - 1, z, x + 1, 15, z, "air")
            if i % 6 in (0, 5):
                box(x, 0 if z < -8 else 4, z, x, y - 1, z, mod + "sugi_log")
            put(x, y - 1, z, mod + "sugi_planks")
            put(x, y, z, mod + "flume", facing="south", branch="1", open_front="true", open_back="true")
            marker(x, y, z, lane, town_segment=i, ManualPorts=1)
        put(x, 4, 13, mod + "bath_spout", facing="south")
        box(x - 1, 4, 14, x, 4, 15, "air")
        put(x, 3, 13, "copper_block")
        marker(x, 3, 13, lane, town_heat=1)
    box(6, 4, 13, 9, 4, 16, mod + "hinoki_planks")
    box(7, 4, 14, 8, 4, 15, "air")
    put(7, 4, 16, mod + "bath_spout", facing="north")
    intake(7, 4, 16, 2)
    for x in (7, 8):
        put(x, 4, 12, mod + "bath_stool")


def details():
    # A projecting cross-gable over the entrance, tiled ridge caps, lanterns
    # and two raised lantern roofs over the bathing halls.
    for x in range(-10, 11):
        h = 19 - abs(x) // 2
        box(x, 11, 20, x, h - 1, 20, "calcite" if x % 4 else beam)
        box(x, h, 19, x, h, 34, roof)
        put(x, h + 1, 19, "deepslate_tile_slab")
        put(x, h - 1, 20, trim)
        put(x, 14, 20, trim)
        if x % 2 == 0:
            lamp(x, 10, 20)
    for x in (-10, 10):
        box(x, 4, 20, x, 14, 20, beam)
    for i in (-1, 1):
        box(7 * i, 4, 22, 7 * i, 9, 22, beam)
        for j in range(5):
            put((7 - j) * i, 10 + j // 2, 20, trim)
        cx = i * 20
        for z, h in ((48, 17), (65, 20)):
            box(cx - 14, h - 2, z - 3, cx + 14, h + 2, z + 3, "glass")
            for x in range(cx - 14, cx + 15, 4):
                for v in (-3, 3):
                    box(x, h, z + v, x, h + 2, z + v, beam)
            for v in range(-4, 5):
                box(cx - 15, h + 4 - abs(v) // 2, z + v, cx + 15, h + 4 - abs(v) // 2, z + v, "dark_prismarine")
            box(cx - 15, h + 5, z, cx + 15, h + 5, z, roof)
            box(cx - 13, h - 3, z - 2, cx + 13, h + 1, z + 2, "air")
        pool = 25 * i
        for x in range(pool - 7, pool + 8):
            for z in range(60, 71):
                put(x, 3, z, "sea_lantern" if x % 4 == 0 and z in (61, 69) else "prismarine_bricks")
            put(x, 5, 74, "blue_concrete")
            for y in range(5, 10):
                put(x, y, 75, wood)
        # Timber privacy screen, irregular rock rim and low garden lights.
        for x in range(cx - 18, cx + 19):
            put(x, 8, 88, trim)
            if x % 4 == 0:
                box(x, 4, 88, x, 8, 88, beam)
            elif x % 3 == 0:
                box(x, 5, 88, x, 7, 88, mod + "bamboo_blind", facing="north")
        for dx in (-7, -6, 5, 6, 7):
            for z in (77, 85):
                if abs(dx) + (z == 85) > 6:
                    box(pool + dx, 4, z, pool + dx, rng.randint(5, 6), z, "polished_tuff")
        for dx in (-5, 5):
            put(pool + dx, 5, 86, mod + "stone_lantern")
            put(pool + dx, 3, 84, "sea_lantern")
        for z in range(76, 87):
            x = pool + i * 8
            box(x, 4, z, x, rng.randint(4, 6), z, rng.choice([stone, "polished_tuff", "cobblestone"]))
            if z % 3:
                put(x + i, 5, z, "azalea_leaves", persistent="true")
        # Small gardens between the changing wings and the lane.
        for x in range(12, 36):
            for z in range(18, 23):
                if (x - 23) ** 2 + ((z - 20) * 4) ** 2 < 95:
                    put(x * i, 3, z, "moss_block")
                    if z == 20:
                        put(x * i, 4, z, "flowering_azalea_leaves", persistent="true")
        put(i * 22, 4, 19, mod + "shishi_odoshi")
        box(i * 22 - 2, 3, 18, i * 22 + 2, 3, 18, "water")
        for x in (14, 30):
            put(i * x, 4, 20, mod + "stone_lantern")
        # Tall river lamps and a flowering bank beyond the bridge.
        for z in (-83, -68, -48, -34):
            x = round(3 * math.sin((z + 34) / 8)) + i * 6
            box(x, 4, z, x, 7, z, "dark_oak_fence")
            put(x, 8, z, "shroomlight")
            put(x, 9, z, "dark_oak_slab")
        for z in (-87, -58):
            tree(i * 9, 3, z, True)
    # Pillared spillway at the head of the main street
    for x in range(-10, 11):
        h = 10 - abs(x) // 3
        box(x, 4, -30, x, 10, -30, beam if x % 4 == 0 else "mossy_stone_bricks")
        box(x, 11, -30, x, 11, -29, mod + "bamboo_fence", facing="north")
        if x % 4 == 0:
            put(x, 11, -30, mod + "stone_lantern")
        if abs(x) < 6:
            box(x, 4, -31, x, h, -31, "tuff")
            put(x, 3, -31, "stone_bricks")


def check_facilities():
    # Flood-fill the final layout, including adjacent rooms and tile seams.
    for side in (-1, 1):
        for start, capacity in [
            ((side * 25, 4, 70), 165),
            ((side * 25, 4, 85), 129),
            ((side * 7 - 2, 5, 62), None),
        ]:
            queue = [start]
            visited = {start}
            while queue:
                x, y, z = queue.pop()
                for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, 1, 0), (0, -1, 0)):
                    # Vanilla ore features run after structures. Raw stone cannot seal a bath.
                    if capacity and dy <= 0:
                        material = cells[x+dx, y+dy, z+dz][0]
                        assert material not in {"minecraft:" + b for b in ("stone", "andesite", "tuff", "diorite", "granite", "deepslate")}, (start, material)
                    if capacity and dy:
                        continue
                    pos = (x + dx, y + dy, z + dz)
                    if pos not in visited and cells[pos][0] == "minecraft:air":
                        queue.append(pos)
                        visited.add(pos)
                        assert len(visited) <= (capacity or 63), ("leak", start, pos)
            if capacity:
                assert len(visited) == capacity, (start, len(visited))
            else:
                assert 30 + 1900 / len(visited) >= 60


def check_walkways():
    """Catch blocked entries in the final town. Allow doors and one-block steps."""
    walkable = {"air", "spruce_door", "noren", "men_noren", "women_noren", "duckboard", "green_carpet"}

    def clear(x, y, z):
        block = cells.get((x, y, z), ("minecraft:air",))[0]
        return block.split(":")[1] in walkable

    queue = [(0, 4, 23)]
    seen = set(queue)
    while queue:
        x, y, z = queue.pop()
        for dx, dz in ((1, 0), (0, 1), (-1, 0), (0, -1)):
            for h in range(max(y - 1, 1), min(y + 2, 35)):
                pos = (x + dx, h, z + dz)
                if pos in seen or not clear(*pos) or not clear(x + dx, h + 1, z + dz):
                    continue
                if clear(x + dx, h - 1, z + dz) or (h > y and not clear(x, y + 2, z)):
                    continue
                queue.append(pos)
                seen.add(pos)
    targets = [r[:3] for r in residents]
    for side in (-1, 1):
        for x, y, z in ((20, 4, 41), (7, 4, 63), (25, 4, 66), (25, 4, 81), (68, 12, 5), (7, 4, 76)):
            targets.append((side * x, y, z))
    assert not set(targets) - seen, ("unreachable", set(targets) - seen)


def save():
    out = Path("src/main/resources/data/create_hot_springs/structure/onsen_town")
    out.mkdir(exist_ok=True)
    tiles = {(i, j): Structure(32, 36, 32) for i in range(6) for j in range(6)}
    for (x, y, z), (name, state) in sorted(cells.items(), key=lambda item: item[0][1]):
        tiles[x // 32 + 3, z // 32 + 3].block(x % 32, y, z % 32, name, **state)
    for (i, j), tile in tiles.items():

        def inside(x, z):
            return x // 32 + 3 == i and z // 32 + 3 == j

        entities = [villager(x % 32, y, z % 32, job) for x, y, z, job in residents if inside(x, z)]
        local = {(x % 32, y, z % 32): tag for (x, y, z), tag in tags.items() if inside(x, z)}
        (out / f"{i}_{j}.nbt").write_bytes(tile.encode(entities, local))


if __name__ == "__main__":
    landscape()
    bathhouse()
    springs()
    details()
    check_facilities()
    check_walkways()
    save()
