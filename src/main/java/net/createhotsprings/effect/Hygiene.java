package net.createhotsprings.effect;

import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class Hygiene {
    public static final int DAY = 24000;
    public static final int DURATION = 12000;

    public static final class Soak {
        private long last = -100;
        private int washed;
        private int herbs;
    }

    private Hygiene() { }

    public static void tick(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        SpaTrades.refresh(player);
        if (!player.isSpectator() && !player.isCreative() && player.tickCount % 20 == 0) {
            advance(player, 20);
        }
    }

    public static void advance(Player player, int ticks) {
        int elapsed = Math.min(3 * DAY, player.getData(HSAttachments.UNWASHED) + ticks);
        player.setData(HSAttachments.UNWASHED, elapsed);
        int stage = elapsed / DAY;
        if (stage > 0) {
            var old = player.getEffect(HSMobEffects.BODY_ODOR);
            if (old == null || old.getAmplifier() != stage - 1 || !old.isInfiniteDuration()) {
                player.removeEffect(HSMobEffects.BODY_ODOR);
                player.addEffect(new MobEffectInstance(HSMobEffects.BODY_ODOR, MobEffectInstance.INFINITE_DURATION, stage - 1));
            }
        }
    }

    public static void bathe(Player player, long now, int interval, boolean herbs) {
        var soak = player.getData(HSAttachments.WASH);
        if (soak.last == now) {
            return;
        }
        if (now - soak.last > interval || now < soak.last) {
            soak.washed = 0;
            soak.herbs = 0;
        }
        soak.last = now;
        soak.washed = Math.min(100, soak.washed + interval);
        soak.herbs = herbs ? Math.min(100, soak.herbs + interval) : 0;
        if (soak.washed >= 100) {
            player.setData(HSAttachments.UNWASHED, 0);
            player.removeEffect(HSMobEffects.BODY_ODOR);
        }
        if (soak.herbs >= 100) {
            var effect = player.getEffect(HSMobEffects.FRAGRANCE);
            if (effect == null || effect.getDuration() <= DURATION - 20) {
                player.addEffect(new MobEffectInstance(HSMobEffects.FRAGRANCE, DURATION));
            }
        }
    }
}
