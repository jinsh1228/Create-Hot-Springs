package net.createhotsprings.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.createhotsprings.bath.SpringBody;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What a player hears in hot spring water: steps through it, and the hum with the head under it. */
@Mixin(Player.class)
abstract class PlayerMixin {
    @ModifyExpressionValue(method = "playStepSound", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isInWater()Z"))
    private boolean stepsThroughWater(boolean water) {
        return water || SpringBody.wet((Entity) (Object) this);
    }

    @ModifyExpressionValue(method = "updateIsUnderwater",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean humsUnderWater(boolean water) {
        var self = (Entity) (Object) this;
        return water || self.level().isClientSide && SpringBody.submerged(self);
    }
}
