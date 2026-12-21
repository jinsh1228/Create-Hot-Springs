package net.createhotsprings.effect;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Transient exposure to any nearby player's body odor, evaluated after movement each tick. */
@EventBusSubscriber(modid = CreateHotSprings.MOD_ID)
public final class OdorExposure {
    private static final int FIRST_DAMAGE_TICKS = 100;
    private static final int REPEAT_DAMAGE_TICKS = 20;
    private final Map<Villager, Long> complaintCooldowns = new WeakHashMap<>();
    private Map<Mob, Integer> exposure = new HashMap<>();
    private long lastTick = Long.MIN_VALUE;

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            level.getData(HSAttachments.ODOR_EXPOSURE).tick(level, level.players());
        }
    }

    /** The supplied players must belong to this level. Each nearby mob is counted at most once. */
    public void tick(ServerLevel level, Iterable<? extends Player> players) {
        long now = level.getGameTime();
        if (now == lastTick) {
            return;
        }
        if (now != lastTick + 1) {
            exposure.clear();
        }
        lastTick = now;

        Map<Mob, Integer> current = new HashMap<>();
        for (Player player : players) {
            if (!player.isAlive() || player.isSpectator() || player.level() != level) {
                continue;
            }
            var effect = player.getEffect(HSMobEffects.BODY_ODOR);
            if (effect == null) {
                continue;
            }
            int range = 2 + 2 * Math.min(2, Math.max(0, effect.getAmplifier()));
            for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(range),
                candidate -> candidate.isAlive() && candidate.distanceToSqr(player) <= range * range)) {
                int ticks = exposure.getOrDefault(mob, 0) + 1;
                if (current.putIfAbsent(mob, ticks) != null) {
                    continue;
                }
                if (mob instanceof Villager villager
                    && now >= complaintCooldowns.getOrDefault(villager, Long.MIN_VALUE)) {
                    villager.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
                    complaintCooldowns.put(villager, now + 100 + villager.getRandom().nextInt(41));
                }
                if (ticks >= FIRST_DAMAGE_TICKS) {
                    damage(mob, player);
                    current.put(mob, FIRST_DAMAGE_TICKS - REPEAT_DAMAGE_TICKS);
                }
            }
        }

        // Missing mobs (out of range, washed source, unloaded, dead, etc.) lose their progress.
        exposure = current;
    }

    private static void damage(Mob mob, Player player) {
        DamageSource generic = mob.level().damageSources().generic();
        if (mob instanceof EnderDragon dragon) {
            // Dragons accept player-caused damage and apply a different multiplier to body hits.
            dragon.hurt(dragon.head, new DamageSource(generic.typeHolder(), player), 1.0F);
        } else {
            mob.hurt(generic, 1.0F);
        }
    }
}
