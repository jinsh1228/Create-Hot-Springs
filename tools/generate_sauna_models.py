#!/usr/bin/env python3
"""Writes the models and blockstates of the sauna stove and the sauna thermometer (src/main/resources/assets/create_hot_springs)."""
import json
import os

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "create_hot_springs")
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


def stove(lit):
    door = "#door_lit" if lit else "#door"
    stones = "#stones_hot" if lit else "#stones"
    return {
        "textures": {
            "particle": "create_hot_springs:block/sauna_stove_side",
            "side": "create_hot_springs:block/sauna_stove_side",
            "door": "create_hot_springs:block/sauna_stove_door",
            "door_lit": "create_hot_springs:block/sauna_stove_door_lit",
            "stones": "create_hot_springs:block/sauna_stones",
            "stones_hot": "create_hot_springs:block/sauna_stones_hot",
        },
        "elements": [
            box("body", [2, 0, 3], [14, 9, 13], "#side", north=door),
            box("stone_basin", [2, 9, 3], [14, 10, 13], "#side"),
            box("stones", [3, 10, 4], [13, 13, 12], stones, down="#side"),
            box("pipe", [10, 13, 9], [12, 16, 11], "#side"),
        ],
    }


def thermometer(level):
    mercury_top = 3.5 + level * 1.25
    elements = [
        box("board", [3, 1, 14], [13, 15, 16], "#plank"),
        box("tube", [7, 3, 13.4], [9, 13.5, 14], "#glass"),
        box("mercury", [7.6, 3.5, 13.6], [8.4, mercury_top, 14], "#mercury"),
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
    elements = [
        box("seat", [1, 6, 1], [15, 8, 13], "#plank"),
        box("back", [1, 8, 12], [15, 16, 14], "#plank"),
        box("back_top", [0, 15, 11], [16, 16, 15], "#frame"),
        box("arm_left", [0, 8, 1], [1, 10, 13], "#frame"),
        box("arm_right", [15, 8, 1], [16, 10, 13], "#frame"),
        box("leg_front_left", [1, 0, 1], [3, 6, 3], "#frame"),
        box("leg_front_right", [13, 0, 1], [15, 6, 3], "#frame"),
        box("leg_back_left", [1, 0, 12], [3, 6, 14], "#frame"),
        box("leg_back_right", [13, 0, 12], [15, 6, 14], "#frame"),
        box("footrest", [2, 3, -2], [14, 5, 1], "#plank"),
    ]
    return {"textures": {"particle": "minecraft:block/spruce_planks", "plank": "minecraft:block/birch_planks",
                         "frame": "minecraft:block/stripped_spruce_log"}, "elements": elements}


def main():
    write("models/block/rest_chair.json", chair())
    blockstate = {"variants": {}}
    for facing, y in ROTATION.items():
        entry = {"model": "create_hot_springs:block/rest_chair"}
        if y:
            entry["y"] = y
        blockstate["variants"]["facing=" + facing] = entry
    write("blockstates/rest_chair.json", blockstate)
    write("models/item/rest_chair.json", {"parent": "create_hot_springs:block/rest_chair",
        "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.6, 0.6, 0.6], "translation": [0, -1, 0]}}})
    for lit in (False, True):
        write("models/block/sauna_stove%s.json" % ("_lit" if lit else ""), stove(lit))
    blockstate = {"variants": {}}
    for facing, y in ROTATION.items():
        for lit in (False, True):
            entry = {"model": "create_hot_springs:block/sauna_stove%s" % ("_lit" if lit else "")}
            if y:
                entry["y"] = y
            blockstate["variants"]["facing=%s,lit=%s" % (facing, str(lit).lower())] = entry
    write("blockstates/sauna_stove.json", blockstate)
    write("models/item/sauna_stove.json", {"parent": "create_hot_springs:block/sauna_stove",
        "display": {"gui": {"rotation": [30, 45, 0], "scale": [0.7, 0.7, 0.7], "translation": [0, -1, 0]}}})

    blockstate = {"variants": {}}
    for level in range(9):
        write("models/block/sauna_thermometer_%d.json" % level, thermometer(level))
        for facing, y in ROTATION.items():
            entry = {"model": "create_hot_springs:block/sauna_thermometer_%d" % level}
            if y:
                entry["y"] = y
            blockstate["variants"]["facing=%s,level=%d" % (facing, level)] = entry
    write("blockstates/sauna_thermometer.json", blockstate)
    write("models/item/sauna_thermometer.json", {"parent": "create_hot_springs:block/sauna_thermometer_4",
        "display": {"gui": {"rotation": [0, 180, 0], "scale": [1.2, 1.2, 1.2], "translation": [0, 0, 0]}}})


if __name__ == "__main__":
    main()
