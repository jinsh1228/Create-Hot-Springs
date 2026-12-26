package net.createhotsprings.mixin.iris;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.client.IrisLink;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SpellParticle;
import net.minecraft.client.particle.TextureSheetParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpellParticle.class)
abstract class BathEffectMixin extends TextureSheetParticle {
    protected BathEffectMixin(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Inject(method = {"setAlpha", "tick"}, at = @At("TAIL"))
    private void hotSprings$clearView(CallbackInfo info) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        var player = mc.player;
        if (player == null || camera.getEntity() != player || camera.isDetached() || camera.getPosition().distanceToSqr(x, y, z) >= .25
                || !IrisLink.rayOverlay()) {
            return;
        }
        // The client gets the colour of a status particle, without its effect ID.
        int color = Math.round(rCol * 255) << 16 | Math.round(gCol * 255) << 8 | Math.round(bCol * 255);
        for (var effect : player.getActiveEffects()) {
            var type = effect.getEffect();
            if (type.value().getColor() == color && type.is(key -> key.location().getNamespace().equals(CreateHotSprings.MOD_ID))) {
                alpha = 0;
                return;
            }
        }
    }
}
