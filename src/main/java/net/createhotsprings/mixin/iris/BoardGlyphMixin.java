package net.createhotsprings.mixin.iris;

import net.createhotsprings.client.BoardLighting;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GlyphRenderTypes.class)
abstract class BoardGlyphMixin {
    @Inject(method = "createForColorTexture", at = @At("RETURN"))
    private static void hotSprings$boardInk(ResourceLocation texture, CallbackInfoReturnable<GlyphRenderTypes> info) {
        BoardLighting.register(info.getReturnValue().normal(), texture);
    }
}
