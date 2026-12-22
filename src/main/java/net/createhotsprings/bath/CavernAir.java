package net.createhotsprings.bath;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The air over a cave spring. Vapour spreads from the water through the cave until the open sky lets it go, so what counts is how much of the
 * air's edge is sky. Passages leading further into the rock hold their vapour and do not count as openings.
 *
 * @param cells   air the vapour reaches, with its steps from the water
 * @param ceiling height of the highest of those cells
 * @param closed  1 for a cave with no opening in reach, 0 for a pool under the sky
 */
public record CavernAir(Long2ByteMap cells, int ceiling, float closed) {
    public static final CavernAir NONE = new CavernAir(new Long2ByteOpenHashMap(), 0, 0);
    /** Blocks from the first cell, sideways, that are looked at. */
    public static final int REACH = 28;
    public static final int HEIGHT = 30;
    public static final int MAX_CELLS = 20000;

    private static boolean air(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.isAir() || state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    /** Follows the air from every {@code water} column whose cell above is free. */
    public static CavernAir survey(Level level, Iterable<BlockPos> water) {
        var cells = new Long2ByteOpenHashMap();
        var footprint = new LongOpenHashSet();
        var queue = new LongArrayFIFOQueue();
        BlockPos first = null;
        for (var column : water) {
            var start = column.above();
            if (level.hasChunkAt(start) && air(level, start)) {
                first = first == null ? start : first;
                if (Math.abs(start.getX() - first.getX()) <= REACH && Math.abs(start.getZ() - first.getZ()) <= REACH) {
                    cells.put(start.asLong(), (byte) 0);
                    queue.enqueue(start.asLong());
                }
            }
        }
        if (first == null) {
            return NONE;
        }
        int ceiling = first.getY();
        int open = 0;
        var next = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty()) {
            long key = queue.dequeueLong();
            int x = BlockPos.getX(key);
            int y = BlockPos.getY(key);
            int z = BlockPos.getZ(key);
            byte steps = cells.get(key);
            ceiling = Math.max(ceiling, y);
            footprint.add(BlockPos.asLong(x, 0, z));
            if (y >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)) {
                open++;
                continue; // the vapour is gone from here
            }
            if (cells.size() >= MAX_CELLS) {
                continue;
            }
            for (var side : Direction.values()) {
                next.set(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ());
                if (Math.abs(next.getX() - first.getX()) > REACH || Math.abs(next.getZ() - first.getZ()) > REACH
                    || next.getY() < first.getY() - 1 || next.getY() > first.getY() + HEIGHT || cells.containsKey(next.asLong())
                    || !level.hasChunkAt(next) || !air(level, next)) {
                    continue;
                }
                cells.put(next.asLong(), (byte) Math.min(120, steps + 1));
                queue.enqueue(next.asLong());
            }
        }
        return new CavernAir(cells, ceiling, Mth.clamp(1 - 1.6f * open / footprint.size(), 0, 1));
    }

    /** How thick the vapour becomes over water of this temperature. */
    public float saturation(double celsius) {
        float heat = Mth.clamp((float) (celsius - 25) / 45, 0, 1);
        return heat == 0 || closed < .1f ? 0 : (.35f + .65f * heat) * closed;
    }

    /** The share of the vapour found in a cell: whole over the water, thinning along the passages. */
    public float share(BlockPos pos) {
        byte steps = cells.getOrDefault(pos.asLong(), (byte) -1);
        return steps < 0 ? 0 : Mth.clamp(1.2f - steps / 34f, 0, 1);
    }
}
