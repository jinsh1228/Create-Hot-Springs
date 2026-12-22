package net.createhotsprings.block;

import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class YuzuLeavesBlock extends LeavesBlock {
    public static final BooleanProperty RIPE = BooleanProperty.create("ripe");

    public YuzuLeavesBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(RIPE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RIPE);
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return super.isRandomlyTicking(state) || (!state.getValue(PERSISTENT) && !state.getValue(RIPE));
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (super.isRandomlyTicking(state)) {
            super.randomTick(state, level, pos, random);
        } else if (!state.getValue(PERSISTENT) && !state.getValue(RIPE) && random.nextInt(12) == 0
                && level.getRawBrightness(pos.above(), 0) >= 9) {
            level.setBlock(pos, state.setValue(RIPE, true), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!state.getValue(RIPE)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(RIPE, false), Block.UPDATE_CLIENTS);
            var fruit = new ItemStack(HSItems.YUZU.get());
            if (!player.addItem(fruit)) {
                player.drop(fruit, false);
            }
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, .75f, 1.12f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
