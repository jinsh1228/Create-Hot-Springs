"""Rebuild the filled-in pipe (埋め込み配管) and its frame (配管の埋め込み枠): models, blockstate, item model, recipe and tags.

Only the pipe needs Create. The flume frame fits over the open channel. No PNG is made here.
"""
import json
from pathlib import Path

here = Path(__file__).resolve().parent
root = here.parents[1] / 'src/main/resources'
MOD = 'japanese_hot_springs'
assets = root / 'assets' / MOD
data = root / 'data' / MOD
CREDIT = 'Japanese Hot Springs'
WOOD = 'minecraft:block/stripped_spruce_log'
SIDES = {'north': (2, 0), 'south': (2, 1), 'west': (0, 0), 'east': (0, 1), 'down': (1, 0), 'up': (1, 1)}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def beam(a, b):
    """A beam of the frame. Faces on the outside of the block are dropped behind a full neighbour."""
    faces = {}
    for side, (axis, far) in SIDES.items():
        faces[side] = {'texture': '#wood'}
        if (b if far else a)[axis] == (16 if far else 0):
            faces[side]['cullface'] = side
    return {'from': a, 'to': b, 'faces': faces}


# Twelve beams, 2 pixels thick, along the edges of the block.
T = 2
FRAME = []
for u in (0, 16 - T):
    for v in (0, 16 - T):
        FRAME.append(beam([u, 0, v], [u + T, 16, v + T]))
        FRAME.append(beam([T, u, v], [16 - T, u + T, v + T]))
        FRAME.append(beam([u, v, T], [u + T, v + T, 16 - T]))

frame = {'credit': CREDIT, 'parent': 'minecraft:block/block', 'textures': {'wood': WOOD, 'particle': WOOD}, 'elements': FRAME}
write(assets / 'models/block/pipe_frame.json', frame)
write(here / 'pipe_frame.model.json', frame)
write(assets / 'models/item/pipe_frame.json', {'parent': f'{MOD}:block/pipe_frame'})

# The rim of an open end: a copper collar that stands 1.5 pixels out of the block, clear of the stones of a boulder, 10 pixels wide like Create's own.
for side, (axis, far) in SIDES.items():
    a, b = [3, 3, 3], [13, 13, 13]
    a[axis], b[axis] = (15, 17.5) if far else (-1.5, 1)
    faces = {f: {'texture': '#pipe', 'uv': [9.5, 11, 10.5, 16]} for f, (other, _) in SIDES.items() if other != axis}
    for f in faces:
        # The strip runs along the collar: turn it where the collar's depth lies up and down on the face.
        along = {'north': 1, 'south': 1, 'west': 1, 'east': 1, 'down': 2, 'up': 2}[f]
        if axis == along:
            faces[f]['rotation'] = 90
    faces[side] = {'texture': '#pipe', 'uv': [11, 11, 16, 16]}
    write(assets / f'models/block/pipe_rim_{side}.json', {
        'credit': CREDIT, 'textures': {'pipe': 'create:block/pipes', 'particle': 'create:block/pipes'}, 'elements': [{'from': a, 'to': b, 'faces': faces}]})

# The timber frame starts on the flume's four corner posts. After filling, only the upper seven pixels of the wall are needed.
rails = []
for u in (0, 16 - T):
    for v in (0, 16 - T):
        rails.append(beam([u, 9, v], [u + T, 16, v + T]))
    rails.append(beam([T, 14, u], [16 - T, 16, u + T]))
    rails.append(beam([u, 14, T], [u + T, 16, 16 - T]))
for name, parts in [('flume_frame', rails), ('flume_lining', [beam([0, 9, 0], [16, 16, 16])])]:
    for part in parts:
        for face in part['faces'].values():
            face.pop('cullface', None)
    model = dict(frame, elements=parts)
    write(assets / f'models/block/{name}.json', model)
    write(here / f'{name}.model.json', model)

# The frame, then the pipe in it. The game leaves the frame out once a block fills it, and draws the pipe only behind a clear block.
write(assets / 'blockstates/embedded_pipe.json', {'multipart': [
    {'when': {'fill': 'frame'}, 'apply': {'model': f'{MOD}:block/pipe_frame'}},
    {'apply': {'model': 'create:block/fluid_pipe/casing'}},
    *({'when': {side: 'true'}, 'apply': {'model': f'create:block/fluid_pipe/connection/{side}'}} for side in SIDES)]})

write(data / 'recipe/pipe_frame.json', {
    'neoforge:conditions': [{'type': 'neoforge:mod_loaded', 'modid': 'create'}],
    'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['S S', ' A ', 'S S'],
    'key': {'S': {'item': 'minecraft:stick'}, 'A': {'item': 'create:andesite_alloy'}},
    'result': {'id': f'{MOD}:pipe_frame', 'count': 4}})

write(data / 'recipe/pipe_frame_standalone.json', {
    'neoforge:conditions': [{'type': 'neoforge:not', 'value': {'type': 'neoforge:mod_loaded', 'modid': 'create'}}],
    'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['S S', ' A ', 'S S'],
    'key': {'S': {'item': 'minecraft:stick'}, 'A': {'item': 'minecraft:copper_ingot'}},
    'result': {'id': f'{MOD}:pipe_frame', 'count': 4}})

# The block is registered only with Create, so the tags may not require it.
for tag in (root / 'data/minecraft/tags/block/mineable/pickaxe.json', data / 'tags/block/bath_walls.json'):
    values = json.loads(tag.read_text(encoding='utf-8'))
    entry = {'id': f'{MOD}:embedded_pipe', 'required': False}
    if entry not in values['values']:
        values['values'].append(entry)
        write(tag, values)
