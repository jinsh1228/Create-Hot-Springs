package net.createhotsprings.mixin.iris;

import net.createhotsprings.client.ShaderWater;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Iris has finished the solid world and turned to translucent things just before this. No event of NeoForge falls between the two. */
@Mixin(LevelRenderer.class)
abstract class WaterBeforeGlassMixin {
    @Inject(method = "renderSectionLayer", at = @At("HEAD"))
    private void drawBaths(RenderType layer, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        if (layer == RenderType.translucent()) {
            ShaderWater.draw();
        }
    }
}
