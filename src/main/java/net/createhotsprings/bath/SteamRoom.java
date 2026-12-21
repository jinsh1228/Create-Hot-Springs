package net.createhotsprings.bath;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;

/** Trace the upper air layer first. A low doorway does not empty a pocket of warm air. */
public record SteamRoom(List<BlockPos> cells, int ceiling) {
    private static final SteamRoom OPEN = new SteamRoom(List.of(), 0);

    private static boolean air(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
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
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(top);
        seen.add(top);
        int ceiling = top.getY();
        while (!queue.isEmpty()) {
            var cell = queue.remove();
            for (var direction : Direction.values()) {
                var next = cell.relative(direction);
                if (next.getY() < start.getY() || seen.contains(next)) {
                    continue;
                }
                if (!level.hasChunkAt(next)) {
                    return OPEN;
                }
                var state = level.getBlockState(next);
                if (state.is(HSBlocks.VENTILATION_FAN.get()) && state.getValue(DirectionalBlock.FACING) == direction.getOpposite()
                        && cell.getY() >= top.getY() - 1 && direction != Direction.DOWN) {
                    return OPEN;
                }
                if (!air(level, next)) {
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
                seen.add(next);
                queue.add(next);
            }
        }
        return new SteamRoom(List.copyOf(seen), ceiling);
    }

    public static float advance(float density, double celsius, boolean vented) {
        float heat = Mth.clamp((float) (celsius - 25) / 30, 0, 1);
        if (vented || heat == 0) {
            return Math.max(0, density - (vented ? .1f : .035f));
        }
        return Mth.approach(density, .45f + .55f * heat, .045f * heat);
    }
}
