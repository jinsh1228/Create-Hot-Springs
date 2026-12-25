package net.createhotsprings.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.createhotsprings.bath.SpringBody;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A swimmer in hot spring water points the way they look, as in the water of the game. */
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    @ModifyExpressionValue(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;isInWater()Z"))
    private boolean turnsInSprings(boolean water, @Local(argsOnly = true) AbstractClientPlayer player) {
        return water || SpringBody.wet(player);
    }
}
