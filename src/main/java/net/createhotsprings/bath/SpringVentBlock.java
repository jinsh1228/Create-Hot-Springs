package net.createhotsprings.bath;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.BaseEntityBlock;

/**
 * A natural pool's spring vent (湧出口): where a hot spring wells up at the surface, one block of the pool's rim facing into it. It is a bath
 * spout that pours its own chunk's spring and keeps the pool at that spring's source temperature. Only the world generator places one; broken, it gives nothing back. Pipes still pour into it, and drains under the
 * pool still take the water, as at any bath.
 */
public class SpringVentBlock extends BathSpoutBlock {
    public static final MapCodec<SpringVentBlock> CODEC = simpleCodec(SpringVentBlock::new);

    public SpringVentBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
}
