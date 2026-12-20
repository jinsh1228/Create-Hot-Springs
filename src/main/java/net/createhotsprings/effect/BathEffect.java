package net.createhotsprings.effect;

import net.createhotsprings.bath.Bathing;
import net.createhotsprings.registry.HSAttachments;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * The effects a bath leaves on a bather. Each works every tick while it lasts: the afterglow slows hunger, warmth keeps the cold off and
 * the cool of a hydrogen carbonate spring puts out fire sooner. Overheating only slows its bearer, through its attribute.
 */
public class BathEffect extends MobEffect {
    public enum Kind {
        AFTERGLOW,
        WARMTH,
        REFRESHED,
        OVERHEATED,
        LIGHTNESS
    }

    private final Kind kind;

    public BathEffect(Kind kind, MobEffectCategory category, int color) {
        super(category, color);
        this.kind = kind;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return kind != Kind.OVERHEATED && kind != Kind.LIGHTNESS;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) {
            return true;
        }
        switch (kind) {
            case AFTERGLOW -> {
                if (entity instanceof Player player) {
                    slowHunger(player);
                }
            }
            case WARMTH -> entity.setTicksFrozen(0);
            case REFRESHED -> {
                int fire = entity.getRemainingFireTicks();
                if (fire > 0) {
                    entity.setRemainingFireTicks(fire - 1);
                }
            }
            default -> { }
        }
        return true;
    }

    /** Takes back the given share of the exhaustion added since the last tick, so hunger runs at {@link Bathing#AFTERGLOW_HUNGER}. */
    private static void slowHunger(Player player) {
        var state = player.getData(HSAttachments.BATHING);
        var food = player.getFoodData();
        float now = food.getExhaustionLevel();
        float last = state.lastExhaustion();
        // Exhaustion falls by 4 whenever it turns into lost saturation or food; only a rise since the last tick is new exhaustion.
        if (now > last) {
            now = last + (now - last) * (float) Bathing.AFTERGLOW_HUNGER;
            food.setExhaustion(now);
        }
        state.setLastExhaustion(now);
    }
}
