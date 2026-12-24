package net.createhotsprings.bath;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * A side vent (小さな湧出口), where a branch of the spring comes up in the wall or the floor of a pool. The pool's own {@link SpringVentBlock}
 * keeps the water and its temperature; this one only shows where more of it wells up, so a pool may have any number of them.
 */
public class SmallVentBlock extends DirectionalBlock {
    public static final MapCodec<SmallVentBlock> CODEC = simpleCodec(SmallVentBlock::new);

    public SmallVentBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** Like a bath spout it faces whoever sets it down; looking down at the floor, it opens upward. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    /** Whether the vent at {@code pos} opens into the water beside or over it. */
    static boolean opens(BlockState state, Direction towardPool) {
        return state.getBlock() instanceof SmallVentBlock && state.getValue(FACING) == towardPool;
    }
}
