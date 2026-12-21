package net.createhotsprings.effect;

import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.Foods;

public final class HappinessEffect extends MobEffect {
    public HappinessEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xffcf48);
    }

    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        var happiness = entity.getEffect(HSMobEffects.HAPPINESS);
        if (entity.level().isClientSide || happiness == null) return;
        // Apply once, so spent absorption hearts stay spent. Vanilla handles stronger existing effects.
        for (var entry : Foods.ENCHANTED_GOLDEN_APPLE.effects()) {
            var bonus = entry.effect();
            entity.addEffect(new MobEffectInstance(bonus.getEffect(), happiness.getDuration(), bonus.getAmplifier()));
        }
    }
}
