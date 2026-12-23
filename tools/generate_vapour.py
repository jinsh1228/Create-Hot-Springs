"""Makes the vapour drawn while a shader pack is in use: textures/effect/vapour.png, six puffs side by side.

Banks of vapour are several blocks broad, so the 16-pixel puffs of the plain game show as squares in the soft light of a shader pack.
The rim is frayed by noise, so that no puff is round.
The game makes the fainter ones from these when it loads them (client/SteamLayer.java).
"""
import pathlib

import numpy as np
from PIL import Image

SIZE = 96
LOOKS = 6
OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/japanese_hot_springs/textures/effect/vapour.png"


def noise(rng, cells):
    """Smooth noise from 0 to 1 with that many cells across."""
    grid = rng.random((cells + 2, cells + 2))
    at = np.linspace(0, cells, SIZE, endpoint=False) + .5
    i = at.astype(int)
    f = at - i
    f = f * f * f * (f * (f * 6 - 15) + 10)
    top = grid[i][:, i] * (1 - f) + grid[i][:, i + 1] * f
    low = grid[i + 1][:, i] * (1 - f) + grid[i + 1][:, i + 1] * f
    return top * (1 - f[:, None]) + low * f[:, None]


def billow(rng, start, octaves):
    total = sum(noise(rng, start * 2 ** o) * .55 ** o for o in range(octaves))
    return total / sum(.55 ** o for o in range(octaves))


puffs = []
for index in range(LOOKS):
    rng = np.random.default_rng(4100 + index)
    axis = (np.arange(SIZE) + .5) / SIZE * 2 - 1
    x, y = np.meshgrid(axis * .78, axis * .78)
    x = x + (billow(rng, 3, 3) - .5) * .75
    y = y + (billow(rng, 3, 3) - .5) * .75
    # A few lobes of different sizes, so that no puff is round.
    body = np.zeros((SIZE, SIZE))
    for lobe in range(5):
        angle = lobe * 2.4 + index
        away = 0 if lobe == 0 else rng.uniform(.18, .38)
        broad = .62 if lobe == 0 else rng.uniform(.3, .46)
        r = np.hypot(x - away * np.cos(angle), y - away * np.sin(angle)) / broad
        body = np.maximum(body, np.clip(1 - r, 0, 1) ** 1.25)
    wisps = billow(rng, 4, 5)
    alpha = np.clip(body * 1.25 * (.35 + 1.3 * np.clip((wisps - .25) * 1.7, 0, 1)), 0, .92)
    # Nothing touches the edge of the sprite.
    edge = np.maximum(np.abs(np.meshgrid(axis, axis)[0]), np.abs(np.meshgrid(axis, axis)[1]))
    alpha *= np.clip((1 - edge) / .12, 0, 1)
    # Never quite white, which some packs take for snow.
    shade = 228 + 22 * np.clip(body + .5 * (wisps - .5), 0, 1)
    puffs.append(np.dstack([shade, shade + 1, shade + 2, alpha * 255]).round().astype("uint8"))
OUT.parent.mkdir(exist_ok=True)
Image.fromarray(np.hstack(puffs), "RGBA").save(OUT, optimize=True)
