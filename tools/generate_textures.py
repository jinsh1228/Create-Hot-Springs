#!/usr/bin/env python3
"""Draws the 16x16 textures of Create: Hot Springs and writes them to the assets and to art/ (the production data).

The pixels are written out here so that a texture can be changed and drawn again; art/<name>/ keeps a copy with its spec.
Usage: python3 tools/generate_textures.py
"""
import pathlib
import math
import random

from PIL import Image

from roughness import roughen

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/japanese_hot_springs/textures"

COPPER = {"k": (74, 38, 24), "d": (122, 64, 40), "m": (180, 104, 63), "l": (227, 154, 106), "h": (243, 192, 143)}
STEEL = {"k": (44, 46, 52), "d": (78, 82, 90), "m": (120, 126, 134), "l": (164, 170, 176), "h": (204, 210, 214)}
BRASS = {"k": (84, 56, 20), "d": (140, 96, 34), "m": (196, 146, 56), "l": (232, 192, 92), "h": (250, 228, 150)}
OTHER = {
    ".": None,
    "r": (150, 36, 32), "R": (204, 64, 52),          # valve wheel, seal
    "w": (236, 232, 220), "W": (250, 248, 240), "g": (196, 190, 176), "i": (120, 116, 108),  # paper
    "b": (150, 196, 214), "B": (196, 226, 236), "q": (108, 150, 170),  # bottle water
    "c": (150, 110, 70), "C": (190, 150, 100),       # cork
    "x": (24, 20, 18),                               # pipe interior
    "s": (220, 230, 236), "S": (172, 190, 200),      # glass
    "n": (214, 40, 36),                              # needle
    "f": (250, 244, 220),                            # dial face
}


def draw(rows, colors):
    """Rows of characters (16x16 for blocks and items, 18x18 for effect icons), each a key of colors ('.' is transparent)."""
    image = Image.new("RGBA", (len(rows[0]), len(rows)), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, cell in enumerate(row):
            color = colors.get(cell)
            if color is not None:
                image.putpixel((x, y), color + (255,))
    return image


def plate(material, rivets=True, seam=True):
    """A riveted metal plate with a darker frame."""
    m = material
    image = Image.new("RGBA", (16, 16), m["m"] + (255,))
    for i in range(16):
        image.putpixel((i, 0), m["l"] + (255,))
        image.putpixel((0, i), m["l"] + (255,))
        image.putpixel((i, 15), m["d"] + (255,))
        image.putpixel((15, i), m["d"] + (255,))
    for y in range(1, 15):
        for x in range(1, 15):
            if (x * 7 + y * 3) % 11 == 0:
                image.putpixel((x, y), m["l"] + (255,))
            elif (x * 5 + y * 9) % 13 == 0:
                image.putpixel((x, y), m["d"] + (255,))
    if seam:
        for y in range(1, 15):
            image.putpixel((7, y), m["d"] + (255,))
            image.putpixel((8, y), m["l"] + (255,))
    if rivets:
        for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
            image.putpixel((x, y), m["h"] + (255,))
            image.putpixel((x + 1, y + 1) if x < 13 else (x - 1, y + 1), m["k"] + (255,))
    return image


STONE = {"k": (88, 88, 90), "d": (122, 122, 124), "m": (158, 158, 160), "l": (184, 184, 186), "h": (206, 206, 208)}


def stone(seed=0):
    """Smooth stone with a little grain and a lighter rim along the top edge."""
    image = Image.new("RGBA", (16, 16), STONE["m"] + (255,))
    for y in range(16):
        for x in range(16):
            n = (x * 37 + y * 61 + seed * 17) % 23
            if n == 0:
                image.putpixel((x, y), STONE["l"] + (255,))
            elif n == 7:
                image.putpixel((x, y), STONE["d"] + (255,))
    for i in range(16):
        image.putpixel((i, 0), STONE["h"] + (255,))
        image.putpixel((i, 15), STONE["d"] + (255,))
    return image


def bath_spout_side():
    image = stone(1)
    # A copper band under the rim: the pipe inside the spout.
    for x in range(16):
        for y, shade in ((2, "l"), (3, "m"), (4, "d")):
            image.putpixel((x, y), COPPER[shade] + (255,))
    return image


def bath_spout_front():
    """The face into the bath: the copper mouth the water falls from, at the height of the lip (uv 5..11, 3..5)."""
    image = bath_spout_side()
    for y in range(2, 7):
        for x in range(4, 12):
            edge = x in (4, 11) or y in (2, 6)
            image.putpixel((x, y), (COPPER["h"] if edge and y == 2 else COPPER["d"] if edge else OTHER["x"]) + (255,))
    return image


def bath_spout_top():
    image = stone(2)
    for i in range(16):
        image.putpixel((0, i), STONE["h"] + (255,))
        image.putpixel((15, i), STONE["d"] + (255,))
    # An inlet a pipe from above meets.
    for y in range(5, 11):
        for x in range(5, 11):
            edge = x in (5, 10) or y in (5, 10)
            image.putpixel((x, y), (COPPER["l"] if edge else OTHER["x"]) + (255,))
    return image


def bath_spout_lip():
    return plate(COPPER, rivets=False, seam=False)


def bath_drain_top():
    """A steel grate set in the stone of the floor."""
    image = stone(3)
    for y in range(3, 13):
        for x in range(3, 13):
            edge = x in (3, 12) or y in (3, 12)
            if edge:
                image.putpixel((x, y), STEEL["l"] + (255,))
            elif x % 2 == 0:
                image.putpixel((x, y), OTHER["x"] + (255,))
            else:
                image.putpixel((x, y), STEEL["m"] + (255,))
    return image


def bath_drain_side():
    image = stone(4)
    for x in range(16):
        for y, shade in ((11, "l"), (12, "m"), (13, "d")):
            image.putpixel((x, y), COPPER[shade] + (255,))
    return image


EFFECT = {
    ".": None,
    "k": (40, 30, 28),
    "o": (242, 176, 107), "O": (250, 214, 160), "y": (196, 120, 60),     # afterglow: a warm towel
    "r": (232, 106, 58), "R": (252, 170, 100), "e": (160, 50, 30),        # warmth: a flame
    "c": (124, 214, 224), "C": (200, 240, 246), "b": (60, 140, 170),      # refreshed: a drop
    "p": (216, 74, 106), "P": (250, 150, 170), "w": (250, 250, 250), "s": (200, 210, 214),  # overheated: a thermometer
}


def effect_afterglow():
    return draw([
        "..................",
        "....s......s......",
        ".....s......s.....",
        "....s......s......",
        ".....s......s.....",
        "..................",
        "..kkkkkkkkkkkkkk..",
        "..kOOOOOOOOOOOOk..",
        "..koooooooooooOk..",
        "..kyyyyyyyyyyyok..",
        "..kOOOOOOOOOOOOk..",
        "..koooooooooooOk..",
        "..kyyyyyyyyyyyok..",
        "..kOOOOOOOOOOOOk..",
        "..koooooooooooOk..",
        "..kkkkkkkkkkkkkk..",
        "..................",
        "..................",
    ], EFFECT)


def effect_warmth():
    return draw([
        "..................",
        "........k.........",
        ".......krk........",
        ".......krk........",
        "......krrk........",
        "......krrrk.k.....",
        ".....krrrrkkrk....",
        ".....krrRrrrrk....",
        "....krrRRrrrrrk...",
        "....krRRRRrrrrk...",
        "...krrRRRRRrrrk...",
        "...krRRRRRRRrrk...",
        "...krRRRwwRRrrk...",
        "...krrRRwwRRrek...",
        "....kerRRRRreek...",
        ".....keeeeeeek....",
        "......kkkkkkk.....",
        "..................",
    ], EFFECT)


def effect_refreshed():
    return draw([
        "..................",
        "........kk........",
        "........kk........",
        ".......kcck.......",
        ".......kcck.......",
        "......kccCck......",
        "......kcCCck......",
        ".....kccCCcck.....",
        ".....kcCCCccck....",
        "....kccCCccccck...",
        "....kcCCcccccck...",
        "....kcCccccccbk...",
        "....kcccccccbbk...",
        ".....kccccccbk....",
        ".....kbccccbbk....",
        "......kbbbbbk.....",
        ".......kkkkk......",
        "..................",
    ], EFFECT)


def effect_overheated():
    return draw([
        "..................",
        "........kkk.......",
        ".......kwwwk......",
        ".......kwpwk..k...",
        ".......kwpwk.kPk..",
        ".......kwpwk..k...",
        ".......kwpwk......",
        ".......kwpwk..k...",
        ".......kwpwk.kPk..",
        ".......kwpwk..k...",
        "......kkwpwkk.....",
        ".....kpppppppk....",
        ".....kpPPpppppk...",
        ".....kpPppppppk...",
        ".....kpppppppk....",
        "......kkpppkk.....",
        "........kkk.......",
        "..................",
    ], EFFECT)


IRON = {"k": (38, 41, 46), "d": (56, 60, 66), "m": (74, 79, 86), "l": (94, 100, 107), "h": (122, 128, 134)}
PUMP = {"k": (24, 50, 40), "d": (34, 70, 55), "m": (45, 90, 71), "l": (61, 110, 88), "h": (92, 140, 116)}
BRONZE = {"k": (98, 60, 42), "d": (134, 80, 55), "m": (166, 102, 70), "l": (190, 124, 86), "h": (212, 152, 112)}


def cylinder(shades, seed, worn=0.0, rings=()):
    """The side of a round body eight pixels wide in the middle of the tile: bright a little left of the middle, dark to the sides."""
    order = "kdmlh"
    across = [0, 0, 1, 1, 1, 2, 3, 4, 3, 2, 2, 1, 1, 0, 0, 0]
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            tone = across[x]
            n = (x * 53 + y * 97 + (x ^ y * 5) * 29 + seed * 41) % 37
            tone += 1 if n == 0 else -1 if n in (9, 23) else 0
            if y in rings:
                tone += 1
            elif y - 1 in rings:
                tone -= 1
            image.putpixel((x, y), shades[order[max(0, min(4, tone))]] + (255,))
            if worn and (x * 31 + y * 17 + (x * y) % 11 * 7 + seed) % 41 < worn * 41:
                image.putpixel((x, y), BRONZE["d"] + (255,))
    return image


def cast(shades, seed, speck=5):
    """A cast surface: calm, with a light upper edge and a few soft marks."""
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = (x * 43 + y * 71 + (x * y + seed) % 13 * 11) % 47
            image.putpixel((x, y), shades["l" if n < speck - 2 else "d" if n > 47 - speck else "m"] + (255,))
    return image


def wellhead_casing():
    """The copper casing, with the green of old copper in the seams above and below the ports."""
    image = cylinder(BRONZE, 3, rings=(4, 13))
    for x, y in ((5, 5), (6, 5), (9, 5), (10, 5), (4, 6), (11, 6), (5, 14), (7, 14), (8, 14), (10, 14), (4, 12), (11, 13)):
        image.putpixel((x, y), (96, 134, 112, 255))
    return image


def wellhead_flange():
    return cast(IRON, 2)


def wellhead_bolt():
    return cast(BRASS, 1, 3)


def wellhead_outlet():
    """The face of a port, uv 4..12: an iron flange with four bolts round a dark opening."""
    image = cast(IRON, 5)
    for y in range(4, 12):
        for x in range(4, 12):
            distance = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** .5
            if distance < 2.3:
                image.putpixel((x, y), OTHER["x"] + (255,))
            elif distance < 3.3:
                image.putpixel((x, y), BRONZE["l" if x + y < 15 else "d"] + (255,))
            elif x in (4, 11) and y in (4, 11):
                image.putpixel((x, y), BRASS["l"] + (255,))
            elif x == 4 or y == 4:
                image.putpixel((x, y), IRON["l"] + (255,))
            elif x == 11 or y == 11:
                image.putpixel((x, y), IRON["d"] + (255,))
    return image


def well_handle_body():
    """Green enamel on cast iron."""
    return cylinder(PUMP, 7, worn=.03, rings=(5,))


def well_handle_rim():
    image = cast(PUMP, 4)
    for i in range(16):
        image.putpixel((i, 1), PUMP["l"] + (255,))
        image.putpixel((i, 3), PUMP["d"] + (255,))
    return image


def well_handle_iron():
    return cast(IRON, 9, 7)


def well_handle_inside():
    """Looking into the pump: water in the dark."""
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            image.putpixel((x, y), ((26, 44, 48) if (x * 5 + y * 9) % 14 else (52, 82, 88)) + (255,))
    return image


def valley_ground(seed, tones, cracks=0, grain=.5):
    """Weathered ground that joins without a seam: broad soft patches in close tones, a little grain, and hair cracks in rock."""
    import random
    rng = random.Random(seed)
    grids = [(size, [[rng.random() for _ in range(size)] for _ in range(size)]) for size in (4, 8)]

    def field(grid, size, x, y):
        u, v = x / 16 * size, y / 16 * size
        i, k = int(u), int(v)
        fu, fv = u - i, v - k
        a, b = grid[k % size][i % size], grid[k % size][(i + 1) % size]
        c, d = grid[(k + 1) % size][i % size], grid[(k + 1) % size][(i + 1) % size]
        return (a * (1 - fu) + b * fu) * (1 - fv) + (c * (1 - fu) + d * fu) * fv

    image = Image.new("RGBA", (16, 16))
    values = [[.6 * field(grids[0][1], 4, x, y) + .4 * field(grids[1][1], 8, x, y) + grain * (rng.random() - .5) * .4 for x in range(16)] for y in range(16)]
    order = sorted(value for row in values for value in row)
    for y in range(16):
        for x in range(16):
            rank = order.index(values[y][x]) / len(order)
            shade = 0 if rank < .1 else 1 if rank < .42 else 2 if rank < .82 else 3
            image.putpixel((x, y), tones[shade] + (255,))
    for _ in range(cracks):
        x, y = rng.randrange(16), rng.randrange(16)
        for _ in range(rng.randrange(4, 8)):
            image.putpixel((x % 16, y % 16), tones[0] + (255,))
            image.putpixel((x % 16, (y + 1) % 16), tones[3] + (255,))
            x += 1
            y += rng.choice((-1, 0, 0, 1))
    return image


SILICA_ROCK = [(186, 180, 166), (201, 196, 183), (210, 205, 193), (222, 218, 207)]
RUSTY_ROCK = [(132, 88, 62), (150, 104, 74), (163, 117, 85), (180, 138, 105)]
ALTERED_CLAY = [(178, 156, 116), (190, 169, 129), (199, 180, 142), (210, 194, 160)]
FUMAROLE_ASH = [(160, 156, 147), (171, 167, 158), (179, 175, 166), (190, 187, 178)]


def geothermal_meter():
    colors = dict(OTHER)
    colors.update({"1": BRASS["k"], "2": BRASS["d"], "3": BRASS["m"], "4": BRASS["l"], "5": BRASS["h"], "6": STEEL["d"], "7": STEEL["l"]})
    return draw([
        "......6776......",
        "......6776......",
        ".....111111.....",
        "...1134444311...",
        "..13ffffffff31..",
        "..3ffffffffff3..",
        ".13fffffffnff31.",
        ".14ffffffnfff41.",
        ".14fffffnffff41.",
        ".13ffff6fffff31.",
        "..3ffffffffff3..",
        "..13ffffffff31..",
        "...1132222311...",
        "....12333321....",
        ".....111111.....",
        "................",
    ], colors)


def thermometer():
    colors = dict(OTHER)
    colors.update({"1": BRASS["k"], "2": BRASS["d"], "3": BRASS["m"], "5": BRASS["h"], "6": STEEL["d"], "7": STEEL["l"]})
    return draw([
        "..........ss....",
        ".........sbs....",
        "........sBns....",
        ".......sBnS.....",
        "......sBnS......",
        ".....sBnS.......",
        "....sBnS........",
        "...sBnS.........",
        "..sBnS..........",
        "..snS...........",
        ".snnS...........",
        ".snnS...........",
        ".SnnS...........",
        "..SS............",
        "................",
        "................",
    ], colors)


def spring_analyzer():
    colors = dict(OTHER)
    colors.update({"1": BRASS["k"], "2": BRASS["d"], "3": BRASS["m"], "5": BRASS["h"], "6": STEEL["d"], "7": STEEL["l"]})
    return draw([
        ".........6776...",
        ".........6776...",
        "........666666..",
        ".......1333311..",
        "......13555531..",
        ".....135bbb531..",
        "....135bqBb531..",
        "...135bBqb531...",
        "..135bbbb531....",
        "..135555531.....",
        "..13333331......",
        "..132r231.......",
        "..132231........",
        "..11111.........",
        "...666..........",
        "...666..........",
    ], colors)


def hot_spring_sample():
    return draw([
        "................",
        "......cCCc......",
        "......cCCc......",
        "......sSSs......",
        ".......ss.......",
        "......s..S......",
        ".....s....S.....",
        "....sBBBBBBS....",
        "....sbBBbbbS....",
        "....sbbbbbbS....",
        "....sbbqbbbS....",
        "....sbbbbqbS....",
        "....sqbbbbbS....",
        ".....sqqqqS.....",
        "......SSSS......",
        "................",
    ], OTHER)


def analysis_sheet():
    return draw([
        "................",
        "...gwwwwwwwwg...",
        "...wWWWWWWWWw...",
        "...wWiiiiiiWw...",
        "...wWWWWWWWWw...",
        "...wWiiWiiiWw...",
        "...wWiiWiiiWw...",
        "...wWiiWiiiWw...",
        "...wWiiWiiiWw...",
        "...wWiiWiiiWw...",
        "...wWWWWWWWWw...",
        "...wWiiiiRRWw...",
        "...wWWWWWRRWw...",
        "...wWWWWWWWWw...",
        "...gwwwwwwwwg...",
        "................",
    ], OTHER)


HINOKI = {"k": (120, 88, 52), "d": (176, 138, 88), "m": (214, 182, 128), "l": (234, 208, 160), "h": (246, 228, 190)}


def hinoki(seed=0, vertical=False):
    """Pale hinoki boards: fine grain along the boards and a darker gap every four pixels."""
    image = Image.new("RGBA", (16, 16), HINOKI["m"] + (255,))
    for y in range(16):
        for x in range(16):
            a, b = (x, y) if not vertical else (y, x)
            n = (a * 3 + b * 29 + seed * 11) % 17
            if b % 4 == 3:
                shade = "d"
            elif n == 0 or n == 5:
                shade = "l"
            elif n == 9:
                shade = "d"
            elif b % 4 == 0:
                shade = "h"
            else:
                shade = "m"
            image.putpixel((x, y), HINOKI[shade] + (255,))
    return image


def bath_cover():
    """Hinoki boards laid across the bath, with two cleats and a finger hole to lift them by."""
    image = hinoki(1)
    for y in range(16):
        for x in (3, 12):
            image.putpixel((x, y), HINOKI["k"] + (255,))
            image.putpixel((x + 1, y), HINOKI["d"] + (255,))
    for x, y in ((7, 7), (8, 7), (7, 8), (8, 8)):
        image.putpixel((x, y), HINOKI["k"] + (255,))
    return image


YUNOHANA = {"y": (236, 228, 168), "Y": (250, 246, 210), "o": (214, 200, 120)}


CRYSTAL = {"Y": (252, 248, 214), "y": (240, 228, 150), "o": (222, 200, 96), "s": (186, 160, 56), "d": (140, 120, 44)}


def yunohana_block():
    """Yunohana crust: calm, pale sulfur-yellow layers with a few soft pale lumps, like the smooth crust a sulfur spring leaves."""
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            # Gentle wavy layers, two pixels thick, in three close tones.
            band = (y + (1 if (x // 4) % 2 else 0)) // 2 % 4
            shade = "y" if band in (0, 2) else "Y" if band == 1 else "o"
            image.putpixel((x, y), CRYSTAL[shade] + (255,))
    # A few pale lumps, each with a lit top-left pixel and a soft shadow on the other side.
    for cx, cy in ((3, 3), (11, 5), (6, 11), (13, 13)):
        for dx, dy, shade in ((0, 0, "Y"), (1, 0, "Y"), (0, 1, "y"), (1, 1, "o")):
            image.putpixel((cx + dx, cy + dy), CRYSTAL[shade] + (255,))
    return image


def yunohana_crust():
    """The crust on the boards of a flume, at the flume's own pixel size: a calm pale yellow with a few lighter and darker flecks."""
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = (x * 71 + y * 113 + (x ^ y) * 37 + (x * y) % 7 * 19) % 31
            shade = "Y" if n < 3 else "o" if n > 27 else "y"
            image.putpixel((x, y), CRYSTAL[shade] + (255,))
    return image


SULFUR = {"W": (255, 252, 196), "Y": (255, 236, 84), "y": (246, 208, 40), "o": (218, 166, 22), "d": (160, 112, 16)}


def sulfur_crystal(age):
    """Stout, glassy sulfur prisms fanning out from the bottom of the tile, brighter than the crusty pale yunohana."""
    # (column at the base, lean in columns over the height, height, half width), back to front.
    crystals = [
        [(7, 1, 5, 1)],
        [(6, -2, 7, 1), (9, 2, 6, 1)],
        [(5, -3, 9, 1), (11, 3, 8, 1), (8, 1, 11, 2)],
        [(4, -3, 9, 1), (12, 3, 10, 1), (6, -2, 13, 1), (9, 1, 15, 2), (12, 1, 6, 1)],
    ][age]
    image = Image.new("RGBA", (16, 16))
    for base, lean, height, half in crystals:
        for row in range(height):
            centre = base + round(lean * row / height)
            left = height - 1 - row
            width = min(half, left)
            for x in range(centre - width, centre + width + 1):
                if not 0 <= x < 16:
                    continue
                shade = "W" if x == centre - width and width else "o" if x == centre + width and width else "Y"
                if left == 0:
                    shade = "W"
                elif row == 0:
                    shade = "d"
                elif row < 3 and shade == "Y":
                    shade = "y"
                image.putpixel((x, 15 - row), SULFUR[shade] + (255,))
    return image


DRIPSTONE = [(134, 107, 92), (124, 98, 84), (145, 117, 99), (156, 128, 106)]


def dripping_sinter(bottom):
    """Dripstone stained by the spring: ochre and white mineral streaks down the sides, wet hollows with bright rims beneath."""
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = (x * 53 + y * 97 + (x * y) % 11 * 23 + (y // 3) * 41) % 17
            image.putpixel((x, y), DRIPSTONE[0 if n < 8 else 1 if n < 12 else 2 if n < 15 else 3] + (255,))
    if bottom:
        for cx, cy in ((4, 4), (11, 3), (7, 10), (13, 12), (2, 12)):
            for dx in range(-1, 2):
                for dy in range(-1, 2):
                    rim = dx == -1 or dy == -1
                    shade = (208, 172, 118) if rim else (92, 104, 104)
                    if dx == 1 and dy == 1:
                        shade = (150, 190, 196)
                    image.putpixel(((cx + dx) % 16, (cy + dy) % 16), shade + (255,))
        return image
    for x, start, end, shade in ((1, 5, 15, 0), (2, 9, 15, 1), (5, 2, 15, 0), (6, 6, 15, 2), (9, 8, 15, 0), (10, 11, 15, 1), (12, 4, 15, 2), (13, 7, 15, 0)):
        tone = ((196, 156, 98), (222, 196, 150), (170, 124, 74))[shade]
        for y in range(start, end + 1):
            if (x * 7 + y * 5) % 9:
                image.putpixel((x, y), tone + (255,))
    return image


def steam_vent(top):
    """Heat-darkened rock. On top a jagged, glowing-hot crack with a sulfur crust round it."""
    tones = [(84, 80, 82), (76, 72, 75), (94, 89, 89), (68, 64, 68)]
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = (x * 61 + y * 89 + (x ^ (y * 3)) * 13) % 19
            image.putpixel((x, y), tones[0 if n < 8 else 1 if n < 13 else 2 if n < 16 else 3] + (255,))
    if not top:
        for x, reach in enumerate((2, 3, 1, 2, 4, 2, 1, 1, 3, 5, 2, 1, 2, 3, 1, 2)):
            for y in range(reach):
                image.putpixel((x, y), ((214, 196, 120) if y == 0 else (168, 146, 92)) + (255,))
        return image
    crack = [(2, 9), (3, 9), (4, 8), (5, 8), (5, 7), (6, 7), (7, 8), (8, 8), (8, 9), (9, 9), (10, 8), (11, 7), (12, 7), (13, 6), (7, 7), (8, 10),
        (8, 11), (9, 12), (6, 8), (9, 8)]
    for x, y in crack:
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                near = dx == 0 or dy == 0
                if near or (x + dx * 3 + y + dy) % 2:
                    image.putpixel((x + dx, y + dy), ((226, 206, 112) if near else (178, 156, 90)) + (255,))
    for x, y in crack:
        image.putpixel((x, y), ((38, 26, 26) if (x + y) % 3 else (112, 48, 26)) + (255,))
    return image


def yunohana_cluster(age):
    """Sulfur crystals standing on the bottom of the tile: one small bud at age 0, a crowd of tall, jagged crystals at age 3."""
    # (centre column, height in pixels, half width at the base) of each crystal, back to front.
    crystals = [
        [(8, 5, 1)],
        [(6, 6, 1), (10, 8, 2)],
        [(4, 7, 1), (8, 11, 2), (12, 8, 1)],
        [(3, 7, 1), (6, 10, 2), (9, 14, 2), (12, 10, 2), (14, 6, 1)],
    ][age]
    image = Image.new("RGBA", (16, 16))
    for centre, height, half in crystals:
        for row in range(height):
            y = 15 - row
            width = half if row < height * 0.45 else max(0, half - 1) if row < height - 1 else 0
            for x in range(centre - width, centre + width + 1):
                if not 0 <= x < 16:
                    continue
                shade = "Y" if x < centre else "s" if x > centre else "y"
                if row == 0:
                    shade = "d"
                elif row % 4 == 3 and x == centre:
                    shade = "o"
                image.putpixel((x, y), CRYSTAL[shade] + (255,))
    return image


def bath_filter_side():
    """A copper filter tank with a sight glass showing the sand bed."""
    image = plate(COPPER, rivets=True, seam=False)
    sand = [(214, 190, 140), (196, 170, 120), (230, 210, 164)]
    for y in range(4, 12):
        for x in range(5, 11):
            edge = x in (5, 10) or y in (4, 11)
            if edge:
                image.putpixel((x, y), STEEL["l"] + (255,))
            elif y < 7:
                image.putpixel((x, y), (150, 196, 214, 255))
            else:
                image.putpixel((x, y), sand[(x + y) % 3] + (255,))
    return image


def bath_filter_top():
    image = plate(STEEL, rivets=False, seam=False)
    for y in range(4, 12):
        for x in range(4, 12):
            if (x - 7.5) ** 2 + (y - 7.5) ** 2 < 14:
                image.putpixel((x, y), COPPER["m"] + (255,))
    for x, y in ((7, 7), (8, 8), (7, 8), (8, 7)):
        image.putpixel((x, y), OTHER["r"] + (255,))
    return image


def bath_filter_port(outlet):
    """A pipe port: the inlet at the back and the outlet at the front, told apart by a steel or brass ring."""
    full = plate(COPPER, rivets=False, seam=False)
    ring = BRASS if outlet else STEEL
    for y in range(5, 11):
        for x in range(5, 11):
            edge = x in (5, 10) or y in (5, 10)
            full.putpixel((x, y), (ring["l"] if edge else OTHER["x"]) + (255,))
    # An arrow above the port, pointing the way the water goes.
    for x, y in ((7, 2), (8, 2), (6, 3), (9, 3)) if outlet else ((6, 2), (9, 2), (7, 3), (8, 3)):
        full.putpixel((x, y), ring["h"] + (255,))
    return full


def notice_board():
    """A hinoki frame round a sheet of paper; the text is written by the renderer."""
    image = Image.new("RGBA", (16, 16), OTHER["W"] + (255,))
    for i in range(16):
        for frame in (0, 15):
            image.putpixel((i, frame), HINOKI["d"] + (255,))
            image.putpixel((frame, i), HINOKI["d"] + (255,))
        for frame in (1, 14):
            if 0 < i < 15:
                image.putpixel((i, frame), HINOKI["l"] + (255,))
                image.putpixel((frame, i), HINOKI["l"] + (255,))
    image.putpixel((7, 1), OTHER["R"] + (255,))
    image.putpixel((8, 1), OTHER["R"] + (255,))
    return image


def yunohana():
    return draw([
        "................",
        "................",
        "......YY........",
        ".....YyyY.......",
        "....YyyyyYY.....",
        "...YyyoyyyyY....",
        "...YyyyyyoyyY...",
        "..YyoyyyyyyyY...",
        "..YyyyyyoyyyyY..",
        "..YyyyyyyyyoyY..",
        "...YoyyyyyyyY...",
        "....YyyyoyyY....",
        ".....YYYYYY.....",
        "................",
        "................",
        "................",
    ], dict(OTHER, **YUNOHANA))


# The other kinds of yunohana: flakes of rust, chunks of lime, needles of alum and grains of silica. o light, y body, Y edge, d dark.
CLOUDY_MINERALS = {
    "iron": ({"o": (222, 146, 92), "y": (184, 101, 52), "Y": (122, 60, 30), "d": (92, 44, 26)}, [
        "................",
        "................",
        "......YY........",
        "....YYooY.......",
        "...YoyyyyYY.....",
        "....YyyyyooY....",
        "..YY.dYyyyyyY...",
        ".YooY.ddYyyyY...",
        ".YyyyYY..dYYd...",
        "..YyyyyY.YooY...",
        "...dYyyYYoyyyY..",
        ".....dYdYyyyyyY.",
        "......d..YyyyY..",
        "..........dYd...",
        "................",
        "................",
    ]),
    "lime": ({"o": (250, 246, 230), "y": (228, 217, 190), "Y": (176, 160, 126), "d": (138, 122, 92)}, [
        "................",
        "................",
        "................",
        ".....YYYY.......",
        "....YooooY......",
        "....YoyyyYYYY...",
        "....YyyyyYoooY..",
        "...YYYyyYYoyyY..",
        "..YooooYdYyyyY..",
        "..YoyyyyYdYyYd..",
        "..YyyyyyYYYYYY..",
        "..YyyyyYooooyY..",
        "...YYYYdYyyyyY..",
        "....ddd.dYYYYd..",
        "................",
        "................",
    ]),
    "alum": ({"o": (244, 252, 244), "y": (200, 226, 203), "Y": (132, 168, 140), "d": (92, 126, 104)}, [
        "................",
        ".......Y........",
        "......YoY.......",
        "......YoY..Y....",
        "..Y...YoyYYoY...",
        ".YoY..YoyYoyY...",
        ".YoyY.YoyYoyY...",
        "..YoyYYoyYoyY...",
        "..YoyYYoyooYYY..",
        "...YoyYoyoyYoyY.",
        "...YoyyoyoYoyY..",
        "....YoyoyooyY...",
        "....dYyyyyyYd...",
        ".....dYYYYYd....",
        "................",
        "................",
    ]),
    "silica": ({"o": (240, 252, 255), "y": (182, 220, 232), "Y": (112, 160, 182), "d": (78, 118, 142)}, [
        "................",
        "................",
        "................",
        ".......YY.......",
        "......YooY......",
        "......YoyY......",
        "....YY.YYdYY....",
        "...YooYYYYooY...",
        "...YoyyYooYyY...",
        "..YYyyYoyyyYYY..",
        ".YooYYYyyyYYooY.",
        ".YoyyYoYYYoYyyY.",
        ".YyyyYyyYyyYyyY.",
        "..YYYdYYdYYdYYd.",
        "................",
        "................",
    ]),
}


def cloudy_mineral(kind):
    colors, rows = CLOUDY_MINERALS[kind]
    return draw(rows, colors)


def mineral_tones(kind):
    """The four tones of a kind of yunohana, dark to light, without the outline colour of its item."""
    colors = CLOUDY_MINERALS[kind][0]
    body, light, edge = colors["y"], colors["o"], colors["Y"]
    return [tuple((a * 2 + b) // 3 for a, b in zip(body, edge)), tuple((a * 5 + b) // 6 for a, b in zip(body, edge)), body,
            tuple((a + b) // 2 for a, b in zip(body, light))]


def mineral_crust(kind):
    """The crust of a mineral on the boards of a flume: the flecks of the sulfur crust in the colours of the mineral."""
    dark, _, body, light = mineral_tones(kind)
    source = yunohana_crust()
    swap = {CRYSTAL["Y"]: light, CRYSTAL["y"]: body, CRYSTAL["o"]: dark}
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            image.putpixel((x, y), swap[source.getpixel((x, y))[:3]] + (255,))
    return image


# Lumps of each mineral, back to front, by age: (centre column, height, half width).
MINERAL_CLUSTERS = {
    # Low, broken flakes of rust.
    "iron": [[(7, 3, 2)], [(5, 4, 2), (10, 5, 2)], [(3, 5, 2), (12, 6, 2), (8, 8, 3)], [(2, 6, 2), (13, 7, 2), (5, 9, 2), (9, 11, 3)]],
    # Stout, blunt stacks of lime.
    "lime": [[(8, 4, 1)], [(5, 5, 1), (10, 7, 2)], [(3, 6, 1), (7, 10, 2), (12, 7, 1)], [(2, 6, 1), (13, 8, 1), (5, 11, 1), (9, 13, 2)]],
    # Thin needles of alum.
    "alum": [[(7, 5, 0), (9, 3, 0)], [(5, 6, 0), (8, 9, 0), (10, 5, 0)], [(3, 7, 0), (5, 10, 0), (8, 12, 1), (11, 9, 0), (13, 5, 0)],
             [(2, 7, 0), (4, 10, 0), (6, 13, 1), (9, 15, 1), (11, 9, 0), (12, 12, 0), (14, 6, 0)]],
    # Round beads of silica, heaped on each other.
    "silica": [[(8, 3, 1)], [(5, 4, 2), (10, 5, 2)], [(4, 5, 2), (12, 5, 2), (8, 9, 2)], [(3, 6, 2), (13, 7, 2), (6, 10, 2), (10, 13, 2)]],
}


def mineral_cluster(kind, age):
    colors = CLOUDY_MINERALS[kind][0]
    image = Image.new("RGBA", (16, 16))
    for centre, height, half in MINERAL_CLUSTERS[kind][age]:
        for row in range(height):
            left = height - 1 - row
            if kind == "iron":
                width = max(0, half - (0 if left > 2 else 2 - left) - (1 if row % 3 == 2 else 0))
            elif kind == "lime":
                width = half if left else max(0, half - 1)
            elif kind == "alum":
                width = half if row < height * .5 else 0
            else:
                width = half - (1 if left % 5 in (0, 4) else 0)
            shift = (-1 if row % 6 > 3 else 0) if kind == "iron" else 0
            for x in range(centre - width + shift, centre + width + shift + 1):
                if not 0 <= x < 16:
                    continue
                edge = x == centre + width + shift and width
                shade = "Y" if edge else "o" if x == centre - width + shift else "y"
                if kind == "alum" and not width:
                    shade = "o" if row > height * .6 else "y" if row > 1 or centre % 2 else "Y"
                if row == 0:
                    shade = "d"
                elif kind == "lime" and row % 4 == 3 or kind == "silica" and left % 5 == 4:
                    shade = "Y"
                elif left == 0:
                    shade = "o"
                image.putpixel((x, 15 - row), colors[shade] + (255,))
    return image


EGG = {"e": (240, 230, 214), "E": (252, 248, 240), "u": (200, 186, 166), "j": (246, 186, 52), "J": (252, 214, 110),
       "a": (250, 250, 246), "A": (230, 228, 220), "k": (70, 60, 50)}


def onsen_egg():
    """An onsen egg broken into a bowl: the soft white round a set yolk."""
    return draw([
        "................",
        "................",
        "................",
        "................",
        "......aaaa......",
        "....aaAAAAaa....",
        "...aAAjjjJAAa...",
        "...aAjjJJjjAa...",
        "...aAAjjjjAAa...",
        "..kkaaAAAAaakk..",
        "..kuuuuuuuuuuk..",
        "...kuuuuuuuuk...",
        "....kuuuuuuk....",
        ".....kkkkkk.....",
        "................",
        "................",
    ], EGG)


def boiled_egg():
    """A peeled boiled egg, cut to show the firm yolk."""
    return draw([
        "................",
        "................",
        "......kkkk......",
        ".....kEEEEk.....",
        "....kEEaaEEk....",
        "....kEajjaEk....",
        "...kEajJJjaEk...",
        "...kEajJJjaEk...",
        "...kEajjjjaEk...",
        "...kEEajjaEEk...",
        "...kEEaaaaEEk...",
        "....kEEEEEEk....",
        "....kAEEEEAk....",
        ".....kAAAAk.....",
        "......kkkk......",
        "................",
    ], EGG)


def effect_lightness():
    """A feather: lighter on the feet."""
    return draw([
        "..................",
        "..............kk..",
        ".............kCCk.",
        "............kCcCk.",
        "...........kCccCk.",
        "..........kCcccCk.",
        ".........kCcccCk..",
        "........kCcccCk...",
        ".......kCcccCk....",
        "......kCcccCk.....",
        ".....kCcccCk......",
        "....kCcccCk.......",
        "....kCccCk........",
        "...kbCCCk.........",
        "..kb.kkk..........",
        ".kb...............",
        ".k................",
        "..................",
    ], dict(EFFECT, c=(184, 224, 122), C=(224, 246, 190), b=(120, 150, 70)))


IRON = {"k": (22, 21, 23), "d": (34, 33, 36), "m": (49, 48, 51), "l": (68, 67, 71), "h": (98, 96, 100), "r": (78, 56, 44)}
# The rocks of a sauna stove, each on an 8x8 quarter of its texture: shadow, body, light and glint of olivine, gabbro, a warm and a pale stone.
SAUNA_ROCKS = [((58, 64, 58), (84, 92, 82), (108, 116, 102), (134, 140, 124)), ((50, 51, 56), (72, 73, 79), (94, 95, 102), (122, 123, 130)),
               ((70, 59, 53), (98, 84, 76), (122, 106, 96), (148, 132, 120)), ((84, 83, 80), (116, 114, 110), (142, 140, 135), (168, 166, 160))]


def blend(a, b, share):
    return tuple(round(x + (y - x) * share) for x, y in zip(a, b))


def cast_iron(seed):
    """Black cast iron: a sandy, matt skin with a few glints and a breath of rust near the bottom."""
    rng = random.Random(seed)
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            shade = rng.choices("mdl", (7, 2, 1.4))[0]
            if y > 11 and rng.random() < .07:
                shade = "r"
            image.putpixel((x, y), IRON[shade] + (255,))
    return image


def rim(image, box, light, dark):
    """A bevel along the inside of box (x0, y0, x1, y1, inclusive): light on the top and left, dark on the others."""
    x0, y0, x1, y1 = box
    for x in range(x0, x1 + 1):
        image.putpixel((x, y0), light + (255,))
        image.putpixel((x, y1), dark + (255,))
    for y in range(y0 + 1, y1):
        image.putpixel((x0, y), light + (255,))
        image.putpixel((x1, y), dark + (255,))


def sauna_stove_side():
    """The side of the firebox (u 2..14, v 7..15): a cast frame around a sunken panel with four upright ribs that give off the heat."""
    image = cast_iron(11)
    rim(image, (2, 7, 13, 14), IRON["h"], IRON["k"])
    rim(image, (3, 8, 12, 13), IRON["k"], IRON["l"])
    for x in (4, 6, 9, 11):
        for y in range(9, 13):
            image.putpixel((x, y), (IRON["h"] if y == 9 else IRON["l"]) + (255,))
            image.putpixel((x + (1 if x < 8 else -1), y), IRON["k"] + (255,))
    return image


def sauna_stove_front():
    """The front of the firebox. The door covers its middle; under it is the slot of the ash drawer."""
    image = cast_iron(12)
    rim(image, (2, 7, 13, 14), IRON["h"], IRON["k"])
    for x in range(5, 11):
        image.putpixel((x, 14), (IRON["k"] if x % 2 else IRON["l"]) + (255,))
    return image


def sauna_stove_frame():
    """The door frame and the plate and rails round the stones: iron rubbed bright along the edges."""
    image = cast_iron(13)
    for i in range(16):
        image.putpixel((i, 0), IRON["h"] + (255,))
        image.putpixel((0, i), IRON["h"] + (255,))
        image.putpixel((i, 15), IRON["d"] + (255,))
        image.putpixel((15, i), IRON["d"] + (255,))
    return image


def sauna_stove_glass():
    """The window of a cold stove (u 4..12, v 8..13): sooty glass over the charred ends of the last logs, and a slanting reflection."""
    rng = random.Random(14)
    image = Image.new("RGBA", (16, 16), (20, 18, 19, 255))
    for y in range(16):
        for x in range(16):
            if rng.random() < .3:
                image.putpixel((x, y), (26, 24, 24, 255))
    for x, y in ((5, 12), (6, 12), (7, 12), (9, 12), (10, 12), (6, 11), (8, 11), (9, 11)):
        image.putpixel((x, y), (58, 48, 44, 255) if (x + y) % 2 else (42, 35, 33, 255))
    for x, y in ((10, 8), (9, 9), (8, 10), (11, 8), (10, 9)):
        image.putpixel((x, y), (56, 60, 66, 255))
    return image


FIRE_FRAMES = 12


def sauna_stove_fire():
    """The window of a burning stove, one frame of 16x16 below the other: tongues of flame that rise and fall over glowing logs."""
    image = Image.new("RGBA", (16, 16 * FIRE_FRAMES), (46, 16, 8, 255))
    ramp = [(58, 19, 9), (122, 38, 12), (196, 74, 18), (238, 128, 34), (252, 184, 72), (255, 230, 148)]
    for frame in range(FIRE_FRAMES):
        turn = 2 * math.pi * frame / FIRE_FRAMES
        for x in range(16):
            tall = 4.7 + 1.1 * math.sin(turn + x * 1.7) + .9 * math.sin(2 * turn - x * 2.6 + 1) - .09 * (x - 7.5) ** 2 * .6
            for y in range(16):
                above = 12.5 - y
                heat = 5.4 * (1 - above / max(tall, .6) * .85) if above > 0 else 5
                heat += .5 * math.sin(turn * 2 + x * 2.1 + y * 1.3)
                image.putpixel((x, y + 16 * frame), ramp[max(0, min(5, round(heat)))] + (255,))
        # The logs: charred bark with the embers breathing in its cracks.
        for x in range(4, 12):
            glow = .5 + .5 * math.sin(turn + x * 2.4)
            log = (60, 26, 16) if x in (4, 7, 8, 11) else blend((150, 48, 16), (250, 150, 50), glow)
            image.putpixel((x, 12 + 16 * frame), log + (255,))
    return image


def sauna_stones(hot):
    """The skin of the rocks on the stove. The side of a rock ends at the bottom of its quarter, where a hot one glows from the fire under it."""
    image = Image.new("RGBA", (16, 16))
    for quarter, tones in enumerate(SAUNA_ROCKS):
        rng = random.Random(40 + quarter)
        qx, qy = quarter % 2 * 8, quarter // 2 * 8
        patches = [(rng.uniform(0, 8), rng.uniform(0, 8), rng.choice((0, 1, 1, 2, 2, 3))) for _ in range(11)]
        for y in range(8):
            for x in range(8):
                nearest = min(patches, key=lambda p: (p[0] - x) ** 2 + (p[1] - y) ** 2)
                tone = tones[max(0, min(3, nearest[2] + (rng.random() < .12) - (rng.random() < .12)))]
                if hot and y >= 5:
                    share = (.22, .5, .8)[y - 5] + rng.uniform(-.12, .12)
                    tone = blend(tone, (226, 84, 26), max(0, min(1, share)))
                image.putpixel((qx + x, qy + y), tone + (255,))
    return image


def sauna_embers(heat):
    """What shows between the rocks: black iron, a dull red when they are warm, and a bright uneven glow when they are hot."""
    rng = random.Random(50)
    ramp = [[(20, 19, 20), (30, 28, 29)], [(66, 20, 12), (98, 30, 14), (44, 17, 13)], [(232, 92, 24), (252, 150, 48), (196, 58, 18), (255, 198, 96)]][heat]
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            image.putpixel((x, y), rng.choice(ramp) + (255,))
    return image


def sauna_bench():
    """The slats of a sauna bench along u: pale, close-grained aspen with rounded edges, a dark gap below each of the three boards."""
    rng = random.Random(61)
    image = Image.new("RGBA", (16, 16))
    tones = ((214, 184, 142), (222, 194, 152), (206, 176, 134), (218, 188, 146))
    for y in range(16):
        base = tones[y // 4]
        x = 0
        while x < 16:
            length = rng.randint(3, 8)
            tone = blend(base, (180, 146, 104), rng.choice((0, 0, .12, .25)))
            for i in range(x, min(16, x + length)):
                shade = blend(tone, (240, 218, 182), .4) if y % 4 == 0 else blend(tone, (150, 116, 80), .4) if y % 4 == 3 else tone
                image.putpixel((i, y), shade + (255,))
            x += length
    return image


LADLE = {".": None, "k": (70, 46, 28), "d": (142, 98, 58), "m": (186, 138, 88), "l": (216, 174, 122), "h": (238, 206, 160), "x": (92, 62, 38),
         "c": (150, 96, 40), "b": (86, 150, 196), "B": (150, 204, 232), "q": (58, 112, 162)}


def sauna_ladle(filled):
    """A ladle of hinoki: a round cup bound with a copper hoop on a long handle, with water in it or none."""
    image = draw([
        "................",
        "...kkkkkk.......",
        "..kxxxxxxk......",
        ".kxxxxxxxxk.....",
        ".khxxxxxxdk.....",
        ".klhhllmmdk.....",
        ".kcccccccck.....",
        ".klhllmmmdkk....",
        ".klhllmmmdlmk...",
        "..klllmmddkdlk..",
        "...kkkkkkk.kdlk.",
        "............kdlk",
        ".............kdk",
        "..............k.",
        "................",
        "................",
    ], LADLE)
    if filled:
        for y, row in ((2, range(3, 9)), (3, range(2, 10)), (4, range(3, 9))):
            for x in row:
                image.putpixel((x, y), LADLE["B" if (x + 2 * y) % 5 == 0 else "q" if y == 2 else "b"] + (255,))
    return image


def effect_totonou():
    """Totonou, the calm after a sauna, a cold bath and a rest: a still ring of cool water round a clear centre."""
    image = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    cx = cy = 8.5
    for y in range(18):
        for x in range(18):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** .5
            if d <= 2.2:
                image.putpixel((x, y), (250, 252, 255, 255))
            elif 4.6 <= d <= 6:
                image.putpixel((x, y), (96, 196, 214, 255) if x + y > 17 else (150, 226, 236, 255))
            elif 7.2 <= d <= 8.3:
                image.putpixel((x, y), (60, 140, 170, 255))
    return image


SWEATY_EFFECT = {".": None, "k": (40, 30, 28), "r": (240, 150, 120), "R": (214, 104, 88), "c": (96, 170, 224), "C": (190, 226, 248)}


def effect_sweaty():
    """Sweaty, after a sauna: a flushed face running with drops."""
    return draw([
        "..................",
        ".......kkkk.......",
        ".....kkrrrrkk.....",
        "..k.krrrrrrrrk....",
        ".kCkrrrrrrrrrrk.k.",
        ".kccrkkrrrrkkrkkCk",
        "..kkrrrrrrrrrrkcck",
        "...krRRrrrrRRrkkk.",
        "...krrrrkkrrrrk...",
        "....krrkkkkrrk....",
        ".....kkrrrrkk.....",
        "..k....kkkk....k..",
        ".kCk..........kCk.",
        "kCcck.........kcck",
        "kcccck.........kk.",
        ".kccck............",
        "..kkk.............",
        "..................",
    ], SWEATY_EFFECT)


WET_EFFECT = {".": None, "k": (40, 30, 28), "c": (96, 170, 224), "C": (190, 226, 248), "b": (50, 110, 170)}
CHILL_EFFECT = {".": None, "k": (40, 30, 28), "c": (150, 200, 235), "C": (232, 246, 255), "b": (70, 120, 180), "r": (222, 96, 96)}


def effect_wet():
    """Wet: three beads of water."""
    return draw([
        "..................",
        "........kk........",
        ".......kCck.......",
        ".......kCck.......",
        "......kCccck......",
        "......kccccbk.....",
        ".....kkccbbkkk....",
        "....kCckkkkkCck...",
        "...kCcccbkkCcccck.",
        "...kcccccbkcccccbk",
        "...kccccbbkccccbbk",
        "....kcbbbk.kcbbbk.",
        ".....kkkk...kkkk..",
        "..................",
        "..................",
        "..................",
        "..................",
        "..................",
    ], WET_EFFECT)


def effect_chill():
    """Chill: a snowflake over a red nose."""
    return draw([
        "..................",
        "........kk........",
        ".......kCCk.......",
        "....k..kkCCkk..k..",
        "...kCk.kcCCck.kCk.",
        "....kCkkcCCckkCk..",
        ".....kCcckckcCk...",
        "......kkCCCCkk....",
        ".kkkkkcCCCCCCckkkk",
        ".kCCCCCCCCCCCCCCCk",
        ".kkkkkcCCCCCCckkkk",
        "......kkCCCCkk....",
        ".....kCcckckcCk...",
        "....kCkkcCCckkCk..",
        "...kCk.kcCCck.kCk.",
        "....k..kkCCkk..k..",
        ".......kCCk.......",
        "........kk........",
    ], CHILL_EFFECT)


SINTER = {"k": (150, 138, 112), "d": (196, 186, 160), "m": (226, 220, 200), "l": (240, 236, 222), "h": (250, 248, 240),
          "o": (196, 120, 60), "O": (220, 156, 84), "y": (226, 206, 96), "Y": (244, 230, 140)}


def sinter(seed=0, stains=True):
    """Siliceous sinter, the pale crust hot spring water leaves round a vent, in thin layers, streaked with iron (ochre) and sulfur (yellow)."""
    image = Image.new("RGBA", (16, 16), SINTER["m"] + (255,))
    for y in range(16):
        for x in range(16):
            # Thin wavy layers of crust.
            layer = (y + (x * 3 + seed) % 5 // 2) % 4
            shade = "l" if layer == 0 else "d" if layer == 3 and (x + seed) % 3 == 0 else "m"
            n = (x * 37 + y * 61 + seed * 17) % 29
            if n == 0:
                shade = "h"
            elif n == 11:
                shade = "k"
            image.putpixel((x, y), SINTER[shade] + (255,))
    if stains:
        # Streaks where the water ran down: ochre from iron, yellow from sulfur.
        for x, top, length, color in ((3, 0, 9, "o"), (4, 2, 5, "O"), (10, 0, 12, "y"), (11, 1, 6, "Y"), (13, 4, 7, "o")):
            for y in range(top, min(16, top + length)):
                if (x * 5 + y * 3 + seed) % 7 != 0:
                    image.putpixel((x, y), SINTER[color] + (255,))
    return image


def spring_vent_side():
    return sinter(1)


def spring_vent_front():
    """The face into the pool: a dark cleft the water wells up from, rimmed with yellow sulfur and ochre iron."""
    image = sinter(2, stains=False)
    cleft = {(x, y) for y in range(5, 12) for x in range(5, 11) if abs(x - 7.5) + abs(y - 8.5) * 0.8 < 3.6}
    for x, y in cleft:
        image.putpixel((x, y), OTHER["x"] + (255,))
    for x, y in cleft:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            near = (x + dx, y + dy)
            if near not in cleft and 0 <= near[0] < 16 and 0 <= near[1] < 16:
                image.putpixel(near, SINTER["Y" if dy < 0 else "y" if dx else "O"] + (255,))
    # Wet, iron-stained crust below the cleft where the water runs out.
    for y in range(12, 16):
        for x in range(6, 10):
            if (x + y) % 3 != 0:
                image.putpixel((x, y), SINTER["o"] + (255,))
    return image


def small_spring_vent_front():
    """The same crust round a smaller, crooked cleft."""
    image = sinter(5, stains=False)
    rows = ("...##...", "..###...", "..####..", "...###..", "..###...", "...#....")
    cleft = {(4 + x, 5 + y) for y, row in enumerate(rows) for x, mark in enumerate(row) if mark == "#"}
    for x, y in cleft:
        image.putpixel((x, y), OTHER["x"] + (255,))
    for x, y in cleft:
        for near in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if near not in cleft:
                image.putpixel(near, SINTER["k" if near[1] > y else "y" if (near[0] + near[1]) % 3 else "d"] + (255,))
    return image


def spring_vent_throat():
    """What lies behind the cleft of a vent: wet rock that loses itself in the dark, with a little ochre where the water has run."""
    rng = random.Random(4127)
    image = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            far = min(1, math.hypot(x - 7.5, y - 7.5) / 6)
            level = 15 + 30 * far + rng.uniform(-6, 6)
            red, green, blue = (1.35, 1.0, .72) if rng.random() < .16 * far else (1, .97, .92)
            image.putpixel((x, y), (int(level * red), int(level * green), int(level * blue), 255))
    return image


def spring_vent_top():
    image = sinter(3, stains=False)
    # A crust of sulfur flowers on top.
    for y in range(16):
        for x in range(16):
            if (x * 37 + y * 61 + x * y * 13) % 17 < 3:
                image.putpixel((x, y), SINTER["Y" if (x + y) % 2 else "y"] + (255,))
    return image


def hot_spring_gravel(variant):
    """Wet river gravel with mineral crust where hot water rises. The variants differ in every pebble and in the number, place and shape of
    the mouths, and the block state mixes and turns them, so that a bed of them shows no repeating pattern."""
    rng = random.Random(7919 * (variant + 1))
    wet = [(88, 84, 82), (98, 94, 90), (108, 103, 98), (121, 115, 109), (134, 127, 119), (112, 98, 90), (99, 88, 82)]
    image = Image.new("RGBA", (16, 16))
    pebbles = [(rng.uniform(0, 16), rng.uniform(0, 16), rng.choice(wet), rng.uniform(0.75, 1.3)) for _ in range(rng.randint(30, 38))]
    for y in range(16):
        for x in range(16):
            def reach(p):
                dx = abs(x - p[0])
                dy = abs(y - p[1])
                return math.hypot(min(dx, 16 - dx), min(dy, 16 - dy)) / p[3]
            near = sorted(pebbles, key=reach)
            shade = near[0][2]
            if reach(near[1]) - reach(near[0]) < 0.35:
                shade = tuple(c - 22 for c in shade)
            image.putpixel((x, y), shade + (255,))
    # Crust spreads unevenly from each mouth, palest at the mouth and rusty at its edge.
    crust = [(206, 198, 180), (186, 175, 154), (161, 145, 121), (134, 114, 95)]
    for wide in (((3.4, 1.8), (2.6,), (3.9,), (2.1, 1.5, 2.4), (1.6,), (2.9, 2.2))[variant]):
        cx = rng.uniform(wide, 15 - wide)
        cy = rng.uniform(wide, 15 - wide)
        lobes = [(rng.uniform(0, math.tau), rng.uniform(0.15, 0.4), n) for n in (1, 2, 3)]
        for y in range(16):
            for x in range(16):
                angle = math.atan2(y - cy, x - cx)
                edge = wide * (0.85 + sum(size * math.sin(n * angle + turn) for turn, size, n in lobes))
                far = math.hypot(x - cx, y - cy) + rng.uniform(-0.45, 0.45)
                if far < edge and rng.random() > 0.12:
                    image.putpixel((x, y), crust[max(0, min(3, int(far / edge * 4)))] + (255,))
        mouth = [(round(cx), round(cy))]
        for _ in range(rng.randint(0, 2)):
            mouth.append((mouth[-1][0] + rng.choice((-1, 0, 1)), mouth[-1][1] + rng.choice((0, 1))))
        for i, (x, y) in enumerate(mouth):
            image.putpixel((x % 16, y % 16), ((40, 36, 35) if i == 0 else (66, 57, 52)) + (255,))
    return image


def hydrothermal_vent(top):
    """A dark sulphide chimney with pale precipitate around the central throat."""
    colors = dict(zip("0123456789abc", [
        (9, 15, 24), (23, 28, 38), (36, 42, 51), (50, 55, 65),
        (62, 68, 74), (83, 86, 87), (108, 117, 112), (144, 159, 150),
        (177, 196, 182), (208, 218, 193), (101, 80, 54), (162, 132, 74), (213, 192, 115)]))
    if top:
        rows = [
            "3223434212354432", "2343556543535343", "34546788567a5443", "3546799878ba6342",
            "3468754324796543", "4578532112587634", "5697310000138543", "4685210000137b54",
            "3764100000028ca4", "35b7210000148765", "34a8641112357654", "3569865445786432",
            "2456798788655432", "3345657675a54342", "2434345453442321", "3221234342233432"]
    else:
        rows = [
            "4346543434575434", "3257864323675343", "32467534235432a4", "435a5423244323b5",
            "334b431323522345", "2235422324431434", "3434322423322432", "2453224313323531",
            "3343124323423422", "2342133224312432", "1243243214412353", "324424a224323342",
            "235322b324332432", "2343224323422323", "3124324323343124", "3234323422332123"]
    return draw(rows, colors)


def vibra(part):
    image = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15-x, 15-y)
            if part == 'side':
                rgb = COPPER['d' if edge == 0 else 'l' if y in (1, 12) else 'm']
                if 4 <= y <= 10:
                    rgb = STEEL['m' if x % 4 else 'd']
            elif edge < 2:
                rgb = COPPER['d' if edge == 0 else 'l']
            elif edge == 2:
                rgb = STEEL['d']
            else:
                rgb = STEEL['m' if (x * 7 + y * 13) % 9 < 3 else 'l']
                if x % 4 in (0,1) and y % 4 in (0,1):
                    rgb = STEEL['k' if part == 'on' else 'm']
                if y % 4 == 2 and x % 4 in (0,1):
                    rgb = STEEL['h']
            if part != 'side' and x in (2,13) and y in (2,13):
                rgb = STEEL['h']
            if part != 'side' and y == 14 and x in (7,8):
                rgb = (80, 236, 211) if part == 'on' else (105, 46, 28)
            image.putpixel((x,y), (*rgb, 255))
    return image


TEXTURES = {
    "block/silica_rock": ("valley_ground", lambda: valley_ground(11, SILICA_ROCK, 2)),
    "block/silica_rock_1": ("valley_ground", lambda: valley_ground(12, SILICA_ROCK, 1)),
    "block/rusty_rock": ("valley_ground", lambda: valley_ground(21, RUSTY_ROCK, 2)),
    "block/rusty_rock_1": ("valley_ground", lambda: valley_ground(22, RUSTY_ROCK, 1)),
    "block/altered_clay": ("valley_ground", lambda: valley_ground(31, ALTERED_CLAY)),
    "block/altered_clay_1": ("valley_ground", lambda: valley_ground(32, ALTERED_CLAY)),
    "block/fumarole_ash": ("valley_ground", lambda: valley_ground(41, FUMAROLE_ASH, 0, .8)),
    "block/fumarole_ash_1": ("valley_ground", lambda: valley_ground(42, FUMAROLE_ASH, 0, .8)),
    "block/vibra": ("vibra", lambda: vibra("on")),
    "block/vibra_off": ("vibra", lambda: vibra("off")),
    "block/vibra_side": ("vibra", lambda: vibra("side")),
    **{f"block/hot_spring_gravel_{i}": ("hot_spring_gravel", lambda i=i: hot_spring_gravel(i)) for i in range(6)},
    "block/hydrothermal_vent": ("hydrothermal_vent", lambda: hydrothermal_vent(False)),
    "block/hydrothermal_vent_top": ("hydrothermal_vent", lambda: hydrothermal_vent(True)),
    "block/wellhead_casing": ("wellhead", wellhead_casing),
    "block/wellhead_bolt": ("wellhead", wellhead_bolt),
    "block/wellhead_flange": ("wellhead", wellhead_flange),
    "block/well_handle_body": ("well_handle", well_handle_body),
    "block/well_handle_rim": ("well_handle", well_handle_rim),
    "block/well_handle_iron": ("well_handle", well_handle_iron),
    "block/well_handle_inside": ("well_handle", well_handle_inside),
    "block/wellhead_outlet": ("wellhead", wellhead_outlet),
    "item/thermometer": ("thermometer", thermometer),
    "item/spring_analyzer": ("spring_analyzer", spring_analyzer),
    "item/geothermal_meter": ("geothermal_meter", geothermal_meter),
    "item/hot_spring_sample": ("hot_spring_sample", hot_spring_sample),
    "item/analysis_sheet": ("analysis_sheet", analysis_sheet),
    "block/bath_spout_side": ("bath_spout", bath_spout_side),
    "block/bath_spout_front": ("bath_spout", bath_spout_front),
    "block/bath_spout_top": ("bath_spout", bath_spout_top),
    "block/bath_spout_lip": ("bath_spout", bath_spout_lip),
    "block/bath_drain_top": ("bath_drain", bath_drain_top),
    "block/bath_drain_side": ("bath_drain", bath_drain_side),
    "mob_effect/afterglow": ("bath_effects", effect_afterglow),
    "mob_effect/warmth": ("bath_effects", effect_warmth),
    "mob_effect/refreshed": ("bath_effects", effect_refreshed),
    "mob_effect/overheated": ("bath_effects", effect_overheated),
    "mob_effect/lightness": ("bath_effects", effect_lightness),
    "block/bath_cover": ("bath_cover", bath_cover),
    "block/hinoki": ("bath_cover", hinoki),
    "block/bath_filter_side": ("bath_filter", bath_filter_side),
    "block/bath_filter_top": ("bath_filter", bath_filter_top),
    "block/bath_filter_inlet": ("bath_filter", lambda: bath_filter_port(False)),
    "block/bath_filter_outlet": ("bath_filter", lambda: bath_filter_port(True)),
    "block/notice_board": ("notice_board", notice_board),
    "item/yunohana": ("yunohana", yunohana),
    **{f"item/{kind}_yunohana": ("cloudy_minerals", lambda kind=kind: cloudy_mineral(kind)) for kind in CLOUDY_MINERALS},
    "item/onsen_egg": ("eggs", onsen_egg),
    "item/boiled_egg": ("eggs", boiled_egg),
    "block/yunohana_block": ("yunohana_block", yunohana_block),
    "block/yunohana_crust": ("yunohana_block", yunohana_crust),
    **{f"block/{kind}_yunohana_block{'_' + str(i) if i else ''}": ("mineral_yunohana", lambda kind=kind, i=i, n=n: valley_ground(60 + 10 * n + i, mineral_tones(kind), 0, .7))
       for n, kind in enumerate(CLOUDY_MINERALS) for i in range(3)},
    **{f"block/{kind}_yunohana_crust": ("mineral_yunohana", lambda kind=kind: mineral_crust(kind)) for kind in CLOUDY_MINERALS},
    **{f"block/{kind}_yunohana_cluster_{age}": ("mineral_yunohana", lambda kind=kind, age=age: mineral_cluster(kind, age))
       for kind in CLOUDY_MINERALS for age in range(4)},
    "block/sulfur_crystal_0": ("sulfur_crystal", lambda: sulfur_crystal(0)),
    "block/sulfur_crystal_1": ("sulfur_crystal", lambda: sulfur_crystal(1)),
    "block/sulfur_crystal_2": ("sulfur_crystal", lambda: sulfur_crystal(2)),
    "block/sulfur_crystal_3": ("sulfur_crystal", lambda: sulfur_crystal(3)),
    "block/dripping_sinter": ("dripping_sinter", lambda: dripping_sinter(False)),
    "block/dripping_sinter_bottom": ("dripping_sinter", lambda: dripping_sinter(True)),
    "block/steam_vent": ("steam_vent", lambda: steam_vent(False)),
    "block/steam_vent_top": ("steam_vent", lambda: steam_vent(True)),
    "block/yunohana_cluster_0": ("yunohana_cluster", lambda: yunohana_cluster(0)),
    "block/yunohana_cluster_1": ("yunohana_cluster", lambda: yunohana_cluster(1)),
    "block/yunohana_cluster_2": ("yunohana_cluster", lambda: yunohana_cluster(2)),
    "block/yunohana_cluster_3": ("yunohana_cluster", lambda: yunohana_cluster(3)),
    "block/spring_vent_side": ("spring_vent", spring_vent_side),
    "block/spring_vent_front": ("spring_vent", spring_vent_front),
    "block/spring_vent_top": ("spring_vent", spring_vent_top),
    "block/spring_vent_throat": ("spring_vent", spring_vent_throat),
    "block/small_spring_vent_front": ("small_spring_vent", small_spring_vent_front),
    "block/sauna_stove_side": ("sauna_stove", sauna_stove_side),
    "block/sauna_stove_front": ("sauna_stove", sauna_stove_front),
    "block/sauna_stove_frame": ("sauna_stove", sauna_stove_frame),
    "block/sauna_stove_glass": ("sauna_stove", sauna_stove_glass),
    "block/sauna_stove_fire": ("sauna_stove", sauna_stove_fire),
    "block/sauna_stones": ("sauna_stove", lambda: sauna_stones(False)),
    "block/sauna_stones_hot": ("sauna_stove", lambda: sauna_stones(True)),
    "block/sauna_embers": ("sauna_stove", lambda: sauna_embers(0)),
    "block/sauna_embers_warm": ("sauna_stove", lambda: sauna_embers(1)),
    "block/sauna_embers_hot": ("sauna_stove", lambda: sauna_embers(2)),
    "block/sauna_bench": ("sauna_bench", sauna_bench),
    "item/sauna_ladle": ("sauna_ladle", lambda: sauna_ladle(False)),
    "item/sauna_ladle_filled": ("sauna_ladle", lambda: sauna_ladle(True)),
    "mob_effect/totonou": ("bath_effects", effect_totonou),
    "mob_effect/wet": ("bath_effects", effect_wet),
    "mob_effect/sweaty": ("bath_effects", effect_sweaty),
    "mob_effect/chill": ("bath_effects", effect_chill),
}

# The animation of the textures that hold several frames.
ANIMATED = {"block/sauna_stove_fire": '{\n  "animation": {"frametime": 3, "interpolate": true}\n}\n'}

for path, (art, make) in TEXTURES.items():
    image = roughen(make(), pathlib.Path(path).name)
    out = ASSETS / (path + ".png")
    out.parent.mkdir(parents=True, exist_ok=True)
    image.save(out)
    copy = ROOT / "art" / art / (pathlib.Path(path).name + ".png")
    copy.parent.mkdir(parents=True, exist_ok=True)
    image.save(copy)
    if path in ANIMATED:
        for file in (out, copy):
            file.with_name(file.name + ".mcmeta").write_text(ANIMATED[path], encoding="utf-8")
    print("wrote", out.relative_to(ROOT), "and", copy.relative_to(ROOT))
