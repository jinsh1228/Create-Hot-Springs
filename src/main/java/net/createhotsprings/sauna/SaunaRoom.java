package net.createhotsprings.sauna;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/**
 * The enclosed air of a sauna, traced from one cell of it. The room is open (leaky) when the air runs out of the loaded chunks or past
 * {@link #MAX_CELLS} cells, which an unroofed or unwalled room does. A ventilation fan in a wall of the room vents its steam, and the stoves
 * and sauna thermometers on its walls are collected on the way. This is run from a stove at an interval, never per player per tick.
 */
public record SaunaRoom(Set<BlockPos> cells, boolean leaky, boolean vented, List<BlockPos> stoves, List<BlockPos> thermometers) {
    public static final int MAX_CELLS = 400;
    public static final int RADIUS = 8;
    public static final int HEIGHT = 6;

    private static boolean air(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    public static SaunaRoom survey(Level level, BlockPos start) {
        var cells = new HashSet<BlockPos>();
        var stoves = new ArrayList<BlockPos>();
        var thermometers = new ArrayList<BlockPos>();
        boolean vented = false;
        if (!level.hasChunkAt(start) || !air(level, start)) {
            return new SaunaRoom(cells, true, false, stoves, thermometers);
        }
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        cells.add(start);
        while (!queue.isEmpty()) {
            var cell = queue.remove();
            for (var direction : Direction.values()) {
                var next = cell.relative(direction);
                if (cells.contains(next)) {
                    continue;
                }
                if (!level.hasChunkAt(next)) {
                    return new SaunaRoom(cells, true, vented, stoves, thermometers);
                }
                if (air(level, next)) {
                    if (cells.size() >= MAX_CELLS || Math.abs(next.getX() - start.getX()) > RADIUS || Math.abs(next.getZ() - start.getZ()) > RADIUS
                        || Math.abs(next.getY() - start.getY()) > HEIGHT) {
                        return new SaunaRoom(cells, true, vented, stoves, thermometers);
                    }
                    cells.add(next);
                    queue.add(next);
                    continue;
                }
                var state = level.getBlockState(next);
                if (state.is(HSBlocks.VENTILATION_FAN.get())) {
                    vented = true;
                } else if (state.is(HSBlocks.SAUNA_STOVE.get()) && !stoves.contains(next)) {
                    stoves.add(next);
                } else if (state.is(HSBlocks.SAUNA_THERMOMETER.get()) && direction.getAxis().isHorizontal()
                    && state.getValue(HorizontalDirectionalBlock.FACING) == direction.getOpposite() && !thermometers.contains(next)) {
                    thermometers.add(next);
                }
            }
        }
        return new SaunaRoom(cells, false, vented, stoves, thermometers);
    }
}
