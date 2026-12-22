package net.createhotsprings.town;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Clears up what is left hanging where a town cut into the trees round it: branches leaves and mushroom caps without a trunk go. A tree may reach over the edge of its chunk, so the edge is looked at again once every chunk round it is there. Never asks for
 * a chunk that is not loaded. The town's own trees are of wood blocks, not logs, and are left alone.
 */
public final class TownTrees {
    private static final int LARGEST = 400;
    /** Steps from a log at which leaves wither. */
    private static final int REACH = LeavesBlock.DECAY_DISTANCE;
    /** Town chunks whose edges wait for a neighbour. Only used on the server thread. */
    private static final Map<ServerLevel, Set<Long>> WAITING = new WeakHashMap<>();

    private TownTrees() { }

    /** A new chunk is loaded: look at the town chunks beside it, after the event. */
    static void arrived(ServerLevel level, ChunkPos chunk) {
        var waiting = WAITING.get(level);
        if (waiting == null || waiting.isEmpty()) {
            return;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                var near = new ChunkPos(chunk.x + dx, chunk.z + dz);
                if (waiting.contains(near.toLong())) {
                    var server = level.getServer();
                    server.tell(new TickTask(server.getTickCount(), () -> edges(level, near)));
                }
            }
        }
    }

    /** @param cut the blocks of trees already taken from the chunk */
    static void tidy(ServerLevel level, ChunkPos chunk, List<BlockPos> cut) {
        release(level, cut);
        WAITING.computeIfAbsent(level, key -> new HashSet<>()).add(chunk.toLong());
        edges(level, chunk);
    }

    /** Take away what hung on the given blocks alone. */
    public static void release(ServerLevel level, List<BlockPos> cut) {
        var seen = new HashSet<BlockPos>();
        var gone = new ArrayList<>(cut);
        for (var pos : cut) {
            for (var near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                fell(level, near, seen, gone);
            }
        }
        strip(level, gone, seen);
    }

    private static void edges(ServerLevel level, ChunkPos chunk) {
        var waiting = WAITING.get(level);
        if (waiting == null || !waiting.contains(chunk.toLong())) {
            return;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (level.getChunkSource().getChunkNow(chunk.x + dx, chunk.z + dz) == null) {
                    return;
                }
            }
        }
        waiting.remove(chunk.toLong());
        var seen = new HashSet<BlockPos>();
        var gone = new ArrayList<BlockPos>();
        var pos = new BlockPos.MutableBlockPos();
        for (int x = -1; x <= 16; x++) {
            for (int z = -1; z <= 16; z++) {
                if (x > 0 && x < 15 && z > 0 && z < 15) {
                    continue;
                }
                int wx = chunk.getMinBlockX() + x;
                int wz = chunk.getMinBlockZ() + z;
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, wx, wz) - 12;
                for (int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz); y > ground; y--) {
                    var state = level.getBlockState(pos.set(wx, y, wz));
                    if (state.is(BlockTags.LEAVES)) {
                        gone.add(pos.immutable());
                    } else {
                        fell(level, pos, seen, gone);
                    }
                }
            }
        }
        strip(level, gone, seen);
    }

    private static boolean timber(BlockState state) {
        return state.is(BlockTags.OVERWORLD_NATURAL_LOGS) || state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.RED_MUSHROOM_BLOCK)
            || state.is(Blocks.BROWN_MUSHROOM_BLOCK);
    }

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    /** Take away the piece of a tree at {@code start} if nothing holds it up. What reaches into a missing chunk is left for later. */
    private static void fell(ServerLevel level, BlockPos start, Set<BlockPos> seen, List<BlockPos> gone) {
        if (seen.contains(start) || !loaded(level, start) || !timber(level.getBlockState(start))) {
            return;
        }
        var piece = new ArrayList<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        boolean held = false;
        var first = start.immutable();
        seen.add(first);
        queue.add(first);
        while (!queue.isEmpty()) {
            var pos = queue.poll();
            piece.add(pos);
            var below = level.getBlockState(pos.below());
            held |= !timber(below) && !below.is(BlockTags.LEAVES) && !below.canBeReplaced();
            for (var near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (seen.contains(near)) {
                    continue;
                }
                if (!loaded(level, near)) {
                    held = true;
                } else if (timber(level.getBlockState(near))) {
                    var next = near.immutable();
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        if (held || piece.size() > LARGEST) {
            return;
        }
        for (var pos : piece) {
            clear(level, pos);
            gone.add(pos);
        }
    }

    private static boolean leaves(BlockState state) {
        return state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT);
    }

    /**
     * Take the leaves near the given places that no trunk holds any more, as they would wither within minutes. A leaf lives within six steps
     * from leaf to leaf of a log. Branches met on the way that nothing holds go too.
     */
    private static void strip(ServerLevel level, List<BlockPos> gone, Set<BlockPos> seen) {
        var steps = new HashMap<BlockPos, Integer>();
        var held = new ArrayDeque<BlockPos>();
        var far = new HashMap<BlockPos, Integer>();
        var queue = new ArrayDeque<BlockPos>();
        // The list grows while branches fall.
        for (int i = 0; i < gone.size() || !queue.isEmpty();) {
            if (queue.isEmpty()) {
                var start = gone.get(i++);
                if (steps.putIfAbsent(start, 0) == null || steps.get(start) > 0) {
                    steps.put(start, 0);
                    queue.add(start);
                }
                continue;
            }
            var pos = queue.poll();
            int step = steps.get(pos);
            for (var side : Direction.values()) {
                var next = pos.relative(side);
                if (steps.getOrDefault(next, Integer.MAX_VALUE) <= step + 1) {
                    continue;
                }
                if (!loaded(level, next)) {
                    if (far.putIfAbsent(next, 0) == null) {
                        held.add(next);
                    }
                    continue;
                }
                var state = level.getBlockState(next);
                if (timber(state) && step < REACH) {
                    fell(level, next, seen, gone);
                    state = level.getBlockState(next);
                }
                if (state.is(BlockTags.LOGS)) {
                    if (far.putIfAbsent(next, 0) == null) {
                        held.add(next);
                    }
                } else if (state.is(BlockTags.LEAVES) && step < 2 * REACH) {
                    steps.put(next, step + 1);
                    queue.add(next);
                }
            }
        }
        while (!held.isEmpty()) {
            var pos = held.poll();
            int distance = far.get(pos);
            if (distance == REACH - 1) {
                continue;
            }
            for (var side : Direction.values()) {
                var next = pos.relative(side);
                if (steps.containsKey(next) && !far.containsKey(next) && level.getBlockState(next).is(BlockTags.LEAVES)) {
                    far.put(next, distance + 1);
                    held.add(next);
                }
            }
        }
        for (var entry : steps.entrySet()) {
            var pos = entry.getKey();
            if (entry.getValue() <= REACH && !far.containsKey(pos) && leaves(level.getBlockState(pos))) {
                clear(level, pos);
            }
        }
        for (var pos : gone) {
            if (level.getBlockState(pos).isAir()) {
                clear(level, pos);
            }
        }
    }

    private static boolean lying(BlockState state) {
        return state.is(Blocks.SNOW) || state.getBlock() instanceof BushBlock || state.getBlock() instanceof CarpetBlock;
    }

    /** Clear a cell with the snow, moss or plants on it and the vines that hung from it. */
    private static void clear(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        for (var top = pos.above(); lying(level.getBlockState(top)); top = top.above()) {
            level.setBlock(top, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        for (var side : Direction.values()) {
            var vine = pos.relative(side);
            while (side != Direction.UP && loaded(level, vine) && level.getBlockState(vine).is(Blocks.VINE)) {
                level.setBlock(vine, Blocks.AIR.defaultBlockState(), 2 | 16);
                vine = vine.below();
            }
        }
    }
}
