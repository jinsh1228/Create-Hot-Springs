#!/usr/bin/env python3
"""Draw the shopkeeper profession overlays on the vanilla 64×64 villager and zombie villager UV maps."""
from pathlib import Path
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[2]
image = Image.new("RGBA", (64, 64))
draw = ImageDraw.Draw(image)
crimson = "#8c2f2b"
shade = "#5f1d1f"
light = "#b5503f"
seam = "#e0a184"
cream = "#ded5b5"
ochre = "#a78659"
dark_ochre = "#795c3e"

# Crimson happi coat. The villager's face, nose, head and legs remain visible.
# The jacket uses an 8×20 front/back and 6×20 sides.
for x, width, color in ((0, 6, shade), (6, 8, crimson), (14, 6, shade), (20, 8, crimson)):
    draw.rectangle((x, 44, x + width - 1, 63), fill=color)
    draw.line((x, 44, x, 62), fill=light)
    draw.line((x, 61, x + width - 1, 61), fill=seam)
    draw.line((x, 63, x + width - 1, 63), fill=shade)
draw.rectangle((6, 38, 13, 43), fill=light)
draw.rectangle((14, 38, 21, 43), fill=shade)

# Folded cream lapels and a muted gold obi.
draw.line([(6, 44), (9, 48), (9, 53)], fill=cream, width=2)
draw.line([(13, 44), (10, 48)], fill=cream, width=2)
draw.rectangle((0, 54, 27, 55), fill=ochre)
draw.line((0, 56, 27, 56), fill=dark_ochre)
draw.line((9, 57, 9, 60), fill=shade)

# A tiny steam emblem on the back of the coat.
draw.line((22, 50, 25, 50), fill=cream)
for x, y in ((22, 47), (24, 46), (26, 47)):
    draw.line((x, y, x, y + 2), fill=cream)

# A cream apron over the front, with a pocket.
draw.rectangle((7, 55, 12, 62), fill=cream)
draw.line((7, 62, 12, 62), fill=ochre)
draw.rectangle((9, 57, 11, 59), fill=ochre)

# Sleeves on the arms. Leave the crossed hands untouched.
draw.rectangle((48, 22, 55, 25), fill=light)
for x in (44, 48, 52, 56):
    draw.rectangle((x, 26, x + 3, 31), fill=crimson if x in (48, 56) else shade)
    draw.line((x, 31, x + 3, 31), fill=cream)

out = root / "src/main/resources/assets/japanese_hot_springs/textures/entity/villager/profession/shopkeeper.png"
out.parent.mkdir(parents=True, exist_ok=True)
image.save(out)
image.save(Path(__file__).with_name("shopkeeper.png"))

# Zombie villagers read their own file. The coat is mapped like the villager's, but each arm hangs free and is 12 px long instead of 8.
zombie = image.copy()
draw = ImageDraw.Draw(zombie)
draw.rectangle((44, 22, 59, 37), fill=(0, 0, 0, 0))
# Only the shoulder end of the arm is cloth; the other end is the hand.
draw.rectangle((48, 22, 51, 25), fill=light)
for x in (44, 48, 52, 56):
    draw.rectangle((x, 26, x + 3, 34), fill=crimson if x in (48, 56) else shade)
    draw.line((x, 34, x + 3, 34), fill=cream)

out = root / "src/main/resources/assets/japanese_hot_springs/textures/entity/zombie_villager/profession/shopkeeper.png"
out.parent.mkdir(parents=True, exist_ok=True)
zombie.save(out)
zombie.save(Path(__file__).with_name("shopkeeper_zombie.png"))
