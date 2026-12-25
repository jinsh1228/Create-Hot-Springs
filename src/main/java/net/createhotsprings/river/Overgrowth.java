package net.createhotsprings.river;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a chunk that has grown its trees already has sent over the edge into one whose ground is still to be dug: crowns, flowers, pumpkins. The
 * heightmaps of a level count them as its surface, but they are not the ground: whoever digs must neither level it at their height nor lay their
 * blocks down there.
 */
public final class Overgrowth {
    /** How high over water a crown has to hang to be left. */
    public static final int HEADROOM = 2;

    private Overgrowth() { }

    /** Wood and leaves of a tree or of a huge mushroom. */
    private static boolean crown(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.RED_MUSHROOM_BLOCK)
            || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.BEE_NEST);
    }

    /** What stands or hangs about without being ground. A layer of snow tells that the ground is frozen, so it counts as ground. */
    private static boolean plant(BlockState state) {
        return state.getFluidState().isEmpty() && !state.blocksMotion() && !state.is(Blocks.SNOW) || state.is(Blocks.BAMBOO)
            || state.is(Blocks.CACTUS) || state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON);
    }

    /** The height of the highest block of the ground itself in a column, at or below {@code top}. */
    public static int ground(LevelAccessor level, int x, int z, int top) {
        var pos = new BlockPos.MutableBlockPos(x, top, z);
        while (pos.getY() > level.getMinBuildHeight()) {
            var state = level.getBlockState(pos);
            boolean over = state.isAir() || crown(state) || plant(state);
            if (!over && state.is(Blocks.SNOW)) {
                over = crown(level.getBlockState(pos.below()));
            }
            if (!over) {
                break;
            }
            pos.move(Direction.DOWN);
        }
        return pos.getY();
    }

    /**
     * Empties a column from {@code top} down to above {@code downTo}. Crowns higher than {@code over} are left hanging as they grew: cut along the
     * edge of the digging, they would look as if pulled out of shape by it.
     */
    public static void dig(LevelAccessor level, BlockPos column, int top, int downTo, int over) {
        for (int y = top; y > downTo; y--) {
            var pos = column.atY(y);
            var state = level.getBlockState(pos);
            if (state.isAir() || y > over && (crown(state) || state.is(Blocks.SNOW) && crown(level.getBlockState(pos.below())))) {
                continue;
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
