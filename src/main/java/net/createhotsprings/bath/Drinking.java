package net.createhotsprings.bath;

import java.util.Set;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

/**
 * Drinking a sample of spring water (飲泉, DESIGN.md 9.3). The effects follow the drinking indications of the therapeutic spring types in the
 * Ministry of the Environment's 2014 revision: chloride, hydrogen carbonate, sulfate and carbon dioxide springs for the stomach and bowels,
 * hydrogen carbonate, sulfate, iodine and sulfur springs for the metabolism, iron springs for the blood; simple, acidic and radioactive
 * springs have none. These are game effects, not medical ones.
 */
public final class Drinking {
    /** Ticks before the next bottle can be drunk: a few cups a day is the rule at a real drinking fountain. */
    public static final int COOLDOWN = 1200;
    /** Food points and saturation the stomach springs give; carbon dioxide water gives twice the saturation. */
    public static final int STOMACH_FOOD = 2;
    public static final float STOMACH_SATURATION = 0.3f;
    /** Ticks of lightness (metabolism springs) and health boost (iron springs) at the threshold; up to twice as long for strong water. */
    public static final int LIGHTNESS_TICKS = 3600;
    public static final int HEALTH_BOOST_TICKS = 6000;
    /** The share of a spring's drinking effects that water drawn from a bath gives: a bottle from a bath is a taste, not a cure. */
    public static final double BATH_SHARE = 0.5;
    /** The chance that slightly dirty bath water upsets the stomach, and how long the nausea and poison last in ticks. */
    public static final float RISKY_CHANCE = 0.2f;
    public static final int RISKY_NAUSEA_TICKS = 200;
    public static final int DIRTY_NAUSEA_TICKS = 300;
    public static final int DIRTY_POISON_TICKS = 100;
    public static final int ROTTEN_NAUSEA_TICKS = 300;
    public static final int ROTTEN_POISON_TICKS = 200;
    /** Water below this pH is too acidic to drink. */
    public static final double ACID_PH = 3;

    private static final Set<SpringType> STOMACH = Set.of(SpringType.CHLORIDE, SpringType.HYDROGEN_CARBONATE, SpringType.SULFATE,
        SpringType.CARBON_DIOXIDE);
    private static final Set<SpringType> METABOLISM = Set.of(SpringType.HYDROGEN_CARBONATE, SpringType.SULFATE, SpringType.IODINE,
        SpringType.SULFUR);

    private Drinking() { }

    /** What drinking the water does, for its tooltip and for tests. */
    public enum Result {
        NONE,
        STOMACH,
        METABOLISM,
        BLOOD,
        TOO_ACIDIC,
        /** Bath water that is a little dirty: it may upset the stomach. */
        RISKY,
        /** Bath water that is dirty: it always upsets the stomach and poisons. */
        DIRTY,
        ROTTEN;

        public Component displayName() {
            return Component.translatable(CreateHotSprings.MOD_ID + ".drink." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /**
     * {@code player} drinks {@code spring}'s water; {@code treatment} is there when it was taken from a bath. Rotten bath water poisons, water
     * below pH 3 upsets the stomach, and murky water gives half the effects.
     */
    public static void drink(Player player, SpringData spring, Treatment treatment) {
        var quality = treatment == null ? BathHygiene.Quality.FRESH : BathHygiene.Quality.of(treatment.dirt(), treatment.bacteria());
        HSAdvancements.grant(player, HSAdvancements.DRINK);
        if (quality == BathHygiene.Quality.FRESH || quality == BathHygiene.Quality.GOOD) {
            for (var type : SpringClassification.of(spring).types()) {
                HSAdvancements.grant(player, HSAdvancements.ALL_DRUNK, "drink_" + type.id());
            }
        }
        if (quality == BathHygiene.Quality.MURKY || quality == BathHygiene.Quality.ROTTEN) {
            HSAdvancements.grant(player, HSAdvancements.BAD_WATER);
        }
        if (quality == BathHygiene.Quality.ROTTEN) {
            player.addEffect(new MobEffectInstance(MobEffects.POISON, ROTTEN_POISON_TICKS, 0));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, ROTTEN_NAUSEA_TICKS, 0));
            return;
        }
        if (quality == BathHygiene.Quality.MURKY) {
            player.addEffect(new MobEffectInstance(MobEffects.POISON, DIRTY_POISON_TICKS, 0));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, DIRTY_NAUSEA_TICKS, 0));
            return;
        }
        if (quality == BathHygiene.Quality.GOOD && player.getRandom().nextFloat() < RISKY_CHANCE) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, RISKY_NAUSEA_TICKS, 0));
        }
        if (spring.ph() < ACID_PH) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0));
            return;
        }
        var classification = SpringClassification.of(spring);
        if (!classification.therapeutic()) {
            return;
        }
        double care = treatment == null ? 1 : BATH_SHARE;
        var types = classification.types();
        if (types.stream().anyMatch(STOMACH::contains)) {
            player.removeEffect(MobEffects.HUNGER);
            if (!Bathing.isSoakDebuff(player, MobEffects.CONFUSION)) {
                player.removeEffect(MobEffects.CONFUSION);
            }
            float saturation = STOMACH_SATURATION * (types.contains(SpringType.CARBON_DIOXIDE) ? 2 : 1);
            player.getFoodData().eat((int) Math.round(STOMACH_FOOD * care), (float) (saturation * care));
        }
        double metabolism = strongest(spring, classification, METABOLISM);
        if (metabolism >= 0) {
            give(player, HSMobEffects.LIGHTNESS, (int) Math.round(LIGHTNESS_TICKS * (1 + metabolism / 3) * care));
        }
        if (types.contains(SpringType.IRON)) {
            double strength = Bathing.Conditions.strength(Bathing.Conditions.ratio(spring, classification, SpringType.IRON));
            give(player, MobEffects.HEALTH_BOOST, (int) Math.round(HEALTH_BOOST_TICKS * (1 + strength / 3) * care));
        }
    }

    /** The effects drinking the water gives, most notable first, for the tooltip. */
    public static Result result(SpringData spring, Treatment treatment) {
        var quality = treatment == null ? BathHygiene.Quality.FRESH : BathHygiene.Quality.of(treatment.dirt(), treatment.bacteria());
        if (quality == BathHygiene.Quality.ROTTEN) {
            return Result.ROTTEN;
        }
        if (quality == BathHygiene.Quality.MURKY) {
            return Result.DIRTY;
        }
        if (quality == BathHygiene.Quality.GOOD) {
            return Result.RISKY;
        }
        if (spring.ph() < ACID_PH) {
            return Result.TOO_ACIDIC;
        }
        var classification = SpringClassification.of(spring);
        if (!classification.therapeutic()) {
            return Result.NONE;
        }
        var types = classification.types();
        if (types.contains(SpringType.IRON)) {
            return Result.BLOOD;
        }
        if (types.stream().anyMatch(METABOLISM::contains)) {
            return Result.METABOLISM;
        }
        return types.stream().anyMatch(STOMACH::contains) ? Result.STOMACH : Result.NONE;
    }

    /** The strength of the strongest of {@code types} the water has, or −1 when it has none. */
    private static double strongest(SpringData spring, SpringClassification classification, Set<SpringType> types) {
        double best = -1;
        for (var type : classification.types()) {
            if (types.contains(type)) {
                best = Math.max(best, Bathing.Conditions.strength(Bathing.Conditions.ratio(spring, classification, type)));
            }
        }
        return best;
    }

    private static void give(Player player, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int ticks) {
        var current = player.getEffect(effect);
        if (ticks > 0 && (current == null || current.getDuration() < ticks)) {
            player.addEffect(new MobEffectInstance(effect, ticks, 0));
        }
    }
}
