package net.createhotsprings.effect;

import java.util.Set;

import net.createhotsprings.bath.Bathing;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/**
 * 爽快: a cider after a bath clears the head. It sweeps away nausea, slowness, weakness and mining fatigue and keeps them off while it lasts,
 * except those of a bath taken too long. Its speeds are attribute modifiers (see {@link HSMobEffects#INVIGORATED}).
 */
public final class InvigoratedEffect extends MobEffect {
    private static final Set<Holder<MobEffect>> DULL = Set.of(MobEffects.CONFUSION, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS,
        MobEffects.DIG_SLOWDOWN);

    public InvigoratedEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x5CC8F2);
    }

    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) {
            return;
        }
        for (var effect : DULL) {
            if (entity.hasEffect(effect) && clears(entity, effect)) {
                entity.removeEffect(effect);
            }
        }
    }

    public static void onApplicable(MobEffectEvent.Applicable event) {
        var entity = event.getEntity();
        var effect = event.getEffectInstance().getEffect();
        if (!entity.level().isClientSide && DULL.contains(effect) && entity.hasEffect(HSMobEffects.INVIGORATED) && clears(entity, effect)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    private static boolean clears(LivingEntity entity, Holder<MobEffect> effect) {
        return !(entity instanceof Player player) || !Bathing.isSoakDebuff(player, effect);
    }
}
