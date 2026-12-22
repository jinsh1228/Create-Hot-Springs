package net.createhotsprings.well;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.river.StreamChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The stone head of an artesian well (自噴井戸). Over the well the world generator made, hot water wells up through it and runs over its brim
 * without end; the record of that water stays with the chunk. Set down anywhere else it is a dry piece of masonry.
 */
public class ArtesianWellBlock extends Block {
    public static final BooleanProperty FLOWING = BooleanProperty.create("flowing");
    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 14, 15);

    public ArtesianWellBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FLOWING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FLOWING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FLOWING, wells(context.getLevel(), context.getClickedPos()));
    }

    /** Whether the well's water comes up at this very place. */
    public static boolean wells(Level level, BlockPos pos) {
        return StreamChunk.at(level, pos).flatMap(water -> water.column(pos.getX(), pos.getZ()))
            .filter(column -> column.floor() == pos.getY() - 1 && column.top() == pos.getY()).isPresent();
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(FLOWING) ? HSFluids.HOT_SPRING_WATER.flowing().get().getFlowing(8, false) : Fluids.EMPTY.defaultFluidState();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState beside, Direction side) {
        return false;
    }

    /** The water does not stop with the head gone: it goes on welling up out of the hole. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state, level, pos, next, moving);
        if (!level.isClientSide && state.getValue(FLOWING) && next.isAir() && wells(level, pos)) {
            StreamChunk.at(level, pos).flatMap(water -> water.column(pos.getX(), pos.getZ())).flatMap(column -> column.state(pos.getY()))
                .ifPresent(water -> level.setBlockAndUpdate(pos, water));
        }
    }
}
