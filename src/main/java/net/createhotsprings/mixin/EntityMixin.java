package net.createhotsprings.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.createhotsprings.bath.SpringBody;
import net.createhotsprings.bath.SpringEntry;
import net.createhotsprings.registry.HSFluids;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bodies splash, swim and get wet in hot spring water as they do in the water of the game. */
@Mixin(Entity.class)
abstract class EntityMixin implements SpringBody {
    @Shadow
    @Final
    protected RandomSource random;
    @Shadow
    protected boolean firstTick;
    @Unique
    private long japanese_hot_springs$lastWet = -100;
    @Unique
    private long japanese_hot_springs$lastUnder = -100;

    @Shadow
    public abstract Level level();

    @Shadow
    protected abstract SoundEvent getSwimSplashSound();

    @Shadow
    protected abstract SoundEvent getSwimHighSpeedSplashSound();

    @Override
    public void japanese_hot_springs$touch(double surface) {
        var self = (Entity) (Object) this;
        if (self.isSpectator() || self.getVehicle() instanceof Boat) {
            return;
        }
        boolean entered = !japanese_hot_springs$wet();
        long now = level().getGameTime();
        japanese_hot_springs$lastWet = now;
        if (self.getEyeY() < surface) {
            japanese_hot_springs$lastUnder = now;
        }
        if (entered && !firstTick) {
            japanese_hot_springs$splash(self, surface);
        }
    }

    @Override
    public boolean japanese_hot_springs$wet() {
        return Math.abs(level().getGameTime() - japanese_hot_springs$lastWet) <= LEAVES;
    }

    @Override
    public boolean japanese_hot_springs$submerged() {
        return Math.abs(level().getGameTime() - japanese_hot_springs$lastUnder) <= LEAVES;
    }

    /** As in the water of the game, but from the surface of the water and with fewer drops for one who wades in. */
    @Unique
    private void japanese_hot_springs$splash(Entity self, double surface) {
        Vec3 motion = self.getKnownMovement();
        float force = Math.min(1, (float) Math.sqrt(motion.x * motion.x * .2 + motion.y * motion.y + motion.z * motion.z * .2) * .2f);
        if (self instanceof Player player) {
            SpringEntry.play(player, surface, motion);
        } else {
            self.playSound(force < .25f ? getSwimSplashSound() : getSwimHighSpeedSplashSound(), force, 1 + (random.nextFloat() - random.nextFloat()) * .4f);
        }
        if (level().isClientSide) {
            float width = self.getBbWidth();
            int drops = Math.round((1 + width * 20) * Mth.clamp(.3f + 5 * force, .3f, 1.5f));
            for (int i = 0; i < drops; i++) {
                level().addParticle(ParticleTypes.SPLASH, self.getX() + (random.nextDouble() * 2 - 1) * width, surface + .05,
                    self.getZ() + (random.nextDouble() * 2 - 1) * width, motion.x, motion.y, motion.z);
            }
        }
        self.gameEvent(GameEvent.SPLASH);
    }

    @Inject(method = "updateInWaterStateAndDoFluidPushing", at = @At("RETURN"))
    private void touchHotRiver(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            var self = (Entity) (Object) this;
            var fluid = self.getMaxHeightFluidType();
            if (HSFluids.spring(fluid)) {
                SpringBody.touch(self, self.getY() + self.getFluidTypeHeight(fluid));
            }
        }
    }

    @ModifyExpressionValue(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isInWater()Z"))
    private boolean soundsOfSwimming(boolean water) {
        return water || japanese_hot_springs$wet();
    }

    /** Dogs shake themselves dry, and what cannot bear water cannot bear this either. */
    @ModifyReturnValue(method = "isInWaterRainOrBubble", at = @At("RETURN"))
    private boolean wetInSprings(boolean wet) {
        return wet || japanese_hot_springs$wet();
    }

    /** One who sprints with the head under water swims headlong, until out of the water again. */
    @ModifyExpressionValue(method = { "updateSwimming", "isVisuallyCrawling" },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isInWater()Z"))
    private boolean swimsInSprings(boolean water) {
        return water || japanese_hot_springs$wet();
    }

    @ModifyExpressionValue(method = "updateSwimming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isUnderWater()Z"))
    private boolean divesInSprings(boolean under) {
        return under || japanese_hot_springs$submerged();
    }
}
