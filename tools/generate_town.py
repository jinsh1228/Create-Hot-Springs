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

import numpy as np

from make_ponder_structures import TAG_COMPOUND, Structure
from make_test_structure import TAG_INT, TAG_LIST, TAG_STRING, compound, int_list, named, string

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/data/japanese_hot_springs/structure/town"
TAG_BYTE, TAG_LONG, TAG_FLOAT = 1, 4, 5
MOD = "japanese_hot_springs:"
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
MASU = MOD + "hinoki_masu"
LOG_SPOUT = MOD + "log_spout"
ROCK_OUTLET = MOD + "rock_bath_outlet"


def tiled(glaze):
    """A tiled roof: full block, stairs, slab, demon tile for the ridge ends and ridge tile."""
    return tuple(MOD + glaze + part for part in ("roof_tiles", "roof_tile_stairs", "roof_tile_slab", "onigawara", "ridge_tile"))


KAWARA, GREEN, RED = tiled(""), tiled("green_"), tiled("red_")
# Cypress bark, for the shrine and the humbler roofs: full block, stairs, slab, wall for the ridge ends.
BARK = ("minecraft:mud_bricks", "minecraft:mud_brick_stairs", "minecraft:mud_brick_slab", "minecraft:deepslate_tile_wall")
ROOF_BLOCKS = {block for tile in (KAWARA, GREEN, RED, BARK) for block in tile[:3]}
CUSHIONS = ("crimson", "indigo", "mustard", "moss")

# How high the air stands over the floor: entrance halls and baths, and the guest floors of the inns, whose baths share them.
HALL, STOREY = 6, 4
SIDE_NAMES = {"men": "男湯", "women": "女湯"}
# What a sign of the plain game may name: the tubs, the warm stones and the sauna. Nothing else in the towns has one. The hot spring mark is no such sign.
SIGNS = ("一の湯", "二の湯", "三の湯", "大湯", "大浴場", "檜の湯", "大岩風呂", "泡の湯", "薬草湯", "水風呂", "座り湯", "電気風呂", "足湯", "岩盤浴", "蒸し湯")

PLACED = {}
WALL_TAG = json.loads((ROOT / "src/main/resources/data/japanese_hot_springs/tags/block/bath_walls.json").read_text())["values"]


def holds_water(name):
    """Whether a block counts as the wall or floor of a bath in the game."""
    return name in WALL_TAG or name in (MOD + "vibra", MOD + "jet_nozzle", MOD + "bath_electrode") or name.endswith(("_planks", "_log", "terracotta"))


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


# What a shopkeeper of a town offers from the start: the trades of the first three levels in BantoTrades, as cost, goods, uses and experience.
SHOP_OFFERS = ((("minecraft:emerald", 1), (MOD + "bottled_milk", 1), 16, 2), (("minecraft:emerald", 1), (MOD + "onsen_manju", 3), 16, 2),
               (("minecraft:emerald", 1), (MOD + "steamed_egg", 3), 12, 5), (("minecraft:wheat", 20), ("minecraft:emerald", 1), 16, 10),
               (("minecraft:emerald", 1), (MOD + "steamed_vegetables", 3), 12, 10), (("minecraft:emerald", 1), (MOD + "steamed_pudding", 1), 12, 10))


def villager(x, y, z, job):
    def stack(item, count):
        return compound([named(TAG_STRING, "id", string(item)), named(TAG_INT, "count", struct.pack(">i", count))])

    keeper = job == MOD + "shopkeeper"
    data = compound([named(TAG_STRING, "type", string("minecraft:plains")), named(TAG_STRING, "profession", string(full(job))),
                     named(TAG_INT, "level", struct.pack(">i", 3 if keeper else 1))])
    entries = [named(TAG_STRING, "id", string("minecraft:villager")), named(TAG_COMPOUND, "VillagerData", data)]
    if keeper:
        offers = [compound([named(TAG_COMPOUND, "buy", stack(*cost)), named(TAG_COMPOUND, "sell", stack(*goods)),
                            named(TAG_INT, "maxUses", struct.pack(">i", uses)), named(TAG_INT, "xp", struct.pack(">i", xp)),
                            named(TAG_FLOAT, "priceMultiplier", struct.pack(">f", .05))]) for cost, goods, uses, xp in SHOP_OFFERS]
        recipes = named(TAG_LIST, "Recipes", bytes([TAG_COMPOUND]) + struct.pack(">i", len(offers)) + b"".join(offers))
        entries += [named(TAG_COMPOUND, "Offers", compound([recipes])), named(TAG_INT, "Xp", struct.pack(">i", 70))]
    nbt = compound(entries)
    return compound([named(TAG_LIST, "pos", bytes([6]) + struct.pack(">iddd", 3, x + 0.5, y, z + 0.5)),
                     named(TAG_LIST, "blockPos", int_list([x, y, z])), named(TAG_COMPOUND, "nbt", nbt)])


class Build:
    """One template under construction."""

    def __init__(self, name, w, h, d, seed=1):
        self.name, self.w, self.h, self.d = name, w, h, d
        self.cells, self.tags, self.people = {}, {}, []
        self.pools, self.targets = [], []
        self.fed = []
        self.resident_baths = {}
        self.rooms = 0
        self.private = []
        self.reports = []
        self.verges = {}
        # For every trough, the sides on which its water comes in and goes on.
        self.joints = {}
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

    def floor(self, x0, y, z0, x1, z1):
        """Boards over a storey, except where a stair hall has already been opened."""
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if (x, y, z) not in self.cells or y < 2 or self.cells[x, y, z][0].endswith("_log"):
                    self.put(x, y, z, FLOOR)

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

    def hang(self, x, y, z, paper=None):
        """A lamp lowered from the ceiling of a high hall, whose highest layer of air is y: on a chain, or straight from a beam that crosses there."""
        if self.name_at(x, y, z) == AIR:
            self.put(x, y, z, "chain", axis="y")
        self.lamp(x, y - 1, z, paper)

    def lamp(self, x, y, z, paper=None):
        """A light hung from the block above: a lantern, or a paper one in red or white."""
        paper = paper or self.paper
        if paper:
            self.put(x, y, z, MOD + paper + "_chochin", mount="ceiling", facing="north")
        else:
            self.put(x, y, z, "lantern", hanging=True)

    def leaf(self, x, y, z, facing, hinge, kind="shoji_door", open=False):
        """A sliding door on floor layer y - 1. It slides to its hinge side as seen by somebody looking the way it faces. Leaves side by side
        take turns in the two grooves they open into, as SlidingDoorBlock sets them."""
        rear = ((x + z) % 2 == 1) != (facing in ("south", "west"))
        for part, h in (("lower", y), ("upper", y + 1)):
            self.put(x, h, z, MOD + kind, half=part, facing=facing, hinge=hinge, open=open, powered=False, rear=rear)

    def curtain(self, x, y, z, kind, facing="north"):
        """The long noren in front of a changing room, two blocks high, hung from layer y."""
        for half, h in (("upper", y), ("lower", y - 1)):
            self.put(x, h, z, f"{MOD}long_{kind}noren", half=half, facing=facing)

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
        """A hanging board on a bracket beside a post, or a flat one on the wall behind it. These signs of the plain game stand only by what they name: a tub, the warm
        stones or a sauna. Curtains, fronts and the hot spring mark tell the rest."""
        assert text in SIGNS, (self.name, "a sign for something other than a bath", text)
        self.put(x, y, z, wood + ("_wall_sign" if wall else "_wall_hanging_sign"), facing=facing)
        self.tags[x, y, z] = text_tag(text)

    def report(self, start, end, y, facing, spring=0):
        """The analysis of a spring, as the law has every bath post it, on the wall behind the columns from start to end, from layer y up. The
        sheet is always the broad kind: four columns hold the large one two high, two the small one, for where there is no room. TownLine writes the figures of the spring the baths are given."""
        dx, dz = SIDES[RIGHT[OPPOSITE[facing]]]
        cells = [(x, z) for x in range(min(start[0], end[0]), max(start[0], end[0]) + 1) for z in range(min(start[1], end[1]), max(start[1], end[1]) + 1)]
        cells.sort(key=lambda c: c[0] * dx + c[1] * dz)
        height = {2: 1, 4: 2}[len(cells)]
        for row in range(height):
            for column, (x, z) in enumerate(cells):
                assert self.name_at(x, y + row, z) == AIR, (self.name, "no room for the analysis", (x, y + row, z), self.name_at(x, y + row, z))
                self.put(x, y + row, z, MOD + "notice_board", facing=facing, part=("left", "right")[column] if height == 1 else f"big_{row * 4 + column}")
        self.tags[cells[0][0], y, cells[0][1]] = compound([named(TAG_BYTE, "town_report", b"\1"), named(TAG_INT, "town_spring", struct.pack(">i", spring))])
        self.reports.append((cells, y, height, facing, spring))

    def person(self, x, y, z, job):
        self.people.append((x, y, z, job))

    def flume(self, x, y, z, facing, falls=0, slope=False, source=None, outlets=None, in_wall=False):
        """One piece of trough. falls has the sides opened by hand, as with the paddle, that water drops from: 1 front, 2 left, 4 right."""
        source = source or OPPOSITE[facing]
        outlets = outlets or {facing}
        if slope:
            self.put(x, y, z, MOD + "sloped_flume", facing=facing, open_front=True, open_back=True)
            entries = [named(TAG_BYTE, "Covered", b"\0")]
        else:
            wall = self.name_at(x, y, z) if in_wall else AIR
            left, right = OPPOSITE[RIGHT[facing]], RIGHT[facing]
            outputs = int(facing in outlets) + 2 * (left in outlets) + 4 * (right in outlets)
            self.put(x, y, z, MOD + "flume", facing=facing, branch=outputs, open_front=facing in outlets, open_back=source == OPPOSITE[facing],
                     incoming_left=left in outlets or source == left, incoming_right=right in outlets or source == right)
            entries = [named(TAG_INT, "ManualPorts", struct.pack(">i", falls))]
            if wall != AIR:
                assert wall in (NAMAKO, YAKISUGI, POST, MOD + "shikkui", "minecraft:blue_concrete"), (self.name, wall)
                self.cells[x, y, z][1]["framed"] = "true"
                entries.append(named(TAG_COMPOUND, "Lining", compound([named(TAG_STRING, "Name", string(wall))])))
        self.tags[x, y, z] = compound(entries)
        self.joints[x, y, z] = outlets | {source}, entries

    def edge(self, cell):
        """The side of the template a cell lies on."""
        x, z = cell
        return "north" if z == 0 else "south" if z == self.d - 1 else "west" if x == 0 else "east"

    def part_troughs(self):
        """Cut the joints between troughs that lie side by side without one leading into the other. They join by themselves otherwise, and the
        water would take the short cut. A spout beside a trough that is not its own is shut off in the same way."""
        for (x, y, z), (joints, entries) in self.joints.items():
            facing = self.cells[x, y, z][1]["facing"]
            cuts = 0
            for side, (dx, dz) in SIDES.items():
                beside = [self.name_at(x + dx, y + dy, z + dz) for dy in (-1, 0, 1)]
                if side not in joints and (any(name.endswith("flume") for name in beside)
                                           or beside[1] in (MOD + "bath_spout", MASU, LOG_SPOUT, ROCK_OUTLET)):
                    cuts |= 1 if side == facing else 8 if side == OPPOSITE[facing] else 4 if side == RIGHT[facing] else 2
            if cuts:
                self.tags[x, y, z] = compound(entries + [named(TAG_INT, "DisconnectedPorts", struct.pack(">i", cuts))])
                print(f"{self.name}: trough {x, y, z} parted from its neighbours ({cuts})")

    def masu(self, x, y, z, facing):
        """Set the box on the bath rim, with a low ledge on either side where the tiled wall meets it."""
        dx, dz = SIDES[facing]
        rx, rz = SIDES[RIGHT[facing]]
        lintel = self.name_at(x - dx, y + 1, z - dz) == AIR
        for side in (0, -1, 1):
            u, v = x + side * rx, z + side * rz
            if side and not self.name_at(u, y, v).endswith("mosaic_tile"):
                continue
            above = self.name_at(u, y + 1, v)
            if above.endswith("mosaic_tile"):
                if lintel:
                    self.put(u, y + 1, v, POST, axis="x" if rx else "z")
                else:
                    self.clear(u, y + 1, v)
            elif above != AIR:
                continue
            if side:
                sill = "hinoki_slab" if self.name_at(u, y - 1, v) == MOD + "hinoki_planks" else "polished_mikage_stone_slab"
                self.put(u, y, v, MOD + sill, type="bottom")
                if self.name_at(u - dx, y, v - dz) == NAMAKO:
                    self.put(u - dx, y, v - dz, POST, axis="x" if rx else "z")
        self.put(x, y, z, MASU, facing=facing)

    def water(self, paths, ends, lowest=None, posts=None, spring=0, mouths=None):
        """Lay the troughs from the inlet to every bath. Each path is a list of corner points; paths may share their beginning, and
        the branches then divide the water. ends gives the height of each last trough, which pours into its bath. Heights are worked out
        upstream from there: a slope or a short fall before more than eight level troughs, as the water needs. lowest maps cells to the least
        height that leaves room to pass beneath. posts can specify the columns to support. The first cell is the inlet of the spring.
        mouths replaces the last trough of each path with a back-fed outlet where specified."""
        lowest = lowest or {}
        mouths = mouths or [None] * len(paths)
        assert len(paths) == len(ends) == len(mouths)
        tips = {path[-1]: mouth for path, mouth in zip(paths, mouths) if mouth}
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

        def shut(c, y):
            """The cells over a trough that keep water from coming down to it from height y."""
            return [(c[0], h, c[1]) for h in range(level[c] + 1, y + 1) if self.name_at(c[0], h, c[1]) != AIR]

        def carry(c, y):
            """Lead the water on at this height round a corner, so that it comes down in a slope and not over a step of one block."""
            assert self.name_at(c[0], y, c[1]) == AIR, (self.name, "no room for a slope", c)
            level[c] = y
            if c in last:
                # The last trough pours from higher up instead.
                ahead = (2 * c[0] - parent[c][0], 2 * c[1] - parent[c][1])
                assert self.name_at(ahead[0], y, ahead[1]) == AIR, (self.name, "a spout walled in", c)
            for child in children.get(c, []):
                if child in slopes:
                    carry(child, y - 1)
                elif level[child] == y - 1:
                    if straight(child):
                        slopes.add(child)
                    else:
                        carry(child, y)
            run[c] = 1 + max([run[child] for child in children.get(c, []) if level[child] == y], default=0)

        def settle(c):
            if c in last:
                level[c], run[c] = last[c], 1
                return
            for child in children[c]:
                settle(child)
            y = max(level[child] + (run[child] >= 8 or run[child] >= 7 and straight(child)) for child in children[c])
            y = max(y, lowest.get(c, 0))
            level[c] = y
            for child in children[c]:
                if shut(child, y):
                    # Water cannot come down through a wall: it passes at this height and comes down behind it.
                    assert child not in last, (self.name, "a trough walled in", child)
                    slopes.discard(child)
                    level[child], run[child] = y, 1
                    for beyond in children[child]:
                        for cell in shut(beyond, y):
                            # A niche in the tiles, where the water comes out of the wall.
                            self.put(*cell, AIR)
                        if y == level[beyond] + 1 and straight(beyond):
                            slopes.add(beyond)
                        elif y == level[beyond] + 1:
                            carry(beyond, y)
                elif y == level[child] + 1 and straight(child):
                    slopes.add(child)
                elif y == level[child] + 1:
                    carry(child, y)
            run[c] = 1 + max([run[child] for child in children[c] if level[child] == y], default=0)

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
                    assert level[child] < level[c] - 1, (self.name, "a fall of one block", child)
                    assert child not in last, (self.name, "a fall onto the last trough", child)
                    out = way(c, child)
                    falls |= 1 if out == facing else 4 if out == RIGHT[facing] else 2
            if c in last:
                x, z = c
                if c in tips:
                    assert level[parent[c]] == level[c], (self.name, "outlet needs a level connection", c)
                    dx, dz = SIDES[facing]
                    assert all(self.name_at(x + dx, y, z + dz) == AIR for y in range(2, level[c] + 1)), (self.name, "blocked outlet", c)
                    if tips[c] == MASU:
                        self.masu(x, level[c], z, facing)
                    else:
                        self.put(x, level[c], z, tips[c], facing=facing)
                    continue
                if self.name_at(x, 1, z) == MOD + "bath_spout":
                    facing = self.cells[x, 1, z][1]["facing"]
                falls = 1
            source = way(c, parent[c]) if c in parent else self.edge(c)
            self.flume(c[0], level[c], c[1], facing, falls, c in slopes, source, {way(c, child) for child in below},
                       in_wall=not falls and any(child in tips for child in below))
        if posts is None:
            posts = [c for i, c in enumerate(order) if i % 5 == 2 or len(children.get(c, [])) > 1]
        for x, z in posts:
            top = level[x, z]
            if (x, z) in tips:
                continue
            column = range(2, top)
            if column and all((x, y, z) not in self.cells for y in column):
                flow = self.cells[x, top, z][1]["facing"]
                self.put(x, 1, z, STONE)
                for y in column:
                    part = "single" if len(column) == 1 else "base" if y == 2 else "top" if y == top - 1 else "middle"
                    self.put(x, y, z, MOD + "flume_support", part=part, axis="z" if SIDES[flow][1] else "x")
        x, z = root
        out = self.edge(root)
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
        self.fed.append((x, (y, z), spring))
        self.tags[x, y, z] = compound([named(TAG_BYTE, "town_flume", b"\1"), named(TAG_BYTE, "foot_bath", bytes([int(feet)])),
                                       named(TAG_INT, "town_spring", struct.pack(">i", spring))])
        # The heat exchanger under the spout; TownPiece chooses copper or magma for the water that reaches it.
        self.put(x, y - 1, z, "copper_block")
        self.tags[x, y - 1, z] = compound([named(TAG_BYTE, "town_heat", b"\1"), named(TAG_INT, "town_spring", struct.pack(">i", spring))])
        dx, dz = SIDES[facing]
        self.pools.append(((x + dx, y, z + dz), (x1 - x0 - 1) * (z1 - z0 - 1)))
        if vibra:
            # The whole tub bubbles, or its back half where jets blow in front: a unit reaches two and a half blocks.
            for pz in range(z0 + 2, z1 - 1, 2):
                if vibra == "back" and pz <= (z0 + z1) / 2:
                    continue
                self.put((x0 + x1) // 2, y - 1, pz, MOD + "vibra", enabled=True)
        if herbs:
            self.put(x1 - 1 if x < (x0 + x1) / 2 else x0 + 1, y, z0 + 1 if z == z1 else z1 - 1, MOD + "herb_bag")

    def jets(self, cells, y, facing):
        """Nozzles of a jet bath in the wall of a tub, blowing the way they face."""
        for x, z in cells:
            self.put(x, y, z, MOD + "jet_nozzle", facing=facing, enabled=True)

    def electric(self, inner, outer, z, y, material):
        """An electric bath in the front corner of a tub that lies along z: a short partition at x = inner sets it apart from the rest, a plate in
        it faces another in the tub's own side at x = outer, and a board on the partition gives the name of the bath, as it has to be shown."""
        step = 1 if outer > inner else -1
        for i, (pool, capacity) in enumerate(self.pools):
            (x, level, _), z1 = pool, z + 1
            if level == y and self.name_at(inner, y, z) == AIR and self.connected(pool, (inner, y, z)):
                self.pools[i] = (pool, capacity - 2)
                break
        else:
            raise AssertionError((self.name, "no tub for an electric bath", inner, z))
        self.put(inner, y, z1, material)
        for x, facing in ((inner, "east" if step > 0 else "west"), (outer, "west" if step > 0 else "east")):
            self.put(x, y, z, MOD + "bath_electrode", facing=facing, strength=2, powered=True)
        self.put(inner, y + 1, z, "spruce_sign", rotation=8)
        self.tags[inner, y + 1, z] = text_tag("電気風呂")

    def connected(self, start, goal):
        """Whether the water of a tub reaches from one cell to the other."""
        seen, queue = {start}, [start]
        while queue:
            x, y, z = queue.pop()
            for dx, dz in SIDES.values():
                p = (x + dx, y, z + dz)
                if p not in seen and p in self.cells and self.cells[p][0] == AIR:
                    seen.add(p)
                    queue.append(p)
        return goal in seen

    def yumomi(self, x, y, z, facing, boards=3):
        self.put(x, y, z, MOD + "yumomi_rack", facing=facing, boards=boards)

    def stone_bath(self, x, z, y, facing):
        """A stone bath with its feet at x, z, kept hot by magma under the floor."""
        dx, dz = SIDES[facing]
        for part, k in (("foot", 0), ("head", 1)):
            self.put(x + k * dx, y, z + k * dz, MOD + "stone_bath", facing=facing, part=part, warm=True)
        self.tags[x, y, z] = compound([named(6, "celsius", struct.pack(">d", 50))])
        self.put(x, y - 2, z, "magma_block")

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
        elif kind == "glazed":
            # Clear panes over a low panel, under a latticed transom where the storey is high.
            if v == 1:
                self.put(x, y, z, panel)
            elif v > 3:
                self.put(x, y, z, MOD + "lattice_window", facing=side)
            else:
                self.put(x, y, z, "glass_pane")
        elif kind == "veranda":
            # Glazed doors that slide to the posts, under a clear transom, with plaster above it, or a lattice in a high hall.
            if v < 3:
                if v == 1:
                    self.leaf(x, y, z, side, "right" if 2 * u <= width - 1 else "left", "sliding_door")
            elif v == 3:
                self.put(x, y, z, "glass_pane")
            elif height > 4:
                self.put(x, y, z, MOD + "lattice_window", facing=side)
            else:
                self.put(x, y, z, plaster)
        elif kind == "glass":
            self.put(x, y, z, panel if v == 1 else "glass_pane")
        elif kind == "high":
            # Above eye level, so that nobody looks in: two rows of panes in a high hall, one in a low one.
            self.put(x, y, z, "glass_pane" if v > (height - 2 if height > 3 else height - 1) else panel if v == 1 else plaster)
        elif kind == "bath":
            # Closed to the top, where one row of panes lets in daylight and nobody looks out or in.
            self.put(x, y, z, "glass_pane" if v == height else panel if v == 1 else plaster)
        elif kind == "noren":
            # The curtain hangs at a height to part with the hand; a taller opening is latticed above it.
            if v > 4:
                self.put(x, y, z, MOD + "lattice_window", facing=side)
            elif v == min(height, 4):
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
            length = x1 - x0 if along else z1 - z0
            # A whole course under each verge hides the ceiling and meets the gable even on a plain pitched roof.
            lower = y + self.rise(hip, gentle)[0]
            for end_cell, out in ((hip, -1), (length - hip, 1)):
                dx, dz = (out, 0) if along else (0, out)
                for a in range(hip + 1, span - hip):
                    x, z = (x0 + end_cell, z0 + a) if along else (x0 + a, z0 + end_cell)
                    self.verges[x, lower, z] = tile[0], x + dx, z + dz
                    if self.name_at(x, lower, z) in (AIR, tile[2]):
                        self.put(x, lower, z, tile[0])
            for end_cell in ((hip + 1), length - hip - 1):
                for a in range(0, span + 1):
                    d = min(a, span - a)
                    x, z = (x0 + end_cell, z0 + a) if along else (x0 + a, z0 + end_cell)
                    height, shape = self.rise(d, gentle)
                    upper = y + height
                    # So would a slab of a lower roof that runs through the gable: it becomes whole.
                    for h in range(lower, upper):
                        name, state = self.cells.get((x, h, z), (AIR, {}))
                        if name.endswith("_slab") and state.get("type") != "double":
                            self.cells[x, h, z] = (name, {**state, "type": "double"})
                    # A tile in the upper half of its cell would leave half a block open over the gable.
                    if d >= hip and shape == "top" and self.name_at(x, upper, z) == full(tile[2]):
                        self.put(x, upper, z, tile[2], type="double")
                    # In a low gable a lone dark post would look like a hole, so the whole of it is plaster.
                    post = d == middle and upper - lower > 3
                    for h in range(lower, upper):
                        if post or h == lower:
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

    def stairwell(self, x0, z0, y, rise):
        """A stair hall of five by five cells, open to the corridor on its north side: a flight two wide along the west wall up to a landing at the
        back, and another along the east wall up to the corridor of the next storey. Storeys on top of each other share the hall."""
        first = rise // 2 if rise % 2 == 0 else rise // 2 + 1
        start = z0 + 3 - first
        landing = y + first
        # The opening in the floor above, short of the row along the corridor.
        for x in range(x0, x0 + 5):
            for z in range(z0 + 1, z0 + 5):
                self.put(x, y + rise, z, AIR)
        for w in (0, 1):
            for i in range(first):
                self.put(x0 + w, y + 1 + i, start + i, "spruce_stairs", facing="south", half="bottom")
            for i in range(rise - first):
                self.put(x0 + 3 + w, landing + 1 + i, z0 + 2 - i, "spruce_stairs", facing="north", half="bottom")
        self.box(x0, landing, z0 + 3, x0 + 4, landing, z0 + 4, FLOOR)
        # The spine between the flights, and the space below the landing.
        self.box(x0 + 2, y + 1, z0 + 1, x0 + 2, y + rise, z0 + 1, POST, axis="y")
        self.box(x0 + 2, y + 1, z0 + 2, x0 + 2, y + rise, z0 + 2, MOD + "sugi_planks")
        self.lamp(x0 + 2, landing - 1, z0 + 3)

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
        # A crossing roof can absorb a verge only where it extends past the outer face.
        for (x, y, z), (material, outside_x, outside_z) in self.verges.items():
            if self.name_at(x, y, z) != material:
                assert any(self.name_at(outside_x, h, outside_z) in ROOF_BLOCKS for h in range(y + 1, self.h)), (self.name, "open gable foot", (x, y, z))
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
        self.look()
        self.posted()

    def posted(self):
        """Every spring that feeds a bath of the house has its analysis up, on a whole wall, where people can walk up and read it. On each side of a
        bath kept apart, and on each floor, there is one of its own."""
        used = {spring for _, _, spring in self.fed}
        assert used == {report[-1] for report in self.reports}, (self.name, "springs without an analysis", used, self.reports)
        if self.door is None or not used:
            return
        reached = self.walk((self.door, 2, 0))
        for cells, y, height, facing, _ in self.reports:
            (dx, dz), (bx, bz) = SIDES[facing], SIDES[OPPOSITE[facing]]
            for x, z in cells:
                for h in range(y, y + height):
                    assert self.name_at(x, h, z) == MOD + "notice_board", (self.name, "something stands in the analysis", (x, h, z))
                    name = self.name_at(x + bx, h, z + bz)
                    assert name.endswith(("_planks", "_log", "shikkui", "sandstone", "terracotta", "mosaic_tile", "yakisugi", "namako_wall")), \
                        (self.name, "no wall behind the analysis", (x + bx, h, z + bz), name)
            assert any((x + k * dx, h, z + k * dz) in reached for x, z in cells for k in range(4) for h in range(y - 2, y + 1)), (self.name, "nobody can read", cells)
        for name, rooms, baths in self.private:
            springs = {spring for x, z, spring, y in ((x, z, spring, y) for x, (y, z), spring in self.fed)
                       if any(x0 - 1 <= x <= x1 + 1 and z0 - 1 <= z <= z1 + 1 and abs(y + 1 - layer) <= 1 for x0, z0, x1, z1, layer in baths)}
            here = {spring for cells, y, _, _, spring in self.reports
                    if any(x0 <= cells[0][0] <= x1 and z0 <= cells[0][1] <= z1 and 0 <= y - layer <= 2 for x0, z0, x1, z1, layer in rooms)}
            assert springs and springs <= here, (self.name, name, "bathers find no analysis", springs, here)

    def seclude(self, name, rooms, baths):
        """Keep baths, given as boxes of floor cells x0, z0, x1, z1 with the layer a bather stands in, out of sight of everybody outside rooms, the
        boxes of the same kind that belong to that side behind its curtain."""
        self.private.append((name, rooms, baths))

    def look(self):
        """Nobody who walks about the inn, from the street and the lobby to every room and gallery, may see a bather on either side, and the two
        sides may not see each other. Everything that is not plainly solid counts as clear."""
        if not self.private:
            return
        clear = ("air", "pane", "lattice_window", "sliding_door", "noren", "fence", "chain", "lantern", "chochin", "flume_support", "leaves", "carpet",
                 "zabuton", "sign", "futon", "andon", "chabudai", "water", "bag", "basket", "tub", "mirror", "faucet", "stool", "chair", "azalea", "fern", "grass",
                 "boulder", "odoshi", "clock", "counter", "stove", "rack", "electrode", "steamer", "glass", "wall", "board", "masu", "log_spout", "outlet")
        # Half a block to a cell, so that the slabs and steps of the roofs hide what they hide in the game and no more.
        grid = np.zeros((2 * self.w, 2 * self.h, 2 * self.d), bool)
        for (x, y, z), (name, state) in self.cells.items():
            kind = name.split(":")[1]
            if kind.startswith("potted_") or kind.endswith(clear) and kind not in ("namako_wall",) or kind == "decorated_pot":
                continue
            low, high = (1, 2) if state.get("type") == "top" else (0, 1) if state.get("type") == "bottom" or kind.endswith(("stairs", "flume")) else (0, 2)
            grid[2 * x:2 * x + 2, 2 * y + low:2 * y + high, 2 * z:2 * z + 2] = True
            if kind.endswith("stairs"):
                dx, dz = SIDES[state["facing"]]
                xs = slice(2 * x + (dx > 0), 2 * x + 2 - (dx < 0))
                zs = slice(2 * z + (dz > 0), 2 * z + 2 - (dz < 0))
                grid[xs, 2 * y:2 * y + 2, zs] = True

        def inside(cell, boxes):
            return any(x0 <= cell[0] <= x1 and z0 <= cell[2] <= z1 and -2 < cell[1] - y < 5 for x0, z0, x1, z1, y in boxes)

        walked = self.walk((self.door, 2, 0))
        for name, rooms, baths in self.private:
            eyes = np.array([(x + .5, y + 1.62, z + .5) for x, y, z in walked if not inside((x, y, z), rooms)])
            bathers = np.array([(x + .5, y + up, z + .5) for x0, z0, x1, z1, y in baths for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)
                                for up in (.1, .9, 1.6) if not grid[2 * x + 1, int(2 * (y + up)), 2 * z + 1]])
            assert len(eyes) and len(bathers), (self.name, name, "nobody to look at")
            for bather in bathers:
                way = bather - eyes
                far = np.linalg.norm(way, axis=1)
                free = np.arange(len(eyes))
                for t in np.arange(.2, far.max(), .2):
                    free = free[far[free] > t]
                    at = ((eyes[free] + way[free] * (t / far[free])[:, None]) * 2).astype(int)
                    free = free[~grid[at[:, 0], at[:, 1], at[:, 2]]] if len(free) else free
                    reached = free[far[free] <= t + .2]
                    assert not len(reached), (self.name, name, "in sight", tuple(bather), "from", tuple(eyes[reached[0]]))
                    if not len(free):
                        break
        print(f"{self.name}: {[name for name, *_ in self.private]} out of sight of {len(walked)} places")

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
        solid = {c for c, (name, _) in self.cells.items() if name != AIR and not name.endswith(("water", "carpet", "lily_pad"))}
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
            if kind.startswith("potted_") or kind in ("flower_pot", "cake", "candle", "dressing_basket", "herb_bag", "stone_bath", "yumomi_rack", "sitting_bath", "bath_counter", "bath_stool",
                                                      "wooden_tub", "stone_lantern", "rest_chair", "futon", "andon", "chabudai", "red_wagasa",
                                                      "indigo_wagasa", "shoe_locker") or kind.endswith(("carpet", "zabuton", "_door", "fusuma")) and state.get("half") != "upper":
                assert below != AIR and not (below.endswith("_slab") and under.get("type") == "bottom"), (self.name, "nothing below", (x, y, z), kind)
            if kind.endswith("_wall_sign"):
                dx, dz = SIDES[OPPOSITE[state["facing"]]]
                assert self.name_at(x + dx, y, z + dz) != AIR, (self.name, "a sign without a wall", (x, y, z))
            if kind.endswith("wall_hanging_sign"):
                side = SIDES[RIGHT[state["facing"]]]
                assert any(self.name_at(x + k * side[0], y, z + k * side[1]) != AIR for k in (-1, 1)), (self.name, "a sign without a bracket", (x, y, z))

    def walk(self, start, levels=None, parents=None):
        open_to = ("air", "noren", "men_noren", "women_noren", "carpet", "duckboard", "short_grass", "fern", "_door", "_sign", "fusuma", "zabuton", "notice_board")

        def clear(x, y, z):
            return self.name_at(x, y, z).split(":")[1].endswith(open_to)

        from collections import deque
        seen, queue = {start: 0}, deque([start])
        while queue:
            x, y, z = queue.popleft()
            for dx, dz in SIDES.values():
                X, Z = x + dx, z + dz
                if not (0 <= X < self.w and 0 <= Z < self.d):
                    continue
                for Y in (y + 1, y, y - 1):
                    p = (X, Y, Z)
                    if levels is not None and Y not in levels:
                        continue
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
                    seen[p] = seen[x, y, z] + 1
                    if parents is not None:
                        parents[p] = (x, y, z)
                    queue.append(p)
        return seen

    def assign_residents(self):
        """Store local spawn and bath positions on each usable guest bed: one half of the guests of a floor bathes with the men, the other with the
        women, each with whichever is closer to the room as far as the numbers allow."""
        used = set()
        floors = {y: [] for y in self.resident_baths}
        for (x, y, z), (name, state) in list(self.cells.items()):
            if name != MOD + "futon" or state["part"] != "head" or y not in self.resident_baths:
                continue
            dx, dz = SIDES[state["facing"]]
            spawn = (x - 2 * dx, y, z - 2 * dz)
            assert spawn not in used and self.name_at(*spawn) == AIR, (self.name, "spawn", spawn)
            assert self.name_at(spawn[0], y + 1, spawn[2]) == AIR, (self.name, "headroom", spawn)
            used.add(spawn)
            self.targets.append(spawn)
            # Check the actual generated room/corridor on this storey, including
            # stepping up one block over the tub rim and back down into the basin.
            floors[y].append(((x, y, z), spawn, self.walk(spawn, (y, y + 1))))
        lengths = []
        guests = []
        for y, beds in floors.items():
            sides = self.resident_baths[y]
            assert set(sides) == set(SIDE_NAMES), (self.name, "a floor without a bath for each side", y)
            for bed in beds:
                for spots in sides.values():
                    assert all(spot in bed[2] for spot in spots), (self.name, "resident cannot bathe", bed[1])
            beds.sort(key=lambda bed: (bed[2][sides["men"][0]] - bed[2][sides["women"][0]], bed[0]))
            half = (len(beds) + 1) // 2
            floor = []
            for side, group in (("men", beds[:half]), ("women", beds[half:])):
                group.sort(key=lambda bed: (bed[2][sides[side][0]], bed[0]))
                for i, (pillow, spawn, reached) in enumerate(group):
                    # The spots are named from the farthest one inwards: whoever comes from far away gets one near the door.
                    bath = sides[side][(i - len(group)) % len(sides[side])]
                    # A villager plans no way of 48 blocks or more.
                    assert reached[bath] < 48, (self.name, "bath too far", spawn, bath, reached[bath])
                    assert spawn in self.walk(bath, (y, y + 1)), (self.name, "resident cannot return", bath, spawn)
                    lengths.append(reached[bath])
                    floor.append((i, side, y, pillow, spawn, bath))
            guests += floor
        # Choose nearby rooms first, spreading guests over the two sides, the floors and individual bathing spots.
        # Villager navigation cannot plan a whole trip down several storeys at once.
        parents = {}
        if guests:
            self.walk((self.door, 2, 0), parents=parents)
        for order, (_, _, _, pillow, spawn, bath) in enumerate(sorted(guests)):
            path = [spawn]
            while path[-1] in parents:
                path.append(parents[path[-1]])
            assert path[-1] == (self.door, 2, 0)
            route = [n for point in path[:-1:10] + path[-1:] for n in point]
            self.tags[pillow] = compound([named(TAG_LIST, "town_resident", int_list([*spawn, *bath, order])),
                                          named(TAG_LIST, "town_exit", int_list(route))])
        if used:
            print(f"{self.name}: {len(used)} guest places, paths {min(lengths)}–{max(lengths)} blocks")

    def join_noren(self):
        """The mark of a row of noren stands in its middle, or half on either side of the gap there, as NorenBlock.align puts it in the game."""
        for (x, y, z), (name, state) in self.cells.items():
            if not name.endswith("noren"):
                continue
            assert name not in (MOD + "men_noren", MOD + "women_noren"), (self.name, "changing rooms have long curtains", (x, y, z))
            dx, dz = SIDES[RIGHT[state["facing"]]]

            def count(sign):
                n = 0
                while self.cells.get((x + sign * dx * (n + 1), y, z + sign * dz * (n + 1)), (None, {}))[0] == name and \
                        self.cells[x + sign * dx * (n + 1), y, z + sign * dz * (n + 1)][1]["facing"] == state["facing"]:
                    n += 1
                return n

            left, right = count(1), count(-1)
            state["part"] = "whole" if left == right else "left" if right == left + 1 else "right" if left == right + 1 else "none"

    def light_up(self):
        """Leave no place under a roof, or on the ground inside the walls, dark enough for monsters to appear: where the lamps do not reach, which is
        mostly above the ceilings, stand lights that nobody sees. Light is taken to pass only what is plainly open, so the game shows no less of it."""
        glow = {"lantern": 15, "sea_lantern": 15, "shroomlight": 15, "red_chochin": 14, "white_chochin": 14, "stone_lantern": 14, "andon": 13}
        thin = ("air", "pane", "lattice_window", "noren", "chain", "lantern", "chochin", "carpet", "zabuton", "sign", "andon", "chabudai", "basket", "faucet",
                "stool", "chair", "fern", "grass", "light", "fence", "flower_pot", "support", "board")
        spaces = {(x, y, z) for x in range(self.w) for y in range(1, self.h) for z in range(self.d)}
        open_cells = {c for c in spaces if self.name_at(*c).split(":")[1].endswith(thin) and (c[1] > 1 or c in self.cells)}
        roofed = {}
        for x, y, z in self.cells:
            if (x, y, z) not in open_cells:
                roofed[x, z] = max(roofed.get((x, z), 0), y)

        def floor(x, y, z):
            if (x, y, z) not in self.cells:
                return y <= 1
            name, state = self.cells[x, y, z]
            if (x, y, z) in open_cells or name.endswith("leaves"):
                return False
            return not (name.endswith("_slab") and state.get("type") == "bottom" or name.endswith("stairs") and state.get("half") != "top")

        def spread(start, level):
            """The light that comes to every open cell from a source."""
            reached, edge = {start: level}, [start]
            while edge and level > 1:
                level -= 1
                ahead = []
                for x, y, z in edge:
                    for c in ((x + 1, y, z), (x - 1, y, z), (x, y + 1, z), (x, y - 1, z), (x, y, z + 1), (x, y, z - 1)):
                        if c in open_cells and c not in reached:
                            reached[c] = level
                            ahead.append(c)
                edge = ahead
            return reached

        lit = set()
        for c, (name, _) in self.cells.items():
            level = glow.get(name.split(":")[1])
            if level:
                lit.update(spread(c, level))
        dark = {(x, y, z) for x, y, z in open_cells - lit
                if floor(x, y - 1, z) and ((x, y + 1, z) in open_cells or self.name_at(x, y + 1, z).endswith(("_slab", "stairs")))
                and (y <= 3 or roofed.get((x, z), 0) > y)}
        count = 0
        while dark:
            first = min(dark)
            covered = roofed.get((first[0], first[2]), 0) > first[1]
            level = 15 if covered and first[1] > 3 else 9
            # Of the places it can be seen from, the one that serves most others, off the floor where there is room.
            near = [c for c, light in spread(first, level).items() if light >= 2 and self.name_at(*c) == AIR and c not in self.targets]
            assert near, (self.name, "no room for a light", first)
            near.sort(key=lambda c: (floor(c[0], c[1] - 1, c[2]), c))
            picks = near[::max(1, len(near) // 24)]
            best, serves = max(((c, dark & spread(c, level).keys()) for c in picks), key=lambda pick: len(pick[1]))
            self.put(*best, "light", level=level, waterlogged=False)
            dark -= serves
            dark.discard(best)
            count += 1
        print(f"{self.name}: {count} hidden lights")

    def save(self):
        self.assign_residents()
        self.join_noren()
        self.part_troughs()
        self.verify()
        if self.door is not None or self.pools:
            self.light_up()
        out = Structure(self.w, self.h, self.d)
        for (x, y, z), (name, state) in sorted(self.cells.items(), key=lambda c: (c[0][1], c[0][0], c[0][2])):
            out.block(x, y, z, name, **state)
        people = [villager(*p) for p in self.people]
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / (self.name + ".nbt")).write_bytes(out.encode(people, self.tags))
        PLACED[self.name] = self
        print(f"{self.name:18} {self.w:3} x {self.h:3} x {self.d:3}  door {self.door}  inlets {self.ports}  baths {[c for _, c in self.pools]}"
              f"{f'  rooms {self.rooms}' if self.rooms else ''}")


# --- inns ---------------------------------------------------------------------------------------------------------------------------------

def bedroom(b, x0, z0, x1, z1, y, corridor="south", door="east", seed=0):
    """A guest room: tatami, two beds with a clear aisle between their pillows,
    a low table with cushions and a chest with a plant by the window."""
    b.tatami(x0, y, z0, x1, y, z1, borderless=seed % 3 == 2)
    w = x1 - x0 + 1

    def at(u, v):
        """Cells counted from the wall across from the door, and from the corridor."""
        return (x0 + u - 1 if door == "east" else x1 - u + 1), (z1 - v + 1 if corridor == "south" else z0 + v - 1)

    for u in (1, 3):
        for v, part in ((1, "head"), (2, "foot")):
            x, z = at(u, v)
            b.put(x, y + 1, z, MOD + "futon", part=part, facing=corridor, occupied=False)
    x, z = at(1, 5)
    b.put(x, y + 1, z, "barrel", facing="up")
    b.put(x, y + 2, z, ("potted_bamboo", "potted_azalea_bush", "potted_cherry_sapling")[seed % 3])
    x, z = at(w - 2, 4)
    b.table(x, y + 1, z, seed)
    x, z = at(3, 5)
    b.put(x, y + 1, z, MOD + "andon")
    if w > 8:
        for u in (3, 4):
            x, z = at(u, 5)
            b.put(x, y + 1, z, MOD + "rest_chair", facing=corridor)
        x, z = at(5, 1)
        b.put(x, y + 1, z, "decorated_pot", facing=OPPOSITE[corridor])
        x, z = at(6, 1)
        b.put(x, y + 1, z, MOD + "andon")
    b.rooms += 1


def lounge(b, x0, z0, y, height, seed):
    """A sitting place at a window of the front, open to the corridor."""
    b.box(x0, y, z0, x0 + 4, y, z0 + 4, MOD + "sugi_planks")
    for x in (x0, x0 + 1, x0 + 3, x0 + 4):
        b.put(x, y + 1, z0 + 1, MOD + "rest_chair", facing="north")
    b.put(x0 + 2, y + 1, z0 + 1, "barrel", facing="up")
    b.put(x0 + 2, y + 2, z0 + 1, ("potted_cherry_sapling", "potted_bamboo", "potted_flowering_azalea_bush")[seed % 3])
    b.box(x0, y + 1, z0 + 4, x0, y + 2, z0 + 4, "bookshelf")
    b.put(x0 + 4, y + 1, z0 + 4, MOD + "andon")
    b.lamp(x0 + 2, y + height, z0 + 2)


def guest_bath(b, a, wall, y, kind, row, height, plaster, door):
    """The bath of a guest floor for men or for women, in a slot that starts at x = a, with its curtain at the west or east end named by door. Each has a row of lockers behind the curtain, whose back hides the bath, and a sliding door at the far end of it. The tub of three cells by two
    uses the walls of the house for two of its sides, and a low rim to step over for the others."""
    into = 1 if row else -1
    side, back = ("north", "south") if row else ("south", "north")

    def at(u, v):
        """Cells counted from the end with the door, and from the corridor."""
        return (a + 5 - u if door == "east" else a + 1 + u), wall + into * v

    def column(u, v, y0, y1, block, **state):
        x, z = at(u, v)
        b.box(x, y + y0, z, x, y + y1, z, block, **state)

    for u in range(5):
        column(u, 0, 1, height, plaster)
    for u in (0, 1):
        column(u, 0, 1, 2, AIR)
        x, z = at(u, 0)
        b.curtain(x, y + 3, z, kind + "_", side)
    for u in range(5):
        column(u, 2, 1, height, MOD + "sugi_planks")
    for u in (1, 2, 3):
        for h in (1, 2):
            x, z = at(u, 2)
            b.locker(x, y + h, z, side)
    # A door under a solid lintel: over a mere curtain the steam would spread along the corridor, whose ceiling is as low as this one.
    x, z = at(4, 2)
    b.leaf(x, y + 1, z, back, "right" if (door == "east") == (back == "south") else "left", "sliding_door")
    b.report(at(3, 1), at(4, 1), y + 2, back)
    # The tub: keep the timbers of the house where it leans on them, but close the lowest course so that it holds water.
    (xa, za), (xb, zb) = at(-1, 3), at(3, 6)
    house = {(x, h, zb): b.cells[x, h, zb] for x in range(min(xa, xb), max(xa, xb) + 1) for h in (y, y + 1)}
    spout = at(3, 5)
    b.pool(min(xa, xb), min(za, zb), max(xa, xb), max(za, zb), y + 1, spout, material=MOD + "hinoki_planks")
    b.tags[spout[0], y + 1, spout[1]] = compound([named(TAG_BYTE, key, bytes([1])) for key in ("town_flume", "guest_bath")])
    for (x, h, z), (name, state) in house.items():
        b.put(x, h, z, *([name] if holds_water(name) else [BEAM]), **(state if holds_water(name) else {}))
    x, z = at(4, 5)
    washing_place(b, x, z, back, side, y + 1)
    for u, v in ((2, 1), (2, 4)):
        x, z = at(u, v)
        b.lamp(x, y + height, z)
    spots = [(at(u, v)[0], y + 1, at(u, v)[1]) for u in (0, 1, 2) for v in (5, 4)]
    b.resident_baths.setdefault(y + 1, {})[kind] = spots
    x, z = at(4, 3)
    b.targets.append((x, y + 1, z))
    (z0, z1), (tub, end) = sorted((wall + into, wall + 5 * into)), sorted((wall + 3 * into, wall + 5 * into))
    b.seclude(f"{kind} {y}", [(a + 1, z0, a + 5, z1, y + 1)], [(a + 1, tub, a + 5, end, y + 1)])


def guest_floor(b, x0, z0, slots, y, plaster, front, back, seed, height=3, rise=0):
    """One floor of an inn: rooms on both sides of a corridor three wide. front and back name what each six-block slot holds, from the west:
    room, suite (two slots; the second one is named suite too), men and women (their baths, side by side), stairs, lounge, void (open to the floor below), passage (through to the back),
    dining or shop (furnished by the caller), hall (no wall to the corridor) or none (left to the caller). rise is that of the stairs from here."""
    x1 = x0 + 6 * slots
    single = ("hall", "dining", "void")
    for row, kinds, wall, near, far in ((0, front, z0 + 6, z0 + 1, z0 + 5), (1, back, z0 + 10, z0 + 11, z0 + 15)):
        second = False
        for i, kind in enumerate(kinds):
            a = x0 + 6 * i
            second = kind == "suite" and i > 0 and kinds[i - 1] == "suite" and not second
            if i and not second and not (kind == kinds[i - 1] and kind in single) and "none" not in (kind, kinds[i - 1]):
                b.box(a, y + 1, near, a, y + height, far, plaster)
                b.box(a, y + 1, wall, a, y + height, wall, POST, axis="y")
            facing = "north" if row else "south"
            if kind in ("room", "suite", "dining", "shop"):
                b.box(a + (kind != kinds[i - 1] or not second and kind != "dining" or i == 0), y + 1, wall, a + 5, y + height, wall, plaster)
            if kind in ("room", "dining") or second:
                # A pair of painted doors under a latticed transom, sliding apart.
                for x, hinge in ((a + 4, "west"), (a + 5, "east")):
                    b.leaf(x, y + 1, wall, facing, "left" if (hinge == "west") == (facing == "north") else "right", "pine_fusuma" if (seed + i) % 3 == 0 else "fusuma")
                    b.put(x, y + 3, wall, MOD + "lattice_window", facing=facing)
            if kind == "room" or second:
                bedroom(b, a - 5 if second else a + 1, near, a + 5, far, y, facing, "east", seed + i + 3 * row)
                b.targets.append((a + 4, y + 1, near + 2))
            elif kind == "stairs":
                if rise:
                    b.stairwell(a + 1, near, y, rise)
                b.targets.append((a + 3, y + 1, near))
            elif kind == "lounge":
                lounge(b, a + 1, near, y, height, seed + i)
                b.targets.append((a + 3, y + 1, near + 3))
            elif kind == "void":
                b.clear_box(a + (kinds[i - 1] != "void"), y, near, a + 5, y, far)
                b.box(a + 1, y + 1, wall, a + 5, y + 1, wall, "dark_oak_fence")
                b.box(a, y + 1, wall, a, y + height, wall, POST, axis="y")
            elif kind == "passage":
                b.lamp(a + 3, y + height, near + 1)
            elif kind == "shop":
                b.box(a + 1, y + 1, wall, a + 5, y + 3, wall, AIR)
                b.box(a + 1, y + 3, wall, a + 5, y + 3, wall, MOD + "noren", facing="north")
    # Last, because the tubs lean on the walls between the slots.
    for row, kinds, wall in ((0, front, z0 + 6), (1, back, z0 + 10)):
        for i, kind in enumerate(kinds):
            if kind in SIDE_NAMES:
                # The curtains hang next to the stairs or to each other.
                east = "stairs" in kinds[i + 1:i + 2] or kind == "men" and "stairs" not in kinds[i - 1:i]
                guest_bath(b, x0 + 6 * i, wall, y, kind, row, height, plaster, "east" if east else "west")
    for x in range(x0 + 3, x1, 6):
        b.lamp(x, y + height, z0 + 8)


def runner(b, x0, x1, y, z, color):
    """A carpet along the middle of a corridor, with a plant at each end under the window."""
    for x in range(x0, x1 + 1):
        if (x, y + 1, z) not in b.cells:
            b.put(x, y + 1, z, color + "_carpet")
    for x in (x0, x1):
        b.put(x, y + 1, z, "potted_bamboo")


# What the two bays of a slot look like from outside, by what lies behind them.
FRONTS = {"room": ("veranda", "shoji"), "suite": ("veranda", "veranda"), "lounge": ("glazed", "glazed"), "void": ("glazed", "glazed")}
BACKS = {"room": ("glazed", "window"), "suite": ("glazed", "glazed"), "stairs": ("glazed", "glazed"), "dining": ("glazed", "glazed"),
         "men": ("bath", "bath"), "women": ("bath", "bath"), "passage": ("open", "open"), "shop": ("plaster", "plaster"), "hall": ("glazed", "glazed")}


def inn_front(b, x0, z0, slots, y):
    """An upper front: sliding screens behind a railed gallery whose posts carry the next floor."""
    x1 = x0 + 6 * slots
    b.railing(x0, z0, x1, z0, y, "north", 1)
    for x in range(x0, x1 + 1, 6):
        b.box(x, y + 1, z0 - 1, x, y + STOREY, z0 - 1, POST, axis="y")
    b.box(x0, y + STOREY + 1, z0 - 1, x1, y + STOREY + 1, z0 - 1, "stripped_dark_oak_log", axis="x")
    for x in range(x0 + 3, x1, 6):
        b.lamp(x, y + STOREY, z0 - 1)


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
            lowest = next((h for h in range(y, b.h) if (x, h, z) in before), b.h)
            added = max((h for h in range(y, b.h) if b.cells.get((x, h, z)) != before.get((x, h, z))), default=-1)
            # A roof that only passes high overhead does not meet this one: both stay whole.
            if keep(x, z) and lowest > added + 1:
                continue
            if not keep(x, z) or old > -1 and old >= new:
                for h in range(y, b.h):
                    if (x, h, z) in before:
                        b.cells[x, h, z] = before[x, h, z]
                    else:
                        b.clear(x, h, z)
            elif old > -1 and (x, old + 1, z) in b.cells:
                # Where the new roof leaves the old one, half a block would stay open between them.
                name, state = b.cells.get((x, old, z), (AIR, {}))
                if name.endswith("_slab") and state.get("type") == "bottom":
                    b.cells[x, old, z] = (name, {**state, "type": "double"})
                elif name.endswith("roof_tile_stairs") and state.get("half") == "bottom":
                    b.cells[x, old, z] = (name.replace("_tile_stairs", "_tiles"), {})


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


def dining(b, x0, x1, z0, height, y=1):
    """A dining hall: low tables in two rows on borderless mats, the cushions along the walls."""
    b.tatami(x0, y, z0, x1, y, z0 + 4, borderless=True)
    for x in range(x0 + 1, x1 - 1, 2):
        b.table(x, y + 1, z0 + 1, x, ("north",))
        b.table(x, y + 1, z0 + 3, x + 1, ("south",))
    for x in range(x0 + 2, x1, 6):
        b.hang(x, y + height, z0 + 2)
    b.targets.append((x1 - 1, y + 1, z0 + 2))


def stall(b, x0, z0, y=1):
    """A shop of five by five cells: bottled milk and steamed food over the counter, with the steamer and the stores behind it."""
    b.box(x0, y, z0, x0 + 4, y, z0 + 4, "spruce_planks")
    b.put(x0 + 2, y + 1, z0 + 1, MOD + "shop_counter", facing="north")
    b.put(x0 + 1, y + 1, z0 + 1, BEAM)
    b.put(x0 + 1, y + 2, z0 + 1, MOD + "wooden_tub")
    b.put(x0 + 3, y + 1, z0 + 1, BEAM)
    b.put(x0 + 3, y + 2, z0 + 1, "potted_cherry_sapling")
    b.box(x0 + 1, y + 1, z0 + 4, x0 + 3, y + 2, z0 + 4, "chiseled_bookshelf", facing="north")
    b.put(x0 + 4, y + 1, z0 + 4, "barrel", facing="north")
    b.put(x0 + 4, y + 2, z0 + 4, "barrel", facing="north")
    b.put(x0, y + 1, z0 + 4, "magma_block")
    b.put(x0, y + 2, z0 + 4, MOD + "food_steamer", facing="north")
    b.person(x0 + 2, y + 1, z0 + 2, MOD + "shopkeeper")
    b.targets.append((x0, y + 1, z0))


def lobby(b, x0, x1, cx, z0, height, open_to=0):
    """The entrance hall over the whole front, high under its beams: stone at the door where the shoes stay, tatami to sit on at both ends, seats and
    plants between. Up to open_to cells from its middle there is no ceiling."""
    for x in range(x0 + 6, x1, 6):
        if abs(x - cx) > open_to:
            b.box(x, 1 + height, z0 + 1, x, 1 + height, z0 + 9, "stripped_dark_oak_log", axis="z")
    b.box(cx - 4, 1, z0, cx + 4, 1, z0 + 3, STONE)
    b.box(cx - 4, 1, z0 + 4, cx + 4, 1, z0 + 9, MOD + "sugi_planks")
    for z in (z0 + 1, z0 + 2, z0 + 3):
        b.locker(cx - 4, 2, z, "east", "shoe_locker")
        b.locker(cx + 4, 2, z, "west", "shoe_locker")
    for a, c in ((x0 + 1, cx - 5), (cx + 5, x1 - 1)):
        b.tatami(a, 1, z0 + 1, c, 1, z0 + 5)
        for x in range(a + 1, c, 4):
            b.table(x, 2, z0 + 2, x)
            b.table(x, 2, z0 + 4, x + 1)
        for x in range(a + 2, c + 1, 6):
            if abs(x - cx) > open_to:
                b.hang(x, 1 + height, z0 + 3)
        out = a if a < cx else c
        b.put(out, 2, z0 + 8, "decorated_pot", facing="north")
    for x in () if open_to else (cx - 3, cx + 3):
        b.hang(x, 1 + height, z0 + 3)
    b.targets += [(x0 + 4, 2, z0 + 7), (x1 - 4, 2, z0 + 7), (cx, 2, z0 + 3)]


def porch(b, cx, z0, tile, plaster, half=4):
    """A gabled porch over the door."""
    b.box(cx - half + 1, 1, 0, cx + half - 1, 1, z0 - 1, STONE)
    for x in (cx - half, cx + half):
        b.put(x, 1, 1, STONE)
        b.box(x, 2, 1, x, HALL + 1, 1, POST, axis="y")
        b.box(x, HALL + 2, 1, x, HALL + 2, z0 - 1, "stripped_dark_oak_log", axis="z")
    b.box(cx - half, HALL + 2, 1, cx + half, HALL + 2, 1, "stripped_dark_oak_log", axis="x")
    b.hang(cx, HALL + 1, 1, "red")
    b.roof(cx - half - 2, 0, cx + half + 2, z0 - 2, HALL + 3, tile, "z", hip=0, gentle=8, plaster=plaster)


def inn_body(b, x0, z0, slots, floors, plaster, tile, seed, front, back, carpet):
    """The walls, floors and rooms of an inn. front(f) and back(f) give what the slots of floor f hold. Returns the layer above the last storey."""
    x1, z1 = x0 + 6 * slots, z0 + 16
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    posts = list(range(0, 6 * slots + 1, 3))
    # The corridor has a window at each end.
    side = ([0, 3, 6, 10, 13, 16], ["glazed", "plaster", "glazed", "plaster", "glazed"])
    y = 1
    for f in range(floors):
        height = STOREY if f else HALL
        b.floor(x0, y, z0, x1, z1)
        if f:
            north = [bay for kind in reversed(front(f)) for bay in reversed(FRONTS[kind])]
        else:
            middle = {slots - 1, slots}
            north = ["noren" if i in middle else "koshi" if i % 4 == 0 else "glazed" for i in range(2 * slots)]
        south = [bay for kind in back(f) for bay in BACKS[kind]]
        b.storey(x0, z0, x1, z1, y, {"north": (posts, north), "south": (posts, south), "east": side, "west": side}, height=height, plaster=plaster)
        if f:
            inn_front(b, x0, z0, slots, y)
            b.skirt(x0, z0, x1, z1, y, tile, ("east", "west", "south"), 1)
        guest_floor(b, x0, z0, slots, y, plaster, front(f), back(f), seed + f, height, height + 1 if f < floors - 1 else 0)
        if f:
            runner(b, x0 + 1, x1 - 1, y, z0 + 8, carpet)
        y += height + 1
    return y


def inn_roof(b, x0, z0, slots, top, plaster, tile, lookout):
    x1, z1 = x0 + 6 * slots, z0 + 16
    b.ceiling(x0, z0, x1, z1, top)
    b.rafters(x0, z0 - 1, x1, z1, top, "north")
    b.rafters(x0, z0, x1, z1, top, "south")
    ridge = b.roof(x0 - 2, z0 - 3, x1 + 2, z1 + 3, top + 1, tile, "x", hip=4, gentle=6, plaster=plaster)
    for x in (x0 + 6, x1 - 6) if slots > 4 else ((x0 + x1) // 2,):
        dormer(b, x, z0 - 2, z0 + 7, top + 2, 4, tile, plaster)
    if lookout:
        lookout_room(b, (x0 + x1) // 2, z0 + 8, ridge, tile, plaster)


def big_inn(name, slots, floors, plaster, tile, lookout, carpet, seed):
    """A great timber inn: a lobby and dining hall below, and storey upon storey of rooms along a corridor, behind galleries hung with lamps. A stair
    hall, or two in a long one, joins all storeys. On each guest floor men and women have a bath of their own at the back, away from the galleries, and a
    large inn also has a place to sit."""
    x0, z0 = 3, 5
    x1, z1 = x0 + 6 * slots, z0 + 16
    cx = (x0 + x1) // 2
    b = Build(name, x1 + 4, HALL + 2 + (floors - 1) * (STOREY + 1) + 22, z1 + 4, seed)
    b.paper = "white"
    if slots == 4:
        ground, upper = ["dining", "dining", "stairs", "room"], ["room", "men", "stairs", "women"]
    else:
        ground = ["stairs", "dining", "dining", "stairs", "shop", "room"][:slots]
        upper = ["stairs", "room", "men", "stairs", "women", "room"][:slots]
    top = inn_body(b, x0, z0, slots, floors, plaster, tile, seed,
                   lambda f: ["lounge" if slots > 5 and i == slots // 2 else "room" for i in range(slots)] if f else ["hall"] * slots,
                   lambda f: upper if f else ground, carpet)
    lobby(b, x0, x1, cx, z0, HALL)
    # The desk stands before the back wall, with a clock behind it.
    b.box(cx - 2, 2, z0 + 8, cx + 2, 2, z0 + 8, BEAM)
    b.put(cx, 2, z0 + 8, MOD + "bath_counter", facing="north")
    b.put(cx - 2, 3, z0 + 8, "potted_flowering_azalea_bush")
    b.put(cx + 2, 3, z0 + 8, "potted_cherry_sapling")
    b.person(cx, 2, z0 + 9, MOD + "banto")
    first = ground.index("dining")
    dining(b, x0 + 6 * first + 1, x0 + 6 * first + 11, z0 + 11, HALL)
    if "shop" in ground:
        stall(b, x0 + 6 * ground.index("shop") + 1, z0 + 11)
    # Pent roof along the whole front and a gabled porch over the door.
    b.skirt(x0, z0, x1, z0, HALL + 2, tile, ("north",), 1)
    porch(b, cx, z0, tile, plaster)
    inn_roof(b, x0, z0, slots, top, plaster, tile, lookout)
    b.garden(0, z0 - 2, cx - 7, z0 - 2, 0.9)
    b.garden(cx + 7, z0 - 2, b.w - 1, z0 - 2, 0.9)
    b.garden(0, z0 - 1, 1, z1 + 2, 0.5)
    b.garden(b.w - 2, z0 - 1, b.w - 1, z1 + 2, 0.5)
    for x in (cx - 6, cx + 6):
        b.put(x, 1, 1, STONE)
        b.put(x, 2, 1, MOD + "stone_lantern")
    b.door = cx
    b.save()


def garden_inn(name, plaster, tile, seed):
    """A two-storey inn wrapped round a garden to look at from the rooms. Its baths lie on the far side of the house, for men and for women apart: a
    changing room behind a screen, a high bath hall with a hinoki tub of herbs and a cold plunge, and a walled yard with a bath among rocks under the
    open sky, which the ridge of the bath hall hides from the rooms upstairs."""
    slots = 5
    x0, z0 = 6, 15
    x1, z1 = x0 + 6 * slots, z0 + 16
    wx0, wz0 = x1 - 12, 3
    cx = wx0 + 6
    b = Build(name, x1 + 4, HALL + STOREY + 20, z1 + 17, seed)
    b.paper = "white"
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(wx0 - 1, 1, wz0 - 1, x1 + 1, 1, z0, BASE)
    posts = list(range(0, 31, 3))
    side = ([0, 3, 6, 10, 13, 16], ["glazed", "plaster", "glazed", "plaster", "glazed"])
    upper = HALL + 2
    top = upper + STOREY + 1
    for f, y, height in ((0, 1, HALL), (1, upper, STOREY)):
        b.floor(x0, y, z0, x1, z1)
        b.box(wx0, y, wz0, x1, y, z0, FLOOR)
        # Paper windows light the stair hall, from where clear ones would look down into the yard of the women's bath.
        south = (["glazed", "window"] * 2 + ["bath"] * 4 if f else ["plaster"] * 8) + ["window"] * 2
        # The first four bays, from the east, stand behind the wing. The changing rooms have no window to look in by.
        b.storey(x0, z0, x1, z1, y, {"north": (posts, ["plaster", "open", "open", "plaster"] + ["veranda", "shoji"] * 3), "south": (posts, south),
                                    "east": side, "west": side if f else (side[0], side[1][:-1] + ["bath"])}, height=height, plaster=plaster)
        front = ["veranda", "shoji", "shoji", "veranda"] if f else ["glazed", "noren", "noren", "glazed"]
        b.storey(wx0, wz0, x1, z0, y, {"north": ([0, 3, 6, 9, 12], front), "east": ([0, 3, 6, 9, 12], ["glazed", "window", "window", "glazed"]),
                                      "west": ([0, 3, 6, 9, 12], ["veranda", "shoji", "shoji", "veranda"]),
                                      "south": ([0, 3, 6, 9, 12], ["plaster", "open", "open", "plaster"])}, height=height, plaster=plaster)
        if f:
            guest_floor(b, x0, z0, slots, y, plaster, ["room"] * 3 + ["none"] * 2, ["room", "room", "men", "women", "stairs"], seed, height)
            b.box(wx0, y + 1, z0 + 1, wx0, y + height, z0 + 6, plaster)
            runner(b, x0 + 1, x1 - 1, y, z0 + 8, "red")
            # Two suites over the lobby, on either side of a passage to the front gallery.
            for a, c, door in ((wx0 + 1, cx - 2, cx - 1), (cx + 2, x1 - 1, cx + 1)):
                b.box(door, y + 1, wz0 + 1, door, y + height, z0 + 6, plaster)
                b.leaf(door, y + 1, wz0 + 9, "east", "left", "fusuma")
                b.box(a, y + 1, wz0 + 6, c, y + height, wz0 + 6, plaster)
                b.box(a, y + 1, z0 + 6, c, y + height, z0 + 6, plaster)
                bedroom(b, a, wz0 + 7, c, z0 + 5, y, "south", "east" if door > c else "west", seed + a)
                bedroom(b, a, wz0 + 1, c, wz0 + 5, y, "south", "east" if door > c else "west", seed + c)
                b.leaf(door, y + 1, wz0 + 3, "east", "left", "pine_fusuma")
                b.targets += [((a + c) // 2, y + 1, wz0 + 9), ((a + c) // 2, y + 1, wz0 + 3)]
            b.lamp(cx, y + height, wz0 + 6)
        else:
            guest_floor(b, x0, z0, slots, y, plaster, ["hall"] * 3 + ["none"] * 2, ["none"] * 4 + ["stairs"], seed, height, height + 1)
    # Galleries: along the garden, and across the street front of the wing.
    b.railing(x0, z0, wx0 - 1, z0, upper, "north", 1)
    b.railing(wx0, wz0, wx0, z0 - 2, upper, "west", 1)
    b.clear(wx0 - 1, upper + 1, z0 - 1)
    b.railing(wx0, wz0, x1, wz0, upper, "north", 1)
    b.box(x0, 1, z0 - 1, wx0 - 1, 1, z0 - 1, FLOOR)
    for y, height in ((1, HALL), (upper, STOREY)):
        for x in range(x0, wx0 - 1, 6):
            b.box(x, y + 1, z0 - 1, x, y + height, z0 - 1, POST, axis="y")
        for z in range(wz0 + 1, z0 - 1, 5):
            b.box(wx0 - 1, y + 1, z, wx0 - 1, y + height, z, POST, axis="y")
        for x in (wx0, x1):
            b.box(x, y + 1, wz0 - 1, x, y + height, wz0 - 1, POST, axis="y")
        for x in range(x0 + 3, wx0 - 1, 6):
            b.lamp(x, y + height, z0 - 1)
        for x in (cx - 3, cx + 3):
            b.lamp(x, y + height, wz0 - 1)
        b.box(x0, y + height + 1, z0 - 1, wx0 - 1, y + height + 1, z0 - 1, BEAM)
    b.box(wx0 - 1, top, wz0 - 1, wx0 - 1, top, z0 - 1, BEAM)
    b.box(wx0 - 1, top, wz0 - 1, x1, top, wz0 - 1, BEAM)
    # Lobby in the wing under its beams, dining hall towards the garden.
    b.box(cx - 3, 1, wz0, cx + 3, 1, wz0 + 2, STONE)
    b.box(cx - 1, 2, wz0 + 8, cx + 1, 2, wz0 + 8, BEAM)
    b.put(cx, 2, wz0 + 8, MOD + "bath_counter", facing="north")
    b.put(cx + 1, 3, wz0 + 8, "potted_flowering_azalea_bush")
    b.person(cx, 2, wz0 + 9, MOD + "banto")
    for z in (wz0 + 3, wz0 + 9):
        b.box(wx0 + 1, HALL + 1, z, x1 - 1, HALL + 1, z, "stripped_dark_oak_log", axis="x")
    for x in (cx - 4, cx + 4):
        b.hang(x, HALL + 1, wz0 + 6)
    b.hang(cx, HALL + 1, wz0 + 5)
    b.hang(cx, HALL + 1, z0 + 3)
    b.tatami(x0 + 1, 1, z0 + 1, x0 + 17, 1, z0 + 5)
    for x in range(x0 + 3, x0 + 16, 2):
        b.table(x, 2, z0 + 3, x, ("north", "south"))
    for z in (wz0 + 1, wz0 + 2):
        b.locker(cx - 3, 2, z, "east", "shoe_locker")
        b.locker(cx + 3, 2, z, "west", "shoe_locker")
    for x in range(x0 + 6, wx0, 6):
        b.box(x, HALL + 1, z0 + 1, x, HALL + 1, z0 + 9, "stripped_dark_oak_log", axis="z")
    for x in range(x0 + 3, x0 + 17, 6):
        b.hang(x, HALL + 1, z0 + 3)
    # The way out to the garden.
    b.clear_box(x0 + 10, 2, z0, x0 + 11, 3, z0)
    b.targets += [(x0 + 10, 2, z0 - 1), (cx, 2, wz0 + 4), (x0 + 5, 2, z0 + 5)]
    b.ceiling(x0, z0, x1, z1, top)
    b.ceiling(wx0, wz0, x1, z0, top)
    b.rafters(wx0, wz0 - 1, x1, z0, top, "north")
    b.skirt(wx0, wz0 - 1, x1, wz0 - 1, upper, tile, ("north",), 1)
    b.roof(x0 - 2, z0 - 3, x1 + 2, z1 + 3, top + 1, tile, "x", hip=4, gentle=6, plaster=plaster)
    crossing_roof(b, wx0 - 2, wz0 - 3, x1 + 2, z0 + 11, top + 1, tile, "z", hip=3, gentle=6, plaster=plaster)
    garden_baths(b, x0, x0 + 24, z0 + 10, z1, plaster, tile)
    view_garden(b, wx0, z0, tile)
    b.box(cx - 3, 1, 0, cx + 3, 1, wz0 - 1, STONE)
    b.garden(0, 0, wx0 - 2, z0 - 2, 0.5)
    b.garden(0, z0 - 1, 3, b.d - 1, 0.5)
    b.garden(4, z1 + 2, x0 - 2, b.d - 1, 0.5)
    b.garden(x0 + 26, z1 + 2, b.w - 1, b.d - 1, 0.5)
    b.door = cx
    b.save()


def garden_baths(b, x0, x1, wall, house, plaster, tile):
    """The baths of the garden inn between x0 and x1. wall is the row between the corridor and the changing rooms, house the back wall of the inn, which
    parts the changing rooms from the bath hall behind it."""
    mid = (x0 + x1) // 2
    hall, back = house + 8, house + 16
    ceiling = HALL + 1
    b.box(x0, 2, wall, x1, ceiling, wall, plaster)
    for x in range(x0, x1 + 1, 6):
        b.box(x, 2, wall, x, ceiling, wall, POST, axis="y")
    b.box(x1, 2, wall + 1, x1, ceiling, house - 1, plaster)
    b.box(x0 - 1, 1, house + 1, x1 + 1, 1, hall + 1, BASE)
    b.box(x0, 0, house, x1, 0, hall, "stone_bricks")
    # The bath hall: closed towards the sides, glazed towards the yard, under a low roof of its own.
    looks = {"height": HALL, "plaster": plaster, "panel": NAMAKO}
    b.wall(x0, house, x1, hall, "west", 1, [0, 4, 8], ["bath", "bath"], **looks)
    b.wall(x0, house, x1, hall, "east", 1, [0, 4, 8], ["bath", "bath"], **looks)
    b.wall(x0, house, x1, hall, "south", 1, list(range(0, 25, 3)), ["glazed"] * 8, **looks)
    b.box(mid, 2, wall + 1, mid, ceiling, hall, plaster)
    b.ceiling(x0, house + 1, x1, hall, ceiling + 1)
    b.box(x0, 2, house, x1, ceiling, house, MOD + "sugi_planks")
    b.box(x0, 2, house, x1, 3, house, MOD + "mosaic_tile")
    for x in range(x0, x1 + 1, 6):
        b.box(x, 2, house, x, ceiling, house, POST, axis="y")
    for kind, sgn, tiles, mosaic in (("men", -1, "hexagon_tile", "mosaic_tile"), ("women", 1, "rose_hexagon_tile", "rose_mosaic_tile")):
        tiles, mosaic = MOD + tiles, MOD + mosaic
        inward = "east" if sgn < 0 else "west"

        def X(u):
            """Cells counted outward from the wall between the two sides."""
            return mid + sgn * u

        def span(a, c):
            return sorted((X(a), X(c)))

        # The curtain, and behind it a screen that is open at its far end.
        b.box(X(2), 2, wall, X(3), 3, wall, AIR)
        for u in (2, 3):
            b.curtain(X(u), 4, wall, kind + "_")
        b.box(X(1), 1, wall + 1, X(11), 1, house - 1, MOD + "hinoki_planks")
        b.box(X(1), 2, wall + 2, X(6), 5, wall + 2, MOD + "sugi_planks")
        b.report((X(2), wall + 3), (X(5), wall + 3), 3, "south")
        for u in range(8, 12):
            b.locker(X(u), 2, wall + 1, "south")
            b.locker(X(u), 3, wall + 1, "south")
        for u in range(6, 9):
            b.put(X(u), 2, house - 1, "barrel", facing="north")
            b.put(X(u), 3, house - 1, MOD + "dressing_basket", facing="north")
        for u in (8, 9):
            b.put(X(u), 2, wall + 3, "spruce_slab", type="bottom")
        for z in (wall + 3, wall + 4):
            b.put(X(11), 2, z, MOD + "rest_chair", facing=inward)
        for u, z in ((3, wall + 4), (8, wall + 3)):
            b.hang(X(u), ceiling, z)
        # Glazed doors to the bath hall, out of the line of the curtain.
        b.box(X(1), 2, house, X(5), 3, house, mosaic)
        b.box(X(7), 2, house, X(11), 3, house, mosaic)
        for u in (2, 3):
            b.leaf(X(u), 2, house, "south", "left" if (u == 3) == (sgn > 0) else "right", "sliding_door")
            b.put(X(u), 4, house, MOD + "noren", facing="north")
        b.box(X(1), 1, house + 1, X(11), 1, hall - 1, tiles)
        lo, hi = span(1, 6)
        b.pool(lo, hall - 4, hi, hall, 1, (X(4), hall), MOD + "hinoki_planks", MOD + "green_mosaic_tile", herbs=True)
        lo, hi = span(8, 11)
        b.box(lo, 1, hall - 4, hi, 1, hall - 1, MOD + "mikage_bath_rim")
        b.box(lo + 1, 1, hall - 3, hi - 1, 1, hall - 2, "water")
        for u in (5, 7, 9):
            washing_place(b, X(u), house + 1, "north", "south")
        for u, text in ((3, "薬草湯"), (9, "水風呂")):
            b.sign(X(u), 4, hall - 1, "north", text, "spruce", wall=True)
        for u in (3, 8):
            b.hang(X(u), ceiling, house + 4)
        # The yard: a door from the hall, the bath among rocks and a corner to cool down in, within a fence.
        b.leaf(X(7), 2, hall, "south", "left" if sgn > 0 else "right", "sliding_door")
        b.box(X(1), 1, hall + 1, X(11), 1, hall + 1, BASE)
        b.box(X(10), 1, hall + 2, X(11), 1, hall + 4, BASE)
        lo, hi = span(1, 9)
        b.pool(lo, hall + 2, hi, back - 1, 1, (X(5), hall + 2), MOD + "natural_stone_bath_rim", MOD + "river_stones")
        for u, z, h in ((1, back - 1, 3), (1, back - 2, 2), (2, back - 1, 2), (9, back - 1, 2), (8, back - 1, 2), (9, back - 2, 2), (5, back - 1, 2), (9, hall + 2, 2)):
            b.box(X(u), 2, z, X(u), h, z, MOD + "bath_boulder", facing=b.rng.choice(list(SIDES)))
        for u in (3, 7):
            b.put(X(u), 0, back - 3, "sea_lantern")
        for z in (hall + 2, hall + 3):
            b.put(X(11), 2, z, MOD + "rest_chair", facing=inward)
        b.put(X(11), 1, back - 1, STONE)
        b.put(X(11), 2, back - 1, MOD + "stone_lantern")
        b.garden(*(v for pair in zip(span(10, 11), (hall + 5, back - 1)) for v in pair), 0.9)
        for u in range(1, 13):
            b.put(X(u), 1, back, "stone_bricks")
            b.box(X(u), 2, back, X(u), 5, back, "bamboo_block" if u % 4 == 0 else YAKISUGI, **({"axis": "y"} if u % 4 == 0 else {}))
            b.put(X(u), 6, back, tile[2], type="bottom")
        for z in range(hall + 1, back):
            b.put(X(12), 1, z, "stone_bricks")
            b.box(X(12), 2, z, X(12), 5, z, "bamboo_block" if (back - z) % 4 == 0 else YAKISUGI, **({"axis": "y"} if (back - z) % 4 == 0 else {}))
            b.put(X(12), 6, z, tile[2], type="bottom")
        b.targets += [(X(4), 2, wall + 4), (X(5), 2, house + 3), (X(7), 2, hall - 2), (X(8), 2, hall + 1), (X(10), 2, hall + 4)]
        near, far = span(1, 11)
        b.seclude(kind, [(near, wall, far, back - 1, 2)], [(near, wall + 3, far, back - 1, 2)])
    # The partition carries the line to the hall, where it drops to a matching pair of troughs at the foot of the wall.
    b.box(mid, 1, hall + 1, mid, 1, back, "stone_bricks")
    b.box(mid, 2, hall + 1, mid, 5, back, MOD + "sugi_planks")
    b.box(mid, 6, hall + 1, mid, 6, back, tile[2], type="bottom")
    b.clear(mid - 1, 6, back)
    b.clear(mid, 5, back - 1)
    b.box(mid - 1, 4, hall + 2, mid + 1, 4, back - 1, BEAM)
    ways, lowest = [], {(mid, back): 5}
    for side in (-1, 1):
        x = mid + side
        b.box(x, 2, hall + 2, x, 3, hall + 2, MOD + "sugi_planks")
        lowest[x, hall + 2] = 4
        for u, z in ((4, hall), (5, hall + 2)):
            ways.append([(mid - 1, back), (mid, back), (mid, hall + 2), (x, hall + 2), (x, hall + 1), (mid + side * u, hall + 1), (mid + side * u, z)])
    b.water(ways, [2] * 4, lowest, posts=[], mouths=[MASU, ROCK_OUTLET] * 2)
    b.roof(x0 - 2, house + 1, x1 + 2, house + 11, HALL + 3, tile, "x", hip=3, gentle=10, plaster=plaster)


def view_garden(b, wx0, z0, tile):
    """The garden before the rooms: a pond with a deer scarer, stepping stones, clipped trees and lanterns, behind a fence along the street."""
    b.box(4, 1, z0 - 4, wx0 - 2, 1, z0 - 2, BASE)
    middle, wide = (10, 6), (5.2, 3.2)
    for x in range(3, 18):
        for z in range(2, 11):
            d = ((x - middle[0]) / wide[0]) ** 2 + ((z - middle[1]) / wide[1]) ** 2 + .16 * math.sin(x * 1.7 + z)
            if d < .75:
                b.put(x, 0, z, "clay")
                b.put(x, 1, z, "water")
            elif d < 1.45:
                b.put(x, 0, z, "stone_bricks")
                b.put(x, 1, z, MOD + "river_stones")
                if d > 1.0 and b.rng.random() < .3:
                    b.put(x, 2, z, MOD + "bath_boulder", facing=b.rng.choice(list(SIDES)))
    for x, z in ((8, 6), (12, 5), (11, 7)):
        if b.name_at(x, 1, z) == "minecraft:water":
            b.put(x, 2, z, "lily_pad")
    # The deer scarer stands on the rim and dips towards the water beside it.
    edge = max(x for x in range(3, 18) if b.name_at(x, 1, 6) == "minecraft:water") + 1
    b.put(edge, 1, 6, MOD + "shishi_odoshi", facing="west")
    b.put(edge, 0, 6, "stone_bricks")
    b.clear(edge, 2, 6)
    for x, z in ((16, 10), (17, 9), (18, 8), (18, 6), (19, 4)):
        b.put(x, 1, z, STONE)
    for x, z in ((3, 12), (17, 3), (20, 9)):
        b.put(x, 1, z, STONE)
        b.put(x, 2, z, MOD + "stone_lantern")
    # Trees kept low, so that they do not reach the galleries.
    for x, z, h in ((5, 3, 4), (20, 3, 5), (4, 10, 3)):
        b.put(x, 1, z, "moss_block")
        b.box(x, 2, z, x, h, z, "spruce_log", axis="y")
        for y, reach in ((h, 1), (h + 1, 1)):
            for dx in range(-reach, reach + 1):
                for dz in range(-reach, reach + 1):
                    if abs(dx) + abs(dz) <= (2 if y == h else 1):
                        b.soft(x + dx, y, z + dz, "spruce_leaves", persistent=True)
    for x in (7, 9):
        b.put(x, 2, z0 - 3, MOD + "rest_chair", facing="north")
    for x in range(3, wx0 - 1):
        b.put(x, 1, 1, "stone_bricks")
        b.box(x, 2, 1, x, 3, 1, "bamboo_block" if x % 4 == 3 else YAKISUGI, **({"axis": "y"} if x % 4 == 3 else {}))
        b.put(x, 4, 1, tile[2], type="bottom")
    b.targets += [(12, 2, z0 - 3), (16, 2, 10)]


def inn_flumes(b, cx, back, near, far, approach):
    """Descend outside the hall, with a timber frame around each inlet to screen the bathers from the garden."""
    row = back + 3
    paths, lowest = [], {}
    posts = [(cx, b.d - 1), (cx, row)]
    for side in (-1, 1):
        offset, height = approach
        lowest[cx + side * offset, row] = height
        for start, end, height in ((0, near, 5), (near, far, 4)):
            x = cx + side * end
            assert b.name_at(x, 2, back) != POST, (b.name, "trough cuts a pillar", x, back)
            paths.append([(cx, b.d - 1), (cx, row), (x, row), (x, back - 1)])
            for i in range(height - 2):
                lowest[x, row - i] = height - i
            if end == near:
                b.clear(x, 3, back)
            for post in (x - 1, x + 1):
                b.box(post, 2, back + 1, post, height - 1, back + 2, POST, axis="y")
            b.box(x - 1, height, back + 1, x + 1, height, back + 1, POST, axis="x")
            b.put(x, 1, row - 1, BASE)
            spans = math.ceil((end - start) / 4)
            posts.extend((cx + side * (start + round(i * (end - start) / spans)), row) for i in range(1, spans + 1))
    level = b.water(paths, [2] * 4, lowest, posts, mouths=[MASU] * 4)
    for path in paths:
        x, z = path[-1]
        assert level[x, back] == level[x, z] == 2 and b.name_at(x, 2, z) == MASU, (b.name, "misaligned box", x, z)
    for x, z in posts:
        assert b.name_at(x, level[x, z] - 1, z) == MOD + "flume_support", (b.name, "unsupported trough", x, z)


def palace_inn():
    """The greatest inn of a town: six storeys with a stair hall at either end, a lobby open to the storey above, dining halls and a shop, suites at
    the top, and behind a garden court a bathhouse of its own, reached dry-shod through a glazed passage."""
    slots, floors = 7, 6
    x0, z0 = 3, 5
    x1, z1 = x0 + 6 * slots, z0 + 16
    cx = (x0 + x1) // 2
    front, back = z1 + 4, z1 + 24
    half = 16
    plaster, tile = SHIKKUI, KAWARA
    b = Build("inn_palace", x1 + 4, HALL + 2 + (floors - 1) * (STOREY + 1) + 22, back + 5, 10)
    b.paper = "white"

    def fronts(f):
        if f == 0:
            return ["hall"] * 7
        if f == 1:
            return ["room"] * 2 + ["void"] * 3 + ["room"] * 2
        return ["suite", "suite", "room", "lounge", "room", "suite", "suite"] if f == floors - 1 else ["room"] * 3 + ["lounge"] + ["room"] * 3

    def backs(f):
        if f == 0:
            return ["stairs", "dining", "dining", "passage", "shop", "room", "stairs"]
        return ["stairs", *(["suite", "suite", "men", "room", "women"] if f == floors - 1 else ["room", "men", "room", "women", "room"]), "stairs"]

    top = inn_body(b, x0, z0, slots, floors, plaster, tile, 10, fronts, backs, "red")
    lobby(b, x0, x1, cx, z0, HALL, 8)
    for x in range(cx - 8, cx + 9):
        for z in range(z0 + 1, z0 + 6):
            b.clear(x, HALL + 2, z)
    # Great lamps hang down through the open storey.
    for x in (cx - 6, cx, cx + 6):
        b.box(x, HALL + 1, z0 + 3, x, HALL + STOREY + 2, z0 + 3, "chain", axis="y")
        b.lamp(x, HALL, z0 + 3, "red")
    # The way from the door through the lobby to the baths stays open; the desk stands to its left.
    desk = cx - 8
    b.box(desk - 2, 2, z0 + 8, desk + 2, 2, z0 + 8, BEAM)
    b.put(desk, 2, z0 + 8, MOD + "bath_counter", facing="north")
    b.put(desk - 2, 3, z0 + 8, "potted_flowering_azalea_bush")
    b.put(desk + 2, 3, z0 + 8, "potted_cherry_sapling")
    b.person(desk, 2, z0 + 9, MOD + "banto")
    dining(b, x0 + 7, x0 + 17, z0 + 11, HALL)
    stall(b, x0 + 25, z0 + 11)
    b.skirt(x0, z0, x1, z0, HALL + 2, tile, ("north",), 1)
    porch(b, cx, z0, tile, plaster, 5)
    inn_roof(b, x0, z0, slots, top, plaster, tile, True)
    for x in (x0 + 6, x1 - 6):
        b.mark(x, top - 2, z0 - 2, "north", False)
    # The passage across the court.
    b.box(cx, 2, z1, cx, 4, z1, AIR)
    b.put(cx, 5, z1, BEAM)
    b.box(cx - 3, 1, z1 + 1, cx + 3, 1, front - 1, FLOOR)
    for x in (cx - 3, cx + 3):
        b.box(x, 2, z1 + 1, x, 2, front - 1, YAKISUGI)
        b.box(x, 3, z1 + 1, x, 4, front - 1, "glass_pane")
        b.box(x, 5, z1 + 1, x, 5, front - 1, "stripped_dark_oak_log", axis="z")
    b.box(cx - 2, 5, z1 + 1, cx + 2, 5, front - 1, BEAM)
    b.lamp(cx, 4, z1 + 2)
    # The bathhouse.
    a, c = cx - half, cx + half
    b.box(a - 1, 1, front - 1, c + 1, 1, back + 1, BASE)
    b.box(a, 0, front, c, 0, back, "stone_bricks")
    b.box(a, 1, front, c, 1, back, FLOOR)
    b.box(cx - 3, 1, front - 1, cx + 3, 1, front - 1, FLOOR)
    side = ["glazed", "plaster", "high", "high", "high"]
    b.storey(a, front, c, back, 1, {"north": ([0, 4, 8, 13, 19, 24, 28, 32], ["high", "high", "glazed", "open", "glazed", "high", "high"]),
                                    "south": ([0, 4, 8, 13, 16, 19, 24, 28, 32], ["high"] * 8), "west": ([0, 4, 8, 12, 16, 20], side),
                                    "east": ([0, 4, 8, 12, 16, 20], side[::-1])}, height=HALL, plaster=plaster, panel=NAMAKO)
    top = HALL + 1
    b.box(cx, 2, front + 4, cx, top, back - 1, plaster)
    b.box(a + 1, 2, front + 4, c - 1, top, front + 4, "dark_oak_planks")
    b.hang(cx, top, front + 2, "red")
    for x in (a + 3, c - 7):
        b.tatami(x - 2, 1, front + 1, x + 6, 1, front + 3)
        for dx in (0, 4):
            b.table(x + dx, 2, front + 2, x + dx)
        b.hang(x + 2, top, front + 2)
    for sgn, curtain, tiles, mosaic in ((-1, "men_", "hexagon_tile", "mosaic_tile"), (1, "women_", "rose_hexagon_tile", "rose_mosaic_tile")):
        tiles, mosaic = MOD + tiles, MOD + mosaic
        inward = "east" if sgn < 0 else "west"

        def X(u):
            """Cells counted outward from the wall between the two sides."""
            return cx + sgn * u

        for u in (3, 4):
            b.box(X(u), 2, front + 4, X(u), 3, front + 4, AIR)
            b.curtain(X(u), 4, front + 4, curtain)
        b.box(X(1), 1, front + 5, X(15), 1, front + 8, MOD + "hinoki_planks")
        # A screen behind the curtain, open at its far end.
        b.box(X(1), 2, front + 6, X(5), 5, front + 6, MOD + "sugi_planks")
        b.report((X(1), front + 7), (X(4), front + 7), 3, "south")
        for u in range(7, 15):
            shelf = u < 10
            b.put(X(u), 2, front + 5, "barrel", facing="south") if shelf else b.locker(X(u), 2, front + 5, "south")
            b.put(X(u), 3, front + 5, MOD + "dressing_basket", facing="south") if shelf else b.locker(X(u), 3, front + 5, "south")
        for u in range(9, 13):
            b.put(X(u), 2, front + 7, "spruce_slab", type="bottom")
        for z in (front + 7, front + 8):
            b.put(X(15), 2, z, MOD + "rest_chair", facing=inward)
        b.box(X(1), 2, front + 9, X(15), top, front + 9, MOD + "sugi_planks")
        b.box(X(1), 2, front + 9, X(15), 3, front + 9, mosaic)
        for u in (2, 3):
            b.leaf(X(u), 2, front + 9, "south", "left" if (u == 3) == (sgn > 0) else "right", "sliding_door")
            b.put(X(u), 4, front + 9, MOD + "noren", facing="north")
        for u in range(6, 14):
            b.box(X(u), 4, front + 9, X(u), top - 1, front + 9, "glass_pane")
        b.box(X(1), 1, front + 10, X(15), 1, back - 1, tiles)
        b.box(X(1), 2, back - 1, X(15), 3, back - 1, mosaic)
        for p, q, spout, material, kind in ((1, 7, 4, MOD + "hinoki_planks", {"floor": MOD + "green_mosaic_tile"}),
                                            (7, 11, 9, MOD + "mosaic_tile", {"floor": MOD + "aqua_hexagon_tile", "vibra": "back"})):
            lo, hi = sorted((X(p), X(q)))
            b.pool(lo, back - 6, hi, back - 1, 1, (X(spout), back - 1), material, **kind)
        b.jets([(X(8), back - 6), (X(10), back - 6)], 1, "south")
        b.electric(X(5), X(7), back - 5, 1, MOD + "hinoki_planks")
        b.yumomi(X(1), 2, back - 4, "west" if sgn < 0 else "east")
        lo, hi = sorted((X(12), X(15)))
        b.box(lo, 1, back - 4, hi, 1, back - 1, MOD + "mikage_bath_rim")
        b.box(lo + 1, 1, back - 3, hi - 1, 1, back - 2, "water")
        for u, text in ((1, "檜の湯"), (7, "泡の湯"), (12, "水風呂")):
            b.box(X(u), 2, back - 1, X(u), top, back - 1, POST, axis="y")
            b.sign(X(u), 4, back - 2, "north", text, "spruce", wall=True)
        for u in range(5, 15, 2):
            washing_place(b, X(u), front + 10, "north", "south")
        for u in (4, 11):
            for z in (front + 7, front + 12, back - 3):
                b.hang(X(u), top, z)
        near, far = sorted((X(1), X(15)))
        b.seclude(curtain[:-1], [(near, front + 5, far, back - 1, 2)], [(near, front + 10, far, back - 1, 2)])
        b.targets += [(X(10), 2, front + 12), (X(4), 2, back - 6), (X(12), 2, back - 5), (X(13), 2, front + 8), (X(12), 2, front + 1)]
    b.ceiling(a, front, c, back, HALL + 2)
    b.box(cx - 3, 6, z1 + 1, cx + 3, 6, front - 3, tile[0])
    b.roof(a - 2, front - 2, c + 2, back + 2, HALL + 3, tile, "x", hip=4, gentle=12, plaster=plaster)
    b.box(cx - 3, 6, front - 2, cx + 3, 6, front - 1, tile[0])
    for x in (cx - 10, cx + 10):
        steam_vent(b, x - 3, front + 8, x + 3, front + 12, tile, plaster)
    inn_flumes(b, cx, back, 4, 9, (5, 5))
    # Gardens: the court on both sides of the passage and a strip round the house.
    b.garden(a - 1, z1 + 2, cx - 4, front - 2, 0.9)
    b.garden(cx + 4, z1 + 2, c + 1, front - 2, 0.9)
    for x in (cx - 8, cx + 8):
        b.put(x, 1, z1 + 2, STONE)
        b.put(x, 2, z1 + 2, MOD + "stone_lantern")
    b.garden(0, z0 - 2, cx - 8, z0 - 2, 0.9)
    b.garden(cx + 8, z0 - 2, b.w - 1, z0 - 2, 0.9)
    b.garden(0, z0 - 1, 1, z1 + 2, 0.5)
    b.garden(b.w - 2, z0 - 1, b.w - 1, z1 + 2, 0.5)
    b.garden(2, z1 + 2, a - 2, back + 2, 0.6)
    b.garden(c + 2, z1 + 2, b.w - 3, back + 2, 0.6)
    for x in (cx - 7, cx + 7):
        b.put(x, 1, 1, STONE)
        b.put(x, 2, 1, MOD + "stone_lantern")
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


def washing_place(b, x, z, back, inward, y=2):
    """A tap under a mirror on the wall, with a stool before it. back is the way to the wall."""
    b.put(x, y, z, MOD + "wash_faucet", facing=inward, open=False)
    b.put(x, y + 1, z, MOD + "wash_mirror", facing=inward)
    dx, dz = SIDES[inward]
    b.put(x + dx, y, z + dz, MOD + "bath_stool", facing=back)


def public_flumes(b, cx, wall, start, end, single=None):
    """The first spring divides in sight of the bathers. The second has a separate pair of hinoki boxes."""
    back, row = b.d - 1, wall + 3
    low = b.water([[(cx, back), (cx, wall + 1), (cx + side * 2, wall + 1), (cx + side * 2, wall - 1)] for side in (-1, 1)],
                  [2, 2], spring=1, mouths=[MASU] * 2)
    paths, mouths = [], []
    for side in (-1, 1):
        x = cx + side * ((start + end) // 2)
        for u in range(start - 1, end + 2):
            b.put(cx + side * u, 4, wall - 1, POST, axis="x")
            if start <= u <= end:
                b.clear(cx + side * u, 3, wall - 1)
        for u in (start, end):
            paths.append([(cx + 2, back), (cx + 2, row), (x, row), (x, wall - 1), (cx + side * u, wall - 1)])
            mouths.append(None)
        if single:
            paths.append([(cx + 2, back), (cx + 2, row), (cx + side * single, row), (cx + side * single, wall - 1)])
            mouths.append(ROCK_OUTLET)
    b.water(paths, [2] * len(paths), {(cx, row): low[cx, row] + 2}, mouths=mouths)


def public_bath(name, tile, plaster, seed):
    """A neighbourhood bathhouse (sotoyu) for two springs: under one great gable a hall to rest in with a milk stall, and for men on one side and
    women on the other a tub for each spring, one with an electric bath in its corner, a tub of bubbles and jets, a tub of herbs, a cold plunge
    and two rows of washing places."""
    half = 19
    cx = 23
    x0, x1, z0, z1 = cx - half, cx + half, 5, 35
    b = Build(name, 47, 26 + HALL, 40, seed)
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(x0, 0, z0, x1, 0, z1, "stone_bricks")
    b.box(x0, 1, z0, x1, 1, z1, FLOOR)
    # From the front: the hall, the changing room and the bath, whose windows are high.
    side = ["glazed", "plaster", "high", "high", "plaster", "high", "high", "plaster", "high", "high"]
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 6, 9, 12, 17, 21, 26, 29, 32, 35, 38],
                                          ["glazed", "koshi", "glazed", "plaster", "koshi", "open", "koshi", "plaster", "glazed", "koshi", "glazed"]),
                                "east": (list(range(0, 31, 3)), side[::-1]), "west": (list(range(0, 31, 3)), side),
                                "south": ([0, 5, 10, 14, 19, 24, 28, 33, 38], ["high"] * 8)}, height=HALL, plaster=plaster, panel=NAMAKO)
    top = HALL + 1
    for x in range(cx - 1, cx + 2):
        b.box(x, 5, z0, x, top, z0, MOD + "lattice_window", facing="north")
        b.put(x, 4, z0, MOD + "noren", facing="north")
    # The hall: the bath tender's desk opposite the door, mats to rest on along the windows, and milk to drink after the bath.
    b.box(cx - 6, 1, z0, cx + 6, 1, z0 + 6, STONE)
    b.box(cx, 2, z0 + 7, cx, top, z1 - 1, plaster)
    b.box(x0 + 1, 2, z0 + 7, x1 - 1, top, z0 + 7, "dark_oak_planks")
    b.box(cx - 1, 2, z0 + 5, cx + 1, 2, z0 + 5, BEAM)
    b.put(cx, 2, z0 + 5, MOD + "bath_counter", facing="north")
    b.person(cx, 2, z0 + 6, MOD + "banto")
    b.put(cx, 4, z0 + 6, MOD + "bath_clock", facing="north")
    b.hang(cx, top, z0 + 2, "red")
    for x in (cx - 13, cx + 13):
        b.tatami(x - 5, 1, z0 + 1, x + 5, 1, z0 + 4)
        for dx in (-3, 1):
            b.table(x + dx, 2, z0 + 2, x + dx, tuple(SIDES))
        for dx in (-3, 3):
            b.hang(x + dx, top, z0 + 3)
    for x in range(x0 + 2, x0 + 6):
        b.put(x, 2, z0 + 6, MOD + "rest_chair", facing="north")
    for u in (4, 5, 6):
        b.locker(cx - u, 2, z0 + 1, "south", "shoe_locker")
        b.locker(cx + u, 2, z0 + 1, "south", "shoe_locker")
    b.put(x1 - 4, 2, z0 + 5, MOD + "shop_counter", facing="north")
    b.put(x1 - 5, 2, z0 + 5, BEAM)
    b.put(x1 - 5, 3, z0 + 5, "potted_bamboo")
    b.put(x1 - 3, 2, z0 + 5, BEAM)
    b.put(x1 - 3, 3, z0 + 5, MOD + "wooden_tub")
    b.box(x1 - 1, 2, z0 + 6, x1 - 1, 3, z0 + 6, "barrel", facing="north")
    b.person(x1 - 4, 2, z0 + 6, MOD + "shopkeeper")
    b.targets.append((x0 + 3, 2, z0 + 5))
    for sgn, curtain, floor, mosaic in ((-1, "men_", "hexagon_tile", "mosaic_tile"), (1, "women_", "rose_hexagon_tile", "rose_mosaic_tile")):
        floor, mosaic = MOD + floor, MOD + mosaic
        outward, inward = ("west", "east") if sgn < 0 else ("east", "west")

        def X(u):
            """Cells counted outward from the wall between the two sides."""
            return cx + sgn * u

        def tub(a, c, spout, material, **kind):
            lo, hi = sorted((X(a), X(c)))
            b.pool(lo, z1 - 8, hi, z1 - 1, 1, (X(spout), z1 - 1), material, **kind)

        for u in (4, 5):
            b.box(X(u), 2, z0 + 7, X(u), 3, z0 + 7, AIR)
            b.curtain(X(u), 4, z0 + 7, curtain)
        # Changing room with lockers, baskets on shelves, benches and a chair or two.
        b.box(X(1), 1, z0 + 8, X(18), 1, z0 + 12, MOD + "hinoki_planks")
        for spring, u in ((0, 8), (1, 13)):
            b.report((X(u), z0 + 8), (X(u + 3), z0 + 8), 4, "south", spring)
        for u in range(13, 18):
            b.locker(X(u), 2, z0 + 8, "south")
            b.locker(X(u), 3, z0 + 8, "south")
        for u in range(8, 13):
            b.put(X(u), 2, z0 + 8, "barrel", facing="south")
            b.put(X(u), 3, z0 + 8, MOD + "dressing_basket", facing="south")
        for u in (*range(9, 12), *range(13, 16)):
            b.put(X(u), 2, z0 + 10, "spruce_slab", type="bottom")
        for z in (z0 + 10, z0 + 11):
            b.put(X(18), 2, z, MOD + "rest_chair", facing=inward)
        b.box(X(1), 2, z0 + 13, X(18), top, z0 + 13, MOD + "sugi_planks")
        b.box(X(1), 2, z0 + 13, X(18), 3, z0 + 13, mosaic)
        for u in (6, 7):
            # Glazed doors that slide apart; seen from the changing room the men's side counts from the other hand.
            b.leaf(X(u), 2, z0 + 13, "south", "left" if (u == 7) == (sgn > 0) else "right", "sliding_door")
            b.put(X(u), 4, z0 + 13, MOD + "noren", facing="north")
        for u in range(10, 17):
            b.box(X(u), 4, z0 + 13, X(u), top - 1, z0 + 13, "glass_pane")
        # Bath hall: four tubs along the back wall under a tiled frieze.
        b.box(X(1), 1, z0 + 14, X(18), 1, z1 - 1, floor)
        b.box(X(1), 2, z1 - 1, X(18), 3, z1 - 1, mosaic)
        tub(1, 6, 2, MOD + "hinoki_planks", floor=MOD + "green_mosaic_tile", spring=1)
        tub(6, 10, 8, MOD + "mosaic_tile", floor=MOD + "aqua_hexagon_tile", vibra="back")
        b.jets([(X(7), z1 - 8), (X(9), z1 - 8)], 1, "south")
        b.electric(X(4), X(6), z1 - 7, 1, MOD + "hinoki_planks")
        b.yumomi(X(1), 2, z1 - 5, outward)
        b.yumomi(X(1), 2, z1 - 4, outward, 2)
        tub(10, 14, 12, MOD + "natural_stone_bath_rim", floor=MOD + "river_stones", herbs=True)
        tub(14, 18, 16, MOD + "mikage_bath_rim", floor=MOD + "mosaic_tile")
        for u, text in ((1, "二の湯"), (6, "泡の湯"), (10, "薬草湯"), (14, "一の湯")):
            b.box(X(u), 2, z1 - 1, X(u), top, z1 - 1, POST, axis="y")
            b.sign(X(u), 4, z1 - 2, "north", text, "spruce", wall=True)
        # Washing places on the partition and on both sides of a low tiled wall in the middle, the cold plunge at the outer wall.
        for u in (1, 3, 5, 9, 11):
            washing_place(b, X(u), z0 + 14, "north", "south")
        lo, hi = sorted((X(3), X(11)))
        b.box(lo, 2, z0 + 18, hi, 3, z0 + 18, mosaic)
        for u in range(3, 12, 2):
            washing_place(b, X(u), z0 + 17, "south", "north")
            washing_place(b, X(u), z0 + 19, "north", "south")
        lo, hi = sorted((X(14), X(18)))
        b.box(lo, 1, z0 + 16, hi, 1, z0 + 20, MOD + "mikage_bath_rim")
        b.box(lo, 0, z0 + 16, hi, 0, z0 + 20, "stone_bricks")
        b.box(lo + 1, 1, z0 + 17, hi - 1, 1, z0 + 19, "water")
        b.box(X(13), 2, z0 + 16, X(13), top, z0 + 16, POST, axis="y")
        b.sign(X(14), 3, z0 + 16, "south", "水風呂", "spruce")
        for u in (4, 14):
            b.hang(X(u), top, z0 + 10)
            b.hang(X(u), top, z0 + 15)
            b.hang(X(u), top, z1 - 4)
        b.targets += [(X(12), 2, z0 + 16), (X(5), 2, z1 - 8), (X(16), 2, z1 - 9), (X(14), 2, z0 + 12)]
    b.ceiling(x0, z0, x1, z1, top + 1)
    b.box(cx - 2, top + 1, z1 - 12, cx + 2, top + 1, z1 - 4, AIR)
    b.box(cx, top + 1, z1 - 12, cx, top + 1, z1 - 4, BEAM)
    b.rafters(x0, z0, x1, z1, top + 1, "north")
    # The ridge runs back from the street, so the great gable is the face of the bathhouse.
    ridge = b.roof(x0 - 2, z0 - 3, x1 + 2, z1, top + 2, tile, "z", hip=5, gentle=16, plaster=plaster)
    steam_vent(b, cx - 2, 18, cx + 2, 26, tile, plaster)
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
    public_flumes(b, cx, z1, 8, 12, 16)
    b.garden(1, 3, 2, z1, 0.5)
    b.garden(x1 + 2, 3, b.w - 1, z1 + 2, 0.5)
    b.garden(1, 1, cx - 7, 2, 0.6)
    b.garden(cx + 7, 1, b.w - 1, 2, 0.6)
    for x in (cx - 6, cx + 6):
        b.put(x, 1, 1, STONE)
        b.put(x, 2, 1, MOD + "stone_lantern")
    b.door = cx
    b.save()


def hillside_bath():
    """The bathhouse of a town on ground too steep for the large ones: a hall, and for men and women a changing room, a tub for each of two
    springs and a small bubbling tub."""
    half = 13
    cx = 15
    x0, x1, z0, z1 = cx - half, cx + half, 4, 24
    plaster, tile = SHIKKUI, KAWARA
    b = Build("hillside_bath", 31, 22 + HALL, 29, 10)
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(x0, 0, z0, x1, 0, z1, "stone_bricks")
    b.box(x0, 1, z0, x1, 1, z1, FLOOR)
    side = ["glazed", "plaster", "high", "high", "high"]
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 7, 11, 15, 19, 23, 26], ["glazed", "koshi", "glazed", "open", "glazed", "koshi", "glazed"]),
                                "east": (list(range(0, 21, 4)), side[::-1]), "west": (list(range(0, 21, 4)), side),
                                "south": ([0, 5, 9, 13, 17, 21, 26], ["high"] * 6)}, height=HALL, plaster=plaster, panel=NAMAKO)
    top = HALL + 1
    for x in range(cx - 1, cx + 2):
        b.box(x, 5, z0, x, top, z0, MOD + "lattice_window", facing="north")
        b.put(x, 4, z0, MOD + "noren", facing="north")
    # The hall, with the bath tender's desk opposite the door, mats on one side and chairs and the milk stall on the other.
    b.box(cx - 5, 1, z0, cx + 5, 1, z0 + 5, STONE)
    b.box(cx, 2, z0 + 6, cx, top, z1 - 1, plaster)
    b.box(x0 + 1, 2, z0 + 6, x1 - 1, top, z0 + 6, "dark_oak_planks")
    b.box(cx - 1, 2, z0 + 4, cx + 1, 2, z0 + 4, BEAM)
    b.put(cx, 2, z0 + 4, MOD + "bath_counter", facing="north")
    b.person(cx, 2, z0 + 5, MOD + "banto")
    b.put(cx, 4, z0 + 5, MOD + "bath_clock", facing="north")
    b.hang(cx, top, z0 + 2, "red")
    b.tatami(x0 + 1, 1, z0 + 1, x0 + 6, 1, z0 + 4)
    b.table(x0 + 3, 2, z0 + 2, 1, tuple(SIDES))
    b.put(x1 - 3, 2, z0 + 4, MOD + "shop_counter", facing="north")
    b.put(x1 - 4, 2, z0 + 4, BEAM)
    b.put(x1 - 4, 3, z0 + 4, "potted_bamboo")
    b.person(x1 - 3, 2, z0 + 5, MOD + "shopkeeper")
    for x in (x0 + 3, x1 - 3):
        b.hang(x, top, z0 + 3)
    for u in (4, 5):
        b.locker(cx - u, 2, z0 + 1, "south", "shoe_locker")
        b.locker(cx + u, 2, z0 + 1, "south", "shoe_locker")
    for sgn, curtain, floor, mosaic in ((-1, "men_", "hexagon_tile", "mosaic_tile"), (1, "women_", "rose_hexagon_tile", "rose_mosaic_tile")):
        floor, mosaic = MOD + floor, MOD + mosaic
        inward = "east" if sgn < 0 else "west"

        def X(u):
            """Cells counted outward from the wall between the two sides."""
            return cx + sgn * u

        def tub(a, c, spout, material, **kind):
            lo, hi = sorted((X(a), X(c)))
            b.pool(lo, z1 - 5, hi, z1 - 1, 1, (X(spout), z1 - 1), material, **kind)

        for u in (3, 4):
            b.box(X(u), 2, z0 + 6, X(u), 3, z0 + 6, AIR)
            b.curtain(X(u), 4, z0 + 6, curtain)
        b.box(X(1), 1, z0 + 7, X(12), 1, z0 + 10, MOD + "hinoki_planks")
        for spring, u in ((0, 5), (1, 9)):
            b.report((X(u), z0 + 7), (X(u + 3), z0 + 7), 4, "south", spring)
        for u in range(8, 12):
            b.locker(X(u), 2, z0 + 7, "south")
            b.locker(X(u), 3, z0 + 7, "south")
        for u in (6, 7):
            b.put(X(u), 2, z0 + 7, "barrel", facing="south")
            b.put(X(u), 3, z0 + 7, MOD + "dressing_basket", facing="south")
        for u in range(8, 11):
            b.put(X(u), 2, z0 + 9, "spruce_slab", type="bottom")
        b.put(X(12), 2, z0 + 9, MOD + "rest_chair", facing=inward)
        b.box(X(1), 2, z0 + 11, X(12), top, z0 + 11, MOD + "sugi_planks")
        b.box(X(1), 2, z0 + 11, X(12), 3, z0 + 11, mosaic)
        for u in (4, 5):
            b.leaf(X(u), 2, z0 + 11, "south", "left" if (u == 5) == (sgn > 0) else "right", "sliding_door")
            b.put(X(u), 4, z0 + 11, MOD + "noren", facing="north")
        for u in range(7, 12):
            b.box(X(u), 4, z0 + 11, X(u), top - 1, z0 + 11, "glass_pane")
        b.box(X(1), 1, z0 + 12, X(12), 1, z1 - 1, floor)
        b.box(X(1), 2, z1 - 1, X(12), 3, z1 - 1, mosaic)
        tub(1, 5, 2, MOD + "hinoki_planks", floor=MOD + "green_mosaic_tile", spring=1)
        tub(5, 9, 7, MOD + "mikage_bath_rim", floor=MOD + "mosaic_tile")
        tub(9, 12, 10, MOD + "mosaic_tile", floor=MOD + "aqua_hexagon_tile", vibra=True)
        for u, text in ((1, "二の湯"), (5, "一の湯"), (9, "泡の湯")):
            b.box(X(u), 2, z1 - 1, X(u), top, z1 - 1, POST, axis="y")
            b.sign(X(u), 4, z1 - 2, "north", text, "spruce", wall=True)
        for u in (2, 7, 9, 11):
            washing_place(b, X(u), z0 + 12, "north", "south")
        for u in (3, 10):
            b.hang(X(u), top, z0 + 9)
            b.hang(X(u), top, z0 + 14)
        b.targets += [(X(12), 2, z0 + 14), (X(3), 2, z1 - 6), (X(7), 2, z1 - 6), (X(10), 2, z0 + 10)]
    b.ceiling(x0, z0, x1, z1, top + 1)
    b.rafters(x0, z0, x1, z1, top + 1, "north")
    ridge = b.roof(x0 - 2, z0 - 3, x1 + 2, z1, top + 2, tile, "z", hip=4, gentle=12, plaster=plaster)
    b.mark(cx, ridge - 5, z0 + 1, "north", True)
    for x in (cx - 3, cx + 3):
        b.lamp(x, 4, z0 - 1, "red")
        b.put(x, 5, z0 - 1, "dark_oak_fence")
    public_flumes(b, cx, z1, 7, 10)
    b.garden(0, 1, 0, z1, 0.5)
    b.garden(x1 + 2, 1, b.w - 1, z1, 0.5)
    b.door = cx
    b.save()


def warm_stones(b, x0, z0):
    """A room for ganbanyoku on the east side of a lounge whose wall is at x0: four beds of stone over a hot floor, kept closed and warm."""
    x1, z1 = x0 + 9, z0 + 8
    b.box(x0 + 1, 1, z0 - 1, x1 + 1, 1, z1 + 1 if x1 > 45 else z1, BASE)
    b.box(x0, 0, z0, x1, 0, z1, "stone_bricks")
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 6, 9], ["high", "high", "high"]), "south": ([0, 3, 6, 9], ["plaster"] * 3),
                                 "west": ([0, 4, 8], ["plaster"] * 2), "east": ([0, 4, 8], ["high", "plaster"])}, height=3, panel=NAMAKO)
    b.box(x0 + 1, 1, z0 + 1, x1 - 1, 1, z1 - 1, FLOOR)
    b.clear_box(x0 + 1, 2, z0 + 1, x1 - 1, 4, z1 - 1)
    b.put(x0, 1, z0 + 2, FLOOR)
    b.leaf(x0, 2, z0 + 2, "east", "left", "sliding_door")
    b.put(x0, 4, z0 + 2, SHIKKUI)
    b.sign(x0 - 1, 3, z0 + 3, "west", "岩盤浴", "spruce", wall=True)
    for x in range(x0 + 2, x1, 2):
        b.stone_bath(x, z1 - 3, 2, "south")
    for x in range(x0 + 1, x1, 2):
        b.put(x, 2, z1 - 1, MOD + "andon")
    # Somewhere to rest between two turns, with water to drink.
    for x in (x0 + 5, x0 + 6):
        b.put(x, 2, z0 + 1, MOD + "rest_chair", facing="south")
    b.put(x1 - 1, 2, z0 + 1, "water_cauldron", level=3)
    b.put(x1 - 2, 2, z0 + 1, "potted_bamboo")
    b.lamp(x0 + 5, 4, z0 + 4)
    b.ceiling(x0, z0, x1, z1, 5)
    crossing_roof(b, x0 - 1, z0 - 2, x1 + 2, z1 + 2, 6, KAWARA, "x", hip=4, gentle=6, keep=lambda x, z: x > x0 and (z <= z1 or x > x0 + 7))
    b.targets.append((x0 + 5, 2, z0 + 3))


def karahafu(b, cx, plaster):
    """A porch with a broad curved gable (karahafu) over the steps."""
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


def drum_tower(b, cx, cz, eaves, base, plaster):
    """A drum tower with red glass, lit from within, seen from the whole town. It rises through the roof whose lowest layer lies on eaves."""
    b.box(cx - 3, eaves + 1, cz - 3, cx + 3, base, cz + 3, BEAM)
    b.clear_box(cx - 2, eaves + 1, cz - 2, cx + 2, base - 1, cz + 2)
    b.storey(cx - 3, cz - 3, cx + 3, cz + 3, base, {s: ([0, 2, 4, 6], ["window", "window", "window"]) for s in SIDES}, height=2, plaster=plaster)
    # The gallery round the tower gives way where the roof it rises through runs higher, or a hole would be left in the tiles.
    ring = [(x + dx, z + dz) for s in SIDES for cells, (dx, dz) in [b.face(cx - 3, cz - 3, cx + 3, cz + 3, s)] for x, z in cells]
    for x, z in ring + [(x, z) for x in (cx - 4, cx + 4) for z in (cz - 4, cz + 4)]:
        deck, state = b.cells.get((x, base, z), (AIR, {}))
        if deck == AIR:
            b.put(x, base, z, "dark_oak_slab", type="top")
        elif deck.endswith("_slab"):
            b.cells[x, base, z] = (deck, {**state, "type": "double"})
        b.soft(x, base + 1, z, "dark_oak_fence")
    b.lamp(cx, base + 2, cz)
    b.box(cx - 3, base + 3, cz - 3, cx + 3, base + 3, cz + 3, BEAM)
    lantern = b.roof(cx - 5, cz - 5, cx + 5, cz + 5, base + 4, GREEN, "x", hip=9, gentle=4, crest=False)
    b.box(cx - 1, lantern, cz - 1, cx + 1, lantern, cz + 1, "stripped_mangrove_log", axis="y")
    b.box(cx - 1, lantern + 1, cz - 1, cx + 1, lantern + 2, cz + 1, "red_stained_glass")
    b.box(cx, lantern + 1, cz, cx, lantern + 2, cz, "shroomlight")
    cap = b.roof(cx - 3, cz - 3, cx + 3, cz + 3, lantern + 3, GREEN, "x", hip=9, gentle=2, crest=False)
    b.box(cx - 1, lantern + 3, cz - 1, cx + 1, lantern + 3, cz + 1, BEAM)
    b.put(cx, cap, cz, "lightning_rod", facing="up")


def grand_bath():
    """The town's great bathhouse, for three springs: a galleried front hall with a drum tower, then for men and women each a changing room, a tiled
    hall with the first spring and an electric bath in its corner, a tub of bubbles and jets and a tub of herbs, and a garden with a bath for each of
    the other two, sitting baths, a sauna and a cold plunge. Off the lounge lies a room of warm stones to lie on (ganbanyoku)."""
    b = Build("grand_bath", 51, 31 + HALL, 55, 11)
    cx = 25
    x0, x1 = cx - 13, cx + 13
    hx0, hx1 = cx - 18, cx + 18
    plaster = SHIKKUI
    # Front hall, two storeys: upper is the floor of the second one, eaves the layer above it. The halls behind are higher still.
    upper, eaves, high = HALL + 2, HALL + 6, HALL + 1
    b.box(hx0 - 1, 1, 3, hx1 + 1, 1, 38, BASE)
    b.box(hx0, 0, 4, hx1, 0, 37, "stone_bricks")
    b.box(hx0, 1, 13, hx1, 1, 36, FLOOR)
    b.box(x0, 1, 4, x1, 1, 13, FLOOR)
    posts = [0, 3, 6, 9, 11, 15, 17, 20, 23, 26]
    sides = ([0, 3, 6, 9], ["glazed", "glazed", "glazed"])
    b.storey(x0, 4, x1, 13, 1, {"north": (posts, ["glazed", "koshi", "glazed", "plaster", "open", "plaster", "glazed", "koshi", "glazed"]),
                               "south": (posts, ["plaster"] * 9), "east": sides, "west": sides}, height=HALL, plaster=plaster, panel=NAMAKO)
    b.box(x0, upper, 4, x1, upper, 13, FLOOR)
    b.storey(x0, 4, x1, 13, upper, {"north": (posts, ["veranda", "shoji", "veranda", "shoji", "veranda", "shoji", "veranda", "shoji", "veranda"]), "south": (posts, ["plaster", "glazed", "plaster", "plaster", "glazed", "plaster", "plaster", "glazed", "plaster"]),
                               "east": sides, "west": sides}, plaster=plaster)
    b.box(x0, upper, 4, x1, upper, 4, "stripped_dark_oak_log", axis="x")
    b.railing(x0, 4, x1, 13, upper, "north", 1)
    for x in (x0, x0 + 6, x0 + 11, x0 + 15, x0 + 20, x1):
        b.box(x, upper + 1, 3, x, eaves - 1, 3, POST, axis="y")
        b.box(x, 2, 3, x, upper - 1, 3, POST, axis="y")
    b.box(x0, eaves, 3, x1, eaves, 3, BEAM)
    for x in (x0 + 3, x0 + 8, x0 + 18, x0 + 23):
        b.lamp(x, eaves - 1, 3, "white")
        b.hang(x, upper - 1, 3, "red")
    karahafu(b, cx, plaster)
    for x in (x0 + 10, x0 + 16):
        b.mark(x, 3, 3, "north")
    b.box(cx - 1, 4, 4, cx + 1, 4, 4, MOD + "noren", facing="north")
    b.box(cx - 1, 5, 4, cx + 1, upper - 1, 4, MOD + "lattice_window", facing="north")
    # Lobby: tender's desk, tatami lounges, stairs to the upstairs rest hall.
    b.box(cx - 5, 1, 4, cx + 5, 1, 12, STONE)
    b.put(cx, 2, 9, MOD + "bath_counter", facing="north")
    for x in (cx - 2, cx - 1, cx + 1, cx + 2):
        b.put(x, 2, 9, BEAM)
    b.put(cx + 2, 3, 9, "potted_flowering_azalea_bush")
    b.put(cx - 2, 3, 9, "potted_cherry_sapling")
    b.box(cx - 3, 2, 11, cx + 3, upper - 1, 11, plaster)
    for x in (x0 + 6, x1 - 6):
        b.box(x, upper - 1, 5, x, upper - 1, 10, "stripped_dark_oak_log", axis="z")
    b.put(cx, 4, 10, MOD + "bath_clock", facing="north")
    b.person(cx, 2, 10, MOD + "banto")
    for sgn in (-1, 1):
        a, c = sorted((cx + sgn * 6, cx + sgn * 12))
        b.tatami(a, 1, 5, c, 1, 12)
        for z in (6, 9) if sgn < 0 else (6,):
            b.table((a + c) // 2, 2, z, z, tuple(SIDES))
        for z in (6, 10):
            b.hang((a + c) // 2, upper - 1, z, "white")
            b.lamp((a + c) // 2, eaves - 1, z, "white")
        b.tatami(a, upper, 5, c, upper, 10)
        for z in (7, 9):
            b.table((a + c) // 2, upper + 1, z, z + 1)
    b.hang(cx, upper - 1, 7, "red")
    for x in (cx - 5, cx - 4, cx + 4, cx + 5):
        b.locker(x, 2, 5, "south", "shoe_locker")
    b.stairs_up(cx - 11, 1, 11, "east", rise=upper - 1, width=2)
    # Milk after the bath, at the end of the hall across from the stairs.
    b.put(cx + 9, 2, 10, MOD + "shop_counter", facing="north")
    for x in (cx + 8, cx + 10):
        b.put(x, 2, 10, BEAM)
    b.put(cx + 8, 3, 10, "potted_bamboo")
    b.put(cx + 10, 3, 10, MOD + "wooden_tub")
    b.box(cx + 11, 2, 12, cx + 12, 3, 12, "barrel", facing="north")
    b.person(cx + 9, 2, 11, MOD + "shopkeeper")
    b.targets += [(cx - 5, upper + 1, 8), (cx + 5, upper + 1, 8), (cx + 9, 2, 7)]
    b.lamp(cx, eaves - 1, 8)
    b.ceiling(x0, 4, x1, 13, eaves)
    b.rafters(x0, 3, x1, 13, eaves, "north")
    ridge = b.roof(x0 - 2, 1, x1 + 2, 15, eaves + 1, KAWARA, "x", hip=4, gentle=5, plaster=plaster)
    drum_tower(b, cx, 8, eaves, ridge - 3, plaster)
    # Changing rooms and bath halls under twin copper roofs.
    beam = [0, 5, 9, 14, 19, 23]
    hall = {"south": ([0, 4, 9, 14, 18, 22, 27, 32, 36], ["high"] * 8), "north": ([0, 2, 36 - 2, 36], ["glazed", "plaster", "glazed"]),
            "east": (beam, ["high", "high", "high", "high", "glazed"]), "west": (beam, ["glazed", "high", "high", "high", "high"])}
    front = {k: v for k, v in b.cells.items() if k[2] <= 13 and k[1] <= eaves}
    b.storey(hx0, 13, hx1, 36, 1, hall, height=high, plaster=plaster, panel=NAMAKO)
    b.cells.update(front)
    b.box(cx, 2, 14, cx, high + 1, 35, plaster)
    b.ceiling(hx0, 14, hx1, 36, high + 2)
    for sgn, curtain, tiles, mosaic in ((-1, "men_", "hexagon_tile", "mosaic_tile"), (1, "women_", "rose_hexagon_tile", "rose_mosaic_tile")):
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
            b.curtain(X(u), 4, 13, curtain)
        # Changing room.
        b.box(X(1), 1, 14, X(17), 1, 20, MOD + "hinoki_planks")
        b.box(X(1), 2, 21, X(17), high + 1, 21, MOD + "sugi_planks")
        b.box(X(1), 2, 21, X(17), 3, 21, mosaic)
        for u in (2, 3):
            b.leaf(X(u), 2, 21, "south", "left" if (u == 3) == (sgn > 0) else "right", "sliding_door")
            b.put(X(u), 4, 21, MOD + "noren", facing="north")
        for u in range(6, 17):
            b.box(X(u), 4, 21, X(u), high, 21, "glass_pane")
        b.report((X(1), 15), (X(1), 18), 3, outward)
        for spring, u in ((1, 8), (2, 13)):
            b.report((X(u), 14), (X(u + 3), 14), 3, "south", spring)
        for u in range(11, 17):
            b.locker(X(u), 2, 20, "north")
            b.locker(X(u), 3, 20, "north")
        for u in range(6, 11):
            b.put(X(u), 2, 20, "barrel", facing="north")
            b.put(X(u), 3, 20, MOD + "dressing_basket", facing="north")
        for u in (*range(7, 11), *range(12, 16)):
            b.put(X(u), 2, 17, "spruce_slab", type="bottom")
        for z in (15, 16, 17):
            b.put(X(17), 2, z, MOD + "rest_chair", facing=inward)
        for u in (3, 10, 15):
            b.hang(X(u), high + 1, 17)
        # Tiled hall: three tubs below a mural of Mount Fuji, washing places on the partition and on a low wall in the middle.
        b.box(X(1), 1, 22, X(17), 1, 35, tiles)
        tub(2, 9, 27, 35, 6, MOD + "hinoki_planks", floor=MOD + "mosaic_tile")
        tub(9, 13, 27, 35, 11, MOD + "mosaic_tile", floor=MOD + "aqua_hexagon_tile", vibra="back")
        b.jets([(X(10), 27), (X(12), 27)], 1, "south")
        b.electric(X(6), X(9), 28, 1, MOD + "hinoki_planks")
        tub(13, 17, 27, 35, 15, MOD + "natural_stone_bath_rim", floor=MOD + "river_stones", herbs=True)
        for u in (4, 7):
            b.put(X(u), 0, 31, "sea_lantern")
        for u in range(2, 18):
            for h in range(2, high + 2):
                away = abs(u - 9.5)
                if h == 2:
                    tile = mosaic
                elif away <= (high + 1 - h) * 1.6 + .5:
                    tile = "snow_block" if h >= high - 1 else "blue_concrete"
                else:
                    tile = "light_blue_concrete"
                b.put(X(u), h, 35, tile)
        for u, text in ((3, "一の湯"), (10, "泡の湯"), (14, "薬草湯")):
            b.sign(X(u), 4, 34, "north", text, "spruce", wall=True)
        for u in range(5, 17, 2):
            washing_place(b, X(u), 22, "north", "south")
        for z in (24, 30):
            for u in (4, 10, 15):
                b.hang(X(u), high + 1, z)
        # Door to the garden.
        b.clear_box(X(1), 2, 35, X(1), 3, 35)
        b.leaf(X(1), 2, 36, "south", "left" if sgn > 0 else "right", "sliding_door")
        # Garden: the third spring among rocks, the second in a hinoki tub under its waterfall.
        b.box(X(1), 1, 37, X(19), 1, 50, BASE)
        tub(8, 18, 44, 50, 13, MOD + "natural_stone_bath_rim", floor=MOD + "river_stones", spring=2)
        tub(1, 7, 44, 50, 2, MOD + "hinoki_planks", floor="stone_bricks", spring=1)
        for u in range(8, 19):
            for z in range(44, 51):
                near = min(u - 8, 18 - u) + min(z - 44, 50 - z)
                if (u in (8, 18) or z in (44, 50)) and near <= 2 and (u > 8 or z == 44) and abs(u - 13) > 1:
                    b.box(X(u), 2, z, X(u), 2 + (near == 0), z, MOD + "bath_boulder", facing=b.rng.choice(list(SIDES)))
        for u in (11, 15):
            b.put(X(u), 0, 47, "sea_lantern")
        # Sauna in the outer corner, the cold plunge at its door.
        b.box(X(12), 2, 38, X(18), 5, 42, MOD + "sugi_planks")
        b.box(X(12), 1, 38, X(18), 1, 42, FLOOR)
        b.box(X(13), 2, 39, X(17), 4, 41, AIR)
        b.box(X(17), 2, 39, X(17), 2, 41, MOD + "sauna_bench", facing="east" if outward == "west" else "west")
        b.box(X(14), 2, 41, X(16), 2, 41, MOD + "sauna_bench", facing="north")
        b.put(X(14), 2, 39, MOD + "sauna_stove", facing="south")
        b.put(X(15), 4, 41, MOD + "sauna_thermometer", facing="north")
        b.put(X(15), 5, 40, "shroomlight")
        for y, part in ((2, "lower"), (3, "upper")):
            b.put(X(12), y, 40, "spruce_door", half=part, facing=outward)
        sauna_shower(b, X(11), 39, "east" if sgn < 0 else "west")
        for u in range(11, 20):
            b.put(X(u), 6, 37, KAWARA[2], type="bottom")
            b.put(X(u), 6, 43, KAWARA[2], type="bottom")
            for z in range(38, 43):
                b.put(X(u), 6, z, KAWARA[2] if z in (38, 42) else KAWARA[0], **({"type": "top"} if z in (38, 42) else {}))
        b.box(X(11), 6, 38, X(11), 6, 42, KAWARA[2], type="bottom")
        b.box(X(19), 6, 38, X(19), 6, 42, KAWARA[2], type="bottom")
        b.box(X(5), 0, 40, X(10), 0, 43, "stone_bricks")
        b.box(X(5), 1, 40, X(10), 1, 43, MOD + "mikage_bath_rim")
        b.box(X(6), 1, 41, X(9), 1, 42, "water")
        # Sitting baths against the hall: the trough of the first spring passes behind them and fills them on its way.
        for u in (7, 8, 9):
            b.put(X(u), 2, 38, MOD + "sitting_bath", facing="south")
            b.tags[X(u), 2, 38] = compound([named(TAG_BYTE, "town_flume", b"\1"), named(TAG_INT, "town_spring", struct.pack(">i", 0))])
            b.put(X(u), 1, 39, MOD + "mikage_bath_rim")
        b.sign(X(8), 3, 37, "south", "座り湯", "spruce", wall=True)
        for z in (46, 48):
            b.yumomi(X(1), 2, z, outward)
        b.box(X(11), 2, 42, X(11), 3, 42, POST, axis="y")
        b.sign(X(10), 3, 42, "north", "水風呂", "spruce")
        for u in (1, 2, 3):
            b.put(X(u), 2, 42, MOD + "rest_chair", facing="south")
        # Fence round the garden.
        for u in range(0, 20):
            b.box(X(u), 1, 51, X(u), 1, 51, "stone_bricks")
            b.box(X(u), 2, 51, X(u), 4, 51, POST if u % 5 == 0 else YAKISUGI, **({"axis": "y"} if u % 5 == 0 else {}))
            b.put(X(u), 5, 51, KAWARA[2], type="bottom")
        for z in range(37, 51):
            b.box(X(19), 1, z, X(19), 1, z, "stone_bricks")
            b.box(X(19), 2, z, X(19), 4, z, POST if z % 4 == 3 else YAKISUGI, **({"axis": "y"} if z % 4 == 3 else {}))
            if z > 43:
                b.put(X(19), 5, z, KAWARA[2], type="bottom")
            b.box(cx, 1, z, cx, 4, z, MOD + "sugi_planks")
            b.put(cx, 5, z, KAWARA[2], type="bottom")
        b.box(X(19), 5, 38, X(19), 5, 42, MOD + "sugi_planks")
        b.put(X(1), 2, 43, MOD + "stone_lantern")
        b.targets += [(X(11), 2, 16), (X(4), 2, 24), (X(3), 2, 40), (X(15), 2, 40), (X(12), 2, 43), (X(3), 2, 38)]
    for a, c in ((hx0 - 2, cx - 0), (cx + 0, hx1 + 2)):
        mid = (a + c) // 2
        before = dict(b.cells)
        b.roof(a, 14, c, 36, high + 3, GREEN, "z", hip=0, gentle=10, plaster=plaster)
        # The front roof is the higher one where they meet. The slabs it has inside the gables stay whole.
        b.cells.update({k: v for k, v in before.items() if k[2] <= 15 and k[1] >= high + 3 and b.cells.get(k, v)[1].get("type") != "double"})
        steam_vent(b, mid - 1, 23, mid + 1, 31, GREEN, plaster)
    # Water comes in low, close to the tubs: the first spring from both sides between the halls and the garden, the other two from the back.
    for side in (-1, 1):
        edge = cx + side * 25
        b.put(cx + side * 15, 2, 35, POST, axis="y")
        b.put(cx + side * 15, 2, 34, "dark_oak_stairs", facing="south", half="top")
        b.water([[(edge, 37), (cx + side * u, 37), (cx + side * u, z)] for u, z in ((15, 34), (11, 35), (6, 35))],
                [3, 3, 2], mouths=[LOG_SPOUT, MASU, MASU])
    low = b.water([[(cx, 54), (cx, 52), (cx + side * 2, 52), (cx + side * 2, 50)] for side in (-1, 1)], [2, 2], spring=1, mouths=[MASU] * 2)
    b.water([[(cx + 2, 54), (cx + 2, 53), (cx + side * 13, 53), (cx + side * 13, 50)] for side in (-1, 1)], [2, 2],
            {(cx, 53): low[cx, 53] + 2}, spring=2, mouths=[ROCK_OUTLET] * 2)
    for x, text in ((cx - 11, "三の湯"), (cx - 5, "二の湯"), (cx + 5, "二の湯"), (cx + 11, "三の湯")):
        b.sign(x, 3, 50, "north", text, "spruce", wall=True)
    warm_stones(b, x1, 5)
    b.garden(1, 3, 1, 51, 0.6)
    b.garden(3, 3, 10, 12, 0.6)
    b.garden(3, 13, 5, 36, 0.6)
    b.garden(hx1 + 2, 3, 49, 36, 0.6)
    b.garden(40, 3, 48, 12, 0.6)
    b.garden(3, 0, 15, 2, 0.7)
    b.garden(35, 0, 49, 2, 0.7)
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
    # A screen against the wind at the end of the water carries the analysis.
    b.box(9, 2, 4, 9, 4, 7, MOD + "sugi_planks")
    b.report((8, 4), (8, 7), 3, "west")
    b.lamp(5, 4, 5)
    b.lamp(3, 4, 3)
    b.lamp(7, 4, 3)
    b.roof(1, 1, 9, 9, 6, GREEN, "x", hip=3, gentle=4)
    for y in range(6, 14):
        b.clear(0, y, 0)
    b.box(8, 4, 3, 8, 4, 3, POST, axis="y")
    b.mark(2, 4, 2, "north")
    b.mark(8, 4, 2, "north")
    b.water([[(0, 0), (0, 6), (2, 6)]], [2], mouths=[ROCK_OUTLET])
    b.targets.append((5, 2, 3))
    b.garden(0, 1, 0, 9, 0.5)
    b.garden(10, 1, 10, 9, 0.8)
    b.door = 5
    b.save()


# --- larger baths and more kinds of them ------------------------------------------------------------------------------------------------------

BATH_SIDES = (("men", -1, "hexagon_tile", "mosaic_tile"), ("women", 1, "rose_hexagon_tile", "rose_mosaic_tile"))


def changing_room(b, X, sgn, kind, wall, last, width, top, mosaic, screen=True, doors=(2, 3), springs=1):
    """A changing room between the wall its curtain hangs in and the glazed wall of the bath: lockers along the front, baskets on shelves, benches,
    chairs, a stall to dry at and the analysis of each of its springs. X counts cells outward from the wall between the two sides, the room ends at width."""
    inward = "east" if sgn < 0 else "west"
    for u in (3, 4):
        b.box(X(u), 2, wall, X(u), 3, wall, AIR)
        b.curtain(X(u), 4, wall, kind + "_")
    b.box(X(1), 1, wall + 1, X(width), 1, last - 1, MOD + "hinoki_planks")
    if screen:
        b.box(X(1), 2, wall + 2, X(5), 5, wall + 2, MOD + "sugi_planks")
    if springs > 1:
        for spring in range(springs):
            b.report((X(8 + 5 * spring), wall + 1), (X(11 + 5 * spring), wall + 1), 4, "south", spring)
    else:
        b.report((X(1), wall + 3), (X(4), wall + 3), 3, "south")
    shelf = 7 + (width - 7) // 3
    for u in range(7, width):
        for y in (2, 3):
            if u >= shelf:
                b.locker(X(u), y, wall + 1, "south")
            elif y == 2:
                b.put(X(u), y, wall + 1, "barrel", facing="south")
            else:
                b.put(X(u), y, wall + 1, MOD + "dressing_basket", facing="south")
    for z in range(wall + 3, last - 1, 3):
        for u in range(8, width - 1):
            if u % 6 != 5:
                b.put(X(u), 2, z, "spruce_slab", type="bottom")
    for z in range(wall + 3, last):
        b.put(X(width), 2, z, MOD + "rest_chair", facing=inward)
    b.box(X(1), 2, last, X(width), top, last, MOD + "sugi_planks")
    b.box(X(1), 2, last, X(width), 3, last, mosaic)
    for u in doors:
        b.leaf(X(u), 2, last, "south", "left" if (u == doors[1]) == (sgn > 0) else "right", "sliding_door")
        b.put(X(u), 4, last, MOD + "noren", facing="north")
    for u in range(doors[1] + 3, width - 1):
        b.box(X(u), 4, last, X(u), top - 1, last, "glass_pane")
    for u in range(4, width, 7):
        b.hang(X(u), top, (wall + last) // 2 + 1)


def plunge(b, x0, z0, x1, z1):
    """A cold plunge."""
    b.box(x0, 0, z0, x1, 0, z1, "stone_bricks")
    b.box(x0, 1, z0, x1, 1, z1, MOD + "mikage_bath_rim")
    b.box(x0 + 1, 1, z0 + 1, x1 - 1, 1, z1 - 1, "water")


def washing_wall(b, X, a, c, z, mosaic):
    """A low tiled wall with washing places on both sides."""
    b.box(X(a), 2, z, X(c), 3, z, mosaic)
    for u in range(a, c + 1, 2):
        washing_place(b, X(u), z - 1, "south", "north")
        washing_place(b, X(u), z + 1, "north", "south")


def sauna_shower(b, x, z, facing):
    """A shower on the outer wall of a sauna, by its door, to wash the sweat off before the cold plunge. Its spot must be clear to stand under."""
    for y in (2, 3, 4):
        assert b.cells.get((x, y, z), ("minecraft:air",))[0] == "minecraft:air", (b.name, x, y, z, b.cells[x, y, z])
    b.put(x, 4, z, MOD + "shower", facing=facing, open=False)


def sauna(b, X, sgn, a, c, z0, z1, height=3):
    """A cedar sauna between the cells a and c, entered from its inner side: benches along the far and the back wall, a stove, a thermometer,
    and a shower outside by the door."""
    outward = "west" if sgn < 0 else "east"
    b.box(X(a), 2, z0, X(c), 2 + height, z1, MOD + "sugi_planks")
    b.box(X(a), 1, z0, X(c), 1, z1, FLOOR)
    b.box(X(a + 1), 2, z0 + 1, X(c - 1), 1 + height, z1 - 1, AIR)
    b.box(X(c - 1), 2, z0 + 1, X(c - 1), 2, z1 - 1, MOD + "sauna_bench", facing="east" if sgn < 0 else "west")
    b.box(X(a + 2), 2, z1 - 1, X(c - 2), 2, z1 - 1, MOD + "sauna_bench", facing="north")
    b.put(X(a + 2), 2, z0 + 1, MOD + "sauna_stove", facing="south")
    if c - a > 7:
        b.put(X(a + 4), 2, z0 + 1, MOD + "sauna_stove", facing="south")
    b.put(X(a + 3), 1 + height, z1 - 1, MOD + "sauna_thermometer", facing="north")
    for u in range(a + 3, c - 1, 4):
        b.put(X(u), 2 + height, (z0 + z1) // 2, "shroomlight")
    middle = (z0 + z1) // 2
    for y, part in ((2, "lower"), (3, "upper")):
        b.put(X(a), y, middle, "spruce_door", half=part, facing=outward)
    sauna_shower(b, X(a - 1), middle - 1, "east" if sgn < 0 else "west")


def rocks(b, X, a, c, z0, z1, skip):
    """Boulders on the corners of the rim of a bath in a garden. skip has the cells of the rim that stay free."""
    for u in range(a, c + 1):
        for z in range(z0, z1 + 1):
            near = min(u - a, c - u) + min(z - z0, z1 - z)
            if (u in (a, c) or z in (z0, z1)) and near <= 2 and (u, z) not in skip:
                b.box(X(u), 2, z, X(u), 2 + (near == 0), z, MOD + "bath_boulder", facing=b.rng.choice(list(SIDES)))


def garden_fence(b, cells, tile, height=3):
    """A fence of charred boards between posts, capped with tiles."""
    for i, (x, z) in enumerate(cells):
        b.put(x, 1, z, "stone_bricks")
        b.box(x, 2, z, x, 1 + height, z, POST if i % 5 == 0 else YAKISUGI, **({"axis": "y"} if i % 5 == 0 else {}))
        b.put(x, 2 + height, z, tile[2], type="bottom")


def spa_inn(name, floors, plaster, tile, carpet, seed):
    """An inn that lives from its great bath (daiyokujo): a tall house of rooms, and right behind its lobby, down a passage, one high bathhouse for all
    guests, for men and for women each with a tub for a whole party, a tub of bubbles and jets, a sauna and a cold plunge."""
    slots, half = 5, 16
    x0, z0 = 4, 5
    x1, z1 = x0 + 6 * slots, z0 + 16
    cx = (x0 + x1) // 2
    front, back = z1 + 1, z1 + 26
    b = Build(name, 2 * cx + 1, HALL + 2 + (floors - 1) * (STOREY + 1) + 22, back + 5, seed)
    b.paper = "white"
    top = inn_body(b, x0, z0, slots, floors, plaster, tile, seed, lambda f: ["room"] * slots if f else ["hall"] * slots,
                   lambda f: ["room", "men", "women", "stairs", "room"] if f else ["dining", "dining", "passage", "stairs", "shop"], carpet)
    lobby(b, x0, x1, cx, z0, HALL)
    desk = cx - 6
    b.box(desk - 2, 2, z0 + 8, desk + 2, 2, z0 + 8, BEAM)
    b.put(desk, 2, z0 + 8, MOD + "bath_counter", facing="north")
    b.put(desk - 2, 3, z0 + 8, "potted_flowering_azalea_bush")
    b.put(desk + 2, 3, z0 + 8, "potted_cherry_sapling")
    b.person(desk, 2, z0 + 9, MOD + "banto")
    dining(b, x0 + 1, x0 + 11, z0 + 11, HALL)
    stall(b, x0 + 25, z0 + 11)
    b.skirt(x0, z0, x1, z0, HALL + 2, tile, ("north",), 1)
    porch(b, cx, z0, tile, plaster)
    inn_roof(b, x0, z0, slots, top, plaster, tile, floors > 3)
    # The bathhouse leans on the back of the house.
    a, c = cx - half, cx + half
    ceiling = HALL + 1
    b.box(a, 1, front, c, 1, back + 1, BASE)
    b.box(a, 0, front, c, 0, back, "stone_bricks")
    b.box(a, 1, front, c, 1, back, FLOOR)
    side = ["glazed", "plaster", "high", "high", "high", "high"]
    b.storey(a, front, c, back, 1, {"north": ([0, 4, 8, 13, 19, 24, 28, 32], ["plaster"] * 3 + ["open"] + ["plaster"] * 3),
                                    "south": ([0, 5, 8, 12, 16, 20, 24, 27, 32], ["high"] * 8), "west": ([0, 4, 8, 12, 16, 20, 25], side),
                                    "east": ([0, 5, 9, 13, 17, 21, 25], side[::-1])}, height=HALL, plaster=plaster, panel=NAMAKO)
    b.box(cx - 2, 2, z1, cx + 2, 4, front, AIR)
    b.box(cx - 2, 5, z1, cx + 2, 5, z1, "stripped_dark_oak_log", axis="x")
    b.box(cx - 2, 5, front, cx + 2, ceiling, front, plaster)
    b.box(cx - 2, 1, z1, cx + 2, 1, front, FLOOR)
    # Somewhere to cool down before the curtains.
    wall, bath = front + 4, front + 10
    b.box(cx, 2, wall, cx, ceiling, back - 1, plaster)
    b.box(a + 1, 2, wall, c - 1, ceiling, wall, "dark_oak_planks")
    b.hang(cx, ceiling, front + 2, "red")
    for x in (a + 3, c - 9):
        b.tatami(x - 2, 1, front + 1, x + 8, 1, front + 3)
        for dx in (0, 4):
            b.table(x + dx, 2, front + 2, x + dx)
        b.hang(x + 2, ceiling, front + 2)
    for kind, sgn, tiles, mosaic in BATH_SIDES:
        tiles, mosaic = MOD + tiles, MOD + mosaic

        def X(u, sgn=sgn):
            return cx + sgn * u

        changing_room(b, X, sgn, kind, wall, bath, half - 1, ceiling, mosaic)
        b.box(X(1), 1, bath + 1, X(15), 1, back - 1, tiles)
        b.box(X(1), 2, back - 1, X(15), 3, back - 1, mosaic)
        for p, q, spout, material, looks in ((1, 11, 5, MOD + "hinoki_planks", {"floor": MOD + "green_mosaic_tile"}),
                                             (11, 15, 12, MOD + "mosaic_tile", {"floor": MOD + "aqua_hexagon_tile", "vibra": "back"})):
            lo, hi = sorted((X(p), X(q)))
            b.pool(lo, back - 8, hi, back - 1, 1, (X(spout), back - 1), material, **looks)
        b.jets([(X(12), back - 8), (X(14), back - 8)], 1, "south")
        b.electric(X(9), X(11), back - 7, 1, MOD + "hinoki_planks")
        for z in (back - 5, back - 3):
            b.yumomi(X(1), 2, z, "west" if sgn < 0 else "east")
        # The sauna stands in the front corner, the plunge before its door.
        sauna(b, X, sgn, 10, 15, bath + 1, bath + 5)
        lo, hi = sorted((X(6), X(9)))
        plunge(b, lo, bath + 4, hi, bath + 6)
        for u in (5, 7):
            washing_place(b, X(u), bath + 1, "north", "south")
        for z in (bath + 5, bath + 7):
            b.put(X(1), 2, z, MOD + "wash_faucet", facing="west" if sgn < 0 else "east", open=False)
            b.put(X(1), 3, z, MOD + "wash_mirror", facing="west" if sgn < 0 else "east")
            b.put(X(2), 2, z, MOD + "bath_stool", facing="east" if sgn < 0 else "west")
        for u, text in ((1, "大浴場"), (11, "泡の湯")):
            b.box(X(u), 2, back - 1, X(u), ceiling, back - 1, POST, axis="y")
            b.sign(X(u), 4, back - 2, "north", text, "spruce", wall=True)
        for u in (4, 13):
            b.hang(X(u), ceiling, back - 4)
        b.hang(X(5), ceiling, bath + 4)
        near, far = sorted((X(1), X(15)))
        b.seclude(kind, [(near, wall + 1, far, back - 1, 2)], [(near, bath + 1, far, back - 1, 2)])
        b.targets += [(X(4), 2, bath + 3), (X(9), 2, bath + 3), (X(5), 2, back - 9), (X(13), 2, back - 9), (X(12), 2, bath - 1), (X(12), 2, front + 1)]
    b.ceiling(a, front, c, back, ceiling + 1)
    before = dict(b.cells)
    b.roof(a, z1 - 2, c, back + 2, HALL + 3, tile, "x", hip=0, gentle=12, plaster=plaster)
    # The house stands before the front half of that roof.
    for cell in [k for k in b.cells if k[2] <= z1 and k not in before]:
        b.clear(*cell)
    b.cells.update({k: v for k, v in before.items() if k[2] <= z1})
    for x in (cx - 10, cx + 10):
        steam_vent(b, x - 3, front + 11, x + 3, front + 15, tile, plaster)
    inn_flumes(b, cx, back, 5, 12, (1, 6))
    b.garden(0, z0 - 2, cx - 7, z0 - 2, 0.9)
    b.garden(cx + 7, z0 - 2, b.w - 1, z0 - 2, 0.9)
    b.garden(0, z0 - 1, 1, back + 2, 0.5)
    b.garden(b.w - 2, z0 - 1, b.w - 1, back + 2, 0.5)
    for x in (cx - 6, cx + 6):
        b.put(x, 1, 1, STONE)
        b.put(x, 2, 1, MOD + "stone_lantern")
    b.door = cx
    b.save()


def garden_outlets(b, cx, wall, hinoki, rock, spring):
    """A log over the hinoki bath and a low cleft in the stone rim of the neighbouring bath."""
    paths = []
    for side in (-1, 1):
        x = cx + side * hinoki
        b.put(x, 2, wall - 1, POST, axis="y")
        b.box(x - 1, 4, wall, x + 1, 4, wall, POST, axis="x")
        for post in (x - 1, x + 1):
            b.box(post, 2, wall, post, 3, wall, POST, axis="y")
        for u in (hinoki, rock):
            paths.append([(cx, b.d - 1), (cx, wall + 1), (cx + side * u, wall + 1), (cx + side * u, wall - 1)])
    b.water(paths, [3, 2] * 2, spring=spring, mouths=[LOG_SPOUT, ROCK_OUTLET] * 2)


def open_air_bath():
    """A bathhouse whose baths all lie in the open: a low house to undress, wash and rest in, and behind it for men and for women a walled garden with a
    great bath among rocks, a tub of hinoki under a roof on four posts, a sauna, a cold plunge and seats to cool down on."""
    b = Build("open_air_bath", 51, 20 + HALL, 58, 61)
    cx, half = 25, 21
    x0, x1, z0, house = cx - half, cx + half, 5, 27
    plaster, tile = "smooth_sandstone", KAWARA
    top = HALL + 1
    b.paper = "white"
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, house + 1, BASE)
    b.box(x0, 0, z0, x1, 0, house, "stone_bricks")
    b.box(x0, 1, z0, x1, 1, house, FLOOR)
    side = ["glazed", "koshi", "high", "high", "high", "high"]
    b.storey(x0, z0, x1, house, 1, {"north": ([0, 3, 6, 9, 12, 15, 18, 24, 27, 30, 33, 36, 39, 42],
                                              ["glazed", "koshi", "glazed", "glazed", "koshi", "glazed", "open", "glazed", "koshi", "glazed", "glazed", "koshi", "glazed"]),
                                    "south": (list(range(0, 43, 6)), ["high"] * 7), "west": ([0, 4, 8, 12, 15, 18, 22], side),
                                    "east": ([0, 4, 7, 10, 14, 18, 22], side[::-1])}, height=HALL, plaster=plaster)
    for x in range(cx - 2, cx + 3):
        b.box(x, 5, z0, x, top, z0, MOD + "lattice_window", facing="north")
        b.put(x, 4, z0, MOD + "noren", facing="north")
    b.box(cx - 5, 1, z0, cx + 5, 1, z0 + 6, STONE)
    wall, bath = z0 + 8, z0 + 14
    b.box(cx, 2, wall, cx, top, house - 1, plaster)
    b.box(x0 + 1, 2, wall, x1 - 1, top, wall, "dark_oak_planks")
    b.box(cx - 1, 2, wall - 2, cx + 1, 2, wall - 2, BEAM)
    b.put(cx, 2, wall - 2, MOD + "bath_counter", facing="north")
    b.person(cx, 2, wall - 1, MOD + "banto")
    b.put(cx, 4, wall - 1, MOD + "bath_clock", facing="north")
    b.hang(cx, top, z0 + 3, "red")
    for x in (cx - 13, cx + 13):
        b.tatami(x - 6, 1, z0 + 1, x + 6, 1, z0 + 5)
        for dx in (-4, 0, 4):
            b.table(x + dx, 2, z0 + 3, x + dx, tuple(SIDES))
            b.hang(x + dx, top, z0 + 3)
    for u in (4, 5):
        b.locker(cx - u, 2, z0 + 1, "south", "shoe_locker")
        b.locker(cx + u, 2, z0 + 1, "south", "shoe_locker")
    b.put(x1 - 4, 2, wall - 2, MOD + "shop_counter", facing="north")
    for x in (x1 - 5, x1 - 3):
        b.put(x, 2, wall - 2, BEAM)
    b.put(x1 - 5, 3, wall - 2, "potted_bamboo")
    b.person(x1 - 4, 2, wall - 1, MOD + "shopkeeper")
    for x in range(x0 + 2, x0 + 7):
        b.put(x, 2, wall - 1, MOD + "rest_chair", facing="north")
    yard, last = house + 1, 55
    for kind, sgn, tiles, mosaic in BATH_SIDES:
        tiles, mosaic = MOD + tiles, MOD + mosaic
        outward, inward = ("west", "east") if sgn < 0 else ("east", "west")

        def X(u, sgn=sgn):
            return cx + sgn * u

        changing_room(b, X, sgn, kind, wall, bath, half - 1, top, mosaic)
        # Everybody washes under the roof first.
        b.box(X(1), 1, bath + 1, X(20), 1, house - 1, tiles)
        for u in range(6, 20, 2):
            washing_place(b, X(u), bath + 1, "north", "south")
        washing_wall(b, X, 6, 18, bath + 5, mosaic)
        for u in (4, 12, 18):
            b.hang(X(u), top, bath + 4)
        for u in (2, 3):
            b.box(X(u), 2, house, X(u), 3, house, AIR)
            b.leaf(X(u), 2, house, "south", "left" if (u == 3) == (sgn > 0) else "right", "sliding_door")
            b.put(X(u), 4, house, MOD + "noren", facing="north")
        # The garden: the great bath among rocks, and a tub of hinoki under a roof of its own.
        b.box(X(1), 1, yard, X(22), 1, last - 1, BASE)
        lo, hi = sorted((X(8), X(22)))
        b.pool(lo, 41, hi, last - 1, 1, (X(13), last - 1), MOD + "natural_stone_bath_rim", MOD + "river_stones")
        rocks(b, X, 8, 22, 41, last - 1, {(u, last - 1) for u in (12, 13, 14)} | {(8, z) for z in range(42, last)})
        for u in (11, 15, 19):
            b.put(X(u), 0, 48, "sea_lantern")
        # An island of stones breaks the great surface.
        b.box(X(12), 1, 46, X(13), 1, 47, MOD + "natural_stone_bath_rim")
        b.pools[-1] = (b.pools[-1][0], b.pools[-1][1] - 4)
        b.put(X(12), 2, 46, MOD + "bath_boulder", facing="north")
        b.put(X(13), 2, 47, MOD + "stone_lantern")
        lo, hi = sorted((X(1), X(7)))
        b.pool(lo, 45, hi, last - 1, 1, (X(4), last - 1), MOD + "hinoki_planks", "stone_bricks")
        for u, z in ((1, 45), (7, 45), (7, last - 1), (1, last - 1)):
            b.box(X(u), 2, z, X(u), 5, z, POST, axis="y")
        for u in range(1, 9):
            for z in range(44, last):
                edge = u == 8 or z == 44
                b.put(X(u), 6, z, tile[2] if edge else BEAM, **({"type": "bottom"} if edge else {}))
                if not edge:
                    b.put(X(u), 7, z, tile[2], type="bottom")
        for z in (47, 51):
            b.lamp(X(4), 5, z)
        # The sauna and the plunge.
        sauna(b, X, sgn, 16, 21, 30, 35)
        for u in range(15, 23):
            for z in range(29, 37):
                edge = u in (15, 22) or z in (29, 36)
                b.put(X(u), 6, z, tile[2] if edge else tile[0], **({"type": "bottom"} if edge else {}))
        lo, hi = sorted((X(16), X(21)))
        plunge(b, lo, 38, hi, 41)
        for u in range(3, 13, 2):
            b.put(X(u), 2, yard + 6, MOD + "rest_chair", facing="south")
        b.put(X(1), 2, 42, MOD + "stone_lantern")
        garden_fence(b, [(X(23), z) for z in range(yard, last + 1)] + [(X(u), last) for u in range(22, 0, -1)], tile, 4)
        for z in range(yard, last + 1):
            b.put(cx, 1, z, "stone_bricks")
            b.box(cx, 2, z, cx, 5, z, MOD + "sugi_planks")
            b.put(cx, 6, z, tile[2], type="bottom")
        b.garden(*(v for pair in zip(sorted((X(22), X(22))), (yard, last - 1)) for v in pair), 0.7)
        b.targets += [(X(12), 2, bath - 1), (X(3), 2, bath + 3), (X(2), 2, yard + 1), (X(4), 2, 43), (X(14), 2, 40), (X(15), 2, 33)]
    b.ceiling(x0, z0, x1, house, top + 1)
    b.rafters(x0, z0, x1, house, top + 1, "north")
    ridge = b.roof(x0 - 2, z0 - 2, x1 + 2, house, top + 2, tile, "x", hip=5, gentle=10, plaster=plaster)
    for x in (cx - 12, cx + 12):
        steam_vent(b, x - 3, 18, x + 3, 22, tile, plaster)
    # Porch.
    b.box(cx - 3, 1, 0, cx + 3, 1, z0 - 1, STONE)
    for x in (cx - 4, cx + 4):
        b.put(x, 1, 1, STONE)
        b.box(x, 2, 1, x, 5, 1, POST, axis="y")
        b.box(x, 6, 1, x, 6, z0 - 1, "stripped_dark_oak_log", axis="z")
    b.box(cx - 4, 6, 1, cx + 4, 6, 1, "stripped_dark_oak_log", axis="x")
    for x in range(cx - 5, cx + 6):
        for z in range(0, 4):
            edge = z == 0 or abs(x - cx) == 5
            b.put(x, 7, z, tile[2] if edge else tile[0], **({"type": "bottom"} if edge else {}))
    b.lamp(cx, 5, 1, "red")
    b.mark(cx - 6, 4, z0 - 1, "north")
    b.mark(cx + 6, 4, z0 - 1, "north")
    # One line comes in low behind the fence and divides to the four baths.
    garden_outlets(b, cx, last, 4, 13, 0)
    for x, text in ((cx - 15, "大岩風呂"), (cx - 3, "檜の湯"), (cx + 3, "檜の湯"), (cx + 15, "大岩風呂")):
        b.sign(x, 3, last - 1, "north", text, "spruce", wall=True)
    b.garden(0, 2, 2, last + 1, 0.6)
    b.garden(b.w - 3, 2, b.w - 1, last + 1, 0.6)
    b.garden(3, 1, cx - 7, 2, 0.7)
    b.garden(cx + 7, 1, b.w - 4, 2, 0.7)
    for x in (cx - 7, cx + 7):
        b.put(x, 1, 1, STONE)
        b.put(x, 2, 1, MOD + "stone_lantern")
    b.door = cx
    b.save()


def stone_room(b, x0, z0, x1, z1, door, tile, sign_side):
    """A wide room of warm stones (ganbanyoku) beside a rest hall, closed and warm: two rows of stone beds, seats and water between the turns. door is the
    side of the hall it opens to."""
    wall = x1 if door == "east" else x0
    b.box(x0 - (door == "east"), 1, z0 - 1, x1 + (door == "west"), 1, z1 + 1, BASE)
    b.box(x0, 0, z0, x1, 0, z1, "stone_bricks")
    keep = {k: v for k, v in b.cells.items() if k[0] == wall and k[1] > 1}
    fronts = {"north": ([0, 3, 6, 9], ["high"] * 3), "south": ([0, 3, 6, 9], ["plaster"] * 3)}
    long = [round(i * (z1 - z0) / 4) for i in range(5)]
    fronts["west"] = fronts["east"] = (long, ["high", "plaster", "high", "plaster"])
    b.storey(x0, z0, x1, z1, 1, fronts, height=3, panel=NAMAKO)
    b.cells.update(keep)
    b.box(x0 + 1, 1, z0 + 1, x1 - 1, 1, z1 - 1, FLOOR)
    b.clear_box(x0 + 1, 2, z0 + 1, x1 - 1, 4, z1 - 1)
    middle = (z0 + z1) // 2
    b.put(wall, 1, middle, FLOOR)
    b.box(wall, 2, middle - 1, wall, 4, middle + 1, SHIKKUI)
    b.leaf(wall, 2, middle, door, "left", "sliding_door")
    out = 1 if door == "east" else -1
    b.sign(wall + out, 3, middle + 1, door, "岩盤浴", "spruce", wall=True)
    for x in range(x0 + 2, x1, 2):
        b.stone_bath(x, z1 - 3, 2, "south")
        b.stone_bath(x, z0 + 3, 2, "north")
    for x in range(x0 + 1, x1, 2):
        for z in (z0 + 1, z1 - 1):
            b.put(x, 2, z, MOD + "andon")
    far = x0 + 1 if door == "east" else x1 - 1
    for z in (middle - 1, middle, middle + 1):
        b.put(far, 2, z, MOD + "rest_chair", facing=door)
    b.put(far - 1 if door == "west" else far + 1, 2, middle + 2, "water_cauldron", level=3)
    b.lamp((x0 + x1) // 2, 4, middle)
    b.targets.append(((x0 + x1) // 2, 2, middle))


def spa_palace():
    """The greatest bathhouse of all, for two springs, where everything is large: a front hall open to the roof with a gallery of rest halls round it, a
    dining hall and a room of eight warm stones on either side, and for men and for women a changing room for a crowd, a hall with a tub sixteen blocks
    long, a tub of bubbles, jets and an electric bath, a tub of herbs, washing places in rows, and a garden with a great bath among rocks, a tub of
    hinoki, sitting baths, a sauna for a whole party and cold plunges."""
    cx, half = 37, 33
    b = Build("spa_palace", 75, 34 + HALL, 75, 77)
    plaster = SHIKKUI
    fx0, fx1 = cx - 26, cx + 26
    hx0, hx1 = cx - half, cx + half
    upper, eaves, high = HALL + 2, HALL + 2 + STOREY + 1, HALL + 1
    front, wall, bath, tubs, outer, last = 4, 20, 28, 48, 49, 72
    b.box(hx0 - 1, 1, 3, hx1 + 1, 1, outer + 1, BASE)
    b.box(hx0, 0, front, hx1, 0, outer, "stone_bricks")
    b.box(hx0, 1, wall, hx1, 1, outer, FLOOR)
    b.box(fx0, 1, front, fx1, 1, wall, FLOOR)
    # Bath halls first, so that the taller front stands before them.
    beam = [0, 4, 8, 12, 16, 20, 24, 29]
    b.storey(hx0, wall, hx1, outer, 1, {"south": (list(range(0, 67, 6)), ["high"] * 11), "north": (list(range(0, 67, 6)), ["plaster"] * 11),
                                        "west": (beam, ["high"] * 7), "east": (beam, ["high"] * 7)}, height=high, plaster=plaster, panel=NAMAKO)
    b.box(cx, 2, wall, cx, high + 1, outer - 1, plaster)
    b.ceiling(hx0, wall, hx1, outer, high + 2)
    # The front: two storeys of glazed bays under one roof.
    posts = [0, 4, 8, 12, 16, 20, 23, 29, 32, 36, 40, 44, 48, 52]
    sides = ([0, 4, 8, 12, 16], ["glazed", "koshi", "glazed", "koshi"])
    b.storey(fx0, front, fx1, wall, 1, {"north": (posts, ["glazed", "koshi", "glazed", "koshi", "glazed", "plaster", "open", "plaster", "glazed", "koshi", "glazed", "koshi", "glazed"]),
                                        "south": (posts, ["plaster"] * 13), "east": sides, "west": sides}, height=HALL, plaster=plaster, panel=NAMAKO)
    b.box(fx0 + 1, 2, front + 1, fx1 - 1, HALL + 1, wall - 1, AIR)
    b.box(fx0, upper, front, fx1, upper, wall, FLOOR)
    b.storey(fx0, front, fx1, wall, upper, {"north": (posts, ["veranda", "shoji"] * 3 + ["glazed"] + ["shoji", "veranda"] * 3), "south": (posts, ["plaster"] * 13),
                                            "east": sides, "west": sides}, height=STOREY, plaster=plaster)
    b.box(fx0 + 1, upper + 1, front + 1, fx1 - 1, upper + STOREY, wall - 1, AIR)
    b.box(fx0, upper, front, fx1, upper, front, "stripped_dark_oak_log", axis="x")
    b.railing(fx0, front, fx1, wall, upper, "north", 1)
    for p in range(0, 53, 4):
        if p != 24 and p != 28:
            x = fx0 + p
            b.box(x, 2, front - 1, x, upper - 1, front - 1, POST, axis="y")
            b.box(x, upper + 1, front - 1, x, eaves - 1, front - 1, POST, axis="y")
    b.box(fx0, eaves, front - 1, fx1, eaves, front - 1, BEAM)
    for p in range(2, 52, 4):
        if abs(p - 26) > 4:
            b.hang(fx0 + p, upper - 1, front - 1, "red")
        b.lamp(fx0 + p, eaves - 1, front - 1, "white")
    # The hall in the middle rises through both storeys to its lamps.
    b.box(cx - 9, upper, front + 1, cx + 9, upper, wall - 6, AIR)
    for x in range(cx - 10, cx + 11):
        b.put(x, upper + 1, wall - 5, "dark_oak_fence")
    for z in range(front + 1, wall - 5):
        for x in (cx - 10, cx + 10):
            b.put(x, upper + 1, z, "dark_oak_fence")
    for x in (cx - 10, cx + 10):
        for z in (front + 1, front + 6, wall - 5):
            b.box(x, 2, z, x, eaves - 1, z, POST, axis="y")
        b.box(x, upper, front + 1, x, upper, wall - 5, "stripped_dark_oak_log", axis="z")
    b.box(cx - 10, upper, wall - 5, cx + 10, upper, wall - 5, "stripped_dark_oak_log", axis="x")
    for x, drop in ((cx - 6, 2), (cx, 4), (cx + 6, 2)):
        b.box(x, eaves - drop, front + 6, x, eaves - 1, front + 6, "chain", axis="y")
        b.lamp(x, eaves - drop - 1, front + 6, "red")
    b.box(cx - 8, 1, front, cx + 8, 1, front + 9, STONE)
    # The long desk, with a clock on the wall behind it.
    b.box(cx - 4, 2, front + 9, cx + 4, 2, front + 9, BEAM)
    for x in (cx - 2, cx + 2):
        b.put(x, 2, front + 9, MOD + "bath_counter", facing="north")
        b.person(x, 2, front + 10, MOD + "banto")
    b.put(cx - 4, 3, front + 9, "potted_cherry_sapling")
    b.put(cx + 4, 3, front + 9, "potted_flowering_azalea_bush")
    b.put(cx, 5, wall - 1, MOD + "bath_clock", facing="north")
    b.mark(cx, 3, wall - 1, "north", True)
    b.put(cx, 3, front + 9, MOD + "andon")
    for x in (cx - 8, cx - 3, cx + 3, cx + 8):
        b.hang(x, upper - 1, wall - 3)
        b.lamp(x, eaves - 1, wall - 3, "white")
    for u in range(5, 9):
        b.locker(cx - u, 2, front + 1, "south", "shoe_locker")
        b.locker(cx + u, 2, front + 1, "south", "shoe_locker")
    for sgn in (-1, 1):
        a, c = sorted((cx + sgn * 12, cx + sgn * 25))
        # Below: a wide hall of mats to rest on; above it, up the stairs, another with a view of the street.
        b.tatami(a, 1, front + 1, c, 1, front + 11)
        for x in range(a + 2, c, 4):
            for z in (front + 3, front + 7, front + 10):
                b.table(x, 2, z, x + z, tuple(SIDES) if z < front + 10 else ("west", "east"))
        b.tatami(a, upper, front + 1, c, upper, front + 11)
        for x in range(a + 2, c, 4):
            for z in (front + 3, front + 8):
                b.table(x, upper + 1, z, x + z, tuple(SIDES))
        for x in range(a + 2, c, 5):
            b.hang(x, HALL + 1, front + 6, "white")
            b.lamp(x, eaves - 1, front + 6, "white")
        for x in range(cx + 12, cx + 25, 2) if sgn > 0 else range(cx - 24, cx - 11, 2):
            b.put(x, 2, wall - 1, MOD + "rest_chair", facing="north")
        start = cx + sgn * (12 + upper - 2)
        b.stairs_up(start, 1, wall - 3 if sgn < 0 else wall - 4, "east" if sgn < 0 else "west", rise=upper - 1, width=1)
        b.stairs_up(start, 1, wall - 4 if sgn < 0 else wall - 3, "east" if sgn < 0 else "west", rise=upper - 1, width=1)
        b.targets += [(cx + sgn * 13, upper + 1, front + 11), (cx + sgn * 13, 2, front + 12), (cx + sgn * 5, upper + 1, wall - 3)]
    # Milk and steamed food after the bath.
    for x in (cx - 8, cx + 8):
        b.put(x, 2, front + 12, MOD + "shop_counter", facing="north")
        b.put(x - 1, 2, front + 12, BEAM)
        b.put(x + 1, 2, front + 12, BEAM)
        b.put(x - 1, 3, front + 12, "potted_bamboo")
        b.person(x, 2, front + 13, MOD + "shopkeeper")
    b.ceiling(fx0, front, fx1, wall, eaves)
    b.rafters(fx0, front - 1, fx1, wall, eaves, "north")
    # The two halls of baths.
    for kind, sgn, tiles, mosaic in BATH_SIDES:
        tiles, mosaic = MOD + tiles, MOD + mosaic
        outward, inward = ("west", "east") if sgn < 0 else ("east", "west")

        def X(u, sgn=sgn):
            return cx + sgn * u

        def tub(a, c, z, back, spout, material, **looks):
            lo, hi = sorted((X(a), X(c)))
            b.pool(lo, z, hi, back, 1, (X(spout), back), material, **looks)

        changing_room(b, X, sgn, kind, wall, bath, half - 1, high + 1, mosaic, springs=2)
        for u in range(9, 31, 3):
            b.put(X(u), 2, bath - 1, MOD + "wash_faucet", facing="north", open=False)
            b.put(X(u), 3, bath - 1, MOD + "wash_mirror", facing="north")
        b.box(X(1), 1, bath + 1, X(32), 1, tubs, tiles)
        tub(2, 19, tubs - 10, tubs, 15, MOD + "hinoki_planks", floor=MOD + "green_mosaic_tile")
        tub(19, 26, tubs - 10, tubs, 22, MOD + "mosaic_tile", floor=MOD + "aqua_hexagon_tile", vibra="back")
        b.jets([(X(u), tubs - 10) for u in (20, 22)], 1, "south")
        tub(26, 32, tubs - 10, tubs, 29, MOD + "natural_stone_bath_rim", floor=MOD + "river_stones", herbs=True)
        b.electric(X(23), X(26), tubs - 9, 1, MOD + "mosaic_tile")
        for u in (5, 10, 15):
            b.put(X(u), 0, tubs - 5, "sea_lantern")
        # Mount Fuji over the great tub.
        for u in range(1, 33):
            for h in range(2, high + 2):
                away = abs(u - 10.5)
                if h == 2 or u > 19:
                    block = mosaic if h < 4 else MOD + "sugi_planks"
                elif away <= (high + 1 - h) * 1.6 + .5:
                    block = "snow_block" if h >= high - 1 else "blue_concrete"
                else:
                    block = "light_blue_concrete"
                b.put(X(u), h, tubs, block)
        for u, text in ((4, "大湯"), (20, "泡の湯"), (27, "薬草湯")):
            b.sign(X(u), 4, tubs - 1, "north", text, "spruce", wall=True)
        for u in range(6, 32, 2):
            washing_place(b, X(u), bath + 1, "north", "south")
        washing_wall(b, X, 5, 19, bath + 5, mosaic)
        lo, hi = sorted((X(23), X(31)))
        plunge(b, lo, bath + 4, hi, bath + 7)
        for z in (bath + 5, tubs - 6):
            for u in (5, 13, 21, 28):
                b.hang(X(u), high + 1, z)
        # Out to the garden, past the end of the great tub.
        b.clear_box(X(1), 2, tubs, X(1), 3, tubs)
        b.leaf(X(1), 2, outer, "south", "left" if sgn > 0 else "right", "sliding_door")
        b.targets += [(X(11), 2, bath - 2), (X(4), 2, bath + 3), (X(21), 2, bath + 6), (X(10), 2, tubs - 11), (X(29), 2, tubs - 11)]
        # Garden: a sauna for a whole party with its plunge, and at the far end the second spring among rocks and in hinoki.
        b.box(X(1), 1, outer + 1, X(34), 1, last - 1, BASE)
        sauna(b, X, sgn, 21, 32, 52, 58)
        for u in range(20, 34):
            for z in range(51, 60):
                edge = u in (20, 33) or z in (51, 59)
                b.put(X(u), 6, z, KAWARA[2] if edge else KAWARA[0], **({"type": "bottom"} if edge else {}))
        lo, hi = sorted((X(12), X(18)))
        plunge(b, lo, 54, hi, 58)
        tub(13, 30, 61, last - 1, 16, MOD + "natural_stone_bath_rim", floor=MOD + "river_stones", spring=1)
        rocks(b, X, 13, 30, 61, last - 1, {(u, last - 1) for u in (15, 16, 17)} | {(13, z) for z in range(62, last)})
        for u in (17, 22, 27):
            b.put(X(u), 0, 66, "sea_lantern")
        b.box(X(17), 1, 66, X(18), 1, 67, MOD + "natural_stone_bath_rim")
        b.pools[-1] = (b.pools[-1][0], b.pools[-1][1] - 4)
        b.put(X(17), 2, 66, MOD + "stone_lantern")
        b.box(X(18), 2, 67, X(18), 3, 67, MOD + "bath_boulder", facing="north")
        tub(1, 11, 62, last - 1, 6, MOD + "hinoki_planks", floor="stone_bricks", spring=1)
        for u, z in ((1, 62), (11, 62), (11, last - 1), (1, last - 1)):
            b.box(X(u), 2, z, X(u), 5, z, POST, axis="y")
        for u in range(1, 13):
            for z in range(61, last):
                edge = u == 12 or z == 61
                b.put(X(u), 6, z, KAWARA[2] if edge else BEAM, **({"type": "bottom"} if edge else {}))
                if not edge:
                    b.put(X(u), 7, z, KAWARA[2], type="bottom")
        for u in (4, 8):
            for z in (64, 68):
                b.lamp(X(u), 5, z)
        # Sitting baths against the hall: the trough of the first spring passes behind them and fills them on its way.
        for u in (16, 17, 18, 19):
            b.put(X(u), 2, outer + 2, MOD + "sitting_bath", facing="south")
            b.tags[X(u), 2, outer + 2] = compound([named(TAG_BYTE, "town_flume", b"\1"), named(TAG_INT, "town_spring", struct.pack(">i", 0))])
            b.put(X(u), 1, outer + 3, MOD + "mikage_bath_rim")
        for u in range(3, 10, 2):
            b.put(X(u), 2, 57, MOD + "rest_chair", facing="south")
        b.put(X(1), 2, 60, MOD + "stone_lantern")
        b.put(X(32), 2, 60, MOD + "stone_lantern")
        garden_fence(b, [(X(35), z) for z in range(outer + 2, last + 1)] + [(X(u), last) for u in range(34, 0, -1)], KAWARA)
        for z in range(outer + 1, last + 1):
            b.put(cx, 1, z, "stone_bricks")
            b.box(cx, 2, z, cx, 5, z, MOD + "sugi_planks")
            b.put(cx, 6, z, KAWARA[2], type="bottom")
        b.targets += [(X(3), 2, 52), (X(12), 2, 53), (X(20), 2, 55), (X(26), 2, 55), (X(12), 2, 60), (X(31), 2, 66)]
    roofed = dict(b.cells)
    for lo, hi in ((hx0 - 1, cx), (cx, hx1 + 1)):
        b.roof(lo, wall, hi, outer, high + 3, GREEN, "z", hip=0, gentle=12, plaster=plaster)
    for x in (cx - 17, cx + 17):
        steam_vent(b, x - 2, bath + 4, x + 2, tubs - 4, GREEN, plaster)
    # The front roof is the higher one where they meet. Under its eaves the gables of the halls stand as they are.
    halls, b.cells = b.cells, {}
    b.roof(fx0 - 2, front - 3, fx1 + 2, wall + 1, eaves + 1, KAWARA, "x", hip=5, gentle=6, plaster=plaster)
    over, b.cells = b.cells, halls
    under = {}
    for x, y, z in over:
        under[x, z] = min(under.get((x, z), y), y)
    b.cells = {k: v for k, v in b.cells.items() if k[2] > wall + 1 or k[1] < high + 3 or k in roofed or k[1] < under.get((k[0], k[2]), 0 if fx0 - 2 <= k[0] <= fx1 + 2 else b.h)}
    b.cells.update({k: v for k, v in roofed.items() if k[2] <= wall + 1})
    crossing_roof(b, fx0 - 2, front - 3, fx1 + 2, wall + 1, eaves + 1, KAWARA, "x", hip=5, gentle=6, plaster=plaster)
    # Where the roof of a hall stands higher than the eaves behind the front roof, its gable goes on down to them.
    for x in range(fx0 - 2, fx1 + 3):
        front_top = max((y for y in range(high + 3, b.h) if (x, y, wall + 1) in b.cells), default=None)
        hall_top = max((y for y in range(high + 3, b.h) if (x, y, wall + 2) in b.cells), default=None)
        if front_top is None or hall_top is None or hall_top <= front_top:
            continue
        name, state = b.cells[x, front_top, wall + 1]
        if name.endswith("_slab") and state.get("type") == "bottom":
            b.cells[x, front_top, wall + 1] = (name, {**state, "type": "double"})
        # A tile in the upper half of its cell needs the gable behind it too.
        for y in range(front_top + 1, hall_top + (b.cells[x, hall_top, wall + 2][1].get("type") == "top")):
            b.soft(x, y, wall + 1, plaster)
    ridge = max(y for (x, y, z) in b.cells if x == cx + 12 and z == front + 7)
    drum_tower(b, cx, front + 7, eaves, ridge - 2, plaster)
    for x in (cx - 17, cx + 17):
        dormer(b, x, front - 2, front + 7, eaves + 2, 5, KAWARA, plaster)
        for y in range(eaves + 1, eaves + 3):
            b.soft(x, y, front + 5, BEAM)
    karahafu(b, cx, plaster)
    b.box(cx - 2, 4, front, cx + 2, 4, front, MOD + "noren", facing="north")
    b.box(cx - 2, 5, front, cx + 2, HALL + 1, front, MOD + "lattice_window", facing="north")
    for x in (cx - 9, cx + 9):
        b.mark(x, 3, front - 1, "north")
    # On one side of the front the warm stones, on the other the dining hall.
    stone_room(b, 1, front + 1, fx0, front + 13, "east", KAWARA, 0)
    b.box(fx1, 1, front, fx1 + 11, 1, front + 14, BASE)
    b.box(fx1, 0, front + 1, fx1 + 10, 0, front + 13, "stone_bricks")
    keep = {k: v for k, v in b.cells.items() if k[0] == fx1 and k[1] > 1}
    b.storey(fx1, front + 1, fx1 + 10, front + 13, 1, {"north": ([0, 3, 7, 10], ["koshi", "glazed", "koshi"]), "south": ([0, 3, 7, 10], ["plaster"] * 3),
                                                       "east": ([0, 3, 6, 9, 12], ["glazed", "koshi", "koshi", "glazed"]), "west": ([0, 6, 12], ["plaster"] * 2)}, height=3, plaster=plaster)
    b.cells.update(keep)
    b.box(fx1 + 1, 1, front + 2, fx1 + 9, 1, front + 12, FLOOR)
    b.clear_box(fx1, 2, front + 6, fx1, 3, front + 8)
    b.box(fx1, 1, front + 6, fx1, 1, front + 8, FLOOR)
    b.box(fx1, 4, front + 6, fx1, 4, front + 8, MOD + "noren", facing="west")
    b.tatami(fx1 + 1, 1, front + 2, fx1 + 9, 1, front + 5)
    b.tatami(fx1 + 1, 1, front + 9, fx1 + 9, 1, front + 12)
    for x in (fx1 + 2, fx1 + 5, fx1 + 8):
        for z in (front + 3, front + 11):
            b.table(x, 2, z, x, ("north", "south"))
    b.box(fx1 + 9, 2, front + 6, fx1 + 9, 2, front + 8, BEAM)
    b.put(fx1 + 9, 3, front + 7, "potted_bamboo")
    b.targets.append((fx1 + 5, 2, front + 7))
    for z in (front + 4, front + 10):
        b.lamp(fx1 + 5, 4, z)
    for lo, hi in ((0, fx0 - 1), (fx1 + 1, b.w - 1)):
        b.ceiling(lo + 1, front + 1, hi - 1, front + 13, 5)
        before = dict(b.cells)
        b.roof(lo, front - 1, hi, front + 15, 6, KAWARA, "z", hip=0, gentle=6, plaster=plaster)
    # Water comes in low, close to the tubs: the first spring from both sides between the halls and the garden, the second from the back.
    for side in (-1, 1):
        edge = cx + side * 37
        x = cx + side * 29
        b.box(x, 2, tubs, x, high + 1, tubs, POST, axis="y")
        b.put(x, 3, tubs - 1, "dark_oak_stairs", facing="south", half="top")
        b.water([[(edge, outer + 1), (cx + side * u, outer + 1), (cx + side * u, z)] for u, z in ((29, tubs - 1), (22, tubs), (15, tubs))],
                [4, 3, 2], mouths=[LOG_SPOUT, MASU, MASU])
    garden_outlets(b, cx, last, 6, 16, 1)
    for x, text in ((cx - 19, "大岩風呂"), (cx - 4, "檜の湯"), (cx + 4, "檜の湯"), (cx + 19, "大岩風呂")):
        b.sign(x, 3, last - 1, "north", text, "spruce", wall=True)
    b.garden(0, front + 16, hx0 - 2, last + 1, 0.6)
    b.garden(hx1 + 2, front + 16, b.w - 1, last + 1, 0.6)
    b.garden(0, 0, cx - 8, 2, 0.7)
    b.garden(cx + 8, 0, b.w - 1, 2, 0.7)
    b.door = cx
    b.save()


def private_bath():
    """Two baths to hire for a family (kashikiri): a small house with a door on either side of the lamp, and behind each an entrance to undress in and a
    room of one's own with a hinoki tub and a place to wash."""
    b = Build("private_bath", 17, 18, 19, 91)
    b.paper = "white"
    cx, x0, x1, z0, z1 = 8, 1, 15, 3, 14
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(x0, 0, z0, x1, 0, z1, "stone_bricks")
    b.box(x0, 1, z0, x1, 1, z1, FLOOR)
    side = ["plaster", "bath", "bath"]
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 5, 7, 9, 11, 14], ["koshi", "open", "plaster", "plaster", "open", "koshi"]), "south": ([0, 3, 7, 11, 14], ["bath"] * 4),
                                 "west": ([0, 4, 8, 11], side), "east": ([0, 3, 7, 11], side[::-1])}, height=4, panel=NAMAKO)
    b.box(cx, 2, z0 + 1, cx, 5, z1 - 1, SHIKKUI)
    for sgn in (-1, 1):
        inward = "east" if sgn < 0 else "west"

        def X(u, sgn=sgn):
            return cx + sgn * u

        b.leaf(X(3), 2, z0, "north", "left", "sliding_door")
        b.box(X(3), 4, z0, X(3), 5, z0, SHIKKUI)
        # The entrance is where one undresses, so its long curtain hangs in front of the door.
        b.curtain(X(3), 4, z0 - 1, "")
        # The entrance, and a wall with a door out of line of the first.
        b.box(X(1), 2, z0 + 4, X(6), 5, z0 + 4, MOD + "sugi_planks")
        b.leaf(X(1), 2, z0 + 4, "south", "left", "sliding_door")
        b.put(X(1), 4, z0 + 4, MOD + "noren", facing="north")
        b.box(X(5), 2, z0 + 3, X(6), 2, z0 + 3, "barrel", facing="north")
        b.box(X(5), 3, z0 + 3, X(6), 3, z0 + 3, MOD + "dressing_basket", facing="north")
        b.report((X(3), z0 + 3), (X(6), z0 + 3), 4, "north")
        b.put(X(6), 2, z0 + 1, MOD + "rest_chair", facing=inward)
        b.put(X(1), 2, z0 + 1, MOD + "andon")
        b.box(X(1), 1, z0 + 5, X(6), 1, z1 - 1, MOD + "hexagon_tile")
        lo, hi = sorted((X(1), X(6)))
        b.pool(lo, z1 - 4, hi, z1 - 1, 1, (X(3), z1 - 1), MOD + "hinoki_planks", MOD + "green_mosaic_tile")
        b.box(X(1), 2, z1 - 1, X(6), 2, z1 - 1, MOD + "mosaic_tile")
        for u in (4, 6):
            washing_place(b, X(u), z0 + 5, "north", "south")
        b.hang(X(2), 5, z0 + 2)
        b.hang(X(3), 5, z0 + 7)
        b.targets += [(X(3), 2, z0 + 2), (X(3), 2, z0 + 7)]
        b.lamp(X(5), 4, z0 - 1, "white")
        b.put(X(5), 5, z0 - 1, BEAM)
    b.ceiling(x0, z0, x1, z1, 6)
    b.rafters(x0, z0, x1, z1, 6, "north")
    b.roof(x0 - 1, z0 - 1, x1 + 1, z1 + 2, 7, KAWARA, "x", hip=3, gentle=6)
    b.box(cx - 5, 1, 0, cx + 5, 1, z0 - 1, STONE)
    b.put(cx, 2, 1, MOD + "stone_lantern")
    b.water([[(cx, b.d - 1), (cx, z1 + 2), (cx + sgn * 3, z1 + 2), (cx + sgn * 3, z1 - 1)] for sgn in (-1, 1)], [2, 2], mouths=[MASU] * 2)
    b.garden(0, 0, 2, 1, 0.8)
    b.garden(14, 0, 16, 1, 0.8)
    b.garden(0, z1 + 2, b.w - 1, b.d - 2, 0.6)
    b.door = cx + 3
    b.save()


def steam_bath():
    """A steam bath house (mushiyu): a hall with the keeper's desk, a cedar room full of steam that everybody shares in bath robes, and behind it, for men
    and for women apart, a small tub to wash the sweat off."""
    b = Build("steam_bath", 23, 30, 29, 92)
    cx, x0, x1, z0, z1 = 11, 2, 20, 4, 24
    plaster, tile = "smooth_sandstone", BARK
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(x0, 0, z0, x1, 0, z1, "stone_bricks")
    b.box(x0, 1, z0, x1, 1, z1, FLOOR)
    side = ["glazed", "koshi", "bath", "bath", "bath"]
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 7, 11, 15, 18], ["glazed", "koshi", "open", "koshi", "glazed"]), "south": ([0, 3, 7, 11, 15, 18], ["bath"] * 5),
                                 "west": ([0, 4, 8, 12, 16, 20], side), "east": ([0, 4, 8, 12, 16, 20], side[::-1])}, height=HALL, plaster=plaster)
    top = HALL + 1
    b.box(cx - 1, 4, z0, cx + 1, 4, z0, MOD + "noren", facing="north")
    b.box(cx - 1, 5, z0, cx + 1, top, z0, MOD + "lattice_window", facing="north")
    b.box(cx - 2, 1, z0, cx + 2, 1, z0 + 3, STONE)
    # The steam room stands in the middle of the hall, its door towards the entrance.
    b.box(cx - 4, 2, z0 + 5, cx + 4, 5, z0 + 10, MOD + "sugi_planks")
    b.box(cx - 3, 2, z0 + 6, cx + 3, 4, z0 + 9, AIR)
    for y, part in ((2, "lower"), (3, "upper")):
        b.put(cx, y, z0 + 5, "spruce_door", half=part, facing="south")
    b.sign(cx + 1, 4, z0 + 4, "north", "蒸し湯", "spruce", wall=True)
    sauna_shower(b, cx - 2, z0 + 4, "north")
    b.box(cx - 3, 2, z0 + 9, cx + 3, 2, z0 + 9, MOD + "sauna_bench", facing="north")
    for x, facing in ((cx - 3, "east"), (cx + 3, "west")):
        b.box(x, 2, z0 + 7, x, 2, z0 + 8, MOD + "sauna_bench", facing=facing)
    for x in (cx - 2, cx + 2):
        b.put(x, 2, z0 + 6, MOD + "sauna_stove", facing="south")
    b.put(cx, 4, z0 + 9, MOD + "sauna_thermometer", facing="north")
    b.put(cx, 5, z0 + 8, "shroomlight")
    b.put(cx - 7, 2, z0 + 3, MOD + "bath_counter", facing="east")
    b.person(cx - 8, 2, z0 + 3, MOD + "banto")
    for x in range(cx + 5, x1):
        b.put(x, 2, z0 + 1, MOD + "rest_chair", facing="south")
    b.put(x1 - 1, 2, z0 + 3, "water_cauldron", level=3)
    for x in (cx - 6, cx + 6):
        b.hang(x, top, z0 + 3)
    b.box(x0 + 1, 2, z0 + 12, x1 - 1, top, z0 + 12, MOD + "sugi_planks")
    b.box(cx, 2, z0 + 13, cx, top, z1 - 1, plaster)
    for kind, sgn, tiles, mosaic in BATH_SIDES:
        tiles, mosaic = MOD + tiles, MOD + mosaic
        inward = "east" if sgn < 0 else "west"

        def X(u, sgn=sgn):
            return cx + sgn * u

        # Round the steam room to the curtains.
        for u in (6, 7):
            b.box(X(u), 2, z0 + 12, X(u), 3, z0 + 12, AIR)
            b.curtain(X(u), 4, z0 + 12, kind + "_")
        for u in (1, 2, 3, 4):
            b.locker(X(u), 2, z0 + 13, "south")
            b.locker(X(u), 3, z0 + 13, "south")
        b.report((X(1), z0 + 13), (X(4), z0 + 13), 4, "south")
        b.box(X(1), 1, z0 + 15, X(8), 1, z1 - 1, tiles)
        b.box(X(1), 2, z1 - 1, X(8), 3, z1 - 1, mosaic)
        lo, hi = sorted((X(1), X(8)))
        b.pool(lo, z1 - 4, hi, z1 - 1, 1, (X(4), z1 - 1), MOD + "mikage_bath_rim", MOD + "mosaic_tile", herbs=True)
        for z in (z0 + 14, z0 + 15):
            b.put(X(8), 2, z, MOD + "wash_faucet", facing=inward, open=False)
            b.put(X(8), 3, z, MOD + "wash_mirror", facing=inward)
            b.put(X(7), 2, z, MOD + "bath_stool", facing=OPPOSITE[inward])
        b.hang(X(4), top, z1 - 5)
        b.targets += [(X(6), 2, z0 + 13), (X(4), 2, z1 - 5)]
    b.targets.append((cx, 2, z0 + 7))
    b.ceiling(x0, z0, x1, z1, top + 1)
    b.rafters(x0, z0, x1, z1, top + 1, "north")
    b.roof(x0 - 2, z0 - 2, x1 + 2, z1 + 2, top + 2, tile, "z", hip=5, gentle=8, plaster=plaster)
    steam_vent(b, cx - 2, z0 + 6, cx + 2, z0 + 12, tile, plaster)
    b.box(cx - 2, 1, 0, cx + 2, 1, z0 - 1, STONE)
    for x in (cx - 5, cx + 5):
        b.put(x, 1, 1, STONE)
        b.put(x, 2, 1, MOD + "stone_lantern")
        b.mark(x, 4, z0 - 1, "north")
    b.water([[(cx, b.d - 1), (cx, z1 + 2), (cx + sgn * 4, z1 + 2), (cx + sgn * 4, z1 - 1)] for sgn in (-1, 1)], [2, 2], mouths=[ROCK_OUTLET] * 2)
    b.garden(0, 1, cx - 4, 2, 0.6)
    b.garden(cx + 4, 1, b.w - 1, 2, 0.6)
    b.garden(0, 3, 0, z1 + 1, 0.5)
    b.garden(b.w - 1, 3, b.w - 1, z1 + 1, 0.5)
    b.door = cx
    b.save()


def foot_cafe():
    """A tea house round a long foot bath (ashiyu): guests sit on the boards along the water with their tea, under an open roof."""
    b = Build("foot_cafe", 21, 16, 17, 93)
    cx = 10
    x0, x1 = 2, 18
    tile = GREEN
    b.paper = "red"
    b.box(1, 1, 1, 19, 1, 14, STONE)
    # The kitchen at the back.
    b.box(x0, 1, 10, x1, 1, 14, FLOOR)
    b.storey(x0, 10, x1, 14, 1, {"north": ([0, 3, 8, 13, 16], ["koshi", "open", "open", "koshi"]), "south": ([0, 4, 8, 12, 16], ["wood"] * 4), "west": ([0, 4], ["wood"]),
                                 "east": ([0, 4], ["wood"])}, plaster="smooth_sandstone")
    for a, c in ((x0 + 4, x0 + 7), (x0 + 9, x0 + 12)):
        b.box(a, 4, 10, c, 4, 10, MOD + "noren", facing="north")
        b.box(a, 2, 11, c - 1, 2, 11, BEAM)
    b.put(cx - 3, 3, 11, "potted_azalea_bush")
    b.put(cx + 2, 2, 11, MOD + "shop_counter", facing="north")
    b.person(cx + 2, 2, 12, MOD + "shopkeeper")
    b.box(x1 - 1, 2, 13, x1 - 1, 3, 13, "barrel", facing="west")
    b.put(x0 + 1, 2, 13, "water_cauldron", level=3)
    b.lamp(cx - 4, 4, 12)
    b.lamp(cx + 4, 4, 12)
    # The long bath, with boards to sit on along both sides and tables between the seats.
    b.pool(4, 5, 16, 8, 1, (4, 6), MOD + "mikage_bath_rim", MOD + "green_mosaic_tile", feet=True)
    for x in range(4, 17):
        b.put(x, 1, 4, MOD + "hinoki_planks")
        if x % 4 == 2:
            b.put(x, 2, 4, MOD + "chabudai", facing="north")
        else:
            b.put(x, 2, 4, "spruce_slab", type="bottom")
        if x not in (4, 10, 16):
            b.put(x, 2, 9, "spruce_slab", type="bottom")
    for x in (3, 10, 17):
        for z in (3, 9):
            b.box(x, 2, z, x, 4, z, POST, axis="y")
    b.box(3, 5, 3, 17, 5, 3, "stripped_dark_oak_log", axis="x")
    b.box(3, 5, 9, 17, 5, 9, "stripped_dark_oak_log", axis="x")
    for x in (3, 10, 17):
        b.box(x, 5, 4, x, 5, 8, "stripped_dark_oak_log", axis="z")
    b.lamp(10, 4, 5)
    b.lamp(10, 4, 8)
    for x in (5, 8, 12, 15):
        b.lamp(x, 4, 3)
    # A screen against the wind at the end of the water carries the analysis.
    b.box(17, 2, 4, 17, 4, 8, MOD + "sugi_planks")
    b.report((16, 5), (16, 8), 3, "west")
    b.ceiling(x0, 10, x1, 14, 5)
    b.roof(1, 1, 19, 15, 6, tile, "x", hip=3, gentle=8)
    b.sign(9, 4, 3, "north", "足湯", "spruce")
    b.water([[(0, b.d - 1), (0, 6), (4, 6)]], [2], mouths=[MASU])
    for y in range(6, b.h):
        for z in range(b.d):
            b.clear(0, y, z)
    b.targets += [(12, 2, 2), (2, 2, 3)]
    b.garden(20, 0, 20, 15, 0.8)
    b.garden(0, 0, 0, 5, 0.6)
    # The flume shades the strip beside the kitchen from every lamp.
    b.put(0, 2, 11, "light", level=9, waterlogged=False)
    b.door = 10
    b.save()


# --- shops and small buildings --------------------------------------------------------------------------------------------------------------

def shop(name, goods, plaster, tile, seed, gable=False):
    """A shop with an open front under a deep pent roof and a low latticed upper storey."""
    b = Build(name, 13, 18, 12, seed)
    b.paper = "red" if goods == "noodles" else "white"
    panel = NAMAKO if goods == "gifts" else YAKISUGI
    x0, x1, z0, z1 = 2, 10, 3, 9
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, BASE)
    b.box(x0, 1, z0, x1, 1, z1, "spruce_planks")
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 3, 5, 8], ["open", "open", "open"]) if goods == "sweets" else ([0, 2, 6, 8], ["koshi", "open", "koshi"]),
                                "south": ([0, 4, 8], ["window", "window"]), "east": ([0, 3, 6], ["plaster", "glazed"]),
                                "west": ([0, 3, 6], ["glazed", "plaster"])}, plaster=plaster, panel=panel)
    b.box(x0, 5, z0, x1, 5, z1, BEAM)
    front = ["koshi", "shoji", "koshi"]
    b.storey(x0, z0, x1, z1, 5, {"north": ([0, 2, 6, 8], front), "south": ([0, 4, 8], ["glazed", "glazed"]), "east": ([0, 3, 6], ["glazed", "glazed"]),
                                "west": ([0, 3, 6], ["glazed", "glazed"])}, height=2, plaster=plaster)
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
        # Buns and eggs steam at the back; milk and pudding stand by the counter.
        for x in (cx - 2, cx - 1, cx + 1, cx + 2):
            b.put(x, 2, z0 + 2, BEAM)
        b.put(cx, 2, z0 + 2, MOD + "shop_counter", facing="north")
        b.put(cx - 2, 3, z0 + 2, "cake")
        b.put(cx + 2, 3, z0 + 2, "potted_cherry_sapling")
        for x in (x0 + 1, x0 + 2, x1 - 1):
            b.put(x, 2, z1 - 1, "magma_block")
            b.put(x, 3, z1 - 1, MOD + "food_steamer", facing="north")
        b.box(cx, 2, z1 - 1, cx + 1, 3, z1 - 1, "barrel", facing="north")
        b.person(cx, 2, z0 + 3, MOD + "shopkeeper")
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
        b.put(cx, 2, z0 + 3, MOD + "shop_counter", facing="north")
        b.put(cx - 1, 2, z0 + 3, BEAM)
        b.put(cx - 1, 3, z0 + 3, "potted_flowering_azalea_bush")
        b.put(cx + 1, 2, z0 + 3, BEAM)
        b.person(cx, 2, z0 + 4, MOD + "shopkeeper")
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
    """A workshop where the yunohana raked from the town's troughs is dried."""
    b = Build("keeper_hut", 11, 12, 12, 41)
    x0, x1, z0, z1 = 2, 8, 3, 9
    b.box(x0 - 1, 1, z0 - 1, x1 + 1, 1, z1 + 1, "cobblestone")
    b.box(x0, 1, z0, x1, 1, z1, "spruce_planks")
    b.storey(x0, z0, x1, z1, 1, {"north": ([0, 2, 6], ["wood", "open"]), "south": ([0, 3, 6], ["wood", "wood"]), "east": ([0, 3, 6], ["wood", "koshi"]),
                                "west": ([0, 3, 6], ["koshi", "wood"])}, panel="spruce_planks", post="stripped_spruce_log")
    b.box(x0 + 1, 2, z1 - 1, x0 + 2, 3, z1 - 1, "barrel", facing="north")
    b.put(x1 - 1, 2, z1 - 1, MOD + "yunohana_block")
    b.put(x1 - 1, 2, z1 - 2, MOD + "wooden_tub")
    b.lamp(x0 + 3, 4, z0 + 4)
    b.ceiling(x0, z0, x1, z1, 5, "spruce_planks")
    b.roof(x0 - 1, z0 - 2, x1 + 1, z1 + 2, 6, BARK, "z", hip=0, gentle=3, plaster="spruce_planks")
    b.box(x0 + 3, 1, 0, x0 + 5, 1, z0 - 1, STONE)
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
    # The heat exchanger of the reservoir: copper cools the water of a hot spring, magma warms that of a cool one.
    b.put(4, 1, 7, "copper_block")
    b.tags[4, 1, 7] = compound([named(TAG_BYTE, "town_heat", b"\1"), named(TAG_INT, "town_spring", struct.pack(">i", 0))])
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
    big_inn("inn_grand_a", 6, 4, SHIKKUI, KAWARA, True, "red", 2)
    big_inn("inn_grand_b", 5, 5, "smooth_sandstone", KAWARA, False, "brown", 3)
    big_inn("inn_street_a", 4, 3, "red_terracotta", KAWARA, False, "black", 4)
    big_inn("inn_street_b", 4, 3, SHIKKUI, GREEN, True, "green", 5)
    palace_inn()
    garden_inn("inn_garden_a", SHIKKUI, KAWARA, 6)
    garden_inn("inn_garden_b", "smooth_sandstone", RED, 7)
    public_bath("public_bath_a", GREEN, SHIKKUI, 8)
    public_bath("public_bath_b", RED, "smooth_sandstone", 9)
    hillside_bath()
    grand_bath()
    foot_bath()
    spa_palace()
    open_air_bath()
    spa_inn("inn_spa_a", 4, SHIKKUI, GREEN, "green", 71)
    spa_inn("inn_spa_b", 3, "smooth_sandstone", RED, "red", 72)
    private_bath()
    steam_bath()
    foot_cafe()
    shop("shop_sweets", "sweets", SHIKKUI, KAWARA, 12)
    shop("shop_gifts", "gifts", "smooth_sandstone", KAWARA, 13, True)
    shop("shop_noodles", "noodles", SHIKKUI, RED, 14)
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
