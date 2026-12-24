"""The banners of the creative tab's sections: a short noren on a wooden pole for each, with the group's mark at both ends.

Run from the repository root (needs Pillow). Writes each banner into this folder and into
``assets/japanese_hot_springs/textures/gui/sprites/creative_section``. The pattern of the cloth is regular on purpose: it is a woven crest
pattern, not a surface. The names over them are drawn by the game (lang files).
"""
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
SPRITES = HERE.parents[1] / 'src/main/resources/assets/japanese_hot_springs/textures/gui/sprites/creative_section'
WIDTH, HEIGHT = 162, 18
CREAM = (248, 239, 216, 255)
POLE = ((166, 124, 74, 255), (112, 78, 44, 255))
POLE_END = (70, 47, 26, 255)
# Where the cloth is slit into its hanging pieces.
SLITS = (22, WIDTH - 23)
# The part behind the name, where the pattern is left out.
NAME = range(44, WIDTH - 44)

# Each mark is 11 pixels square: '#' cream, 'o' cream over the cloth half and half.
MARKS = {
    # The hot spring mark.
    'springs': ('..#..#..#..', '.#..#..#...', '.#..#..#...', '..#..#..#..', '..#..#..#..', '.#..#..#...', '...........',
                '.o#######o.', '##.......##', '##.......##', '.o#######o.'),
    # The end of a trough, with water in it, on its two posts.
    'flumes': ('...........', '...........', '##.......##', '##.......##', '##.......##', '##ooooooo##', '##ooooooo##', '###########',
               '###########', '.##.....##.', '.##.....##.'),
    # A wooden tub with steam over it.
    'baths': ('..o..o..o..', '.o..o..o...', '..o..o..o..', '...........', '###########', '#o#o#o#o#o#', '###########', '#o#o#o#o#o#',
              '###########', '.#o#o#o#o#.', '..#######..'),
    # A flame over the stove's stones.
    'sauna': ('.....#.....', '....##.....', '....###....', '...####.#..', '..###.####.', '..##...###.', '.###.#..##.', '..##.##.#..',
              '...........', '.##.###.##.', '####.##.###'),
    # An egg in a basket.
    'treats': ('....###....', '...#####...', '..##ooo##..', '..#ooooo#..', '.##ooooo##.', '##.#####.##', '###########', '#.#.#.#.#.#',
               '.#.#.#.#.#.', '.#########.', '..#######..'),
    # A mountain with steam rising beside it.
    'landscape': ('........o..', '.......o...', '....#...o..', '...###.o...', '..#o##..o..', '..#ooo#....', '.###o###...', '.#######.#.',
                  '#########o#', '###########', '###########'),
    # A leaf.
    'timber': ('.......####', '.....##o###', '....#o#o###', '...##o#o##.', '..###o#o##.', '..#o#o#o#..', '.##o#o##...', '.#o#o##....',
               '.##o##.....', '..##.......', '##.........'),
    # A tiled roof.
    'materials': ('...........', '.....#.....', '...#####...', '..#o#o#o#..', '##o#o#o#o##', '###########', '.#ooooooo#.', '.#o##o##o#.',
                  '.#o##o##o#.', '.#o##o##o#.', '###########'),
    # A paper lantern.
    'furnishings': ('.....#.....', '...#####...', '..ooooooo..', '.#########.', '.ooooooooo.', '###########', '.ooooooooo.', '.#########.',
                    '..ooooooo..', '...#####...', '....o.o....'),
}
# The cloth of each section, and the pattern woven into it.
CLOTHS = {
    'springs': ((40, 68, 118), 'waves'),
    'flumes': ((110, 78, 46), 'stripes'),
    'baths': ((30, 108, 122), 'waves'),
    'sauna': ((142, 60, 38), 'hemp'),
    'treats': ((140, 100, 24), 'checks'),
    'landscape': ((74, 98, 46), 'scales'),
    'timber': ((38, 102, 74), 'stripes'),
    'materials': ((66, 74, 88), 'checks'),
    'furnishings': ((140, 40, 52), 'hemp'),
}


def pattern(kind, x, y):
    """Whether the pixel of the cloth belongs to the lighter thread."""
    if kind == 'waves':
        # Seigaiha: rows of half circles, every other row half a circle aside.
        for row in range(y // 5, y // 5 + 3):
            cx = (x - (6 if row % 2 else 0) + 6) % 12 - 6
            cy = y - row * 5
            distance = (cx * cx + cy * cy) ** .5
            if cy <= 0 and distance <= 6.5:
                return 5.5 < distance or 2.5 < distance <= 3.5
        return False
    if kind == 'hemp':
        # Asanoha, reduced to its star: lines through the middle of every cell and along its diagonals.
        cx, cy = x % 12, y % 8
        return cx == 6 or cy == 0 or cx * 2 == cy * 3 or (12 - cx) * 2 == cy * 3
    if kind == 'checks':
        return (x // 4 + y // 4) % 2 == 0
    if kind == 'scales':
        return (x + y) % 8 == 0 or (x - y) % 8 == 0
    return x % 6 == 0


def shade(colour, factor):
    return tuple(max(0, min(255, round(c * factor))) for c in colour) + (255,)


def banner(name):
    colour, kind = CLOTHS[name]
    image = Image.new('RGBA', (WIDTH, HEIGHT), (0, 0, 0, 0))
    for x in range(WIDTH):
        end = x < 2 or x >= WIDTH - 2
        image.putpixel((x, 0), POLE_END if end else POLE[0])
        image.putpixel((x, 1), POLE_END if end else POLE[1])
    for x in range(1, WIDTH - 1):
        for y in range(2, HEIGHT):
            factor = 1.0
            if y == 2:
                factor = .68  # the pole's shadow
            elif y == HEIGHT - 1:
                factor = .6
            elif y == HEIGHT - 2:
                factor = 1.2  # the hem
            elif pattern(kind, x, y) and x not in NAME:
                factor = 1.22
            if x in (1, WIDTH - 2):
                factor *= .72
            image.putpixel((x, y), shade(colour, factor))
    for slit in SLITS:
        for y in range(6, HEIGHT):
            image.putpixel((slit, y), (0, 0, 0, 0))
            image.putpixel((slit - 1, y), shade(colour, .7))
    for left in (6, WIDTH - 17):
        for dy, row in enumerate(MARKS[name]):
            assert len(row) == 11, (name, row)
            for dx, mark in enumerate(row):
                if mark == '.':
                    continue
                under = image.getpixel((left + dx, 4 + dy))
                image.putpixel((left + dx, 4 + dy), CREAM if mark == '#' else
                               tuple((a + b) // 2 for a, b in zip(CREAM, under)))
    return image


def main():
    SPRITES.mkdir(parents=True, exist_ok=True)
    for name in CLOTHS:
        image = banner(name)
        image.save(HERE / f'{name}.png')
        image.save(SPRITES / f'{name}.png')


if __name__ == '__main__':
    main()
