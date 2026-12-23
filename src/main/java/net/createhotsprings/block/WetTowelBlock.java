package net.createhotsprings.block;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Chill;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A wet towel set out to dry. It dries where it lies as it does in the inventory, one look a second, and keeps how dry it is when it is picked
 * up. The dryness counts in steps of 20, the least a second adds.
 */
public class WetTowelBlock extends TowelBlock {
    public static final int STEP = 20;
    public static final IntegerProperty DAMP = IntegerProperty.create("damp", 0, Chill.DRY_TICKS / STEP - 1);
    /** How dry it is matters to nothing a client draws, so a change of it is not sent. */
    private static final int QUIETLY = Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE;

    public WetTowelBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(DAMP, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(DAMP);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(DAMP, Math.min(Chill.damp(context.getItemInHand()) / STEP, Chill.DRY_TICKS / STEP - 1));
    }

    @Override
    protected ItemStack stack(BlockState state) {
        return Chill.wetTowel(state.getValue(DAMP) * STEP);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, 20);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.scheduleTick(pos, this, 20);
        int rate = Chill.dryingRate(level, pos);
        if (rate > 0 && !BathSpoutBlockEntity.underWater(level, pos)) {
            dry(level, pos, state, rate);
        }
    }

    /** {@code rate} ticks of drying; the dry towel takes its place when done. */
    public static void dry(ServerLevel level, BlockPos pos, BlockState state, int rate) {
        int damp = state.getValue(DAMP) * STEP + rate;
        if (damp >= Chill.DRY_TICKS) {
            level.setBlockAndUpdate(pos, HSBlocks.TOWEL.get().defaultBlockState().setValue(FACING, state.getValue(FACING)));
        } else {
            level.setBlock(pos, state.setValue(DAMP, damp / STEP), QUIETLY);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            // The client's copy does not follow the drying, so the server answers.
            player.displayClientMessage(Component.translatable("japanese_hot_springs.towel.damp",
                100 * state.getValue(DAMP) * STEP / Chill.DRY_TICKS), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
