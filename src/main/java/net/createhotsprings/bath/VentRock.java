package net.createhotsprings.bath;

import java.util.LinkedHashMap;

import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** The rock a vent opened in: the block it is drawn as, taken from the blocks round it so that it does not stand out from them. */
public final class VentRock {
    private VentRock() { }

    /** The side the water of a vent comes out of, or null for any other block. */
    @Nullable
    public static Direction mouth(BlockState state) {
        if (state.getBlock() instanceof SpringVentBlock vent) {
            return vent.mouth(state);
        }
        return state.getBlock() instanceof SmallVentBlock ? state.getValue(SmallVentBlock.FACING) : null;
    }

    /**
     * The block most common round the vent. Those that lie in the same face as its mouth count most, then those behind it. Null where it
     * stands free or among blocks that are no rock or soil; it keeps its own sinter there.
     */
    @Nullable
    public static BlockState pick(BlockGetter level, BlockPos pos, Direction mouth) {
        // In the order they are met, so that a draw always falls the same way.
        var found = new LinkedHashMap<BlockState, Integer>();
        var at = new BlockPos.MutableBlockPos();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int ahead = dx * mouth.getStepX() + dy * mouth.getStepY() + dz * mouth.getStepZ();
                    int steps = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                    if (steps == 0 || steps == 3 || ahead > 0) {
                        continue;
                    }
                    var state = level.getBlockState(at.setWithOffset(pos, dx, dy, dz));
                    if (rock(level, at, state)) {
                        found.merge(state, (steps == 1 ? 3 : 1) + (ahead == 0 ? 1 : 0), Integer::sum);
                    }
                }
            }
        }
        BlockState best = null;
        int most = 0;
        for (var entry : found.entrySet()) {
            if (entry.getValue() > most) {
                best = entry.getKey();
                most = entry.getValue();
            }
        }
        return best;
    }

    private static boolean rock(BlockGetter level, BlockPos pos, BlockState state) {
        return !state.isAir() && !state.hasBlockEntity() && state.getRenderShape() == RenderShape.MODEL && state.isSolidRender(level, pos)
            && mouth(state) == null && !state.is(HSBlocks.SPRING_COLUMN.get()) && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES);
    }
}
