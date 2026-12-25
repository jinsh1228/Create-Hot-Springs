package net.createhotsprings.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.createhotsprings.bath.SpringBody;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game stops a swimmer who has left its own water. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isInWater()Z", ordinal = 2))
    private boolean swimsOnInSprings(boolean water) {
        return water || SpringBody.wet((LocalPlayer) (Object) this);
    }
}
