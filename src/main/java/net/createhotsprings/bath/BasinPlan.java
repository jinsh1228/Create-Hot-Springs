package net.createhotsprings.bath;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The basin of a cave spring as the world generator dug it: the top water cells and how deep each goes. The chunks round it are decorated
 * later and may grow sculk, dripstone or water into it, so its vent keeps the plan and mends the basin once, when it first ticks. By then
 * every chunk about it stands.
 */
public record BasinPlan(List<BlockPos> columns, int[] depths) {
    /** Blocks over the water kept free of rock. */
    private static final int HEADROOM = 2;

    public BasinPlan {
        columns = List.copyOf(columns);
    }

    /** Clears what grew into the basin and closes the holes in its lining. False while a chunk it reaches into is not loaded. */
    public boolean mend(ServerLevel level) {
        var depth = new java.util.HashMap<Long, Integer>();
        for (int i = 0; i < depths.length; i++) {
            var column = columns.get(i);
            depth.put(BathShape.columnKey(column.getX(), column.getZ()), depths[i]);
            for (var side : Direction.Plane.HORIZONTAL) {
                if (!level.hasChunkAt(column.relative(side))) {
                    return false;
                }
            }
        }
        // The lining first, or the water behind it would run in.
        for (int i = 0; i < depths.length; i++) {
            var column = columns.get(i);
            for (int down = 0; down < depths[i]; down++) {
                for (var side : Direction.Plane.HORIZONTAL) {
                    var beside = column.below(down).relative(side);
                    if (depth.getOrDefault(BathShape.columnKey(beside.getX(), beside.getZ()), 0) <= down) {
                        line(level, beside);
                    }
                }
            }
            line(level, column.below(depths[i]));
        }
        for (int i = 0; i < depths.length; i++) {
            var column = columns.get(i);
            for (int up = HEADROOM; up > -depths[i]; up--) {
                var pos = column.above(up);
                var state = level.getBlockState(pos);
                if (!state.isAir() && !kept(state) && (up <= 0 || !state.getCollisionShape(level, pos).isEmpty())) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        return true;
    }

    private static void line(ServerLevel level, BlockPos pos) {
        if (!BathShape.naturalWall(level, pos) && !kept(level.getBlockState(pos))) {
            level.setBlock(pos, Blocks.DRIPSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** Chests, spawners and other vents are left alone. */
    private static boolean kept(BlockState state) {
        return state.hasBlockEntity() && !BathShape.sculk(state);
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.put("columns", new LongArrayTag(columns.stream().mapToLong(BlockPos::asLong).toArray()));
        tag.putIntArray("depths", depths);
        return tag;
    }

    /** The plan in {@code tag}, or null when it holds none. */
    public static BasinPlan load(CompoundTag tag) {
        var columns = new ArrayList<BlockPos>();
        for (long packed : tag.getLongArray("columns")) {
            columns.add(BlockPos.of(packed));
        }
        int[] depths = tag.getIntArray("depths");
        return columns.isEmpty() || depths.length != columns.size() ? null : new BasinPlan(columns, depths);
    }
}
