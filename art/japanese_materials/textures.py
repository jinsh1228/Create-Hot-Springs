"""The 16x16 surfaces of the Japanese materials, drawn pixel by pixel."""
import math
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'tools'))
from block_art import PALETTE, Tile, grain, mottled, pal, rgb  # noqa: E402


# ---- Wood, lacquer, metal ------------------------------------------------------------------------------------------------------------
def lacquer(name):
    c = pal(name)
    t = grain(c[1:4], 7, spread=0)
    for x in (3, 11):
        for y in range(16):
            if (y * 5 + x) % 7 < 4:
                t[x, y] = c[3 if name != 'lacquer' else 4]
    return t


def metal(name, seed):
    c = pal(name)
    t = Tile(c[2])
    for x in range(16):
        for y in range(16):
            t[x, y] = c[(1, 2, 3, 4, 3, 2, 2, 1)[(x + seed) % 8]]
    return t


def seam(c):
    """The colour of a joint. The darkest shade of a dark palette is nearly black, and a line of it reads as a crack: use a softer one."""
    if sum(c[0][:3]) > 180:
        return c[0]
    return tuple((a + b) // 2 for a, b in zip(c[1], c[2]))


def boards(palette, seed, width=4):
    """Upright boards, each with its own grain, a lit left edge and a dark joint."""
    rng = random.Random(seed)
    c = pal(palette)
    t = Tile(w=16)
    for left in range(0, 16, width):
        tone = rng.choice((-1, 0, 0, 1))
        for x in range(width):
            y = 0
            while y < 16:
                run = rng.randint(2, 6)
                shade = max(1, min(len(c) - 1, 3 + tone + rng.choice((-1, 0, 0, 1))))
                for i in range(run):
                    t[left + x, min(15, y + i)] = seam(c) if x == width - 1 else c[shade]
                y += run
    return t


def yakisugi():
    """Cedar boards charred until the face cracks into scales; brown wood shows in a few of the cracks."""
    rng = random.Random(12)
    dark, shell, sheen, edge, brown = [rgb(v) for v in ('17171b', '232329', '33343c', '484a53', '4a3126')]
    t = Tile(shell)
    for left in range(0, 16, 4):
        y = rng.randint(0, 3)
        for row in range(16):
            t[left + 3, row] = dark
            t[left, row] = sheen
        while y < 16 + 3:
            for x in range(3):
                t[left + x, y + (x == 1)] = dark if rng.random() < .85 else brown
                t[left + x, y + 1 + (x == 1)] = edge if x < 2 and rng.random() < .7 else sheen
            y += rng.randint(3, 5)
    for x, y in ((1, 6), (6, 12), (9, 3), (13, 9), (5, 2)):
        t[x, y] = brown
    return t


# ---- Paper, plaster, straw -----------------------------------------------------------------------------------------------------------
def washi():
    """Handmade paper: long pale fibres in a warm sheet."""
    c = pal('washi')
    t = mottled('washi', 3, (3, 3, 4, 2), 24)
    for x, y, d in ((2, 3, 1), (9, 1, -1), (12, 8, 1), (5, 11, -1), (1, 13, 1), (10, 13, 1)):
        for i in range(3):
            t[x + i, y + i * d] = c[4]
        t[x + 3, y + 3 * d] = c[2]
    return t


def plaster():
    return mottled('plaster', 21, (3, 3, 3, 4, 2), 30)


def igusa(seed=5):
    """Woven rush: fine upright reeds crossed by the faint lines of the warp."""
    rng = random.Random(seed)
    c = pal('igusa')
    t = Tile()
    for x in range(16):
        tone = (3, 2, 3, 4)[x % 4]
        for y in range(16):
            shade = tone + rng.choice((0, 0, 0, 0, -1, 1))
            if y % 4 == 3:
                shade = max(1, shade - 1) if x % 2 else shade
            t[x, y] = c[max(1, min(5, shade))]
    return t


def tatami_top(half):
    """One end of a mat: the cloth borders run along both sides and the end nearest the sitter is folded under."""
    t = igusa()
    i, b = pal('indigo'), pal('brass')
    for x in (0, 15):
        inner = 1 if x == 0 else 14
        for y in range(16):
            t[x, y] = b[2] if (y + 2 * half) % 4 == 1 else i[2 if y % 2 else 1]
            t.tint(inner, y, .9)
    dark = pal('igusa')[0]
    for x in range(1, 15):
        t[x, 15] = dark
        t.tint(x, 14, .93)
    return t


def ryukyu_top(crosswise):
    """A half mat without borders. Laid by turns, the straw catches the light differently."""
    t = igusa(9)
    if crosswise:
        t.im = t.im.transpose(4)
        t.px = t.im.load()
        for y in range(16):
            for x in range(16):
                t.tint(x, y, .91)
    c = pal('igusa')
    for i in range(16):
        t[i, 15] = c[0]
        t[15, i] = c[0]
        t[i, 0] = c[4]
        t[0, i] = c[4]
    t[0, 15] = t[15, 0] = c[1]
    return t


def tatami_side():
    """A mat of pressed straw on a board floor."""
    t = Tile()
    c, w = pal('igusa'), pal('aged')
    rng = random.Random(4)
    for x in range(16):
        for y in range(16):
            t[x, y] = w[(2, 3, 3, 2, 3, 4, 3)[(x // 3 + y * 2) % 7]] if y > 4 else c[rng.choice((1, 2, 2, 3))]
        t[x, 0] = c[4]
        t[x, 4] = c[0]
        t[x, 5] = seam(w)
        t[x, 10] = seam(w)
        t[x, 11] = w[4]
    return t


# ---- Doors ---------------------------------------------------------------------------------------------------------------------------
def pattern_glass():
    """The frosted glass of old front doors, pressed with small diamonds."""
    a, b, c, d = [rgb(v) for v in ('a9c2bfc8', 'bfd3ccd2', 'd9e6dcdc', '8fadaebe')]
    t = Tile(a)
    for y in range(16):
        for x in range(16):
            u, v = (x + y) % 4, (x - y) % 4
            t[x, y] = c if u == 0 and v == 0 else b if u == 0 or v == 0 else d if u == 2 and v == 2 else a
    return t


def fusuma_sheet():
    """A pair of 16x32 papers: indigo clouds and gold dust on cream, and a pine on gold leaf."""
    c = pal('washi')
    clouds = Tile(c[3], h=32)
    rng = random.Random(8)
    for _ in range(60):
        x, y = rng.randrange(16), rng.randrange(32)
        clouds[x, y] = c[rng.choice((2, 4, 4))]
    i, g = pal('indigo'), pal('brass')
    for x, y, w in ((0, 23, 10), (3, 24, 13), (0, 25, 16), (6, 22, 4), (0, 27, 7), (9, 28, 7), (0, 29, 16)):
        for n in range(w):
            clouds[x + n, y] = i[5] if n in (0, w - 1) else i[4]
    clouds.rect(0, 26, 15, 26, i[4]).rect(0, 30, 15, 31, i[3])
    for x, y in ((4, 26), (5, 26), (6, 26), (12, 27), (13, 27), (1, 28), (2, 28)):
        clouds[x, y] = c[2]
    for x, y in ((2, 4), (11, 2), (7, 9), (13, 12), (4, 15), (9, 18), (1, 20), (14, 20), (6, 21)):
        clouds[x, y] = g[3]
    for x, y in ((3, 8), (12, 6), (8, 14)):
        clouds[x, y] = g[4]

    gold = Tile(rgb('cfae62'), h=32)
    leaf = [rgb(v) for v in ('bd9a50', 'cfae62', 'dcc07a', 'e7d093')]
    for y in range(32):
        for x in range(16):
            gold[x, y] = leaf[1 if (x // 8 + y // 8) % 2 else 2]
            if x % 8 == 0 or y % 8 == 0:
                gold[x, y] = leaf[0 if (x + y) % 3 else 1]
    for _ in range(26):
        gold[rng.randrange(16), rng.randrange(32)] = leaf[3]
    bark = [rgb(v) for v in ('3a261c', '553625', '6f4a33')]
    trunk = [(8, 31), (8, 30), (8, 29), (7, 28), (7, 27), (6, 26), (6, 25), (6, 24), (7, 23), (8, 22), (9, 21), (9, 20), (9, 19), (8, 18),
             (7, 17), (7, 16), (7, 15), (8, 14)]
    for x, y in trunk:
        gold[x, y] = bark[2]
        gold[x + 1, y] = bark[1]
        gold[x + 2, y] = bark[0]
    for x, y in ((5, 23), (4, 22), (3, 22), (11, 20), (12, 19), (5, 16), (4, 15)):
        gold[x, y] = bark[0]
    green = [rgb(v) for v in ('1d3a2e', '2b5440', '417253', '64936a')]
    for cx, cy, w in ((3, 21, 6), (12, 18, 6), (4, 13, 7), (9, 10, 8), (5, 7, 5)):
        for dy, inset in enumerate((2, 1, 0, 1)):
            for dx in range(inset, w - inset):
                x, y = cx - w // 2 + dx, cy - 2 + dy
                if 0 <= x < 16:
                    gold[x, y] = green[3 if dy == 0 else 2 if dy == 1 else 1 if dy == 2 else 0]
        if 0 <= cx < 16:
            gold[cx, cy - 1] = green[3]
    return clouds, gold


# ---- Roof ----------------------------------------------------------------------------------------------------------------------------
def kawara_top(name):
    """Tiles seen from above, running up the slope: the rolls stand at pixels 3 to 5 and 11 to 13, and every course covers half a block."""
    c = pal(name)
    t = Tile(c[2])
    rng = random.Random(3)
    profile = (2, 2, 3, 4, 5, 3, 1, 1)
    for x in range(16):
        for y in range(16):
            shade = profile[x % 8]
            course = y % 8
            if course == 7:
                shade = max(1, shade - 2)
            elif course == 6:
                shade = min(5, shade + 1)
            elif course == 0:
                shade = max(0, shade - 1)
            elif rng.random() < .07:
                shade = max(0, shade - 1)
            t[x, y] = c[shade]
    return t


def kawara_side(name):
    """The gable face of a tiled roof: thin courses of flat tiles bedded one on another, with here and there a joint."""
    c = pal(name)
    t = Tile(c[2])
    rng = random.Random(13)
    y = 0
    for height in (3, 2, 3, 3, 2, 3):
        joint = rng.randrange(16)
        for x in range(16):
            for dy in range(height):
                shade = 1 if dy == height - 1 else 3 if dy == 0 else 2
                if dy == 0 and rng.random() < .22:
                    shade = 4
                if dy < height - 1 and x == joint:
                    shade = 1
                t[x, y + dy] = c[shade]
        y += height
    return t


def kawara_edge(name):
    """The front edge of a course, with the round end of every roll above a thin lip."""
    c = pal(name)
    t = kawara_side(name)
    for y in range(16):
        for x in range(16):
            t[x, y] = c[(4, 3, 2, 1)[y % 4]]
    return t


def round_end(name):
    """The round end tile: a comma swirl in a ring, 4 pixels across, for each quarter of the texture."""
    c = pal(name)
    t = Tile(c[2])
    rows = ('.44.', '4513', '4153', '.33.')
    for y in range(0, 16, 4):
        for x in range(0, 16, 4):
            t.draw(x, y, rows, {str(i): c[i] for i in range(6)} | {'.': c[1]})
    return t


def demon(name):
    c = pal(name)
    rows = ('..5..........5..',
            '..44........44..',
            '..344444444443..',
            '..344555555443..',
            '.33443344334433.',
            '.35500144100553.',
            '.34050044005043.',
            '.34400155100443.',
            '.33445555554433.',
            '.34554011045543.',
            '.35000000000053.',
            '.35050550550553.',
            '.35500000000553.',
            '.34505055050543.',
            '.33455555555433.',
            '.22333333333322.')
    t = Tile(c[2])
    t.draw(0, 0, rows, {str(i): c[i] for i in range(6)})
    return t


# ---- Walls ---------------------------------------------------------------------------------------------------------------------------
def namako():
    """Slate tiles set corner-up with ridges of white plaster over the joints."""
    k = pal(('2d333b', '3a424b', '47515b', '56616b'))
    w = pal('plaster')
    t = Tile(k[1])
    rng = random.Random(6)
    for y in range(16):
        for x in range(16):
            a, b = (x + y) % 16, (x - y) % 16
            near = min(a, 16 - a, b, 16 - b)
            if near <= 1:
                t[x, y] = w[4 if near == 0 else 2]
            elif a == 2 or b == 14:
                t[x, y] = k[0]
            else:
                t[x, y] = k[rng.choice((1, 1, 2, 2, 3)) if y < 8 else rng.choice((1, 1, 1, 2))]
    return t


# ---- Bath tiles ----------------------------------------------------------------------------------------------------------------------
def hexagon(ground, accent, grout):
    """Porcelain hexagons, two to a row and staggered, with one coloured tile in every four."""
    g, a = pal(ground), pal(accent)
    rng = random.Random(4)
    t = Tile(rgb(grout))
    middles = [(3.5, 3.5, a), (11.5, 3.5, g), (7.5, 11.5, g), (15.5, 11.5, g)]
    for y in range(16):
        for x in range(16):
            near = []
            for cx, cy, tone in middles:
                dx, dy = (x - cx + 8) % 16 - 8, (y - cy + 8) % 16 - 8
                near.append((math.hypot(dx, dy), dx, dy, tone))
                # The same tile again, seen across the edge of the texture.
                near.append((math.hypot(16 - abs(dx), dy), 9, 9, tone))
            near.sort(key=lambda n: n[0])
            first, second = near[0], near[1]
            along = math.hypot(first[1], first[2])
            if (second[0] ** 2 - first[0] ** 2) / 16 < .55 and (first[1] >= 0 or first[2] > 0 and first[1] > -3):
                continue
            shade = 3 if first[2] <= -2.5 or first[1] <= -2.5 else 1 if first[2] >= 3.5 else 2
            if along < 2 and rng.random() < .2:
                shade = 3
            t[x, y] = first[3][shade]
    return t


def mosaic(colors, grout, seed):
    """Small round-cornered tiles in mixed glazes, as on the floor of an old public bath."""
    rng = random.Random(seed)
    t = Tile(rgb(grout))
    last = {}
    for row in range(4):
        for col in range(4):
            choice = rng.choice([c for c in range(len(colors)) if c not in (last.get((row, col - 1)), last.get((row - 1, col)))])
            last[row, col] = choice
            base, light, dark = [rgb(v) for v in colors[choice]]
            x, y = col * 4, row * 4
            t.rect(x, y, x + 2, y + 2, base)
            t[x, y] = light
            t[x + 1, y] = light
            t[x + 2, y + 2] = dark
    return t


# ---- Stone ---------------------------------------------------------------------------------------------------------------------------
def granite(seed, light=0):
    """Mikage granite: white and grey grains, black mica and a little pink feldspar."""
    rng = random.Random(seed)
    c = pal(('55565a', '7b7c7e', '98989a', 'aeadad', 'c3c1bf', 'd6d3cf'))
    t = Tile(c[3])
    for y in range(16):
        for x in range(16):
            t[x, y] = c[rng.choices((1, 2, 3, 4, 5), (1, 4, 7, 5 + light * 2, 2 + light))[0]]
    for _ in range(11 - light * 3):
        x, y = rng.randrange(16), rng.randrange(16)
        t[x, y] = c[0]
    for _ in range(9):
        t[rng.randrange(16), rng.randrange(16)] = rgb('c2aaa2')
    return t


def polished_granite():
    t = granite(31, 1)
    c = pal(('77787b', 'dddad6'))
    for i in range(16):
        t[i, 0] = t[0, i] = c[1]
        t[i, 15] = t[15, i] = c[0]
    t[15, 0] = t[0, 15] = rgb('aaa9a9')
    return t


def rounded_stones(seed, count, colors, gap, moss=None, squash=1.0):
    """River stones packed over a seamless square, lit from the upper left."""
    rng = random.Random(seed)
    seeds = []
    tries = 0
    while len(seeds) < count and tries < 4000:
        tries += 1
        x, y = rng.uniform(0, 16), rng.uniform(0, 16)
        apart = 15.2 / math.sqrt(count) * (1 - tries / 9000)
        if all(math.hypot(min(abs(x - a), 16 - abs(x - a)), min(abs(y - b), 16 - abs(y - b)) * squash) > apart for a, b, *_ in seeds):
            seeds.append((x, y, rng.randrange(len(colors)), rng.uniform(.9, 1.12)))
    t = Tile(rgb(gap))
    for py in range(16):
        for px in range(16):
            near = []
            for x, y, tone, size in seeds:
                dx = (px + .5 - x + 8) % 16 - 8
                dy = ((py + .5 - y + 8) % 16 - 8)
                near.append((math.hypot(dx, dy * squash) / size, dx, dy, tone))
            near.sort()
            first, second = near[0], near[1]
            edge = second[0] - first[0]
            if edge < .95:
                if moss and rng.random() < .4:
                    t[px, py] = rgb(moss)
                continue
            shades = [rgb(v) for v in colors[first[3]]]
            slope = (-first[1] - first[2] * 1.3) / 3.2
            level = 1 if slope < -.55 else 3 if slope > .55 else 2
            if edge < 1.9 and slope < .2:
                level = max(0, level - 1)
            t[px, py] = shades[level]
    return t


RIVER = (('4a5158', '606870', '79828a', '98a0a5'), ('55524b', '6e6a60', '898476', 'a8a292'), ('474b46', '5c625a', '747b70', '939a8c'),
         ('5b4f4a', '75665e', '907f75', 'ad9c90'))
FLAT = (('6a6459', '847c6e', '9c9483', 'b4ac99'), ('5c6160', '747a78', '8c918d', 'a5a9a3'), ('705f51', '8a7664', 'a28d79', 'b9a58f'))


def stacked_stone():
    """Thin slabs laid dry, for the outside of a natural stone rim."""
    rng = random.Random(15)
    t = Tile(rgb('5b574e'))
    y = 0
    for height in (3, 2, 4, 3, 4):
        x = rng.randrange(6)
        end = x + 16
        while x < end:
            w = min(rng.randint(4, 8), end - x)
            if end - x - w < 3:
                w = end - x
            shades = [rgb(v) for v in rng.choice(FLAT)]
            for dy in range(height - 1):
                for dx in range(w - 1):
                    level = 3 if dy == 0 else 1 if dy == height - 2 and height > 2 else 2
                    if rng.random() < .15:
                        level = max(1, level - 1)
                    t[x + dx, y + dy] = shades[level]
            x += w
        y += height
    return t


# ---- Lamps, cloth and fittings -------------------------------------------------------------------------------------------------------
YU = ('......##...', '##....##...', '##..######.', '##.##.##.##', '####..##.##', '###...##.##', '##..######.', '##...##....', '....##.....')


def lantern(palette, ink, mark):
    """The paper of a chochin: bamboo hoops every other row and a mark brushed on it. It covers 10 pixels in the middle."""
    c = pal(palette)
    t = Tile(c[3])
    for y in range(16):
        for x in range(16):
            side = abs(x - 7.5)
            shade = 4 if side < 2.6 else 3 if side < 4.6 else 2
            t[x, y] = c[shade - (1 if y % 2 else 0)]
    if mark == 'yu':
        rows = ('....#...', '#.#####.', '##..#.##', '#...#..#', '#..##.##', '#.#####.', '....#...', '...#....')
        t.draw(4, 4, rows, {'#': rgb(ink)})
    else:
        rows = ('#..#####.', '.#.#...#.', '...#####.', '#..#...#.', '.#.#####.', '..#......', '...######', '.#.#.#.#.', '#.#.#.##.')
        t.draw(3, 4, rows, {'#': rgb(ink)})
    return t


def andon_paper():
    """Lamp-lit paper: brightest by the flame, browner to the corners."""
    c = pal(('c98f4b', 'dcae66', 'ecc984', 'f7e0a6', 'fdf0c8'))
    t = Tile()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, (y - 9) * .8)
            t[x, y] = c[4 if d < 3 else 3 if d < 5.4 else 2 if d < 8 else 1]
    return t


def umbrella(palette, ring):
    """Oiled paper seen from above: sixteen ribs from the middle, a pale ring and a dark rim. It spans a whole texture."""
    c = pal(palette)
    t = Tile(c[3], 32, 32)
    for y in range(32):
        for x in range(32):
            dx, dy = x - 15.5, y - 15.5
            r = math.hypot(dx, dy)
            turn = (math.atan2(dy, dx) / math.tau * 16) % 1
            shade = 3 if turn < .55 else 2
            if abs(turn - .5) < .5 and min(turn, 1 - turn) * math.tau * r / 16 < .5 and r > 2:
                shade = 1
            t[x, y] = c[shade]
            if ring and 8.4 < r < 11.2:
                t[x, y] = pal('washi')[4 if shade == 3 else 3 if shade == 2 else 1]
            if r < 2.3:
                t[x, y] = pal('lacquer')[2]
    return t


def zabuton(palette):
    """A cushion of kasuri cotton: small woven crosses, a stitched middle and piped edges."""
    c = pal(palette)
    t = Tile(c[2])
    rng = random.Random(2)
    for y in range(16):
        for x in range(16):
            t[x, y] = c[2 if rng.random() < .8 else 3]
    pale = rgb('e9dfc4')
    for cx, cy in ((4, 4), (11, 4), (4, 11), (11, 11), (7, 7), (8, 8)):
        for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)) if (cx, cy) not in ((7, 7), (8, 8)) else ((0, 0),):
            t[cx + dx, cy + dy] = c[4]
    t[7, 7] = t[8, 8] = t[7, 8] = t[8, 7] = pale
    for i in range(16):
        for edge in (1, 14):
            t[i, edge] = c[3] if edge == 1 else c[1]
            t[edge, i] = c[3] if edge == 1 else c[1]
        for edge in (0, 15):
            t[i, edge] = c[1]
            t[edge, i] = c[1]
    return t


def quilt():
    """A cotton quilt printed with big faded flowers and leaves."""
    c = pal(('5f2330', '7d3240', '96434d', 'ab5a5e', 'c67d78'))
    t = mottled(('5f2330', '7d3240', '8b3a47', '96434d', 'ab5a5e'), 5, (2, 2, 3), 18)
    flower = ('.ab.', 'abcb', 'bcab', '.ba.')
    ink = {'a': rgb('f0dcc0'), 'b': rgb('e3b69a'), 'c': rgb('d9a441')}
    for x, y in ((1, 2), (9, 0), (5, 8), (12, 9), (0, 12)):
        t.draw(x, y, flower, ink)
    for x, y in ((6, 3), (7, 4), (4, 6), (10, 6), (11, 5), (9, 12), (10, 13), (15, 6), (3, 11), (13, 14)):
        t[x, y] = rgb('6f8a62')
        t[x + 1, y] = rgb('4d6b51')
    return t


def cotton():
    return mottled(('cbbfa8', 'ddd3be', 'ebe4d3', 'f5f0e3', 'fcf9f0'), 9, (3, 3, 4, 2), 26)


def mirror():
    """An old bath mirror: silvered glass with two gleams, a spot of tarnish, and the painted advertisement along its foot."""
    t = Tile(rgb('93b3ba'))
    for y in range(16):
        for x in range(16):
            t[x, y] = rgb(('88aab3', '93b3ba', '9fbec2')[(x // 5 + y // 6) % 3 if y < 12 else 1])
    for o, color in ((6, 'c7dedb'), (7, 'e2efe9'), (8, 'c7dedb'), (13, 'b4d0d0'), (14, 'b4d0d0')):
        for y in range(1, 12):
            x = o + 3 - y // 1 + 3
            if 2 <= x <= 13:
                t[x, y] = rgb(color)
    for x, y in ((13, 2), (13, 3), (12, 2), (2, 10), (3, 11)):
        t[x, y] = rgb('6f8c8d')
    t.rect(2, 12, 13, 14, 'e9e2cf')
    t.draw(3, 12, ('b.bb.rr.b.b', 'bb.b.r.r.bb', 'b.bb.rr.b.b'), {'b': rgb('33507c'), 'r': rgb('a83a34')})
    s = pal('steel')
    t.frame(0, 0, 15, 15, s[4], s[1]).frame(1, 1, 14, 15, s[2], s[2])
    t.rect(1, 15, 15, 15, s[1])
    return t


def enamel():
    c = pal(('5f7d72', '76968a', '8dad9f', 'a2bfb1', 'bbd2c5'))
    return mottled(c, 14, (2, 2, 3, 1), 14)


def locker_front(opened):
    """Four enamelled steel doors with a number plate, a keyhole and vents each."""
    c = pal(('48625a', '5f7d72', '76968a', '8dad9f', 'a2bfb1', 'bbd2c5'))
    t = Tile(c[1])
    digits = {(0, 0): ('...', '.#.', '...'), (1, 0): ('...', '#.#', '...'), (0, 1): ('.#.', '...', '#.#'), (1, 1): ('#.#', '...', '#.#')}
    for row in range(2):
        for col in range(2):
            x, y = col * 8, row * 8
            if opened and (row, col) == (0, 1):
                t.rect(x, y, x + 7, y + 7, rgb('1d2422')).rect(x + 1, y + 5, x + 6, y + 6, rgb('ebe4d3'))
                t.rect(x + 1, y + 4, x + 5, y + 4, rgb('c65b52')).rect(x + 1, y + 7, x + 6, y + 7, c[0])
                continue
            t.rect(x, y, x + 7, y + 7, c[3]).frame(x, y, x + 7, y + 7, c[5], c[1])
            t.rect(x + 7, y, x + 7, y + 7, c[0])
            t.rect(x + 1, y + 1, x + 3, y + 3, rgb('efe6cf'))
            t.draw(x + 1, y + 1, digits[col, row], {'#': rgb('7a2524')})
            t[x + 5, y + 4] = rgb('d3b059')
            t[x + 5, y + 5] = rgb('3b3033')
            for v in (5, 6):
                t[x + 2, y + v] = t[x + 3, y + v] = c[1] if v == 5 else c[4]
    return t


def shoe_front(opened):
    """Six small wooden doors, each with the wooden tag that is its key."""
    w = pal('aged')
    h = pal('hinoki')
    t = grain('aged', 41)
    for row in range(3):
        for col in range(2):
            x, y = col * 8, row * 5 + (row > 0)
            high = 4
            if opened and (row, col) == (1, 1):
                t.rect(x, y, x + 7, y + high, rgb('1d1310')).rect(x + 1, y + 3, x + 3, y + 3, w[5]).rect(x + 4, y + 3, x + 6, y + 3, rgb('98332c'))
                continue
            for yy in range(y, y + high + 1):
                for xx in range(x, x + 8):
                    t[xx, yy] = w[(3, 4, 3, 3, 4)[(xx * 3 + yy) % 5]]
            t.frame(x, y, x + 7, y + high, w[5], w[2])
            t.rect(x + 5, y + 1, x + 5, y + 3, h[4])
            t[x + 5, y + 1] = h[5]
            t[x + 6, y + 3] = w[1]
            t[x + 2, y + 2] = rgb('e9dfc4')
            t[x + 3, y + 2] = rgb('e9dfc4')
    t.rect(0, 5, 15, 5, w[1])
    return t


# ---- Signs -------------------------------------------------------------------------------------------------------------------------
def onsen_mark():
    """The mark at one block, by hand: the middle line of steam stands tallest, and the bowl is an open oval."""
    return ('................', '................', '........#.......', '.....#.#...#....', '....#..#..#.....', '.....#..#..#....',
            '.....#..#..#....', '..#.#..#..#..#..', '..#..........#..', '..##........##..', '...###....###...', '....########....',
            '................', '................', '................', '................')


def big_onsen_mark():
    """The mark at two blocks: three tapering lines of steam, the middle one tallest, over an open bowl thick at the bottom."""
    cells = set()
    tall = ((3, 3), (2, 3), (1, 2), (1, 2), (1, 2), (1, 2), (2, 3), (2, 3), (3, 4), (3, 4), (3, 4), (3, 4), (2, 3), (2, 2))
    short = tall[:5] + tall[6:10] + tall[11:]
    for left, top, line in ((7, 7, short), (13, 5, tall), (19, 7, short)):
        for y, (x1, x2) in enumerate(line, top):
            cells |= {(left + x, y) for x in range(x1, x2 + 1)}
    for y in range(16, 28):
        for x in range(4, 28):
            outer = (abs(x - 15.5) / 12.1) ** 2.2 + (abs(y - 18.5) / 8.3) ** 2.2
            inner = (abs(x - 15.5) / 10.1) ** 2.2 + (abs(y - 17.8) / 6) ** 2.2
            if outer <= 1 <= inner:
                cells.add((x, y))
    return [''.join('#' if (x, y) in cells else '.' for x in range(32)) for y in range(32)]


def onsen_sign(rows, size, on):
    """A lantern sign: a cream paper panel in a wooden frame, and the mark cut from board and painted a faded vermilion."""
    paper, wood, red = pal('washi'), pal('aged'), pal('vermilion')
    panel, mark = Tile(w=size, h=size), Tile(w=size, h=size)
    rim = 2 if size == 32 else 1
    rng = random.Random(size)
    for y in range(size):
        for x in range(size):
            near = min(x, y, size - 1 - x, size - 1 - y)
            if near < rim:
                panel[x, y] = wood[4 if min(x, y) == 0 else 1 if max(x, y) == size - 1 else 3]
            else:
                tone = 2 if near == rim else 3
                tone -= rng.random() < .07
                panel[x, y] = paper[tone if on else tone - 1]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == '#':
                above = y and rows[y - 1][x] == '#'
                mark[x, y] = red[(3 if above or size == 16 else 4) - (not on)]
    return panel, mark


def water_stream():
    t = Tile()
    c = [rgb(v) for v in ('9fd0e0b4', 'c4e6eec8', 'e8f7f8dc', '7fb9d0b4')]
    for y in range(16):
        for x in range(16):
            t[x, y] = c[(0, 1, 2, 1, 3, 0, 1, 2)[(x * 3 + (y + x * 5) // 6) % 8]]
    return t
