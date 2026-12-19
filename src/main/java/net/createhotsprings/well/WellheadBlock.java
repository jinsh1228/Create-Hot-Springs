package net.createhotsprings.well;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The wellhead: stands on top of the column of Create pipes that reaches bedrock, and lets the spring's water out of its sides to a pump.
 */
public class WellheadBlock extends BaseEntityBlock {
    public static final MapCodec<WellheadBlock> CODEC = simpleCodec(WellheadBlock::new);
    /** A flange at the bottom, a body, a cap and an outlet on each side that a pipe meets at the block's edge. */
    private static final VoxelShape SHAPE = Shapes.or(
        box(2, 0, 2, 14, 3, 14),
        box(4, 3, 4, 12, 13, 12),
        box(3, 13, 3, 13, 16, 13),
        box(5, 5, 0, 11, 11, 16),
        box(0, 5, 5, 16, 11, 11));

    public WellheadBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WellheadBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, HSBlockEntities.WELLHEAD.get(), (tickLevel, pos, tickState, wellhead) -> wellhead.serverTick());
    }

    /** A pipe below changing its connections reaches the wellhead as a shape update, not a neighbour update. */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.DOWN && level.getBlockEntity(pos) instanceof WellheadBlockEntity wellhead) {
            wellhead.requestCheck();
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos, boolean moving) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, moving);
        if (neighborPos.equals(pos.below()) && level.getBlockEntity(pos) instanceof WellheadBlockEntity wellhead) {
            wellhead.requestCheck();
        }
    }
}
