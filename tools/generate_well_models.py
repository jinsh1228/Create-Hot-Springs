#!/usr/bin/env python3
"""Models of the wellhead, the well handle with its lever and the head of the artesian well, and their copies in art/."""
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
MODELS = ROOT / "src/main/resources/assets/japanese_hot_springs/models"
SIDES = ("north", "south", "east", "west", "up", "down")


def place(side, low, high):
    """The part of the texture a face shows, by its place in the block. What stands out of the block is moved back onto the texture."""
    (x0, y0, z0), (x1, y1, z1) = low, high
    u0, v0, u1, v1 = {"north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
                      "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0),
                      "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}[side]

    def fit(a, b):
        if b - a >= 16:
            return 0, 16
        shift = -a if a < 0 else min(0, 16 - b)
        return round(a + shift, 3), round(b + shift, 3)

    (u0, u1), (v0, v1) = fit(u0, u1), fit(v0, v1)
    return [u0, v0, u1, v1]


def box(name, low, high, texture, faces=None, rotation=None, **uv):
    """One element. Faces are mapped by their place in the block, so overlapping boxes show the same pixels."""
    element = {"name": name, "from": list(low), "to": list(high)}
    if rotation:
        element["rotation"] = rotation
    element["faces"] = {side: {"uv": place(side, low, high), "texture": "#" + (faces or {}).get(side, texture)} for side in SIDES}
    for side, rect in uv.items():
        element["faces"][side]["uv"] = rect
    return element


def round_plate(name, y0, y1, reach, texture, faces=None):
    """An eight-sided plate about the middle of the block: three boxes, each a little narrower than the last is long."""
    a, b = 8 - reach, 8 + reach
    cut = max(1, round(reach * 0.36))
    cuts = [(a, a + cut), (a + cut, a)] if reach < 5 else [(a, a + 2 * cut - 1), (a + cut, a + cut), (a + 2 * cut - 1, a)]
    return [box(f"{name}_{i}", (x, y0, z), (16 - x, y1, 16 - z), texture, faces) for i, (x, z) in enumerate(cuts)]


def bolts(name, y0, y1, reach):
    return [box(f"{name}_{i}", (x - .5, y0, z - .5), (x + .5, y1, z + .5), "bolt")
            for i, (x, z) in enumerate(((8 - reach, 8), (8 + reach, 8), (8, 8 - reach), (8, 8 + reach),
                                        (8 - reach * .7, 8 - reach * .7), (8 + reach * .7, 8 - reach * .7),
                                        (8 - reach * .7, 8 + reach * .7), (8 + reach * .7, 8 + reach * .7)))]


def wellhead():
    elements = round_plate("base", 0, 2, 7, "flange") + bolts("base_bolt", 2, 2.7, 5.6)
    elements += round_plate("casing", 2, 12, 4, "casing")
    elements += round_plate("top_flange", 12, 14, 6, "flange") + bolts("top_bolt", 14, 14.7, 4.8)
    elements += round_plate("cap", 14, 16, 3, "casing", {"up": "flange"})
    for side in ("north", "south", "west", "east"):
        def along(low, high):
            """Turns a box given for the north side."""
            (x0, y0, z0), (x1, y1, z1) = low, high
            return {"north": ((x0, y0, z0), (x1, y1, z1)), "south": ((x0, y0, 16 - z1), (x1, y1, 16 - z0)),
                    "west": ((z0, y0, x0), (z1, y1, x1)), "east": ((16 - z1, y0, x0), (16 - z0, y1, x1))}[side]
        elements.append(box(f"stub_{side}", *along((5.5, 4.5, 1.5), (10.5, 9.5, 4.5)), "casing"))
        elements.append(box(f"port_{side}", *along((4, 3, 0), (12, 11, 1.5)), "flange", {side: "port"}, **{side: [4, 4, 12, 12]}))
    return {"parent": "minecraft:block/block", "ambientocclusion": False,
            "textures": {"particle": "japanese_hot_springs:block/wellhead_casing", "casing": "japanese_hot_springs:block/wellhead_casing",
                         "flange": "japanese_hot_springs:block/wellhead_flange", "port": "japanese_hot_springs:block/wellhead_outlet",
                         "bolt": "japanese_hot_springs:block/wellhead_bolt"},
            "elements": elements}


PUMP = {"particle": "japanese_hot_springs:block/well_handle_body", "body": "japanese_hot_springs:block/well_handle_body",
        "rim": "japanese_hot_springs:block/well_handle_rim", "iron": "japanese_hot_springs:block/well_handle_iron",
        "inside": "japanese_hot_springs:block/well_handle_inside", "grip": "minecraft:block/stripped_spruce_log",
        "bolt": "japanese_hot_springs:block/wellhead_bolt"}


def handle_body():
    """The pump as it stands with the grip to the north and the spout to the south."""
    elements = round_plate("foot", 0, 1.5, 4, "rim") + round_plate("neck", 1.5, 4, 2, "body") + round_plate("shoulder", 4, 5, 3, "rim")
    elements += round_plate("barrel", 5, 12, 4, "body")
    # The open cup on top, where the rod goes in.
    elements += [
        box("cup_north", (4, 12, 3), (12, 15, 4), "rim"), box("cup_south", (4, 12, 12), (12, 15, 13), "rim"),
        box("cup_west", (3, 12, 4), (4, 15, 12), "rim"), box("cup_east", (12, 12, 4), (13, 15, 12), "rim"),
        box("cup_bed", (4, 12, 4), (12, 13, 12), "rim", {"up": "inside"}),
        box("rod", (7.5, 13, 7.5), (8.5, 20, 8.5), "iron"),
        box("spout", (6.5, 8, 12), (9.5, 11, 16), "body"),
        box("spout_lip", (6, 5.5, 15), (10, 11.5, 18), "rim", {"down": "inside"}),
        box("fork_west", (5.75, 11, 1.5), (6.75, 19.5, 3.5), "iron"), box("fork_east", (9.25, 11, 1.5), (10.25, 19.5, 3.5), "iron"),
        box("fork_foot", (5.75, 10, 2), (10.25, 12, 4), "iron"), box("pin", (5.25, 17.5, 2), (10.75, 18.5, 3), "bolt"),
    ]
    return elements


def handle_lever():
    turn = {"origin": [8, 18, 2.5], "axis": "x", "angle": -22.5}
    return [box("arm", (7.25, 17.25, -9), (8.75, 18.75, 9.5), "iron", rotation=turn),
            box("eye", (6.9, 16.9, 1.2), (9.1, 19.1, 3.8), "iron", rotation=turn),
            box("grip", (6.9, 16.9, -14), (9.1, 19.1, -8), "grip", rotation=turn)]


def artesian_well():
    """A ring of old masonry. The water stands a little over the brim and runs off between the four corner stones."""
    stone = "stone"
    elements = [box("foot_0", (0, 0, 2), (16, 3, 14), stone), box("foot_1", (2, 0, 0), (14, 3, 16), stone),
                box("bed", (4, 3, 4), (12, 4, 12), "inside")]
    for name, low, high in (("north", (5, 3, 1), (11, 13, 4)), ("south", (5, 3, 12), (11, 13, 15)), ("west", (1, 3, 5), (4, 13, 11)),
                            ("east", (12, 3, 5), (15, 13, 11))):
        elements.append(box("wall_" + name, low, high, "wall", {"up": "brim"}))
    for i, (x, z) in enumerate(((1.5, 1.5), (10.5, 1.5), (1.5, 10.5), (10.5, 10.5))):
        elements.append(box(f"corner_{i}", (x, 3, z), (x + 4, 15.5, z + 4), "wall", {"up": "brim"}))
    return {"parent": "minecraft:block/block",
            "textures": {"particle": "minecraft:block/mossy_cobblestone", "stone": "minecraft:block/mossy_stone_bricks",
                         "wall": "minecraft:block/mossy_cobblestone", "brim": "minecraft:block/stone", "inside": "minecraft:block/tuff"},
            "elements": elements}


def write(path, model, *copies):
    text = json.dumps(model, indent=2) + "\n"
    (MODELS / path).write_text(text)
    for copy in copies:
        (ROOT / "art" / copy).write_text(text)
    print("wrote", path)


write("block/wellhead.json", wellhead(), "wellhead/wellhead.model.json")
write("block/well_handle.json", {"ambientocclusion": False, "textures": PUMP, "elements": handle_body()}, "well_handle/well_handle.model.json")
write("block/well_handle_lever.json", {"ambientocclusion": False, "textures": PUMP, "elements": handle_lever()}, "well_handle/well_handle_lever.model.json")
write("item/well_handle.json", {
    "textures": PUMP, "elements": handle_body() + handle_lever(),
    "display": {"gui": {"rotation": [25, 125, 0], "scale": [.56, .56, .56], "translation": [0, -1.4, 0]},
                "ground": {"translation": [0, 2, 0], "scale": [.3, .3, .3]},
                "fixed": {"rotation": [0, 90, 0], "scale": [.5, .5, .5]},
                "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [.375, .375, .375]},
                "firstperson_righthand": {"rotation": [0, 135, 0], "scale": [.4, .4, .4]},
                "firstperson_lefthand": {"rotation": [0, 135, 0], "scale": [.4, .4, .4]}}})
write("block/artesian_well.json", artesian_well(), "artesian_well/artesian_well.model.json")
