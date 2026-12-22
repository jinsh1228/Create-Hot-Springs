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
            # Fade away from the waterline, leaving occasional bare flecks.
            depth = height * stage / 3
            coverage = max(0, min(1, (depth + rng.uniform(-1, 1) - y) / (depth + 1)))
            shade = rng.randint(207, 251)
            alpha = round(255 * coverage ** .68 * rng.uniform(.48, 1))
            image.putpixel((x, y), (shade, shade, shade, alpha))
    image.save(out / f"mineral_film_{stage}.png")
