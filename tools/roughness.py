"""The natural roughness of the materials: a fine, uneven grain laid over a finished texture, so that no face is left flat.

Every generator passes its blocks through roughen(). What is not in GRAIN is left alone, because it has a grain of its own.
"""
import random
import zlib
from PIL import Image

# texture: (kind, strength). The strength is the largest step of brightness, as a part of the pixel's own.
GRAIN = {
    # fired clay and stone
    **{c + 'kawara_' + part: ('stone', by) for c in ('', 'red_', 'green_') for part, by in (('edge', .17), ('side', .13), ('top', .12), ('round', .10), ('demon', .10))},
    'river_stones': ('stone', .13), 'natural_stone_top': ('stone', .12), 'natural_stone_side': ('stone', .12),
    'namako_wall': ('stone', .13), 'sauna_stones': ('stone', .10), 'sauna_stones_hot': ('stone', .08),
    'sauna_stove_side': ('stone', .10), 'sauna_stove_front': ('stone', .10), 'sauna_stove_frame': ('stone', .10), 'sauna_bench': ('planks', .05),
    'hexagon_tile': ('stone', .055), 'aqua_hexagon_tile': ('stone', .065), 'rose_hexagon_tile': ('stone', .065),
    'mosaic_tile': ('stone', .05), 'green_mosaic_tile': ('stone', .05), 'rose_mosaic_tile': ('stone', .05), 'fuji_mural': ('stone', .055),
    'shikkui': ('stone', .05), 'yunohana_block': ('stone', .07), 'yunohana_crust': ('stone', .06),
    **{f'{kind}_yunohana_crust': ('stone', .06) for kind in ('iron', 'lime', 'alum', 'silica')},
    # wood, with the grain running up or across
    'aged_wood': ('wood', .10), 'aged_boards': ('wood', .12), 'pale_wood': ('wood', .06), 'tub_staves': ('wood', .07),
    'black_lacquer': ('wood', .14), 'red_lacquer': ('wood', .10), 'bath_clock': ('wood', .06), 'bamboo_culms': ('wood', .08),
    'green_culms': ('wood', .08), 'chabudai_top': ('planks', .12), 'shoe_locker_front': ('planks', .10), 'shoe_locker_open': ('planks', .10),
    'tatami_side': ('planks', .10), 'bamboo_reeds': ('planks', .08), 'bath_cover': ('planks', .06), 'hinoki': ('planks', .06),
    'hinoki_planks': ('planks', .06), 'sugi_planks': ('planks', .07), 'stripped_hinoki_log': ('wood', .06), 'stripped_sugi_log': ('wood', .07),
    'hinoki_log_top': ('stone', .07), 'sugi_log_top': ('stone', .08), 'stripped_hinoki_log_top': ('stone', .07), 'stripped_sugi_log_top': ('stone', .08),
    'steamer_band': ('planks', .07), 'steamer_slats': ('wood', .07),
    # straw, cloth and paper
    'tatami_top': ('cloth', .07), 'ryukyu_tatami_top': ('cloth', .07), 'ryukyu_tatami_cross': ('cloth', .07), 'wicker': ('cloth', .06),
    'futon_quilt': ('cloth', .10), 'futon_cotton': ('cloth', .04),
    'crimson_zabuton': ('cloth', .12), 'indigo_zabuton': ('cloth', .14), 'moss_zabuton': ('cloth', .12), 'mustard_zabuton': ('cloth', .10),
    'red_wagasa': ('stone', .08), 'indigo_wagasa': ('stone', .11), 'red_chochin': ('planks', .07), 'white_chochin': ('planks', .05),
    'andon_paper': ('stone', .03), 'washi': ('stone', .03), 'fusuma_top': ('stone', .035), 'fusuma_bottom': ('stone', .05),
    'pine_fusuma_top': ('stone', .07), 'pine_fusuma_bottom': ('stone', .07), 'onsen_sign_panel': ('stone', .035), 'onsen_sign_panel_off': ('stone', .035),
    'large_onsen_sign_panel': ('stone', .035), 'large_onsen_sign_panel_off': ('stone', .035),
    # the noren
    **{f'{long}{name}{half}': ('cloth', .15 if 'women' not in name and 'red' not in name else .12)
       for long, halves in (('', ('',)), ('long_', ('_upper', '_lower'))) for half in halves
       for name in ('blue_noren_plain', 'red_noren_plain', *(f'{noren}_{part}' for noren in ('noren', 'men_noren', 'women_noren', 'red_noren', 'yu_noren', 'red_yu_noren')
                                                             for part in ('whole', 'left', 'right')))},
    # the bath attractions
    'stone_bath_foot': ('stone', .10), 'stone_bath_head': ('stone', .10), 'yumomi_board_upper': ('wood', .05), 'yumomi_board_lower': ('wood', .06),
    'jet_nozzle': ('stone', .05), 'jet_nozzle_off': ('stone', .05), 'bath_electrode_rim': ('wood', .06),
    **{f'bath_electrode_{i}': ('stone', .04) for i in range(5)},
    **{f'{towel}_{face}': ('cloth', .045) for towel in ('towel', 'wet_towel') for face in ('top', 'fold', 'edge_south', 'edge_end')},
    # metal and enamel
    'copper_hoop': ('stone', .12), 'brass': ('wood', .09), 'old_steel': ('wood', .08), 'locker_enamel': ('stone', .07),
    'shower': ('wood', .03), 'shower_pipe': ('wood', .03), 'shower_top': ('stone', .03),
    'clothes_locker_front': ('stone', .06), 'clothes_locker_open': ('stone', .06), 'hot_mark': ('stone', .10), 'cold_mark': ('stone', .12),
}


def roughen(image, name):
    """The texture with its grain. The same name always gives the same grain."""
    if name not in GRAIN:
        return image
    kind, by = GRAIN[name]
    rng = random.Random(zlib.crc32(name.encode()))
    w, h = image.size
    steps = [[rng.choice((-1, -.5, -.5, 0, 0, 0, .5, .5, 1)) for _ in range(w)] for _ in range(h)]
    if kind == 'wood':
        streak(steps, w, h, rng, lambda line, i, step: steps[i].__setitem__(line, step), w, h)
    elif kind == 'planks':
        streak(steps, w, h, rng, lambda line, i, step: steps[line].__setitem__(i, step), h, w)
    elif kind == 'cloth':
        steps = [[steps[y][x] * .6 + (.4 if (x + y) % 2 else -.4) for x in range(w)] for y in range(h)]
    else:
        # Some of the grains are two pixels wide.
        for y in range(h):
            for x in range(w):
                if rng.random() < .22:
                    steps[y][x] = steps[y][x - 1]
    out = image.convert('RGBA')
    px = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            light = .299 * r + .587 * g + .114 * b
            step = steps[y][x]
            if light < 48:
                # Nothing gets darker than it was drawn: a nearly black line reads as a crack.
                step = abs(step)
            change = step * by * max(light, 60) / max(light, 1)
            px[x, y] = tuple(max(0, min(255, round(c * (1 + change)))) for c in (r, g, b)) + (a,)
    return out.convert(image.mode)


def streak(steps, w, h, rng, put, lines, length):
    """Turns the grain into short streaks along the wood."""
    for line in range(lines):
        i = 0
        while i < length:
            step = rng.choice((-1, -.5, 0, 0, .5, 1))
            for _ in range(rng.randint(1, 4)):
                if i < length:
                    put(line, i, step)
                i += 1
