#!/usr/bin/env python3
"""Draws the 16x16 textures of Create: Hot Springs and writes them to the assets and to art/ (the production data).

The pixels are written out here so that a texture can be changed and drawn again; art/<name>/ keeps a copy with its spec.
Usage: python3 tools/generate_textures.py
"""
import pathlib
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/create_hot_springs/textures"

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


def wellhead_side():
    image = plate(COPPER)
    # A steel band where the body meets the outlets.
    for x in range(16):
        for y, shade in ((5, "l"), (6, "m"), (9, "m"), (10, "d")):
            image.putpixel((x, y), STEEL[shade] + (255,))
    return image


def wellhead_flange():
    image = plate(STEEL, rivets=False, seam=False)
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12), (7, 2), (2, 7), (13, 8), (8, 13)):
        image.putpixel((x, y), STEEL["k"] + (255,))
        image.putpixel((x + 1, y), STEEL["h"] + (255,))
    return image


def wellhead_top():
    image = plate(STEEL, rivets=False, seam=False)
    wheel = [
        "................",
        "................",
        ".....rrrrrr.....",
        "....rRRRRRRr....",
        "...rR..rr..Rr...",
        "..rR...rr...Rr..",
        "..rR...rr...Rr..",
        "..rRrrrRRrrrRr..",
        "..rRrrrRRrrrRr..",
        "..rR...rr...Rr..",
        "..rR...rr...Rr..",
        "...rR..rr..Rr...",
        "....rRRRRRRr....",
        ".....rrrrrr.....",
        "................",
        "................",
    ]
    overlay = draw(wheel, OTHER)
    image.alpha_composite(overlay)
    return image


def wellhead_outlet():
    """The face a pipe meets: a 6x6 opening at uv 5..11 in a copper plate."""
    full = plate(COPPER, rivets=False, seam=False)
    for y in range(5, 11):
        for x in range(5, 11):
            edge = x in (5, 10) or y in (5, 10)
            full.putpixel((x, y), (COPPER["l"] if edge and (x == 5 or y == 5) else COPPER["d"] if edge else OTHER["x"]) + (255,))
    return full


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


TEXTURES = {
    "block/wellhead_side": ("wellhead", wellhead_side),
    "block/wellhead_flange": ("wellhead", wellhead_flange),
    "block/wellhead_top": ("wellhead", wellhead_top),
    "block/wellhead_outlet": ("wellhead", wellhead_outlet),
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
}

for path, (art, make) in TEXTURES.items():
    image = make()
    out = ASSETS / (path + ".png")
    out.parent.mkdir(parents=True, exist_ok=True)
    image.save(out)
    copy = ROOT / "art" / art / (pathlib.Path(path).name + ".png")
    copy.parent.mkdir(parents=True, exist_ok=True)
    image.save(copy)
    print("wrote", out.relative_to(ROOT), "and", copy.relative_to(ROOT))
