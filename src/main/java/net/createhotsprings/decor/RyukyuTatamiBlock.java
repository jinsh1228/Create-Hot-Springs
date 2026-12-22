package net.createhotsprings.decor;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** A borderless half mat (琉球畳). Neighbours lie crosswise to each other, which gives the floor its chequered sheen; sneak to lay one the other way. */
public class RyukyuTatamiBlock extends Block {
    public static final BooleanProperty CROSSWISE = BooleanProperty.create("crosswise");

    public RyukyuTatamiBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CROSSWISE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CROSSWISE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var pos = context.getClickedPos();
        boolean odd = Math.floorMod(pos.getX() + pos.getZ(), 2) == 1;
        return defaultBlockState().setValue(CROSSWISE, odd != context.isSecondaryUseActive());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90 ? state.cycle(CROSSWISE) : state;
    }
}
