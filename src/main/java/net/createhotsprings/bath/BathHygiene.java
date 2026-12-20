package net.createhotsprings.bath;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.Constituent;
import net.minecraft.network.chat.Component;

/**
 * How bath water changes while it stands (DESIGN.md 11): it gives its heat to the air, gets dirty from bathers and from the open sky,
 * grows bacteria in warm dirty water, loses its residual chlorine, and its iron, iodide, gases and radon age. A spout runs this every
 * {@link #INTERVAL} ticks while it is loaded. Every rate is an exponential or a bounded step, so a step of any length stays within range.
 */
public final class BathHygiene {
    /** Ticks between updates of a bath. */
    public static final int INTERVAL = 20;
    /** The water never freezes or boils in a bath. */
    public static final double MIN_KELVIN = 274.15;
    public static final double MAX_KELVIN = 372.15;

    /**
     * Cooling per tick of a full one-deep bath under the open sky: a 3×3 bath at 42 °C falls to about 37 °C in half a day (12000 ticks)
     * in 15 °C air. Half as deep water cools half as fast; columns under a roof lose heat at {@link #ROOFED_COOLING} of the rate.
     */
    public static final double COOLING = Math.log(27.0 / 22.0) / 12000;
    public static final double ROOFED_COOLING = 0.5;
    /** Columns under a bath cover lose heat at this share of the open rate, and keep this share more of their gases. */
    public static final double COVERED_COOLING = 0.15;
    public static final double COVERED_GASES = 0.8;

    /** Dirt (units per tick, in a 1000 mB bath) one bather adds: in a full 3×3 one-deep bath, 30 in half a day. */
    public static final double DIRT_PER_BATHER = 22.5;
    /** Dirt one open column adds per tick (leaves and dust; three times as much in rain), in a 1000 mB bath. */
    public static final double DIRT_PER_OPEN_COLUMN = 0.5;
    public static final double RAIN_DIRT = 3;

    /** Growth per tick of bacteria at 36 °C in water of dirt 25: from none to rotten (70) in about a day and a half. */
    public static final double BACTERIA_GROWTH = 1.7e-4;
    /** Bacteria come in with bathers and the air: growth starts from this even in clean water. */
    public static final double BACTERIA_SEED = 0.5;
    /** Bacteria grow between these temperatures, fastest at {@link #BACTERIA_PEAK_KELVIN}. */
    public static final double BACTERIA_MIN_KELVIN = 293.15;
    public static final double BACTERIA_PEAK_KELVIN = 309.15;
    public static final double BACTERIA_MAX_KELVIN = 318.15;
    /** At 60 °C or more bacteria die quickly (half in {@link #STERILISING_HALF_LIFE} ticks); between 45 and 60 °C slowly. */
    public static final double STERILISING_KELVIN = 333.15;
    public static final double STERILISING_HALF_LIFE = 100;
    public static final double HOT_HALF_LIFE = 2400;
    /** Acidic water (below pH 3) grows bacteria at this share of the rate. */
    public static final double ACIDIC_GROWTH = 0.2;
    /** Free residual chlorine of 0.4 mg/L stops bacteria; it kills them at this half-life per 0.4 mg/L. */
    public static final double CHLORINE_STOPS_BACTERIA = 0.4;
    public static final double CHLORINE_KILL_HALF_LIFE = 1200;

    /** Residual chlorine goes in a day under a roof, three times faster under the open sky. */
    public static final double CHLORINE_HALF_LIFE = 24000;
    public static final double SUNLIT_CHLORINE = 3;
    /** mg/L of chlorine dirt uses up per tick, per unit of dirt, and the dirt each mg/L used up oxidises away. */
    public static final double CHLORINE_PER_DIRT = 2e-6;
    public static final double DIRT_PER_CHLORINE = 62;
    /** Chlorine reacts with sulfur, iron(II) and iodide within seconds (half in this many ticks). */
    public static final double CHLORINE_REACTION_HALF_LIFE = 200;
    /** mg of each reducing constituent one mg of chlorine takes. */
    public static final double SULFUR_PER_CHLORINE = 0.5;
    public static final double FERROUS_PER_CHLORINE = 1.6;
    public static final double IODIDE_PER_CHLORINE = 1.8;

    /** Iron(II) oxidises to iron(III) (in acidic water ten times slower); iodide fades. */
    public static final double FERROUS_HALF_LIFE = 12000;
    public static final double ACIDIC_FERROUS = 0.1;
    public static final double IODIDE_HALF_LIFE = 48000;
    /** Gases leave a full one-deep bath through its surface at these half-lives; deeper water keeps them longer. */
    public static final double HYDROGEN_SULFIDE_HALF_LIFE = 12000;
    /** Free carbon dioxide at 34 °C; every 4 °C above that it leaves once more as fast again. */
    public static final double CARBON_DIOXIDE_HALF_LIFE = 12000;
    public static final double CARBON_DIOXIDE_KELVIN = 307.15;
    public static final double RADON_ESCAPE_HALF_LIFE = 24000;
    /** Radon's half-life, 3.82 days, in game days. */
    public static final double RADON_HALF_LIFE = 3.82 * 24000;

    private BathHygiene() { }

    /** What the water is like to bathe in (DESIGN.md 11.2). */
    public enum Quality {
        FRESH("fresh", 1),
        GOOD("good", 1),
        MURKY("murky", 0.5),
        ROTTEN("rotten", 0);

        /** Dirt and bacteria below these keep the water fresh, then good; bacteria from {@link #ROTTEN_BACTERIA} rot it. */
        public static final double FRESH_BELOW = 10;
        public static final double GOOD_BELOW = 30;
        public static final double ROTTEN_BACTERIA = 70;

        private final String id;
        private final double effects;

        Quality(String id, double effects) {
            this.id = id;
            this.effects = effects;
        }

        public static Quality of(double dirt, double bacteria) {
            if (bacteria >= ROTTEN_BACTERIA) {
                return ROTTEN;
            }
            if (dirt >= GOOD_BELOW || bacteria >= GOOD_BELOW) {
                return MURKY;
            }
            if (dirt >= FRESH_BELOW || bacteria >= FRESH_BELOW) {
                return GOOD;
            }
            return FRESH;
        }

        /** How long the spring types' effects last against fresh water; rotten water gives none. */
        public double effects() {
            return effects;
        }

        public Component displayName() {
            return Component.translatable(CreateHotSprings.MOD_ID + ".bath.quality." + id);
        }
    }

    /**
     * What is around the bath: the air temperature, the shares of its columns under the open sky and under a bath cover (the rest are under a
     * roof), whether rain falls on it, how many columns it has and how many bathers are in it (a foot bather counts as half).
     */
    public record Surroundings(double ambientKelvin, double openShare, double coveredShare, boolean raining, int columns, double bathers) {
        public Surroundings(double ambientKelvin, double openShare, boolean raining, int columns, double bathers) {
            this(ambientKelvin, openShare, 0, raining, columns, bathers);
        }

        /** The share of the columns under a roof. */
        public double roofedShare() {
            return Math.max(0, 1 - openShare - coveredShare);
        }
    }

    /** The air temperature over a biome of {@code temperature} (Minecraft's 0.8 for plains is 15 °C), between −10 and 35 °C. */
    public static double ambientKelvin(float biomeTemperature) {
        return 273.15 + Math.clamp(25.0 * biomeTemperature - 5, -10, 35);
    }

    /** {@code ticks} of standing water. */
    public static void step(BathWater water, Surroundings around, int ticks) {
        step(water, around, ticks, 0);
    }

    /** A geothermal basin exchanges heat with its hot mineral bed as well as the air. */
    public static void step(BathWater water, Surroundings around, int ticks, double geothermalKelvin) {
        if (water.isEmpty() || ticks <= 0 || around.columns() <= 0) {
            return;
        }
        // The water's height in blocks: shallow water cools and loses its gases faster.
        double height = Math.max(0.05, water.amount() / (around.columns() * (double) BathShape.MILLIBUCKETS_PER_CELL));
        cool(water, around, height, ticks, geothermalKelvin);
        soil(water, around, ticks);
        chlorinate(water, around, ticks);
        breed(water, ticks);
        age(water, height / (1 - COVERED_GASES * around.coveredShare()), ticks);
    }

    private static void cool(BathWater water, Surroundings around, double height, int ticks, double geothermalKelvin) {
        double rate = coolingRate(around, height);
        double ambient = Math.max(MIN_KELVIN, around.ambientKelvin());
        double ground = geothermalRate(geothermalKelvin, height);
        double equilibrium = rate + ground > 0 ? (rate * ambient + ground * geothermalKelvin) / (rate + ground) : ambient;
        water.setKelvin(equilibrium + (water.kelvin() - equilibrium) * Math.exp(-(rate + ground) * ticks));
    }

    private static double geothermalRate(double geothermalKelvin, double height) {
        return geothermalKelvin > 0 ? 3 * COOLING / height : 0;
    }

    /** The share of its excess heat over the air that water {@code height} blocks deep loses per tick. */
    public static double coolingRate(Surroundings around, double height) {
        double cover = around.openShare() + around.roofedShare() * ROOFED_COOLING + around.coveredShare() * COVERED_COOLING;
        return COOLING * cover / height;
    }

    /**
     * The temperature a full bath settles at when {@code inflow} mB of water at {@code inflowKelvin} flow in per tick and as much overflows:
     * where the heat the inflow brings meets the heat the surface gives to the air. A natural pool's trickle keeps it there.
     */
    public static double settledKelvin(double inflow, double inflowKelvin, Surroundings around, int depth) {
        return settledKelvin(inflow, inflowKelvin, around, depth, 0);
    }

    public static double settledKelvin(double inflow, double inflowKelvin, Surroundings around, int depth, double geothermalKelvin) {
        double ambient = Math.max(MIN_KELVIN, around.ambientKelvin());
        double capacity = Math.max(1, around.columns() * depth * (double) BathShape.MILLIBUCKETS_PER_CELL);
        double renewal = inflow / capacity;
        double cooling = coolingRate(around, depth);
        double ground = geothermalRate(geothermalKelvin, depth);
        if (renewal + cooling + ground <= 0) {
            return inflowKelvin;
        }
        return Math.clamp((renewal * inflowKelvin + cooling * ambient + ground * geothermalKelvin) / (renewal + cooling + ground), MIN_KELVIN, MAX_KELVIN);
    }

    private static void soil(BathWater water, Surroundings around, int ticks) {
        double open = around.openShare() * around.columns() * DIRT_PER_OPEN_COLUMN * (around.raining() ? RAIN_DIRT : 1);
        double added = (DIRT_PER_BATHER * around.bathers() + open) * ticks / water.amount();
        water.setDirt(water.dirt() + added);
    }

    /** Chlorine reacts with what it oxidises first, is used up by dirt and fades, faster in sunlight. */
    private static void chlorinate(BathWater water, Surroundings around, int ticks) {
        double chlorine = water.chlorine();
        if (chlorine <= 0) {
            return;
        }
        double sulfur = water.amount(Constituent.HYDROGEN_SULFIDE) + water.amount(Constituent.HYDROSULFIDE) + water.amount(Constituent.THIOSULFATE);
        double demand = sulfur / SULFUR_PER_CHLORINE + water.amount(Constituent.FERROUS) / FERROUS_PER_CHLORINE
            + water.amount(Constituent.IODIDE) / IODIDE_PER_CHLORINE;
        if (demand > 0) {
            double reacted = Math.min(demand, chlorine * (1 - halve(CHLORINE_REACTION_HALF_LIFE, ticks)));
            double share = reacted / demand;
            water.scale(Constituent.HYDROGEN_SULFIDE, 1 - share);
            water.scale(Constituent.HYDROSULFIDE, 1 - share);
            water.scale(Constituent.THIOSULFATE, 1 - share);
            water.convert(Constituent.FERROUS, Constituent.FERRIC, share);
            water.scale(Constituent.IODIDE, 1 - share);
            chlorine -= reacted;
        }
        // Chlorine oxidises the dirt it meets: with chlorine kept up, one bather's dirt in a 3×3 bath stays near 20.
        double used = Math.min(chlorine, CHLORINE_PER_DIRT * water.dirt() * ticks);
        water.setDirt(water.dirt() - used * DIRT_PER_CHLORINE);
        chlorine -= used;
        double sun = 1 + (SUNLIT_CHLORINE - 1) * around.openShare();
        chlorine *= Math.exp(-Math.log(2) / CHLORINE_HALF_LIFE * sun * ticks);
        water.setChlorine(chlorine < 1e-3 ? 0 : chlorine);
    }

    private static void breed(BathWater water, int ticks) {
        double kelvin = water.kelvin();
        double bacteria = water.bacteria();
        if (kelvin >= STERILISING_KELVIN) {
            bacteria *= halve(STERILISING_HALF_LIFE, ticks);
        } else if (kelvin >= BACTERIA_MAX_KELVIN) {
            bacteria *= halve(HOT_HALF_LIFE, ticks);
        }
        double chlorine = water.chlorine();
        if (chlorine >= CHLORINE_STOPS_BACTERIA) {
            bacteria *= halve(CHLORINE_KILL_HALF_LIFE * CHLORINE_STOPS_BACTERIA / chlorine, ticks);
        } else {
            double rate = BACTERIA_GROWTH * warmth(kelvin) * (0.5 + water.dirt() / 50) * (1 - chlorine / CHLORINE_STOPS_BACTERIA)
                * (water.ph() < 3 ? ACIDIC_GROWTH : 1);
            // Logistic growth toward 100, in steps short enough to stay stable.
            for (int left = ticks; left > 0 && rate > 0; left -= INTERVAL) {
                int dt = Math.min(INTERVAL, left);
                bacteria += rate * (bacteria + BACTERIA_SEED) * (1 - bacteria / 100) * dt;
            }
        }
        // What is left of bacteria being killed is gone; the first few growing from the seed are kept, however few.
        water.setBacteria(bacteria < 1e-3 && bacteria < water.bacteria() ? 0 : bacteria);
    }

    /** 1 at 36 °C, falling to 0 at 20 °C and at 45 °C. */
    static double warmth(double kelvin) {
        if (kelvin <= BACTERIA_MIN_KELVIN || kelvin >= BACTERIA_MAX_KELVIN) {
            return 0;
        }
        double span = kelvin < BACTERIA_PEAK_KELVIN ? BACTERIA_PEAK_KELVIN - BACTERIA_MIN_KELVIN : BACTERIA_MAX_KELVIN - BACTERIA_PEAK_KELVIN;
        double off = (kelvin - BACTERIA_PEAK_KELVIN) / span;
        return 1 - off * off;
    }

    private static void age(BathWater water, double height, int ticks) {
        double ferrous = FERROUS_HALF_LIFE / (water.ph() < 3 ? ACIDIC_FERROUS : 1);
        water.convert(Constituent.FERROUS, Constituent.FERRIC, 1 - halve(ferrous, ticks));
        water.scale(Constituent.IODIDE, halve(IODIDE_HALF_LIFE, ticks));
        water.scale(Constituent.HYDROGEN_SULFIDE, halve(HYDROGEN_SULFIDE_HALF_LIFE * height, ticks));
        double warm = 1 + Math.max(0, water.kelvin() - CARBON_DIOXIDE_KELVIN) / 4;
        water.scale(Constituent.CARBON_DIOXIDE, halve(CARBON_DIOXIDE_HALF_LIFE * height / warm, ticks));
        water.scale(Constituent.RADON, halve(RADON_HALF_LIFE, ticks) * halve(RADON_ESCAPE_HALF_LIFE * height, ticks));
    }

    /** What is left after {@code ticks} of something with this half-life. */
    static double halve(double halfLife, int ticks) {
        return Math.pow(0.5, ticks / halfLife);
    }
}
