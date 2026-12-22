package net.createhotsprings.bath;

import net.minecraft.world.level.block.state.BlockState;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;

/** Trace the upper air layer first. A low doorway does not empty a pocket of warm air. */
public final class SteamRoom {
    private static final SteamRoom OPEN = new SteamRoom(new LongOpenHashSet(0), 0);
    private static final Direction[] AROUND = Direction.values();

    private final LongOpenHashSet lookup;
    private final long[] cells;
    private final int ceiling;

    private SteamRoom(LongOpenHashSet lookup, int ceiling) {
        this.lookup = lookup;
        this.cells = lookup.toLongArray();
        this.ceiling = ceiling;
    }

    /** The air of the room, as packed positions. Empty when the vapour gets away. */
    public long[] cells() {
        return cells;
    }

    public int ceiling() {
        return ceiling;
    }

    public boolean contains(BlockPos pos) {
        return lookup.contains(pos.asLong());
    }

    private static boolean air(Level level, BlockPos pos) {
        return air(level, pos, level.getBlockState(pos));
    }

    private static boolean air(Level level, BlockPos pos, BlockState state) {
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    public static SteamRoom survey(Level level, BlockPos start) {
        if (!level.hasChunkAt(start) || !air(level, start)) {
            return OPEN;
        }
        var top = start;
        while (air(level, top.above())) {
            top = top.above();
            if (top.getY() - start.getY() >= 16) {
                return OPEN;
            }
        }
        var seen = new LongOpenHashSet();
        var walls = new LongOpenHashSet();
        var queue = new LongArrayList();
        queue.add(top.asLong());
        seen.add(top.asLong());
        int ceiling = top.getY();
        var next = new BlockPos.MutableBlockPos();
        for (int head = 0; head < queue.size(); head++) {
            long cell = queue.getLong(head);
            int y = BlockPos.getY(cell);
            for (var direction : AROUND) {
                next.set(cell).move(direction);
                if (next.getY() < start.getY() || seen.contains(next.asLong()) || walls.contains(next.asLong())) {
                    continue;
                }
                if (!level.hasChunkAt(next)) {
                    return OPEN;
                }
                var state = level.getBlockState(next);
                if (state.is(HSBlocks.VENTILATION_FAN.get()) && state.getValue(DirectionalBlock.FACING) == direction.getOpposite()
                        && y >= top.getY() - 1 && direction != Direction.DOWN) {
                    return OPEN;
                }
                if (!air(level, next, state)) {
                    if (!state.is(HSBlocks.VENTILATION_FAN.get())) {
                        walls.add(next.asLong());
                    }
                    continue;
                }
                // Below the upper two layers, descend only inside the traced footprint.
                if (next.getY() < top.getY() - 1 && direction != Direction.DOWN) {
                    continue;
                }
                if (seen.size() >= 4096 || next.getY() - start.getY() >= 16
                        || Math.abs(next.getX() - start.getX()) > 32 || Math.abs(next.getZ() - start.getZ()) > 32) {
                    return OPEN;
                }
                ceiling = Math.max(ceiling, next.getY());
                seen.add(next.asLong());
                queue.add(next.asLong());
            }
        }
        return new SteamRoom(seen, ceiling);
    }

    public static float advance(float density, double celsius, boolean vented) {
        float heat = Mth.clamp((float) (celsius - 25) / 30, 0, 1);
        if (vented || heat == 0) {
            return Math.max(0, density - (vented ? .1f : .035f));
        }
        return Mth.approach(density, .45f + .55f * heat, .045f * heat);
    }
}
