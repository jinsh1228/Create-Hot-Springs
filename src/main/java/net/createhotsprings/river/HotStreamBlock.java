package net.createhotsprings.river;

import net.createhotsprings.bath.SnowMelt;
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
 * The water of a hot river. It looks and pushes like running water but never spreads, never dries up and is never a source, so a long river
 * costs no fluid ticks and cannot be bucketed or pumped. What the water is stands in the chunk's {@link StreamChunk}.
 */
public final class HotStreamBlock extends Block implements LiquidBlockContainer {
    /** The value of {@link #DIRECTION} for water that stands. */
    public static final int STILL = 8;
    /** Eighths of a turn from east through south, or {@link #STILL}. */
    public static final IntegerProperty DIRECTION = IntegerProperty.create("direction", 0, STILL);
    public static final BooleanProperty FALLING = BooleanProperty.create("falling");
    /** Kept for the rivers of older worlds. The water is always full: it once sank before a fall and rose again at the lip. */
    public static final IntegerProperty AMOUNT = IntegerProperty.create("amount", 5, 8);

    public HotStreamBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(DIRECTION, STILL).setValue(FALLING, false).setValue(AMOUNT, 8));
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
        builder.add(DIRECTION, FALLING, AMOUNT);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return HSFluids.HOT_SPRING_WATER.flowing().get().getFlowing(8, state.getValue(FALLING));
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
        StreamChunk.at(level, pos).flatMap(water -> water.reach(pos))
            .ifPresent(reach -> SnowMelt.within(level, pos, HotRivers.thaw(reach.kelvin() - 273.15)));
    }

    /** Water comes back where a block that stood in the stream was taken away. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, block, from, moved);
        if (!level.isClientSide && level.getBlockState(from).isAir()) {
            level.scheduleTick(pos, this, 5);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        for (var side : Direction.values()) {
            var beside = pos.relative(side);
            if (level.isLoaded(beside) && level.getBlockState(beside).isAir()) {
                StreamChunk.at(level, beside).flatMap(water -> water.column(beside.getX(), beside.getZ()))
                    .flatMap(column -> column.state(beside.getY())).ifPresent(water -> level.setBlockAndUpdate(beside, water));
            }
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
