package net.createhotsprings.town;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;

/** A noren two blocks high. The pole is in the upper block, and both blocks swing and break together. */
public class LongNorenBlock extends NorenBlock {
    public static final MapCodec<LongNorenBlock> CODEC = simpleCodec(LongNorenBlock::new);
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    public LongNorenBlock(Properties properties) {
        super(properties.pushReaction(PushReaction.DESTROY));
        registerDefaultState(defaultBlockState().setValue(HALF, DoubleBlockHalf.UPPER));
    }

    @Override
    protected MapCodec<? extends NorenBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HALF);
    }

    private static BlockPos other(BlockPos pos, BlockState state) {
        return pos.relative(state.getValue(HALF).getDirectionToOther());
    }

    /** It hangs down from the block it is put in, or, where there is no room below, stands up from it. Beside another one it hangs level with it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = super.getStateForPlacement(context);
        var first = DoubleBlockHalf.UPPER;
        for (var side : new Direction[] {state.getValue(FACING).getClockWise(), state.getValue(FACING).getCounterClockWise()}) {
            var beside = level.getBlockState(pos.relative(side));
            if (beside.is(this) && beside.getValue(FACING) == state.getValue(FACING)) {
                first = beside.getValue(HALF);
                break;
            }
        }
        for (var half : new DoubleBlockHalf[] {first, first.getOtherHalf()}) {
            var hung = state.setValue(HALF, half);
            var other = other(pos, hung);
            if (!level.isOutsideBuildHeight(other) && level.getWorldBorder().isWithinBounds(other) && level.getBlockState(other).canBeReplaced(context)) {
                return hung;
            }
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        level.setBlock(other(pos, state), state.setValue(PART, Part.WHOLE).setValue(HALF, state.getValue(HALF).getOtherHalf()), UPDATE_ALL);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState beside, LevelAccessor level, BlockPos pos, BlockPos besidePos) {
        if (side == state.getValue(HALF).getDirectionToOther()
                && !(beside.is(this) && beside.getValue(HALF) != state.getValue(HALF) && beside.getValue(FACING) == state.getValue(FACING))) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, side, beside, level, pos, besidePos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // The lower half holds the drop, which nobody gets in creative mode.
        if (!level.isClientSide && player.isCreative() && state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            var below = level.getBlockState(pos.below());
            if (below.is(this) && below.getValue(HALF) == DoubleBlockHalf.LOWER) {
                level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected boolean joins(BlockState state, BlockState other) {
        return super.joins(state, other) && other.getValue(HALF) == state.getValue(HALF);
    }

    @Override
    protected void swing(Level level, BlockPos pos, BlockState state, Swing swing) {
        super.swing(level, pos, state, swing);
        var other = other(pos, state);
        var half = level.getBlockState(other);
        if (half.is(this) && half.getValue(SWING) != swing) {
            super.swing(level, other, half, swing);
        }
    }
}
