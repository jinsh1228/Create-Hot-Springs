"""Generate the north-facing hillside town, including its site manifest.

Run from the repository root. Coordinates are relative to the center's feet.
"""
import json
import math
import random
import struct
from collections import deque
from pathlib import Path

import generate_onsen_town as common
from generate_onsen_town import Structure, mod, beam, wood, floor, trim, roof, stone
from make_test_structure import TAG_INT, compound, named

rng = random.Random(1847)
cells, tags, residents = {}, {}, []
sites = {"spouts": {}, "stair_checkpoints": {}, "doorways": {}}
pools = []
AIR = ("minecraft:air", {})


def terrace(z):
    return (2 - (z + 80) // 32) * 12


def base(z):
    return terrace(z) - 24


def put(x, y, z, name, **state):
    assert -64 <= x < 64 and -80 <= z < 80 and base(z) <= y < base(z) + 64, (x, y, z, name)
    cells[x, y, z] = (name if ":" in name else "minecraft:" + name, state)


def box(a, y, c, b, h, d, name, **state):
    for x in range(a, b + 1):
        for z in range(c, d + 1):
            for j in range(y, h + 1):
                put(x, j, z, name, **state)


# Reuse the established trees, hanging lanterns and NBT entity helpers,
# letting their geometry write into this town's own coordinate system.
common.put = put
common.box = box
common.rng = rng
lamp = common.lamp
tree = common.tree


def natural_top(x, z):
    return terrace(z) - 1 + (max(0, int(3 + 2 * math.sin(z / 8) + math.cos(x / 4))) if abs(x) > 57 else 0)


def block_at(x, y, z):
    if (x, y, z) in cells:
        return cells[x, y, z]
    if not (-64 <= x < 64 and -80 <= z < 80):
        return AIR
    if y <= natural_top(x, z):
        if y == natural_top(x, z):
            return ("minecraft:grass_block", {})
        if y >= terrace(z) - 4:
            return ("minecraft:dirt", {})
        return ("minecraft:stone", {})
    return AIR


def paving(a, b, c, d, y):
    box(a, y - 1, c, b, y - 1, d, "stone_bricks")
    for x in range(a, b + 1):
        for z in range(c, d + 1):
            if rng.randrange(8) == 0:
                put(x, y - 1, z, "polished_andesite")


def post(x, y, z):
    box(x, y, z, x, y + 2, z, "dark_oak_fence")
    put(x, y + 3, z, "lantern")


def landscape():
    for row in range(5):
        north = -80 + 32 * row
        y = terrace(north)
        paving(-6, 6, north, north + 31, y)
        # Cross streets double as overlooks, tying the shops and garden paths together.
        for z in (north + 16, north + 28):
            paving(-55, 55, z - 1, z + 1, y)
        for x in (-51, 51):
            paving(x - 1, x + 1, north, north + 31, y)
        if row:
            # The lower tile contains the entire flight. Three short landings
            # interrupt the twelve-block climb without discontinuities at seams.
            for xmid in (0, -51, 51):
                for i in range(18):
                    rise = 12 - i + i // 5
                    rise = max(0, rise)
                    width = 3 if xmid == 0 else 1
                    for x in range(xmid - width, xmid + width + 1):
                        if rise:
                            box(x, y, north+i, x, y+rise-1, north+i, "stone_bricks")
                        put(x, y+rise-1, north+i,
                            "stone_brick_stairs" if i % 5 != 4 and rise else "polished_andesite",
                            **({"facing": "north"} if i % 5 != 4 and rise else {}))
                    if i in (0, 4, 9, 14, 17):
                        sites["stair_checkpoints"][f"flight_{row}_{xmid}_{i}"] = [xmid, y+rise, north+i]
                # Connect the top of the stair to the upper terrace.
                for x in (xmid-2 if xmid else -4, xmid+2 if xmid else 4):
                    for i in range(15):
                        rise = max(0, 12-i+i//5)
                        box(x, y, north+i, x, y+rise, north+i, "stone_bricks")
                        if i % 5 == 0:
                            put(x, y+rise+1, north+i, mod+"stone_lantern")
            # Retaining stone faces are continuous except at the three flights.
            for x in range(-57, 58):
                if abs(x) <= 4 or abs(abs(x)-51) <= 2:
                    continue
                for h in range(y-4, y):
                    put(x, h, north, "mossy_stone_bricks" if (x+h)%7==0 else "stone_bricks")
                for h in range(y, y+12):
                    put(x, h, north-1, "stone_bricks")
                if x % 6 == 0:
                    put(x, y+12, north-1, "stone_brick_wall")
        for z in (north+19, north+26):
            for x in (-5, 5):
                post(x, y, z)
        for side in (-1, 1):
            for z in (north+8, north+23):
                x = side*55
                # Small clipped plantings near the irregular perimeter.
                for dx in (-1, 0, 1):
                    put(x+dx, natural_top(x+dx,z)+1, z, "azalea")
            for z in (north+5, north+25):
                x = side*57
                tree(x, natural_top(x,z), z, pink=(row+z)%2==0)
            # Meandering garden stepping stones outside the building frontages.
            for z in range(north+16, north+29):
                x = side*(49 - int(3*math.sin((z-north-16)*math.pi/12)))
                paving(x-1,x+1,z,z,y)
                if z%4==0:
                    put(x,y-1,z,"mossy_cobblestone")
                if row >= 2 and z == north+22:
                    sites["stair_checkpoints"][f"garden_path_{row}_{side}"]=[x,y,z]
    sites["stair_checkpoints"]["south_gate"] = [0, -24, 65]
    sites["stair_checkpoints"]["summit"] = [0, 24, -76]


def doorway(x, y, z, facing, name):
    if facing in ("east", "west"):
        box(x, y, z-1, x, y+2, z+1, "air")
        box(x, y+2, z-1, x, y+2, z+1, mod+"noren", facing=facing)
    else:
        box(x-1, y, z, x+1, y+2, z, "air")
        box(x-1, y+2, z, x+1, y+2, z, mod+"noren", facing=facing)
    sites["doorways"][name] = [x, y, z]


def gable(a, b, c, d, top, tile, ridge="z"):
    # Continuous stepped tile roof and raised ridge cap with projecting eaves.
    if ridge == "z":
        for x in range(a-2, b+3):
            h = top + min(x-a+2, b+2-x)//3
            box(x, h, c-2, x, h, d+2, tile)
            for z in (c, d):
                if a <= x <= b:
                    box(x, top, z, x, h-1, z, wood)
        x = (a+b)//2
        box(x, top+(b-a+4)//6+1, c-2, x, top+(b-a+4)//6+1, d+2, "polished_blackstone_brick_slab")
    else:
        for z in range(c-2, d+3):
            h = top + min(z-c+2, d+2-z)//3
            box(a-2, h, z, b+2, h, z, tile)
            for x in (a,b):
                if c <= z <= d:
                    box(x, top, z, x, h-1, z, wood)
        z = (c+d)//2
        box(a-2, top+(d-c+4)//6+1, z, b+2, top+(d-c+4)//6+1, z, "polished_blackstone_brick_slab")


def inn(side, row, cx, cz, levels, name):
    y = terrace(cz)
    a,b,c,d = cx-8,cx+8,cz-5,cz+5
    face = b if side < 0 else a
    direction = "east" if side < 0 else "west"
    plaster = ["calcite","white_terracotta","smooth_sandstone"][row%3]
    tile = [roof,"dark_prismarine","polished_blackstone_bricks"][row%3]
    for level in range(levels):
        h = y+level*5
        box(a,h-1,c,b,h-1,d,floor)
        for x in range(a,b+1):
            for z in (c,d):
                box(x,h,z,x,h+3,z,beam if (x-a)%4==0 else plaster)
                if (x-a)%4 not in (0,):
                    box(x,h+1,z,x,h+2,z,"glass_pane")
        for x in (a,b):
            for z in range(c,d+1):
                box(x,h,z,x,h+3,z,beam if (z-c)%5==0 else plaster)
                if (z-c)%5:
                    box(x,h+1,z,x,h+2,z,"glass_pane")
            box(x,h+4,c,x,h+4,d,trim)
        for z in (c,d):
            box(a,h+4,z,b,h+4,z,trim)
        outer = face-side*2
        # Street-facing rail and deep balcony for each upper floor.
        if level:
            box(min(face,outer),h-1,c,max(face,outer),h-1,d,wood)
            box(outer,h,c,outer,h,d,"dark_oak_fence")
            box(face,h,cz-1,face,h+2,cz+1,"air")
            for z in (cz-3,cz+1):
                put(cx-2,h,z,"red_bed",part="foot",facing="east")
                put(cx-1,h,z,"red_bed",part="head",facing="east")
                box(cx+1,h,z,cx+3,h,z,"green_carpet")
                put(cx+4,h,z,"barrel")
            box(cx,h,c+1,cx,h+3,c+3,wood)
        else:
            doorway(face,h,cz,direction,name)
            counter = cx+side*2
            put(counter,h,cz,mod+"bath_counter",facing=direction)
            residents.append((counter-side,h,cz,mod+"banto"))
            for z in (c+1,d-1):
                box(cx-3,h,z,cx+3,h,z,"spruce_stairs",facing="south" if z<c+3 else "north")
                put(cx,h+1,z, "flower_pot")
        # Stair against the rear wall, ascending five blocks across the width.
        if level < levels-1:
            for i in range(5):
                for z in (d-2,d-1):
                    put(a+1+i,h+i,z,"spruce_stairs",facing="east")
                    if i >= 2:
                        put(a+1+i,h+4,z,"air")
                        put(a+1+i,h+5,z,"air")
        for x in (a+2,min(b-2,48)):
            lamp(x,h+3,cz)
        for z in range(c-1,d+2):
            put(face-side,h+4,z,tile)
        for z in (c+2,d-2):
            lamp(face-side,h+3,z)
    # The next story's floor is laid after its staircase. Reopen the
    # stairwell through that floor and provide an unobstructed landing.
    for level in range(1,levels):
        h=y+level*5
        box(a+2,h-1,d-2,a+4,h-1,d-1,"air")
        sites["doorways"][f"{name}_floor_{level+1}"]=[a+6,h,d-1]
    gable(a,b,c,d,y+levels*5-1,tile,"x")
    # Small entrance portico.
    for z in (cz-3,cz+3):
        box(face-side*3,y,z,face-side*3,y+3,z,beam)
    for z in range(cz-4,cz+5):
        h=y+4+(4-abs(z-cz))//2
        box(min(face,face-side*4),h,z,max(face,face-side*4),h,z,tile)
    paving(min(face,side*6),max(face,side*6),cz-1,cz+1,y)


def shop(side, row, cz, name):
    y=terrace(cz)
    a,b=sorted((side*9,side*19))
    c,d=cz-3,cz+3
    face= min(a,b) if side>0 else max(a,b)
    box(a,y-1,c,b,y-1,d,wood)
    for x in (a,b):
        for z in (c,d):
            box(x,y,z,x,y+4,z,beam)
    back=b if side>0 else a
    box(back,y,c,back,y+3,d,wood)
    for z in (c,d):
        box(a,y,z,b,y+3,z,"white_terracotta")
    for z in range(c+1,d):
        put(face,y,z,"spruce_slab")
    put(face,y,cz,"air")
    sites["doorways"][name]=[face,y,cz]
    for z in (c+1,d-1):
        put(back-side,y,z,"barrel")
        put(back-side,y+1,z,"flower_pot")
        put(face-side,y+4,z,trim)
        lamp(face-side,y+3,z)
    put(face+side*2,y,cz-1,"cake")
    gable(a,b,c,d,y+4,["dark_prismarine",roof][row%2],"x")
    paving(min(face,side*6),max(face,side*6),cz,cz,y)


def intake(x,y,z,lane,receiver,head=False):
    dx,dy,dz = (receiver[0]-x,receiver[1]-y,receiver[2]-z)
    packed=((dx&0x3ffffff)<<38)|((dz&0x3ffffff)<<12)|(dy&4095)
    tags[x,y,z]=compound([named(TAG_INT,"town_line",struct.pack(">i",lane)),
                         named(TAG_INT,"town_intake",struct.pack(">i",(-1 if head else 1)*(lane+1))),
                         named(4,"town_offset",struct.pack(">Q",packed))])


def mark(x,y,z,lane,**extra):
    tags[x,y,z]=compound([named(TAG_INT,k,struct.pack(">i",v)) for k,v in dict(town_line=lane,**extra).items()])


receivers = [(x,23,-36) for x in (9,13,17)]


def basin(a,b,c,d,y,spout,lane,name,receiver=False,material="polished_andesite"):
    box(a,y-1,c,b,y-1,d,material)
    box(a,y,c,b,y,d,material)
    box(a+1,y,c+1,b-1,y,d-1,"air")
    x,_,z=spout
    facing="south" if z==c else "north"
    put(x,y,z,mod+"bath_spout",facing=facing)
    if receiver:
        put(x,y-1,z,"copper_block")
        mark(x,y-1,z,lane,town_heat=1)
    else:
        intake(x,y,z,lane,receivers[lane])
    sites["spouts"][name]=list(spout)
    pools.append(((x,y,z+(1 if facing=="south" else -1)),(b-a-1)*(d-c-1)))


def springs():
    for lane,(x,y,z) in enumerate(receivers):
        # 36 consecutive flumes, five one-block falls and a final two-block fall.
        vent=(x,30,-76)
        # Each source needs a sealed 2x2 reservoir and a solid floor.
        box(x-2,24,-76,x+1,29,-73,"stone_bricks")
        box(x-2,30,-76,x+1,30,-73,mod+"hinoki_planks")
        put(*vent,mod+"spring_vent",facing="south")
        intake(*vent,lane,(x,y,z),head=True)
        box(x-1,30,-75,x,30,-74,"air")
        pools.append(((x,30,-75),4))
        put(x,30,-73,mod+"sluice_gate",facing="south",opening="4")
        for i in range(36):
            zz=-72+i
            h=30-i//6
            box(x,max(terrace(zz),h-1),zz,x,h-1,zz,beam)
            put(x,h-1,zz,wood)
            put(x,h,zz,mod+"flume",facing="south",branch="1",open_front="true",open_back="true")
            mark(x,h,zz,lane,town_segment=i,ManualPorts=1)
            if i%6==0:
                box(x,terrace(zz),zz,x,h-1,zz,beam)
        # Each receiver is a two-cell-wide sealed basin on a raised stone pedestal.
        box(x-2,terrace(z),z,x+1,y-1,z+3,"stone_bricks")
        basin(x-2,x+1,z,z+3,y,(x,y,z),lane,f"receiver_{lane}",True)
        sites["spouts"][f"spring_vent_{lane}"]=list(vent)
    # Footbath on the terrace below the cascade, fed by its own receiver.
    basin(9,19,-26,-22,12,(14,12,-26),2,"public_footbath",material=floor)
    for x in range(9,20):
        put(x,12,-21,"spruce_stairs",facing="north")


def hall(a,b,c,d,y,name):
    box(a,y-1,c,b,y-1,d,floor)
    for x in range(a,b+1):
        for z in (c,d):
            box(x,y,z,x,y+9,z,beam if (x-a)%5==0 else "calcite")
            if (x-a)%5:
                box(x,y+5,z,x,y+7,z,"glass")
    for z in range(c,d+1):
        for x in (a,b):
            box(x,y,z,x,y+9,z,beam if (z-c)%4==0 else "calcite")
            if (z-c)%4:
                box(x,y+5,z,x,y+7,z,"glass")
    for x in range(a+3,b,6):
        box(x,y+8,c,x,y+8,d,wood)
        for z in range(c+3,d,5):
            lamp(x,y+7,z)
    gable(a,b,c,d,y+10,roof,"x")
    for z in (c,d):
        box(a,y+9,z,b,y+9,z,trim)
    doorway((a+b)//2,y,d,"south",name)


def bathhouse():
    # Twin wings flank a summit plaza; each has a dressing space,
    # grand tiled hall, open-air rock bath and independent feed.
    y=24
    for side in (-1,1):
        a,b=(-45,-10) if side<0 else (23,55)
        mid=(a+b)//2
        hall(a,b,-73,-53,y,"summit_west_bathhouse" if side<0 else "summit_east_bathhouse")
        # Main entry and gabled canopy.
        for x in (mid-5,mid+5):
            box(x,y,-51,x,y+7,-51,beam)
        for x in range(mid-7,mid+8):
            h=y+8+(7-abs(x-mid))//2
            box(x,h,-54,x,h,-49,roof)
        paving(mid-2,mid+2,-53,-50,y)
        # Dressing banks and screens leave a straight aisle to the pool.
        for x in range(a+2,b-1):
            if abs(x-mid)>4:
                put(x,y,-55,"barrel",facing="north")
                put(x,y+1,-55,mod+"dressing_basket")
                put(x,y,-57,"spruce_stairs",facing="south")
        box(a+1,y,-59,mid-3,y+3,-59,wood)
        box(mid+3,y,-59,b-1,y+3,-59,wood)
        box(mid-2,y+2,-59,mid+2,y+2,-59,mod+("men_noren" if side<0 else "women_noren"),facing="south")
        basin(mid-8,mid+8,-71,-61,y,(mid,y,-71),0,f"indoor_{side}",material="light_blue_terracotta")
        for x in range(mid-6,mid+7):
            for h in range(1,6):
                put(x,y+h,-73,"white_concrete" if abs(x-mid)<=2*(5-h) else "blue_terracotta")
            put(x,y-1,-66,"sea_lantern")
        for z in range(-69,-60,2):
            put(a+2,y,z,"water_cauldron",level="3")
            put(a+3,y,z,mod+"bath_stool")
            put(b-2,y,z,mod+"wooden_tub")
        # Rock pools on the next level, accessible directly from its cross street.
        oa,ob=(a+2,min(b-2,48))
        oz=-30
        basin(mid-8,mid+8,oz-7,oz+3,12,(mid,12,oz-7),1,f"outdoor_{side}")
        for x in range(oa,ob+1):
            box(x,12,oz-9,x,14+(x%3),oz-9,"mossy_cobblestone" if x%3 else "polished_tuff")
        for x in (oa,ob):
            box(x,12,oz-9,x,15,oz+4,wood)
        for x in range(mid-7,mid+8,4):
            put(x,12,oz+5,mod+"rest_chair",facing="north")
        sites["doorways"][f"rock_garden_{side}"]=[mid,12,oz+7]
        for x in (oa+1,ob-1):
            tree(x,12,oz-6,True)
    for x in (-7,20):
        box(x,y,-50,x,y+6,-50,beam)
        put(x,y+7,-50,"red_terracotta")
    box(-7,y+7,-50,20,y+7,-50,"red_terracotta")
    box(-8,y+8,-50,21,y+8,-50,roof)


def terraces():
    # Recessed tea rooms behind a covered veranda, facing down the valley.
    for row in range(1,5):
        z = row*32-80
        y = terrace(z)
        for side in (-1,1):
            end = 45 if row>1 else 35
            begin = 7 if row>1 or side<0 else 22
            eaves = "dark_prismarine" if (row+side//2)%3==0 else roof
            for u in range(begin,end+1):
                x = side*u
                for k in range(1,11):
                    put(x,y-1,z+k,floor if k<8 else "polished_andesite")
                for k in (0,5,8):
                    if (u-begin)%5==0 or u==end:
                        box(x,y,z+k,x,y+4,z+k,beam)
                    elif k==5:
                        if (u-begin)%10 not in (2,3):
                            box(x,y,z+k,x,y+3,z+k,"calcite")
                            box(x,y+1,z+k,x,y+2,z+k,"glass_pane")
                        else:
                            put(x,y+3,z+k,mod+"noren",facing="south")
                    put(x,y+4,z+k,trim)
                if u in (begin,end):
                    box(x,y,z,x,y+3,z+4,wood)
                elif (u-begin)%5 in (1,4):
                    put(x,y,z+1,"spruce_stairs",facing="north")
                if (u-begin)%5==2:
                    lamp(x,y+3,z+8)
                    lamp(x,y+3,z+1)
                    put(x,y,z+2,"spruce_slab")
                for k in range(11):
                    put(x,y+5+(10-k)//3,z+k,eaves)
                # The tall upper stonework is divided by timber buttresses.
                if (u-begin)%5==0:
                    box(x,y+9,z,x,y+11,z,beam)
                put(x,y+11,z,trim)
                if (u-begin)%5==2:
                    put(x,y+4,z+1,trim)
                if u%3:
                    put(x,y+9,z+1,"azalea_leaves",persistent="true")
            if row == 1:
                continue
            for u in (begin+2, end-1):
                tree(side*u,y-1,z+13,(row+u+side)%3!=1)
            for u in range(begin+5,end-3):
                x=side*u
                put(x,y,z+12,"flowering_azalea_leaves" if u%5==0 else "azalea_leaves",persistent="true")
                if u%6==0:
                    put(x,y,z+14,mod+"stone_lantern")
            # Vermilion handrails trace each flight, including its landings.
            for i in range(15):
                rise=max(0,12-i+i//5)
                put(side*5,y+rise,z+i,"red_terracotta")
                if i%4==0:
                    box(side*5,y,z+i,side*5,y+rise,z+i,"stripped_mangrove_log")
                    put(side*5,y+rise+1,z+i,"lantern")
    # A two-tiered entrance gate frames the first flight.
    for x in (-5,5):
        box(x,-24,65,x,-17,65,"stripped_mangrove_log")
        put(x,-24,65,"chiseled_stone_bricks")
    for x in range(-8,9):
        put(x,-18,65,"red_terracotta")
        for z in range(63,68):
            put(x,-16-abs(z-65)//2+int(abs(x)>6),z,roof)
        if x%3==0:
            lamp(x,-19,65)


def architecture():
    terraces()
    for row in (2,3,4):
        north=-80+row*32
        for side in (-1,1):
            # Frontage shrinks towards the bottom; deep timber inns dominate the upper steps.
            inn(side,row,side*31,north+23,4 if row==2 else 3 if row==3 else 2,
                f"ryokan_{row}_{side}")
            shop(side,row,north+22,f"shop_{row}_{side}")
    bathhouse()
    springs()


def verify():
    # Walkable two-block body, standing on solid support. The search includes
    # stair transitions across all tile seams and the actual ground-floor entries.
    passable={"air","noren","men_noren","women_noren","green_carpet","duckboard"}
    def clear(x,y,z):
        return block_at(x,y,z)[0].split(":")[1] in passable
    start=(0,-24,65)
    seen={start}
    q=deque([start])
    while q:
        x,y,z=q.popleft()
        for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
            X,Z=x+dx,z+dz
            if not (-64<=X<64 and -80<=Z<80):
                continue
            for Y in (y-1,y,y+1):
                pos=(X,Y,Z)
                if pos in seen or not clear(X,Y,Z) or not clear(X,Y+1,Z) or clear(X,Y-1,Z):
                    continue
                if Y>y and not clear(x,y+2,z):
                    continue
                seen.add(pos)
                q.append(pos)
    targets={name:tuple(p) for group in ("stair_checkpoints","doorways") for name,p in sites[group].items()}
    missing={name:p for name,p in targets.items() if p not in seen}
    assert not missing, ("unreachable",missing)
    for start,capacity in pools:
        seen_pool={start}
        q=deque([start])
        while q:
            x,y,z=q.popleft()
            assert block_at(x,y-1,z)[0].split(":")[1] not in ("air","stone","dirt","grass_block")
            for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
                p=(x+dx,y,z+dz)
                if p not in seen_pool and block_at(*p)==AIR:
                    seen_pool.add(p)
                    q.append(p)
                    assert len(seen_pool)<=capacity, ("basin leaks",start,p)
        assert len(seen_pool)==capacity,(start,len(seen_pool),capacity)
    for z in (-48,-16,16,48):
        for x in (-51,0,51):
            last = terrace(z-1)
            for dz in range(16):
                y = terrace(z)+max(0,12-dz+dz//5)
                stair = block_at(x,y-1,z+dz)[0].endswith("_stairs")
                assert last == y, ("jump",x,y,z+dz)
                last = y-int(stair)
    for x in range(-64,64):
        for z in range(-80,80):
            for y in range(base(z), terrace(z)):
                assert block_at(x,y,z)!=AIR, ("foundation hole",x,y,z)
    print(f"Verified {len(targets)} walking targets, {len(pools)} closed basins and all foundations.")


def save():
    out=Path("src/main/resources/data/create_hot_springs/structure/hillside_town")
    out.mkdir(parents=True,exist_ok=True)
    for tx in range(4):
        for tz in range(5):
            tile=Structure(32,64,32)
            x0,z0=tx*32-64,tz*32-80
            y0=base(z0)
            local={}
            for lx in range(32):
                for lz in range(32):
                    for ly in range(64):
                        pos=(x0+lx,y0+ly,z0+lz)
                        name,state=block_at(*pos)
                        tile.block(lx,ly,lz,name,**state)
                        if pos in tags:
                            local[lx,ly,lz]=tags[pos]
            entities=[common.villager(x-x0,y-y0,z-z0,job) for x,y,z,job in residents
                      if x0<=x<x0+32 and z0<=z<z0+32]
            (out/f"{tx}_{tz}.nbt").write_bytes(tile.encode(entities,local))
    Path("build").mkdir(exist_ok=True)
    Path("build/hill-sites.json").write_text(json.dumps(sites,indent=2)+"\n")
    print("Wrote 20 tiles and hill-sites.json")


if __name__ == "__main__":
    landscape()
    architecture()
    verify()
    save()
