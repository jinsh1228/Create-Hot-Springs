package net.createhotsprings.spa;

import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/** How long a bather has been in an electric bath and on a stone bath without a rest. It is not saved. */
public final class SpaState {
    /** The longest a massage by jets or by electricity lasts: five minutes. */
    public static final int LOOSENED_TICKS = 6000;
    /** Every tick in the jet or the current leaves this many ticks of the effect. */
    public static final int LOOSENED_PER_TICK = 5;

    public int electricTicks;
    public long lastElectric = Long.MIN_VALUE / 2;
    public double sweat;
    public long lastStone = Long.MIN_VALUE / 2;
    public int strokes;

    /** {@code ticks} more of a massage: the effect grows with the time spent, up to {@link #LOOSENED_TICKS}. */
    public static void knead(LivingEntity body, int amplifier, int ticks) {
        var now = body.getEffect(HSMobEffects.LOOSENED);
        int left = now == null ? 0 : now.getDuration();
        if (now != null && now.getAmplifier() > amplifier) {
            return;
        }
        // The effect itself runs down by the ticks since the last call.
        int next = Math.min(LOOSENED_TICKS, left + ticks * (LOOSENED_PER_TICK + 1));
        body.addEffect(new MobEffectInstance(HSMobEffects.LOOSENED, next, amplifier, true, true));
    }
}
