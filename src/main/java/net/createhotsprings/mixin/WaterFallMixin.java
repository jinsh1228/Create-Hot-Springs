package net.createhotsprings.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.client.OrdinaryFalls;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out the blocks of ordinary water in whose place a fall is drawn. Sodium builds its meshes without this: see {@code sodium.FluidMixin}. */
@Mixin(BlockRenderDispatcher.class)
abstract class WaterFallMixin {
    @Inject(method = "renderLiquid", at = @At("HEAD"), cancellable = true)
    private void replaceFall(BlockPos pos, BlockAndTintGetter level, VertexConsumer out, BlockState block, FluidState water, CallbackInfo ci) {
        if (level instanceof RenderChunkRegion && block.is(Blocks.WATER) && OrdinaryFalls.replace(level, pos, block)) {
            ci.cancel();
        }
    }
}
