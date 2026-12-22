package net.createhotsprings.flow;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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

    /** The way the flume on top runs. The frame stands across it. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    private static final Map<Part, VoxelShape> ALONG_X = new EnumMap<>(Part.class);
    private static final Map<Part, VoxelShape> ALONG_Z = new EnumMap<>(Part.class);

    static {
        for (var part : Part.values()) {
            boolean footing = part == Part.SINGLE || part == Part.BASE;
            boolean cap = part == Part.SINGLE || part == Part.TOP;
            ALONG_X.put(part, trestle(footing, cap, true));
            ALONG_Z.put(part, trestle(footing, cap, false));
        }
    }

    public FlumeSupportBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.SINGLE).setValue(AXIS, Direction.Axis.Z));
    }

    @Override
    protected MapCodec<FlumeSupportBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, AXIS);
    }

    private BlockState connected(BlockState state, BlockGetter level, BlockPos pos) {
        boolean below = level.getBlockState(pos.below()).is(this);
        boolean above = level.getBlockState(pos.above()).is(this);
        Part part = below ? (above ? Part.MIDDLE : Part.TOP) : (above ? Part.BASE : Part.SINGLE);
        var over = level.getBlockState(pos.above());
        if (over.is(this)) {
            state = state.setValue(AXIS, over.getValue(AXIS));
        } else if (over.getBlock() instanceof ChannelBlock) {
            state = state.setValue(AXIS, over.getValue(ChannelBlock.FACING).getAxis());
        }
        return state.setValue(PART, part);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // Built up from below, a stack keeps the way of its first support, which stands across the view.
        var under = context.getLevel().getBlockState(context.getClickedPos().below());
        var axis = under.is(this) ? under.getValue(AXIS) : context.getHorizontalDirection().getAxis();
        return connected(defaultBlockState().setValue(AXIS, axis), context.getLevel(), context.getClickedPos());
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
    protected BlockState rotate(BlockState state, Rotation rotation) {
        boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        return turned ? state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X) : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(AXIS) == Direction.Axis.X ? ALONG_X : ALONG_Z).get(state.getValue(PART));
    }

    /** The outline of the frame: stones, posts, tie and cradle, as in tools/generate_flume_support.py. */
    private static VoxelShape trestle(boolean footing, boolean cap, boolean alongX) {
        VoxelShape shape = part(alongX, 0, 7, 7, 16, 9, 9);
        for (int x : new int[]{2, 11}) {
            shape = Shapes.or(shape, part(alongX, x, footing ? 2 : 0, 6.5, x + 3, cap ? 12 : 16, 9.5));
            if (footing) {
                shape = Shapes.or(shape, part(alongX, x - 1.5, 0, 5, x + 4.5, 1, 11), part(alongX, x - 1, 1, 5.5, x + 4, 2, 10.5));
            }
            if (cap) {
                shape = Shapes.or(shape, part(alongX, x, 14, 3, x + 3, 15, 13), part(alongX, x, 15, 0, x + 3, 16, 16));
            }
        }
        if (cap) {
            shape = Shapes.or(shape, part(alongX, 5, 10, 7, 11, 12, 9), part(alongX, 0, 12, 6, 16, 14, 10));
        }
        return shape.optimize();
    }

    private static VoxelShape part(boolean alongX, double x0, double y0, double z0, double x1, double y1, double z1) {
        return alongX ? box(z0, y0, x0, z1, y1, x1) : box(x0, y0, z0, x1, y1, z1);
    }
}
