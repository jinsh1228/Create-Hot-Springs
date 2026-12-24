package net.createhotsprings.bath;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringType;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * What soaking in a bath does (DESIGN.md 9): effects while in the water, the effects left when the bather gets out, which grow with the time
 * soaked (the most after {@link #FULL_SOAK}), and what water too cool or too hot does. Spring types are worked out from the bath water as it
 * is, so added water weakens them. These are game effects, not medical ones.
 */
public final class Bathing {
    /** Ticks of soaking that give the full effects. */
    public static final int FULL_SOAK = 2400;
    /** Shorter soaks leave no effects behind. */
    public static final int MIN_SOAK = 200;
    /** Ticks out of the water that end a soak. */
    public static final int LEAVE_TICKS = 20;
    /** The longest afterglow, before the spring types and the temperature lengthen it. */
    public static final int AFTERGLOW_TICKS = 12000;
    /** Hunger runs at this share during the afterglow. */
    public static final double AFTERGLOW_HUNGER = 0.75;
    /** Ticks at a comfortable temperature before a bather overheats. */
    public static final int OVERHEAT_TICKS = 7200;
    /** Elapsed ticks between damage pulses at overheating III. */
    public static final int OVERHEAT_DAMAGE_INTERVAL = 40;
    /** Hypertonic water overheats sooner. */
    public static final double HYPERTONIC_OVERHEAT = 0.75;
    /** Acidic and sulfur water roughens the skin after this long. */
    public static final int ROUGH_SKIN_TICKS = 2400;
    /** Ticks of radiant skin that hydrogen carbonate, acidic and sulfur water leave after a full soak, at the threshold. */
    public static final int BEAUTY_TICKS = 6000;
    /** Player data: the game time until which long-soak debuffs are protected from cleansing. */
    private static final String SOAK_DEBUFF = "chs_soak_debuff";
    /** Only spring water flowing through untreated (源泉かけ流し) makes the effects last this much longer. */
    public static final double SOURCE_FLOWING = 1.25;
    /** Above these residual chlorine levels (mg/L) the smell of chlorine shortens the afterglow to these shares. */
    public static final double CHLORINE_SMELL = 1;
    public static final double CHLORINE_SMELL_AFTERGLOW = 0.75;
    public static final double STRONG_CHLORINE_SMELL = 3;
    public static final double STRONG_CHLORINE_SMELL_AFTERGLOW = 0.5;
    /**
     * A foot bath (water less than {@link BathSpoutBlockEntity#SOAK_DEPTH} over the feet) never overheats or roughens the skin and gives no
     * regeneration; it leaves the afterglow (and the warmth and cool of chloride and hydrogen carbonate water) at this share.
     */
    public static final double FOOT_BATH = 0.5;

    /** Five minutes of Luck from a full hinoki bath. */
    public static final int HINOKI_LUCK_TICKS = 6000;

    /** The spring types kind to the skin. */
    private static final List<SpringType> BEAUTY = List.of(SpringType.HYDROGEN_CARBONATE, SpringType.ACIDIC, SpringType.SULFUR);

    private Bathing() { }

    /** The temperature bands of DESIGN.md 9.2. */
    public enum Band {
        COOL("cool", 34, 0.5, Double.POSITIVE_INFINITY, 0.5),
        MILD("mild", 38, 0.8, 2, 1.25),
        COMFORTABLE("comfortable", 42, 1, 1, 1),
        HOT("hot", 44, 1.2, 0.5, 0.6),
        TOO_HOT("too_hot", 48, 1.2, 0.25, 0.6),
        SCALDING("scalding", Double.POSITIVE_INFINITY, 1.2, 0.25, 0.6);

        private final String id;
        private final double belowCelsius;
        private final double strength;
        private final double overheat;
        private final double carbonDioxide;

        Band(String id, double belowCelsius, double strength, double overheat, double carbonDioxide) {
            this.id = id;
            this.belowCelsius = belowCelsius;
            this.strength = strength;
            this.overheat = overheat;
            this.carbonDioxide = carbonDioxide;
        }

        public static Band of(double kelvin) {
            double celsius = kelvin - 273.15;
            for (var band : values()) {
                if (celsius < band.belowCelsius) {
                    return band;
                }
            }
            return SCALDING;
        }

        /** How long the spring types' effects last, against a comfortable bath. */
        public double strength() {
            return strength;
        }

        /** How long until overheating, against a comfortable bath. */
        public double overheat() {
            return overheat;
        }

        /** The carbon dioxide spring's own scale: strongest in a mild bath, weaker as the gas leaves hotter water. */
        public double carbonDioxide() {
            return carbonDioxide;
        }

        public Component displayName() {
            return Component.translatable(CreateHotSprings.MOD_ID + ".bath.band." + id);
        }
    }

    /**
     * What the bath water does: its temperature, whether it meets the therapeutic standard, its spring types and how many times each type's
     * threshold it holds.
     */
    public record Conditions(double kelvin, boolean therapeutic, Set<SpringType> types, Map<SpringType, Double> ratios, boolean hypertonic,
        boolean hydrogenSulfideType, BathHygiene.Quality quality, double chlorine, boolean sourceFlowing) {
        public static final Conditions NONE = new Conditions(BathWater.PLAIN_WATER_SOURCE_KELVIN, false, Set.of(), Map.of(), false, false,
            BathHygiene.Quality.FRESH, 0, false);

        public static Conditions of(BathWater water) {
            return of(water, false);
        }

        /** {@code sourceFlowing}: only spring water flows through the bath, untreated. */
        public static Conditions of(BathWater water, boolean sourceFlowing) {
            var analysis = water.analysis();
            if (analysis.isEmpty()) {
                return new Conditions(water.kelvin(), false, Set.of(), Map.of(), false, false, water.quality(), water.chlorine(), false);
            }
            var spring = analysis.get();
            var classification = SpringClassification.of(spring);
            var ratios = new EnumMap<SpringType, Double>(SpringType.class);
            for (var type : classification.types()) {
                ratios.put(type, ratio(spring, classification, type));
            }
            return new Conditions(water.kelvin(), classification.therapeutic(), classification.types(), Map.copyOf(ratios),
                classification.tonicity() == SpringClassification.Tonicity.HYPERTONIC, classification.hydrogenSulfideType(), water.quality(),
                water.chlorine(), sourceFlowing);
        }

        /** How many times its type's threshold {@code spring} holds. */
        public static double ratio(SpringData spring, SpringClassification classification, SpringType type) {
            return switch (type) {
                case SIMPLE -> 1;
                case CHLORIDE, HYDROGEN_CARBONATE, SULFATE -> classification.dissolvedSolids() / SpringClassification.SALT_MILLIGRAMS;
                case CARBON_DIOXIDE -> spring.amount(Constituent.CARBON_DIOXIDE) / SpringClassification.CARBON_DIOXIDE_MILLIGRAMS;
                case IRON -> (spring.amount(Constituent.FERROUS) + spring.amount(Constituent.FERRIC)) / SpringClassification.IRON_MILLIGRAMS;
                case ACIDIC -> spring.amount(Constituent.HYDROGEN) / SpringClassification.HYDROGEN_MILLIGRAMS;
                case IODINE -> spring.amount(Constituent.IODIDE) / SpringClassification.IODIDE_MILLIGRAMS;
                case SULFUR -> classification.totalSulfur() / SpringClassification.SULFUR_MILLIGRAMS;
                case RADIOACTIVE -> spring.amount(Constituent.RADON) / SpringClassification.RADON_BECQUERELS;
            };
        }

        /** 0 at the threshold, up to 3 at eight times it. */
        public static double strength(double ratio) {
            return Math.clamp(Math.log(Math.max(ratio, 1)) / Math.log(2), 0, 3);
        }

        /** Whether the water gives the therapeutic effects: a therapeutic spring that has not rotted. */
        public boolean healing() {
            return therapeutic && quality != BathHygiene.Quality.ROTTEN;
        }

        public boolean regenerating() {
            return healing() && band() == Band.COMFORTABLE;
        }

        public boolean rotten() {
            return quality == BathHygiene.Quality.ROTTEN;
        }

        /** How the state of the water lengthens or shortens the effects: murky water halves them, spring water flowing through adds a quarter. */
        public double care() {
            return quality.effects() * (sourceFlowing ? SOURCE_FLOWING : 1);
        }

        /** The smell of too much chlorine shortens the afterglow. */
        public double chlorineSmell() {
            return chlorine > STRONG_CHLORINE_SMELL ? STRONG_CHLORINE_SMELL_AFTERGLOW : chlorine > CHLORINE_SMELL ? CHLORINE_SMELL_AFTERGLOW : 1;
        }

        public Band band() {
            return Band.of(kelvin);
        }

        public boolean has(SpringType type) {
            return healing() && types.contains(type);
        }

        /** 0 at the threshold, up to 3 at eight times it. */
        public double strength(SpringType type) {
            return strength(ratios.getOrDefault(type, 1.0));
        }

        /** Effects last up to twice as long for strong water. */
        public double durationScale(SpringType type) {
            return 1 + strength(type) / 3;
        }

        /** Level II at eight times the threshold. */
        public int amplifier(SpringType type) {
            return strength(type) >= 3 ? 1 : 0;
        }

        /** Ticks of soaking at which the bather overheats; never in cool water. */
        public double overheatTicks() {
            return OVERHEAT_TICKS * band().overheat() * (hypertonic ? HYPERTONIC_OVERHEAT : 1);
        }
    }

    /** A bather's soak in progress. */
    public static final class State {
        private int soakTicks;
        /** Whether any of this soak was a full bath, not only a foot bath. */
        private boolean full;
        private long lastSoak = Long.MIN_VALUE;
        private Conditions conditions = Conditions.NONE;
        private float lastExhaustion;
        private int overheatStage;
        /** Regeneration owned by the bath, also tracked for animals and villagers. */
        private MobEffectInstance bathRegeneration;
        private MobEffectInstance applyingRegeneration;

        public int soakTicks() {
            return soakTicks;
        }

        public Conditions conditions() {
            return conditions;
        }

        public float lastExhaustion() {
            return lastExhaustion;
        }

        public void setLastExhaustion(float lastExhaustion) {
            this.lastExhaustion = lastExhaustion;
        }

        public boolean full() {
            return full;
        }

        /** Whether one of the mod's waters, a bath or a stream, has the bather in it now. */
        public boolean soaking(long now) {
            return soakTicks > 0 && now - lastSoak <= LEAVE_TICKS;
        }

        void reset() {
            full = false;
            soakTicks = 0;
            lastSoak = Long.MIN_VALUE;
            conditions = Conditions.NONE;
            overheatStage = 0;
        }
    }

    /** {@code player} soaked for {@code ticks} more in water of {@code conditions}, up to the shoulders. */
    public static void soak(Player player, Conditions conditions, int ticks, long now) {
        soak(player, conditions, ticks, now, false);
    }

    /** {@code player} soaked for {@code ticks} more in water of {@code conditions}: only the feet when {@code foot}. */
    public static void soak(Player player, Conditions conditions, int ticks, long now, boolean foot) {
        soak(player, conditions, ticks, now, foot, false);
    }

    /** A full hinoki bath also grants Luck while the water has not rotted. */
    public static void soak(Player player, Conditions conditions, int ticks, long now, boolean foot, boolean hinoki) {
        if (hinoki && !foot && !conditions.rotten()) {
            var luck = player.getEffect(MobEffects.LUCK);
            if (luck == null || luck.getAmplifier() == 0 && !luck.isInfiniteDuration() && luck.getDuration() < HINOKI_LUCK_TICKS) {
                player.addEffect(new MobEffectInstance(MobEffects.LUCK, HINOKI_LUCK_TICKS, 0));
            }
        }
        var state = player.getData(HSAttachments.BATHING);
        if (state.soakTicks > 0 && now - state.lastSoak > LEAVE_TICKS) {
            finish(player, state);
        }
        if (state.soakTicks == 0) {
            getIn(player, conditions, foot);
            if (!foot) {
                Chill.bathed(player);
            }
            net.createhotsprings.registry.HSAdvancements.grant(player, net.createhotsprings.registry.HSAdvancements.SOAK);
            for (var type : conditions.types()) {
                net.createhotsprings.registry.HSAdvancements.grant(player, net.createhotsprings.registry.HSAdvancements.ALL_BATHED, "soak_" + type.id());
            }
        }
        int before = state.soakTicks;
        state.soakTicks += ticks;
        state.lastSoak = now;
        state.conditions = conditions;
        state.full |= !foot;
        whileIn(player, state, conditions, before, state.soakTicks, foot);
        net.createhotsprings.compat.ColdSweat.soak(player, conditions, ticks, foot);
        if (!foot) {
            net.createhotsprings.sauna.Sweat.plunged(player);
        }
        net.createhotsprings.sauna.Totonou.plunge(player, conditions, ticks, now, foot);
    }

    /**
     * An animal or villager soaking (DESIGN.md 14): healing water regenerates it, rotten water poisons it and too hot water scalds it. Nothing
     * is left behind when it gets out.
     */
    public static void soakAnimal(LivingEntity animal, Conditions conditions, int ticks, long now) {
        var band = conditions.band();
        updateRegeneration(animal, animal.getData(HSAttachments.BATHING), conditions.regenerating(), 0);
        if (conditions.rotten()) {
            refresh(animal, MobEffects.POISON, 100, 0, 40);
        }
        if (band == Band.TOO_HOT && now / 60 != (now - ticks) / 60) {
            animal.hurt(scald(animal), 1);
        } else if (band == Band.SCALDING && now / 20 != (now - ticks) / 20) {
            animal.hurt(scald(animal), scaldDamage(conditions.kelvin()));
        }
    }

    /** Ends the soak of a bather who has been out of the water a moment. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide || !player.hasData(HSAttachments.BATHING)) {
            return;
        }
        var state = player.getData(HSAttachments.BATHING);
        if (state.soakTicks > 0 && player.level().getGameTime() - state.lastSoak > LEAVE_TICKS) {
            finish(player, state);
        }
    }

    /** Getting into a bath clears every harmful effect (a foot bath only poison and wither in the right water); sulfur water clears withering too. Rotten water poisons and sickens. */
    private static void getIn(Player player, Conditions conditions, boolean foot) {
        if (conditions.rotten()) {
            rot(player);
            return;
        }
        if (!foot) {
            // Getting into the water of a bath washes every harmful effect away.
            // The debuffs a long soak itself causes are not washed away.
            for (var effect : List.copyOf(player.getActiveEffects())) {
                var type = effect.getEffect();
                if (type.value().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL && !type.equals(HSMobEffects.OVERHEATED)
                        && !type.equals(HSMobEffects.CHILL)
                        && !isSoakDebuff(player, type)) {
                    player.removeEffect(effect.getEffect());
                }
            }
        }
        if (conditions.has(SpringType.ACIDIC) || conditions.has(SpringType.SULFUR)) {
            player.removeEffect(MobEffects.POISON);
        }
        if (conditions.has(SpringType.SULFUR)) {
            player.removeEffect(MobEffects.WITHER);
        }
    }

    /** Whether cleansing by a bath or drinking should leave a long-soak debuff in place. */
    public static boolean isSoakDebuff(Player player, Holder<MobEffect> effect) {
        return player.level().getGameTime() < player.getPersistentData().getLong(SOAK_DEBUFF)
            && (effect.equals(MobEffects.CONFUSION) || effect.equals(MobEffects.WEAKNESS)
                || effect.equals(MobEffects.MOVEMENT_SLOWDOWN) || effect.equals(MobEffects.DIG_SLOWDOWN));
    }

    private static void protectSoakDebuffs(Player player, int ticks) {
        var data = player.getPersistentData();
        data.putLong(SOAK_DEBUFF, Math.max(data.getLong(SOAK_DEBUFF), player.level().getGameTime() + ticks));
    }

    private static void whileIn(Player player, State state, Conditions conditions, int before, int soaked, boolean foot) {
        var band = conditions.band();
        if (conditions.rotten()) {
            rot(player);
        }
        float scaldDamage = 0;
        if (band == Band.TOO_HOT && crossed(before, soaked, 60)) {
            scaldDamage = 1;
        } else if (band == Band.SCALDING && crossed(before, soaked, 20)) {
            scaldDamage = scaldDamage(conditions.kelvin());
        }
        if (foot) {
            updateRegeneration(player, state, false, 0);
            state.overheatStage = 0;
            if (scaldDamage > 0) {
                player.hurt(scald(player), scaldDamage);
            }
            return;
        }

        double delay = conditions.overheatTicks();
        double third = delay * 2;
        int stage = soaked >= third ? 3 : soaked >= delay * 1.5 ? 2 : soaked >= delay ? 1 : 0;
        updateRegeneration(player, state, stage < 3 && conditions.regenerating(), conditions.has(SpringType.SULFATE) ? 1 : 0);
        if (conditions.has(SpringType.ACIDIC)) {
            player.removeEffect(MobEffects.POISON);
        }
        if (stage > 0) {
            refresh(player, HSMobEffects.OVERHEATED, 600, stage - 1, 200);
            protectSoakDebuffs(player, 700);
            refresh(player, MobEffects.MOVEMENT_SLOWDOWN, 200, 0, 100);
            refresh(player, MobEffects.WEAKNESS, 200, 0, 100);
            refresh(player, MobEffects.DIG_SLOWDOWN, 200, 0, 100);
            if (stage >= 2) {
                refresh(player, MobEffects.CONFUSION, 200, 0, 100);
            }
        }
        if ((conditions.has(SpringType.ACIDIC) || conditions.has(SpringType.SULFUR)) && soaked > ROUGH_SKIN_TICKS) {
            protectSoakDebuffs(player, 300);
            refresh(player, MobEffects.WEAKNESS, 200, 0, 100);
        }
        // The first pulse is at the III threshold, then every 40 elapsed soak ticks. Floor keeps fractional thresholds and sampling aligned.
        boolean overheatDamage = stage == 3 && (state.overheatStage != 3
            || Math.floor((soaked - third) / OVERHEAT_DAMAGE_INTERVAL) > Math.floor((before - third) / OVERHEAT_DAMAGE_INTERVAL));
        state.overheatStage = stage;
        if (scaldDamage > 0) {
            player.hurt(scald(player), scaldDamage + (overheatDamage ? 1 : 0));
        } else if (overheatDamage) {
            player.hurt(player.damageSources().generic(), 1);
        }
    }

    /** Ends {@code player}'s soak now, if they are soaking, and gives what it leaves behind. */
    public static void getOut(Player player) {
        var state = player.getData(HSAttachments.BATHING);
        if (state.soakTicks > 0) {
            finish(player, state);
        }
    }

    /** The effects a soak leaves behind. */
    private static void finish(Player player, State state) {
        var conditions = state.conditions;
        int soaked = state.soakTicks;
        boolean foot = !state.full;
        state.reset();
        if (!foot && soaked >= MIN_SOAK) {
            Chill.wet(player);
        }
        if (!conditions.healing() || soaked < MIN_SOAK || Chill.hasCold(player)) {
            return;
        }
        var band = conditions.band();
        // The share of a full soak, lengthened or shortened by the state of the water.
        double share = Math.min(1.0, soaked / (double) FULL_SOAK) * conditions.care() * (foot ? FOOT_BATH : 1);
        double afterglowScale = (conditions.has(SpringType.SIMPLE) ? 1.25 : 1) * (conditions.has(SpringType.CHLORIDE) ? 1.5 : 1);
        // Cool water leaves the bather chilled: no afterglow.
        int afterglow = band == Band.COOL ? 0
            : (int) Math.round(AFTERGLOW_TICKS * share * afterglowScale * band.strength() * conditions.chlorineSmell());
        if (afterglow > 0) {
            give(player, HSMobEffects.AFTERGLOW, afterglow, 0);
            state.setLastExhaustion(player.getFoodData().getExhaustionLevel());
            if (conditions.has(SpringType.CHLORIDE)) {
                give(player, HSMobEffects.WARMTH, net.createhotsprings.compat.ColdSweat.limit(afterglow), 0);
            }
            if (conditions.has(SpringType.HYDROGEN_CARBONATE)) {
                give(player, HSMobEffects.REFRESHED, net.createhotsprings.compat.ColdSweat.limit(afterglow), 0);
            }
        }
        if (foot) {
            return;
        }
        if (conditions.has(SpringType.SIMPLE) && player instanceof ServerPlayer server) {
            server.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        }
        if (conditions.has(SpringType.SULFATE)) {
            give(player, MobEffects.ABSORPTION, duration(conditions, SpringType.SULFATE, 2400, share, band.strength()), conditions.amplifier(SpringType.SULFATE));
        }
        if (conditions.has(SpringType.CARBON_DIOXIDE)) {
            int ticks = duration(conditions, SpringType.CARBON_DIOXIDE, 3600, share, band.carbonDioxide());
            give(player, HSMobEffects.LIGHTNESS, ticks, 1 + conditions.amplifier(SpringType.CARBON_DIOXIDE));
        }
        if (conditions.has(SpringType.SULFUR) && conditions.hydrogenSulfideType()) {
            give(player, HSMobEffects.LIGHTNESS, duration(conditions, SpringType.SULFUR, 2400, share, band.strength()), conditions.amplifier(SpringType.SULFUR));
        }
        if (conditions.has(SpringType.IRON)) {
            give(player, MobEffects.HEALTH_BOOST, duration(conditions, SpringType.IRON, 2400, share, band.strength()), conditions.amplifier(SpringType.IRON));
        }
        int beauty = 0;
        for (var type : BEAUTY) {
            // Acidic and sulfur water is good for the skin until it roughens it.
            if (conditions.has(type) && (type == SpringType.HYDROGEN_CARBONATE || soaked <= ROUGH_SKIN_TICKS)) {
                beauty = Math.max(beauty, duration(conditions, type, BEAUTY_TICKS, share, band.strength()));
            }
        }
        give(player, HSMobEffects.BEAUTY, beauty, 0);
        if (conditions.has(SpringType.IODINE)) {
            give(player, MobEffects.WATER_BREATHING, duration(conditions, SpringType.IODINE, 3600, share, band.strength()), 0);
        }
        if (conditions.has(SpringType.RADIOACTIVE)) {
            give(player, MobEffects.DAMAGE_RESISTANCE, duration(conditions, SpringType.RADIOACTIVE, 3600, share, band.strength()),
                conditions.amplifier(SpringType.RADIOACTIVE));
        }
    }

    /** Rotten water: nausea and poison while in it. */
    private static void rot(Player player) {
        refresh(player, MobEffects.CONFUSION, 200, 0, 100);
        refresh(player, MobEffects.POISON, 100, 0, 40);
    }

    private static int duration(Conditions conditions, SpringType type, int base, double share, double temperature) {
        return (int) Math.round(base * share * conditions.durationScale(type) * temperature);
    }

    /** Gives the effect unless the bather already has it longer or stronger. */
    private static void give(Player player, Holder<MobEffect> effect, int ticks, int amplifier) {
        if (ticks <= 0) {
            return;
        }
        var current = player.getEffect(effect);
        if (current != null && current.getAmplifier() >= amplifier && current.getDuration() >= ticks) {
            return;
        }
        player.addEffect(new MobEffectInstance(effect, ticks, amplifier));
    }

    /** External regeneration takes priority, including shorter beacon refreshes. */
    public static void onRegenerationApplicable(MobEffectEvent.Applicable event) {
        var entity = event.getEntity();
        if (entity.level().isClientSide || !event.getEffectInstance().getEffect().equals(MobEffects.REGENERATION)
                || !entity.hasData(HSAttachments.BATHING)) {
            return;
        }
        var state = entity.getData(HSAttachments.BATHING);
        if (state.bathRegeneration != null && event.getEffectInstance() != state.applyingRegeneration
                && event.getApplicationResult()) {
            // Applicable runs before vanilla reads and merges the active effect.
            stopRegeneration(entity, state);
        }
    }

    private static void stopRegeneration(LivingEntity entity, State state) {
        var owned = state.bathRegeneration;
        state.bathRegeneration = null;
        if (owned != null && entity.getEffect(MobEffects.REGENERATION) == owned) {
            entity.removeEffect(MobEffects.REGENERATION);
        }
    }

    private static void updateRegeneration(LivingEntity entity, State state, boolean allowed, int amplifier) {
        if (!allowed) {
            stopRegeneration(entity, state);
            return;
        }
        var current = entity.getEffect(MobEffects.REGENERATION);
        if (current != state.bathRegeneration) {
            state.bathRegeneration = null;
        }
        if (current != null && current != state.bathRegeneration) {
            return;
        }
        if (current != null && current.getAmplifier() != amplifier) {
            stopRegeneration(entity, state);
            current = null;
        }
        // Top up only when low so vanilla's duration-based healing ticks keep their pace.
        if (current == null || current.endsWithin(60)) {
            var next = new MobEffectInstance(MobEffects.REGENERATION, 200, amplifier, true, true);
            state.applyingRegeneration = next;
            try {
                if (entity.addEffect(next)) {
                    state.bathRegeneration = entity.getEffect(MobEffects.REGENERATION);
                }
            } finally {
                state.applyingRegeneration = null;
            }
        }
    }

    private static boolean refresh(LivingEntity entity, Holder<MobEffect> effect, int ticks, int amplifier, int below) {
        var current = entity.getEffect(effect);
        if (current == null || current.getAmplifier() < amplifier || current.getDuration() <= below) {
            return entity.addEffect(new MobEffectInstance(effect, ticks, amplifier, true, true));
        }
        return false;
    }

    private static boolean crossed(int before, int after, int every) {
        return after / every > before / every;
    }

    /** Damage per second in water of 48 °C and more: 1 (half a heart) at 50 °C and below, rising by 0.225 per degree to 10 (five hearts) at 90 °C. */
    public static float scaldDamage(double kelvin) {
        return (float) Math.max(1, 1 + (kelvin - 273.15 - 50) * 0.225);
    }

    private static DamageSource scald(LivingEntity entity) {
        return new DamageSource(entity.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HSMobEffects.SCALD));
    }
}
