"""Block and item resources of the cave springs: sulfur crystals, dripping sinter and steam vents."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1]
assets = root / "src/main/resources/assets/japanese_hot_springs"
data = root / "src/main/resources/data"
ID = "japanese_hot_springs:"


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n")


def model(name, value):
    write(assets / f"models/block/{name}.json", value)
    write(root / f"art/{name.rstrip('_0123')}/{name}.model.json", value)


ROTATIONS = {"up": {}, "down": {"x": 180}, "north": {"x": 90}, "south": {"x": 90, "y": 180}, "east": {"x": 90, "y": 90}, "west": {"x": 90, "y": 270}}
variants = {}
for age in range(4):
    name = f"sulfur_crystal_{age}"
    model(name, {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout", "textures": {"cross": f"{ID}block/{name}"}})
    for facing, turn in ROTATIONS.items():
        variants[f"age={age},facing={facing}"] = {"model": f"{ID}block/{name}", **turn}
write(assets / "blockstates/sulfur_crystal.json", {"variants": variants})
write(assets / "models/item/sulfur_crystal.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}block/sulfur_crystal_3"}})

write(assets / "blockstates/dripping_sinter.json", {"variants": {"": {"model": f"{ID}block/dripping_sinter"}}})
model("dripping_sinter", {"parent": "minecraft:block/cube_bottom_top", "textures": {
    "side": f"{ID}block/dripping_sinter", "top": "minecraft:block/dripstone_block", "bottom": f"{ID}block/dripping_sinter_bottom"}})
write(assets / "blockstates/steam_vent.json", {"variants": {"": {"model": f"{ID}block/steam_vent"}}})
model("steam_vent", {"parent": "minecraft:block/cube_bottom_top", "textures": {
    "side": f"{ID}block/steam_vent", "top": f"{ID}block/steam_vent_top", "bottom": "minecraft:block/smooth_basalt"}})
for name in ("dripping_sinter", "steam_vent"):
    write(assets / f"models/item/{name}.json", {"parent": f"{ID}block/{name}"})
    write(data / f"japanese_hot_springs/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
        "entries": [{"type": "minecraft:item", "name": ID + name}], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": f"{ID}blocks/{name}"})


def yield_of(age, low, high):
    return {"type": "minecraft:item", "name": ID + "yunohana",
        "conditions": [{"condition": "minecraft:block_state_property", "block": ID + "sulfur_crystal", "properties": {"age": str(age)}}],
        "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}},
            {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops"},
            {"function": "minecraft:explosion_decay"}]}


silk = {"type": "minecraft:item", "name": ID + "sulfur_crystal", "conditions": [{"condition": "minecraft:match_tool", "predicate": {"predicates": {
    "minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}],
    "functions": [{"function": "minecraft:copy_state", "block": ID + "sulfur_crystal", "properties": ["age"]}]}
write(data / "japanese_hot_springs/loot_table/blocks/sulfur_crystal.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
    {"type": "minecraft:alternatives", "children": [silk, yield_of(3, 2, 4), yield_of(2, 1, 2)]}]}],
    "random_sequence": ID + "blocks/sulfur_crystal"})

tag = data / "minecraft/tags/block/mineable/pickaxe.json"
contents = json.loads(tag.read_text())
for name in ("sulfur_crystal", "dripping_sinter", "steam_vent"):
    if ID + name not in contents["values"]:
        contents["values"].append(ID + name)
write(tag, contents)
