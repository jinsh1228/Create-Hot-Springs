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

    def encode(self):
        palette = []
        for name, properties in self.palette:
            entries = [named(TAG_STRING, "Name", string(name))]
            if properties:
                entries.append(named(TAG_COMPOUND, "Properties", compound([named(TAG_STRING, k, string(v)) for k, v in properties])))
            palette.append(compound(entries))
        blocks = [compound([named(TAG_LIST, "pos", int_list([x, y, z])), named(TAG_INT, "state", struct.pack(">i", state))])
                  for x, y, z, state in self.blocks]
        root = compound([
            named(TAG_INT, "DataVersion", struct.pack(">i", DATA_VERSION)),
            named(TAG_LIST, "size", int_list(list(self.size))),
            named(TAG_LIST, "palette", compound_list(palette)),
            named(TAG_LIST, "blocks", compound_list(blocks)),
            named(TAG_LIST, "entities", compound_list([])),
        ])
        return gzip.compress(named(TAG_COMPOUND, "", root), mtime=0)


def pipe(s, x, y, z, *open_sides):
    sides = ("north", "south", "east", "west", "up", "down")
    s.block(x, y, z, "create:fluid_pipe", waterlogged="false", **{side: str(side in open_sides).lower() for side in sides})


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


STORYBOARDS = {"wellhead": wellhead}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, build in STORYBOARDS.items():
        target = OUT / f"{name}.nbt"
        target.write_bytes(build().encode())
        print("wrote", target)
    return 0


if __name__ == "__main__":
    sys.exit(main())
