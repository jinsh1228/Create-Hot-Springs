"""Condensation: the fog and a running drop on window panes, the ring of a drop on the water, and the gleam of a wet body.

The pattern of the panes runs on over eight blocks across and four down, so that no two neighbours look alike; how thick the film is comes from the
renderer (client/WindowFog.java). The gleam follows the layout of a player skin (client/WetBody.java) and loops in 16 frames."""
from pathlib import Path
import random

import numpy as np
from PIL import Image

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/japanese_hot_springs'
BLOCK = ASSETS / 'textures/block'
BODY = ASSETS / 'textures/entity/wet_body'
WIDE = 128
HIGH = 64
FRAMES = 16


def soft(rng, cells):
    """Smooth noise from 0 to 1 over the whole tile, which goes on where it ends."""
    grid = np.array([[rng.random() for _ in range(2 * cells)] for _ in range(cells)])

    def axis(size, count):
        at = np.arange(size) / size * count
        low = at.astype(int)
        part = at - low
        return low, (low + 1) % count, part * part * (3 - 2 * part)

    low, high, part = axis(HIGH, cells)
    rows = grid[low] * (1 - part)[:, None] + grid[high] * part[:, None]
    low, high, part = axis(WIDE, 2 * cells)
    return rows[:, low] * (1 - part) + rows[:, high] * part


def save(path, rgba):
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(np.clip(np.round(rgba), 0, 255).astype(np.uint8), 'RGBA').save(path)


def fog():
    """An even breath of fog: fine beads that cannot be told apart."""
    rng = random.Random(7100)
    out = np.zeros((HIGH, WIDE, 4))
    alpha = 186 + 30 * (soft(rng, 7) - .5) + 24 * (soft(rng, 17) - .5)
    for y in range(HIGH):
        for x in range(WIDE):
            grain = rng.gauss(0, 5)
            out[y, x] = (232 + grain, 239 + grain, 242 + grain, alpha[y, x] + rng.gauss(0, 7))
    save(BLOCK / 'window_fog.png', out)


def drop():
    """One drop on the glass, as wide as the tile: clear, dark at the upper rim, bright below, with a glint."""
    y, x = np.mgrid[0:16, 0:16] + .5
    # Rounder below than above.
    r = np.hypot((x - 8) / 7.4, (y - 8.6) / np.where(y < 8.6, 8.2, 6.8))
    inside = np.clip((1.04 - r) * 8, 0, 1)
    down = np.clip((y - 2) / 12, 0, 1)
    out = np.zeros((16, 16, 4))
    for channel, (dark, bright) in enumerate(((58, 238), (84, 247), (106, 252))):
        out[..., channel] = dark + (bright - dark) * down
    out[..., 3] = inside * (150 + 80 * np.clip(r, 0, 1) ** 3 + 20 * down)
    out[3:6, 5:7] = (255, 255, 255, 240)
    save(BLOCK / 'window_drop.png', out)


def ring():
    y, x = np.mgrid[0:16, 0:16] + .5
    r = np.hypot(x - 8, y - 8)
    outer = np.clip(1 - np.abs(r - 6.6) / 1.1, 0, 1)
    inner = np.clip(1 - np.abs(r - 3.4) / .9, 0, 1) * .45
    out = np.full((16, 16, 4), 255.)
    out[..., 0] = 236
    out[..., 1] = 248
    out[..., 3] = 235 * np.maximum(outer, inner)
    save(ASSETS / 'textures/particle/dew_ring.png', out)


def boxes(slim):
    """u, v, width, height and depth of every box of the skin layout, inner and outer."""
    arm = 3 if slim else 4
    return [(0, 0, 8, 8, 8), (32, 0, 8, 8, 8), (16, 16, 8, 12, 4), (16, 32, 8, 12, 4), (40, 16, arm, 12, 4), (40, 32, arm, 12, 4),
            (0, 16, 4, 12, 4), (0, 32, 4, 12, 4), (16, 48, 4, 12, 4), (0, 48, 4, 12, 4), (32, 48, arm, 12, 4), (48, 48, arm, 12, 4)]


DROP = (206, 226, 240, 120)
SPARK = (240, 248, 254, 170)
SHADE = (36, 52, 68, 70)
SHEEN = (222, 236, 248)
FINE = 2
# The boxes of the hat, jacket, sleeves and trousers stand off the body: a drop on them would hang in the air.
OUTER = (1, 3, 5, 7, 9, 11)


def body(slim):
    """Twice as fine as the skin. Wet cloth and hair gleam in soft streaks, and a single drop runs down here and there: no beads side by side."""
    frames = [np.zeros((64 * FINE, 64 * FINE, 4)) for _ in range(FRAMES)]

    def put(images, face, x, y, color):
        left, top, wide, high = face
        if 0 <= x < wide and 0 <= y < high:
            for image in images:
                image[top + y, left + x] = color

    for number, (u, v, w, h, d) in enumerate(boxes(slim)):
        rng = random.Random(8300 + number * 17 + slim)
        w, h, d = w * FINE, h * FINE, d * FINE
        u, v = u * FINE, v * FINE
        faces = [(left, v + d, wide, h) for left, wide in ((u, d), (u + d, w), (u + d + w, d), (u + 2 * d + w, w))]
        for face in faces:
            wide = face[2]
            # Soft gleams that follow the fall of the cloth or the hair, wider in the middle.
            if number in (5, 11):
                # The sleeves are seen from close by, where a gleam beside the hand would hang in the air.
                continue
            arm = number in (4, 10)
            for _ in range(3 if arm else max(1, wide // 7)):
                # The hand is what its owner sees: it gleams too.
                x, y, long = rng.randrange(wide), rng.randrange(h * 3 // 4 if arm else h // 2), rng.randrange(h // 3, h * 2 // 3)
                for step in range(long):
                    rise = 1 - abs(2 * step / long - 1)
                    put(frames, face, x, y + step, SHEEN + (12 + (30 if arm else 46) * rise,))
                    if rise > .45:
                        put(frames, face, x + 1, y + step, SHEEN + (26 * rise,))
            # At most one drop on a side: it waits, runs down to the hem and starts again.
            if number in OUTER or wide < w and not arm and rng.random() < .6:
                continue
            x, start, top = rng.randrange(1, wide - 1), rng.randrange(FRAMES), rng.randrange(0, h // 4)
            quick = rng.choice((1, 2, 2))
            for frame, image in enumerate(frames):
                y = top + (frame - start) % FRAMES * quick
                for back in range(8, 0, -1):
                    if y - back >= top:
                        put([image], face, x, y - back, SHEEN + (74 - 8 * back,))
                put([image], face, x, y, DROP)
                put([image], face, x, y + 1, SPARK)
                put([image], face, x, y + 2, SHADE)
    name = 'slim' if slim else 'wide'
    for number, image in enumerate(frames):
        save(BODY / f'wet_body_{name}_{number}.png', image)


def main():
    fog()
    drop()
    ring()
    body(False)
    body(True)
    (ASSETS / 'particles/dew.json').write_text('{"textures": ["japanese_hot_springs:spray", "japanese_hot_springs:dew_ring"]}\n')


if __name__ == '__main__':
    main()
