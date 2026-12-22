package net.createhotsprings.town;

import com.mojang.serialization.MapCodec;
import net.createhotsprings.StateShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A noren one block high: a cloth on a pole at the back of its block. Cloths of the same kind side by side are one row with one mark in its
 * middle. Every block keeps its own part of the mark in its state, so nothing is looked up while it is drawn.
 */
public class NorenBlock extends HorizontalDirectionalBlock {
    /** What a cloth shows of the mark. Left and right are those of someone looking at the front of the row. */
    public enum Part implements StringRepresentable {
        NONE, WHOLE, LEFT, RIGHT;

        /** The part on cloth {@code index} from the left in a row of {@code count}. */
        public static Part of(int index, int count) {
            if (count % 2 == 1) {
                return index == count / 2 ? WHOLE : NONE;
            }
            return index == count / 2 - 1 ? LEFT : index == count / 2 ? RIGHT : NONE;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Which way the cloth is pushed, away from whoever walks through. */
    public enum Swing implements StringRepresentable {
        NONE, FRONT, BACK;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final MapCodec<NorenBlock> CODEC = simpleCodec(NorenBlock::new);
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final EnumProperty<Swing> SWING = EnumProperty.create("swing", Swing.class);
    /** The cloth hangs this far behind the front of its block. */
    private static final double CLOTH = 14.5 / 16;
    private static final int SWING_TICKS = 12;
    /** A row is followed at most this far to either side. */
    private static final int REACH = 128;

    private final StateShapes shapes = new StateShapes(NorenBlock::outline);

    public NorenBlock(Properties properties) {
        super(properties);
        // One cloth alone, and one hung before the marks were joined, shows the whole mark.
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, Part.WHOLE).setValue(SWING, Swing.NONE));
    }

    public static Properties cloth() {
        return Properties.of().strength(.8f).noOcclusion().noCollission().sound(SoundType.WOOL);
    }

    @Override
    protected MapCodec<? extends NorenBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, SWING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) {
            return state;
        }
        var part = switch (state.getValue(PART)) {
            case LEFT -> Part.RIGHT;
            case RIGHT -> Part.LEFT;
            default -> state.getValue(PART);
        };
        return rotate(state, mirror.getRotation(state.getValue(FACING))).setValue(PART, part);
    }

    private static VoxelShape outline(BlockState state) {
        return switch (state.getValue(FACING)) {
            case EAST -> box(0, 0, 0, 2, 16, 16);
            case WEST -> box(14, 0, 0, 16, 16, 16);
            case SOUTH -> box(0, 0, 0, 16, 16, 2);
            default -> box(0, 0, 14, 16, 16, 16);
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.of(state);
    }

    // ---- The row -----------------------------------------------------------------------------------------------------------------------

    /** Whether two cloths belong to one row when they hang side by side. */
    protected boolean joins(BlockState state, BlockState other) {
        return other.is(this) && other.getValue(FACING) == state.getValue(FACING);
    }

    private boolean joined(Level level, BlockPos pos, BlockState state) {
        return level.isLoaded(pos) && joins(state, level.getBlockState(pos));
    }

    /** Gives every cloth of the row through {@code pos} its part of the mark. {@code state} is that of the cloth there. */
    private void align(Level level, BlockPos pos, BlockState state) {
        var left = state.getValue(FACING).getClockWise();
        var cursor = pos.mutable();
        int before = 0;
        while (before < REACH && joined(level, cursor.setWithOffset(pos, left.getStepX() * (before + 1), 0, left.getStepZ() * (before + 1)), state)) {
            before++;
        }
        int after = 0;
        while (after < REACH && joined(level, cursor.setWithOffset(pos, -left.getStepX() * (after + 1), 0, -left.getStepZ() * (after + 1)), state)) {
            after++;
        }
        int count = before + 1 + after;
        for (int i = 0; i < count; i++) {
            int step = before - i;
            cursor.setWithOffset(pos, left.getStepX() * step, 0, left.getStepZ() * step);
            var cloth = level.getBlockState(cursor);
            var part = Part.of(i, count);
            if (cloth.getValue(PART) != part) {
                level.setBlock(cursor.immutable(), cloth.setValue(PART, part), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
            }
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide && !joins(state, old)) {
            align(level, pos, state);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        super.onRemove(state, level, pos, now, moving);
        if (!level.isClientSide && !joins(state, now)) {
            var left = state.getValue(FACING).getClockWise();
            for (var side : new Direction[] {left, left.getOpposite()}) {
                var beside = pos.relative(side);
                if (joined(level, beside, state)) {
                    align(level, beside, level.getBlockState(beside));
                }
            }
        }
    }

    // ---- Walking through ---------------------------------------------------------------------------------------------------------------

    /** Hangs the cloth still or pushes it aside. */
    protected void swing(Level level, BlockPos pos, BlockState state, Swing swing) {
        level.setBlock(pos, state.setValue(SWING, swing), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || state.getValue(SWING) != Swing.NONE) {
            return;
        }
        // A row built by an older version, or cut by the edge of the loaded chunks, is put right as someone walks through.
        align(level, pos, state);
        var facing = state.getValue(FACING);
        double front = (entity.getX() - pos.getX() - .5) * facing.getStepX() + (entity.getZ() - pos.getZ() - .5) * facing.getStepZ();
        swing(level, pos, level.getBlockState(pos), front > .5 - CLOTH ? Swing.BACK : Swing.FRONT);
        level.scheduleTick(pos, this, SWING_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(SWING) == Swing.NONE) {
            return;
        }
        if (level.getEntities((Entity) null, new AABB(pos), EntitySelector.NO_SPECTATORS).isEmpty()) {
            swing(level, pos, state, Swing.NONE);
        } else {
            level.scheduleTick(pos, this, SWING_TICKS);
        }
    }
}
