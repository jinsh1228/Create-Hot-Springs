package net.createhotsprings.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.Block;

/** Bright sulfur crystals (硫黄結晶) that volcanic gas leaves in caves. The world generator picks the size; they do not grow. */
public class SulfurCrystalBlock extends YunohanaClusterBlock {
    public static final MapCodec<SulfurCrystalBlock> CODEC = simpleCodec(SulfurCrystalBlock::new);

    public SulfurCrystalBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }
}
