package net.createhotsprings.river;

import net.createhotsprings.bath.SnowMelt;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The water of a hot river. It looks and pushes like running water but is never a source, so it
 * cannot be pumped; {@link net.createhotsprings.item.HotSpringBucketItem} fills a bucket from the river itself. The river as it was
 * generated never changes and costs no fluid ticks. Where its bed or its banks were dug away the water runs on as {@link #SPILLED} water,
 * by the rules of {@link StreamSpill}, and so does {@link #POURED} water from where a bucket was emptied. What the water is stands in the chunk's {@link StreamChunk} and {@link SpillChunk}.
 */
public final class HotStreamBlock extends Block implements LiquidBlockContainer {
    /** The value of {@link #DIRECTION} for water that stands. */
    public static final int STILL = 8;
    /** Eighths of a turn from east through south, or {@link #STILL}. */
    public static final IntegerProperty DIRECTION = IntegerProperty.create("direction", 0, STILL);
    public static final BooleanProperty FALLING = BooleanProperty.create("falling");
    /** How high spilled water stands, in eighths. The river itself is always full, whatever the rivers of older worlds have here. */
    public static final IntegerProperty AMOUNT = IntegerProperty.create("amount", 1, 8);
    /** Whether the water has left the river. Only this water spreads and dries up. */
    public static final BooleanProperty SPILLED = BooleanProperty.create("spilled");
    /** Whether spilled water was poured here from a bucket. It stays, feeds the water around it and can be taken up again. */
    public static final BooleanProperty POURED = BooleanProperty.create("poured");

    public HotStreamBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(DIRECTION, STILL).setValue(FALLING, false).setValue(AMOUNT, 8).setValue(SPILLED, false)
            .setValue(POURED, false));
    }

    /** Whether this is the river itself, as it was generated. */
    public static boolean river(BlockState state) {
        return state.is(HSBlocks.HOT_STREAM.get()) && !state.getValue(SPILLED);
    }

    /** Whether this is a bucketful of water, where it was poured. */
    public static boolean poured(BlockState state) {
        return state.is(HSBlocks.HOT_STREAM.get()) && state.getValue(POURED);
    }

    /** Whether this is water that has left the river and falls. */
    public static boolean spilledFall(BlockState state) {
        return state.is(HSBlocks.HOT_STREAM.get()) && state.getValue(SPILLED) && state.getValue(FALLING);
    }

    /** How much water a block of it has, in eighths. */
    static int amount(BlockState state) {
        return state.getValue(SPILLED) ? state.getValue(AMOUNT) : 8;
    }

    /** Whether it stands full, which is what a source is among ordinary water. */
    static boolean full(BlockState state) {
        return state.is(HSBlocks.HOT_STREAM.get()) && !state.getValue(FALLING) && amount(state) == 8;
    }

    static BlockState water(HotRiverPlan.Column column, int y) {
        return water(y, column.surface(), column.top(), column.direction(), column.amount());
    }

    static BlockState water(int y, int surface, int top, int direction, int amount) {
        return HSBlocks.HOT_STREAM.get().defaultBlockState().setValue(DIRECTION, direction).setValue(FALLING, y > surface)
            .setValue(AMOUNT, y == surface && top == surface ? Math.clamp(amount, 5, 8) : 8);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DIRECTION, FALLING, AMOUNT, SPILLED, POURED);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return HSFluids.HOT_SPRING_WATER.flowing().get().getFlowing(amount(state), state.getValue(FALLING));
    }

    /** Which way the water runs. It follows the bed rather than the heights around it, so level reaches carry things along too. */
    public static Vec3 current(BlockState state) {
        int direction = state.getValue(DIRECTION);
        double down = state.getValue(FALLING) ? -1 : 0;
        if (direction == STILL) {
            return new Vec3(0, down, 0);
        }
        float angle = direction * Mth.PI / 4;
        return new Vec3(Mth.cos(angle), down * 5, Mth.sin(angle)).normalize();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState beside, Direction side) {
        return beside.is(this) || super.skipRendering(state, beside, side);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    /** The warmth of the water keeps its banks free of snow. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getFluidState(pos.above()).isEmpty()) {
            return;
        }
        HotStreams.reach(level, pos)
            .ifPresent(reach -> SnowMelt.within(level, pos, HotRivers.thaw(reach.kelvin() - 273.15)));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
        super.onPlace(state, level, pos, before, moved);
        if (!level.isClientSide && state.getValue(SPILLED)) {
            level.scheduleTick(pos, this, StreamSpill.STEP);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState after, boolean moved) {
        if (!level.isClientSide && state.getValue(POURED) && !poured(after)) {
            SpillChunk.forget(level, pos);
        }
        super.onRemove(state, level, pos, after, moved);
    }

    /** Water comes back where a block that stood in the stream was taken away, and runs out where its bed or its banks were. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, block, from, moved);
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (state.getValue(SPILLED)) {
            level.scheduleTick(pos, this, StreamSpill.STEP);
        } else if (level.getBlockState(from).isAir()) {
            StreamSpill.opened(server, pos, from, block);
            level.scheduleTick(pos, this, StreamSpill.STEP);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(SPILLED)) {
            StreamSpill.step(level, pos, state);
            return;
        }
        for (var side : Direction.values()) {
            var beside = pos.relative(side);
            if (level.isLoaded(beside) && level.getBlockState(beside).isAir()) {
                var river = StreamSpill.recorded(level, beside);
                if (river != null) {
                    StreamSpill.restore(level, beside, river);
                }
            }
        }
        StreamSpill.leave(level, pos, state);
    }

    /** The steam of the river comes from its columns. This water can be anywhere, so it steams by itself. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(SPILLED) && random.nextInt(4) == 0 && level.getBlockState(pos.above()).isAir()) {
            HotStreams.reach(level, pos).ifPresent(reach ->
                ChannelEffects.mist(level, pos, pos.getY() + state.getFluidState().getOwnHeight(), reach.kelvin(), .7, random, true));
        }
    }

    @Override
    public boolean canPlaceLiquid(Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        return false;
    }
}
