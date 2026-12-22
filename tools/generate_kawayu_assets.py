"""Block, loot, tag, world generation and advancement resources for the river hot springs (kawayu)."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "src/main/resources"
assets = root / "assets/japanese_hot_springs"
data = root / "data"
mod = data / "japanese_hot_springs"
gravel = "japanese_hot_springs:hot_spring_gravel"
model = "japanese_hot_springs:block/hot_spring_gravel"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n")


# Six textures in four directions, picked by position, so that no pattern repeats over a river bed.
VARIANTS = 6
write(assets / "blockstates/hot_spring_gravel.json", {"variants": {"": [
    {"model": f"{model}_{i}", "y": y} if y else {"model": f"{model}_{i}"} for i in range(VARIANTS) for y in (0, 90, 180, 270)]}})
for i in range(VARIANTS):
    write(assets / f"models/block/hot_spring_gravel_{i}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{model}_{i}"}})
write(assets / "models/item/hot_spring_gravel.json", {"parent": model + "_0"})
write(mod / "loot_table/blocks/hot_spring_gravel.json", {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item",
    "name": "minecraft:gravel"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
write(data / "minecraft/tags/block/mineable/shovel.json", {"values": [gravel]})

feature = "japanese_hot_springs:river_spring"
write(mod / "worldgen/configured_feature/river_spring.json", {"type": feature, "config": {}})
write(mod / "worldgen/placed_feature/river_spring.json", {"feature": feature, "placement": []})
write(mod / "neoforge/biome_modifier/river_spring.json", {
    "type": "neoforge:add_features", "biomes": "#minecraft:is_overworld", "features": feature, "step": "top_layer_modification"})

for name, parent, icon in (("river_spring", "root", "minecraft:iron_shovel"), ("river_bath", "river_spring", gravel)):
    write(mod / f"advancement/{name}.json", {
        "display": {"icon": {"id": icon}, "title": {"translate": f"advancements.japanese_hot_springs.{name}.title"},
                    "description": {"translate": f"advancements.japanese_hot_springs.{name}.description"},
                    "frame": "goal" if name == "river_bath" else "task", "show_toast": True, "announce_to_chat": True, "hidden": False},
        "criteria": {"c": {"trigger": "minecraft:impossible"}}, "requirements": [["c"]], "parent": f"japanese_hot_springs:{parent}"})
