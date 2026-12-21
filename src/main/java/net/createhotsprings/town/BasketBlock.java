package net.createhotsprings.town;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

final class BasketBlock extends BathFurniture implements EntityBlock {
    BasketBlock(Properties properties, Kind kind) {
        super(properties, kind);
    }

    @Override
    public BasketEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BasketEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BasketEntity basket) {
            player.openMenu(basket);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(this) && level.getBlockEntity(pos) instanceof BasketEntity basket) {
            Containers.dropContents(level, pos, basket);
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
