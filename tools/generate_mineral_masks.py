"""Neutral mineral streaks. The renderer tints the 16px masks with the dominant mineral."""
from pathlib import Path
from random import Random
from PIL import Image

out = Path("src/main/resources/assets/create_hot_springs/textures/block")
for stage in (1, 2, 3):
    rng = Random(127)
    image = Image.new("RGBA", (16, 16))
    for x in range(16):
        height = (5, 6, 4, 4, 9, 12, 5, 3, 2, 4, 6, 8, 5, 3, 4, 7)[x]
        for y in range(16):
            grain = rng.uniform(-1.8, 1.8)
            shade = rng.randint(182, 249)
            if y + grain < height * stage / 3 and (stage > 1 or x % 5 < 3):
                value = min(255, shade + (16 if y == 0 else 0))
                image.putpixel((x, y), (value, value, value, 255))
    image.save(out / f"mineral_film_{stage}.png")
