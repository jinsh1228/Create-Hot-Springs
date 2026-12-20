package net.createhotsprings.spring;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A spring's type and name, worked out from its analysis by the Mineral Spring Analysis Guidelines (Ministry of the Environment, 2014
 * revision): the therapeutic thresholds, the ions of 20 milli-equivalent percent or more, the special constituents named with "bearing",
 * and the liquid, tonicity and temperature classes.
 */
public record SpringClassification(
    double dissolvedSolids,
    double totalSulfur,
    boolean hydrogenSulfideType,
    boolean therapeutic,
    Set<SpringType> types,
    List<Constituent> cations,
    List<Constituent> anions,
    List<Special> specials,
    Liquid liquid,
    Tonicity tonicity,
    Temperature temperature
) {
    /** Therapeutic thresholds per kilogram. */
    public static final double THERAPEUTIC_KELVIN = 298.15;
    public static final double SALT_MILLIGRAMS = 1000;
    public static final double CARBON_DIOXIDE_MILLIGRAMS = 1000;
    public static final double IRON_MILLIGRAMS = 20;
    public static final double HYDROGEN_MILLIGRAMS = 1;
    public static final double IODIDE_MILLIGRAMS = 10;
    public static final double SULFUR_MILLIGRAMS = 2;
    /** 30 × 10⁻¹⁰ Ci. */
    public static final double RADON_BECQUERELS = 111;
    /** Ions of this share of their sign's milli-equivalents or more are named. */
    public static final double NAMED_SHARE = 0.2;

    private static final String KEY = "spring." + CreateHotSprings.MOD_ID + ".";
    private static final double SULFUR_MOLAR_MASS = 32.06;

    /** Special constituents in the order the name lists them. */
    public enum Special {
        ACIDIC("acidic", SpringType.ACIDIC),
        CARBON_DIOXIDE("carbon_dioxide", SpringType.CARBON_DIOXIDE),
        FERROUS_IRON("ferrous_iron", SpringType.IRON),
        FERRIC_IRON("ferric_iron", SpringType.IRON),
        IODINE("iodine", SpringType.IODINE),
        SULFUR("sulfur", SpringType.SULFUR),
        RADIOACTIVE("radioactive", SpringType.RADIOACTIVE);

        private final String id;
        private final SpringType type;

        Special(String id, SpringType type) {
            this.id = id;
            this.type = type;
        }

        public SpringType type() {
            return type;
        }

        public Component noun() {
            return Component.translatable(KEY + "special." + id);
        }
    }

    /** By the pH where the water rises. */
    public enum Liquid {
        ACIDIC("acidic"),
        WEAKLY_ACIDIC("weakly_acidic"),
        NEUTRAL("neutral"),
        WEAKLY_ALKALINE("weakly_alkaline"),
        ALKALINE("alkaline");

        private final String id;

        Liquid(String id) {
            this.id = id;
        }

        public static Liquid of(double ph) {
            if (ph < 3) {
                return ACIDIC;
            }
            if (ph < 6) {
                return WEAKLY_ACIDIC;
            }
            if (ph < 7.5) {
                return NEUTRAL;
            }
            if (ph < 8.5) {
                return WEAKLY_ALKALINE;
            }
            return ALKALINE;
        }

        public Component displayName() {
            return Component.translatable(KEY + "liquid." + id);
        }
    }

    /** By the dissolved solids, which stand in for the freezing point. */
    public enum Tonicity {
        HYPOTONIC("hypotonic"),
        ISOTONIC("isotonic"),
        HYPERTONIC("hypertonic");

        private final String id;

        Tonicity(String id) {
            this.id = id;
        }

        public static Tonicity of(double dissolvedSolids) {
            if (dissolvedSolids < 8000) {
                return HYPOTONIC;
            }
            if (dissolvedSolids < 10000) {
                return ISOTONIC;
            }
            return HYPERTONIC;
        }

        public Component displayName() {
            return Component.translatable(KEY + "tonicity." + id);
        }
    }

    /** By the temperature where the water rises. */
    public enum Temperature {
        COLD("cold"),
        LOW("low"),
        WARM("warm"),
        HOT("hot");

        private final String id;

        Temperature(String id) {
            this.id = id;
        }

        public static Temperature of(double kelvin) {
            // To the hundredth of a degree a spring is stored to: 25.00 °C, kept as a float a hair under 298.15 K, is not cold.
            double celsius = Math.round((kelvin - 273.15) * 100) / 100.0;
            if (celsius < 25) {
                return COLD;
            }
            if (celsius < 34) {
                return LOW;
            }
            if (celsius < 42) {
                return WARM;
            }
            return HOT;
        }

        public Component displayName() {
            return Component.translatable(KEY + "temperature." + id);
        }
    }

    public static SpringClassification of(SpringData spring) {
        double dissolved = 0;
        for (var entry : spring.constituents().entrySet()) {
            var kind = entry.getKey().kind();
            if (kind == Constituent.Kind.CATION || kind == Constituent.Kind.ANION || kind == Constituent.Kind.UNDISSOCIATED) {
                dissolved += entry.getValue();
            }
        }
        double hydrosulfideMoles = spring.amount(Constituent.HYDROSULFIDE) / Constituent.HYDROSULFIDE.molarMass();
        double hydrogenSulfideMoles = spring.amount(Constituent.HYDROGEN_SULFIDE) / Constituent.HYDROGEN_SULFIDE.molarMass();
        double thiosulfateMoles = spring.amount(Constituent.THIOSULFATE) / Constituent.THIOSULFATE.molarMass();
        double sulfur = SULFUR_MOLAR_MASS * (hydrosulfideMoles + hydrogenSulfideMoles + 2 * thiosulfateMoles);
        double ferrous = spring.amount(Constituent.FERROUS);
        double ferric = spring.amount(Constituent.FERRIC);

        var specials = new ArrayList<Special>();
        if (spring.amount(Constituent.HYDROGEN) >= HYDROGEN_MILLIGRAMS) {
            specials.add(Special.ACIDIC);
        }
        if (spring.amount(Constituent.CARBON_DIOXIDE) >= CARBON_DIOXIDE_MILLIGRAMS) {
            specials.add(Special.CARBON_DIOXIDE);
        }
        if (ferrous + ferric >= IRON_MILLIGRAMS) {
            specials.add(ferrous >= ferric ? Special.FERROUS_IRON : Special.FERRIC_IRON);
        }
        if (spring.amount(Constituent.IODIDE) >= IODIDE_MILLIGRAMS) {
            specials.add(Special.IODINE);
        }
        if (sulfur >= SULFUR_MILLIGRAMS) {
            specials.add(Special.SULFUR);
        }
        if (spring.amount(Constituent.RADON) >= RADON_BECQUERELS) {
            specials.add(Special.RADIOACTIVE);
        }

        boolean salt = dissolved >= SALT_MILLIGRAMS;
        var cations = salt ? named(spring, Constituent.Kind.CATION) : List.<Constituent>of();
        var anions = salt ? named(spring, Constituent.Kind.ANION) : List.<Constituent>of();
        var types = EnumSet.noneOf(SpringType.class);
        for (var anion : anions) {
            switch (anion) {
                case CHLORIDE -> types.add(SpringType.CHLORIDE);
                case HYDROGEN_CARBONATE -> types.add(SpringType.HYDROGEN_CARBONATE);
                case SULFATE -> types.add(SpringType.SULFATE);
                default -> { }
            }
        }
        for (var special : specials) {
            types.add(special.type());
        }
        boolean warm = Temperature.of(spring.sourceKelvin()) != Temperature.COLD;
        if (!salt && specials.isEmpty() && warm) {
            types.add(SpringType.SIMPLE);
        }
        boolean therapeutic = warm || salt || !specials.isEmpty();
        return new SpringClassification(dissolved, sulfur, sulfur >= SULFUR_MILLIGRAMS && hydrogenSulfideMoles > hydrosulfideMoles + thiosulfateMoles,
            therapeutic, Set.copyOf(types), cations, anions, List.copyOf(specials),
            Liquid.of(spring.ph()), Tonicity.of(dissolved), Temperature.of(spring.sourceKelvin()));
    }

    /** The ions of one sign at 20 mval% or more, most first. Hydrogen ions are named as "acidic" instead. */
    private static List<Constituent> named(SpringData spring, Constituent.Kind kind) {
        var ions = new ArrayList<Constituent>();
        double total = 0;
        for (var constituent : Constituent.values()) {
            if (constituent.kind() == kind && constituent != Constituent.HYDROGEN) {
                total += constituent.milliEquivalents(spring.amount(constituent));
                ions.add(constituent);
            }
        }
        Comparator<Constituent> byShare = Comparator.comparingDouble(ion -> ion.milliEquivalents(spring.amount(ion)));
        ions.sort(byShare.reversed());
        if (total <= 0) {
            return List.of();
        }
        var named = new ArrayList<Constituent>();
        for (var ion : ions) {
            if (ion.milliEquivalents(spring.amount(ion)) / total >= NAMED_SHARE) {
                named.add(ion);
            }
        }
        if (named.isEmpty()) {
            named.add(ions.getFirst());
        }
        return List.copyOf(named);
    }

    /** The spring name with its classes, such as 含硫黄－ナトリウム－塩化物泉（硫化水素型）（低張性中性高温泉）. */
    public Component fullName() {
        return Component.translatable(KEY + "name.full", name(), tonicity.displayName(), liquid.displayName(), temperature.displayName());
    }

    /** The spring name alone, such as ナトリウム－塩化物泉. */
    public Component name() {
        if (!therapeutic) {
            return Component.translatable(KEY + "name.not_therapeutic");
        }
        MutableComponent name;
        if (!cations.isEmpty()) {
            name = Component.translatable(KEY + "name.salt", prefix(), ions(cations), ions(anions));
        } else if (specials.isEmpty()) {
            boolean cold = temperature == Temperature.COLD;
            String simple = liquid == Liquid.ALKALINE ? "name.alkaline_simple" : "name.simple";
            name = Component.translatable(KEY + simple + (cold ? "_cold" : ""));
        } else {
            name = Component.translatable(KEY + (temperature == Temperature.COLD ? "name.simple_special_cold" : "name.simple_special"), join(nouns(specials)));
        }
        return hydrogenSulfideType ? Component.translatable(KEY + "name.hydrogen_sulfide_type", name) : name;
    }

    private Component prefix() {
        if (specials.isEmpty()) {
            return Component.empty();
        }
        var bearing = new ArrayList<Special>(specials);
        boolean acidic = bearing.remove(Special.ACIDIC);
        Component part;
        if (bearing.isEmpty()) {
            part = Special.ACIDIC.noun();
        } else {
            var bearingPart = Component.translatable(KEY + "name.bearing", join(nouns(bearing)));
            part = acidic ? Component.translatable(KEY + "name.acidic_and", bearingPart) : bearingPart;
        }
        return Component.translatable(KEY + "name.prefix", part);
    }

    private static List<Component> nouns(List<Special> specials) {
        var nouns = new ArrayList<Component>();
        for (var special : specials) {
            nouns.add(special.noun());
        }
        return nouns;
    }

    private static Component ions(List<Constituent> ions) {
        var parts = new ArrayList<Component>();
        for (var ion : ions) {
            parts.add(Component.translatable(KEY + "ion." + ion.getSerializedName()));
        }
        return join(parts, "name.ion_join");
    }

    private static Component join(List<Component> parts) {
        return join(parts, "name.join");
    }

    private static Component join(List<Component> parts, String separator) {
        var joined = Component.empty();
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                joined.append(Component.translatable(KEY + separator));
            }
            joined.append(parts.get(index));
        }
        return joined;
    }
}
