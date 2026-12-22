"""Writes the Ponder storyboards (assets/create_hot_springs/ponder/*.nbt) in Minecraft's gzipped structure NBT.

Each storyboard is listed here block by block, so a scene's world can be changed and written again.
Usage: python3 tools/make_ponder_structures.py
"""
import gzip
import struct
import sys
from pathlib import Path

from make_test_structure import DATA_VERSION, TAG_INT, TAG_LIST, TAG_STRING, compound, compound_list, int_list, named, string

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/create_hot_springs/ponder"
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
            s.block(x, 0, z, "minecraft:water" if (x,z)==(7,2) else "create_hot_springs:hinoki_planks")
        for y in range(1,5):
            s.block(x, y, 7, "create_hot_springs:sugi_planks" if x%4 else "minecraft:spruce_log")
    for name,x,y,z in [
        ("noren",2,3,2), ("bamboo_blind",3,3,2), ("fuji_mural",5,3,2), ("bath_clock",6,3,2),
        ("bath_counter",2,1,5), ("bath_stool",5,1,5), ("dressing_basket",4,1,4), ("yumori_basket",3,1,6),
        ("wooden_tub",6,1,5), ("duckboard",4,1,6), ("stone_lantern",1,1,7),
        ("shishi_odoshi",7,1,7), ("bamboo_fence",7,1,3)]:
        s.block(x, y, 8-z, "create_hot_springs:"+name, facing="north", open="false")
    s.block(1, 1, 5, "create_hot_springs:sauna_stove", facing="north", lit="false")
    s.block(6, 1, 1, "create_hot_springs:rest_chair", facing="west")
    return s


def wellhead():
    """Bedrock, a short column of pipes standing for the hundred and more of a real well, the wellhead, a pump and a tank."""
    s = Structure(5, 6, 5)
    for x in range(5):
        for z in range(5):
            s.block(x, 0, z, "minecraft:bedrock")
    for y in range(1, 4):
        pipe(s, 2, y, 2, "up", "down")
    s.block(2, 4, 2, "create_hot_springs:wellhead")
    s.block(1, 4, 2, "create:mechanical_pump", facing="west", waterlogged="false")
    s.block(1, 4, 1, "create:cogwheel", axis="x", waterlogged="false")
    s.block(0, 4, 2, "create:fluid_tank", bottom="true", top="true", shape="window")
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
                s.block(x, 1, z, "create_hot_springs:bath_drain")
            else:
                s.block(x, 1, z, "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 2, z, "create_hot_springs:bath_spout", facing="east")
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
                s.block(x, 1, z, "create_hot_springs:vibra", enabled="true")
            else:
                s.block(x, 1, z, "minecraft:smooth_stone")
            if (x, z) == (1, 3):
                s.block(x, 2, z, "create_hot_springs:bath_spout", facing="east")
            elif x in (1, 7) or z in (0, 6):
                s.block(x, 2, z, "minecraft:stone_bricks")
    return s


def bath_extras():
    """The 3x3 bath of the bath storyboard moved two blocks east, with its water drawn from the drain under the floor by a pump, through a
    Bath Filter west of the bath and back up to the spout by a second pump. The south rim leaves room outside for a notice board."""
    s = Structure(8, 4, 7)
    line = {(5, 0, 3), (4, 0, 3), (3, 0, 3), (3, 0, 2), (2, 0, 3)}
    for x in range(8):
        for z in range(7):
            if (x, 0, z) not in line:
                s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(3, 8):
        for z in range(1, 6):
            if (x, z) == (5, 3):
                s.block(x, 1, z, "create_hot_springs:bath_drain")
            elif (x, z) != (3, 3):
                s.block(x, 1, z, "minecraft:smooth_stone")
            if x in (3, 7) or z in (1, 5):
                if (x, z) == (3, 3):
                    s.block(x, 2, z, "create_hot_springs:bath_spout", facing="east")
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
    s.block(1, 1, 3, "create_hot_springs:bath_filter", facing="west")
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
        s.block(x, 1, 2, "create_hot_springs:flume", open_front=str(x != 5).lower(), open_back=str(x != 0).lower(), facing="east", branch="1" if x != 5 else "0",
                incoming_left="false", incoming_right="false")
    return s


def yunohana_cluster():
    """A yunohana block on a stone floor with a pool of water beside it; the scene grows clusters on the block."""
    s = Structure(7, 4, 5)
    for x in range(7):
        for z in range(5):
            s.block(x, 0, z, "minecraft:smooth_stone")
    s.block(3, 1, 2, "create_hot_springs:yunohana_block")
    s.block(3, 2, 2, "create_hot_springs:yunohana_cluster", age="0", facing="up", waterlogged="false")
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
                s.block(x, 1, z, "create_hot_springs:spring_vent", facing="east")
            else:
                s.block(x, 1, z, rim[(x * 3 + z * 5) % 3])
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
                s.block(x, 1, z, "create_hot_springs:spring_vent", facing="west", origin="cave")
            else:
                s.block(x, 1, z, rim[(x + 2 * z) % 3])
    for x in range(1, 7):
        for y in range(1, 6):
            s.block(x, y, 8, rock[(x * 5 + y * 3) % 4])
        for z in range(6, 8):
            seeps = (x, z) in ((2, 6), (4, 6))
            s.block(x, 5, z, "create_hot_springs:dripping_sinter" if seeps else "minecraft:dripstone_block")
    for x, z, length in ((2, 6, 1), (4, 6, 2), (5, 6, 1)):
        for i in range(length):
            s.block(x, 4 - i, z, "minecraft:pointed_dripstone", vertical_direction="down", waterlogged="false",
                    thickness="tip" if i == length - 1 else "frustum")
    for x, z in ((5, 1), (6, 1), (7, 1), (6, 0), (6, 2)):
        s.block(x, 1, z, "create_hot_springs:steam_vent" if (x, z) == (6, 1) else "minecraft:smooth_basalt")
    for x, y, z, age in ((5, 2, 1, 2), (7, 2, 1, 1), (6, 2, 2, 3), (1, 2, 4, 3), (4, 2, 7, 1)):
        s.block(x, y, z, "create_hot_springs:sulfur_crystal", age=str(age), facing="up", waterlogged="false")
    return s


def artesian_well():
    """A natural artesian well: the pool of natural_pool in stone bricks, with the stone head of the well standing over the spring vent."""
    s = Structure(7, 3, 7)
    for x in range(7):
        for z in range(7):
            inside = 2 <= x <= 4 and 2 <= z <= 4
            s.block(x, 0, z, "minecraft:stone_bricks" if inside else "minecraft:grass_block", **({} if inside else {"snowy": "false"}))
    rim = ["minecraft:stone_bricks", "minecraft:stone_bricks", "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks"]
    for x in range(1, 6):
        for z in range(1, 6):
            if 2 <= x <= 4 and 2 <= z <= 4:
                continue
            if (x, z) == (1, 3):
                s.block(x, 1, z, "create_hot_springs:spring_vent", facing="east")
                s.block(x, 2, z, "create_hot_springs:artesian_well")
            else:
                s.block(x, 1, z, rim[(x * 3 + z * 5) % len(rim)])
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
        (2, 3, 3): "create_hot_springs:hydrothermal_vent",
    }
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, floor[(x + 2 * z) % len(floor)])
    for x in range(1, 7):
        for z in range(1, 6):
            for y in range(1, 5):
                rock = rocks.get((x, y, z))
                if rock == "create_hot_springs:hydrothermal_vent":
                    s.block(x, y, z, rock, heat="1")
                elif rock:
                    s.block(x, y, z, rock)
                elif y == 1 or z <= 3:
                    s.block(x, y, z, "minecraft:water", level="0")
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
                s.block(x, 4, z, "create_hot_springs:spring_vent", facing="east")
            elif (x, z) == (3, 5):
                s.block(x, 4, z, "create_hot_springs:sluice_gate", facing="east", opening="0")
            elif x in (0, 3) or z in (3, 7):
                s.block(x, 4, z, "minecraft:calcite")
    s.block(4, 4, 5, "create_hot_springs:flume", open_front="false", open_back="true", facing="east", branch="6", incoming_left="true", incoming_right="true")
    for z in (4, 6):
        for x in (5, 6):
            s.block(x, 4, z, "create_hot_springs:flume", open_front="true", open_back="true", facing="east", branch="1")
        s.block(4, 4, z, "create_hot_springs:flume", open_front="true", open_back="false", facing="east", branch="1",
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
    for z in (2, 4):
        for x in range(1, 6):
            s.block(x, 1, z, "minecraft:stripped_spruce_log", axis="x")
            if x == 1:
                s.block(x, 2, z, "minecraft:stripped_spruce_log", axis="y")
            if z == 2 and x == 2:
                s.block(x, 2, z, "create_hot_springs:sloped_flume", open_front="true", open_back="true", facing="east")
            elif z == 4 and x in (2, 3):
                s.block(x, 2, z, "create_hot_springs:half_sloped_flume", open_front="true", open_back="true", facing="east", upper=str(x == 2).lower())
            else:
                s.block(x, 3 if x == 1 else 2, z, "create_hot_springs:flume", open_front="true", open_back="true", facing="east", branch="1")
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
                s.block(x, 3, z, "create_hot_springs:bath_drain")
            else:
                s.block(x, 3, z, "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 4, z, "create_hot_springs:bath_spout", facing="east")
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
    s.block(3, 6, 3, "create_hot_springs:ventilation_fan", facing="down")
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
                s.block(x, 1, z, "create_hot_springs:bath_drain")
            else:
                s.block(x, 1, z, "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 2, z, "create_hot_springs:bath_spout", facing="east")
                else:
                    s.block(x, 2, z, "minecraft:stone_bricks")
    for x in range(1, 6):
        for y in range(3, 6):
            if (x, y) == (3, 4):
                s.block(x, y, 1, "create_hot_springs:flume", facing="south", open_front="true", open_back="true", incoming_left="false",
                        incoming_right="false", branch="1")
            else:
                s.block(x, y, 1, "minecraft:stone_bricks")
    s.block(3, 4, 0, "create_hot_springs:flume", facing="south", open_front="true", open_back="true", incoming_left="false",
            incoming_right="false", branch="1")
    s.block(3, 4, 2, "create_hot_springs:shower_spout", facing="south")
    pipe(s, 3, 4, 6, "north", "south")
    pipe(s, 3, 4, 7, "north", "south")
    s.block(3, 4, 5, "create_hot_springs:shower_spout", facing="north")
    return mirrored(s)


def bath_outlet():
    """A 3x3 bath one block deep; a Create pipe runs to a bath outlet set on the rim, which pours a broad sheet of water into it."""
    s = Structure(7, 5, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(1, 6):
        for z in range(1, 6):
            s.block(x, 1, z, "create_hot_springs:bath_drain" if (x, z) == (3, 3) else "minecraft:smooth_stone")
            if x in (1, 5) or z in (1, 5):
                if (x, z) == (1, 3):
                    s.block(x, 2, z, "create_hot_springs:bath_spout", facing="east")
                else:
                    s.block(x, 2, z, "minecraft:stone_bricks")
    s.block(3, 3, 1, "create_hot_springs:bath_outlet", facing="south")
    pipe(s, 3, 3, 0, "north", "south")
    # The outlet for a corner: it pours to the south-east, so its back faces are the west and north ones.
    s.block(1, 3, 1, "create_hot_springs:corner_bath_outlet", facing="east")
    pipe(s, 0, 3, 1, "east", "west")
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
        prefix = "create_hot_springs:"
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
    """A 3x3 sauna of spruce planks with a stove, a thermometer on its west wall and a doorway on the east, and a rest chair outside."""
    s = Structure(10, 5, 7)
    for x in range(10):
        for z in range(7):
            s.block(x, 0, z, "minecraft:smooth_stone")
    for x in range(1, 6):
        for z in range(1, 6):
            for y in (1, 2):
                edge = x in (1, 5) or z in (1, 5)
                if edge and not (x == 5 and z == 3):
                    s.block(x, y, z, "minecraft:spruce_planks")
            s.block(x, 3, z, "minecraft:spruce_planks")
    s.block(3, 1, 4, "create_hot_springs:sauna_stove", facing="north", lit="false")
    s.block(2, 2, 3, "create_hot_springs:sauna_thermometer", facing="east", level="0")
    s.block(8, 1, 3, "create_hot_springs:rest_chair", facing="west")
    return s


def geyser():
    s = Structure(7, 6, 7)
    for x in range(7):
        for z in range(7):
            s.block(x, 0, z, 'minecraft:tuff' if x+z < 4 else 'minecraft:calcite')
    s.block(2, 1, 3, 'create_hot_springs:geyser')
    for x in range(3,7):
        s.block(x, 1, 3, 'create_hot_springs:flume', facing='east', open_front='true', open_back='true')
    return s


def mud_bath():
    s = Structure(7, 6, 7)
    for x in range(7):
        for z in range(7):
            inside = 1 <= x <= 3 and 2 <= z <= 4
            s.block(x, 0, z, 'minecraft:mud' if inside else 'minecraft:polished_andesite')
            if x == 0 and z == 3:
                s.block(x, 1, z, 'create_hot_springs:bath_spout', facing='east')
            elif x <= 4 and 1 <= z <= 5 and not inside:
                s.block(x, 1, z, 'minecraft:birch_planks')
    for y in range(1,5):
        s.block(5, y, 4, 'minecraft:dark_prismarine')
    s.block(5, 3, 3, 'create_hot_springs:shower', facing='north', open='true')
    return s


STORYBOARDS = {"mud_bath": mud_bath, "geyser": geyser, "furnishings": furnishings, "sauna": sauna, "vibra": vibra, "shower_spout": shower_spout, "bath_outlet": bath_outlet, "timber": timber, "meters": natural_pool, "ventilation": ventilation, "slopes": slopes, "flumes": flumes, "bath_boiler": bath_boiler, "wellhead": wellhead, "bath": bath, "bath_extras": bath_extras, "yunohana": yunohana, "yunohana_cluster": yunohana_cluster, "natural_pool": natural_pool, "cave_spring": cave_spring, "artesian_well": artesian_well, "hydrothermal_vent": hydrothermal_vent}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, build in STORYBOARDS.items():
        target = OUT / f"{name}.nbt"
        target.write_bytes(build().encode())
        print("wrote", target)
    return 0


if __name__ == "__main__":
    sys.exit(main())
