"""The water of a tall fall: torn white masses with trailing tails, the loose drops around them and the mist that drifts off its sides.

Each sprite is a soft-edged ribbon seen from the front, two blocks wide and up to eight blocks long. It is periodic from top to bottom and
sinks a little every tick, by much less than the length of what is seen in it: a longer step would look like water that stands still or climbs.
The mist sinks at a quarter of the pace, in two layers of which one overtakes the other. The sides fade out, so that ribbons laid over one
another show no edges.
"""
from pathlib import Path
import math
import random
import sys

import numpy as np
from PIL import Image

WIDTH = 32
HEIGHT = 128
SINKS = 4
root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/japanese_hot_springs/textures/block'


def comet(field, x, y, width, tail, strength):
    """Water torn off in one piece: a blunt front that sinks first and a tail that frays out above it."""
    for py in range(math.floor(y - tail), math.ceil(y + width * 1.4) + 1):
        behind = y - py
        if behind >= 0:
            left = max(0, 1 - behind / tail)
            half = width * left ** .7
            weight = left ** 1.2
        else:
            half = width * math.sqrt(max(0, 1 - (behind / (width * 1.4)) ** 2))
            weight = 1
        if half <= .05:
            continue
        for px in range(max(0, math.floor(x - half)), min(WIDTH - 1, math.ceil(x + half)) + 1):
            across = abs(px - x) / half
            if across < 1:
                field[py % HEIGHT, px] += strength * weight * (1 - across ** 2)


def middle(x):
    """The share of the water at a place across the ribbon."""
    return math.exp(-((x - WIDTH / 2 + .5) / (WIDTH * .27)) ** 2)


def write(name, frames, ticks):
    strip = np.concatenate(frames)
    path = root / f'{name}.png'
    Image.fromarray(strip, 'RGBA').save(path)
    smooth = ',"interpolate":true' if ticks > 1 else ''
    path.with_suffix('.png.mcmeta').write_text('{"animation":{"frametime":%d,"width":%d,"height":%d%s}}\n' % (ticks, WIDTH, HEIGHT, smooth))


def save(name, field, grain, low):
    alpha = 1 - np.exp(-field)
    alpha = np.clip(alpha * (1 - .22 * grain), 0, 1)
    # Few steps, like every other texture of the game.
    alpha = np.round(alpha * 9) / 9
    alpha[alpha < .12] = 0
    # Thick water is brightest where most of it is, or a full fall would be one white sheet.
    light = np.clip(field / np.quantile(field[field > .05], .93), 0, 1) ** .8
    light = np.clip(.08 + light - .16 * grain, 0, 1)
    tile = np.zeros((HEIGHT, WIDTH, 4), np.uint8)
    for channel, dark in enumerate(low):
        tile[..., channel] = np.round(dark + (255 - dark) * light)
    tile[..., 3] = np.round(255 * alpha)
    write(name, [np.roll(tile, row, 0) for row in range(0, HEIGHT, SINKS)], 1)


rng = random.Random(1871)
noise = np.random.default_rng(1871)

field = np.zeros((HEIGHT, WIDTH))
for _ in range(210):
    x = rng.gauss(WIDTH / 2 - .5, WIDTH * .2)
    width = rng.uniform(1.4, 4)
    if width + .5 < x < WIDTH - 1.5 - width:
        comet(field, x, rng.uniform(0, HEIGHT), width, rng.uniform(7, 26), rng.uniform(.5, 1.4) * (.3 + .7 * middle(x)))
# Where the water has just been torn away, the rock behind shows through.
for _ in range(9):
    x = rng.uniform(4, WIDTH - 5)
    y = rng.uniform(0, HEIGHT)
    wide = rng.uniform(1.5, 4)
    tall = rng.uniform(3, 8)
    for py in range(HEIGHT):
        for px in range(WIDTH):
            dy = min(abs(py - y), HEIGHT - abs(py - y))
            field[py, px] *= 1 - .65 * math.exp(-((px - x) / wide) ** 2 - (dy / tall) ** 2)
save('fall_mass', field, noise.random((HEIGHT, WIDTH)), (168, 192, 203))

field = np.zeros((HEIGHT, WIDTH))
for _ in range(95):
    x = rng.uniform(2, WIDTH - 3)
    comet(field, x, rng.uniform(0, HEIGHT), rng.choice((.6, .8, .8, 1.2)), rng.uniform(2, 9), rng.uniform(.6, 1.6) * (.4 + .6 * middle(x)))
save('fall_drops', field, noise.random((HEIGHT, WIDTH)), (196, 216, 224))

# Mist has no grain and no outline: billows of all sizes that run into one another.
rows, columns = np.mgrid[0:HEIGHT, 0:WIDTH]


def billows(count):
    field = np.zeros((HEIGHT, WIDTH))
    for _ in range(count):
        size = rng.uniform(2.5, 7)
        x = rng.gauss(WIDTH / 2 - .5, WIDTH * .16)
        down = np.abs(rows - rng.uniform(0, HEIGHT))
        down = np.minimum(down, HEIGHT - down)
        field += rng.uniform(.15, .5) * np.exp(-((columns - x) / size) ** 2 - (down / (size * rng.uniform(1.2, 2.4))) ** 2)
    return field


slow = billows(38)
fast = billows(32)
sides = np.clip(np.minimum(columns, WIDTH - 1 - columns) / 7, 0, 1)
frames = []
for row in range(0, HEIGHT, 2):
    alpha = (1 - np.exp(-1.1 * (np.roll(slow, row, 0) + np.roll(fast, 2 * row, 0)))) * sides ** 1.5
    tile = np.zeros((HEIGHT, WIDTH, 4), np.uint8)
    tile[..., :3] = (244, 249, 251)
    tile[..., 3] = np.round(235 * alpha)
    frames.append(tile)
write('fall_mist', frames, 2)
