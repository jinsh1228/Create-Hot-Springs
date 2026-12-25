"""The pattern of the yunohana blocks, which runs on from block to block, over their edges too, and never lines up in rows.

The pattern fills space and every face of a block is a cut through it, so faces that meet always agree. It comes back only every BLOCKS blocks,
along slanting lines: the block at x, y, z has the number (x + UP * y + SOUTH * z) mod BLOCKS, and blocks of one number are at least seven apart.
CrustModel.java picks the tile of a face by the same numbers.
"""
import random

from PIL import Image

BLOCKS = 64
UP = 19
SOUTH = 10
# Tiles in a row of a sheet.
ROW = 8


def number(x, y, z):
    return (x + UP * y + SOUTH * z) % BLOCKS


class Noise:
    """Smooth noise with its own number of cells to the block along each axis."""

    def __init__(self, rng, cells):
        self.cells = cells
        nx, ny, nz = cells
        self.values = [[[[rng.random() for _ in range(nz)] for _ in range(ny)] for _ in range(nx)] for _ in range(BLOCKS)]

    def node(self, i, j, k):
        nx, ny, nz = self.cells
        return self.values[number(i // nx, j // ny, k // nz)][i % nx][j % ny][k % nz]

    def at(self, x, y, z):
        """The value at a place in blocks."""
        parts = []
        for place, count in zip((x, y, z), self.cells):
            whole = int(place * count // 1)
            f = place * count - whole
            parts.append((whole, f * f * (3 - 2 * f)))
        (i, u), (j, v), (k, w) = parts
        value = 0
        for di, su in ((0, 1 - u), (1, u)):
            for dj, sv in ((0, 1 - v), (1, v)):
                for dk, sw in ((0, 1 - w), (1, w)):
                    if su * sv * sw:
                        value += su * sv * sw * self.node(i + di, j + dj, k + dk)
        return value


def sheets(seed, tones, layered=False):
    """The faces across x, y and z, 64 tiles each: broad patches with a fine grain, or for sulfur thin wavy layers. The tones are dark to light."""
    rng = random.Random(seed)
    octaves = [(.45, Noise(rng, (2, 6, 2))), (.35, Noise(rng, (4, 4, 4))), (.2, Noise(rng, (8, 8, 8)))] if layered \
        else [(.6, Noise(rng, (4, 4, 4))), (.4, Noise(rng, (8, 8, 8)))]
    grain = .1 if layered else .2
    images = {}
    values = {}
    for axis in "xyz":
        for tile in range(BLOCKS):
            for t in range(16):
                for s in range(16):
                    # Across x a tile lies along z and down y, across y along x and z, across z along x and down y.
                    a, b = (s + .5) / 16, (t + .5) / 16
                    place = (tile, 1 - b, a) if axis == "x" else (tile + a, 0, b) if axis == "y" else (tile + a, 1 - b, 0)
                    value = sum(share * noise.at(*place) for share, noise in octaves) + grain * (rng.random() - .5)
                    values[axis, tile % ROW * 16 + s, tile // ROW * 16 + t] = value
    order = sorted(values.values())
    limits = [order[int(len(order) * part)] for part in ((.08, .27, .8) if layered else (.1, .42, .82))]
    for axis in "xyz":
        images[axis] = Image.new("RGBA", (ROW * 16, BLOCKS // ROW * 16))
    for (axis, x, y), value in values.items():
        images[axis].putpixel((x, y), tones[sum(value >= limit for limit in limits)] + (255,))
    return images


def model(name):
    """The block with number 0, whose far faces are cut where the next blocks begin."""
    def tile(number_, flip_s=False, flip_t=False):
        u, v, size = number_ % ROW * 16 / ROW, number_ // ROW * 16 / ROW, 16 / ROW
        return [u + size if flip_s else u, v + size if flip_t else v, u if flip_s else u + size, v if flip_t else v + size]

    faces = {"down": ("y", tile(0, flip_t=True)), "up": ("y", tile(number(0, 1, 0))), "north": ("z", tile(0, flip_s=True)),
             "south": ("z", tile(number(0, 0, 1))), "west": ("x", tile(0)), "east": ("x", tile(number(1, 0, 0), flip_s=True))}
    return {"parent": "minecraft:block/block", "textures": {"particle": f"japanese_hot_springs:block/{name.replace('_block', '_crust')}",
                                                            **{axis: f"japanese_hot_springs:block/{name}_{axis}" for axis in "xyz"}},
            "elements": [{"from": [0, 0, 0], "to": [16, 16, 16],
                          "faces": {side: {"uv": uv, "texture": "#" + axis, "cullface": side} for side, (axis, uv) in faces.items()}}]}
