package net.createhotsprings.decor;

import net.createhotsprings.sauna.SeatEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A floor cushion (座布団). Using it sits the player down. */
public class ZabutonBlock extends DecorBlock {
    public ZabutonBlock(Properties properties) {
        super(properties, box(1, 0, 1, 15, 3, 15));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player.isPassenger() || player.isShiftKeyDown() || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
            return InteractionResult.PASS;
        }
        SeatEntity.sit(level, pos, player, .02);
        return InteractionResult.CONSUME;
    }
}
