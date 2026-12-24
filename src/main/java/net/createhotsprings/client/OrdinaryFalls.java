package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.FallFan;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.StreamChunk.Water;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.phys.Vec3;

/**
 * The falls of water that runs by the rules of the game: ordinary water, and that of a hot river where it has left its bed. They are found among the
 * blocks as the meshes of the chunks are built and take the place of the blocks of falling water in them. Ordinary water has this look only if the player
 * wants it: see {@link WaterLook}.
 */
public final class OrdinaryFalls {
    /** Water that is no part of a river's record. */
    static final int NO_REACH = -1;
    /** Set besides the sides in {@link Water#feeds}: the water comes straight down out of other water, as through a hole in the bed of a lake. */
    private static final int HANGS = 16;
    /** Set where the water comes down on dry ground, as on the steps of a cascade. */
    private static final int STEP = 32;
    /** Set while the water has not reached the ground: {@link Water#floor} is then the block under its lowest water. */
    private static final int COMING = 64;
    /** Set where there is no water over the fall any more. */
    private static final int LEFT = 128;
    /** Set where the lower part of the fall, or all of it, is only seen: the game has stopped the water in the air. See {@link StoppedWater}. */
    private static final int SEEMS = 256;
    /** Set where the game draws the water over a fall whole, as nothing under it is left out. */
    private static final int WHOLE = 512;
    /** From this bit on: how many blocks of the fall have gone from its top since nothing feeds it. */
    private static final int GONE = 10;
    /** Water that has hung in the air for this many looks has stopped there, as where the game does not run the world. It falls a block in 5 ticks. */
    private static final int STOPPED = 30;
    /** How far the ground is looked for under water that is still on its way. */
    private static final int DEEPEST = 128;
    /** Lower steps than this stay blocks of water. */
    private static final int LEAST = 1;
    /** Every fall is measured again once in this many looks, in case what changed was not seen and so no mesh was built. */
    private static final int ROUNDS = 20;

    /** The falls as the threads that build meshes see them, by place and by chunk. */
    private record Known(Map<Long, Water> places, Map<Long, List<Water>> chunks) {
        static final Known NONE = new Known(Map.of(), Map.of());

        static Known of(Map<Long, Water> places) {
            var chunks = new HashMap<Long, List<Water>>();
            places.forEach((place, fall) -> chunks.computeIfAbsent(ChunkPos.asLong(BlockPos.getX(place) >> 4, BlockPos.getZ(place) >> 4),
                chunk -> new ArrayList<>()).add(fall));
            return new Known(Map.copyOf(places), chunks);
        }
    }

    /** Falling water with none above it. The threads that build meshes only see one block beyond their section, so the rest is left to the client. */
    private static final Set<BlockPos> candidates = ConcurrentHashMap.newKeySet();
    /** Chunks of which a mesh was built. */
    private static final Set<Long> rebuilt = ConcurrentHashMap.newKeySet();
    /** The falls found in each chunk by their tops. Several can come down in one column, of which the one nearest to the player's height is drawn. */
    private static final Map<Long, Map<BlockPos, Water>> found = new HashMap<>();
    private static volatile Known known = Known.NONE;
    /** Those whose mesh is finished: only then the blocks give way, or there would be no water at all for a moment. */
    private static volatile Known shown = Known.NONE;
    /** Water over open air by the block over its fall: down to where it had come, and since when. */
    private static final Map<BlockPos, Waiting> waiting = new HashMap<>();
    private static int looks;
    private static int round;
    /** The height for which the falls were chosen, and whether falls have gone with their chunk. */
    private static int eyeBefore;
    private static boolean unloaded;

    private record Waiting(int bottom, int since) {
        boolean stopped() {
            return looks - since >= STOPPED;
        }
    }

    private OrdinaryFalls() { }

    static boolean falling(BlockState state) {
        return state.is(Blocks.WATER) ? WaterLook.natural() && state.getFluidState().getValue(FlowingFluid.FALLING) : HotStreamBlock.spilledFall(state);
    }

    /** Whether a block is water that is given another look than the game's. */
    static boolean shaped(BlockState state) {
        return state.is(Blocks.WATER) ? WaterLook.natural() : state.is(HSBlocks.HOT_STREAM.get());
    }

    /** Whether a block is water that the game lets run, of either kind. */
    static boolean water(BlockState state) {
        return state.is(Blocks.WATER) || state.is(HSBlocks.HOT_STREAM.get());
    }

    static boolean hangs(Water fall) {
        return fall.reach() == NO_REACH && (fall.feeds() & HANGS) != 0;
    }

    /** Whether the water of a fall comes down on dry ground, where nothing but itself lies under it. */
    static boolean step(Water fall) {
        return fall.reach() == NO_REACH && (fall.feeds() & STEP) != 0;
    }

    /** How far the water where a fall comes down on a step is churned, as if it had fallen on that far from there. It stays white down to the next one. */
    static float churned(Water fall) {
        return Math.min(4.5f, 1.2f + StreamFall.CHURN * (fall.top() - fall.surface()));
    }

    /** Whether the water has yet to reach the ground. */
    static boolean coming(Water fall) {
        return fall.reach() == NO_REACH && (fall.feeds() & COMING) != 0;
    }

    /** Whether the fall comes down where the game has no water, so that nothing but itself is to be seen there. */
    static boolean seems(Water fall) {
        return fall.reach() == NO_REACH && (fall.feeds() & SEEMS) != 0;
    }

    /** The heights between which there is water: less than the whole fall while it comes down and while it runs dry. */
    static int lowest(Water fall) {
        return coming(fall) ? fall.floor() + 1 : fall.surface() + 1;
    }

    static int highest(Water fall) {
        return fall.reach() == NO_REACH ? fall.top() - (fall.feeds() >> GONE) : fall.top();
    }

    /** To be asked for every block of water while a mesh is built: whether a fall is drawn in its place. */
    public static boolean replace(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        if (!shaped(state)) {
            return false;
        }
        if (!falling(state)) {
            if (level.getBlockState(pos.below()).isAir()) {
                candidates.add(pos.immutable());
            }
            return shown != Known.NONE && !state.getFluidState().isSource() && replaces(pos);
        }
        if (!falling(level.getBlockState(pos.above()))) {
            candidates.add(pos.above());
        }
        return replaces(pos);
    }

    /** Water that may go on falling where the game has stopped it: the block over the fall, or the one through which it runs over the edge. */
    static void candidate(BlockPos top) {
        candidates.add(top);
    }

    private static Water at(int x, int z) {
        return known.places().get(BlockPos.asLong(x, 0, z));
    }

    private static boolean replaces(BlockPos pos) {
        var fall = shown.places().get(BlockPos.asLong(pos.getX(), 0, pos.getZ()));
        return fall != null && pos.getY() > fall.surface() && pos.getY() <= highest(fall);
    }

    /** What is left of the water for a mesh: the game leaves out where the water below and above a fall meets the blocks that it replaces. */
    static void surfaces(BlockAndTintGetter level, PoseStack.Pose pose, VertexConsumer out, BlockPos origin, boolean packs) {
        for (var fall : shown.chunks().getOrDefault(ChunkPos.asLong(origin.getX() >> 4, origin.getZ() >> 4), List.of())) {
            // For shader packs the pools are drawn with the falls.
            if (!packs && !coming(fall) && !seems(fall) && fall.surface() >= origin.getY() && fall.surface() < origin.getY() + 16) {
                var pos = new BlockPos(origin.getX() + fall.x(), fall.surface(), origin.getZ() + fall.z());
                if (step(fall)) {
                    StreamFall.pool(level, pose, out, origin, pos.getX(), pos.getZ(), fall, 0xFF000000 | color(level, pos), true);
                } else {
                    flat(level, pose, out, pos, fall.surface() + 1 - origin.getY());
                }
            }
            if (hangs(fall) && (fall.feeds() & (LEFT | WHOLE)) == 0 && fall.top() >= origin.getY() && fall.top() < origin.getY() + 16) {
                flat(level, pose, out, new BlockPos(origin.getX() + fall.x(), fall.top(), origin.getZ() + fall.z()), fall.top() + 1.001f - origin.getY());
            }
        }
    }

    static int color(BlockAndTintGetter level, BlockPos pos) {
        return level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get()) ? HotStreamClient.color(level, pos)
            : 0xFF000000 | BiomeColors.getAverageWaterColor(level, pos);
    }

    /** Still water over a whole block, seen from above and from below. */
    private static void flat(BlockAndTintGetter level, PoseStack.Pose pose, VertexConsumer out, BlockPos pos, float y) {
        var still = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        int light = LevelRenderer.getLightColor(level, pos.above());
        int color = color(level, pos);
        for (int i = 0; i < 8; i++) {
            int corner = i < 4 ? i : 7 - i;
            int u = corner >> 1;
            int v = corner == 1 || corner == 2 ? 1 : 0;
            out.addVertex(pose, SectionPos.sectionRelative(pos.getX()) + u, y, SectionPos.sectionRelative(pos.getZ()) + v).setColor(color)
                .setUv(still.getU(u), still.getV(v)).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }

    /**
     * The fall under a block, or null where the falling water stays as the game draws it.
     *
     * @param top the block over the falling water
     */
    static Water measure(ClientLevel level, BlockPos top) {
        return measure(level, top, null);
    }

    /** @param before the fall that was there when it was last looked at, or null */
    private static Water measure(ClientLevel level, BlockPos top, Water before) {
        if (!level.hasChunkAt(top)) {
            return null;
        }
        var cursor = new BlockPos.MutableBlockPos();
        var state = level.getBlockState(top);
        if (!water(state) && StoppedWater.thin(state)) {
            return spilling(level, top);
        }
        int bottom = top.getY() - 1;
        while (falling(level.getBlockState(cursor.set(top.getX(), bottom, top.getZ())))) {
            bottom--;
        }
        boolean none = bottom == top.getY() - 1;
        if (none && !shaped(state)) {
            return null;
        }
        var falling = none ? state : level.getBlockState(top.below());
        // On dry ground the lowest block of it is the water that the rest comes down in.
        boolean dry = !level.getBlockState(cursor).getFluidState().getType().isSame(falling.getFluidState().getType());
        int surface = dry ? bottom + 1 : bottom;
        int floor = surface - 1;
        int more = dry ? STEP : 0;
        boolean stopped = dry && stopped(level, top, bottom);
        if (none && !stopped) {
            return null;
        }
        if (stopped) {
            surface = strikes(level, cursor, top.getY());
            floor = surface - 1;
            more = none ? SEEMS | WHOLE : SEEMS;
        } else if (dry && falls(level, cursor)) {
            // On its way: it takes the shape that it will have, as far as it has come.
            floor = bottom;
            more = COMING;
            surface = land(level, cursor, top.getY());
            if (!level.getBlockState(cursor).getFluidState().getType().isSame(falling.getFluidState().getType())) {
                surface++;
            }
        }
        boolean empty = state.getFluidState().isEmpty();
        if (empty || before != null && lowered(level, top, state, before)) {
            more |= LEFT;
            if (before != null && before.surface() < top.getY() && before.top() >= top.getY() - 1) {
                // Nothing feeds it any more. What is left falls on as it was.
                return new Water(before.x(), before.z(), floor, surface, before.top(), before.direction(), before.amount(), NO_REACH,
                    before.feeds() & (15 | HANGS) | more | before.top() - top.getY() + (empty ? 1 : 0) << GONE);
            }
        }
        int feeds = 0;
        if (water(state) && !state.getFluidState().isSource() && !HotStreamBlock.river(state)) {
            feeds = feeds(level, top, state, false);
            if (feeds == 0) {
                feeds = feeds(level, top, state, true);
            }
        }
        int lip = top.getY();
        if (feeds == 0) {
            lip--;
            feeds = HANGS;
            for (var side : Direction.Plane.HORIZONTAL) {
                var beside = cursor.setWithOffset(top, side).move(Direction.DOWN);
                if (!falling(level.getBlockState(beside)) || falling(level.getBlockState(beside.move(Direction.UP)))) {
                    feeds |= 1 << side.get2DDataValue();
                }
            }
        }
        if (lip - surface < LEAST) {
            return null;
        }
        int direction = HotStreamBlock.STILL;
        for (var side : Direction.Plane.HORIZONTAL) {
            if ((feeds & (HANGS | 1 << side.get2DDataValue())) == 1 << side.get2DDataValue()) {
                direction = (side.get2DDataValue() * 2 + 6) % 8;
            }
        }
        return new Water(top.getX() & 15, top.getZ() & 15, floor, surface, lip, direction, state.getFluidState().isEmpty() ? 8
            : state.getFluidState().getAmount(), NO_REACH, feeds | more);
    }

    /** Whether a fall runs dry though there is still water at its top: for a moment it runs across from the fall beside it, which runs dry as well. */
    private static boolean lowered(ClientLevel level, BlockPos top, BlockState state, Water before) {
        if (before.top() + (hangs(before) ? 1 : 0) <= top.getY() || state.getFluidState().isSource() || !level.getFluidState(top.above()).isEmpty()) {
            return false;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var edge = top.relative(side);
            var beside = level.getFluidState(edge);
            if (beside.getAmount() > state.getFluidState().getAmount() && (beside.isSource() || level.getFluidState(edge.below()).isEmpty())) {
                return false;
            }
        }
        return true;
    }

    /** The block over what is left of a fall whose upper part has gone, or null if nothing is. */
    private static BlockPos sunk(ClientLevel level, BlockPos top, Water fall) {
        for (int y = top.getY() - 2; y > fall.surface(); y--) {
            var pos = new BlockPos(top.getX(), y, top.getZ());
            if (falling(level.getBlockState(pos))) {
                return pos.above();
            }
        }
        return null;
    }

    /** Whether water goes on falling into a place. */
    private static boolean falls(ClientLevel level, BlockPos pos) {
        return pos.getY() > level.getMinBuildHeight() && StoppedWater.open(level.getBlockState(pos));
    }

    /** Moves down to what a fall comes down on. */
    private static int land(ClientLevel level, BlockPos.MutableBlockPos cursor, int from) {
        while (falls(level, cursor) && from - cursor.getY() < DEEPEST) {
            cursor.move(Direction.DOWN);
        }
        return cursor.getY();
    }

    /** The height of the block on which water comes down that is only seen: the ground, also where a little water runs over it. */
    private static int strikes(ClientLevel level, BlockPos.MutableBlockPos cursor, int from) {
        int y = land(level, cursor, from);
        var water = level.getFluidState(cursor);
        return !water.isEmpty() && water.getAmount() < 7 ? y - 1 : y;
    }

    /**
     * Whether the game has stopped the water of a fall in the air.
     *
     * @param bottom the height of the block under the lowest water
     */
    private static boolean stopped(ClientLevel level, BlockPos top, int bottom) {
        var under = new BlockPos(top.getX(), bottom, top.getZ());
        if (!falls(level, under)) {
            waiting.remove(top);
            return false;
        }
        if (StoppedWater.thin(level.getBlockState(under))) {
            waiting.remove(top);
            return true;
        }
        var wait = waiting.get(top);
        if (wait == null || wait.bottom() != bottom) {
            waiting.put(top.immutable(), new Waiting(bottom, looks));
            return false;
        }
        return wait.stopped();
    }

    /** The fall that would come down at a place into which the game lets no water run, though water stands beside it; null if there is none. */
    private static Water spilling(ClientLevel level, BlockPos place) {
        if (water(level.getBlockState(place.above()))) {
            return null;
        }
        int feeds = 0;
        int amount = 0;
        int direction = HotStreamBlock.STILL;
        for (var side : Direction.Plane.HORIZONTAL) {
            var edge = place.relative(side);
            if (level.hasChunkAt(edge) && StoppedWater.runs(level, edge)) {
                feeds |= 1 << side.get2DDataValue();
                amount = Math.max(amount, level.getFluidState(edge).getAmount() - 1);
                direction = (side.get2DDataValue() * 2 + 6) % 8;
            }
        }
        int surface = strikes(level, place.below().mutable(), place.getY());
        if (feeds == 0 || place.getY() - surface < LEAST || surface == place.getY() - 1 && level.getFluidState(place.below()).isEmpty()) {
            return null;
        }
        return new Water(place.getX() & 15, place.getZ() & 15, surface - 1, surface, place.getY(), direction, amount, NO_REACH, feeds | SEEMS | WHOLE);
    }

    /**
     * The sides from which higher water runs in, by bit.
     *
     * @param any whether water counts that itself is still falling there
     */
    private static int feeds(ClientLevel level, BlockPos top, BlockState state, boolean any) {
        int feeds = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            var edge = top.relative(side);
            if (!level.hasChunkAt(edge)) {
                continue;
            }
            var beside = level.getBlockState(edge);
            if (beside.getFluidState().getType().isSame(state.getFluidState().getType()) && beside.getFluidState().getAmount() > state.getFluidState().getAmount()
                    && (any || !falling(beside) || !water(level.getBlockState(edge.below())))) {
                feeds |= 1 << side.get2DDataValue();
            }
        }
        return feeds;
    }

    /** A mesh of a chunk is being built: a block in it or its light has changed. */
    static void rebuilt(long chunk) {
        rebuilt.add(chunk);
        if (known.chunks().containsKey(chunk)) {
            FallCurtains.changed(chunk);
        }
    }

    /** Takes over what the threads that build meshes have found. Returns whether a fall has come, gone or changed. */
    static boolean tick(ClientLevel level, int eye) {
        looks++;
        round = looks % ROUNDS;
        if (candidates.isEmpty() && found.isEmpty() && waiting.isEmpty() && known == Known.NONE) {
            rebuilt.clear();
            return false;
        }
        var look = new HashSet<Long>();
        for (var chunk : rebuilt) {
            rebuilt.remove(chunk);
            look.add(chunk);
        }
        for (var chunk : found.keySet()) {
            if (Math.floorMod(chunk.hashCode(), ROUNDS) == round) {
                look.add(chunk);
            }
        }
        boolean news = Math.abs(eye - eyeBefore) >= 4;
        for (var chunk : look) {
            var falls = found.get(chunk);
            if (falls != null) {
                var before = Map.copyOf(falls);
                falls.replaceAll((top, fall) -> measure(level, top, fall));
                falls.values().removeIf(Objects::isNull);
                before.forEach((top, fall) -> {
                    var sunk = falls.containsKey(top) ? null : sunk(level, top, fall);
                    var left = sunk == null ? null : measure(level, sunk, fall);
                    if (left != null) {
                        falls.put(sunk, left);
                    }
                });
                news |= !falls.equals(before);
                if (falls.isEmpty()) {
                    found.remove(chunk);
                }
            }
        }
        if (round == 0 && !waiting.isEmpty()) {
            waiting.keySet().removeIf(top -> !level.hasChunkAt(top));
            waiting.forEach((top, wait) -> {
                if (wait.stopped() && !found.getOrDefault(ChunkPos.asLong(top), Map.of()).containsKey(top)) {
                    candidates.add(top);
                }
            });
        }
        for (var top : candidates) {
            candidates.remove(top);
            var before = found.getOrDefault(ChunkPos.asLong(top), Map.of()).get(top);
            var fall = measure(level, top, before != null ? before : at(top.getX(), top.getZ()));
            if (fall != null) {
                news = true;
                found.computeIfAbsent(ChunkPos.asLong(top), chunk -> new HashMap<>()).put(top, fall);
            } else if (waiting.containsKey(top) && waiting.get(top).stopped()) {
                // There is no water left.
                waiting.remove(top);
            }
        }
        if (!news && !unloaded) {
            return false;
        }
        unloaded = false;
        eyeBefore = eye;
        var next = new HashMap<Long, Water>();
        for (var falls : found.values()) {
            falls.forEach((top, fall) -> next.merge(BlockPos.asLong(top.getX(), 0, top.getZ()), fall, (a, b) -> away(a, eye) <= away(b, eye) ? a : b));
        }
        var before = known.places();
        if (before.equals(next)) {
            return false;
        }
        known = next.isEmpty() ? Known.NONE : Known.of(next);
        changed(before, next);
        changed(next, before);
        return true;
    }

    private static void changed(Map<Long, Water> before, Map<Long, Water> after) {
        before.forEach((key, fall) -> {
            if (!fall.equals(after.get(key))) {
                FallCurtains.changedAround(new ChunkPos(BlockPos.getX(key) >> 4, BlockPos.getZ(key) >> 4));
            }
        });
    }

    /** The mesh of the falls of a chunk is finished, with these of them in it. */
    static void drawn(ClientLevel level, long chunk, List<Water> falls) {
        var here = shown.chunks().getOrDefault(chunk, List.of());
        if (here.isEmpty() && falls.isEmpty()) {
            return;
        }
        var before = places(chunk, here);
        var after = places(chunk, falls);
        if (before.equals(after)) {
            return;
        }
        var places = new HashMap<>(shown.places());
        places.keySet().removeAll(before.keySet());
        places.putAll(after);
        shown = places.isEmpty() ? Known.NONE : Known.of(places);
        invalidate(level, before, after);
        invalidate(level, after, before);
    }

    private static Map<Long, Water> places(long chunk, List<Water> falls) {
        var pos = new ChunkPos(chunk);
        var places = new HashMap<Long, Water>();
        falls.forEach(fall -> places.put(BlockPos.asLong(pos.getBlockX(fall.x()), 0, pos.getBlockZ(fall.z())), fall));
        return places;
    }

    private static int away(Water fall, int eye) {
        return Math.max(0, Math.max(fall.surface() - eye, eye - fall.top()));
    }

    private static void invalidate(ClientLevel level, Map<Long, Water> before, Map<Long, Water> after) {
        var sections = new HashSet<Long>();
        before.forEach((key, fall) -> {
            if (fall.equals(after.get(key))) {
                return;
            }
            int x = BlockPos.getX(key);
            int z = BlockPos.getZ(key);
            for (int y = fall.surface() >> 4; y <= fall.top() + 1 >> 4; y++) {
                sections.add(SectionPos.asLong(x >> 4, y, z >> 4));
            }
        });
        for (long section : sections) {
            level.setSectionDirtyWithNeighbors(SectionPos.x(section), SectionPos.y(section), SectionPos.z(section));
        }
    }

    private static List<Water> in(long chunk) {
        return known.chunks().getOrDefault(chunk, List.of());
    }

    /** Whether {@link #surfaces} has anything to draw in a section. */
    static boolean surfaces(BlockPos origin) {
        for (var fall : shown.chunks().getOrDefault(ChunkPos.asLong(origin.getX() >> 4, origin.getZ() >> 4), List.of())) {
            if (fall.top() >= origin.getY() && fall.surface() < origin.getY() + 16) {
                return true;
            }
        }
        return false;
    }

    private static boolean any() {
        return known != Known.NONE;
    }

    static List<Water> append(long chunk, List<Water> rivers) {
        var here = in(chunk);
        if (here.isEmpty()) {
            return rivers;
        }
        var all = new ArrayList<>(rivers);
        all.addAll(here);
        return all;
    }

    static FallFan.Falls fans() {
        var places = known.places();
        return new FallFan.Falls((x, z) -> places.get(BlockPos.asLong(x, 0, z)));
    }

    /** The colour of the water of a fall. */
    static int color(ClientLevel level, int x, int z, Water fall) {
        var pos = new BlockPos(x, highest(fall), z);
        // Where it runs dry, the uppermost water may just have gone.
        while (!seems(fall) && !water(level.getBlockState(pos)) && pos.getY() > fall.surface()) {
            pos = pos.below();
        }
        if (seems(fall) && !water(level.getBlockState(pos))) {
            for (var side : Direction.Plane.HORIZONTAL) {
                if ((fall.feeds() & 1 << side.get2DDataValue()) != 0) {
                    pos = pos.relative(side);
                    break;
                }
            }
        }
        int color = color((BlockAndTintGetter) level, pos);
        return level.getBlockState(pos).is(HSBlocks.HOT_STREAM.get()) ? color : FastColor.ARGB32.color(0xDF, color);
    }

    static void feet(ClientLevel level, StreamFoot feet, ChunkPos centre, int radius) {
        if (!any()) {
            return;
        }
        var falls = fans();
        for (int x = centre.x - radius; x <= centre.x + radius; x++) {
            for (int z = centre.z - radius; z <= centre.z + radius; z++) {
                for (var fall : in(ChunkPos.asLong(x, z))) {
                    if (coming(fall)) {
                        continue;
                    }
                    feet.add(falls, (x << 4) + fall.x(), (z << 4) + fall.z(), fall.amount(), level);
                }
            }
        }
    }

    static void sound(ClientLevel level, Vec3 eye) {
        if (!any()) {
            return;
        }
        var centre = new ChunkPos(BlockPos.containing(eye));
        for (int cx = centre.x - 1; cx <= centre.x + 1; cx++) {
            for (int cz = centre.z - 1; cz <= centre.z + 1; cz++) {
                for (var fall : in(ChunkPos.asLong(cx, cz))) {
                    if (coming(fall)) {
                        continue;
                    }
                    int x = (cx << 4) + fall.x();
                    int z = (cz << 4) + fall.z();
                    var at = new Vec3(x + .5, Math.clamp(eye.y, fall.surface() + .5, fall.top() + .5), z + .5);
                    if (eye.distanceToSqr(at) < 256) {
                        ChannelEffects.audio.emit(level, at, ChannelEffects.WaterSound.FALL, fall.amount() * .6f, fall.top() - fall.surface(),
                            BlockPos.asLong(x, fall.top(), z));
                    }
                }
            }
        }
    }

    static void unloaded(ChunkPos chunk) {
        // The falls that hang into it from other chunks are measured again as their own turn comes.
        unloaded |= found.remove(chunk.toLong()) != null;
    }

    /** Measures all of them again, as those of ordinary water may have to go. */
    static void lookAgain() {
        rebuilt.addAll(found.keySet());
        waiting.clear();
    }

    static void clear() {
        known = shown = Known.NONE;
        found.clear();
        candidates.clear();
        rebuilt.clear();
        waiting.clear();
    }
}
