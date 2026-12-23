package net.createhotsprings.compat;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Cold Sweat, when it is installed: a warm bath of any water leaves Warmth, longer the longer the soak, and Warmth keeps the body from freezing.
 * Only the ids of Cold Sweat's attributes are used, so nothing here needs its classes.
 */
public final class ColdSweat {
    public static final String MOD_ID = "cold_sweat";
    /** The longest Warmth a bath leaves with Cold Sweat. */
    public static final int MAX_WARMTH = 12000;
    /** Every tick in the bath leaves this many ticks of Warmth: the most after {@link Bathing#FULL_SOAK}. */
    private static final int WARMTH_PER_TICK = MAX_WARMTH / Bathing.FULL_SOAK;

    /** Near the most, Warmth is topped up only once this much has run out, not sent to the client at every look. */
    private static final int TOP_UP = 60;

    private ColdSweat() { }

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    /**
     * Makes {@code warmth} hold off Cold Sweat's cold: full dampening stops the cold from lowering the body temperature and lets a chilled body
     * recover, full resistance takes away the damage and symptoms of a body still cold. Heat is left alone.
     */
    public static MobEffect protect(MobEffect warmth) {
        return shield(warmth, "cold", "effect.warmth");
    }

    /**
     * The same against Cold Sweat's heat: the body temperature stops rising in any heat and falls back to normal, and a body still too hot takes
     * no damage. Cold is left alone.
     */
    public static MobEffect cool(MobEffect cooled) {
        return shield(cooled, "heat", "effect.cooled");
    }

    private static MobEffect shield(MobEffect effect, String side, String modifier) {
        if (isLoaded()) {
            for (var trait : new String[] {"_dampening", "_resistance"}) {
                effect.addAttributeModifier(DeferredHolder.create(Registries.ATTRIBUTE, ResourceLocation.fromNamespaceAndPath(MOD_ID, side + trait)),
                    CreateHotSprings.id(modifier), 1, AttributeModifier.Operation.ADD_VALUE);
            }
        }
        return effect;
    }

    /** {@code player} drank something ice-cold that keeps the heat off for {@code ticks}. Without Cold Sweat there is no heat to keep off. */
    public static void drinkCold(Player player, int ticks) {
        if (isLoaded()) {
            player.addEffect(new MobEffectInstance(HSMobEffects.COOLED, ticks));
        }
    }

    /** {@code player} soaked for {@code ticks} more. Water too cool for the afterglow does not warm; a foot bath warms at its share. */
    public static void soak(Player player, Bathing.Conditions conditions, int ticks, boolean foot) {
        if (!isLoaded() || conditions.band() == Bathing.Band.COOL) {
            return;
        }
        var warmth = player.getEffect(HSMobEffects.WARMTH);
        int left = warmth == null ? 0 : warmth.getDuration();
        if (left > MAX_WARMTH - TOP_UP) {
            return;
        }
        // The time that ran out during these ticks is given back, so Warmth only grows in the water.
        double gained = ticks * (1 + WARMTH_PER_TICK * (foot ? Bathing.FOOT_BATH : 1));
        int next = (int) Math.min(MAX_WARMTH, left + gained);
        if (next > left && (warmth == null || !warmth.isInfiniteDuration())) {
            player.addEffect(new MobEffectInstance(HSMobEffects.WARMTH, next));
        }
    }

    /** The Warmth of a chloride spring, which outlasts {@link #MAX_WARMTH} only without Cold Sweat. */
    public static int limit(int warmth) {
        return isLoaded() ? Math.min(MAX_WARMTH, warmth) : warmth;
    }
}
