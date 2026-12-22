"""Shared pixel and model helpers of the Japanese materials and the bath furnishings.

Textures are drawn pixel by pixel at 16 pixels to the block. A model is a list of boxes; every face takes its pixels from the place of
the box in the block, so two boxes side by side continue the same grain.
"""
import json
import random
from pathlib import Path

from PIL import Image

from roughness import roughen

NS = 'japanese_hot_springs'
REPO = Path(__file__).resolve().parents[1]
ROOT = REPO / 'src/main/resources'
ASSETS = ROOT / 'assets' / NS
DATA = ROOT / 'data' / NS
FACES = ('down', 'up', 'north', 'south', 'west', 'east')
TURN = {'north': 0, 'east': 90, 'south': 180, 'west': 270}

# Faded, warm colours of an old bathhouse, dark to light.
PALETTE = {
    'aged': ('2f1d15', '41291c', '553625', '6b462f', '80573b', '97694a'),
    'hinoki': ('9c7a4b', 'b59361', 'c9a978', 'd9bc8d', 'e6cda1', 'f0dcb6'),
    'lacquer': ('151114', '20191c', '2c2326', '3b3033', '514446'),
    'vermilion': ('5c1a1d', '7a2524', '98332c', 'b34538', 'c95f4a', 'dd8265'),
    'washi': ('c9b990', 'dccfac', 'e9dfc4', 'f3ecd8', 'fbf7ea'),
    'indigo': ('131e36', '1b2b4b', '253c63', '33507c', '4b6b97', '7391b3'),
    'kawara': ('23272e', '323840', '444b54', '59616b', '727b85', '919aa2'),
    'red_kawara': ('3f1b18', '5a2720', '78372b', '954a37', 'b06146', 'c98260'),
    'green_kawara': ('142c2b', '1e403c', '2b574f', '3d7065', '578b7c', '7ca997'),
    'igusa': ('75793f', '8b8e4c', '9da05a', 'aeaf69', 'bebc7b', 'cfcb92'),
    'bamboo': ('6d5a2c', '8a7439', 'a58c48', 'bca45c', 'd0bb77', 'e2d196'),
    'brass': ('5d4220', '86632c', 'b08a3d', 'd3b059', 'efd88c'),
    'iron': ('17191d', '24272c', '34383e', '4a4f56', '686e75'),
    'steel': ('4d565b', '6b767b', '8b979a', 'aab5b5', 'c8d1cf', 'e6ebe7'),
    'stone': ('4b4d4b', '5f625e', '747770', '898c83', '9ea097', 'b4b5aa'),
    'plaster': ('d3cab6', 'dfd7c5', 'e8e1d1', 'efe9db', 'f5f0e5'),
}


def rgb(color):
    if not isinstance(color, str):
        return tuple(color)
    color = color.lstrip('#')
    return tuple(int(color[i:i + 2], 16) for i in range(0, len(color), 2)) + ((255,) if len(color) == 6 else ())


def pal(name):
    return [rgb(c) for c in (PALETTE[name] if isinstance(name, str) else name)]


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + '\n')


class Tile:
    """A small canvas addressed by pixel, wrapping at its edges so that patterns stay seamless."""

    def __init__(self, fill=None, w=16, h=16):
        self.w, self.h = w, h
        self.im = Image.new('RGBA', (w, h), rgb(fill) if fill else (0, 0, 0, 0))
        self.px = self.im.load()

    def __setitem__(self, at, color):
        self.px[at[0] % self.w, at[1] % self.h] = rgb(color)

    def __getitem__(self, at):
        return self.px[at[0] % self.w, at[1] % self.h]

    def rect(self, x1, y1, x2, y2, color):
        for y in range(y1, y2 + 1):
            for x in range(x1, x2 + 1):
                self[x, y] = color
        return self

    def frame(self, x1, y1, x2, y2, light, dark=None):
        dark = dark or light
        self.rect(x1, y2, x2, y2, dark).rect(x2, y1, x2, y2, dark)
        return self.rect(x1, y1, x2, y1, light).rect(x1, y1, x1, y2, light)

    def draw(self, x, y, rows, colors):
        """Stamps rows of characters; every character is looked up in colors, and unknown ones leave the pixel alone."""
        for dy, row in enumerate(rows):
            for dx, char in enumerate(row):
                if char in colors:
                    self[x + dx, y + dy] = colors[char]
        return self

    def tint(self, x, y, by):
        r, g, b, a = self[x, y]
        self[x, y] = tuple(max(0, min(255, round(c * by))) for c in (r, g, b)) + (a,)

    def paste(self, other, x=0, y=0):
        self.im.alpha_composite(other.im, (x, y))
        self.px = self.im.load()
        return self

    def crop(self, x, y, w=16, h=16):
        part = Tile(w=w, h=h)
        part.im = self.im.crop((x, y, x + w, y + h))
        part.px = part.im.load()
        return part

    def copy(self):
        return self.crop(0, 0, self.w, self.h)


def grain(palette, seed, h=16, spread=1):
    """Wood grain running up the texture: long broken streaks with an even middle tone and few knots, as in the game's own planks."""
    rng = random.Random(seed)
    colors = pal(palette)
    mid = len(colors) // 2
    t = Tile(w=16, h=h)
    for x in range(16):
        base = mid + rng.choice((-1, 0, 0, 0, 1)) * spread
        y = 0
        while y < h:
            run = rng.randint(3, 7)
            shade = max(0, min(len(colors) - 1, base + rng.choice((-1, 0, 0, 0, 1))))
            for i in range(run):
                if y + i < h:
                    t[x, y + i] = colors[shade]
            y += run
    return t


def mottled(palette, seed, levels, blobs=26, h=16):
    """A calm surface with soft patches of the neighbouring tones."""
    rng = random.Random(seed)
    colors = pal(palette)
    t = Tile(colors[levels[0]], h=h)
    for _ in range(blobs):
        x, y, shade = rng.randrange(16), rng.randrange(h), rng.choice(levels[1:])
        for i in range(rng.randint(1, 4)):
            t[x + i, y] = colors[shade]
            if rng.random() < .35:
                t[x + i, y + 1] = colors[shade]
    return t


class Art:
    """Writes textures and models both into the game and into the art folder they are made in."""

    def __init__(self, here):
        self.here = Path(here)
        self.textures = {}

    def texture(self, name, tile, animation=None):
        image = roughen(tile.im if isinstance(tile, Tile) else tile, name)
        self.textures[name] = image
        for folder in (self.here, ASSETS / 'textures/block'):
            image.save(folder / (name + '.png'))
            if animation:
                write(folder / (name + '.png.mcmeta'), {'animation': animation})

    def model(self, name, boxes, render=None, display=None, ao=True, item=False, keep=True):
        obj = build(boxes, render, display, ao)
        if keep and not item:
            write(self.here / 'models' / (name + '.json'), obj)
        write(ASSETS / 'models' / ('item' if item else 'block') / (name + '.json'), obj)
        return obj


def box(tex, x1, y1, z1, x2, y2, z2, *, along=None, skip=(), uv=None, faces=None, light=0, turn=None):
    """A box of one texture. along: the axis its grain follows (textures run up); faces: other textures by face; uv: own pixels by face;
    light: how brightly it shines by itself; turn: (axis, angle, origin)."""
    return dict(tex=tex, a=(x1, y1, z1), b=(x2, y2, z2), along=along, skip=tuple(skip), uv=uv or {}, faces=faces or {}, light=light, turn=turn)


def moved(boxes, dx=0, dy=0, dz=0):
    out = []
    for b in boxes:
        n = dict(b, a=tuple(v + d for v, d in zip(b['a'], (dx, dy, dz))), b=tuple(v + d for v, d in zip(b['b'], (dx, dy, dz))))
        # A moved box keeps the pixels it had before.
        n['uv'] = {f: region(b, f) for f in FACES if f not in b['skip']}
        if b['turn']:
            axis, angle, origin = b['turn']
            n['turn'] = (axis, angle, tuple(v + d for v, d in zip(origin, (dx, dy, dz))))
        out.append(n)
    return out


def mirrored(boxes):
    """The same boxes seen in a mirror (x to 16 - x). Pictures are not reversed."""
    out = []
    for b in boxes:
        (x1, y1, z1), (x2, y2, z2) = b['a'], b['b']
        swap = {'east': 'west', 'west': 'east'}
        out.append(dict(b, a=(16 - x2, y1, z1), b=(16 - x1, y2, z2), faces={swap.get(f, f): t for f, t in b['faces'].items()},
                        uv={swap.get(f, f): u for f, u in b['uv'].items()}, skip=tuple(swap.get(f, f) for f in b['skip'])))
    return out


def region(b, face):
    """The pixels of a face as (u1, v1, u2, v2, rotation), taken from where the box stands."""
    if face in b['uv']:
        own = tuple(b['uv'][face])
        return own if len(own) == 5 else own + (0,)
    (x1, y1, z1), (x2, y2, z2) = b['a'], b['b']
    u1, v1, u2, v2 = {
        'down': (x1, 16 - z2, x2, 16 - z1), 'up': (x1, z1, x2, z2),
        'north': (16 - x2, 16 - y2, 16 - x1, 16 - y1), 'south': (x1, 16 - y2, x2, 16 - y1),
        'west': (z1, 16 - y2, z2, 16 - y1), 'east': (16 - z2, 16 - y2, 16 - z1, 16 - y1)}[face]
    across = {'down': 'x', 'up': 'x', 'north': 'x', 'south': 'x', 'west': 'z', 'east': 'z'}[face]
    rotation = 0
    if b['along'] == across:
        u1, v1, u2, v2, rotation = v1, u1, v2, u2, 90
    du, dv = -16 * int(u1 // 16), -16 * int(v1 // 16)
    u1, u2, v1, v2 = u1 + du, u2 + du, v1 + dv, v2 + dv
    # A face across the edge of the texture starts at the edge instead.
    if u2 > 16:
        u1, u2 = max(0, 16 - (u2 - u1)), 16
    if v2 > 16:
        v1, v2 = max(0, 16 - (v2 - v1)), 16
    return u1, v1, u2, v2, rotation


def clean(values):
    return [int(v) if float(v).is_integer() else round(v, 3) for v in values]


def build(boxes, render=None, display=None, ao=True):
    names = []
    for b in boxes:
        for t in [b['tex'], *b['faces'].values()]:
            if t not in names:
                names.append(t)
    ref = {t: t.replace(':', '_').replace('/', '_') for t in names}
    textures = {'particle': '#' + ref[boxes[0]['tex']]}
    for t in names:
        textures[ref[t]] = t if ':' in t else f'{NS}:block/{t}'
    elements = []
    for b in boxes:
        faces = {}
        for f in FACES:
            if f in b['skip']:
                continue
            u1, v1, u2, v2, rotation = region(b, f)
            face = {'texture': '#' + ref[b['faces'].get(f, b['tex'])], 'uv': clean((u1, v1, u2, v2))}
            if rotation:
                face['rotation'] = rotation
            axis, side = {'down': (1, 0), 'up': (1, 1), 'north': (2, 0), 'south': (2, 1), 'west': (0, 0), 'east': (0, 1)}[f]
            if not b['turn'] and (b['b'][axis] == 16 if side else b['a'][axis] == 0) and all(
                    0 <= b['a'][i] and b['b'][i] <= 16 for i in range(3)):
                face['cullface'] = f
            faces[f] = face
        element = {'from': clean(b['a']), 'to': clean(b['b']), 'faces': faces}
        if b['light']:
            element['neoforge_data'] = {'block_light': b['light'], 'sky_light': b['light'], 'ambient_occlusion': False}
            if b['light'] == 15:
                element['shade'] = False
        if b['turn']:
            axis, angle, origin = b['turn']
            element['rotation'] = {'origin': clean(origin), 'axis': axis, 'angle': angle}
        elements.append(element)
    obj = {'parent': 'minecraft:block/block'}
    if render:
        obj['render_type'] = 'minecraft:' + render
    if not ao:
        obj['ambientocclusion'] = False
    obj['textures'] = textures
    if display:
        obj['display'] = display
    obj['elements'] = elements
    return obj


def disc(tex, radius, y1, y2, middle=8, span=None, **options):
    """A round slab made of a few boxes. With span, its top and bottom show a texture that covers that many pixels around the middle."""
    rows = []
    for z in range(-radius, radius):
        half = round((radius ** 2 - (z + .5) ** 2) ** .5)
        if rows and rows[-1][2] == half:
            rows[-1][1] = z + 1
        else:
            rows.append([z, z + 1, half])
    out = []
    for z1, z2, half in rows:
        uv = {}
        if span:
            scale = 16 / span
            u1, u2, v1, v2 = (span / 2 - half) * scale, (span / 2 + half) * scale, (span / 2 + z1) * scale, (span / 2 + z2) * scale
            uv = {'up': (u1, v1, u2, v2), 'down': (u1, 16 - v2, u2, 16 - v1)}
            for face in ('north', 'south'):
                uv[face] = (u1, scale * 2, u2, scale * (2 + y2 - y1))
            for face in ('west', 'east'):
                uv[face] = (v1, scale * 2, v2, scale * (2 + y2 - y1))
        out.append(box(tex, middle - half, y1, middle + z1, middle + half, y2, middle + z2, uv=uv, **options))
    return out


# ---- Data files ------------------------------------------------------------------------------------------------------------------------
def ingredient(name):
    if name.startswith('#'):
        return {'tag': name[1:]}
    return {'item': name if ':' in name else 'minecraft:' + name}


def shaped(name, count, pattern, **key):
    write(DATA / 'recipe' / (name + '.json'), {
        'type': 'minecraft:crafting_shaped', 'category': 'building', 'pattern': pattern,
        'key': {k: ingredient(v) for k, v in key.items()}, 'result': {'id': f'{NS}:{name}', 'count': count}})


def shapeless(name, count, *items, category='building'):
    write(DATA / 'recipe' / (name + '.json'), {
        'type': 'minecraft:crafting_shapeless', 'category': category, 'ingredients': [ingredient(i) for i in items],
        'result': {'id': f'{NS}:{name}', 'count': count}})


def stonecut(name, source, count):
    write(DATA / 'recipe' / f'{name}_from_{source}_stonecutting.json', {
        'type': 'minecraft:stonecutting', 'ingredient': {'item': f'{NS}:{source}'}, 'result': {'id': f'{NS}:{name}', 'count': count}})


def drops(name, **states):
    """Drops itself; a block of two parts drops from the part in the given state, and a slab drops two when doubled."""
    entry = {'type': 'minecraft:item', 'name': f'{NS}:{name}'}
    pool = {'rolls': 1, 'entries': [entry]}
    if states.get('type') == 'double':
        entry['functions'] = [
            {'function': 'minecraft:set_count', 'count': 2, 'add': False, 'conditions': [
                {'condition': 'minecraft:block_state_property', 'block': f'{NS}:{name}', 'properties': states}]},
            {'function': 'minecraft:explosion_decay'}]
    else:
        pool['conditions'] = [{'condition': 'minecraft:survives_explosion'}]
        if states:
            entry['conditions'] = [{'condition': 'minecraft:block_state_property', 'block': f'{NS}:{name}', 'properties': states}]
    write(DATA / 'loot_table/blocks' / (name + '.json'), {'type': 'minecraft:block', 'pools': [pool]})


def tag(path, names, space='minecraft'):
    """Adds blocks or items to a tag without touching what is already there."""
    file = ROOT / 'data' / space / 'tags' / (path + '.json')
    obj = json.loads(file.read_text()) if file.exists() else {'values': []}
    for name in names:
        full = name if ':' in name else f'{NS}:{name}'
        if full not in obj['values']:
            obj['values'].append(full)
    write(file, obj)


def translate(names, kind='block'):
    """names: block or item id -> (Japanese, English)."""
    for index, language in enumerate(('ja_jp', 'en_us')):
        file = ASSETS / 'lang' / (language + '.json')
        obj = json.loads(file.read_text())
        for name, pair in names.items():
            obj[f'{kind}.{NS}.{name}'] = pair[index]
        write(file, obj)
