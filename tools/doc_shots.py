#!/usr/bin/env python3
"""Copy the screenshots taken with -PdocShots=<spec> into the docs.

For every shot in the spec that has "output" (a repository path such as docs/images/x.png), reads
run/screenshots/<name>.png (or --shots DIR), crops it to "crop": [x, y, width, height] if given, scales it to
"width" if given, and writes it in the output's format (.png, or .jpg at quality 90). A shot with "frames": n reads <name>-00.png to
<name>-(n-1).png and writes them as one animation (.gif or .webp, 20 frames a second).
Usage: python3 tools/doc_shots.py docs/shots/control-computer.json [--shots run/screenshots]
"""
import argparse, json, pathlib, sys
from PIL import Image

parser = argparse.ArgumentParser()
parser.add_argument("spec")
parser.add_argument("--shots", default="run/screenshots")
args = parser.parse_args()
spec = json.loads(pathlib.Path(args.spec).read_text(encoding="utf-8"))
missing = 0
for shot in spec["shots"]:
    if "output" not in shot:
        continue
    frames = shot.get("frames", 1)
    names = [shot["name"] + f"-{i:02d}" for i in range(frames)] if frames > 1 else [shot["name"]]
    sources = [pathlib.Path(args.shots) / (name + ".png") for name in names]
    if not all(source.exists() for source in sources):
        print("missing", sources[0])
        missing += 1
        continue
    images = []
    for source in sources:
        image = Image.open(source).convert("RGB")
        if "crop" in shot:
            x, y, w, h = shot["crop"]
            image = image.crop((x, y, x + w, y + h))
        if "width" in shot and image.width != shot["width"]:
            image = image.resize((shot["width"], round(image.height * shot["width"] / image.width)), Image.LANCZOS)
        images.append(image)
    image = images[0]
    out = pathlib.Path(shot["output"])
    out.parent.mkdir(parents=True, exist_ok=True)
    if frames > 1:
        image.save(out, save_all=True, append_images=images[1:], duration=50, loop=0)
    elif out.suffix.lower() in (".jpg", ".jpeg"):
        image.save(out, quality=90)
    else:
        image.save(out, optimize=True)
    print("wrote", out, image.size)
sys.exit(1 if missing else 0)
