package net.createhotsprings.decor;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * Half of a tatami mat (畳), one block square. {@code FACING} is the side of its folded end; the straw runs on over the opposite side. Laid next
 * to the open side of another half it turns by itself to complete a mat of one block by two.
 */
public class TatamiBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<TatamiBlock> CODEC = simpleCodec(TatamiBlock::new);

    public TatamiBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var facing = context.getHorizontalDirection().getOpposite();
        if (!context.isSecondaryUseActive()) {
            facing = completing(context.getLevel(), context.getClickedPos(), facing);
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    /** The way a half at {@code pos} must lie to complete a neighbour's mat, or {@code otherwise} if none is waiting for it. */
    public static Direction completing(Level level, BlockPos pos, Direction otherwise) {
        for (var side : Direction.Plane.HORIZONTAL) {
            var other = level.getBlockState(pos.relative(side));
            if (other.getBlock() instanceof TatamiBlock && other.getValue(FACING) == side) {
                return side.getOpposite();
            }
        }
        return otherwise;
    }
}
