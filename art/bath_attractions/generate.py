"""Textures, models, block states, recipes, drops, tags, names and advancements of the bath attractions: the yumomi board and its stand, the
seats of a sitting bath, the electrode plate of an electric bath, the nozzles of a jet bath and the slab of a stone bath.

Run from the repository root after art/japanese_materials/generate.py: python3 art/bath_attractions/generate.py (needs Pillow).
"""
import json
import random
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parents[1] / 'tools')]
from PIL import Image  # noqa: E402
from block_art import ASSETS, DATA, NS, TURN, Art, Tile, box, drops, rgb, shaped, tag, translate, write  # noqa: E402

art = Art(HERE)


def existing(name):
    """A surface of the Japanese materials, to draw on."""
    t = Tile()
    t.im = Image.open(ASSETS / 'textures/block' / (name + '.png')).convert('RGBA').crop((0, 0, 16, 16))
    t.px = t.im.load()
    return t


def state(name, variants):
    write(ASSETS / 'blockstates' / (name + '.json'), {'variants': variants})


def turned(model, facing):
    out = {'model': f'{NS}:block/{model}'}
    if TURN[facing]:
        out['y'] = TURN[facing]
    return out


# ---- The electrode plate: a white perforated guard in a steel frame, with four lamps under it --------------------------------------------
STONE = 'polished_mikage_stone'
STEEL = ('6f787c', '8d989b', 'a9b3b4', 'c6cfcd', 'e2e8e5')
LAMPS = ('7fd08a', '7fd08a', 'e6c35a', 'dd6a55')


def electrode(strength):
    t = existing(STONE)
    t.rect(1, 2, 14, 11, STEEL[1])
    t.rect(1, 2, 14, 2, STEEL[3]).rect(1, 2, 1, 11, STEEL[3])
    t.rect(2, 3, 13, 10, 'eceee7')
    for y in range(4, 10):
        for x in range(3, 13):
            if (x + 2 * (y % 2)) % 3 == 0 and y % 2 == 0 or (x + 1) % 3 == 0 and y % 2 == 1:
                t[x, y] = 'a4adac'
    t.rect(2, 10, 13, 10, 'd3d7cf')
    for x, y in ((1, 2), (14, 2), (1, 11), (14, 11)):
        t[x, y] = STEEL[4]
    # The lamps of the control below the plate.
    t.rect(4, 13, 11, 14, STEEL[0])
    for i in range(4):
        t[4 + 2 * i, 13] = LAMPS[i] if i < strength else '565e61'
        t[5 + 2 * i, 13] = LAMPS[i] if i < strength else STEEL[1]
    return t


for strength in range(5):
    art.texture(f'bath_electrode_{strength}', electrode(strength))
    face = f'bath_electrode_{strength}'
    art.model(face, [box(STONE, 0, 0, 0, 16, 16, 16, faces={'north': face}),
                     box(face, 1, 4, -.5, 15, 14, 0, skip=('south',), faces={f: 'bath_electrode_rim' for f in ('up', 'down', 'east', 'west')})])
rim = Tile(STEEL[2])
for x in range(16):
    for y in range(16):
        rim[x, y] = STEEL[2 + (y % 3 == 0) - (x % 5 == 0)]
art.texture('bath_electrode_rim', rim)
state('bath_electrode', {f'facing={f},powered={p},strength={s}': turned(f'bath_electrode_{s}', f)
                         for f in TURN for p in ('false', 'true') for s in range(5)})
write(ASSETS / 'models/item/bath_electrode.json', {'parent': f'{NS}:block/bath_electrode_2'})

# ---- The jet nozzles: two flanged steel nozzles at the height of the hips ----------------------------------------------------------------
RING = ('.lhhl.', 'lmkkmh', 'hkddkm', 'hkddkm', 'lmkkmd', '.dmmd.')


def nozzles(on):
    t = existing(STONE)
    colors = {'l': STEEL[3], 'h': STEEL[4], 'm': STEEL[2], 'd': '4d575b', 'k': '707b7f'}
    for x in (1, 9):
        t.draw(x, 8, RING, colors)
    t.rect(6, 3, 9, 4, STEEL[0])
    t[7, 3] = '7fd0c8' if on else '565e61'
    t[8, 3] = 'a6e6de' if on else STEEL[1]
    return t


for on in (True, False):
    name = 'jet_nozzle' + ('' if on else '_off')
    art.texture(name, nozzles(on))
    rings = []
    for x in (1, 9):
        # The flange stands out of the wall round the mouth.
        for a in ((1, 0, 5, 1), (0, 1, 1, 5), (5, 1, 6, 5), (1, 5, 5, 6), (1, 1, 2, 2), (4, 1, 5, 2), (1, 4, 2, 5), (4, 4, 5, 5)):
            rings.append(box(name, 16 - x - a[2], 8 - a[3], -1, 16 - x - a[0], 8 - a[1], 0, skip=('south',),
                             faces={f: 'bath_electrode_rim' for f in ('up', 'down', 'east', 'west')}))
    art.model(name, [box(STONE, 0, 0, 0, 16, 16, 16, faces={'north': name})] + rings)
state('jet_nozzle', {f'enabled={str(on).lower()},facing={f}': turned('jet_nozzle' + ('' if on else '_off'), f) for on in (True, False) for f in TURN})
write(ASSETS / 'models/item/jet_nozzle.json', {'parent': f'{NS}:block/jet_nozzle'})
write(ASSETS / 'particles/jet_bubble.json', {'textures': ['minecraft:bubble']})

# ---- The seats of a sitting bath: water out of a slot along the top of the back. Keep in step with NozzleBlock.Kind.SEAT ------------------
for name, body, trim in (('sitting_bath', STONE, 'mikage_rim_top'), ('hinoki_sitting_bath', 'hinoki_planks', 'pale_wood')):
    along = 'x' if name.startswith('hinoki') else None
    art.model(name, [
        box(body, 0, 0, 11, 16, 14, 16, along=along),
        box(trim, 0, 15, 11, 16, 16, 16, along=along),
        box(trim, 0, 14, 12, 16, 15, 16, along=along, faces={'north': 'aged_wood' if along else 'mikage_rim_side'}),
        box(body, 0, 0, 1, 16, 7, 11, along=along, skip=('south',)),
        box(trim, 0, 0, 0, 16, 6, 1, along=along, skip=('south',))])
    state(name, {'facing=' + f: turned(name, f) for f in TURN})
    write(ASSETS / f'models/item/{name}.json', {'parent': f'{NS}:block/{name}', 'display': {
        'gui': {'rotation': [30, 45, 0], 'scale': [.625, .625, .625]}}})

# ---- The stone bath: dark slabs of about thirty centimetres in a frame of hinoki, with a wooden headrest ------------------------------------
SILICA = ('4a4c4e', '55585a', '606466', '6c7072', '787c7d', '868a8a')


def slabs(part):
    rng = random.Random(4711 + len(part))
    t = Tile(SILICA[2])
    for ty in range(4):
        for tx in range(3):
            base = rng.choice((1, 2, 2, 3))
            x0, y0 = tx * 5 + 1, ty * 4
            for y in range(y0, y0 + 4):
                for x in range(x0, min(16, x0 + 5)):
                    t[x, y] = SILICA[max(0, min(5, base + rng.choice((-1, 0, 0, 0, 0, 1))))]
            for _ in range(2):
                # A glint of the mineral.
                t[x0 + rng.randrange(4), y0 + rng.randrange(3)] = SILICA[5]
    for ty in range(4):
        for x in range(16):
            t[x, ty * 4 + 3] = SILICA[1] if (x + ty) % 4 else SILICA[2]
    for x in (0, 5, 10, 15):
        for y in range(16):
            t[x, y] = SILICA[1] if (y + x) % 5 else SILICA[2]
    return t


for part in ('foot', 'head'):
    art.texture('stone_bath_' + part, slabs(part))
frame = 'pale_wood'
foot = [box('stone_bath_foot', 1, 0, 0, 15, 6.5, 15, faces={f: frame for f in ('down', 'west', 'east', 'south')}, skip=('north',)),
        box(frame, 0, 0, 0, 1, 7, 16, along='z'), box(frame, 15, 0, 0, 16, 7, 16, along='z'),
        box(frame, 1, 0, 15, 15, 7, 16, along='x', skip=('west', 'east'))]
head = [box('stone_bath_head', 1, 0, 1, 15, 6.5, 16, faces={f: frame for f in ('down', 'west', 'east', 'north')}, skip=('south',)),
        box(frame, 0, 0, 0, 1, 7, 16, along='z'), box(frame, 15, 0, 0, 16, 7, 16, along='z'),
        box(frame, 1, 0, 0, 15, 7, 1, along='x', skip=('west', 'east')),
        box('tub_staves', 4, 6.5, 3, 12, 8, 7, along='x'), box('tub_staves', 4, 8, 4, 12, 8.6, 6, along='x', skip=('down',))]
art.model('stone_bath_foot', foot)
art.model('stone_bath_head', head)
state('stone_bath', {f'facing={f},part={p},warm={w}': turned('stone_bath_' + p, f) for f in TURN for p in ('foot', 'head') for w in ('false', 'true')})


def shifted(boxes, dz):
    return [dict(b, a=(b['a'][0], b['a'][1], b['a'][2] + dz), b=(b['b'][0], b['b'][1], b['b'][2] + dz)) for b in boxes]


art.model('stone_bath', shifted(foot, 16) + head, item=True, display={
    'gui': {'rotation': [30, 160, 0], 'translation': [2, 2, 0], 'scale': [.45, .45, .45]},
    'ground': {'translation': [0, 3, 0], 'scale': [.25, .25, .25]},
    'fixed': {'rotation': [270, 0, 0], 'translation': [0, -4, -2], 'scale': [.4, .4, .4]},
    'thirdperson_righthand': {'rotation': [30, 160, 0], 'translation': [0, 3, -2], 'scale': [.25, .25, .25]},
    'firstperson_righthand': {'rotation': [30, 160, 0], 'translation': [0, 3, 0], 'scale': [.3, .3, .3]}})

# ---- The yumomi board, about 180 cm by 30 cm, and its stand -------------------------------------------------------------------------------
BOARD = ('b18c58', 'bf9c68', 'ccab79', 'd8ba8a', 'e3c99c', 'ecd7af')


def board_texture():
    """One long plank: the grain runs its whole length and the end that goes into the water is a little darker."""
    rng = random.Random(180)
    t = Tile(BOARD[3], w=16, h=32)
    for x in range(16):
        y, base = 0, rng.choice((2, 3, 3, 4))
        while y < 32:
            run = rng.randint(4, 9)
            shade = max(0, min(5, base + rng.choice((-1, 0, 0, 1))))
            for i in range(run):
                if y + i < 32:
                    t[x, y + i] = BOARD[max(0, shade - (1 if y + i > 22 else 0))]
            y += run
    return t


long = board_texture()
art.texture('yumomi_board_upper', long.crop(0, 0))
art.texture('yumomi_board_lower', long.crop(0, 16))


def plank(x, y, z, width=5, top=29, turn=None):
    """A plank standing on y. It is two boxes, since a texture is sixteen pixels tall."""
    uv = {'north': (3, 0, 3 + width, 13), 'south': (3, 0, 3 + width, 13), 'west': (3, 0, 4, 13), 'east': (7, 0, 8, 13)}
    low = {'north': (3, 0, 3 + width, 16), 'south': (3, 0, 3 + width, 16), 'west': (3, 0, 4, 16), 'east': (7, 0, 8, 16)}
    return [box('yumomi_board_lower', x, y, z, x + width, y + 16, z + .8, uv=low, skip=('up',), turn=turn),
            box('yumomi_board_upper', x, y + 16, z, x + width, y + top, z + .8, uv=uv, skip=('down',), turn=turn)]


art.model('yumomi_board', plank(5.5, -7, 7.6), item=True, display={
    'gui': {'rotation': [0, 0, -45], 'translation': [0, 0, 0], 'scale': [.62, .62, .62]},
    'ground': {'rotation': [90, 0, 0], 'translation': [0, 2, 0], 'scale': [.5, .5, .5]},
    'fixed': {'rotation': [0, 180, -45], 'scale': [.62, .62, .62]},
    'head': {'translation': [0, 14, 0]},
    # Held near its upper end, the wet end forward and down.
    'thirdperson_righthand': {'rotation': [-60, 0, 0], 'translation': [0, -4, -10], 'scale': [1, 1, 1]},
    'thirdperson_lefthand': {'rotation': [-60, 0, 0], 'translation': [0, -4, -10], 'scale': [1, 1, 1]},
    'firstperson_righthand': {'rotation': [-62, 14, 8], 'translation': [-2, -1, -9], 'scale': [.8, .8, .8]},
    'firstperson_lefthand': {'rotation': [-62, 14, 8], 'translation': [-2, -1, -9], 'scale': [.8, .8, .8]}})
LEAN = ('x', 0, (8, 1, 13))
rack = [box('aged_wood', 0, 0, 10.5, 16, 1.2, 16, along='x'),
        box('aged_wood', 0, 1.2, 10.5, 16, 2.2, 11.3, along='x'),
        box('aged_wood', 0, 1.2, 15, 1, 14, 16), box('aged_wood', 15, 1.2, 15, 16, 14, 16),
        box('aged_wood', 0, 12, 14.3, 16, 13.4, 15, along='x'),
        box('aged_wood', 0, 12, 11.4, .8, 13.4, 14.3, along='z'), box('aged_wood', 15.2, 12, 11.4, 16, 13.4, 14.3, along='z'),
        box('straw_rope', 0, 12.3, 11, 16, 13.1, 11.6, along='x')]
for count in range(4):
    boards = []
    for i in range(count):
        boards += plank(.3 + 5.2 * i, 1.2, 12 + (i % 2) * 1.1, top=(29, 28, 28.6)[i])
    # The boards stand out above the block, where the game's soft shadows would turn them black.
    art.model(f'yumomi_rack_{count}', rack + boards, ao=False)
state('yumomi_rack', {f'boards={n},facing={f}': turned(f'yumomi_rack_{n}', f) for n in range(4) for f in TURN})
write(ASSETS / 'models/item/yumomi_rack.json', {'parent': f'{NS}:block/yumomi_rack_3', 'display': {
    'gui': {'rotation': [20, 205, 0], 'translation': [0, -3, 0], 'scale': [.45, .45, .45]}}})

# ---- The icon of the effect ----------------------------------------------------------------------------------------------------------------
ICON = [
    '..................', '......kkkkk.......', '.....kSsssSk......', '.....ksssssk......', '.....kdsssdk......', '......kddsk.......',
    '.w..kkksssskkk..w.', 'w.wksssssssssskw.w', '.w.kSssssssssdk.w.', 'w.wkSssddddssdkw.w', '.w.kSsdssssdsdk.w.', 'w.wkSssssssssdkw.w',
    '.w.kksssssssdkk.w.', '....kSssssssdk....', '....kSssssssdk....', '....kddddddddk....', '.....kkkkkkkk.....', '..................']
icon = Image.new('RGBA', (18, 18), (0, 0, 0, 0))
for y, row in enumerate(ICON):
    for x, c in enumerate(row):
        if c != '.':
            icon.putpixel((x, y), rgb({'k': '4a342c', 's': 'e6b893', 'S': 'f3d2b2', 'd': 'c78f6c', 'w': '7fd0c8'}[c]))
icon.save(HERE / 'loosened.png')
icon.save(ASSETS / 'textures/mob_effect/loosened.png')

# ---- Recipes, drops, tags, names -----------------------------------------------------------------------------------------------------------
shaped('yumomi_board', 1, ['S', 'S', 'S'], S='#minecraft:wooden_slabs')
shaped('yumomi_rack', 1, ['T T', 'TRT', 'SSS'], T='stick', R='string', S='#minecraft:wooden_slabs')
shaped('jet_nozzle', 1, ['SCS', 'NPN', 'SRS'], S=f'{NS}:polished_mikage_stone', C='copper_ingot', N='iron_nugget', P='piston', R='redstone')
shaped('bath_electrode', 2, ['SQS', 'CRC', 'SQS'], S=f'{NS}:polished_mikage_stone', Q='quartz', C='copper_ingot', R='redstone')
shaped('sitting_bath', 1, ['S ', 'SC', 'SS'], S=f'{NS}:polished_mikage_stone', C='copper_ingot')
shaped('hinoki_sitting_bath', 1, ['S ', 'SC', 'SS'], S=f'{NS}:hinoki_planks', C='copper_ingot')
shaped('stone_bath', 1, ['DDD', 'PPP'], D='polished_deepslate', P='#minecraft:planks')
for name in ('jet_nozzle', 'bath_electrode', 'sitting_bath', 'hinoki_sitting_bath'):
    drops(name)
drops('stone_bath', part='head')
drops('yumomi_rack')
file = DATA / 'loot_table/blocks/yumomi_rack.json'
table = json.loads(file.read_text())
for count in (1, 2, 3):
    table['pools'].append({'rolls': count, 'entries': [{'type': 'minecraft:item', 'name': f'{NS}:yumomi_board'}], 'conditions': [
        {'condition': 'minecraft:block_state_property', 'block': f'{NS}:yumomi_rack', 'properties': {'boards': str(count)}}]})
write(file, table)
tag('block/mineable/pickaxe', ['jet_nozzle', 'bath_electrode', 'sitting_bath', 'stone_bath'])
tag('block/mineable/axe', ['hinoki_sitting_bath', 'yumomi_rack'])
tag('damage_type/bypasses_armor', ['electric_shock'])
write(DATA / 'damage_type/electric_shock.json', {'exhaustion': .1, 'message_id': f'{NS}.electric_shock', 'scaling': 'never'})
translate({'jet_nozzle': ('ジェットバスの噴射口', 'Jet Bath Nozzles'), 'bath_electrode': ('電気風呂の電極板', 'Electric Bath Plate'),
           'sitting_bath': ('座り湯', 'Sitting Bath'), 'hinoki_sitting_bath': ('檜の座り湯', 'Hinoki Sitting Bath'),
           'stone_bath': ('岩盤浴の寝台', 'Stone Bath Bed'), 'yumomi_rack': ('湯もみ板立て', 'Yumomi Board Stand')})
translate({'yumomi_board': ('湯もみ板', 'Yumomi Board')}, kind='item')

ADVANCEMENTS = {
    # id: (parent, icon, hidden, Japanese title and text, English title and text)
    'yumomi': ('bath', 'yumomi_board', False, '湯もみ', '湯もみ板で、熱い湯を薄めずにかき混ぜて冷ます', 'Yumomi', 'Stir hot water cooler with a yumomi board, without thinning it'),
    'sitting_bath': ('bath', 'sitting_bath', False, '座り湯', '背中を湯の流れる椅子に腰掛ける', 'Sitting Bath', 'Sit where warm water runs down your back'),
    'jet_bath': ('vibra', 'jet_nozzle', False, 'ジェットバス', '勢いのある泡の流れに腰を当てる', 'Jet Bath', 'Let a stream of bubbles hit your back'),
    'electric_bath': ('bath', 'bath_electrode', False, 'ピリピリの湯', '電気風呂の電極板の間に浸かる', 'A Tingling Bath', 'Soak between the plates of an electric bath'),
    'electric_shock': ('electric_bath', 'bath_electrode', True, '強すぎた', '電気風呂で感電する', 'Too Much', 'Get a shock in an electric bath'),
    'stone_bath': ('sauna', 'stone_bath', False, '岩盤浴', '温かい石に横になり、たっぷり汗をかく', 'Stone Bath', 'Lie on warm stone until you sweat')}
for index, language in enumerate(('ja_jp', 'en_us')):
    file = ASSETS / 'lang' / (language + '.json')
    lang = json.loads(file.read_text())
    for name, entry in ADVANCEMENTS.items():
        lang[f'advancements.{NS}.{name}.title'] = entry[3 + 2 * index]
        lang[f'advancements.{NS}.{name}.description'] = entry[4 + 2 * index]
    write(file, lang)
for name, (parent, icon, hidden, *_) in ADVANCEMENTS.items():
    write(DATA / 'advancement' / (name + '.json'), {
        'display': {'icon': {'id': f'{NS}:{icon}'}, 'title': {'translate': f'advancements.{NS}.{name}.title'},
                    'description': {'translate': f'advancements.{NS}.{name}.description'}, 'frame': 'task', 'show_toast': True,
                    'announce_to_chat': True, 'hidden': hidden},
        'criteria': {'c': {'trigger': 'minecraft:impossible'}}, 'requirements': [['c']], 'parent': f'{NS}:{parent}'})
