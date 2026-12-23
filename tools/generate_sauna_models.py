#!/usr/bin/env python3
"""Writes the models and blockstates of the sauna stove, bench, ladle and thermometer and of the rest chair (src/main/resources/assets/japanese_hot_springs)."""
import json
import os
import random

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "japanese_hot_springs")
FACES = ["north", "south", "east", "west", "up", "down"]
ROTATION = {"north": 0, "east": 90, "south": 180, "west": 270}


def box(name, a, b, texture, **overrides):
    faces = {face: {"texture": overrides.get(face, texture)} for face in FACES}
    if a[1] == 0:
        faces["down"]["cullface"] = "down"
    return {"name": name, "from": a, "to": b, "faces": faces}


def write(path, data):
    full = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w") as handle:
        json.dump(data, handle, indent=2)
        handle.write("\n")


GLOW = {"neoforge_data": {"block_light": 15, "sky_light": 15}}


def part(name, a, b, texture, only=FACES, **uv):
    """A box with the given faces only. The faces whose uv is not given take that of their place in the block."""
    return {"name": name, "from": a, "to": b, "faces": {face: {"texture": texture, **({"uv": uv[face]} if face in uv else {})} for face in only}}


def rocks():
    """The heap on the stove: three layers of rocks of different sizes and turns, each cut from one quarter of the texture. Always the same heap."""
    rng = random.Random(7)
    heap = []
    layers = [(9.6, [(x, z) for x in (3.9, 6.6, 9.4, 12.1) for z in (3.9, 6.6, 9.4, 12.1)], (2.7, 3.5)),
              (11.7, [(x, z) for x in (4.9, 8, 11) for z in (4.9, 8, 11.1)], (2.7, 3.7)),
              (13.6, [(6.3, 7.1), (9.5, 6.4), (8.3, 9.8)], (2.4, 3))]
    for floor, places, (small, large) in layers:
        for x, z in places:
            w, d = rng.uniform(small, large), rng.uniform(small, large)
            h = rng.uniform(2.1, 2.9) if floor < 13 else rng.uniform(1.6, 2.2)
            x, z, y = x + rng.uniform(-.35, .35), z + rng.uniform(-.35, .35), floor + rng.uniform(-.2, .3)
            qx, qy = rng.choice(((0, 0), (0, 0), (8, 0), (8, 0), (0, 8), (8, 8)))
            u, v = qx + rng.uniform(0, 7.9 - w), qy + rng.uniform(0, max(0, 4.8 - d))
            rock = part("rock", [round(c, 2) for c in (x - w / 2, y, z - d / 2)], [round(c, 2) for c in (x + w / 2, y + h, z + d / 2)], "#stones",
                        up=[u, v, u + w, v + d], down=[u, v, u + w, v + d],
                        **{face: [u, qy + 8 - h, min(qx + 8, u + (w if face in ("north", "south") else d)), qy + 8] for face in ("north", "south", "east", "west")})
            # The fire is under the lowest rocks: the higher ones show less of the glowing foot of their quarter.
            lift = {9.6: 0, 11.7: 1.2, 13.6: 2.2}[floor]
            for side in ("north", "south", "east", "west"):
                rock["faces"][side]["uv"][1] -= lift
                rock["faces"][side]["uv"][3] -= lift
            for face in rock["faces"].values():
                face["uv"] = [round(c, 2) for c in face["uv"]]
            rock["rotation"] = {"origin": [round(x, 2), round(y + h / 2, 2), round(z, 2)], "axis": rng.choice("xyyyz"), "angle": rng.choice((-22.5, 0, 22.5))}
            heap.append(rock)
    return heap


def stove(lit, heat):
    """A firebox of cast iron on four feet with a window in its door, a heap of rocks behind a rail on top and a flue out of the back."""
    texture = "japanese_hot_springs:block/sauna_"
    window = part("window", [4, 3, 1.8], [12, 8, 2], "#window", ("north",), north=[4, 8, 12, 13])
    bed = part("embers", [2.5, 10.05, 2.5], [13.5, 10.1, 13.5], "#embers", ("up",))
    if lit:
        window.update(GLOW, shade=False)
    if heat:
        bed.update(GLOW if heat == 2 else {}, shade=False)
    elements = [
        part("body", [2, 1, 2], [14, 9, 14], "#side"),
        window,
        part("frame_top", [3, 8, 1.3], [13, 9, 2], "#frame", FACES[:5]),
        part("frame_bottom", [3, 2, 1.3], [13, 3, 2], "#frame"),
        part("frame_left", [12, 3, 1.3], [13, 8, 2], "#frame", ("north", "east", "west")),
        part("frame_right", [3, 3, 1.3], [4, 8, 2], "#frame", ("north", "east", "west")),
        part("handle", [3.2, 4.2, .6], [3.8, 6.8, 1.3], "#grip", FACES),
        part("plate", [1.5, 9, 1.5], [14.5, 10, 14.5], "#frame"),
        bed,
        part("flue", [6.5, 5.5, 14], [9.5, 8.5, 16], "#frame", ("east", "west", "up", "down", "south")),
        part("flue_collar", [6, 5, 14], [10, 9, 14.6], "#frame"),
    ]
    elements[0]["faces"]["north"]["texture"] = "#front"
    for x in (2.5, 11.5):
        for z in (2.5, 11.5):
            elements.append(part("foot", [x, 0, z], [x + 2, 1, z + 2], "#frame", ("north", "south", "east", "west", "down")))
    for x in (1.7, 13.7):
        for z in (1.7, 13.7):
            elements.append(part("post", [x, 10, z], [x + .6, 12.6, z + .6], "#frame", ("north", "south", "east", "west")))
    elements += [part("rail_north", [1.6, 12.4, 1.6], [14.4, 13.2, 2.4], "#frame"), part("rail_south", [1.6, 12.4, 13.6], [14.4, 13.2, 14.4], "#frame"),
                 part("rail_west", [1.6, 12.4, 2.4], [2.4, 13.2, 13.6], "#frame", ("east", "west", "up", "down")),
                 part("rail_east", [13.6, 12.4, 2.4], [14.4, 13.2, 13.6], "#frame", ("east", "west", "up", "down"))]
    return {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": texture + "stove_side",
            "side": texture + "stove_side",
            "front": texture + "stove_front",
            "frame": texture + "stove_frame",
            "window": texture + ("stove_fire" if lit else "stove_glass"),
            "stones": texture + ("stones_hot" if heat == 2 else "stones"),
            "embers": texture + ("embers", "embers_warm", "embers_hot")[heat],
            "grip": "minecraft:block/stripped_spruce_log",
        },
        "elements": elements + rocks(),
    }


def bench():
    """Three slats across two bearers, the sitter's knees to the north: benches side by side join into one."""
    slats = "#slats"
    elements = [part("slat_%d" % i, [0, 6.6, z], [16, 8, z + 4.6], slats, FACES, up=[0, i * 4, 16, i * 4 + 4], down=[0, i * 4, 16, i * 4 + 4],
                     north=[0, 1, 16, 2.4], south=[0, 1, 16, 2.4], east=[0, 5, 4.6, 6.4], west=[0, 5, 4.6, 6.4]) for i, z in enumerate((.4, 5.7, 11))]
    elements += [part("bearer_%d" % i, [x, 4.8, .8], [x + 1.6, 6.6, 15.2], slats, FACES, east=[1, 9, 15, 10.8], west=[1, 9, 15, 10.8]) for i, x in enumerate((2, 12.4))]
    for x in (2, 12.4):
        for z in (1.4, 13):
            elements.append(part("leg", [x, 0, z], [x + 1.6, 4.8, z + 1.6], slats, ("north", "south", "east", "west", "down"),
                                 **{face: [9, 1, 10.6, 5.8] for face in ("north", "south", "east", "west")}))
    elements.append(part("apron", [0, 3, 1.8], [16, 4.8, 2.6], slats, FACES, north=[0, 5, 16, 6.8], south=[0, 5, 16, 6.8]))
    return {"parent": "minecraft:block/block", "textures": {"particle": "japanese_hot_springs:block/sauna_bench", "slats": "japanese_hot_springs:block/sauna_bench"},
            "elements": elements}


def thermometer(level):
    mercury_top = 3.5 + level * 1.25
    elements = [
        box("board", [3, 1, 14], [13, 15, 16], "#plank"),
        box("tube", [7, 3, 13.7], [9, 13.5, 14], "#glass"),
        box("mercury", [7.5, 3.5, 13.4], [8.5, mercury_top, 14], "#mercury"),
        box("bulb", [7, 2, 13.4], [9, 3.5, 14], "#mercury"),
    ]
    for index, y in enumerate((5, 8, 11)):
        elements.append(box("mark_%d" % index, [9.5, y, 13.7], [11.5, y + 0.5, 14], "#mark"))
    return {
        "textures": {
            "particle": "minecraft:block/spruce_planks",
            "plank": "minecraft:block/spruce_planks",
            "glass": "minecraft:block/glass",
            "mercury": "minecraft:block/red_concrete",
            "mark": "minecraft:block/black_concrete",
        },
        "elements": elements,
    }


def chair():
    """A slatted deck chair of pale cypress on a dark frame, with a cotton pillow; the wood is drawn by art/japanese_materials."""
    elements = [box("rail_left", [1, 5, 0], [2.5, 6.5, 14], "#frame"), box("rail_right", [13.5, 5, 0], [15, 6.5, 14], "#frame")]
    for index, z in enumerate((0, 2.6, 5.2, 7.8, 10.4)):
        elements.append(box("seat_%d" % index, [1.5, 6.5, z], [14.5, 7.5, z + 2.1], "#plank"))
    lean = {"origin": [8, 7.5, 12], "axis": "x", "angle": 22.5}
    for index, y in enumerate((8, 10.6, 13.2)):
        elements.append(box("back_%d" % index, [1.5, y, 11.5], [14.5, y + 2.1, 12.5], "#plank"))
    elements += [
        box("back_left", [1, 7, 12.3], [2.5, 16, 13.3], "#frame"),
        box("back_right", [13.5, 7, 12.3], [15, 16, 13.3], "#frame"),
        box("pillow", [4, 12.4, 10.6], [12, 15.4, 11.7], "#cotton"),
    ]
    for element in elements[-6:]:
        element["rotation"] = lean
    elements += [
        box("arm_left", [0, 9.5, 1], [2, 10.5, 13], "#frame"),
        box("arm_right", [14, 9.5, 1], [16, 10.5, 13], "#frame"),
        box("post_left", [.5, 0, 1], [2, 9.5, 2.5], "#frame"),
        box("post_right", [14, 0, 1], [15.5, 9.5, 2.5], "#frame"),
        box("leg_left", [.5, 0, 11.5], [2, 9.5, 13], "#frame"),
        box("leg_right", [14, 0, 11.5], [15.5, 9.5, 13], "#frame"),
        box("footrest", [2, 3.5, -3], [14, 4.5, -.6], "#plank"),
        box("foot_left", [3, 4, -2], [4, 5.5, 1], "#frame"),
        box("foot_right", [12, 4, -2], [13, 5.5, 1], "#frame"),
    ]
    for element in elements:
        if min(element["from"][2], 0) < 0:
            for face in ("up", "down"):
                element["faces"][face]["uv"] = [2, 0, 14, 2.4]
            for face in ("east", "west"):
                element["faces"][face]["uv"] = [0, 0, 2.4, 1]
    return {"textures": {"particle": "japanese_hot_springs:block/pale_wood", "plank": "japanese_hot_springs:block/pale_wood",
                         "frame": "japanese_hot_springs:block/aged_wood", "cotton": "japanese_hot_springs:block/futon_cotton"},
            "elements": elements}


def main():
    write("models/block/rest_chair.json", chair())
    blockstate = {"variants": {}}
    for facing, y in ROTATION.items():
        entry = {"model": "japanese_hot_springs:block/rest_chair"}
        if y:
            entry["y"] = y
        blockstate["variants"]["facing=" + facing] = entry
    write("blockstates/rest_chair.json", blockstate)
    write("models/item/rest_chair.json", {"parent": "japanese_hot_springs:block/rest_chair",
        "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.6, 0.6, 0.6], "translation": [0, -1, 0]}}})
    blockstate = {"variants": {}}
    for lit in (False, True):
        for heat in range(3):
            name = "sauna_stove" + ("_lit" if lit else "") + ("", "_warm", "_hot")[heat]
            write("models/block/%s.json" % name, stove(lit, heat))
            for facing, y in ROTATION.items():
                blockstate["variants"]["facing=%s,heat=%d,lit=%s" % (facing, heat, str(lit).lower())] = {
                    "model": "japanese_hot_springs:block/" + name, **({"y": y} if y else {})}
    write("blockstates/sauna_stove.json", blockstate)
    write("models/item/sauna_stove.json", {"parent": "japanese_hot_springs:block/sauna_stove",
        "display": {"gui": {"rotation": [30, 145, 0], "scale": [0.65, 0.65, 0.65], "translation": [0, -0.5, 0]}}})

    write("models/block/sauna_bench.json", bench())
    write("blockstates/sauna_bench.json", {"variants": {"facing=" + facing: {"model": "japanese_hot_springs:block/sauna_bench", **({"y": y} if y else {})}
                                                         for facing, y in ROTATION.items()}})
    write("models/item/sauna_bench.json", {"parent": "japanese_hot_springs:block/sauna_bench"})
    ladle = "japanese_hot_springs:item/sauna_ladle"
    write("models/item/sauna_ladle.json", {"parent": "minecraft:item/handheld", "textures": {"layer0": ladle},
        "overrides": [{"predicate": {"japanese_hot_springs:filled": 1}, "model": ladle + "_filled"}]})
    write("models/item/sauna_ladle_filled.json", {"parent": "minecraft:item/handheld", "textures": {"layer0": ladle + "_filled"}})

    blockstate = {"variants": {}}
    for level in range(9):
        write("models/block/sauna_thermometer_%d.json" % level, thermometer(level))
        for facing, y in ROTATION.items():
            entry = {"model": "japanese_hot_springs:block/sauna_thermometer_%d" % level}
            if y:
                entry["y"] = y
            blockstate["variants"]["facing=%s,level=%d" % (facing, level)] = entry
    write("blockstates/sauna_thermometer.json", blockstate)
    write("models/item/sauna_thermometer.json", {"parent": "japanese_hot_springs:block/sauna_thermometer_4",
        "display": {"gui": {"rotation": [0, 180, 0], "scale": [1.2, 1.2, 1.2], "translation": [0, 0, 0]}}})


if __name__ == "__main__":
    main()
