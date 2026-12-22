"""Build the separate buildings, gardens and street furniture the hot spring towns are laid out from.

Run from the repository root: python3 tools/generate_town.py
Every template faces north: its entrance side is z = 0 and the street lies beyond it. Layer 0 is below the ground, layer 1 is the ground
itself, so a template is placed one block below the surface of its plot. Where a town stands, which way each building faces and how the
hot water reaches it is worked out in the game by TownPlanner; TownBuilding lists the sizes, doors and water inlets used here.
"""
import json
import math
import random
import struct
from pathlib import Path

from make_ponder_structures import TAG_COMPOUND, Structure
from make_test_structure import TAG_INT, TAG_LIST, TAG_STRING, compound, int_list, named, string

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/data/create_hot_springs/structure/town"
TAG_BYTE, TAG_LONG = 1, 4
MOD = "create_hot_springs:"
AIR = "minecraft:air"
SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
OPPOSITE = {"north": "south", "south": "north", "west": "east", "east": "west"}
RIGHT = {"north": "east", "east": "south", "south": "west", "west": "north"}

POST = "minecraft:stripped_dark_oak_log"
BEAM = "minecraft:dark_oak_planks"
FLOOR = MOD + "hinoki_planks"
STONE = MOD + "polished_mikage_stone"
BASE = MOD + "mikage_stone"
SHIKKUI = MOD + "shikkui"
NAMAKO = MOD + "namako_wall"
YAKISUGI = MOD + "yakisugi"


def tiled(glaze):
    """A tiled roof: full block, stairs, slab, demon tile for the ridge ends and ridge tile."""
    return tuple(MOD + glaze + part for part in ("roof_tiles", "roof_tile_stairs", "roof_tile_slab", "onigawara", "ridge_tile"))


KAWARA, GREEN, RED = tiled(""), tiled("green_"), tiled("red_")
# Cypress bark, for the shrine and the humbler roofs: full block, stairs, slab, wall for the ridge ends.
BARK = ("minecraft:mud_bricks", "minecraft:mud_brick_stairs", "minecraft:mud_brick_slab", "minecraft:deepslate_tile_wall")
CUSHIONS = ("crimson", "indigo", "mustard", "moss")

PLACED = {}
WALL_TAG = json.loads((ROOT / "src/main/resources/data/create_hot_springs/tags/block/bath_walls.json").read_text())["values"]


def holds_water(name):
    """Whether a block counts as the wall or floor of a bath in the game."""
    return name in WALL_TAG or name == MOD + "vibra" or name.endswith(("_planks", "_log", "terracotta"))


def full(name):
    return name if ":" in name else "minecraft:" + name


def text_tag(text, color="black", glowing=False):
    """A sign's writing: one character on each line, centred on the four lines."""
    lines = ([""] if len(text) < 4 else []) + list(text)
    lines = (lines + [""] * 4)[:4]
    messages = bytes([TAG_STRING]) + struct.pack(">i", 4) + b"".join(string('"' + line + '"') for line in lines)
    face = compound([named(TAG_LIST, "messages", messages), named(TAG_STRING, "color", string(color)),
                     named(TAG_BYTE, "has_glowing_text", bytes([int(glowing)]))])
    return compound([named(TAG_COMPOUND, "front_text", face), named(TAG_COMPOUND, "back_text", face), named(TAG_BYTE, "is_waxed", b"\1")])


def villager(x, y, z, job):
    data = compound([named(TAG_STRING, "type", string("minecraft:plains")), named(TAG_STRING, "profession", string(full(job))),
                     named(TAG_INT, "level", struct.pack(">i", 1))])
    nbt = compound([named(TAG_STRING, "id", string("minecraft:villager")), named(TAG_COMPOUND, "VillagerData", data)])
    return compound([named(TAG_LIST, "pos", bytes([6]) + struct.pack(">iddd", 3, x + 0.5, y, z + 0.5)),
                     named(TAG_LIST, "blockPos", int_list([x, y, z])), named(TAG_COMPOUND, "nbt", nbt)])


class Build:
    """One template under construction."""

    def __init__(self, name, w, h, d, seed=1):
        self.name, self.w, self.h, self.d = name, w, h, d
        self.cells, self.tags, self.people = {}, {}, []
        self.pools, self.targets = [], []
        self.door, self.ports = None, []
        self.rng = random.Random(seed)
        self.paper = None

    def put(self, x, y, z, block, **state):
        assert 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d, (self.name, x, y, z, block)
        self.cells[x, y, z] = (full(block), {k: str(v).lower() for k, v in state.items()})

    def soft(self, x, y, z, block, **state):
        """Put a block only inside the template and only where nothing stands."""
        if 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d and (x, y, z) not in self.cells:
            self.put(x, y, z, block, **state)

    def box(self, x0, y0, z0, x1, y1, z1, block, **state):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.put(x, y, z, block, **state)

    def mix(self, x0, y0, z0, x1, y1, z1, blocks):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.put(x, y, z, self.rng.choice(blocks))

    def clear(self, x, y, z):
        self.cells.pop((x, y, z), None)

    def clear_box(self, x0, y0, z0, x1, y1, z1):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.clear(x, y, z)

    def name_at(self, x, y, z):
        return self.cells.get((x, y, z), (AIR, {}))[0]

    # --- fittings -------------------------------------------------------------------------------------------------------------------

    def lamp(self, x, y, z, paper=None):
        """A light hung from the block above: a lantern, or a paper one in red or white."""
        paper = paper or self.paper
        if paper:
            self.put(x, y, z, MOD + paper + "_chochin", mount="ceiling", facing="north")
        else:
            self.put(x, y, z, "lantern", hanging=True)

    def leaf(self, x, y, z, facing, hinge, kind="shoji_door", open=False):
        """A sliding door on floor layer y - 1. It slides to its hinge side as seen by somebody looking the way it faces. Leaves side by side
        take turns in the two grooves, as SlidingDoorBlock sets them."""
        rear = ((x + z) % 2 == 1) != (facing in ("south", "west"))
        for part, h in (("lower", y), ("upper", y + 1)):
            self.put(x, h, z, MOD + kind, half=part, facing=facing, hinge=hinge, open=open, powered=False, rear=rear)

    def tatami(self, x0, y0, z0, x1, y1, z1, borderless=False):
        """Mats of one block by two over a floor, laid so that four corners seldom meet; a cell left over gets a half mat."""
        free = {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                if borderless:
                    self.put(x, y0, z, MOD + "ryukyu_tatami", crosswise=(x + z) % 2 == 1)
                    continue
                if (x, z) not in free:
                    continue
                free.discard((x, z))
                ways = [("west", "east", (x + 1, z)), ("north", "south", (x, z + 1))]
                if (x - x0 + (z - z0) // 2 * 2) % 4 >= 2:
                    ways.reverse()
                facing = "north"
                for near, far, other in ways:
                    if other in free:
                        free.discard(other)
                        self.put(other[0], y0, other[1], MOD + "tatami", facing=far)
                        facing = near
                        break
                self.put(x, y0, z, MOD + "tatami", facing=facing)

    def cushion(self, x, y, z, facing, color):
        self.put(x, y, z, MOD + CUSHIONS[color % 4] + "_zabuton", facing=facing)

    def table(self, x, y, z, color=0, sides=("west", "east")):
        """A low table with a cushion on each given side."""
        self.put(x, y, z, MOD + "chabudai", facing="north")
        for i, s in enumerate(sides):
            self.cushion(x + SIDES[s][0], y, z + SIDES[s][1], OPPOSITE[s], color + i)

    def locker(self, x, y, z, facing, kind="clothes_locker"):
        self.put(x, y, z, MOD + kind, facing=facing, open=False)

    def mark(self, x, y, z, facing, large=False):
        """The hot spring mark on a lit board against the wall behind it."""
        self.put(x, y, z, MOD + ("large_onsen_sign" if large else "onsen_sign"), facing=facing, lit=True, powered=False)

    def sign(self, x, y, z, facing, text, wood="dark_oak", wall=False):
        """A hanging board on a bracket beside a post, or a flat one on the wall behind it."""
        self.put(x, y, z, wood + ("_wall_sign" if wall else "_wall_hanging_sign"), facing=facing)
        self.tags[x, y, z] = text_tag(text)

    def person(self, x, y, z, job):
        self.people.append((x, y, z, job))

    def flume(self, x, y, z, facing, falls=0, slope=False):
        """One piece of trough. falls has the sides opened by hand, as with the paddle, that water drops from: 1 front, 2 left, 4 right."""
        if slope:
            self.put(x, y, z, MOD + "sloped_flume", facing=facing, open_front=True, open_back=True)
            entries = [named(TAG_BYTE, "Covered", b"\0")]
        else:
            self.put(x, y, z, MOD + "flume", facing=facing, branch=1, open_front=True, open_back=True)
            entries = [named(TAG_INT, "ManualPorts", struct.pack(">i", falls))]
        self.tags[x, y, z] = compound(entries)

    def water(self, paths, ends, lowest=None, posts=True, spring=0):
        """Lay the troughs from the inlet to every bath. Each path is a list of corner points; paths may share their beginning, and
        the branches then divide the water. ends gives the height of each last trough, which pours into its bath. Heights are worked out
        upstream from there: a slope or a short fall before more than eight level troughs, as the water needs. lowest maps cells to the least
        height that leaves room to pass beneath. The first cell becomes an inlet for the given spring of the town."""
        lowest = lowest or {}
        children, parent, last, lengths = {}, {}, {}, []
        for path, end in zip(paths, ends):
            cells = [path[0]]
            for a, b in zip(path, path[1:]):
                dx, dz = (b[0] > a[0]) - (b[0] < a[0]), (b[1] > a[1]) - (b[1] < a[1])
                while cells[-1] != b:
                    cells.append((cells[-1][0] + dx, cells[-1][1] + dz))
            for a, b in zip(cells, cells[1:]):
                assert parent.get(b, a) == a, (self.name, "troughs meet", a, b)
                parent[b] = a
                if b not in children.setdefault(a, []):
                    children[a].append(b)
            last[cells[-1]] = end
            lengths.append(cells)

        def way(a, b):
            return next(k for k, v in SIDES.items() if v == (b[0] - a[0], b[1] - a[1]))

        def straight(c):
            return c in parent and len(children.get(c, [])) == 1 and way(parent[c], c) == way(c, children[c][0])

        level, run, slopes = {}, {}, set()

        def settle(c):
            if c in last:
                level[c], run[c] = last[c], 1
                return
            for child in children[c]:
                settle(child)
            y = max(level[child] + (run[child] >= 8 or run[child] >= 7 and straight(child)) for child in children[c])
            y = max(y, lowest.get(c, 0))
            level[c] = y
            run[c] = 1 + max([run[child] for child in children[c] if level[child] == y], default=0)
            for child in children[c]:
                if y == level[child] + 1 and straight(child):
                    slopes.add(child)

        root = paths[0][0]
        settle(root)
        order, queue = [], [root]
        while queue:
            c = queue.pop()
            order.append(c)
            queue += children.get(c, [])
        for c in order:
            below = children.get(c, [])
            if len(below) == 1:
                facing = way(c, below[0])
            else:
                facing = way(parent[c], c)
            falls = 0
            for child in below:
                if level[child] < level[c] and child not in slopes:
                    out = way(c, child)
                    falls |= 1 if out == facing else 4 if out == RIGHT[facing] else 2
            if c in last:
                falls = 1
            self.flume(c[0], level[c], c[1], facing, falls, c in slopes)
        if posts:
            for i, c in enumerate(order):
                if i % 5 == 2 or len(children.get(c, [])) > 1:
                    x, z = c
                    column = range(2, level[c])
                    if column and all((x, y, z) not in self.cells for y in column):
                        flow = way(c, children[c][0]) if c in children else way(parent[c], c)
                        self.put(x, 1, z, STONE)
                        for y in column:
                            part = "single" if len(column) == 1 else "base" if y == 2 else "top" if y == level[c] - 1 else "middle"
                            self.put(x, y, z, MOD + "flume_support", part=part, axis="z" if SIDES[flow][1] else "x")
        x, z = root
        out = "north" if z == 0 else "south" if z == self.d - 1 else "west" if x == 0 else "east"
        assert z in (0, self.d - 1) or x in (0, self.w - 1), (self.name, "an inlet lies on the edge", root)
        self.ports.append((x, level[root], z, out, run[root], spring, max(len(set(path_cells)) for path_cells in lengths)))
        return level

    def pool(self, x0, z0, x1, z1, y, spout, material=STONE, floor=None, feet=False, vibra=False, herbs=False, spring=0):
        """A one-deep bath whose water lies in layer y: walls round x0..x1, z0..z1 and a spout in the wall that heats what the flume brings."""
        self.box(x0, y - 1, z0, x1, y - 1, z1, floor or material)
        self.box(x0, y, z0, x1, y, z1, material)
        self.box(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, AIR)
        x, z = spout
        facing = "south" if z == z0 else "north" if z == z1 else "east" if x == x0 else "west"
        self.put(x, y, z, MOD + "bath_spout", facing=facing)
        self.tags[x, y, z] = compound([named(TAG_BYTE, "town_flume", b"\1"), named(TAG_BYTE, "foot_bath", bytes([int(feet)])),
                                       named(TAG_INT, "town_spring", struct.pack(">i", spring))])
        # The heat exchanger under the spout; TownPiece chooses copper or magma for the water that reaches it.
        self.put(x, y - 1, z, "copper_block")
        self.tags[x, y - 1, z] = compound([named(TAG_BYTE, "town_heat", b"\1"), named(TAG_INT, "town_spring", struct.pack(">i", spring))])
        dx, dz = SIDES[facing]
        self.pools.append(((x + dx, y, z + dz), (x1 - x0 - 1) * (z1 - z0 - 1)))
        if vibra:
            # The whole tub bubbles: a unit reaches two and a half blocks.
            for pz in range(z0 + 2, z1 - 1, 2):
                self.put((x0 + x1) // 2, y - 1, pz, MOD + "vibra", enabled=True)
        if herbs:
            self.put(x1 - 1 if x < (x0 + x1) / 2 else x0 + 1, y, z0 + 1 if z == z1 else z1 - 1, MOD + "herb_bag")

    # --- walls ----------------------------------------------------------------------------------------------------------------------

    def face(self, x0, z0, x1, z1, side):
        """The cells along one side of a rectangle, from left to right as seen from outside, and the way out."""
        if side == "north":
            cells = [(x, z0) for x in range(x1, x0 - 1, -1)]
        elif side == "south":
            cells = [(x, z1) for x in range(x0, x1 + 1)]
        elif side == "west":
            cells = [(x0, z) for z in range(z0, z1 + 1)]
        else:
            cells = [(x1, z) for z in range(z1, z0 - 1, -1)]
        return cells, SIDES[side]

    def wall(self, x0, z0, x1, z1, side, y, posts, bays, plaster=SHIKKUI, panel=YAKISUGI, height=3, post=POST):
        """One storey of one side: posts at the given places, and between them the bays named in order. y is the floor layer."""
        cells, (dx, dz) = self.face(x0, z0, x1, z1, side)
        for p in posts:
            x, z = cells[p]
            self.box(x, y + 1, z, x, y + height, z, post, axis="y")
        for (a, b), kind in zip(zip(posts, posts[1:]), bays):
            for u in range(a + 1, b):
                x, z = cells[u]
                for v in range(1, height + 1):
                    self.bay(x, y + v, z, side, kind, v, height, u - a, b - a, plaster, panel)
        for x, z in cells:
            axis = "x" if dz else "z"
            self.put(x, y + height + 1, z, "stripped_dark_oak_log", axis=axis)

    def bay(self, x, y, z, side, kind, v, height, u, width, plaster, panel):
        if kind == "open":
            self.clear(x, y, z)
        elif kind == "plaster":
            self.put(x, y, z, panel if v == 1 else plaster)
        elif kind == "wood":
            self.put(x, y, z, YAKISUGI if panel == NAMAKO else panel)
        elif kind == "shoji":
            if v == height and height > 3:
                self.put(x, y, z, plaster)
            else:
                self.shoji(x, y, z, side, v, height, u, width)
        elif kind == "window":
            if v == 1:
                self.put(x, y, z, panel)
            elif v == height and height > 3:
                self.put(x, y, z, plaster)
            else:
                self.put(x, y, z, MOD + "shoji_window", facing=side)
        elif kind == "koshi":
            self.put(x, y, z, *([panel] if v == 1 else [MOD + "lattice_window"]), **({} if v == 1 else {"facing": side}))
        elif kind == "glass":
            self.put(x, y, z, panel if v == 1 else "glass_pane")
        elif kind == "high":
            self.put(x, y, z, "white_stained_glass_pane" if v == height else panel if v == 1 else plaster)
        elif kind == "noren":
            if v == height:
                self.put(x, y, z, MOD + "noren", facing=side)
            else:
                self.clear(x, y, z)
        else:
            raise ValueError(kind)

    def shoji(self, x, y, z, side, v, height, u, width):
        """Paper screens: doors that slide to the posts under a paper transom, or only windows in a low storey."""
        if height < 3 or v > 2:
            self.put(x, y, z, MOD + "shoji_window", facing=side)
        elif v == 1:
            # The cells run from left to right as seen from outside; the doors face out, so that their left is the other way.
            self.leaf(x, y, z, side, "right" if 2 * u <= width - 1 else "left")

    def storey(self, x0, z0, x1, z1, y, fronts, height=3, **looks):
        """Four sides of a storey. fronts maps a side to (posts, bays); a side left out gets posts every four cells and plaster."""
        for side in ("south", "west", "east", "north"):
            length = (x1 - x0 if side in ("north", "south") else z1 - z0)
            posts, bays = fronts.get(side) or (None, None)
            if posts is None:
                count = max(1, round(length / 4))
                posts = [round(i * length / count) for i in range(count + 1)]
                bays = [("window" if i % 2 else "plaster") for i in range(count)]
            self.wall(x0, z0, x1, z1, side, y, posts, bays, height=height, **looks)

    def skirt(self, x0, z0, x1, z1, y, tile, sides=("north",), depth=2):
        """A pent roof leaning on the storey above, two cells deep: the lower half slab outside, the upper one against the wall."""
        for side in sides:
            dx, dz = SIDES[side]
            cells, _ = self.face(x0, z0, x1, z1, side)
            for out in range(1, depth + 1):
                extra = out
                lo, hi = -extra, len(cells) - 1 + extra
                for u in range(lo, hi + 1):
                    cx, cz = cells[min(max(u, 0), len(cells) - 1)]
                    over = u - min(max(u, 0), len(cells) - 1)
                    # Left of the face, seen from outside.
                    rx, rz = SIDES[RIGHT[OPPOSITE[side]]]
                    x, z = cx + dx * out + rx * over, cz + dz * out + rz * over
                    if out == 1:
                        self.soft(x, y, z, tile[2], type="top")
                    else:
                        self.soft(x, y, z, tile[2], type="bottom")

    def railing(self, x0, z0, x1, z1, y, side, depth=1, fence="dark_oak_fence", deck=BEAM):
        """A gallery along one side: a deck at layer y and a railing on its outer edge."""
        dx, dz = SIDES[side]
        cells, _ = self.face(x0, z0, x1, z1, side)
        for i, (x, z) in enumerate(cells):
            for out in range(1, depth + 1):
                self.put(x + dx * out, y, z + dz * out, deck)
            self.put(x + dx * depth, y + 1, z + dz * depth, fence)
        for x, z in (cells[0], cells[-1]):
            for out in range(1, depth + 1):
                self.put(x + dx * out, y + 1, z + dz * out, fence)

    # --- roofs ----------------------------------------------------------------------------------------------------------------------

    @staticmethod
    def rise(d, gentle):
        """Layer and shape of the roof d cells in from the eaves: gentle half steps first, then full steps, for the concave Japanese line."""
        if d < gentle:
            return d // 2, "bottom" if d % 2 == 0 else "top"
        return (gentle + 1) // 2 + d - gentle, "stairs"

    def roof(self, x0, z0, x1, z1, y, tile, ridge="x", hip=3, gentle=4, plaster=SHIKKUI, crest=True):
        """A hip-and-gable roof (irimoya) over the eaves rectangle, its lowest layer at y. hip = 0 makes a plain gable, a large hip a full hip roof.
        Returns the layer of the ridge."""
        along = ridge == "x"
        span = (z1 - z0) if along else (x1 - x0)
        assert span % 2 == 0, (self.name, "a roof needs an odd span")
        # Half steps come in pairs, or the first full step would hang half a block above them.
        gentle += gentle % 2
        middle = span // 2
        top = y
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                across = min(z - z0, z1 - z) if along else min(x - x0, x1 - x)
                end = min(x - x0, x1 - x) if along else min(z - z0, z1 - z)
                hipped = end < hip and end < across
                d = end if hipped else across
                level, shape = self.rise(d, gentle)
                corner = hip and end + across <= (2 if span > 14 else 0)
                if hipped:
                    facing = ("east" if x - x0 < x1 - x else "west") if along else ("south" if z - z0 < z1 - z else "north")
                else:
                    facing = ("south" if z - z0 < z1 - z else "north") if along else ("east" if x - x0 < x1 - x else "west")
                if corner:
                    # Upturned corners: half a step up, and a full step at the very tip of a wide roof.
                    if end + across == 0 and span > 14:
                        self.put(x, y + 1, z, tile[2], type="bottom")
                    self.put(x, y, z, tile[2], type="top")
                elif d == middle and not hipped:
                    # The ridge: a full course under a capping slab, with a taller tile at each end.
                    height, _ = self.rise(d, gentle)
                    self.put(x, y + height, z, tile[0])
                    if crest:
                        at_end = end == (hip if hip else 0)
                        if at_end and len(tile) > 4:
                            out = ("west" if x - x0 < x1 - x else "east") if along else ("north" if z - z0 < z1 - z else "south")
                            self.put(x, y + height + 1, z, tile[3], facing=out)
                        elif at_end:
                            self.put(x, y + height + 1, z, tile[3])
                        elif len(tile) > 4:
                            self.put(x, y + height + 1, z, tile[4], axis="x" if along else "z")
                        else:
                            self.put(x, y + height + 1, z, tile[2], type="bottom")
                    top = y + height + 1
                elif shape == "stairs":
                    self.put(x, y + level, z, tile[1], facing=facing, half="bottom")
                else:
                    self.put(x, y + level, z, tile[2], type=shape)
        # A frieze above the wall plate, so that no daylight shows between the wall and the roof.
        if span >= 6:
            for x in range(x0 + 2, x1 - 1):
                for z in range(z0 + 2, z1 - 1):
                    if min(x - x0, x1 - x, z - z0, z1 - z) == 2:
                        for h in range(y, y + self.rise(2, gentle)[0]):
                            self.soft(x, h, z, BEAM)
        # The upright gables: set one cell back under the verge, plastered between dark timbers.
        if hip < middle:
            for end_cell in ((hip + 1), (x1 - x0 if along else z1 - z0) - hip - 1):
                for a in range(0, span + 1):
                    d = min(a, span - a)
                    x, z = (x0 + end_cell, z0 + a) if along else (x0 + a, z0 + end_cell)
                    upper = y + self.rise(d, gentle)[0]
                    lower = y + (self.rise(hip, gentle)[0] if hip else 0)
                    for h in range(lower, upper):
                        if d == middle or h == lower:
                            self.soft(x, h, z, "stripped_dark_oak_log", axis="y" if d == middle and h != lower else ("z" if along else "x"))
                        else:
                            self.soft(x, h, z, plaster)
        return top

    def ceiling(self, x0, z0, x1, z1, y, block=BEAM):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                self.soft(x, y, z, block)

    def rafters(self, x0, z0, x1, z1, y, side, every=2):
        """Bracket ends under the eaves."""
        cells, (dx, dz) = self.face(x0, z0, x1, z1, side)
        for u in range(0, len(cells), every):
            x, z = cells[u]
            self.soft(x + dx, y, z + dz, "dark_oak_stairs", facing=OPPOSITE[side], half="top")

    # --- rooms ----------------------------------------------------------------------------------------------------------------------

    def stairs_up(self, x, y, z, facing="east", rise=4, width=1, block="spruce_stairs"):
        """A flight from floor layer y to floor layer y + rise, cutting the floor above. Its first step stands at x, z."""
        dx, dz = SIDES[facing]
        sx, sz = SIDES[RIGHT[facing]]
        for w in range(width):
            for i in range(rise):
                px, pz = x + dx * i + sx * w, z + dz * i + sz * w
                self.put(px, y + 1 + i, pz, block, facing=facing, half="bottom")
                if i < rise - 1:
                    self.put(px, y + rise, pz, AIR)

    def garden(self, x0, z0, x1, z1, density=0.3):
        """Moss and raked gravel with clipped azaleas and stones."""
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if (x, 1, z) in self.cells or (x, 2, z) in self.cells:
                    continue
                wave = math.sin(x * 0.9 + z * 0.5) + math.cos(z * 0.8 - x * 0.3)
                self.put(x, 1, z, "moss_block" if wave > -0.1 else "gravel")
                roll = self.rng.random()
                if wave > 0.2 and roll < density * 0.5:
                    self.put(x, 2, z, self.rng.choice(["azalea_leaves", "flowering_azalea_leaves", "azalea_leaves"]), persistent=True)
                elif wave > -0.1 and roll < density:
                    self.put(x, 2, z, self.rng.choice(["fern", "short_grass", "moss_carpet", "azalea"]))
                elif wave < -1.1 and roll < 0.2:
                    self.put(x, 2, z, self.rng.choice(["mossy_cobblestone", "tuff", "mossy_cobblestone_slab"]))

    # --- checks and output ------------------------------------------------------------------------------------------------------------

    def verify(self):
        for start, capacity in self.pools:
            seen, queue = {start}, [start]
            while queue:
                x, y, z = queue.pop()
                floor = self.name_at(x, y - 1, z)
                assert holds_water(floor), (self.name, "bath floor", (x, y, z), floor)
                assert (x, y, z) in self.cells, (self.name, "bath water must be dug out", x, y, z)
                for dx, dz in SIDES.values():
                    p = (x + dx, y, z + dz)
                    if p in seen:
                        continue
                    if self.name_at(*p) in (AIR, MOD + "herb_bag"):
                        seen.add(p)
                        queue.append(p)
                        assert len(seen) <= capacity, (self.name, "bath leaks", start, p)
                    else:
                        kind = self.name_at(*p).split(":")[1]
                        assert kind == "bath_spout" or kind == "spring_vent" or kind == "sluice_gate" or holds_water(self.name_at(*p)), \
                            (self.name, "bath wall", p, kind)
            assert len(seen) == capacity, (self.name, start, len(seen), capacity)
        if self.door and self.targets:
            reached = self.walk((self.door, 2, 0))
            for target in self.targets + [p[:3] for p in self.people]:
                assert target in reached, (self.name, "cannot walk to", target)
        for x, y, z, *_ in self.ports:
            assert self.name_at(x, y, z).endswith("flume"), (self.name, "inlet", x, y)
            for above in range(y + 1, self.h):
                assert self.name_at(x, above, z) == AIR, (self.name, "the fall into the inlet is blocked", (x, above, z))
        self.audit()

    def body(self, x, y, z):
        """The upright extent of a block in sixteenths of a layer, for judging what touches what."""
        name, state = self.cells[x, y, z]
        kind = state.get("type")
        if name.endswith("_slab") and kind in ("top", "bottom"):
            return (y * 16 + 8, y * 16 + 16) if kind == "top" else (y * 16, y * 16 + 8)
        return y * 16, y * 16 + 16

    def audit(self):
        """Nothing may hang in the air: every block has to be joined, face or edge, to something that stands on the ground, and lamps, signs and
        table things need what holds them in the game."""
        solid = {c for c, (name, _) in self.cells.items() if name != AIR and not name.endswith(("water", "carpet"))}
        # Where the template leaves layer 1 alone, the ground of the plot is there.
        seen = {c for c in solid if c[1] <= 1 or c[1] == 2 and (c[0], 1, c[2]) not in self.cells}
        queue = list(seen)
        while queue:
            x, y, z = queue.pop()
            low, high = self.body(x, y, z)
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    for dz in (-1, 0, 1):
                        p = (x + dx, y + dy, z + dz)
                        if p in seen or p not in solid:
                            continue
                        a, b = self.body(*p)
                        across = abs(dx) + abs(dz)
                        overlap = min(high, b) - max(low, a)
                        # Side by side they need a shared stretch of height or a shared rim, corner to corner a shared upright edge.
                        if across == 2 and overlap <= 0 or overlap < 0:
                            continue
                        seen.add(p)
                        queue.append(p)
        loose = sorted(solid - seen)
        assert not loose, (self.name, "floating blocks", len(loose), [(c, self.cells[c][0].split(":")[1]) for c in loose[:6]])
        for (x, y, z), (name, state) in self.cells.items():
            kind = name.split(":")[1]
            if kind.endswith("lantern") and state.get("hanging") == "true":
                above, held = self.cells.get((x, y + 1, z), (AIR, {}))
                assert above != AIR and not (above.endswith("_slab") and held.get("type") == "top") and not above.endswith(("trapdoor", "stairs")), \
                    (self.name, "a lamp hangs from nothing", (x, y, z), above)
            if kind.endswith("chochin") and state["mount"] == "ceiling":
                above, held = self.cells.get((x, y + 1, z), (AIR, {}))
                assert above != AIR and not (above.endswith("_slab") and held.get("type") == "top") and not above.endswith(("window", "stairs")), \
                    (self.name, "a paper lantern hangs from nothing", (x, y, z), above)
            if kind in ("wash_mirror", "wash_faucet", "onsen_sign", "large_onsen_sign"):
                dx, dz = SIDES[OPPOSITE[state["facing"]]]
                assert self.name_at(x + dx, y, z + dz) not in (AIR, MOD + "tatami"), (self.name, "nothing behind", (x, y, z), kind)
            below, under = self.cells.get((x, y - 1, z), ("minecraft:dirt" if y == 2 else AIR, {}))
            if kind.startswith("potted_") or kind in ("flower_pot", "cake", "candle", "dressing_basket", "herb_bag", "bath_counter", "bath_stool",
                                                      "wooden_tub", "stone_lantern", "rest_chair", "futon", "andon", "chabudai", "red_wagasa",
                                                      "indigo_wagasa", "shoe_locker") or kind.endswith(("carpet", "zabuton", "_door", "fusuma")) and state.get("half") != "upper":
                assert below != AIR and not (below.endswith("_slab") and under.get("type") == "bottom"), (self.name, "nothing below", (x, y, z), kind)
            if kind.endswith("_wall_sign"):
                dx, dz = SIDES[OPPOSITE[state["facing"]]]
                assert self.name_at(x + dx, y, z + dz) != AIR, (self.name, "a sign without a wall", (x, y, z))
            if kind.endswith("wall_hanging_sign"):
                side = SIDES[RIGHT[state["facing"]]]
                assert any(self.name_at(x + k * side[0], y, z + k * side[1]) != AIR for k in (-1, 1)), (self.name, "a sign without a bracket", (x, y, z))

    def walk(self, start):
        open_to = ("air", "noren", "men_noren", "women_noren", "carpet", "duckboard", "short_grass", "fern", "_door", "_sign", "fusuma", "zabuton")

        def clear(x, y, z):
            return self.name_at(x, y, z).split(":")[1].endswith(open_to)

        seen, queue = {start}, [start]
        while queue:
            x, y, z = queue.pop()
            for dx, dz in SIDES.values():
                X, Z = x + dx, z + dz
                if not (0 <= X < self.w and 0 <= Z < self.d):
                    continue
                for Y in (y + 1, y, y - 1):
                    p = (X, Y, Z)
                    # Layer 1 is the ground even where the template leaves it to the terrain.
                    support = Y - 1 == 1 and (X, 1, Z) not in self.cells or not clear(X, Y - 1, Z)
                    if p in seen or Y < 2 or not clear(X, Y, Z) or not clear(X, Y + 1, Z) or not support:
                        continue
                    if self.name_at(X, Y - 1, Z).split(":")[1].endswith(("fence", "_wall", "pane")):
                        continue
                    if Y > y and not clear(x, y + 2, z):
                        continue
                    if Y < y and not clear(X, Y + 2, Z):
                        continue
                    seen.add(p)
                    queue.append(p)
        return seen

    def save(self):
        self.verify()
        out = Structure(self.w, self.h, self.d)
        for (x, y, z), (name, state) in sorted(self.cells.items(), key=lambda c: (c[0][1], c[0][0], c[0][2])):
            out.block(x, y, z, name, **state)
        people = [villager(*p) for p in self.people]
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / (self.name + ".nbt")).write_bytes(out.encode(people, self.tags))
        PLACED[self.name] = self
        print(f"{self.name:18} {self.w:3} x {self.h:3} x {self.d:3}  door {self.door}  inlets {self.ports}  baths {[c for _, c in self.pools]}")


# --- inns ---------------------------------------------------------------------------------------------------------------------------------

def bedroom(b, x0, z0, x1, z1, y, corridor="south", door="east", seed=0):
    """A guest room: tatami, two futons side by side with their heads to the corridor, a low table with cushions, a paper lamp on the floor and
    a chest with a plant. The cells on the door's side stay free from the corridor to the window."""
    b.tatami(x0, y, z0, x1, y, z1, borderless=seed % 3 == 2)
    w = x1 - x0 + 1

    def at(u, v):
        """Cells counted from the wall across from the door, and from the corridor."""
        return (x0 + u - 1 if door == "east" else x1 - u + 1), (z1 - v + 1 if corridor == "south" else z0 + v - 1)

    for u in (1, 2):
        for v, part in ((1, "head"), (2, "foot")):
            x, z = at(u, v)
            b.put(x, y + 1, z, MOD + "futon", part=part, facing=corridor, occupied=False)
    x, z = at(3, 1)
    b.put(x, y + 1, z, "barrel", facing="up")
    b.put(x, y + 2, z, ("potted_bamboo", "potted_azalea_bush", "potted_cherry_sapling")[seed % 3])
    x, z = at(w - 2, 4)
    b.table(x, y + 1, z, seed)
    x, z = at(1, 5)
    b.put(x, y + 1, z, MOD + "andon")


def guest_floor(b, x0, z0, slots, y, plaster, front, back, seed):
    """One floor of an inn: rooms on both sides of a corridor. front and back name what each six-block slot holds, from the west:
    room, stairs, hall (no wall to the corridor) or none (left to the caller)."""
    x1, z1 = x0 + 6 * slots, z0 + 15
    for row, kinds, wall, near, far in ((0, front, z0 + 6, z0 + 1, z0 + 5), (1, back, z0 + 9, z0 + 10, z0 + 14)):
        for i, kind in enumerate(kinds):
            a = x0 + 6 * i
            if i and not (kind == kinds[i - 1] == "hall") and "none" not in (kind, kinds[i - 1]):
                b.box(a, y + 1, near, a, y + 3, far, plaster)
                b.box(a, y + 1, wall, a, y + 3, wall, POST, axis="y")
            if kind == "room":
                b.box(a + 1, y + 1, wall, a + 5, y + 3, wall, plaster)
                # A pair of painted doors under a latticed transom, sliding apart.
                facing = "north" if row else "south"
                for x, hinge in ((a + 4, "west"), (a + 5, "east")):
                    b.leaf(x, y + 1, wall, facing, "left" if (hinge == "west") == (facing == "north") else "right", "pine_fusuma" if (seed + i) % 3 == 0 else "fusuma")
                    b.put(x, y + 3, wall, MOD + "lattice_window", facing=facing)
                bedroom(b, a + 1, near, a + 5, far, y, "north" if row else "south", "east", seed + i + 3 * row)
                b.targets.append((a + 4, y + 1, near + 2))
            elif kind == "stairs":
                b.lamp(a + 5, y + 3, near + 1)
    for x in range(x0 + 3, x1, 6):
        b.lamp(x, y + 3, z0 + 7)


def inn_front(b, x0, z0, slots, y, plaster, height=4):
    """An upper front: sliding screens behind a railed gallery whose posts carry the next floor."""
    x1 = x0 + 6 * slots
    b.railing(x0, z0, x1, z0, y, "north", 1)
    for x in range(x0, x1 + 1, 6):
        b.box(x, y + 1, z0 - 1, x, y + 3, z0 - 1, POST, axis="y")
    b.box(x0, y + 4, z0 - 1, x1, y + 4, z0 - 1, "stripped_dark_oak_log", axis="x")
    for x in range(x0 + 3, x1, 6):
        b.lamp(x, y + 3, z0 - 1)


def crossing_roof(b, *args, keep=lambda x, z: True, **looks):
    """Add a roof that runs into the roofs already there: in every column the higher one stays."""
    y = args[4]
    before = dict(b.cells)
    b.roof(*args, **looks)

    def top(cells, x, z):
        return max((h for h in range(y, b.h) if cells.get((x, h, z), (AIR,))[0] != AIR), default=-1)

    for x in range(b.w):
        for z in range(b.d):
            old, new = top(before, x, z), top(b.cells, x, z)
            if not keep(x, z) or old > -1 and old >= new:
                for h in range(y, b.h):
                    if (x, h, z) in before:
                        b.cells[x, h, z] = before[x, h, z]
                    else:
                        b.clear(x, h, z)


def dormer(b, cx, z0, z1, y, half, tile, plaster):
    """A gable standing in the front slope of a roof (chidori-hafu)."""
    crossing_roof(b, cx - half, z0, cx + half, z1, y, tile, "z", hip=0, gentle=2, plaster=plaster)


def lookout_room(b, cx, cz, ridge, tile, plaster):
    """A lantern room on the ridge, glazed on all sides, under its own little roof."""
    base = ridge - 2
    b.box(cx - 2, base - 3, cz - 2, cx + 2, base, cz + 2, BEAM)
    b.storey(cx - 2, cz - 2, cx + 2, cz + 2, base, {s: ([0, 4], ["glass"]) for s in SIDES}, height=3, plaster=plaster)
    b.box(cx - 1, base + 4, cz - 1, cx + 1, base + 4, cz + 1, BEAM)
    b.lamp(cx, base + 3, cz)
    for s in SIDES:
        dx, dz = SIDES[s]
        for u in range(-3, 4):
            b.put(cx + dx * 3 + (u if dz else 0), base, cz + dz * 3 + (u if dx else 0), BEAM)
            b.put(cx + dx * 3 + (u if dz else 0), base + 1, cz + dz * 3 + (u if dx else 0), "dark_oak_fence")
    b.roof(cx - 4, cz - 4, cx + 4, cz + 4, base + 5, tile, "x", hip=2, gentle=3, plaster=plaster)


def big_inn(name, slots, floors, plaster, tile, lookout, seed):
    """A great timber inn: a lobby and dining hall below, and storey upon storey of rooms along a corridor, behind galleries hung with lamps."""
    x0, z0 = 3, 5
    x1, z1 = x0 + 6 * slots, z0 + 15
    cx = (x0 + x1) // 2
    b = Build(name, x1 + 4, 1 + floors * 4 + 21, z1 + 3, seed)
    b.paper = "white"
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    posts = list(range(0, 6 * slots + 1, 3))
    bays = len(posts) - 1
    # Seen from outside, the east wall runs from the back to the front and the west wall the other way.
    side = ([0, 3, 6, 9, 12, 15], ["plaster", "window", "wood", "window", "plaster"])
    back = (posts, ["window" if i % 2 else "plaster" for i in range(bays)])
    middle = {bays // 2 - 1, bays // 2} if bays % 2 == 0 else {bays // 2}
    for f in range(floors):
        y = 1 + 4 * f
        b.box(x0, y, z0, x1, y, z1, FLOOR)
        if f:
            front = (posts, ["shoji"] * bays)
        else:
            front = (posts, ["noren" if i in middle else "koshi" if i % 2 else "window" for i in range(bays)])
        b.storey(x0, z0, x1, z1, y, {"north": front, "south": back, "east": side, "west": side}, plaster=plaster)
        rear = ["room"] * (slots - 1) + ["stairs"]
        if f:
            inn_front(b, x0, z0, slots, y, plaster)
            guest_floor(b, x0, z0, slots, y, plaster, ["room"] * slots, rear, seed + f)
        else:
            guest_floor(b, x0, z0, slots, y, plaster, ["hall"] * slots, ["hall", "hall"] + rear[2:], seed)
    for f in range(floors - 1):
        b.stairs_up(x1 - 5, 1 + 4 * f, z0 + 13, "east")
    # Lobby: stone at the door, a desk opposite, tatami lounges to the sides.
    b.box(cx - 3, 1, z0, cx + 3, 1, z0 + 2, STONE)
    b.box(cx - 1, 2, z0 + 5, cx + 1, 2, z0 + 5, BEAM)
    b.put(cx, 2, z0 + 5, MOD + "bath_counter", facing="north")
    b.put(cx - 1, 3, z0 + 5, "potted_flowering_azalea_bush")
    b.person(cx, 2, z0 + 6, MOD + "banto")
    for a in (x0 + 1, x1 - 5):
        b.tatami(a, 1, z0 + 1, a + 4, 1, z0 + 5)
        for z in (z0 + 2, z0 + 4):
            b.table(a + 2, 2, z, a + z)
        b.lamp(a + 2, 4, z0 + 3)
    b.lamp(cx, 4, z0 + 3)
    # Dining hall: small tables in two rows, the cushions along the walls.
    b.tatami(x0 + 1, 1, z0 + 10, x0 + 11, 1, z0 + 14, borderless=True)
    for x in range(x0 + 2, x0 + 11, 2):
        b.table(x, 2, z0 + 11, x, ("north",))
        b.table(x, 2, z0 + 13, x + 1, ("south",))
    # Shoes stay at the door.
    for z in (z0 + 1, z0 + 2):
        b.locker(cx - 3, 2, z, "east", "shoe_locker")
        b.locker(cx + 3, 2, z, "west", "shoe_locker")
    for x in (x0 + 3, x0 + 9):
        b.lamp(x, 4, z0 + 12)
    b.targets += [(x0 + 6, 2, z0 + 12), (cx, 2, z0 + 3)]
    # Pent roof along the whole front and a gabled porch over the door.
    b.skirt(x0, z0, x1, z0, 5, tile, ("north",), 1)
    b.box(cx - 3, 1, 0, cx + 3, 1, z0 - 1, STONE)
    for x in (cx - 4, cx + 4):
        b.put(x, 1, 1, STONE)
        b.box(x, 2, 1, x, 4, 1, POST, axis="y")
        b.box(x, 5, 1, x, 5, z0 - 1, "stripped_dark_oak_log", axis="z")
    b.box(cx - 4, 5, 1, cx + 4, 5, 1, "stripped_dark_oak_log", axis="x")
    b.lamp(cx, 4, 1, "red")
    b.roof(cx - 6, 0, cx + 6, z0 - 2, 6, tile, "z", hip=0, gentle=8, plaster=plaster)
    for side_x in (-1, 1):
        b.sign(cx + side_x * 3, 4, 1, "north", "御宿")
    top = 1 + 4 * floors
    b.ceiling(x0, z0, x1, z1, top)
    b.rafters(x0, z0 - 1, x1, z1, top, "north")
    b.rafters(x0, z0, x1, z1, top, "south")
    ridge = b.roof(x0 - 2, z0 - 3, x1 + 2, z1 + 2, top + 1, tile, "x", hip=4, gentle=6, plaster=plaster)
    for x in (x0 + 6, x1 - 6) if slots > 4 else (cx,):
        dormer(b, x, z0 - 2, z0 + 7, top + 2, 4, tile, plaster)
    if lookout:
        lookout_room(b, cx, (z0 - 3 + z1 + 2) // 2, ridge, tile, plaster)
    b.garden(0, z0 - 2, cx - 6, z0 - 2, 0.9)
    b.garden(cx + 6, z0 - 2, b.w - 1, z0 - 2, 0.9)
    b.garden(0, z0 - 1, 1, z1 + 2, 0.5)
    b.garden(b.w - 2, z0 - 1, b.w - 1, z1 + 2, 0.5)
    for x in (cx - 6, cx + 6):
        b.put(x, 1, 1, STONE)
        b.put(x, 2, 1, MOD + "stone_lantern")
    b.door = cx
    b.save()


def garden_inn(name, plaster, tile, seed):
    """A two-storey inn wrapped round a garden with open-air baths: the spring among rocks, a hinoki tub of herbs and a cold basin."""
    slots = 5
    x0, z0 = 6, 17
    x1, z1 = x0 + 6 * slots, z0 + 15
    wx0, wz0 = x1 - 12, 5
    cx = wx0 + 6
    b = Build(name, x1 + 4, 26, z1 + 3, seed)
    b.paper = "white"
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(wx0 - 1, 1, wz0 - 1, x1 + 1, 1, z0, BASE)
    posts = list(range(0, 31, 3))
    side = ([0, 3, 6, 9, 12, 15], ["plaster", "window", "wood", "window", "plaster"])
    for f in (0, 1):
        y = 1 + 4 * f
        b.box(x0, y, z0, x1, y, z1, FLOOR)
        b.box(wx0, y, wz0, x1, y, z0, FLOOR)
        # The first four bays, from the east, stand behind the wing.
        b.storey(x0, z0, x1, z1, y, {"north": (posts, ["plaster", "open", "open", "plaster"] + ["shoji"] * 6), "south": (posts, ["plaster", "window"] * 5),
                                    "east": side, "west": side}, plaster=plaster)
        front = ["window", "noren", "noren", "window"] if f == 0 else ["shoji"] * 4
        b.storey(wx0, wz0, x1, z0, y, {"north": ([0, 3, 6, 9, 12], front), "east": ([0, 3, 6, 9, 12], ["plaster", "window", "window", "plaster"]),
                                      "west": ([0, 3, 6, 9, 12], ["shoji"] * 4), "south": ([0, 3, 6, 9, 12], ["plaster", "open", "open", "plaster"])}, plaster=plaster)
        if f:
            guest_floor(b, x0, z0, slots, y, plaster, ["room"] * 3 + ["none"] * 2, ["room"] * 4 + ["stairs"], seed)
            # Two suites over the lobby, on either side of a passage to the front gallery.
            for a, c, door in ((wx0 + 1, cx - 2, cx - 1), (cx + 2, x1 - 1, cx + 1)):
                b.box(door, y + 1, wz0 + 1, door, y + 3, z0 + 6, plaster)
                b.leaf(door, y + 1, wz0 + 9, "east", "left", "fusuma")
                b.box(a, y + 1, wz0 + 6, c, y + 3, wz0 + 6, plaster)
                b.box(a, y + 1, z0 + 6, c, y + 3, z0 + 6, plaster)
                bedroom(b, a, wz0 + 7, c, z0 + 5, y, "south", "east" if door > c else "west", seed + a)
                bedroom(b, a, wz0 + 1, c, wz0 + 5, y, "south", "east" if door > c else "west", seed + c)
                b.leaf(door, y + 1, wz0 + 3, "east", "left", "pine_fusuma")
                b.targets += [((a + c) // 2, y + 1, wz0 + 9), ((a + c) // 2, y + 1, wz0 + 3)]
            b.lamp(cx, y + 3, wz0 + 6)
        else:
            guest_floor(b, x0, z0, slots, y, plaster, ["hall"] * 3 + ["none"] * 2, ["room"] * 4 + ["stairs"], seed)
    b.stairs_up(x1 - 5, 1, z0 + 13, "east")
    # Galleries: along the garden, and across the street front of the wing.
    b.railing(x0, z0, wx0 - 1, z0, 5, "north", 1)
    b.railing(wx0, wz0, wx0, z0 - 2, 5, "west", 1)
    b.clear(wx0 - 1, 6, z0 - 1)
    b.railing(wx0, wz0, x1, wz0, 5, "north", 1)
    b.box(x0, 1, z0 - 1, wx0 - 1, 1, z0 - 1, FLOOR)
    for y in (1, 5):
        for x in range(x0, wx0 - 1, 6):
            b.box(x, y + 1, z0 - 1, x, y + 3, z0 - 1, POST, axis="y")
        for z in range(wz0 + 1, z0 - 1, 5):
            b.box(wx0 - 1, y + 1, z, wx0 - 1, y + 3, z, POST, axis="y")
        for x in (wx0, x1):
            b.box(x, y + 1, wz0 - 1, x, y + 3, wz0 - 1, POST, axis="y")
    b.box(x0, 5, z0 - 1, wx0 - 1, 5, z0 - 1, BEAM)
    b.box(x0, 9, z0 - 1, wx0 - 1, 9, z0 - 1, BEAM)
    b.box(wx0 - 1, 9, wz0 - 1, wx0 - 1, 9, z0 - 1, BEAM)
    b.box(wx0 - 1, 9, wz0 - 1, x1, 9, wz0 - 1, BEAM)
    for y in (4, 8):
        for x in range(x0 + 3, wx0 - 1, 6):
            b.lamp(x, y, z0 - 1)
    for x in (cx - 3, cx + 3):
        b.lamp(x, 8, wz0 - 1)
        b.lamp(x, 4, wz0 - 1)
    # Lobby in the wing, dining hall towards the garden.
    b.box(cx - 3, 1, wz0, cx + 3, 1, wz0 + 2, STONE)
    b.box(cx - 1, 2, wz0 + 8, cx + 1, 2, wz0 + 8, BEAM)
    b.put(cx, 2, wz0 + 8, MOD + "bath_counter", facing="north")
    b.put(cx + 1, 3, wz0 + 8, "potted_flowering_azalea_bush")
    b.person(cx, 2, wz0 + 9, MOD + "banto")
    b.lamp(cx, 4, wz0 + 5)
    b.lamp(cx, 4, z0 + 3)
    b.tatami(x0 + 1, 1, z0 + 1, x0 + 17, 1, z0 + 5)
    for x in range(x0 + 3, x0 + 16, 2):
        b.table(x, 2, z0 + 3, x, ("north", "south"))
    for z in (wz0 + 1, wz0 + 2):
        b.locker(cx - 3, 2, z, "east", "shoe_locker")
        b.locker(cx + 3, 2, z, "west", "shoe_locker")
    for x in range(x0 + 3, x0 + 17, 6):
        b.lamp(x, 4, z0 + 3)
    # The way out to the garden.
    b.clear_box(x0 + 10, 2, z0, x0 + 11, 3, z0)
    b.targets += [(x0 + 10, 2, z0 - 1), (cx, 2, wz0 + 4), (x0 + 5, 2, z0 + 5)]
    b.ceiling(x0, z0, x1, z1, 9)
    b.ceiling(wx0, wz0, x1, z0, 9)
    b.rafters(wx0, wz0 - 1, x1, z0, 9, "north")
    b.skirt(wx0, wz0 - 1, x1, wz0 - 1, 5, tile, ("north",), 1)
    b.roof(x0 - 2, z0 - 3, x1 + 2, z1 + 2, 10, tile, "x", hip=4, gentle=6, plaster=plaster)
    crossing_roof(b, wx0 - 2, wz0 - 3, x1 + 2, z0 + 11, 10, tile, "z", hip=3, gentle=6, plaster=plaster)
    # Open-air baths behind a bamboo screen.
    b.box(4, 1, 13, wx0 - 2, 1, 15, BASE)
    b.pool(5, 5, 13, 12, 1, (9, 5), MOD + "natural_stone_bath_rim", MOD + "river_stones")
    b.pool(15, 5, 20 - 1, 10, 1, (17, 5), MOD + "hinoki_planks", herbs=True)
    for x, z, h in ((5, 5, 2), (6, 5, 2), (5, 6, 3), (13, 5, 2), (12, 5, 2), (5, 12, 2), (5, 11, 2), (4, 12, 2), (4, 5, 2)):
        b.box(x, 1, z, x, h, z, MOD + "bath_boulder", facing=b.rng.choice(list(SIDES)))
    # Cold basin, let into the paving.
    b.box(wx0 - 3, 0, 12, wx0 - 1, 0, 15, "stone_bricks")
    b.box(19, 1, 12, 22, 1, 15, MOD + "mikage_bath_rim")
    b.box(20, 1, 13, 21, 1, 14, "water")
    b.box(20, 0, 13, 21, 0, 14, "stone_bricks")
    for x in range(3, wx0 - 1):
        b.box(x, 1, 1, x, 1, 1, "stone_bricks")
        b.box(x, 2, 1, x, 3, 1, "bamboo_block" if x % 4 == 3 else YAKISUGI, **({"axis": "y"} if x % 4 == 3 else {}))
        b.put(x, 4, 1, tile[2], type="bottom")
    b.water([[(13, 0), (13, 3), (x, 3), (x, 5)] for x in (9, 17)], [2, 2])
    b.box(cx - 3, 1, 0, cx + 3, 1, wz0 - 1, STONE)
    for x, z in ((3, 14), (14, 13), (21, 4)):
        b.box(x, 1, z, x, 1, z, STONE)
        b.put(x, 2, z, MOD + "stone_lantern")
    b.put(7, 2, 14, MOD + "rest_chair", facing="north")
    b.put(9, 2, 14, MOD + "rest_chair", facing="north")
    b.put(4, 2, 15, MOD + "dressing_basket", facing="north")
    b.garden(0, 0, wx0 - 2, z0 - 2, 0.5)
    b.garden(0, z0 - 1, 3, z1 + 2, 0.5)
    b.targets += [(12, 2, 14), (17, 2, 11)]
    b.door = cx
    b.save()


# --- public baths -----------------------------------------------------------------------------------------------------------------------

def steam_vent(b, x0, z0, x1, z1, tile, plaster):
    """A raised louvre on a bath roof that lets the steam out. It stands in the roof wherever that has its height."""
    y = min(max(h for h in range(b.h) if b.name_at(x, h, z) != AIR) for x in (x0, x1) for z in (z0, z1))
    top = max(h for h in range(b.h) for z in (z0, z1) if b.name_at((x0 + x1) // 2, h, z) != AIR)
    b.box(x0, y, z0, x1, top, z1, BEAM)
    b.box(x0, top + 1, z0, x1, top + 2, z1, "dark_oak_fence")
    for x in (x0, x1):
        for z in (z0, (z0 + z1) // 2, z1):
            b.box(x, top + 1, z, x, top + 2, z, POST, axis="y")
    b.box(x0 + 1, top + 1, z0 + 1, x1 - 1, top + 2, z1 - 1, AIR)
    b.box(x0, top + 3, z0, x1, top + 3, z1, BEAM)
    b.roof(x0 - 1, z0 - 1, x1 + 1, z1 + 1, top + 4, tile, "x" if x1 - x0 >= z1 - z0 else "z", hip=0, gentle=2, plaster=plaster)


def washing_place(b, x, z, back, inward):
    """A tap under a mirror on the wall, with a stool before it. back is the way to the wall."""
    b.put(x, 2, z, MOD + "wash_faucet", facing=inward, open=False)
    b.put(x, 3, z, MOD + "wash_mirror", facing=inward)
    dx, dz = SIDES[inward]
    b.put(x + dx, 2, z + dz, MOD + "bath_stool", facing=back)


def public_bath(name, tile, plaster, seed):
    """A neighbourhood bathhouse (sotoyu) for two springs: under one great gable, a tub for each spring, a bubbling tub, a tub of herbs and a cold
    plunge, for men on one side and women on the other."""
    half = 15
    cx = 21
    x0, x1, z0, z1 = cx - half, cx + half, 5, 26
    b = Build(name, 41, 27, 31, seed)
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(x0, 0, z0, x1, 0, z1, "stone_bricks")
    b.box(x0, 1, z0, x1, 1, z1, FLOOR)
    side = ([0, 3, 6, 9, 12, 15, 18, 21], ["high", "high", "plaster", "high", "plaster", "high", "plaster"])
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 6, 9, 13, 17, 21, 24, 27, 30], ["koshi", "plaster", "shoji", "plaster", "open", "plaster", "shoji", "plaster", "koshi"]),
                                "east": side, "west": side, "south": (list(range(0, 31, 5)), ["high"] * 6)}, height=4, plaster=plaster, panel=NAMAKO)
    for x in range(cx - 1, cx + 2):
        b.put(x, 5, z0, plaster)
        b.put(x, 4, z0, MOD + "noren", facing="north")
    # Hall with the bath tender's desk; behind it the two sides part.
    b.box(cx - 6, 1, z0, cx + 6, 1, z0 + 3, STONE)
    b.box(cx, 2, z0 + 4, cx, 5, z1 - 1, plaster)
    b.box(x0 + 1, 2, z0 + 4, x1 - 1, 5, z0 + 4, "dark_oak_planks")
    b.put(cx, 2, z0 + 2, MOD + "bath_counter", facing="north")
    b.person(cx, 2, z0 + 3, MOD + "banto")
    b.lamp(cx, 5, z0 + 1, "red")
    for x in (cx - 10, cx + 10):
        b.tatami(x - 3, 1, z0 + 1, x + 3, 1, z0 + 3)
        b.table(x, 2, z0 + 2, x)
        b.lamp(x, 5, z0 + 2)
    for x, facing in ((cx - 5, "south"), (cx - 4, "south"), (cx + 4, "south"), (cx + 5, "south")):
        b.locker(x, 2, z0 + 1, facing, "shoe_locker")
    for sgn, curtain, floor, mosaic in ((-1, "men_noren", "hexagon_tile", "mosaic_tile"), (1, "women_noren", "rose_hexagon_tile", "rose_mosaic_tile")):
        floor, mosaic = MOD + floor, MOD + mosaic
        def X(u):
            """Cells counted outward from the wall between the two sides."""
            return cx + sgn * u

        def tub(a, c, spout, material, **kind):
            lo, hi = sorted((X(a), X(c)))
            b.pool(lo, z1 - 6, hi, z1 - 1, 1, (X(spout), z1 - 1), material, **kind)

        for u in (4, 5):
            b.box(X(u), 2, z0 + 4, X(u), 3, z0 + 4, AIR)
            b.put(X(u), 4, z0 + 4, MOD + curtain, facing="north")
        # Changing room with lockers, and baskets on shelves.
        b.box(X(1), 1, z0 + 5, X(14), 1, z0 + 8, MOD + "hinoki_planks")
        for u in range(11, 15):
            b.locker(X(u), 2, z0 + 5, "south")
            b.locker(X(u), 3, z0 + 5, "south")
        for u in range(8, 11):
            b.put(X(u), 2, z0 + 5, "barrel", facing="south")
            b.put(X(u), 3, z0 + 5, MOD + "dressing_basket", facing="south")
        for u in range(9, 13):
            b.put(X(u), 2, z0 + 7, "spruce_slab", type="bottom")
        b.box(X(1), 2, z0 + 9, X(14), 5, z0 + 9, MOD + "sugi_planks")
        b.box(X(1), 2, z0 + 9, X(5), 3, z0 + 9, mosaic)
        for u in (6, 7):
            # Glazed doors that slide apart; seen from the changing room the men's side counts from the other hand.
            b.leaf(X(u), 2, z0 + 9, "south", "left" if (u == 7) == (sgn > 0) else "right", "sliding_door")
            b.put(X(u), 4, z0 + 9, MOD + "noren", facing="north")
        # Bath hall: four tubs along the back wall under a tiled frieze.
        b.box(X(1), 1, z0 + 10, X(14), 1, z1 - 1, floor)
        b.box(X(1), 2, z1 - 1, X(14), 4, z1 - 1, mosaic)
        b.box(X(1), 5, z1 - 1, X(14), 5, z1 - 1, plaster)
        tub(1, 5, 2, MOD + "hinoki_planks", floor=MOD + "green_mosaic_tile", spring=1)
        tub(5, 8, 7, MOD + "mosaic_tile", floor=MOD + "aqua_hexagon_tile", vibra=True)
        tub(8, 11, 10, MOD + "natural_stone_bath_rim", floor=MOD + "river_stones", herbs=True)
        tub(11, 14, 13, MOD + "mikage_bath_rim", floor=MOD + "mosaic_tile")
        for u, text in ((1, "二の湯"), (5, "泡の湯"), (8, "薬草湯"), (11, "一の湯")):
            b.box(X(u), 2, z1 - 1, X(u), 5, z1 - 1, POST, axis="y")
            b.sign(X(u), 4, z1 - 2, "north", text, "spruce", wall=True)
        # Washing places on the partition, the cold plunge at the outer wall.
        for u in (1, 3, 5):
            washing_place(b, X(u), z0 + 10, "north", "south")
        lo, hi = sorted((X(10), X(13)))
        b.box(lo, 1, z0 + 11, hi, 1, z0 + 14, MOD + "mikage_bath_rim")
        b.box(lo + 1, 1, z0 + 12, hi - 1, 1, z0 + 13, "water")
        b.box(X(9), 2, z0 + 11, X(9), 3, z0 + 11, POST, axis="y")
        b.box(X(9), 4, z0 + 11, X(9), 5, z0 + 11, POST, axis="y")
        b.sign(X(10), 3, z0 + 11, "south", "水風呂", "spruce")
        for u in (4, 11):
            b.lamp(X(u), 5, z0 + 7)
            b.lamp(X(u), 5, z0 + 12)
            b.lamp(X(u), 5, z1 - 4)
        b.targets += [(X(8), 2, z0 + 13), (X(5), 2, z1 - 6), (X(12), 2, z1 - 6), (X(11), 2, z0 + 8)]
    b.ceiling(x0, z0, x1, z1, 6)
    b.box(cx - 2, 6, z1 - 9, cx + 2, 6, z1 - 3, AIR)
    b.box(cx, 6, z1 - 9, cx, 6, z1 - 3, BEAM)
    b.rafters(x0, z0, x1, z1, 6, "north")
    # The ridge runs back from the street, so the great gable is the face of the bathhouse.
    ridge = b.roof(x0 - 2, z0 - 3, x1 + 2, z1, 7, tile, "z", hip=5, gentle=13, plaster=plaster)
    steam_vent(b, cx - 2, 14, cx + 2, 20, tile, plaster)
    # The hot spring mark on the great gable.
    b.mark(cx, ridge - 5, z0 + 2, "north", True)
    # Porch with a curved gable.
    b.box(cx - 5, 1, 0, cx + 5, 1, z0 - 1, STONE)
    for x in (cx - 4, cx + 4):
        b.box(x, 2, 1, x, 4, 1, POST, axis="y")
        b.box(x, 5, 1, x, 5, z0 - 1, "stripped_dark_oak_log", axis="z")
    b.box(cx - 4, 5, 1, cx + 4, 5, 1, "stripped_dark_oak_log", axis="x")
    for x in range(cx - 6, cx + 7):
        d = abs(x - cx)
        h, kind = {0: (7, "bottom"), 1: (6, "top"), 2: (6, "top"), 3: (6, "bottom"), 4: (6, "bottom"), 5: (5, "top"), 6: (5, "top")}[d]
        for z in range(0, 3):
            b.put(x, h, z, tile[2], type=kind)
        if d < 3:
            for y in range(6, h):
                b.put(x, y, 1, BEAM)
    b.lamp(cx - 2, 4, 1, "red")
    b.lamp(cx + 2, 4, 1, "red")
    # Water comes in low at the back. The second spring goes straight to the two middle tubs, the first one passes over it to three tubs a side.
    low = b.water([[(cx, 30), (cx, 27), (cx + side * 2, 27), (cx + side * 2, 25)] for side in (-1, 1)], [2, 2], spring=1)
    b.water([[(cx + 2, 30), (cx + 2, 29), (cx + side * u, 29), (cx + side * u, 25)] for side in (-1, 1) for u in (7, 10, 13)], [2] * 6,
            {(cx, 29): low[cx, 29] + 2})
    b.garden(1, 3, 1, 26, 0.5)
    b.garden(3, 3, 3, 26, 0.5)
    b.garden(x1 + 2, 3, 40, 28, 0.5)
    for x in (cx - 6, cx + 6):
        b.put(x, 1, 1, STONE)
        b.put(x, 2, 1, MOD + "stone_lantern")
    b.door = cx
    b.save()


def grand_bath():
    """The town's great bathhouse, for three springs: a galleried front hall with a drum tower, then for men and women each a changing room, a tiled
    hall with the first spring, a bubbling tub and a tub of herbs, and a garden with a bath for each of the other two, a sauna and a cold plunge."""
    b = Build("grand_bath", 43, 34, 50, 11)
    cx = 21
    x0, x1 = cx - 13, cx + 13
    hx0, hx1 = cx - 14, cx + 14
    plaster = SHIKKUI
    # Front hall, two storeys.
    b.box(hx0 - 1, 1, 3, hx1 + 1, 1, 33, BASE)
    b.box(hx0, 0, 4, hx1, 0, 32, "stone_bricks")
    b.box(hx0, 1, 13, hx1, 1, 31, FLOOR)
    b.box(x0, 1, 4, x1, 1, 13, FLOOR)
    posts = [0, 3, 6, 9, 11, 15, 17, 20, 23, 26]
    sides = ([0, 3, 6, 9], ["window", "plaster", "window"])
    b.storey(x0, 4, x1, 13, 1, {"north": (posts, ["koshi", "shoji", "koshi", "plaster", "open", "plaster", "koshi", "shoji", "koshi"]),
                               "south": (posts, ["plaster"] * 9), "east": sides, "west": sides}, plaster=plaster, panel=NAMAKO)
    b.box(x0, 5, 4, x1, 5, 13, FLOOR)
    b.storey(x0, 4, x1, 13, 5, {"north": (posts, ["shoji"] * 9), "south": (posts, ["plaster", "window", "plaster", "plaster", "window", "plaster", "plaster", "window", "plaster"]),
                               "east": sides, "west": sides}, plaster=plaster)
    b.box(x0, 5, 4, x1, 5, 4, "stripped_dark_oak_log", axis="x")
    b.railing(x0, 4, x1, 13, 5, "north", 1)
    for x in (x0, x0 + 6, x0 + 11, x0 + 15, x0 + 20, x1):
        b.box(x, 6, 3, x, 8, 3, POST, axis="y")
        b.box(x, 2, 3, x, 4, 3, POST, axis="y")
    b.box(x0, 9, 3, x1, 9, 3, BEAM)
    for x in (x0 + 3, x0 + 8, x0 + 18, x0 + 23):
        b.lamp(x, 8, 3, "white")
        b.lamp(x, 4, 3, "red")
    # Porch: a broad curved gable (karahafu) over the steps.
    b.box(cx - 4, 1, 0, cx + 4, 1, 3, STONE)
    for x in (cx - 5, cx + 5):
        b.put(x, 1, 1, STONE)
        b.box(x, 2, 1, x, 5, 1, "stripped_mangrove_log", axis="y")
    b.box(cx - 5, 6, 1, cx + 5, 6, 1, "stripped_mangrove_log", axis="x")
    curve = {0: (8, "top"), 1: (8, "top"), 2: (8, "bottom"), 3: (7, "top"), 4: (7, "bottom"), 5: (7, "bottom"), 6: (6, "top"), 7: (7, "bottom")}
    for x in range(cx - 7, cx + 8):
        h, kind = curve[abs(x - cx)]
        for z in range(0, 4):
            if z == 3 and h == 6:
                continue
            b.put(x, h, z, GREEN[2], type=kind)
        if abs(x - cx) < 5:
            for y in range(7, h):
                b.put(x, y, 1, "stripped_mangrove_log" if x == cx else plaster, **({"axis": "y"} if x == cx else {}))
    b.put(cx, 9, 0, GREEN[3], facing="north")
    b.box(cx, 9, 1, cx, 9, 3, GREEN[4], axis="z")
    for x in (cx - 3, cx, cx + 3):
        b.lamp(x, 5, 1, "red")
    for x in (x0 + 10, x0 + 16):
        b.mark(x, 3, 3, "north")
    b.box(cx - 1, 4, 4, cx + 1, 4, 4, MOD + "noren", facing="north")
    # Lobby: tender's desk, tatami lounges, stairs to the upstairs rest hall.
    b.box(cx - 5, 1, 4, cx + 5, 1, 12, STONE)
    b.put(cx, 2, 9, MOD + "bath_counter", facing="north")
    for x in (cx - 2, cx - 1, cx + 1, cx + 2):
        b.put(x, 2, 9, BEAM)
    b.put(cx + 2, 3, 9, "potted_flowering_azalea_bush")
    b.put(cx - 2, 3, 9, "potted_cherry_sapling")
    b.box(cx - 3, 2, 11, cx + 3, 4, 11, plaster)
    b.put(cx, 4, 10, MOD + "bath_clock", facing="north")
    b.person(cx, 2, 10, MOD + "banto")
    for sgn in (-1, 1):
        a, c = sorted((cx + sgn * 6, cx + sgn * 12))
        b.tatami(a, 1, 5, c, 1, 12)
        for z in (6, 9):
            b.table((a + c) // 2, 2, z, z, tuple(SIDES))
        for z in (6, 10):
            b.lamp((a + c) // 2, 4, z, "white")
            b.lamp((a + c) // 2, 8, z, "white")
        b.tatami(a, 5, 5, c, 5, 11)
        for z in (7, 10):
            b.table((a + c) // 2, 6, z, z + 1)
    b.lamp(cx, 4, 7, "red")
    for x in (cx - 5, cx - 4, cx + 4, cx + 5):
        b.locker(x, 2, 5, "south", "shoe_locker")
    b.stairs_up(cx - 11, 1, 12, "east")
    b.targets += [(cx - 5, 6, 8), (cx + 5, 6, 8), (cx + 9, 2, 7)]
    b.lamp(cx, 8, 8)
    b.ceiling(x0, 4, x1, 13, 9)
    b.rafters(x0, 3, x1, 13, 9, "north")
    ridge = b.roof(x0 - 2, 1, x1 + 2, 15, 10, KAWARA, "x", hip=4, gentle=5, plaster=plaster)
    # Drum tower with red glass, lit from within, seen from the whole town.
    base = ridge - 3
    cz = 8
    b.box(cx - 3, 10, cz - 3, cx + 3, base, cz + 3, BEAM)
    b.clear_box(cx - 2, 10, cz - 2, cx + 2, base - 1, cz + 2)
    b.storey(cx - 3, cz - 3, cx + 3, cz + 3, base, {s: ([0, 2, 4, 6], ["window", "window", "window"]) for s in SIDES}, height=2, plaster=plaster)
    for s in SIDES:
        cells, (dx, dz) = b.face(cx - 3, cz - 3, cx + 3, cz + 3, s)
        for i, (x, z) in enumerate(cells):
            b.put(x + dx, base, z + dz, "dark_oak_slab", type="top")
            b.put(x + dx, base + 1, z + dz, "dark_oak_fence")
    for x in (cx - 4, cx + 4):
        for z in (cz - 4, cz + 4):
            b.put(x, base, z, "dark_oak_slab", type="top")
            b.put(x, base + 1, z, "dark_oak_fence")
    b.lamp(cx, base + 2, cz)
    b.box(cx - 3, base + 3, cz - 3, cx + 3, base + 3, cz + 3, BEAM)
    lantern = b.roof(cx - 5, cz - 5, cx + 5, cz + 5, base + 4, GREEN, "x", hip=9, gentle=4, crest=False)
    b.box(cx - 1, lantern, cz - 1, cx + 1, lantern, cz + 1, "stripped_mangrove_log", axis="y")
    b.box(cx - 1, lantern + 1, cz - 1, cx + 1, lantern + 2, cz + 1, "red_stained_glass")
    b.box(cx, lantern + 1, cz, cx, lantern + 2, cz, "shroomlight")
    cap = b.roof(cx - 3, cz - 3, cx + 3, cz + 3, lantern + 3, GREEN, "x", hip=9, gentle=2, crest=False)
    b.box(cx - 1, lantern + 3, cz - 1, cx + 1, lantern + 3, cz + 1, BEAM)
    b.put(cx, cap, cz, "lightning_rod", facing="up")
    # Changing rooms and bath halls under twin copper roofs.
    beam = [0, 4, 9, 14, 18]
    hall = {"south": ([0, 4, 9, 14, 19, 24, 28], ["high"] * 6), "north": ([0, 28], ["plaster"]),
            "east": (beam, ["high", "plaster", "high", "high"]), "west": (beam, ["high", "high", "plaster", "high"])}
    front = {k: v for k, v in b.cells.items() if k[2] <= 13 and k[1] <= 9}
    b.storey(hx0, 13, hx1, 31, 1, hall, height=5, plaster=plaster, panel=NAMAKO)
    b.cells.update(front)
    b.box(cx, 2, 14, cx, 6, 30, plaster)
    b.ceiling(hx0, 14, hx1, 31, 7)
    for sgn, curtain, tiles, mosaic in ((-1, "men_noren", "hexagon_tile", "mosaic_tile"), (1, "women_noren", "rose_hexagon_tile", "rose_mosaic_tile")):
        tiles, mosaic = MOD + tiles, MOD + mosaic
        def X(u):
            """Cells counted outward from the wall between the two sides."""
            return cx + sgn * u

        def tub(a, c, z, back, spout, material, **kind):
            lo, hi = sorted((X(a), X(c)))
            b.pool(lo, z, hi, back, 1, (X(spout), back), material, **kind)

        outward, inward = ("west", "east") if sgn < 0 else ("east", "west")
        for u in (5, 6):
            b.clear_box(X(u), 2, 13, X(u), 3, 13)
            b.put(X(u), 4, 13, MOD + curtain, facing="north")
        # Changing room.
        b.box(X(1), 1, 14, X(13), 1, 19, MOD + "hinoki_planks")
        b.box(X(1), 2, 20, X(13), 6, 20, MOD + "sugi_planks")
        b.box(X(5), 2, 20, X(13), 3, 20, mosaic)
        for u in (2, 3):
            b.leaf(X(u), 2, 20, "south", "left" if (u == 3) == (sgn > 0) else "right", "sliding_door")
            b.put(X(u), 4, 20, MOD + "noren", facing="north")
        for z in range(17, 20):
            b.locker(X(13), 2, z, inward)
            b.locker(X(13), 3, z, inward)
        for z in range(14, 17):
            b.put(X(13), 2, z, "barrel", facing=inward)
            b.put(X(13), 3, z, MOD + "dressing_basket", facing=inward)
        for u in range(7, 11):
            b.put(X(u), 2, 17, "spruce_slab", type="bottom")
        for u in (3, 10):
            b.lamp(X(u), 6, 17)
        # Tiled hall: three tubs below a mural of Mount Fuji, washing places on the partition.
        b.box(X(1), 1, 21, X(13), 1, 30, tiles)
        tub(2, 7, 24, 30, 5, MOD + "hinoki_planks", floor=MOD + "mosaic_tile")
        tub(7, 10, 24, 30, 9, MOD + "mosaic_tile", floor=MOD + "aqua_hexagon_tile", vibra=True)
        tub(10, 13, 24, 30, 12, MOD + "natural_stone_bath_rim", floor=MOD + "river_stones", herbs=True)
        for u in (4, 6):
            b.put(X(u), 0, 27, "sea_lantern")
        for u in range(2, 14):
            for h in range(2, 7):
                away = abs(u - 7.5)
                if h == 2:
                    tile = mosaic
                elif away <= (6 - h) * 1.7:
                    tile = "snow_block" if h >= 5 else "blue_concrete"
                else:
                    tile = "light_blue_concrete"
                b.put(X(u), h, 30, tile)
        for u, text in ((3, "一の湯"), (8, "泡の湯"), (11, "薬草湯")):
            b.sign(X(u), 4, 29, "north", text, "spruce", wall=True)
        for u in (6, 8, 10, 12):
            washing_place(b, X(u), 21, "north", "south")
        for z in (23, 27):
            b.lamp(X(4), 6, z)
            b.lamp(X(10), 6, z)
        # Door to the garden.
        b.clear_box(X(1), 2, 30, X(1), 3, 30)
        b.leaf(X(1), 2, 31, "south", "left" if sgn > 0 else "right", "sliding_door")
        # Garden: the third spring among rocks, the second in a hinoki tub under its waterfall.
        b.box(X(1), 1, 32, X(15), 1, 45, BASE)
        tub(7, 14, 39, 45, 11, MOD + "natural_stone_bath_rim", floor=MOD + "river_stones", spring=2)
        tub(1, 6, 40, 45, 2, MOD + "hinoki_planks", floor="stone_bricks", spring=1)
        for u in range(7, 15):
            for z in range(39, 46):
                near = min(u - 7, 14 - u) + min(z - 39, 45 - z)
                if (u in (7, 14) or z in (39, 45)) and near <= 2 and (u > 7 or z == 39) and abs(u - 11) > 1:
                    b.box(X(u), 2, z, X(u), 2 + (near == 0), z, MOD + "bath_boulder", facing=b.rng.choice(list(SIDES)))
        b.put(X(10), 0, 42, "sea_lantern")
        # Sauna in the outer corner, the cold plunge at its door.
        b.box(X(9), 2, 33, X(14), 5, 37, MOD + "sugi_planks")
        b.box(X(9), 1, 33, X(14), 1, 37, FLOOR)
        b.box(X(10), 2, 34, X(13), 4, 36, AIR)
        b.box(X(13), 2, 34, X(13), 2, 36, "spruce_stairs", facing=outward)
        b.put(X(11), 2, 34, MOD + "sauna_stove", facing="south")
        b.put(X(12), 4, 36, MOD + "sauna_thermometer", facing="north")
        b.put(X(11), 5, 35, "shroomlight")
        for y, part in ((2, "lower"), (3, "upper")):
            b.put(X(9), y, 35, "spruce_door", half=part, facing=outward)
        for u in range(8, 16):
            b.put(X(u), 6, 32, KAWARA[2], type="bottom")
            b.put(X(u), 6, 38, KAWARA[2], type="bottom")
            for z in range(33, 38):
                b.put(X(u), 6, z, KAWARA[2] if z in (33, 37) else KAWARA[0], **({"type": "top"} if z in (33, 37) else {}))
        b.box(X(8), 6, 33, X(8), 6, 37, KAWARA[2], type="bottom")
        b.box(X(15), 6, 33, X(15), 6, 37, KAWARA[2], type="bottom")
        b.box(X(4), 0, 34, X(7), 0, 37, "stone_bricks")
        b.box(X(4), 1, 34, X(7), 1, 37, MOD + "mikage_bath_rim")
        b.box(X(5), 1, 35, X(6), 1, 36, "water")
        b.box(X(8), 2, 37, X(8), 3, 37, POST, axis="y")
        b.sign(X(7), 3, 37, "north", "水風呂", "spruce")
        b.put(X(2), 2, 37, MOD + "rest_chair", facing="south")
        b.put(X(3), 2, 37, MOD + "rest_chair", facing="south")
        b.put(X(1), 2, 37, MOD + "rest_chair", facing="south")
        # Fence round the garden.
        for u in range(0, 16):
            b.box(X(u), 1, 46, X(u), 1, 46, "stone_bricks")
            b.box(X(u), 2, 46, X(u), 4, 46, POST if u % 5 == 0 else YAKISUGI, **({"axis": "y"} if u % 5 == 0 else {}))
            b.put(X(u), 5, 46, KAWARA[2], type="bottom")
        for z in range(32, 46):
            b.box(X(15), 1, z, X(15), 1, z, "stone_bricks")
            b.box(X(15), 2, z, X(15), 4, z, POST if z % 4 == 2 else YAKISUGI, **({"axis": "y"} if z % 4 == 2 else {}))
            if z > 38:
                b.put(X(15), 5, z, KAWARA[2], type="bottom")
            b.box(cx, 1, z, cx, 4, z, MOD + "sugi_planks")
            b.put(cx, 5, z, KAWARA[2], type="bottom")
        b.box(X(15), 5, 33, X(15), 5, 37, MOD + "sugi_planks")
        b.put(X(1), 2, 39, MOD + "stone_lantern")
        b.targets += [(X(9), 2, 16), (X(4), 2, 23), (X(3), 2, 38), (X(11), 2, 36), (X(9), 2, 38), (X(3), 2, 34)]
    for a, c in ((hx0 - 2, cx - 0), (cx + 0, hx1 + 2)):
        mid = (a + c) // 2
        before = dict(b.cells)
        b.roof(a, 14, c, 31, 8, GREEN, "z", hip=0, gentle=8, plaster=plaster)
        # The front roof is the higher one where they meet.
        b.cells.update({k: v for k, v in before.items() if k[2] <= 15 and k[1] >= 8})
        steam_vent(b, mid - 1, 21, mid + 1, 27, GREEN, plaster)
    # Water comes in low, close to the tubs: the first spring from both sides between the halls and the garden, the other two from the back.
    for side in (-1, 1):
        edge = cx + side * 21
        b.water([[(edge, 32), (cx + side * u, 32), (cx + side * u, 30)] for u in (12, 9, 5)], [2] * 3)
    low = b.water([[(cx, 49), (cx, 47), (cx + side * 2, 47), (cx + side * 2, 45)] for side in (-1, 1)], [2, 2], spring=1)
    b.water([[(cx + 2, 49), (cx + 2, 48), (cx + side * 11, 48), (cx + side * 11, 45)] for side in (-1, 1)], [2, 2], {(cx, 48): low[cx, 48] + 2}, spring=2)
    for x, text in ((cx - 9, "三の湯"), (cx - 5, "二の湯"), (cx + 5, "二の湯"), (cx + 9, "三の湯")):
        b.sign(x, 3, 45, "north", text, "spruce", wall=True)
    b.garden(1, 3, 1, 46, 0.6)
    b.garden(3, 3, 5, 32, 0.6)
    b.garden(hx1 + 2, 3, 41, 32, 0.6)
    b.garden(3, 0, 11, 2, 0.7)
    b.garden(31, 0, 41, 2, 0.7)
    b.door = cx
    b.save()


def foot_bath():
    """An open pavilion over a shallow bath, with benches on three sides."""
    b = Build("foot_bath", 11, 14, 10, 21)
    b.paper = "red"
    b.box(1, 1, 1, 9, 1, 9, STONE)
    b.pool(2, 4, 8, 7, 1, (5, 7), MOD + "mikage_bath_rim", MOD + "green_mosaic_tile", feet=True)
    for x in range(3, 8):
        b.put(x, 1, 3, MOD + "hinoki_planks")
        b.put(x, 2, 3, "spruce_slab", type="bottom") if x != 5 else None
        b.put(x, 2, 8, "spruce_slab", type="bottom")
    for x in (2, 8):
        for z in (3, 8):
            b.box(x, 2, z, x, 4, z, POST, axis="y")
    b.box(2, 5, 3, 8, 5, 3, "stripped_dark_oak_log", axis="x")
    b.box(2, 5, 8, 8, 5, 8, "stripped_dark_oak_log", axis="x")
    for x in (2, 8):
        b.box(x, 5, 4, x, 5, 7, "stripped_dark_oak_log", axis="z")
    b.box(5, 5, 4, 5, 5, 7, "stripped_dark_oak_log", axis="z")
    b.lamp(5, 4, 5)
    b.lamp(3, 4, 3)
    b.lamp(7, 4, 3)
    b.roof(1, 1, 9, 9, 6, GREEN, "x", hip=3, gentle=4)
    for y in range(6, 14):
        b.clear(0, y, 0)
    b.box(8, 4, 3, 8, 4, 3, POST, axis="y")
    b.mark(2, 4, 2, "north")
    b.mark(8, 4, 2, "north")
    b.water([[(0, 0), (0, 6), (2, 6)]], [2])
    b.targets.append((5, 2, 3))
    b.garden(0, 1, 0, 9, 0.5)
    b.garden(10, 1, 10, 9, 0.8)
    b.door = 5
    b.save()


# --- shops and small buildings --------------------------------------------------------------------------------------------------------------

def shop(name, goods, plaster, tile, text, seed, gable=False):
    """A shop with an open front under a deep pent roof and a low latticed upper storey."""
    b = Build(name, 13, 18, 12, seed)
    b.paper = "red" if goods == "noodles" else "white"
    panel = NAMAKO if goods == "gifts" else YAKISUGI
    x0, x1, z0, z1 = 2, 10, 3, 9
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(x0, 1, z0, x1, 1, z1, "spruce_planks")
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 5, 8], ["open", "open", "open"]) if goods == "sweets" else ([0, 2, 6, 8], ["koshi", "open", "koshi"]),
                                "south": ([0, 4, 8], ["plaster", "plaster"]), "east": ([0, 3, 6], ["plaster", "window"]),
                                "west": ([0, 3, 6], ["window", "plaster"])}, plaster=plaster, panel=panel)
    b.box(x0, 5, z0, x1, 5, z1, BEAM)
    front = ["koshi", "shoji", "koshi"]
    b.storey(x0, z0, x1, z1, 5, {"north": ([0, 2, 6, 8], front), "south": ([0, 4, 8], ["plaster", "plaster"]), "east": ([0, 3, 6], ["plaster", "plaster"]),
                                "west": ([0, 3, 6], ["plaster", "plaster"])}, height=2, plaster=plaster)
    b.box(x0, 5, z0, x1, 5, z0, "stripped_dark_oak_log", axis="x")
    b.skirt(x0, z0, x1, z0, 5, tile, ("north",), 2)
    b.ceiling(x0, z0, x1, z1, 8)
    b.lamp(x0 + 4, 7, z0 + 3)
    cx = x0 + 4
    b.box(cx - 1, 1, 0, cx + 1, 1, z0 - 1, STONE)
    for x in (x0 + 1, x1 - 1):
        b.lamp(x, 4, z0 + 1)
    b.lamp(cx, 4, z0 + 4)
    if goods == "sweets":
        # Steaming buns over the counter.
        for x in (x0 + 1, x0 + 2):
            b.put(x, 2, z0, "spruce_slab", type="top")
        for x in (x1 - 1, x1 - 2):
            b.put(x, 2, z0, "spruce_slab", type="top")
        b.put(x0 + 1, 3, z0, "cake")
        b.put(x1 - 1, 3, z0, "cake")
        b.put(x0 + 1, 2, z0 + 2, "smoker", facing="north")
        b.put(x0 + 2, 2, z0 + 3, "water_cauldron", level=3)
        b.box(x0 + 1, 2, z1 - 1, x0 + 3, 3, z1 - 1, "barrel", facing="north")
        b.put(x1 - 1, 2, z1 - 1, "furnace", facing="north")
        b.person(cx, 2, z0 + 3, "butcher")
    elif goods == "gifts":
        for x in (x0 + 1, x1 - 1):
            for z in (z0 + 2, z0 + 4):
                b.put(x, 2, z, "barrel", facing="up")
        b.put(x0 + 1, 3, z0 + 2, "potted_cherry_sapling")
        b.put(x0 + 1, 3, z0 + 4, MOD + "wooden_tub")
        b.put(x1 - 1, 3, z0 + 2, "decorated_pot", facing="north")
        b.put(x1 - 1, 3, z0 + 4, "potted_bamboo")
        b.box(cx - 2, 2, z1 - 1, cx + 2, 4, z1 - 1, "chiseled_bookshelf", facing="north")
        b.box(x0 + 3, 4, z0, x1 - 3, 4, z0, MOD + "noren", facing="north")
        b.person(cx, 2, z0 + 3, "fletcher")
    else:
        for x in (x0 + 2, x1 - 2):
            b.put(x, 2, z0 + 3, "dark_oak_slab", type="top")
            b.put(x, 3, z0 + 3, "flower_pot")
            for dz in (-1, 1):
                b.put(x, 2, z0 + 3 + dz, "spruce_stairs", facing="north" if dz < 0 else "south")
        b.box(x0 + 1, 2, z1 - 1, x1 - 1, 2, z1 - 1, "dark_oak_planks")
        b.put(x0 + 2, 3, z1 - 1, "decorated_pot", facing="north")
        b.put(x1 - 1, 2, z1 - 1, "smoker", facing="north")
        b.box(x0 + 3, 4, z0, x1 - 3, 4, z0, MOD + "noren", facing="north")
        b.person(cx, 2, z0 + 4, "farmer")
    b.rafters(x0, z0, x1, z1, 8, "north")
    if gable:
        b.roof(x0 - 1, z0 - 2, x1 + 1, z1 + 2, 9, tile, "z", hip=0, gentle=3, plaster=plaster)
    else:
        b.roof(x0 - 1, z0 - 2, x1 + 1, z1 + 2, 9, tile, "x", hip=0, gentle=4, plaster=plaster)
    b.box(x0 - 1, 2, z0 - 2, x0 - 1, 4, z0 - 2, POST, axis="y")
    b.box(x1 + 1, 2, z0 - 2, x1 + 1, 4, z0 - 2, POST, axis="y")
    b.put(x0 - 1, 1, z0 - 2, STONE)
    b.put(x1 + 1, 1, z0 - 2, STONE)
    b.sign(x0, 4, z0 - 2, "north", text)
    b.sign(x1, 4, z0 - 2, "north", text)
    b.garden(0, 1, 0, 11, 0.6)
    b.garden(12, 1, 12, 11, 0.6)
    b.door = cx
    b.save()


def parasol(b, x, y, z, color="red"):
    """A paper umbrella. It is one block, but spreads over the cells round it and the layer above."""
    b.put(x, y, z, MOD + color + "_wagasa")


def tea_house():
    """A thatch-brown tea house open to the street, with red parasols and benches in front."""
    b = Build("tea_house", 17, 14, 15, 31)
    x0, x1, z0, z1 = 3, 13, 6, 11
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.tatami(x0, 1, z0, x1, 1, z1)
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 7, 10], ["shoji", "open", "shoji"]), "south": ([0, 3, 7, 10], ["plaster", "window", "plaster"]),
                                "east": ([0, 5], ["window"]), "west": ([0, 5], ["window"])}, plaster="smooth_sandstone")
    b.box(x0, 1, z0, x1, 1, z0, FLOOR)
    b.box(7, 4, z0, 9, 4, z0, MOD + "noren", facing="north")
    b.put(8, 2, 9, BEAM)
    b.put(8, 3, 9, "potted_azalea_bush")
    b.put(5, 2, 10, "water_cauldron", level=3)
    b.put(11, 2, 10, "barrel", facing="north")
    b.person(6, 2, 9, "farmer")
    b.lamp(5, 4, 8, "white")
    b.lamp(11, 4, 8, "white")
    b.ceiling(x0, z0, x1, z1, 5)
    b.roof(x0 - 2, z0 - 2, x1 + 2, z1 + 3, 6, BARK, "x", hip=3, gentle=3, plaster="smooth_sandstone")
    b.box(1, 1, 0, 15, 1, 5, "gravel")
    b.box(7, 1, 0, 9, 1, 5, STONE)
    for x in (3, 13):
        parasol(b, x, 2, 1, "red" if x == 3 else "indigo")
        for dx in (-2, -1, 1, 2) if x == 3 else (-2, -1, 1, 2):
            if 0 <= x + dx < 17:
                b.put(x + dx, 2, 3, "spruce_slab", type="bottom")
        b.put(x, 2, 3, "spruce_slab", type="bottom")
    b.garden(0, 0, 0, 13, 0.7)
    b.garden(16, 0, 16, 13, 0.7)
    b.targets.append((8, 2, 7))
    b.door = 8
    b.save()


def keeper_hut():
    """The bath keeper's workshop, where the yunohana raked from the town's troughs is dried."""
    b = Build("keeper_hut", 11, 12, 12, 41)
    x0, x1, z0, z1 = 2, 8, 3, 9
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, "cobblestone")
    b.box(x0, 1, z0, x1, 1, z1, "spruce_planks")
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 2, 6], ["wood", "open"]), "south": ([0, 3, 6], ["wood", "wood"]), "east": ([0, 3, 6], ["wood", "koshi"]),
                                "west": ([0, 3, 6], ["koshi", "wood"])}, panel="spruce_planks", post="stripped_spruce_log")
    b.put(x0 + 3, 2, z0 + 3, MOD + "yumori_basket", facing="north")
    b.person(x0 + 4, 2, z0 + 3, MOD + "yumori")
    b.box(x0 + 1, 2, z1 - 1, x0 + 2, 3, z1 - 1, "barrel", facing="north")
    b.put(x1 - 1, 2, z1 - 1, MOD + "yunohana_block")
    b.put(x1 - 1, 2, z1 - 2, MOD + "wooden_tub")
    b.lamp(x0 + 3, 4, z0 + 4)
    b.ceiling(x0, z0, x1, z1, 5, "spruce_planks")
    b.roof(x0 - 1, z0 - 2, x1 + 1, z1 + 2, 6, BARK, "z", hip=0, gentle=3, plaster="spruce_planks")
    b.box(x0 + 3, 1, 0, x0 + 5, 1, z0 - 1, STONE)
    b.sign(x1 - 1, 3, z0 - 1, "north", "湯守", "spruce", wall=True)
    b.garden(0, 0, 0, 10, 0.4)
    b.garden(10, 0, 10, 10, 0.4)
    b.door = 6
    b.save()


def shrine():
    """A small shrine to the spring behind a vermilion torii."""
    b = Build("shrine", 11, 14, 17, 51)
    b.box(4, 1, 0, 6, 1, 9, STONE)
    for x in (2, 8):
        b.box(x, 1, 2, x, 1, 2, "polished_blackstone")
        b.box(x, 2, 2, x, 7, 2, "stripped_mangrove_log", axis="y")
    b.box(1, 6, 2, 9, 6, 2, "mangrove_planks")
    b.put(5, 7, 2, "stripped_mangrove_log", axis="y")
    b.box(1, 8, 2, 9, 8, 2, "polished_blackstone_brick_slab", type="bottom")
    for x in (0, 10):
        b.put(x, 8, 2, "polished_blackstone_brick_slab", type="top")
    for x in range(1, 10):
        b.soft(x, 7, 2, "mangrove_slab", type="top") if x in (1, 9) else None
    for z in (5, 8):
        for x in (2, 8):
            b.put(x, 2, z, MOD + "stone_lantern")
    b.box(2, 1, 9, 8, 1, 15, "stone_bricks")
    b.box(3, 2, 10, 7, 2, 14, "stone_bricks")
    b.box(4, 2, 10, 6, 2, 10, "stone_brick_stairs", facing="south")
    b.storey(3, 11, 7, 14, 2, {"north": ([0, 4], ["open"]), "south": ([0, 4], ["plaster"]), "east": ([0, 3], ["plaster"]), "west": ([0, 3], ["plaster"])},
             plaster=SHIKKUI, panel="mangrove_planks", post="stripped_mangrove_log")
    b.box(4, 3, 13, 6, 3, 13, "mangrove_planks")
    b.put(5, 4, 13, "candle", candles=3, lit=True)
    b.put(4, 4, 13, "potted_cherry_sapling")
    b.put(6, 4, 13, "potted_cherry_sapling")
    b.lamp(5, 5, 12)
    b.ceiling(3, 11, 7, 14, 6)
    b.put(5, 5, 11, "bell", attachment="ceiling", facing="north")
    b.roof(1, 9, 9, 16, 7, BARK, "z", hip=0, gentle=3, plaster=SHIKKUI)
    b.garden(0, 0, 10, 16, 0.5)
    b.targets.append((5, 2, 8))
    b.door = 5
    b.save()


def spring_tower():
    """The head of a spring line: a covered reservoir on a timber deck. The game stands it on legs as tall as the troughs need."""
    b = Build("spring_tower", 9, 14, 9, 61)
    b.box(0, 1, 0, 8, 1, 8, BEAM)
    for i in range(9):
        for x, z in ((i, 0), (i, 8), (0, i), (8, i)):
            b.put(x, 1, z, "stripped_dark_oak_log", axis="x" if z in (0, 8) else "z")
            b.put(x, 2, z, "dark_oak_fence")
    b.box(3, 1, 3, 6, 1, 7, "stone_bricks")
    b.box(3, 2, 3, 6, 2, 7, MOD + "hinoki_planks")
    b.box(4, 2, 4, 5, 2, 6, AIR)
    b.put(4, 2, 7, MOD + "spring_vent", facing="north")
    b.put(4, 1, 7, "stone_bricks")
    b.tags[4, 2, 7] = compound([named(TAG_BYTE, "town_source", b"\1")])
    b.pools.append(((4, 2, 6), 6))
    b.put(4, 2, 3, MOD + "sluice_gate", facing="north", opening=4)
    for z in (2, 1, 0):
        b.flume(4, 2, z, "north", 1 if z == 0 else 0)
    for x in (1, 7):
        for z in (1, 7):
            b.box(x, 2, z, x, 5, z, POST, axis="y")
    b.box(1, 6, 1, 7, 6, 1, "stripped_dark_oak_log", axis="x")
    b.box(1, 6, 7, 7, 6, 7, "stripped_dark_oak_log", axis="x")
    for x in (1, 7):
        b.box(x, 6, 2, x, 6, 6, "stripped_dark_oak_log", axis="z")
    b.box(4, 6, 2, 4, 6, 6, "stripped_dark_oak_log", axis="z")
    b.lamp(4, 5, 2)
    b.lamp(4, 5, 6)
    for x, z in ((0, 0), (8, 0), (0, 8), (8, 8)):
        b.put(x, 3, z, "lantern")
    b.roof(0, 0, 8, 8, 7, KAWARA, "x", hip=3, gentle=4)
    b.clear(2, 2, 8)
    b.put(2, 1, 8, "spruce_trapdoor", facing="north", half="top", open=False)
    b.save()


def town_gate():
    """The gate at the foot of the main street."""
    b = Build("town_gate", 13, 14, 5, 71)
    for x in (1, 11):
        for z in (1, 3):
            b.put(x, 1, z, "polished_blackstone")
            b.box(x, 2, z, x, 7, z, "stripped_mangrove_log", axis="y")
        b.box(x, 4, 2, x, 4, 2, "mangrove_planks")
    b.box(0, 6, 1, 12, 6, 1, "stripped_mangrove_log", axis="x")
    b.box(0, 6, 3, 12, 6, 3, "stripped_mangrove_log", axis="x")
    b.box(0, 8, 1, 12, 8, 3, BEAM)
    for x in range(1, 12):
        if x % 2:
            b.soft(x, 7, 1, "mangrove_planks")
            b.soft(x, 7, 3, "mangrove_planks")
    for x in (3, 6, 9):
        b.lamp(x, 5, 1, "red")
        b.lamp(x, 5, 3, "white")
    b.put(6, 7, 1, "mangrove_planks")
    b.mark(6, 7, 0, "north", True)
    b.roof(0, 0, 12, 4, 9, KAWARA, "x", hip=2, gentle=2)
    b.save()


# --- trees and street furniture -------------------------------------------------------------------------------------------------------------

def crown(b, cx, cy, cz, r, h, leaf):
    """One soft clump of leaves."""
    for x in range(b.w):
        for y in range(b.h):
            for z in range(b.d):
                d = ((x - cx) / r) ** 2 + ((y - cy) / h) ** 2 + ((z - cz) / r) ** 2
                if d <= 1 - 0.28 * b.rng.random():
                    b.soft(x, y, z, leaf, persistent=True)


def cherry(name, seed, size):
    b = Build(name, 11, 13, 11, seed)
    trunk = 4 + size
    b.box(5, 1, 5, 5, trunk + 1, 5, "cherry_wood", axis="y")
    x, z = 5, 5
    crowns = [(5, trunk + 3.4, 5, 3.4, 2.2)]
    for i, (dx, dz) in enumerate(((1, 0), (0, 1), (-1, 0), (0, -1))):
        reach = b.rng.choice([2, 3]) if size else 2
        height = trunk - 1 + (i % 2)
        for k in range(1, reach + 1):
            b.put(x + dx * k, height + (k > 1), z + dz * k, "cherry_wood", axis="x" if dx else "z")
        crowns.append((x + dx * (reach + 0.4), height + 2.2, z + dz * (reach + 0.4), 2.3 + 0.3 * size, 1.7))
    for c in crowns:
        crown(b, *c, "cherry_leaves")
    b.save()


def pine(name, seed):
    """A garden pine clipped into cloud layers."""
    b = Build(name, 9, 13, 9, seed)
    path = [(4, 4), (4, 4), (4, 4), (5, 4), (5, 4), (5, 5), (4, 5), (4, 5), (4, 4)]
    for y, (x, z) in enumerate(path):
        b.put(x, y + 1, z, "spruce_wood", axis="y")
        if y and path[y - 1] != (x, z):
            b.put(x, y, z, "spruce_wood", axis="y")
    for x, y, z, r in ((2, 5, 3, 2.2), (6.6, 6, 5.4, 2.2), (3, 8, 6, 2.1), (4, 10, 4, 2.4)):
        crown(b, x, y, z, r, 1.0, "spruce_leaves")
    b.save()


def street_furniture():
    b = Build("street_lamp", 1, 5, 1)
    b.put(0, 1, 0, STONE)
    b.put(0, 2, 0, "dark_oak_fence")
    b.put(0, 3, 0, "dark_oak_fence")
    b.put(0, 4, 0, MOD + "andon")
    b.save()
    b = Build("bench", 5, 7, 3)
    parasol(b, 2, 2, 1)
    for x in range(5):
        if x != 2:
            b.put(x, 2, 1, "spruce_slab", type="bottom")
    b.save()


def everything():
    big_inn("inn_grand_a", 6, 3, SHIKKUI, KAWARA, True, 2)
    big_inn("inn_grand_b", 5, 4, "smooth_sandstone", KAWARA, False, 3)
    big_inn("inn_street_a", 4, 3, "red_terracotta", KAWARA, False, 4)
    big_inn("inn_street_b", 4, 2, SHIKKUI, GREEN, True, 5)
    garden_inn("inn_garden_a", SHIKKUI, KAWARA, 6)
    garden_inn("inn_garden_b", "smooth_sandstone", RED, 7)
    public_bath("public_bath_a", GREEN, SHIKKUI, 8)
    public_bath("public_bath_b", RED, "smooth_sandstone", 9)
    grand_bath()
    foot_bath()
    shop("shop_sweets", "sweets", SHIKKUI, KAWARA, "饅頭", 12)
    shop("shop_gifts", "gifts", "smooth_sandstone", KAWARA, "土産", 13, True)
    shop("shop_noodles", "noodles", SHIKKUI, RED, "そば", 14)
    tea_house()
    keeper_hut()
    shrine()
    spring_tower()
    town_gate()
    cherry("cherry_a", 81, 1)
    cherry("cherry_b", 82, 0)
    cherry("cherry_c", 83, 1)
    pine("pine_a", 84)
    street_furniture()


if __name__ == "__main__":
    everything()
