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
 * or past the next leaf. Shut leaves all stand in one plane, the middle of the block, as the windows do. An open leaf leaves that plane for
 * one of two grooves beside it ({@link #REAR}), taken in turns side by side, so it never cuts through its neighbour.
 */
public class SlidingDoorBlock extends DoorBlock {
    public static final MapCodec<SlidingDoorBlock> SLIDING_CODEC = simpleCodec(SlidingDoorBlock::new);
    public static final BooleanProperty REAR = BooleanProperty.create("rear");
    private static final Map<Direction, VoxelShape> SHUT = Shapes16.turned(box(0, 0, 7, 16, 16, 9));
    private static final Map<Direction, VoxelShape> FRONT_OPEN_LEFT = Shapes16.turned(box(0, 0, 5, 2, 16, 7));
    private static final Map<Direction, VoxelShape> FRONT_OPEN_RIGHT = Shapes16.turned(box(14, 0, 5, 16, 16, 7));
    private static final Map<Direction, VoxelShape> REAR_OPEN_LEFT = Shapes16.turned(box(0, 0, 9, 2, 16, 11));
    private static final Map<Direction, VoxelShape> REAR_OPEN_RIGHT = Shapes16.turned(box(14, 0, 9, 16, 16, 11));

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
        if (!state.getValue(OPEN)) {
            return SHUT.get(state.getValue(FACING));
        }
        boolean rear = state.getValue(REAR);
        var shapes = state.getValue(HINGE) == DoorHingeSide.LEFT ? rear ? REAR_OPEN_LEFT : FRONT_OPEN_LEFT
            : rear ? REAR_OPEN_RIGHT : FRONT_OPEN_RIGHT;
        return shapes.get(state.getValue(FACING));
    }
}
