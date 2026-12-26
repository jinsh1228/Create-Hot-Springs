"""Writes the Ponder storyboards (assets/japanese_hot_springs/ponder/*.nbt) in Minecraft's gzipped structure NBT.

Each storyboard is listed here block by block, so a scene's world can be changed and written again.
Usage: python3 tools/make_ponder_structures.py
"""
import gzip
import math
import struct
import sys
from pathlib import Path

from make_test_structure import DATA_VERSION, TAG_INT, TAG_LIST, TAG_STRING, compound, compound_list, int_list, named, string

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/japanese_hot_springs/ponder"
TAG_COMPOUND = 10


class Structure:
    def __init__(self, x, y, z):
        self.size = (x, y, z)
        self.palette = []
        self.blocks = []

    def block(self, x, y, z, name, **properties):
        key = (name, tuple(sorted(properties.items())))
        if key not in self.palette:
            self.palette.append(key)
        self.blocks.append((x, y, z, self.palette.index(key)))

    def encode(self, entities=(), block_tags=None):
        palette = []
        for name, properties in self.palette:
            entries = [named(TAG_STRING, "Name", string(name))]
            if properties:
                entries.append(named(TAG_COMPOUND, "Properties", compound([named(TAG_STRING, k, string(v)) for k, v in properties])))
            palette.append(compound(entries))
        blocks = []
        for x, y, z, state in self.blocks:
            entries = [named(TAG_LIST, "pos", int_list([x, y, z])), named(TAG_INT, "state", struct.pack(">i", state))]
            if block_tags and (x, y, z) in block_tags:
                entries.append(named(TAG_COMPOUND, "nbt", block_tags[x, y, z]))
            blocks.append(compound(entries))
        root = compound([
            named(TAG_INT, "DataVersion", struct.pack(">i", DATA_VERSION)),
            named(TAG_LIST, "size", int_list(list(self.size))),
            named(TAG_LIST, "palette", compound_list(palette)),
            named(TAG_LIST, "blocks", compound_list(blocks)),
            named(TAG_LIST, "entities", compound_list(list(entities))),
        ])
        return gzip.compress(named(TAG_COMPOUND, "", root), mtime=0)


def pipe(s, x, y, z, *open_sides):
    sides = ("north", "south", "east", "west", "up", "down")
    s.block(x, y, z, "create:fluid_pipe", waterlogged="false", **{side: str(side in open_sides).lower() for side in sides})


def furnishings():
    s = Structure(9, 6, 9)
    for x in range(9):
        for z in range(9):
            s.block(x, 0, z, "minecraft:water" if (x,z)==(7,2) else "japanese_hot_springs:hinoki_planks")
        for y in range(1,5):
            s.block(x, y, 7, "japanese_hot_springs:sugi_planks" if x%4 else "minecraft:spruce_log")
    for name,x,y,z in [
        ("bamboo_blind",3,3,2), ("fuji_mural",5,3,2), ("bath_clock",6,3,2),
        ("bath_counter",2,1,5), ("bath_stool",5,1,5), ("dressing_basket",4,1,4), ("wooden_tub",6,1,5), ("duckboard",4,1,6), ("stone_lantern",1,1,7),
        ("shishi_odoshi",7,1,7), ("bamboo_fence",7,1,3)]:
        s.block(x, y, 8-z, "japanese_hot_springs:"+name, facing="north", open="false")
    s.block(2, 3, 6, "japanese_hot_springs:noren", facing="north", part="whole", swing="none")
    s.block(1, 1, 5, "japanese_hot_springs:sauna_stove", facing="north", lit="false")
    s.block(6, 1, 1, "japanese_hot_springs:rest_chair", facing="west")
    return s


HS = "japanese_hot_springs:"


def plate(size_y, floor=HS + "hinoki_planks"):
    s = Structure(9, size_y, 9)
    for x in range(9):
        for z in range(9):
            s.block(x, 0, z, floor)
    return s


def noren():
    """A frame with a row of three short noren in the middle and two long ones on either side. Seen from the front, the left is the higher x."""
    s = plate(6)
    for y in range(1, 5):
        for x in (0, 8):
            s.block(x, y, 5, HS + "sugi_log", axis="y")
    for x in range(9):
        s.block(x, 5, 5, HS + "sugi_log", axis="x")
    for x in range(1, 8):
        s.block(x, 4, 5, HS + "shikkui")
    for x, part in ((3, "none"), (4, "whole"), (5, "none")):
        s.block(x, 3, 4, HS + "yu_noren", facing="north", part=part, swing="none")
    for name, right in (("long_women_noren", 1), ("long_men_noren", 6)):
        for x, part in ((right, "right"), (right + 1, "left")):
            for y, half in ((3, "upper"), (2, "lower")):
                s.block(x, y, 4, HS + name, facing="north", half=half, part=part, swing="none")
    return s


def sliding(s, x, y, z, name, hinge, facing="south"):
    """A sliding door; the groove it opens into follows from the place, as when a player sets it (SlidingDoorBlock)."""
    rear = ((x + z) % 2 == 1) != (facing in ("south", "west"))
    for dy, half in enumerate(("lower", "upper")):
        s.block(x, y + dy, z, HS + name, facing=facing, half=half, hinge=hinge, open="false", powered="false", rear=str(rear).lower())


def sliding_doors():
    s = plate(6)
    for y in range(1, 5):
        for x in (0, 8):
            s.block(x, y, 4, HS + "sugi_log", axis="y")
    for x, name, hinge in ((1, "shoji_door", "right"), (2, "shoji_door", "right"), (3, "shoji_door", "right"), (4, "shoji_door", "left"),
                           (5, "shoji_door", "left"), (6, "fusuma", "left"), (7, "pine_fusuma", "left")):
        sliding(s, x, 1, 4, name, hinge)
        s.block(x, 3, 4, HS + ("shoji_window" if x < 6 else "lattice_window"), facing="north")
        s.block(x, 4, 4, HS + "shikkui")
    for x in range(5):
        for z in range(4):
            s.block(x, 1, z, HS + "tatami", facing="north" if z % 2 == 0 else "south")
    for x in range(5, 9):
        for z in range(4):
            s.block(x, 1, z, HS + "ryukyu_tatami", crosswise=str((x + z) % 2 == 1).lower())
    return s


def tiled_roof():
    s = plate(9, "minecraft:gravel")
    for x in range(1, 8):
        for z in (2, 6):
            post = x in (1, 7)
            s.block(x, 1, z, HS + ("sugi_log" if post else "namako_wall" if x < 5 else "yakisugi"), **({"axis": "y"} if post else {}))
            for y in (2, 3):
                s.block(x, y, z, HS + ("sugi_log" if post else "shikkui"), **({"axis": "y"} if post else {}))
    for z in range(3, 6):
        for x in (1, 7):
            s.block(x, 1, z, HS + "yakisugi")
            for y in (2, 3, 4, 5):
                s.block(x, y, z, HS + "shikkui")
    for x in (0, 8):
        for z in range(2, 7):
            s.block(x, 4, z, HS + "roof_tiles")
    for x in range(1, 8):
        for z in (2, 6):
            s.block(x, 4, z, HS + "sugi_log", axis="x")
    # The slopes climb from both eaves to the row at z = 4.
    for x in range(9):
        for y, z in ((4, 1), (5, 2), (6, 3)):
            for row, facing in ((z, "south"), (8 - z, "north")):
                s.block(x, y, row, HS + "roof_tile_stairs", facing=facing, half="bottom", shape="straight", waterlogged="false")
        s.block(x, 6, 4, HS + "roof_tiles")
        if x in (0, 8):
            s.block(x, 7, 4, HS + "onigawara", facing="west" if x == 0 else "east")
        else:
            s.block(x, 7, 4, HS + "ridge_tile", axis="x")
    return s


def japanese_room():
    s = plate(6, HS + "ryukyu_tatami")
    for x in range(9):
        for y in range(1, 5):
            if x in (0, 4, 8):
                s.block(x, y, 7, HS + "sugi_log", axis="y")
            else:
                s.block(x, y, 7, HS + "shikkui")
        s.block(x, 4, 6, HS + "hinoki_planks")
    s.block(2, 3, 6, HS + "red_chochin", facing="north", mount="ceiling")
    s.block(4, 3, 6, HS + "white_chochin", facing="north", mount="wall")
    s.block(6, 3, 6, HS + "red_chochin", facing="north", mount="ceiling")
    s.block(0, 1, 6, HS + "andon")
    s.block(8, 1, 6, HS + "white_chochin", facing="north", mount="floor")
    s.block(3, 1, 4, HS + "chabudai", facing="north")
    for x, z, color, facing in ((3, 3, "crimson", "south"), (3, 5, "indigo", "north"), (2, 4, "mustard", "east"), (4, 4, "moss", "west")):
        s.block(x, 1, z, HS + color + "_zabuton", facing=facing)
    s.block(6, 1, 3, HS + "futon", facing="south", part="foot", occupied="false")
    s.block(6, 1, 4, HS + "futon", facing="south", part="head", occupied="false")
    s.block(1, 1, 1, HS + "red_wagasa")
    s.block(7, 1, 1, HS + "indigo_wagasa")
    return s


def washing_place():
    s = plate(6, HS + "hexagon_tile")
    for x in range(9):
        for y in range(1, 5):
            s.block(x, y, 7, HS + ("mosaic_tile" if y == 1 else "shikkui"))
    for x in (1, 2):
        s.block(x, 3, 6, HS + "wash_mirror", facing="north")
        s.block(x, 2, 6, HS + "wash_faucet", facing="north", open="false")
    s.block(5, 1, 6, HS + "shoe_locker", facing="north", open="false")
    s.block(6, 1, 6, HS + "clothes_locker", facing="north", open="false")
    s.block(7, 1, 6, HS + "clothes_locker", facing="north", open="false")
    s.block(6, 3, 6, HS + "large_onsen_sign", facing="north", lit="true", powered="false")
    s.block(4, 3, 6, HS + "onsen_sign", facing="north", lit="true", powered="false")
    # A bath with a different rim on every side.
    for x in range(1, 8):
        s.block(x, 1, 0, HS + ("mikage_bath_rim" if x < 5 else "natural_stone_bath_rim"))
        s.block(x, 1, 4, HS + ("mikage_bath_rim" if x < 5 else "bath_boulder"), **({} if x < 5 else {"facing": ("north", "east", "south")[x % 3]}))
    for z in range(1, 4):
        s.block(1, 1, z, HS + "mikage_bath_rim")
        s.block(7, 1, z, HS + ("river_stones" if z != 2 else "bath_boulder"), **({"facing": "west"} if z == 2 else {}))
        for x in range(2, 7):
            s.block(x, 1, z, "minecraft:water", level="0")
    return s


def wellhead():
    """Bedrock, a short column of pipes standing for the hundred and more of a real well, the wellhead with a handle on it, a pump and a tank."""
    s = Structure(5, 6, 5)
    for x in range(5):
        for z in range(5):
            s.block(x, 0, z, "minecraft:bedrock")
    for y in range(1, 4):
        pipe(s, 2, y, 2, "up", "down")
    s.block(2, 4, 2, "japanese_hot_springs:wellhead")
    s.block(1, 4, 2, "create:mechanical_pump", facing="west", waterlogged="false")
    s.block(1, 4, 1, "create:cogwheel", axis="x", waterlogged="false")
    s.block(0, 4, 2, "create:fluid_tank", bottom="true", top="true", shape="window")
    s.block(2, 5, 2, "japanese_hot_springs:well_handle", facing="south")
    return s


def bath(height=4):
    """A 3x3 bath one block deep: a smooth stone floor with a drain, a stone brick rim with the spout in its west side and a pump behind
    it, and a pipe from under the drain out to the south edge."""
    s = Structure(7, height, 7)
    for x in range(7):
        for z in range(7):
            if x == 3 and z >= 3:
                continue
            s.block(x, 0, z, "minecraft:smooth_stone")
    pipe(s, 3, 0, 3, "up", "south")
    for z in range(4, 7):
        pipe(s, 3, 0, z, "north", "south")
    for x in range(1, 6):
        for z in range(1, 6):
            if (x, z) == (3, 3):
                s.block(x, 1, z, "japanese_hot_springs:bath_drain")
            else:
                s.block(x, 1, z, "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 2, z, "japanese_hot_springs:bath_spout", facing="east")
                else:
                    s.block(x, 2, z, "minecraft:stone_bricks")
    s.block(0, 2, 3, "create:mechanical_pump", facing="east", waterlogged="false")
    s.block(0, 2, 2, "create:cogwheel", axis="x", waterlogged="false")
    return s


def vibra():
    s = Structure(8, 4, 8)
    for x in range(8):
        for z in range(8):
            s.block(x, 0, z, "minecraft:smooth_stone")
            if x == 0 or z == 7:
                continue
            if (x, z) == (4, 3):
                s.block(x, 1, z, "japanese_hot_springs:vibra", enabled="true")
            else:
                s.block(x, 1, z, "minecraft:smooth_stone")
            if (x, z) == (1, 3):
                s.block(x, 2, z, "japanese_hot_springs:bath_spout", facing="east")
            elif x in (1, 7) or z in (0, 6):
                s.block(x, 2, z, "minecraft:stone_bricks")
    return s


def bath_extras():
    """The 3x3 bath of the bath storyboard moved two blocks east, with its water drawn from the drain under the floor by a pump, through a
    Bath Filter west of the bath and back up to the spout by a second pump. The ground outside the north rim leaves room for a notice board."""
    s = Structure(8, 4, 7)
    line = {(5, 0, 3), (4, 0, 3), (3, 0, 3), (3, 0, 2), (2, 0, 3)}
    for x in range(8):
        for z in range(7):
            if (x, 0, z) not in line:
                s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(3, 8):
        for z in range(1, 6):
            if (x, z) == (5, 3):
                s.block(x, 1, z, "japanese_hot_springs:bath_drain")
            elif (x, z) != (3, 3):
                s.block(x, 1, z, "minecraft:smooth_stone")
            if x in (3, 7) or z in (1, 5):
                if (x, z) == (3, 3):
                    s.block(x, 2, z, "japanese_hot_springs:bath_spout", facing="east")
                else:
                    s.block(x, 2, z, "minecraft:stone_bricks")
    s.block(3, 1, 3, "minecraft:stone_bricks")
    # From the drain west under the floor, with a pump, then up into the back of the filter.
    pipe(s, 5, 0, 3, "up", "west")
    pipe(s, 4, 0, 3, "east", "west")
    s.block(3, 0, 3, "create:mechanical_pump", facing="west", waterlogged="false")
    s.block(3, 0, 2, "create:cogwheel", axis="x", waterlogged="false")
    pipe(s, 2, 0, 3, "east", "up")
    pipe(s, 2, 1, 3, "down", "west")
    s.block(1, 1, 3, "japanese_hot_springs:bath_filter", facing="west")
    # Out of the front of the filter, up and back east to the spout through a second pump.
    pipe(s, 0, 1, 3, "east", "up")
    pipe(s, 0, 2, 3, "down", "east")
    pipe(s, 1, 2, 3, "west", "east")
    s.block(2, 2, 3, "create:mechanical_pump", facing="east", waterlogged="false")
    s.block(2, 2, 2, "create:cogwheel", axis="x", waterlogged="false")
    return s


def yunohana():
    """Six flumes in a row running east on a stone floor."""
    s = Structure(7, 3, 5)
    for x in range(7):
        for z in range(5):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(6):
        s.block(x, 1, 2, "japanese_hot_springs:flume", open_front=str(x != 5).lower(), open_back=str(x != 0).lower(), facing="east", branch="1" if x != 5 else "0",
                incoming_left="false", incoming_right="false")
    return s


def yunohana_cluster():
    """A yunohana block on a stone floor with a pool of water beside it; the scene grows clusters on the block."""
    s = Structure(7, 4, 5)
    for x in range(7):
        for z in range(5):
            s.block(x, 0, z, "minecraft:smooth_stone")
    s.block(3, 1, 2, "japanese_hot_springs:yunohana_block")
    s.block(3, 2, 2, "japanese_hot_springs:yunohana_cluster", age="0", facing="up", waterlogged="false")
    for z in range(1, 4):
        s.block(4, 1, z, "minecraft:water", level="0")
        s.block(5, 1, z, "minecraft:water", level="0")
    return s


def natural_pool():
    """A natural pool as the world generator digs one: a 3×3 basin in grass, with a rim of sinter and tuff and a spring vent facing east."""
    s = Structure(7, 3, 7)
    for x in range(7):
        for z in range(7):
            inside = 2 <= x <= 4 and 2 <= z <= 4
            s.block(x, 0, z, "minecraft:calcite" if inside else "minecraft:grass_block", **({} if inside else {"snowy": "false"}))
    rim = ["minecraft:calcite", "minecraft:calcite", "minecraft:tuff"]
    for x in range(1, 6):
        for z in range(1, 6):
            if 2 <= x <= 4 and 2 <= z <= 4:
                continue
            if (x, z) == (1, 3):
                s.block(x, 1, z, "japanese_hot_springs:spring_vent", facing="east")
            else:
                s.block(x, 1, z, rim[(x * 3 + z * 5) % 3])
    return s


def meters():
    """The natural pool with a low wall behind it, on which a report board is hung. The wall also makes the scene high enough for the board."""
    s = natural_pool()
    for x in (3, 4):
        for y in (1, 2):
            s.block(x, y, 6, "minecraft:dark_oak_planks")
    return s


def cave_spring():
    """A corner of a cave: a lined basin with a spring vent, a roof with stalactites and dripping sinter over it, sulfur crystals and a steam vent."""
    s = Structure(9, 6, 9)
    rock = ("minecraft:stone", "minecraft:tuff", "minecraft:stone", "minecraft:andesite")
    for x in range(9):
        for z in range(9):
            wet = 2 <= x <= 5 and 4 <= z <= 6
            s.block(x, 0, z, "minecraft:dripstone_block" if wet else rock[(x * 3 + z * 5) % 4])
    rim = ("minecraft:calcite", "minecraft:dripstone_block", "minecraft:calcite")
    for x in range(1, 7):
        for z in range(3, 8):
            if 2 <= x <= 5 and 4 <= z <= 6:
                continue
            if (x, z) == (6, 5):
                s.block(x, 1, z, "japanese_hot_springs:spring_vent", facing="west", origin="cave")
            else:
                s.block(x, 1, z, rim[(x + 2 * z) % 3])
    for x in range(1, 7):
        for y in range(1, 6):
            s.block(x, y, 8, rock[(x * 5 + y * 3) % 4])
        for z in range(6, 8):
            seeps = (x, z) in ((2, 6), (4, 6))
            s.block(x, 5, z, "japanese_hot_springs:dripping_sinter" if seeps else "minecraft:dripstone_block")
    for x, z, length in ((2, 6, 1), (4, 6, 2), (5, 6, 1)):
        for i in range(length):
            s.block(x, 4 - i, z, "minecraft:pointed_dripstone", vertical_direction="down", waterlogged="false",
                    thickness="tip" if i == length - 1 else "frustum")
    for x, z in ((5, 1), (6, 1), (7, 1), (6, 0), (6, 2)):
        s.block(x, 1, z, "japanese_hot_springs:steam_vent" if (x, z) == (6, 1) else "minecraft:smooth_basalt")
    for x, y, z, age in ((5, 2, 1, 2), (7, 2, 1, 1), (6, 2, 2, 3), (1, 2, 4, 3), (4, 2, 7, 1)):
        s.block(x, y, z, "japanese_hot_springs:sulfur_crystal", age=str(age), facing="up", waterlogged="false")
    return s


def cold_spring():
    """A step in a mountainside with a cold spring in its rock face, washed stones under the fall and grass around."""
    s = Structure(7, 6, 7)
    rock = ("minecraft:stone", "minecraft:mossy_cobblestone", "minecraft:stone", "minecraft:andesite", "minecraft:stone")
    washed = {(3, 3): "minecraft:mossy_cobblestone", (3, 2): "minecraft:mossy_cobblestone", (2, 3): "minecraft:stone", (4, 3): "minecraft:moss_block",
              (4, 2): "minecraft:cobblestone", (3, 1): "minecraft:stone", (2, 1): "minecraft:mossy_cobblestone"}
    for x in range(7):
        for z in range(7):
            if (x, z) in washed:
                s.block(x, 0, z, washed[x, z])
            else:
                s.block(x, 0, z, "minecraft:grass_block", snowy="false")
            if z < 4:
                continue
            # The hill rises unevenly behind the face.
            height = 4 if z > 4 or x in (2, 3, 4) else 3
            for y in range(1, height):
                if (x, y, z) == (3, 3, 4):
                    s.block(x, y, z, "japanese_hot_springs:cold_spring", facing="north")
                else:
                    s.block(x, y, z, rock[(x * 3 + y * 5 + z * 2) % 5])
            s.block(x, height, z, "minecraft:grass_block", snowy="false")
    for x, y, z, plant in ((0, 1, 2, "fern"), (5, 1, 1, "fern"), (6, 1, 3, "short_grass"), (1, 1, 0, "short_grass"), (5, 5, 5, "fern"), (1, 5, 6, "short_grass")):
        s.block(x, y, z, "minecraft:" + plant)
    s.block(4, 1, 1, "minecraft:moss_carpet")
    return s


def hot_river():
    """A hot river: a spring fills an upper reach, falls into a lower one, and a second stream runs in from the side. Snow lies on the banks."""
    s = Structure(9, 7, 9)
    stream = "japanese_hot_springs:hot_stream"

    def water(x, y, z, direction, falling=False, amount=8):
        s.block(x, y, z, stream, amount=str(amount), direction=str(direction), falling="true" if falling else "false")

    def column(x, z, height, top, snow=False):
        for y in range(height):
            s.block(x, y, z, "minecraft:stone" if (x * 5 + y * 3 + z) % 4 else "minecraft:tuff")
        s.block(x, height, z, top, **({"snowy": "false"} if top == "minecraft:grass_block" else {}))
        if snow:
            s.block(x, height + 1, z, "minecraft:snow", layers="1")

    north, west = 6, 4
    for x in range(9):
        for z in range(9):
            if 3 <= x <= 5 and z >= 6:
                if z == 8:
                    if x == 4:
                        for y in range(4):
                            s.block(x, y, z, "minecraft:calcite")
                        s.block(x, 4, z, "japanese_hot_springs:spring_vent", facing="north")
                    else:
                        column(x, z, 4, "minecraft:calcite")
                    continue
                for y in range(4):
                    s.block(x, y, z, "minecraft:calcite" if y == 3 or (x + y) % 3 else "minecraft:tuff")
                water(x, 4, z, north, amount=7 if z == 6 else 8)
            elif 3 <= x <= 5:
                s.block(x, 0, z, "minecraft:calcite" if z > 3 else "minecraft:stone" if (x + z) % 2 else "minecraft:andesite")
                water(x, 1, z, north)
                if z == 5:
                    for y in range(2, 5):
                        water(x, y, z, north, True)
            elif x >= 6 and 1 <= z <= 2:
                s.block(x, 0, z, "minecraft:tuff" if x == 6 else "minecraft:stone")
                if x == 6:
                    water(x, 1, z, west)
                    water(x, 2, z, west, True)
                    water(x, 3, z, west, True)
                else:
                    s.block(x, 1, z, "minecraft:tuff")
                    s.block(x, 2, z, "minecraft:calcite")
                    water(x, 3, z, west)
            else:
                beside = x in (2, 6)
                high = 4 if z >= 5 else 3 if x >= 6 and z in (0, 3) else 2 if z == 4 else 1
                rock = "minecraft:calcite" if z >= 4 else "minecraft:mossy_cobblestone"
                column(x, z, high, rock if beside else "minecraft:grass_block", snow=True)
    return s


def kawayu():
    """A shallow river on the left with a low gravel bank on the right; hot water already rises in three places of its bed."""
    s = Structure(9, 5, 9)
    hot = {(3, 3), (4, 5), (5, 4)}
    for x in range(9):
        for z in range(9):
            s.block(x, 0, z, "minecraft:stone")
            s.block(x, 1, z, "japanese_hot_springs:hot_spring_gravel" if (x, z) in hot else "minecraft:gravel",
                    **({"facing": "north"} if (x, z) in hot else {}))
            if x <= 5:
                s.block(x, 2, z, "minecraft:water", level="0")
            elif x == 6 or (x, z) in ((7, 3), (7, 4), (7, 5)):
                s.block(x, 2, z, "minecraft:gravel")
            else:
                s.block(x, 2, z, "minecraft:grass_block", snowy="false")
    return s


def spouting_pool():
    """A round pool over a spring under pressure: a mound in the middle with an upward vent under one block of water, two blocks of water round it."""
    s = Structure(9, 3, 9)
    rim = ["minecraft:calcite", "minecraft:calcite", "minecraft:tuff"]
    inside = lambda x, z: math.hypot(x - 4, z - 4) < 2.9
    for x in range(9):
        for z in range(9):
            around = [inside(x + dx, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))]
            wet = inside(x, z)
            deep = wet and all(around) and (x, z) != (4, 4)
            s.block(x, 0, z, "minecraft:calcite" if wet else "minecraft:dirt")
            if (x, z) == (4, 4):
                s.block(x, 1, z, "japanese_hot_springs:upward_spring_vent", facing="north", origin="surface")
            elif not deep:
                s.block(x, 1, z, "minecraft:calcite" if wet else "minecraft:dirt")
            if not wet:
                if any(around):
                    s.block(x, 2, z, rim[(x * 3 + z * 5) % 3])
                else:
                    s.block(x, 2, z, "minecraft:grass_block", snowy="false")
    return s


def lake_vents():
    """A small lake with terraces: its spring vent in the west, small vents in two other shores and one on the bed, each in another rock."""
    s = Structure(11, 4, 11)
    far = lambda x, z: math.hypot(x - 5, z - 5)
    for x in range(11):
        for z in range(11):
            depth = 0 if far(x, z) >= 3.9 else 1 if far(x, z) >= 3.1 else 2 if far(x, z) >= 2 else 3
            edge = depth == 0 and any(far(x + dx, z + dz) < 3.9 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            rock = "minecraft:tuff" if z >= 7 else "minecraft:stone" if x >= 7 else "minecraft:calcite"
            for y in range(4 - depth):
                if (x, y, z) == (1, 3, 5):
                    s.block(x, y, z, "japanese_hot_springs:spring_vent", facing="east", origin="surface")
                elif (x, y, z) == (9, 3, 5):
                    s.block(x, y, z, "japanese_hot_springs:small_spring_vent", facing="west")
                elif (x, y, z) == (5, 3, 9):
                    s.block(x, y, z, "japanese_hot_springs:small_spring_vent", facing="north")
                elif (x, y, z) == (5, 0, 5):
                    s.block(x, y, z, "japanese_hot_springs:small_spring_vent", facing="up")
                elif y == 3 and not edge:
                    s.block(x, y, z, "minecraft:grass_block", snowy="false")
                else:
                    s.block(x, y, z, rock)
    return s


def hell_valley():
    """A corner of a hell valley: a lake on the mountain behind, its water falling over the edge of the valley as wide as the river it feeds, a pond, a geyser and fumaroles."""
    s = Structure(11, 8, 11)
    own = "japanese_hot_springs:"
    ground = [own + "fumarole_ash", own + "fumarole_ash", own + "silica_rock", own + "fumarole_ash", own + "altered_clay"]
    beds = [own + "silica_rock", own + "silica_rock", own + "altered_clay", own + "fumarole_ash", own + "silica_rock", own + "altered_clay"]

    def water(x, y, z, direction, falling=False):
        s.block(x, y, z, own + "hot_stream", amount="8", direction=str(direction), falling="true" if falling else "false")

    for x in range(11):
        for z in range(11):
            river = 4 <= x <= 6
            if z >= 8:
                lake = river
                top = 6 if 3 <= x <= 7 else 5 if x in (2, 8) else 4
                for y in range(top + (0 if lake else 1)):
                    turf = not lake and y == top and top < 6
                    s.block(x, y, z, "minecraft:grass_block" if turf else own + "rusty_rock" if (x, z % 2) in ((2, 0), (8, 0)) else beds[y % 6],
                            **({"snowy": "false"} if turf else {}))
                if lake:
                    water(x, 6, z, 6)
            elif river:
                s.block(x, 0, z, own + "silica_rock")
                water(x, 1, z, 6)
                if z == 7:
                    for y in range(2, 7):
                        water(x, y, z, 6, True)
            else:
                pond = 8 <= x <= 9 and 2 <= z <= 4
                s.block(x, 0, z, own + "silica_rock" if pond else ground[(x * 3 + z * 2) % 5])
                if pond:
                    water(x, 1, z, 8)
                else:
                    s.block(x, 1, z, own + "silica_rock" if x >= 7 and 1 <= z <= 5 else ground[(x * 2 + z * 3) % 5])
    s.block(1, 1, 4, own + "geyser", fumarole="false")
    for x, z in ((0, 7), (2, 7), (9, 7)):
        s.block(x, 2, z, own + "yunohana_block")
        s.block(x, 3, z, own + "geyser", fumarole="true")
    s.block(1, 2, 7, own + "yunohana_cluster", age="3", facing="up", waterlogged="false")
    s.block(2, 2, 6, own + "yunohana_cluster", age="1", facing="up", waterlogged="false")
    return s


def hydrothermal_vent():
    """A rocky submarine chimney, with the surrounding water cut away on the viewer's side."""
    s = Structure(7, 5, 7)
    floor = ("minecraft:deepslate", "minecraft:tuff", "minecraft:basalt")
    rocks = {
        (1, 1, 3): "minecraft:blackstone",
        (2, 1, 2): "minecraft:tuff",
        (2, 1, 3): "minecraft:deepslate",
        (2, 1, 4): "minecraft:basalt",
        (3, 1, 3): "minecraft:blackstone",
        (2, 2, 3): "minecraft:basalt",
        (2, 2, 2): "minecraft:blackstone",
        (2, 3, 3): "japanese_hot_springs:hydrothermal_vent",
    }
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, floor[(x + 2 * z) % len(floor)])
    for x in range(1, 7):
        for z in range(1, 6):
            for y in range(1, 5):
                rock = rocks.get((x, y, z))
                if rock == "japanese_hot_springs:hydrothermal_vent":
                    s.block(x, y, z, rock, heat="1")
                elif rock:
                    s.block(x, y, z, rock)
                elif y == 1 or z <= 3:
                    s.block(x, y, z, "minecraft:water", level="0")
    return s


def flume_fittings():
    s = Structure(11, 6, 11)
    for x in range(11):
        for z in range(11):
            s.block(x, 0, z, "minecraft:stone")
    for x in range(4, 7):
        s.block(x, 4, 4, HS + "flume", facing="east", branch="1", open_front="true", open_back="true")
    for x in (4, 6):
        for y, part in enumerate(("base", "middle", "top"), 1):
            s.block(x, y, 4, HS + "flume_support", part=part, axis="x")
    return s


def flumes():
    s = Structure(11, 6, 11)
    for x in range(11):
        for z in range(11):
            s.block(x, 0, z, "minecraft:stone")
    for x in range(4):
        for z in range(3, 8):
            for y in range(1, 4):
                s.block(x, y, z, "minecraft:tuff" if y < 3 else "minecraft:calcite")
            if (x, z) == (0, 5):
                s.block(x, 4, z, "japanese_hot_springs:spring_vent", facing="east")
            elif (x, z) == (3, 5):
                s.block(x, 4, z, "japanese_hot_springs:sluice_gate", facing="east", opening="0")
            elif x in (0, 3) or z in (3, 7):
                s.block(x, 4, z, "minecraft:calcite")
    s.block(4, 4, 5, "japanese_hot_springs:flume", open_front="false", open_back="true", facing="east", branch="6", incoming_left="true", incoming_right="true")
    for z in (4, 6):
        s.block(5, 4, z, "japanese_hot_springs:flume", open_front="true", open_back="true", facing="east", branch="1")
        s.block(6, 4, z, "japanese_hot_springs:flume", open_front="false", open_back="true", facing="east", branch="0")
        s.block(4, 4, z, "japanese_hot_springs:flume", open_front="true", open_back="false", facing="east", branch="1",
                incoming_left=str(z == 6).lower(), incoming_right=str(z == 4).lower())
    for x in range(6, 11):
        for z in range(3, 8):
            if x in (6, 10) or z in (3, 7):
                s.block(x, 1, z, "minecraft:stone_bricks")
    return s


def slopes():
    s = Structure(7, 5, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, "minecraft:stone")
    for z, heights in ((2, [4, 4, 3, 2, 2, 2]), (4, [3, 3, 2, 2, 2, 2])):
        for x, y in enumerate(heights):
            for h in range(1, y):
                s.block(x, h, z, "minecraft:stripped_spruce_log", axis="x" if h == 1 else "y")
            if z == 2 and x in (2, 3):
                s.block(x, y, z, "japanese_hot_springs:sloped_flume", open_front="true", open_back="true", facing="east")
            elif z == 4 and x in (2, 3):
                s.block(x, 2, z, "japanese_hot_springs:half_sloped_flume", open_front="true", open_back="true", facing="east", upper=str(x == 2).lower())
            else:
                s.block(x, y, z, "japanese_hot_springs:flume", open_front="true", open_back=str(x > 0).lower(), facing="east", branch="1")
    return s



def bath_boiler():
    """The 3x3 bath of the bath storyboard raised two blocks on a stone brick plinth, with the spout in its west rim. In the west face of the
    plinth, under the spout and one wall block (the floor), stand a fluid tank and, below it, a kindled Blaze Burner: Create's boiler."""
    s = Structure(7, 6, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(1, 6):
        for z in range(1, 6):
            for y in (1, 2):
                if (x, y, z) in ((1, 1, 3), (1, 2, 3)):
                    continue
                s.block(x, y, z, "minecraft:stone_bricks")
            if (x, z) == (3, 3):
                s.block(x, 3, z, "japanese_hot_springs:bath_drain")
            else:
                s.block(x, 3, z, "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 4, z, "japanese_hot_springs:bath_spout", facing="east")
                else:
                    s.block(x, 4, z, "minecraft:stone_bricks")
    s.block(1, 1, 3, "create:blaze_burner", blaze="kindled")
    s.block(1, 2, 3, "create:fluid_tank", bottom="true", top="true", shape="window")
    return s


def ventilation():
    s = bath(7)
    for x in range(1, 6):
        for y in range(3, 6):
            s.block(x, y, 5, "minecraft:stripped_spruce_log")
        for z in range(1, 6):
            if (x, z) != (3, 3):
                s.block(x, 6, z, "minecraft:birch_planks")
    s.block(3, 6, 3, "japanese_hot_springs:ventilation_fan", facing="down")
    return s


def condensation():
    """A closed bathroom in the snow with windows in its two far walls. The scene never shows the near walls, but they keep the steam in."""
    s = bath(7)
    for x in range(1, 6):
        for z in range(1, 6):
            s.block(x, 6, z, "minecraft:birch_planks")
            if x not in (1, 5) and z not in (1, 5):
                continue
            for y in range(3, 6):
                window = y < 5 and (z == 5 and 1 < x < 5 or x == 5 and 1 < z < 5)
                s.block(x, y, z, "minecraft:glass" if window else "minecraft:stripped_spruce_log")
    for x in range(7):
        for z in range(7):
            if x in (0, 6) or z in (0, 6):
                s.block(x, 1, z, "minecraft:snow", layers=str(1 + (x * 5 + z * 3) % 2))
    return s


def shower_spout():
    """A 3x3 bath one block deep with a wall along its north side: a flume runs out of the wall to a waterfall spout over the bath, and a
    Create pipe from the south runs to a second spout. Both let a thin stream fall into the bath."""
    s = Structure(7, 7, 8)
    for x in range(7):
        for z in range(8):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(1, 6):
        for z in range(1, 6):
            if (x, z) == (3, 3):
                s.block(x, 1, z, "japanese_hot_springs:bath_drain")
            else:
                s.block(x, 1, z, "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 2, z, "japanese_hot_springs:bath_spout", facing="east")
                else:
                    s.block(x, 2, z, "minecraft:stone_bricks")
    for x in range(1, 6):
        for y in range(3, 6):
            if (x, y) == (3, 4):
                s.block(x, y, 1, "japanese_hot_springs:flume", facing="south", open_front="true", open_back="true", incoming_left="false",
                        incoming_right="false", branch="1")
            else:
                s.block(x, y, 1, "minecraft:stone_bricks")
    s.block(3, 4, 0, "japanese_hot_springs:flume", facing="south", open_front="true", open_back="true", incoming_left="false",
            incoming_right="false", branch="1")
    s.block(3, 4, 2, "japanese_hot_springs:shower_spout", facing="south")
    pipe(s, 3, 4, 6, "north", "south")
    pipe(s, 3, 4, 7, "north", "south")
    s.block(3, 4, 5, "japanese_hot_springs:shower_spout", facing="north")
    return mirrored(s)


def bath_outlet():
    """A 3x3 bath one block deep; a Create pipe runs to a bath outlet set on the rim, which pours a broad sheet of water into it."""
    s = Structure(7, 5, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(1, 6):
        for z in range(1, 6):
            s.block(x, 1, z, "japanese_hot_springs:bath_drain" if (x, z) == (3, 3) else "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 2, z, "japanese_hot_springs:bath_spout", facing="east")
                else:
                    s.block(x, 2, z, "minecraft:stone_bricks")
    s.block(3, 3, 1, "japanese_hot_springs:bath_outlet", facing="south")
    pipe(s, 3, 3, 0, "north", "south")
    # The outlet for a corner: it pours to the south-east, so its back faces are the west and north ones.
    s.block(1, 3, 1, "japanese_hot_springs:corner_bath_outlet", facing="east")
    pipe(s, 0, 3, 1, "east", "west")
    return s


def pipe_falls():
    """A 3x3 bath one block deep with a wall along its south side. A Create pipe comes through the wall and ends open over the water."""
    s = Structure(7, 6, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(1, 6):
        for z in range(1, 6):
            s.block(x, 1, z, "minecraft:smooth_stone")
            if (x, z) == (1, 3):
                s.block(x, 2, z, HS + "bath_spout", facing="east")
            elif x in (1, 5) or z in (1, 5):
                s.block(x, 2, z, "minecraft:stone_bricks")
        for y in range(3, 6):
            if (x, y) != (3, 4):
                s.block(x, y, 5, "minecraft:stone_bricks")
    pipe(s, 3, 4, 5, "north", "south")
    pipe(s, 3, 4, 6, "north", "south")
    return s


def town_outlets():
    """A single wooden channel supplies two baths, one through a water box and one through a projecting log."""
    s = Structure(9, 6, 9)
    for x in range(9):
        for z in range(9):
            s.block(x, 0, z, "minecraft:stone_bricks")
    for x in range(1, 8):
        for z in range(1, 6):
            s.block(x, 1, z, HS + "hinoki_planks")
            if z == 1 and x in (2, 6):
                s.block(x, 2, z, HS + "bath_spout", facing="south")
            elif x in (1, 4, 7) or z in (1, 5):
                s.block(x, 2, z, HS + "hinoki_planks")
    for x in range(2, 7):
        for y in range(1, 4):
            s.block(x, y, 7, "minecraft:stripped_spruce_log", axis="y")
        facing = "west" if x == 3 else "east" if x == 5 else "north"
        s.block(x, 4, 7, HS + "flume", facing=facing, open_front=str(x != 4).lower(), open_back=str(x not in (2, 6)).lower(),
                incoming_left=str(x in (4, 6)).lower(), incoming_right=str(x in (2, 4)).lower(), branch="6" if x == 4 else "1")
    for x, height in ((2, 3), (4, 4), (6, 4)):
        z = 8 if x == 4 else 6
        for y in range(1, height):
            s.block(x, y, z, "minecraft:stripped_spruce_log", axis="y")
        if x == 2:
            s.block(x, height, z, HS + "sloped_flume", facing="north", open_back="true", open_front="true")
        else:
            s.block(x, height, z, HS + "flume", facing="north", open_back="true", open_front="true", branch="1")
    for x in (1, 3):
        s.block(x, 3, 5, HS + "hinoki_slab", type="bottom")
    s.block(2, 3, 5, HS + "hinoki_masu", facing="north")
    s.block(6, 3, 5, "minecraft:stripped_dark_oak_log", axis="y")
    s.block(6, 4, 5, HS + "log_spout", facing="north")
    return s


def rock_outlet():
    """An open-air bath of boulders. A rock outlet on its rim takes the water of a flume from behind."""
    s = Structure(8, 5, 8)
    for x in range(8):
        for z in range(8):
            s.block(x, 0, z, "minecraft:moss_block")
    for x in range(1, 6):
        for z in range(1, 6):
            s.block(x, 1, z, "minecraft:mossy_cobblestone")
            if (x, z) == (1, 3):
                s.block(x, 2, z, HS + "bath_spout", facing="east")
            elif z == 5:
                s.block(x, 2, z, "minecraft:mossy_cobblestone")
            elif x in (1, 5) or z == 1:
                s.block(x, 2, z, HS + "bath_boulder", facing="west" if x == 1 else "east" if x == 5 else "north")
    for x in (1, 2, 4, 5):
        s.block(x, 3, 5, HS + "bath_boulder", facing="north" if x % 2 else "south")
    s.block(3, 3, 5, HS + "rock_bath_outlet", facing="north")
    for x in (2, 4):
        for y in range(1, 4):
            s.block(x, y, 6, "minecraft:mossy_cobblestone")
    for z in (6, 7):
        s.block(3, 1, z, "minecraft:mossy_cobblestone")
        s.block(3, 2, z, "minecraft:mossy_cobblestone")
        s.block(3, 3, z, HS + "flume", facing="north", open_front="true", open_back="true", incoming_left="false",
                incoming_right="false", branch="1")
    return s


def mirrored(s):
    """The same structure seen from the other side (z reversed, north and south swapped), so that the wall does not hide the bath."""
    flip = {"north": "south", "south": "north"}
    m = Structure(*s.size)
    for x, y, z, index in s.blocks:
        name, properties = s.palette[index]
        turned = {}
        for key, value in properties:
            if key in flip:
                turned[flip[key]] = value
            elif key == "facing" and value in flip:
                turned[key] = flip[value]
            else:
                turned[key] = value
        m.block(x, y, s.size[2] - 1 - z, name, **turned)
    return m


def timber():
    """Two small wooden baths and a representative tree of each species."""
    s = Structure(11, 9, 11)
    for x in range(11):
        for z in range(11):
            s.block(x, 0, z, "minecraft:grass_block")
    for left, wood in [(1, "sugi"), (6, "hinoki")]:
        prefix = "japanese_hot_springs:"
        for x in range(left, left + 4):
            for z in range(1, 5):
                s.block(x, 1, z, prefix + ("bath_drain" if (x, z) == (left + 1, 2) else wood + "_planks"))
                if x in (left, left + 3) or z in (1, 4):
                    if (x, z) == (left, 3):
                        s.block(x, 2, z, prefix + "bath_spout", facing="east")
                    else:
                        s.block(x, 2, z, prefix + "stripped_" + wood + "_log", axis="y")
        center = left + 1
        height = 6 if wood == "sugi" else 7
        for y in range(1, height + 1):
            s.block(center, y, 8, prefix + wood + "_log", axis="y")
        for y in range(3 if wood == "sugi" else 5, height + 2):
            radius = 2 if wood == "sugi" and y in (3, 5) else 1
            if y == height + 1:
                radius = 0
            for dx in range(-radius, radius + 1):
                for dz in range(-radius, radius + 1):
                    if (dx, dz) == (0, 0) and y <= height:
                        continue
                    if abs(dx) == abs(dz) == 2:
                        continue
                    s.block(center + dx, y, 8 + dz, prefix + wood + "_leaves", persistent="true")
    return s


def sauna():
    """A sauna of spruce planks with two tiers of benches along its west wall, a stove and a thermometer on the north, a doorway on the east, a rest chair outside."""
    s = Structure(11, 6, 7)
    for x in range(11):
        for z in range(7):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(1, 7):
        for z in range(1, 6):
            for y in (1, 2, 3):
                edge = x in (1, 6) or z in (1, 5)
                if edge and not (x == 6 and z == 3 and y < 3):
                    s.block(x, y, z, "minecraft:spruce_planks")
            s.block(x, 4, z, "minecraft:spruce_planks")
    for z in (2, 3, 4):
        s.block(2, 1, z, "minecraft:spruce_planks")
        s.block(2, 2, z, "japanese_hot_springs:sauna_bench", facing="east")
        s.block(3, 1, z, "japanese_hot_springs:sauna_bench", facing="east")
    s.block(5, 1, 2, "japanese_hot_springs:sauna_stove", facing="south", lit="false", heat="0")
    s.block(4, 3, 2, "japanese_hot_springs:sauna_thermometer", facing="south", level="0")
    s.block(9, 1, 3, "japanese_hot_springs:rest_chair", facing="west")
    s.block(4, 1, 2, "japanese_hot_springs:sauna_ladle", facing="south", water="0")
    for x in (7, 8):
        for y in (1, 2, 3):
            s.block(x, y, 1, "minecraft:spruce_planks")
    s.block(8, 3, 2, "japanese_hot_springs:shower", facing="south", open="false")
    s.block(7, 1, 2, "japanese_hot_springs:yuoke", facing="south", water="cold")
    return s


def kakeyu():
    """A washing corner: a small pool in a granite rim, and against a wall a faucet with a pail under it and a shower."""
    s = Structure(7, 5, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(3, 7):
        for z in range(4):
            if x in (4, 5) and z in (1, 2):
                s.block(x, 1, z, "minecraft:water", level="0")
            else:
                s.block(x, 1, z, "japanese_hot_springs:mikage_bath_rim")
    for x in range(1, 7):
        for y in (1, 2, 3):
            s.block(x, y, 5, "minecraft:spruce_planks")
    s.block(2, 2, 4, "japanese_hot_springs:wash_faucet", facing="north", open="false")
    s.block(2, 1, 4, "japanese_hot_springs:yuoke", facing="north", water="none")
    s.block(5, 3, 4, "japanese_hot_springs:shower", facing="north", open="false")
    return s


def geyser():
    s = Structure(7, 6, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, 'japanese_hot_springs:altered_clay' if abs(x - 2) + abs(z - 3) < 2 else 'japanese_hot_springs:silica_rock' if (x * 2 + z) % 5 == 0 else 'japanese_hot_springs:fumarole_ash')
    s.block(2, 1, 3, 'japanese_hot_springs:geyser', fumarole='false')
    for x in range(3,7):
        s.block(x, 1, 3, 'japanese_hot_springs:flume', facing='east', open_front='true', open_back='true')
    return s


def mud_bath():
    s = Structure(7, 6, 7)
    for x in range(7):
        for z in range(7):
            inside = 1 <= x <= 3 and 2 <= z <= 4
            s.block(x, 0, z, 'minecraft:mud' if inside else 'minecraft:polished_andesite')
            if x == 0 and z == 3:
                s.block(x, 1, z, 'japanese_hot_springs:bath_spout', facing='east')
            elif x <= 4 and 1 <= z <= 5 and not inside:
                s.block(x, 1, z, 'minecraft:birch_planks')
    for y in range(1,5):
        s.block(5, y, 4, 'minecraft:dark_prismarine')
    s.block(5, 3, 3, 'japanese_hot_springs:shower', facing='north', open='true')
    return s


def yuzu_bath():
    s = Structure(9, 7, 9)
    for x in range(9):
        for z in range(9):
            s.block(x, 0, z, "minecraft:grass_block")
            if 1 <= x <= 5 and 1 <= z <= 5:
                s.block(x, 1, z, "minecraft:smooth_stone")
                if (x, z) == (1, 3):
                    s.block(x, 2, z, "japanese_hot_springs:bath_spout", facing="east")
                elif x in (1, 5) or z in (1, 5):
                    s.block(x, 2, z, "minecraft:stone_bricks")
    for y in range(1, 4):
        s.block(7, y, 6, "japanese_hot_springs:yuzu_log", axis="y")
    for x in range(6, 9):
        for z in range(5, 8):
            for y in range(3, 6):
                d = abs(x - 7) + abs(z - 6)
                if (y == 3 and not d) or (y == 5 and d == 2):
                    continue
                s.block(x, y, z, "japanese_hot_springs:yuzu_leaves", persistent="true",
                        ripe="true" if (x + y + z) % 2 else "false")
    return s


def mineral_deposits():
    """A filled-bath preview with a stone outlet and a row of flumes alongside it."""
    s = Structure(8, 4, 8)
    for x in range(8):
        for z in range(8):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(1, 6):
        for z in range(1, 6):
            s.block(x, 1, z, "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 2, z, "japanese_hot_springs:bath_spout", facing="east")
                else:
                    s.block(x, 2, z, "minecraft:stone_bricks")
    s.block(3, 3, 1, "japanese_hot_springs:bath_outlet", facing="south")
    for z in range(1, 6):
        s.block(6, 1, z, "minecraft:smooth_stone")
        s.block(6, 2, z, "japanese_hot_springs:flume", facing="south",
                open_front=str(z != 5).lower(), open_back=str(z != 1).lower(),
                branch="1" if z != 5 else "0", incoming_left="false", incoming_right="false")
    return s


def steaming():
    """Two food steamers, over a steam vent and a campfire, and the counter of a shop before them."""
    s = Structure(7, 4, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, "minecraft:polished_andesite" if (x + z) % 2 else "minecraft:smooth_stone")
    s.block(2, 1, 3, "japanese_hot_springs:steam_vent")
    s.block(2, 2, 3, "japanese_hot_springs:food_steamer", facing="north", steaming="true")
    s.block(4, 1, 3, "minecraft:campfire", facing="north", lit="true", signal_fire="false", waterlogged="false")
    s.block(4, 2, 3, "japanese_hot_springs:food_steamer", facing="north", steaming="true")
    s.block(3, 1, 1, "japanese_hot_springs:shop_counter", facing="north")
    return s


def basin(size_x, size_z, x0, z0, x1, z1, rim, floor):
    """A smooth stone base with a tub one block deep on it: rim x0..x1 by z0..z1 in layer 2 over a floor in layer 1."""
    s = Structure(size_x, 5, size_z)
    for x in range(size_x):
        for z in range(size_z):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            s.block(x, 1, z, floor)
            if x in (x0, x1) or z in (z0, z1):
                s.block(x, 2, z, rim)
    return s


def yumomi():
    """A hot tub of hinoki with the stand of the boards behind it."""
    s = basin(7, 7, 1, 0, 5, 4, HS + "hinoki_planks", HS + "hinoki_planks")
    s.block(1, 2, 2, HS + "bath_spout", facing="east")
    for x, boards in ((2, 3), (4, 0)):
        s.block(x, 1, 5, "minecraft:spruce_planks")
        s.block(x, 2, 5, HS + "yumomi_rack", facing="north", boards=str(boards))
    return s


def jet_bath():
    """A tub with two pairs of nozzles in its south wall."""
    s = basin(7, 7, 0, 0, 6, 6, HS + "polished_mikage_stone", HS + "mosaic_tile")
    s.block(0, 2, 3, HS + "bath_spout", facing="east")
    for x in (2, 4):
        s.block(x, 2, 6, HS + "jet_nozzle", facing="north", enabled="true")
    return s


def electric_bath():
    """A tub three blocks wide between two plates."""
    s = basin(7, 7, 1, 1, 5, 5, HS + "polished_mikage_stone", HS + "mosaic_tile")
    s.block(3, 2, 5, HS + "bath_spout", facing="north")
    s.block(1, 2, 3, HS + "bath_electrode", facing="east", strength="0", powered="false")
    s.block(5, 2, 3, HS + "bath_electrode", facing="west", strength="0", powered="false")
    return s


def sitting_bath():
    """Three seats on the rim of a shallow tub, with a flume from behind to the middle one."""
    s = basin(7, 7, 1, 0, 5, 3, HS + "polished_mikage_stone", HS + "mosaic_tile")
    s.block(1, 2, 2, HS + "bath_spout", facing="east")
    for x in (2, 3, 4):
        s.block(x, 3, 3, HS + ("hinoki_sitting_bath" if x == 4 else "sitting_bath"), facing="north")
    for z in (4, 5, 6):
        for y in (1, 2):
            s.block(3, y, z, "minecraft:spruce_planks")
        s.block(3, 3, z, HS + "flume", facing="north", open_front="true", open_back="true", incoming_left="false", incoming_right="false", branch="1")
    return s


def stone_bath():
    """Two stone beds in a small room; hot water runs in a flume two blocks below their feet."""
    s = Structure(7, 7, 7)
    for x in range(7):
        for z in range(7):
            if z == 2:
                s.block(x, 0, z, HS + "flume", facing="east", open_front="true", open_back="true", incoming_left="false", incoming_right="false", branch="1")
            else:
                s.block(x, 0, z, "minecraft:smooth_stone")
            s.block(x, 1, z, HS + "hinoki_planks")
            for y in (2, 3, 4):
                if x in (0, 6) or z in (0, 6):
                    s.block(x, y, z, HS + "sugi_planks")
            s.block(x, 5, z, HS + "sugi_planks")
    for x in (2, 4):
        for z, part in ((2, "foot"), (3, "head")):
            s.block(x, 2, z, HS + "stone_bath", facing="south", part=part, warm="false")
    return s


STORYBOARDS = {"yuzu_bath": yuzu_bath, "yumomi": yumomi, "jet_bath": jet_bath, "electric_bath": electric_bath, "sitting_bath": sitting_bath, "stone_bath": stone_bath, "steaming": steaming, "hell_valley": hell_valley, "kawayu": kawayu, "noren": noren, "sliding_doors": sliding_doors, "tiled_roof": tiled_roof, "japanese_room": japanese_room, "washing_place": washing_place, "mineral_deposits": mineral_deposits, "mud_bath": mud_bath, "geyser": geyser, "furnishings": furnishings, "sauna": sauna, "kakeyu": kakeyu, "vibra": vibra, "shower_spout": shower_spout, "bath_outlet": bath_outlet, "pipe_falls": pipe_falls, "rock_outlet": rock_outlet, "town_outlets": town_outlets, "timber": timber, "meters": meters, "ventilation": ventilation, "condensation": condensation, "slopes": slopes, "flumes": flumes, "flume_fittings": flume_fittings, "bath_boiler": bath_boiler, "wellhead": wellhead, "bath": bath, "bath_extras": bath_extras, "yunohana": yunohana, "yunohana_cluster": yunohana_cluster, "natural_pool": natural_pool, "cave_spring": cave_spring, "cold_spring": cold_spring, "hot_river": hot_river, "spouting_pool": spouting_pool, "lake_vents": lake_vents, "hydrothermal_vent": hydrothermal_vent}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, build in STORYBOARDS.items():
        target = OUT / f"{name}.nbt"
        target.write_bytes(build().encode())
        print("wrote", target)
    return 0


if __name__ == "__main__":
    sys.exit(main())
