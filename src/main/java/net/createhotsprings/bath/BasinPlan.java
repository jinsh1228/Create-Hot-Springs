package net.createhotsprings.bath;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The basin of a natural pool as the world generator dug it: the top water cells and how deep each goes. The chunks round it are decorated
 * later, and caves, ore, springs, trees or houses may break its lining or grow into it, so its vent keeps the plan and mends the basin when it
 * first ticks. By then every chunk about it stands.
 *
 * @param lining what closes the holes
 */
public record BasinPlan(List<BlockPos> columns, int[] depths, BlockState lining) {
    /** Blocks over the water kept free of rock. */
    private static final int HEADROOM = 2;

    public BasinPlan {
        columns = List.copyOf(columns);
    }

    public BasinPlan(List<BlockPos> columns, int[] depths) {
        this(columns, depths, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
    }

    /** The plan of a pool given by all of its water cells, whose top layer lies at a height. */
    public static BasinPlan of(Collection<BlockPos> cells, int top, Block lining) {
        var columns = new ArrayList<BlockPos>();
        var water = new HashSet<>(cells);
        for (var cell : cells) {
            if (cell.getY() == top) {
                columns.add(cell.immutable());
            }
        }
        int[] depths = new int[columns.size()];
        for (int i = 0; i < depths.length; i++) {
            do {
                depths[i]++;
            } while (water.contains(columns.get(i).below(depths[i])));
        }
        return new BasinPlan(columns, depths, lining.defaultBlockState());
    }

    /** Hands the plan to the vent that was just placed. */
    public void keep(LevelAccessor level, BlockPos vent) {
        if (level.getBlockEntity(vent) instanceof BathSpoutBlockEntity spout) {
            spout.plan(this);
        }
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
                if (cave() ? kept(state) : ours(state)) {
                    continue;
                }
                if (state.hasBlockEntity() && !cave() && up <= 0) {
                    level.destroyBlock(pos, true);
                } else if (!state.isAir() && (up <= 0 || !state.getCollisionShape(level, pos).isEmpty())) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        return true;
    }

    private void line(ServerLevel level, BlockPos pos) {
        if (!BathShape.naturalWall(level, pos) && !kept(level.getBlockState(pos))) {
            level.setBlock(pos, lining, Block.UPDATE_ALL);
        }
    }

    /** Whether this is the basin of a cave, which may meet the chests and spawners of what was there before it. The others are dug in the open. */
    public boolean cave() {
        return lining.is(Blocks.DRIPSTONE_BLOCK);
    }

    /** Whether somebody has built in the basin, as in a hollow of an older world that never held water. */
    public boolean settled(ServerLevel level) {
        for (int i = 0; i < depths.length; i++) {
            for (int down = 0; down < depths[i]; down++) {
                var state = level.getBlockState(columns.get(i).below(down));
                if (!ours(state) && (state.hasBlockEntity() || state.is(BlockTags.PLANKS) || state.is(BlockTags.DOORS) || state.is(BlockTags.BEDS)
                        || state.is(BlockTags.STAIRS) || state.is(BlockTags.SLABS) || state.is(BlockTags.RAILS) || state.is(BlockTags.WOOL))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The vents, gates and troughs of the springs themselves. */
    private static boolean ours(BlockState state) {
        return state.hasBlockEntity() && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(CreateHotSprings.MOD_ID);
    }

    /** Chests, spawners and other vents are left alone. */
    private static boolean kept(BlockState state) {
        return state.hasBlockEntity() && !BathShape.sculk(state);
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.put("columns", new LongArrayTag(columns.stream().mapToLong(BlockPos::asLong).toArray()));
        tag.putIntArray("depths", depths);
        tag.put("lining", NbtUtils.writeBlockState(lining));
        return tag;
    }

    /** The plan in {@code tag}, or null when it holds none. */
    public static BasinPlan load(CompoundTag tag) {
        var columns = new ArrayList<BlockPos>();
        for (long packed : tag.getLongArray("columns")) {
            columns.add(BlockPos.of(packed));
        }
        int[] depths = tag.getIntArray("depths");
        return columns.isEmpty() || depths.length != columns.size() ? null : tag.contains("lining")
            ? new BasinPlan(columns, depths, NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("lining"))) : new BasinPlan(columns, depths);
    }
}
