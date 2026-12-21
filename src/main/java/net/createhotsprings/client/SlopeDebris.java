package net.createhotsprings.client;

import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

final class SlopeDebris implements IClientBlockExtensions {
    static void register(RegisterClientExtensionsEvent event) {
        var debris = new SlopeDebris();
        HSBlocks.SLOPED_FLUMES.values().forEach(block -> event.registerBlock(debris, block.get()));
        HSBlocks.HALF_SLOPED_FLUMES.values().forEach(block -> event.registerBlock(debris, block.get()));
    }

    @Override
    public boolean addDestroyEffects(BlockState state, Level level, BlockPos pos, ParticleEngine engine) {
        var particle = new BlockParticleOption(ParticleTypes.BLOCK, state);
        var forward = state.getValue(ChannelBlock.FACING);
        var across = forward.getClockWise();
        double inlet = ChannelBlock.inletOffset(state) * .5;
        double fall = inlet - ChannelBlock.outletOffset(state) * .5;
        // Sample the floor and both rails directly, independent of the collision slices.
        for (int i = 0; i < 8; i++) {
            double t = (i + .5) / 8;
            for (int j = 0; j < 6; j++) {
                double side = j < 4 ? (j - 1.5) * .22 : (j == 4 ? -.42 : .42);
                double x = forward.getStepX() * (t - .5) + across.getStepX() * side;
                double z = forward.getStepZ() * (t - .5) + across.getStepZ() * side;
                double y = inlet - fall * t + (j < 4 ? .09 : .38);
                engine.createParticle(particle, pos.getX() + .5 + x, pos.getY() + y, pos.getZ() + .5 + z,
                    x, y - inlet + fall * .5, z);
            }
        }
        return true;
    }
}
