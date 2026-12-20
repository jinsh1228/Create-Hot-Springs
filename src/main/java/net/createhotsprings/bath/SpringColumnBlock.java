package net.createhotsprings.bath;

import net.createhotsprings.registry.HSFluids;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** The submerged throat of a vent. Only the vent dispenses water with the site's mineral analysis. */
public final class SpringColumnBlock extends Block {
    public SpringColumnBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return HSFluids.HOT_SPRING_WATER.source().get().getSource(false);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }
}
