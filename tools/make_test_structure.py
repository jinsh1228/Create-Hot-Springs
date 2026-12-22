"""Writes the empty GameTest structures: a stone floor and air above, in Minecraft's gzipped structure NBT."""
import gzip
import struct
import sys
from pathlib import Path

DATA_VERSION = 3955  # Minecraft 1.21.1
OUT = Path(__file__).resolve().parent.parent / "src/main/resources/data/japanese_hot_springs/structure"
SIZES = {"vent_seabed": (32, 42, 32), "empty": (16, 5, 5), "spring_basin": (12, 5, 11), "river": (32, 6, 32)}

TAG_END, TAG_INT, TAG_STRING, TAG_LIST, TAG_COMPOUND = 0, 3, 8, 9, 10


def string(value):
    data = value.encode("utf-8")
    return struct.pack(">H", len(data)) + data


def named(tag, name, payload):
    return bytes([tag]) + string(name) + payload


def compound(entries):
    return b"".join(entries) + bytes([TAG_END])


def int_list(values):
    return bytes([TAG_INT]) + struct.pack(">i", len(values)) + b"".join(struct.pack(">i", v) for v in values)


def compound_list(items):
    if not items:
        return bytes([TAG_END]) + struct.pack(">i", 0)
    return bytes([TAG_COMPOUND]) + struct.pack(">i", len(items)) + b"".join(items)


def structure(size):
    x, y, z = size
    palette = [compound([named(TAG_STRING, "Name", string("minecraft:stone"))])]
    blocks = [compound([named(TAG_LIST, "pos", int_list([bx, 0, bz])), named(TAG_INT, "state", struct.pack(">i", 0))])
              for bx in range(x) for bz in range(z)]
    root = compound([
        named(TAG_INT, "DataVersion", struct.pack(">i", DATA_VERSION)),
        named(TAG_LIST, "size", int_list([x, y, z])),
        named(TAG_LIST, "palette", compound_list(palette)),
        named(TAG_LIST, "blocks", compound_list(blocks)),
        named(TAG_LIST, "entities", compound_list([])),
    ])
    return named(TAG_COMPOUND, "", root)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, size in SIZES.items():
        target = OUT / f"{name}.nbt"
        target.write_bytes(gzip.compress(structure(size), mtime=0))
        print(target.relative_to(OUT.parent.parent.parent.parent.parent.parent))
    return 0


if __name__ == "__main__":
    sys.exit(main())
