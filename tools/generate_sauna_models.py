#!/usr/bin/env python3
"""Writes the models and blockstates of the sauna stove and the sauna thermometer (src/main/resources/assets/japanese_hot_springs)."""
import json
import os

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


def stove(lit):
    door = "#door_lit" if lit else "#door"
    stones = "#stones_hot" if lit else "#stones"
    return {
        "textures": {
            "particle": "japanese_hot_springs:block/sauna_stove_side",
            "side": "japanese_hot_springs:block/sauna_stove_side",
            "door": "japanese_hot_springs:block/sauna_stove_door",
            "door_lit": "japanese_hot_springs:block/sauna_stove_door_lit",
            "stones": "japanese_hot_springs:block/sauna_stones",
            "stones_hot": "japanese_hot_springs:block/sauna_stones_hot",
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
    for lit in (False, True):
        write("models/block/sauna_stove%s.json" % ("_lit" if lit else ""), stove(lit))
    blockstate = {"variants": {}}
    for facing, y in ROTATION.items():
        for lit in (False, True):
            entry = {"model": "japanese_hot_springs:block/sauna_stove%s" % ("_lit" if lit else "")}
            if y:
                entry["y"] = y
            blockstate["variants"]["facing=%s,lit=%s" % (facing, str(lit).lower())] = entry
    write("blockstates/sauna_stove.json", blockstate)
    write("models/item/sauna_stove.json", {"parent": "japanese_hot_springs:block/sauna_stove",
        "display": {"gui": {"rotation": [30, 45, 0], "scale": [0.7, 0.7, 0.7], "translation": [0, -1, 0]}}})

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
