package net.createhotsprings.sauna;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;

/**
 * The enclosed air of a sauna, traced from one cell of it. The room is open (leaky) when the air runs out of the loaded chunks or past
 * {@link #MAX_CELLS} cells, which an unroofed or unwalled room does. A ventilation fan in a wall of the room vents its steam, and the stoves
 * and sauna thermometers on its walls are collected on the way. This is run from a stove at an interval, never per player per tick.
 *
 * @param loss how much heat the walls, floor and ceiling let out: the sum of {@link #conductance} over all their faces
 * @param bounds the box around the cells, whose bottom is the floor of the room; null for a room without cells
 */
public record SaunaRoom(Set<BlockPos> cells, boolean leaky, boolean vented, List<BlockPos> stoves, List<BlockPos> thermometers, double loss, AABB bounds) {
    public static final int MAX_CELLS = 400;
    public static final int RADIUS = 8;
    public static final int HEIGHT = 6;
    public static final SaunaRoom NONE = new SaunaRoom(Set.of(), true, false, List.of(), List.of(), 0, null);

    /** What one face of wall lets out: wood and wool hold the heat, stone and metal draw it off, glass and water most of all. */
    public static final double WOOD = 1;
    public static final double EARTH = 1.4;
    public static final double STONE = 1.7;
    public static final double GLASS = 2.5;

    private static boolean air(Level level, BlockPos pos, BlockState state) {
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    public static double conductance(BlockState state) {
        if (state.is(HSBlocks.SAUNA_STOVE.get())) {
            return 0;
        }
        if (!state.getFluidState().isEmpty() || state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)) {
            return GLASS;
        }
        if (state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.WOOL)) {
            return WOOD;
        }
        return state.is(BlockTags.MINEABLE_WITH_PICKAXE) ? STONE : EARTH;
    }

    public static SaunaRoom survey(Level level, BlockPos start) {
        if (!level.hasChunkAt(start) || !air(level, start, level.getBlockState(start))) {
            return NONE;
        }
        var cells = new HashSet<BlockPos>();
        var stoves = new ArrayList<BlockPos>();
        var thermometers = new ArrayList<BlockPos>();
        boolean vented = false;
        boolean leaky = false;
        double loss = 0;
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        cells.add(start);
        trace:
        while (!queue.isEmpty()) {
            var cell = queue.remove();
            for (var direction : Direction.values()) {
                var next = cell.relative(direction);
                if (cells.contains(next)) {
                    continue;
                }
                if (!level.hasChunkAt(next)) {
                    leaky = true;
                    break trace;
                }
                var state = level.getBlockState(next);
                if (air(level, next, state)) {
                    if (cells.size() >= MAX_CELLS || Math.abs(next.getX() - start.getX()) > RADIUS || Math.abs(next.getZ() - start.getZ()) > RADIUS
                        || Math.abs(next.getY() - start.getY()) > HEIGHT) {
                        leaky = true;
                        break trace;
                    }
                    cells.add(next);
                    queue.add(next);
                    continue;
                }
                loss += conductance(state);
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
        if (!leaky) {
            // The back of a stove that stands in the room next door does not heat this one. An open room is not traced to its end.
            stoves.removeIf(stove -> !cells.contains(stove.above()));
        }
        return new SaunaRoom(cells, leaky, vented, stoves, thermometers, loss, box(cells));
    }

    /** Whether {@code entity} is in the air of the room. Whoever stands on a bench has the feet in the
     * cell of the bench, and whoever sits on it even in the floor below. */
    public boolean holds(Entity entity) {
        var feet = entity.blockPosition();
        return cells.contains(feet) || cells.contains(feet.above()) || cells.contains(BlockPos.containing(entity.getEyePosition()));
    }

    private static AABB box(Set<BlockPos> cells) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (var cell : cells) {
            minX = Math.min(minX, cell.getX());
            minY = Math.min(minY, cell.getY());
            minZ = Math.min(minZ, cell.getZ());
            maxX = Math.max(maxX, cell.getX());
            maxY = Math.max(maxY, cell.getY());
            maxZ = Math.max(maxZ, cell.getZ());
        }
        return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }
}
