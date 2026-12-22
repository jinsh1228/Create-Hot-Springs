"""The surplus water of baths and flumes: ripples on the film that lies on a wall or a floor, and rivulets that run down.

Both tiles cover two blocks each way and repeat in both directions; both loop in 32 frames. Neutral luminance only: the colour comes from
the renderer (client/Overflow.java)."""
from pathlib import Path
import math
import random

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/japanese_hot_springs/textures/block'
SIZE = 32
FRAMES = 32
Y, X = np.mgrid[0:SIZE, 0:SIZE] * 2 * math.pi / SIZE


def waves(rng, count, low, high, speeds):
    """Waves that fit the tile and the loop a whole number of times, in all directions."""
    found = []
    while len(found) < count:
        kx, ky = (rng.randint(-int(high), int(high)) for _ in range(2))
        if low <= math.hypot(kx, ky) <= high:
            found.append((kx, ky, rng.choice(speeds), rng.uniform(0, 2 * math.pi)))
    return found


def field(found, turn):
    return sum(np.sin(kx * X + ky * Y + w * turn + phase) for kx, ky, w, phase in found) / math.sqrt(len(found) / 2)


def save(name, frames, frametime, interpolate):
    strip = np.concatenate(frames).round().clip(0, 255).astype(np.uint8)
    Image.fromarray(strip, 'RGBA').save(OUT / f'{name}.png')
    flag = ',"interpolate":true' if interpolate else ''
    (OUT / f'{name}.png.mcmeta').write_text('{"animation":{"frametime":%d%s}}\n' % (frametime, flag))


def ripples():
    """Broken, curved lines of light, as thin water in motion throws them."""
    rng = random.Random(1201)
    lines = waves(rng, 11, 1.5, 4.2, [-2, -1, 1, 2])
    lit = waves(rng, 6, 1, 2.5, [-1, 1])
    frames = []
    for frame in range(FRAMES):
        turn = 2 * math.pi * frame / FRAMES
        value = field(lines, turn)
        # Mostly broad and faint, with only the brightest places drawn together into a line: hard thin lines would look like cracks.
        crest = .3 * np.exp(-(value / .3) ** 2) + .5 * np.exp(-(value / .75) ** 2)
        light = np.clip(.45 + .55 * field(lit, turn), 0, 1)
        # A few steps of brightness, like the pixels of the game's own water.
        alpha = np.round(np.minimum(1, crest * light) * 6) / 6 * 235
        frames.append(np.dstack([np.full((SIZE, SIZE), 255.)] * 3 + [alpha]))
    save('overflow_ripple', frames, 2, True)


def rivulets():
    """Water running down: a thin sheet with thicker, brighter threads that wander a little from side to side."""
    rng = random.Random(1213)
    threads = [(rng.uniform(0, SIZE), rng.uniform(1.1, 2.6), rng.uniform(.4, 1.5), rng.choice([1, 1, 2]), rng.uniform(0, 6.28), rng.uniform(.5, 1))
        for _ in range(13)]
    beads = waves(rng, 7, 1, 3, [0])
    grain = np.array([[rng.random() for _ in range(SIZE)] for _ in range(SIZE)])
    y, x = np.mgrid[0:SIZE, 0:SIZE].astype(float)
    thick = np.zeros((SIZE, SIZE))
    for at, width, sway, turns, phase, strength in threads:
        centre = at + sway * np.sin(turns * Y + phase)
        gap = np.abs((x - centre + SIZE / 2) % SIZE - SIZE / 2)
        pulse = .72 + .28 * np.sin(rng.choice([1, 2, 3]) * Y + phase * 2)
        thick = np.maximum(thick, strength * pulse * np.exp(-(gap / width) ** 2))
    thick = np.clip(thick + .13 * field(beads, 0) + .1 * (grain - .5), 0, 1)
    thick = np.round(thick * 7) / 7
    value = 188 + 60 * thick
    tile = np.dstack([value] * 3 + [112 + 92 * thick])
    save('overflow_run', [np.roll(tile, frame, axis=0) for frame in range(FRAMES)], 1, False)


ripples()
rivulets()
