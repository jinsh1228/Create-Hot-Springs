"""Block states, models, drops and tags of the crusts and clusters of iron, lime, alum and silica yunohana.

The clusters follow those of the plain, sulfur yunohana, which are written by hand; the textures come from tools/generate_textures.py.
"""
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
ID = "japanese_hot_springs:"
ASSETS = ROOT / "src/main/resources/assets/japanese_hot_springs"
DATA = ROOT / "src/main/resources/data"
ART = ROOT / "art/mineral_yunohana"
KINDS = ("iron", "lime", "alum", "silica")
VARIANTS = 3


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def model(name, value):
    write(ASSETS / f"models/block/{name}.json", value)
    write(ART / f"{name}.model.json", value)


def renamed(path, kind):
    """A file of the plain yunohana, for another kind."""
    text = path.read_text(encoding="utf-8")
    for name in ("yunohana_cluster", "yunohana_block"):
        text = text.replace(name, f"{kind}_{name}")
    return json.loads(text.replace(f'"{ID}yunohana"', f'"{ID}{kind}_yunohana"'))


for kind in KINDS:
    block = f"{kind}_yunohana_block"
    cluster = f"{kind}_yunohana_cluster"
    names = [block + (f"_{i}" if i else "") for i in range(VARIANTS)]
    for name in names:
        model(name, {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}block/{name}"}})
    write(ASSETS / f"blockstates/{block}.json", {"variants": {"": [
        {"model": f"{ID}block/{name}", **({"y": turn} if turn else {})} for name in names for turn in (0, 90, 180, 270)]}})
    for age in range(4):
        model(f"{cluster}_{age}", renamed(ASSETS / f"models/block/yunohana_cluster_{age}.json", kind))
    write(ASSETS / f"blockstates/{cluster}.json", renamed(ASSETS / "blockstates/yunohana_cluster.json", kind))
    for name, plain in ((block, "yunohana_block"), (cluster, "yunohana_cluster")):
        write(ASSETS / f"models/item/{name}.json", renamed(ASSETS / f"models/item/{plain}.json", kind))
        write(DATA / f"japanese_hot_springs/loot_table/blocks/{name}.json", renamed(DATA / f"japanese_hot_springs/loot_table/blocks/{plain}.json", kind))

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
