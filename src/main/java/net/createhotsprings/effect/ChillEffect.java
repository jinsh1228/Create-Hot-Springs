package net.createhotsprings.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** 風邪: slower on foot and quicker to tire. Getting into a bath makes it worse (see {@code Chill}). */
public final class ChillEffect extends MobEffect {
    public ChillEffect() {
        super(MobEffectCategory.HARMFUL, 0x96C8EB);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % 100 == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide && entity instanceof Player player) {
            player.causeFoodExhaustion(0.4f);
        }
        return true;
    }
}
