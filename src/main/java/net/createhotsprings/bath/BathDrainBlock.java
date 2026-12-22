package net.createhotsprings.bath;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.network.chat.Component;

import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A drain set into the bath floor; it is a bath wall too, and its mode is set with an empty hand. */
public class BathDrainBlock extends Block implements EntityBlock {
    public BathDrainBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return HSBlockEntities.BATH_DRAIN.get().create(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BathDrainBlockEntity drain) {
            var modes = DrainMode.values();
            drain.setMode(modes[(drain.mode().ordinal() + 1) % modes.length]);
            player.displayClientMessage(Component.translatable(drain.mode().getTranslationKey()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != HSBlockEntities.BATH_DRAIN.get()) {
            return null;
        }
        return (world, pos, block, entity) -> {
            if (world.getGameTime() % 10 == 0 && entity instanceof BathDrainBlockEntity drain) {
                drain.gravityFlow();
            }
        };
    }
}
