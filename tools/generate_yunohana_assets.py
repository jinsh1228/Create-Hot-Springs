"""Block states, models, drops and tags of the crusts and clusters of every kind of yunohana.

The drops of the other kinds follow those of the plain, sulfur yunohana, which are written by hand; the textures come from tools/generate_textures.py.
"""
import json
import math
import pathlib
import random

import yunohana_crust

ROOT = pathlib.Path(__file__).resolve().parent.parent
ID = "japanese_hot_springs:"
ASSETS = ROOT / "src/main/resources/assets/japanese_hot_springs"
DATA = ROOT / "src/main/resources/data"
KINDS = ("iron", "lime", "alum", "silica")
SHAPES = 2
# The turns that stand a cluster on each side of its block.
SIDES = {"up": {}, "down": {"x": 180}, "north": {"x": 90}, "south": {"x": 90, "y": 180}, "east": {"x": 90, "y": 90}, "west": {"x": 90, "y": 270}}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def model(name, art, value):
    write(ASSETS / f"models/block/{name}.json", value)
    write(ROOT / f"art/{art}/{name}.model.json", value)


def renamed(path, kind):
    """A file of the plain yunohana, for another kind."""
    text = path.read_text(encoding="utf-8")
    for name in ("yunohana_cluster", "yunohana_block"):
        text = text.replace(name, f"{kind}_{name}")
    return json.loads(text.replace(f'"{ID}yunohana"', f'"{ID}{kind}_yunohana"'))


def lump(x, z, low, high, wide, deep, axis=None, angle=0):
    """A block of mineral with its middle at x, z, leaning about its foot. The face it stands on is never seen."""
    x0, x1, z0, z1 = max(0, x - wide / 2), min(16, x + wide / 2), max(0, z - deep / 2), min(16, z + deep / 2)
    value = {"from": [x0, low, z0], "to": [x1, high, z1]}
    if angle:
        value["rotation"] = {"origin": [x, low, z], "axis": axis, "angle": angle}
    value["faces"] = {side: {"texture": "#crust"} for side in ("up", "north", "south", "west", "east")}
    return value


def lean(rng, x, z, most):
    """Outward from the middle, as crystals crowd each other aside."""
    dx, dz = x - 8, z - 8
    angle = rng.choice([step for step in (0, 22.5, 45) if step <= most])
    if abs(dx) > abs(dz):
        return "z", -angle if dx > 0 else angle
    return "x", angle if dz > 0 else -angle


def cluster(kind, age, shape):
    """Lumps heaped round a middle one, in the manner of each mineral. They grow in number, breadth and height with the age."""
    rng = random.Random(f"{kind} {age} {shape}")
    top = (3, 5, 7, 10)[age]
    count = (3, 6, 9, 12)[age]
    spread = (1.5, 3, 4.2, 5.4)[age]
    half = lambda value: round(value * 2) / 2
    out = []
    for i in range(count):
        # The middle one first, then round it on two rings.
        ring = 0 if i == 0 else .55 if i <= count // 3 else 1
        turn = i * 2.4 + rng.uniform(-.4, .4) + shape
        x, z = half(8 + math.cos(turn) * spread * ring), half(8 + math.sin(turn) * spread * ring)
        tall = max(1.5, half(top * (1 - .62 * ring) * rng.uniform(.85, 1.1)))
        axis, angle = lean(rng, x, z, 22.5 if ring else 0)
        if kind == "sulfur":
            # Craggy lumps, each with a smaller one on its shoulder.
            wide = half(rng.uniform(2.5, 4) + age * .3)
            out.append(lump(x, z, 0, tall, wide, half(wide * rng.uniform(.7, 1.1)), axis, angle))
            if ring < 1 and age:
                out.append(lump(half(x + rng.choice((-1, 1))), half(z + rng.choice((-1, 1))), 0, max(1.5, tall - 2), wide, wide, "y", rng.choice((0, 22.5, 45))))
        elif kind == "iron":
            # Broken flakes, broad and low, piled at a slant.
            tall = max(1.5, half(tall * .7))
            wide = half(rng.uniform(3, 5) + age * .3)
            out.append(lump(x, z, 0, tall, wide, half(wide * .6), axis, angle))
            out.append(lump(half(x + rng.choice((-1, 1))), z, max(0, tall - 1), tall + .5, wide, half(wide * .8), "y", rng.choice((-22.5, 22.5, 45))))
        elif kind == "lime":
            # Stout stacks, narrower toward the top.
            wide = 3 + (age > 1)
            out.append(lump(x, z, 0, half(tall * .6), wide, wide))
            out.append(lump(half(x + rng.choice((-.5, .5))), half(z + rng.choice((-.5, .5))), half(tall * .6), tall, wide - 1.5, wide - 1.5, "y", rng.choice((0, 22.5))))
        elif kind == "alum":
            # Thin needles in all directions, in a low crust.
            axis, angle = lean(rng, x, z, 45 if ring == 1 else 22.5)
            out.append(lump(x, z, 0, tall + 1.5, 1.5 if ring < 1 else 1, 1.5 if ring < 1 else 1, axis, angle))
            if i % 2 == 0:
                out.append(lump(x, z, 0, half(1 + tall * .25), 3, 2.5, "y", rng.choice((0, 22.5, 45))))
        else:
            # Beads heaped on beads.
            size = half(rng.uniform(2.5, 3.5))
            low = 0
            while low < max(1.5, tall - 1):
                out.append(lump(half(x + rng.choice((-.5, 0, .5))), half(z + rng.choice((-.5, 0, .5))), low, low + size, size, size, "y", rng.choice((0, 22.5, 45))))
                low = half(low + size * .7)
                size = max(1.5, size - .5)
    return out


for kind in ("sulfur",) + KINDS:
    prefix = "" if kind == "sulfur" else kind + "_"
    block, name = prefix + "yunohana_block", prefix + "yunohana_cluster"
    model(block, "yunohana_block" if kind == "sulfur" else "mineral_yunohana", yunohana_crust.model(block))
    write(ASSETS / f"blockstates/{block}.json", {"variants": {"": {"model": f"{ID}block/{block}"}}})
    variants = {}
    for age in range(4):
        for shape in range(SHAPES):
            texture = f"{ID}block/{prefix}yunohana_crust"
            model(f"{name}_{age}_{shape}", "yunohana_cluster" if kind == "sulfur" else "mineral_yunohana",
                  {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"crust": texture, "particle": texture}, "elements": cluster(kind, age, shape)})
        for side, turn in SIDES.items():
            # On the ground and under a ceiling a cluster also stands four ways round.
            turns = [{**turn, "y": y} if y else turn for y in (0, 90, 180, 270)] if side in ("up", "down") else [turn]
            variants[f"age={age},facing={side}"] = [{"model": f"{ID}block/{name}_{age}_{shape}", **turned} for shape in range(SHAPES) for turned in turns]
    write(ASSETS / f"blockstates/{name}.json", {"variants": variants})
    write(ASSETS / f"models/item/{block}.json", {"parent": f"{ID}block/{block}"})
    write(ASSETS / f"models/item/{name}.json", {"parent": f"{ID}block/{name}_3_0", "display": {
        "gui": {"rotation": [30, 225, 0], "translation": [0, 3, 0], "scale": [.95, .95, .95]}}})
    if kind != "sulfur":
        for plain in ("yunohana_block", "yunohana_cluster"):
            write(DATA / f"japanese_hot_springs/loot_table/blocks/{kind}_{plain}.json", renamed(DATA / f"japanese_hot_springs/loot_table/blocks/{plain}.json", kind))

tag = DATA / "minecraft/tags/block/mineable/pickaxe.json"
values = json.loads(tag.read_text(encoding="utf-8"))
values["values"] += [name for kind in KINDS for part in ("block", "cluster") if (name := f"{ID}{kind}_yunohana_{part}") not in values["values"]]
write(tag, values)

# Any kind earns the advancements of the first yunohana and the first crust.
for name, part in (("yunohana", ""), ("yunohana_block", "_block")):
    path = DATA / f"japanese_hot_springs/advancement/{name}.json"
    advancement = json.loads(path.read_text(encoding="utf-8"))
    advancement["criteria"]["c"]["conditions"]["items"] = [{"items": [f"{ID}yunohana{part}"] + [f"{ID}{kind}_yunohana{part}" for kind in KINDS]}]
    write(path, advancement)
