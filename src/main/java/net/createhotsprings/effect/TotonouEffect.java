package net.createhotsprings.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** ととのい: heals half a heart every two seconds while it lasts, faster after the second and third set. */
public final class TotonouEffect extends MobEffect {
    public TotonouEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x96E2EC);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % (40 / (1 + Math.min(3, amplifier))) == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide && entity.getHealth() < entity.getMaxHealth()) {
            entity.heal(1);
        }
        return true;
    }
}
