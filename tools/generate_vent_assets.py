"""Block and item resources for the submarine vent."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "src/main/resources"
assets = root / "assets/japanese_hot_springs"
data = root / "data"
vent = "japanese_hot_springs:hydrothermal_vent"
model = "japanese_hot_springs:block/hydrothermal_vent"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n")


write(assets / "blockstates/hydrothermal_vent.json", {"variants": {"": {"model": model}}})
write(assets / "models/block/hydrothermal_vent.json", {"parent": "minecraft:block/cube_bottom_top",
    "textures": {"side": model, "top": model + "_top", "bottom": "minecraft:block/basalt_top"}})
write(assets / "models/item/hydrothermal_vent.json", {"parent": model})
write(data / "japanese_hot_springs/loot_table/blocks/hydrothermal_vent.json", {
    "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item",
    "name": "minecraft:basalt"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
tag = data / "minecraft/tags/block/mineable/pickaxe.json"
contents = json.loads(tag.read_text())
if vent not in contents["values"]:
    contents["values"].append(vent)
    write(tag, contents)
write(assets / "particles/hydrothermal_jet.json", json.loads((assets / "particles/steam.json").read_text()))

mod = data / "japanese_hot_springs"
write(mod / "worldgen/configured_feature/hydrothermal_vent.json", {"type": vent, "config": {}})
write(mod / "worldgen/placed_feature/hydrothermal_vent.json", {
    "feature": vent, "placement": [{"type": "minecraft:rarity_filter", "chance": 128}]})
write(mod / "neoforge/biome_modifier/hydrothermal_vent.json", {
    "type": "neoforge:add_features", "biomes": "#minecraft:is_ocean",
    "features": vent, "step": "local_modifications"})
