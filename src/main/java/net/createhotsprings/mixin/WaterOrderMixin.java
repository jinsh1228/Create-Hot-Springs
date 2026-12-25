package net.createhotsprings.mixin;

import net.createhotsprings.client.HotStreamClient;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The falls of a hot river are to be seen through other water, so they have to be there when it is drawn. */
@Mixin(LevelRenderer.class)
abstract class WaterOrderMixin {
    // The solid, two cutout, then the translucent layer, with "Fabulous!" graphics and without, each before that of tripwire.
    @Inject(method = "renderLevel", at = {
        @At(value = "INVOKE", ordinal = 3, target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"),
        @At(value = "INVOKE", ordinal = 5, target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V") })
    private void fallsBehindWater(CallbackInfo ci) {
        HotStreamClient.beforeWater();
    }
}
