package net.createhotsprings.bath;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** BathShape treats the sachet as permeable, so the whole basin stays connected. */
public final class HerbBagBlock extends Block {
    private static final VoxelShape BAG = box(3, 0, 3, 13, 14, 13);

    public HerbBagBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BAG;
    }
}
