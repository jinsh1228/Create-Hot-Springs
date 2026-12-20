package net.createhotsprings.well;

import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pipes.GlassFluidPipeBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The well's casing: Vertical lightning rods or Create pipes stacked straight from the block above bedrock to the block under the wellhead (DESIGN.md 5.1). Water does
 * not flow through it, so it only has to be whole.
 */
public final class WellColumn {
    private WellColumn() {
    }

    /** Why a column does not make a well, or {@link #WHOLE}. */
    public enum Problem {
        WHOLE("whole"),
        /** The wellhead stands straight on bedrock or on something that is not a pipe. */
        NO_PIPE("no_pipe"),
        /** A block in the column is not a Create pipe. */
        NOT_A_PIPE("not_a_pipe"),
        /** A pipe in the column also connects sideways, or lies on its side. */
        BRANCHED("branched"),
        /** The column reaches the bottom of the world without bedrock. */
        NO_BEDROCK("no_bedrock");

        private final String id;

        Problem(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    /** What a check found, and at which height the column broke (the bottom pipe's height when whole). */
    public record Result(Problem problem, int y) {
        public boolean whole() {
            return problem == Problem.WHOLE;
        }
    }

    /** Follows the column down from under a wellhead to bedrock. */
    public static Result check(BlockGetter level, BlockPos wellhead) {
        var cursor = wellhead.mutable();
        int bottom = level.getMinBuildHeight();
        for (int y = wellhead.getY() - 1; y >= bottom; y--) {
            cursor.setY(y);
            var state = level.getBlockState(cursor);
            if (state.is(Blocks.BEDROCK)) {
                return y == wellhead.getY() - 1 ? new Result(Problem.NO_PIPE, y) : new Result(Problem.WHOLE, y + 1);
            }
            var problem = pipe(state);
            if (problem != Problem.WHOLE) {
                return new Result(y == wellhead.getY() - 1 && problem == Problem.NOT_A_PIPE ? Problem.NO_PIPE : problem, y);
            }
        }
        return new Result(Problem.NO_BEDROCK, bottom);
    }

    /**
     * Whether a block is a straight vertical length of Create pipe: a copper pipe or an encased pipe with no sideways connection, or a glass
     * pipe standing upright. Pumps, valves and tanks are not pipes here.
     */
    public static Problem pipe(BlockState state) {
        if (state.is(Blocks.LIGHTNING_ROD)) {
            return state.getValue(net.minecraft.world.level.block.LightningRodBlock.FACING).getAxis() == Direction.Axis.Y
                ? Problem.WHOLE : Problem.BRANCHED;
        }
        return net.createhotsprings.CreateHotSprings.hasCreate() ? CreatePipes.check(state) : Problem.NOT_A_PIPE;
    }

    private static final class CreatePipes {
        static Problem check(BlockState state) {
            var block = state.getBlock();
            if (block instanceof FluidPipeBlock) {
                return sideways(state, PipeBlock.PROPERTY_BY_DIRECTION) ? Problem.BRANCHED : Problem.WHOLE;
            }
            if (block instanceof EncasedPipeBlock) {
                return sideways(state, EncasedPipeBlock.FACING_TO_PROPERTY_MAP) ? Problem.BRANCHED : Problem.WHOLE;
            }
            if (block instanceof GlassFluidPipeBlock) {
                return state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y ? Problem.WHOLE : Problem.BRANCHED;
            }
            return Problem.NOT_A_PIPE;
        }
    }

    private static boolean sideways(BlockState state, java.util.Map<Direction, net.minecraft.world.level.block.state.properties.BooleanProperty> properties) {
        for (var direction : Direction.Plane.HORIZONTAL) {
            var property = properties.get(direction);
            if (property != null && state.hasProperty(property) && state.getValue(property)) {
                return true;
            }
        }
        return false;
    }
}
