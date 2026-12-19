package net.createhotsprings.bath;

import com.simibubi.create.foundation.block.IBE;

import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A drain set into the bath floor; it is a bath wall too, and its mode is set with Create's Value Settings from above. */
public class BathDrainBlock extends Block implements IBE<BathDrainBlockEntity> {
    public BathDrainBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<BathDrainBlockEntity> getBlockEntityClass() {
        return BathDrainBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends BathDrainBlockEntity> getBlockEntityType() {
        return HSBlockEntities.BATH_DRAIN.get();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        IBE.onRemove(state, level, pos, newState);
    }
}
