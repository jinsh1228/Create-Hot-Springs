"""Textures, models and block states of the wall shower, and the mud splash icon.

The shower: a mixing tap on the wall with a red and a blue knob and a brass lever, a pipe up from it, an arm reaching out over the bather and a
round head with a drilled face. The lever lies level when the water is off and stands upright while it runs.

Run from the repository root: python3 art/shower/generate.py (needs Pillow).
"""
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parents[1] / 'tools')]
from PIL import Image, ImageDraw  # noqa: E402
from block_art import ASSETS, NS, TURN, Art, Tile, box, disc, write  # noqa: E402

art = Art(HERE)

# Chrome, dark to light.
CHROME = ('56646a', '7d8b91', '9eabb0', 'c2ccce', 'e3e9e8', 'f7faf8')


def bands(rows, along_x=False):
    """Stripes of light and shade, one pixel each, that make a thin bar of one or two pixels look round. along_x: the stripes are columns."""
    t = Tile()
    for i in range(16):
        for j in range(16):
            x, y = (i, j) if along_x else (j, i)
            t[x, y] = CHROME[rows[i % len(rows)]]
    return t


# Fittings seen from the side: lit from above.
art.texture('shower', bands((4, 2)))
# Pipes: the grain runs along them (box along= turns it).
art.texture('shower_pipe', bands((5, 2), along_x=True))
# Seen from above: flat chrome with a sheen across it.
top = Tile(CHROME[3])
for x in range(16):
    for y in range(16):
        if (x + y) % 7 in (0, 1):
            top[x, y] = CHROME[4 + ((x + y) % 7 == 0)]
art.texture('shower_top', top)
# The drilled face of the head, on the pixels 4 to 12 that its down face takes.
face = Tile(CHROME[2])
for x in range(4, 12):
    for y in range(4, 12):
        # A ring of holes round the edge and four round the middle, each with a lit lip below it.
        if x in (4, 11) and y in (6, 9) or y in (4, 11) and x in (6, 9) or x in (6, 9) and y in (6, 9):
            face[x, y] = '2c363d'
            face[x, y + 1] = CHROME[4]
art.texture('shower_face', face)


def knob(name, light, mid, dark):
    t = Tile(mid)
    for x in range(16):
        for y in range(16):
            # One lit row on top of the knob's three, one shaded row below.
            t[x, y] = light if y % 3 == 0 else dark if y % 3 == 2 else mid
    art.texture(name, t)


knob('shower_hot', 'e8705c', 'c04436', '8a2b26')
knob('shower_cold', '6fa8e0', '3a73b8', '274f86')
knob('shower_brass', 'efd88c', 'd3b059', '86632c')

FACES = {'up': 'shower_top', 'down': 'shower_top'}


def chrome(x1, y1, z1, x2, y2, z2, **more):
    return box('shower', x1, y1, z1, x2, y2, z2, faces=FACES, **more)


def pipe(x1, y1, z1, x2, y2, z2, along=None):
    return box('shower_pipe', x1, y1, z1, x2, y2, z2, along=along)


# Facing north: the wall is to the south, at z = 16.
BODY = [
    # The mixing tap: a bar on two stubs from round plates on the wall, a knob at each end. Hot is on the left of whoever faces it.
    chrome(4, 4, 12.5, 12, 6, 14.5),
    pipe(5, 4.5, 14.5, 6, 5.5, 15.5, along='z'),
    pipe(10, 4.5, 14.5, 11, 5.5, 15.5, along='z'),
    chrome(4.5, 4, 15.5, 6.5, 6, 16),
    chrome(9.5, 4, 15.5, 11.5, 6, 16),
    box('shower_hot', 12, 3.5, 12, 14, 6.5, 15),
    box('shower_cold', 2, 3.5, 12, 4, 6.5, 15),
    # The riser up the wall, held near the top.
    pipe(7, 6, 13, 9, 13, 15),
    chrome(6, 10.5, 15, 10, 12.5, 16),
    # The arm out over the bather, the neck down and the round head.
    pipe(7, 13, 8, 9, 14.5, 15, along='z'),
    pipe(7, 12, 7, 9, 13, 9),
    chrome(7, 13, 7, 9, 14.5, 8),
    chrome(6, 11, 6, 10, 12, 10),
    *disc('shower', 4, 9.5, 11, faces={'up': 'shower_top', 'down': 'shower_face'}),
]
# The brass lever on the front of the tap.
LEVER = {
    False: [box('shower_brass', 7.25, 4.25, 12, 8.75, 5.75, 12.5), box('shower_brass', 6, 4.5, 11, 11, 5.5, 12)],
    True: [box('shower_brass', 7.25, 4.25, 12, 8.75, 5.75, 12.5), box('shower_brass', 7.5, 2, 11, 8.5, 6, 12)],
}

variants = {}
for opened in (False, True):
    name = 'shower_on' if opened else 'shower'
    art.model(name, BODY + LEVER[opened])
    for facing, y in TURN.items():
        variants[f'facing={facing},open={str(opened).lower()}'] = {'model': f'{NS}:block/{name}', 'y': y}
write(ASSETS / 'blockstates/shower.json', {'variants': variants})
# Seen nearly from the front, so that both knobs and the head show in the inventory.
write(ASSETS / 'models/item/shower.json', {'parent': f'{NS}:block/shower',
                                           'display': {'gui': {'rotation': [30, 200, 0], 'translation': [0, -1, 0], 'scale': [.85, .85, .85]}}})

mud = Image.new('RGBA', (16, 16))
d = ImageDraw.Draw(mud)
d.polygon([(2, 12), (1, 9), (4, 10), (5, 6), (7, 9), (11, 5), (11, 10), (14, 9), (12, 13), (8, 14), (4, 14)], '#563931')
d.polygon([(3, 12), (6, 9), (8, 10), (10, 8), (10, 11), (12, 11), (7, 13)], '#ad7950')
for x, y in [(3, 4), (7, 2), (13, 6), (6, 11)]:
    d.rectangle((x, y, x + 1, y + 1), '#d4a774')
    d.point((x, y + 1), '#966443')
mud.save(HERE / 'muddy.png')
mud.save(ASSETS / 'textures/mob_effect/muddy.png')
