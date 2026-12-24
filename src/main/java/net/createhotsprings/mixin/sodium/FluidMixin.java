package net.createhotsprings.mixin.sodium;

import net.createhotsprings.client.OrdinaryFalls;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaves out the blocks of ordinary water in whose place a fall is drawn. Sodium draws fluids by itself and never asks the renderer of the game. Its
 * own types are not on the class path, so they are only named by what they stand for.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.neoforge.render.FluidRendererImpl", remap = false)
abstract class FluidMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void replaceFall(@Coerce BlockAndTintGetter level, BlockState block, FluidState water, BlockPos pos, BlockPos offset,
            @Coerce Object collector, @Coerce Object buffers, CallbackInfo ci) {
        if (block.is(Blocks.WATER) && OrdinaryFalls.replace(level, pos, block)) {
            ci.cancel();
        }
    }
}
