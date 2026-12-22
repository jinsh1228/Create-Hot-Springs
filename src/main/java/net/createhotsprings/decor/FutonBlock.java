package net.createhotsprings.decor;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Bedding laid on the floor (布団). It works as a bed, but is drawn as ordinary models and needs no block entity. */
public class FutonBlock extends BedBlock {
    public static final MapCodec<BedBlock> FUTON_CODEC = simpleCodec(FutonBlock::new).xmap(futon -> futon, bed -> (FutonBlock) bed);
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 7, 16);

    public FutonBlock(Properties properties) {
        super(DyeColor.RED, properties);
    }

    @Override
    public MapCodec<BedBlock> codec() {
        return FUTON_CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return null;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
