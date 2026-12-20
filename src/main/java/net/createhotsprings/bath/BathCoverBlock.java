package net.createhotsprings.bath;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A bath cover (湯船のふた): a thin wooden board laid over a column of the bath, on the block above the water. Covered columns keep their heat
 * and gases, take no dirt from the sky and lose no chlorine to the sun, and nobody can bathe under them (DESIGN.md 14).
 */
public class BathCoverBlock extends Block {
    public static final MapCodec<BathCoverBlock> CODEC = simpleCodec(BathCoverBlock::new);
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 2, 16);

    public BathCoverBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
