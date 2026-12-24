package net.createhotsprings.sauna;

import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 汗だく, the sweat of a sauna. It stays until it is washed off under a shower or by pouring a bucket of water over oneself (かけ湯). Getting
 * into a cold bath or hot water with it on is allowed, but bad manners: a hidden advancement.
 */
public final class Sweat {
    private Sweat() { }

    /** {@code player} is in the hot air of a sauna. */
    public static void breakOut(Player player) {
        if (!player.hasEffect(HSMobEffects.SWEATY)) {
            player.addEffect(new MobEffectInstance(HSMobEffects.SWEATY, MobEffectInstance.INFINITE_DURATION, 0));
        }
    }

    /** Water poured over {@code bather} washes the sweat off; whether there was any. */
    public static boolean rinse(LivingEntity bather) {
        return bather.removeEffect(HSMobEffects.SWEATY);
    }

    /** {@code player} is in water up to the body, a cold bath or a hot one. */
    public static void plunged(Player player) {
        if (player.hasEffect(HSMobEffects.SWEATY)) {
            HSAdvancements.grant(player, "unwashed_plunge");
        }
    }
}
