package net.createhotsprings.mixin.iris;

import com.llamalad7.mixinextras.sugar.Local;

import net.createhotsprings.client.IrisLink;
import net.createhotsprings.registry.HSFluids;
import net.irisshaders.iris.vertices.sodium.terrain.VertexEncoderInterface;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the shader pack that hot spring water is water. Iris looks fluids up by the block they turn into, and hot spring water never turns into
 * one, so it would be drawn like coloured glass.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.neoforge.render.FluidRendererImpl", remap = false)
abstract class SodiumFluidMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void markAsWater(CallbackInfo ci, @Local(argsOnly = true) BlockState block, @Local(argsOnly = true) FluidState fluid,
            @Local(argsOnly = true, ordinal = 0) BlockPos pos) {
        if (HSFluids.spring(fluid.getType()) && this instanceof VertexEncoderInterface encoder) {
            encoder.beginBlock(IrisLink.water(block), (byte) 1, (byte) block.getLightEmission(), pos.getX(), pos.getY(), pos.getZ());
        }
    }
}
