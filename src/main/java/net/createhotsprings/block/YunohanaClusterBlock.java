package net.createhotsprings.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A cluster of yunohana crystals (湯の花の塊) growing out of a face of a block, like amethyst: four growth stages (0 the bud, 3 the full
 * cluster), pointing away from the block it sits on. {@link YunohanaBlock} grows them. It does not grow by itself.
 */
public class YunohanaClusterBlock extends Block implements SimpleWaterloggedBlock {
    public static final MapCodec<YunohanaClusterBlock> CODEC = simpleCodec(YunohanaClusterBlock::new);
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final int MAX_AGE = 3;
    /** Height of the cluster in sixteenths of a block, by age. */
    private static final int[] HEIGHT = {3, 4, 5, 7};
    /** Inset of the cluster from the sides of the block, in sixteenths, by age. */
    private static final int[] INSET = {4, 3, 3, 3};

    private final VoxelShape[][] shapes = new VoxelShape[MAX_AGE + 1][6];

    public YunohanaClusterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AGE, MAX_AGE).setValue(FACING, Direction.UP).setValue(WATERLOGGED, false));
        for (int age = 0; age <= MAX_AGE; age++) {
            int h = HEIGHT[age];
            int i = INSET[age];
            shapes[age][Direction.UP.ordinal()] = Block.box(i, 0, i, 16 - i, h, 16 - i);
            shapes[age][Direction.DOWN.ordinal()] = Block.box(i, 16 - h, i, 16 - i, 16, 16 - i);
            shapes[age][Direction.NORTH.ordinal()] = Block.box(i, i, 16 - h, 16 - i, 16 - i, 16);
            shapes[age][Direction.SOUTH.ordinal()] = Block.box(i, i, 0, 16 - i, 16 - i, h);
            shapes[age][Direction.EAST.ordinal()] = Block.box(0, i, i, h, 16 - i, 16 - i);
            shapes[age][Direction.WEST.ordinal()] = Block.box(16 - h, i, i, 16, 16 - i, 16 - i);
        }
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[state.getValue(AGE)][state.getValue(FACING).ordinal()];
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var face = state.getValue(FACING);
        return level.getBlockState(pos.relative(face.getOpposite())).isFaceSturdy(level, pos.relative(face.getOpposite()), face);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)
            ? Blocks.AIR.defaultBlockState() : super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var fluid = context.getLevel().getFluidState(context.getClickedPos());
        return defaultBlockState().setValue(WATERLOGGED, fluid.getType() == Fluids.WATER).setValue(FACING, context.getClickedFace());
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE, FACING, WATERLOGGED);
    }
}
