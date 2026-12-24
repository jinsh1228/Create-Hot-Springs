package net.createhotsprings.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.createhotsprings.bath.SpringBody;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Hot spring water slows an arrow or a snowball as water does. */
@Mixin({ AbstractArrow.class, ThrowableProjectile.class })
abstract class ProjectileMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "isInWater()Z"))
    private boolean slowed(boolean water) {
        return water || SpringBody.wet((Entity) (Object) this);
    }
}
