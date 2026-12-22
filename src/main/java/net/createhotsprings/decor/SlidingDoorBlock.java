package net.createhotsprings.decor;

import java.util.Map;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A sliding door (障子・襖・格子戸・引き戸). It is a door in every other way, but its leaf slides into the block beside it: into the wall,
 * or past the next leaf. Leaves side by side run in different grooves ({@link #REAR}), so an open one never cuts through its neighbour.
 */
public class SlidingDoorBlock extends DoorBlock {
    public static final MapCodec<SlidingDoorBlock> SLIDING_CODEC = simpleCodec(SlidingDoorBlock::new);
    public static final BooleanProperty REAR = BooleanProperty.create("rear");
    private static final Map<Direction, VoxelShape> FRONT_SHUT = Shapes16.turned(box(0, 0, 6, 16, 16, 8));
    private static final Map<Direction, VoxelShape> REAR_SHUT = Shapes16.turned(box(0, 0, 8, 16, 16, 10));
    private static final Map<Direction, VoxelShape> OPEN_LEFT = Shapes16.turned(box(0, 0, 6, 2, 16, 10));
    private static final Map<Direction, VoxelShape> OPEN_RIGHT = Shapes16.turned(box(14, 0, 6, 16, 16, 10));

    public SlidingDoorBlock(Properties properties) {
        super(BlockSetType.BAMBOO, properties);
        registerDefaultState(defaultBlockState().setValue(REAR, false));
    }

    @Override
    public MapCodec<? extends DoorBlock> codec() {
        return SLIDING_CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(REAR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        var pos = context.getClickedPos();
        if (state == null) {
            return null;
        }
        // The groove is the same in space whichever way the leaf faces, so that rows set from both sides still alternate.
        var facing = state.getValue(FACING);
        boolean turned = facing == Direction.SOUTH || facing == Direction.WEST;
        return state.setValue(REAR, (Math.floorMod(pos.getX() + pos.getZ(), 2) == 1) != turned);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var shapes = state.getValue(OPEN) ? state.getValue(HINGE) == DoorHingeSide.LEFT ? OPEN_LEFT : OPEN_RIGHT
            : state.getValue(REAR) ? REAR_SHUT : FRONT_SHUT;
        return shapes.get(state.getValue(FACING));
    }
}
