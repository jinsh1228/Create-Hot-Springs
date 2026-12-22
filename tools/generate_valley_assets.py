#!/usr/bin/env python3
"""Block states, models, loot tables and tags of the ground of the hell valley. The textures come from generate_textures.py."""
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/japanese_hot_springs"
DATA = ROOT / "src/main/resources/data"
ROCKS = ("silica_rock", "rusty_rock")
SOILS = ("altered_clay", "fumarole_ash")


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")
    print("wrote", path.relative_to(ROOT))


def tag(path, values):
    """Adds values to a tag and leaves the others where they are."""
    data = json.loads(path.read_text()) if path.exists() else {"values": []}
    data["values"] += [value for value in values if value not in data["values"]]
    write(path, data)


for name in ROCKS + SOILS:
    models = [f"japanese_hot_springs:block/{name}", f"japanese_hot_springs:block/{name}_1"]
    # Turned in every direction, so that a broad floor shows no grid.
    write(ASSETS / f"blockstates/{name}.json", {"variants": {"": [
        {"model": model, "y": turn} if turn else {"model": model} for model in models for turn in (0, 90, 180, 270)]}})
    for i, model in enumerate(models):
        write(ASSETS / f"models/{model.split(':')[1]}.json", {"parent": "minecraft:block/cube_all" if i == 0 else "minecraft:block/cube_mirrored_all",
                                                              "textures": {"all": models[i]}})
    write(ASSETS / f"models/item/{name}.json", {"parent": models[0]})
    write(ROOT / f"art/valley_ground/{name}.model.json", {"parent": "minecraft:block/cube_all", "textures": {"all": models[0]}})
    write(DATA / f"japanese_hot_springs/loot_table/blocks/{name}.json", {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"japanese_hot_springs:{name}"}],
                                              "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": f"japanese_hot_springs:blocks/{name}"})

ids = [f"japanese_hot_springs:{name}" for name in ROCKS + SOILS]
tag(DATA / "minecraft/tags/block/mineable/pickaxe.json", ids[:2])
tag(DATA / "minecraft/tags/block/mineable/shovel.json", ids[2:])
tag(DATA / "minecraft/tags/block/overworld_carver_replaceables.json", ids)
tag(DATA / "japanese_hot_springs/tags/block/bath_walls.json", ids)
