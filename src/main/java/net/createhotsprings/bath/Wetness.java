package net.createhotsprings.bath;

import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * How wet a player looks. Clients are not told of the effects of other players, so the time at which {@link HSMobEffects#WET} runs out goes to
 * all who see the player, once when it begins and once when it ends. It changes nothing but the look.
 */
public final class Wetness {
    /** The time of a player who never dries. */
    private static final long NEVER = Long.MAX_VALUE;
    /** Ticks before the end from which on the body dries visibly, and how wet it still looks at the very end. */
    private static final float DRYING = 1800;
    private static final float DAMP = .3f;

    private Wetness() {
    }

    public static void onAdded(MobEffectEvent.Added event) {
        if (event.getEffectInstance() == null || !event.getEffectInstance().is(HSMobEffects.WET)) {
            return;
        }
        // The longer one of the two holds.
        var old = event.getOldEffectInstance();
        show(event.getEntity(), old != null && lasts(old) > lasts(event.getEffectInstance()) ? old : event.getEffectInstance());
    }

    public static void onRemoved(MobEffectEvent.Remove event) {
        if (event.getEffect().is(HSMobEffects.WET)) {
            show(event.getEntity(), null);
        }
    }

    public static void onExpired(MobEffectEvent.Expired event) {
        if (event.getEffectInstance() != null && event.getEffectInstance().is(HSMobEffects.WET)) {
            show(event.getEntity(), null);
        }
    }

    /** The effect is saved with the player, the look is not. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        show(event.getEntity(), event.getEntity().getEffect(HSMobEffects.WET));
    }

    private static long lasts(MobEffectInstance effect) {
        return effect.isInfiniteDuration() ? NEVER : effect.getDuration();
    }

    private static void show(LivingEntity entity, MobEffectInstance effect) {
        if (!(entity instanceof Player player) || player.level().isClientSide) {
            return;
        }
        if (effect == null) {
            if (player.hasData(HSAttachments.WET_UNTIL)) {
                player.removeData(HSAttachments.WET_UNTIL);
            }
        } else {
            player.setData(HSAttachments.WET_UNTIL, effect.isInfiniteDuration() ? NEVER : player.level().getGameTime() + effect.getDuration());
        }
    }

    /** How wet {@code player} looks now, 0 (dry) to 1. Known on both sides. */
    public static float of(Player player) {
        if (!player.hasData(HSAttachments.WET_UNTIL)) {
            return 0;
        }
        return at(player.getData(HSAttachments.WET_UNTIL) - player.level().getGameTime());
    }

    /** The look with {@code left} ticks to go. */
    public static float at(long left) {
        return left <= 0 ? 0 : DAMP + (1 - DAMP) * Mth.clamp(left / DRYING, 0, 1);
    }
}
