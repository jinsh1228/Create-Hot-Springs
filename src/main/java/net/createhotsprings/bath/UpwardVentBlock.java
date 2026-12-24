package net.createhotsprings.bath;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A spring vent that opens upward (上向きの湧出口): a block of the floor of a pool under one block of water. The spring is under pressure and
 * throws its water up over the pool. In every other way it is a {@link SpringVentBlock}; which way it faces has no meaning.
 */
public class UpwardVentBlock extends SpringVentBlock {
    public static final MapCodec<UpwardVentBlock> CODEC = simpleCodec(UpwardVentBlock::new);
    /** How high the water is thrown over the surface, in blocks. */
    public static final float HEIGHT = 2.1f;

    public UpwardVentBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Direction mouth(BlockState state) {
        return Direction.UP;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
}
