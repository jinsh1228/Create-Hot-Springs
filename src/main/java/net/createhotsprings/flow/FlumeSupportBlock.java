package net.createhotsprings.flow;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class FlumeSupportBlock extends Block {
    public static final MapCodec<FlumeSupportBlock> CODEC = simpleCodec(FlumeSupportBlock::new);
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    public enum Part implements StringRepresentable {
        SINGLE("single"),
        BASE("base"),
        MIDDLE("middle"),
        TOP("top");

        private final String name;

        Part(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    private static final VoxelShape SINGLE_SHAPE = trestle(true, true);
    private static final VoxelShape BASE_SHAPE = trestle(true, false);
    private static final VoxelShape MIDDLE_SHAPE = trestle(false, false);
    private static final VoxelShape TOP_SHAPE = trestle(false, true);

    public FlumeSupportBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.SINGLE));
    }

    @Override
    protected MapCodec<FlumeSupportBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    private BlockState connected(BlockState state, BlockGetter level, BlockPos pos) {
        boolean below = level.getBlockState(pos.below()).is(this);
        boolean above = level.getBlockState(pos.above()).is(this);
        Part part = below ? (above ? Part.MIDDLE : Part.TOP) : (above ? Part.BASE : Part.SINGLE);
        return state.setValue(PART, part);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return connected(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!oldState.is(this)) {
            BlockState connected = connected(state, level, pos);
            if (connected != state) {
                level.setBlock(pos, connected, UPDATE_ALL);
            }
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
        LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (side.getAxis().isVertical()) {
            return connected(state, level, pos);
        }
        return state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(PART)) {
            case SINGLE -> SINGLE_SHAPE;
            case BASE -> BASE_SHAPE;
            case MIDDLE -> MIDDLE_SHAPE;
            case TOP -> TOP_SHAPE;
        };
    }

    private static VoxelShape trestle(boolean footing, boolean cap) {
        VoxelShape shape = Shapes.empty();
        int bottom = footing ? 3 : 0;
        int top = cap ? 13 : 16;
        // Four continuous uprights and stepped braces on every side of the frame.
        for (int x : new int[]{2, 11}) {
            for (int z : new int[]{2, 11}) {
                shape = Shapes.or(shape, box(x, bottom, z, x + 3, top, z + 3));
            }
        }
        for (int edge : new int[]{2, 11}) {
            shape = Shapes.or(shape,
                box(5, 4, edge, 11, 6, edge + 3), box(edge, 4, 5, edge + 3, 6, 11));
            for (int step = 0; step < 3; step++) {
                int offset = 5 + 2 * step;
                int height = 6 + 2 * step;
                shape = Shapes.or(shape,
                    box(offset, height, edge, offset + 2, height + 3, edge + 3),
                    box(edge, height, offset, edge + 3, height + 3, offset + 2));
            }
        }
        if (footing) {
            shape = Shapes.or(shape, box(1, 0, 1, 15, 2, 15), box(2, 2, 2, 14, 3, 14));
        }
        if (cap) {
            shape = Shapes.or(shape, box(2, 13, 2, 14, 14, 14), box(0, 14, 0, 16, 16, 16));
        }
        return shape.optimize();
    }
}
