package net.createhotsprings.spring;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.util.RandomSource;

/**
 * The kinds of water a spring can rise with, each giving analyses in the range real springs of that type have. The cations are chosen and the
 * anions are worked out to balance their charge, as a real analysis does. Each kind reaches its spring type's threshold every time, so the
 * type a region's table asks for is the type the player finds.
 */
public enum SpringArchetype {
    SIMPLE(SpringType.SIMPLE) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 7.2, 9.8);
            return lowMineral(random, ph).build(ph);
        }
    },
    CHLORIDE(SpringType.CHLORIDE) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 6.3, 8.3);
            var mix = new Mix()
                .cation(Constituent.SODIUM, between(random, 800, 6000))
                .cation(Constituent.POTASSIUM, between(random, 20, 300))
                .cation(Constituent.CALCIUM, between(random, 30, 800))
                .cation(Constituent.MAGNESIUM, between(random, 0, 150));
            double chloride = between(random, 0.80, 0.97);
            double sulfate = (1 - chloride) * between(random, 0.2, 0.8);
            return mix.anions(Constituent.CHLORIDE, chloride, Constituent.SULFATE, sulfate, Constituent.HYDROGEN_CARBONATE, 1 - chloride - sulfate)
                .add(Constituent.METASILICIC_ACID, between(random, 40, 250))
                .add(Constituent.METABORIC_ACID, between(random, 5, 80))
                .add(Constituent.CARBON_DIOXIDE, between(random, 0, 200))
                .build(ph);
        }
    },
    HYDROGEN_CARBONATE(SpringType.HYDROGEN_CARBONATE) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 7.0, 8.8);
            var mix = new Mix()
                .cation(Constituent.SODIUM, between(random, 350, 900))
                .cation(Constituent.POTASSIUM, between(random, 5, 40))
                .cation(Constituent.CALCIUM, between(random, 10, 120))
                .cation(Constituent.MAGNESIUM, between(random, 5, 60));
            double carbonate = between(random, 0.70, 0.90);
            double chloride = (1 - carbonate) * between(random, 0.3, 0.8);
            return mix.anions(Constituent.HYDROGEN_CARBONATE, carbonate, Constituent.CHLORIDE, chloride, Constituent.SULFATE, 1 - carbonate - chloride)
                .add(Constituent.METASILICIC_ACID, between(random, 30, 150))
                .add(Constituent.CARBON_DIOXIDE, between(random, 5, 150))
                .build(ph);
        }
    },
    SULFATE(SpringType.SULFATE) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 6.5, 8.4);
            var mix = new Mix()
                .cation(Constituent.CALCIUM, between(random, 250, 600))
                .cation(Constituent.SODIUM, between(random, 150, 600))
                .cation(Constituent.MAGNESIUM, between(random, 10, 100))
                .cation(Constituent.POTASSIUM, between(random, 5, 30));
            double sulfate = between(random, 0.60, 0.85);
            double chloride = (1 - sulfate) * between(random, 0.4, 0.8);
            return mix.anions(Constituent.SULFATE, sulfate, Constituent.CHLORIDE, chloride, Constituent.HYDROGEN_CARBONATE, 1 - sulfate - chloride)
                .add(Constituent.METASILICIC_ACID, between(random, 30, 120))
                .build(ph);
        }
    },
    CARBON_DIOXIDE(SpringType.CARBON_DIOXIDE) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 5.4, 6.6);
            var mix = new Mix()
                .cation(Constituent.CALCIUM, between(random, 30, 150))
                .cation(Constituent.MAGNESIUM, between(random, 10, 60))
                .cation(Constituent.SODIUM, between(random, 20, 150))
                .cation(Constituent.POTASSIUM, between(random, 2, 15))
                .cation(Constituent.FERROUS, between(random, 0, 5));
            double carbonate = between(random, 0.70, 0.90);
            double sulfate = (1 - carbonate) * between(random, 0.3, 0.7);
            return mix.anions(Constituent.HYDROGEN_CARBONATE, carbonate, Constituent.SULFATE, sulfate, Constituent.CHLORIDE, 1 - carbonate - sulfate)
                .add(Constituent.METASILICIC_ACID, between(random, 30, 120))
                .add(Constituent.CARBON_DIOXIDE, between(random, 1050, 2600))
                .build(ph);
        }
    },
    IRON(SpringType.IRON) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 5.8, 7.0);
            var mix = new Mix()
                .cation(Constituent.FERROUS, between(random, 22, 90))
                .cation(Constituent.CALCIUM, between(random, 20, 150))
                .cation(Constituent.SODIUM, between(random, 20, 250))
                .cation(Constituent.MAGNESIUM, between(random, 5, 60))
                .cation(Constituent.POTASSIUM, between(random, 2, 20));
            double carbonate = between(random, 0.4, 0.8);
            double sulfate = (1 - carbonate) * between(random, 0.5, 0.9);
            return mix.anions(Constituent.HYDROGEN_CARBONATE, carbonate, Constituent.SULFATE, sulfate, Constituent.CHLORIDE, 1 - carbonate - sulfate)
                .add(Constituent.METASILICIC_ACID, between(random, 30, 100))
                .add(Constituent.CARBON_DIOXIDE, between(random, 100, 800))
                .build(ph);
        }
    },
    ACIDIC(SpringType.ACIDIC) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 1.2, 2.9);
            var mix = new Mix()
                // Hydrogen ions follow from the pH: 10^-pH mol per kilogram.
                .cation(Constituent.HYDROGEN, Math.pow(10, -ph) * Constituent.HYDROGEN.molarMass() * 1000)
                .cation(Constituent.ALUMINIUM, between(random, 20, 200))
                .cation(Constituent.FERROUS, between(random, 0, 45))
                .cation(Constituent.CALCIUM, between(random, 20, 150))
                .cation(Constituent.SODIUM, between(random, 15, 150))
                .cation(Constituent.MAGNESIUM, between(random, 5, 60))
                .cation(Constituent.POTASSIUM, between(random, 5, 40));
            double sulfate = between(random, 0.4, 0.9);
            mix.anions(Constituent.SULFATE, sulfate, Constituent.CHLORIDE, 1 - sulfate)
                .add(Constituent.METASILICIC_ACID, between(random, 100, 400))
                .add(Constituent.METABORIC_ACID, between(random, 0, 30));
            if (random.nextBoolean()) {
                mix.add(Constituent.HYDROGEN_SULFIDE, between(random, 2.5, 40));
            }
            return mix.build(ph);
        }
    },
    IODINE(SpringType.IODINE) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 7.0, 8.3);
            var mix = new Mix()
                .cation(Constituent.SODIUM, between(random, 2500, 10000))
                .cation(Constituent.POTASSIUM, between(random, 50, 400))
                .cation(Constituent.CALCIUM, between(random, 100, 1500))
                .cation(Constituent.MAGNESIUM, between(random, 50, 600));
            double iodide = Constituent.IODIDE.milliEquivalents(between(random, 11, 80)) / mix.cations;
            double carbonate = between(random, 0.01, 0.05);
            return mix.anions(Constituent.IODIDE, iodide, Constituent.HYDROGEN_CARBONATE, carbonate, Constituent.CHLORIDE, 1 - iodide - carbonate)
                .add(Constituent.METABORIC_ACID, between(random, 20, 200))
                .add(Constituent.METASILICIC_ACID, between(random, 20, 100))
                .build(ph);
        }
    },
    SULFUR(SpringType.SULFUR) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 6.0, 9.6);
            var mix = lowMineral(random, ph);
            double sulfur = between(random, 2.5, 25);
            // Below pH 7 the sulfur is mostly hydrogen sulfide gas, above pH 8 mostly hydrosulfide ions.
            double gas = Math.clamp((8 - ph), 0, 1) * between(random, 0.7, 0.95) + Math.clamp(ph - 7, 0, 1) * between(random, 0, 0.2);
            double thio = (1 - gas) * between(random, 0, 0.1);
            double ions = 1 - gas - thio;
            return mix
                .add(Constituent.HYDROGEN_SULFIDE, sulfur * gas * Constituent.HYDROGEN_SULFIDE.molarMass() / SULFUR_MOLAR_MASS)
                .add(Constituent.HYDROSULFIDE, sulfur * ions * Constituent.HYDROSULFIDE.molarMass() / SULFUR_MOLAR_MASS)
                .add(Constituent.THIOSULFATE, sulfur * thio * Constituent.THIOSULFATE.molarMass() / (2 * SULFUR_MOLAR_MASS))
                .build(ph);
        }
    },
    RADIOACTIVE(SpringType.RADIOACTIVE) {
        @Override
        public Composition compose(RandomSource random) {
            double ph = between(random, 7.0, 9.2);
            // Radon is spread over an order of magnitude, as in real radon springs.
            return lowMineral(random, ph).add(Constituent.RADON, 120 * Math.pow(12.5, random.nextDouble())).build(ph);
        }
    };

    private static final double SULFUR_MOLAR_MASS = 32.06;

    private final SpringType type;

    SpringArchetype(SpringType type) {
        this.type = type;
    }

    /** The spring type this kind of water always has. */
    public SpringType type() {
        return type;
    }

    public abstract Composition compose(RandomSource random);

    /** A pH and what each kilogram holds. */
    public record Composition(double ph, Map<Constituent, Float> constituents) {
    }

    /** Water of under 1,000 mg per kilogram, as simple springs have. */
    private static Mix lowMineral(RandomSource random, double ph) {
        var mix = new Mix()
            .cation(Constituent.SODIUM, between(random, 30, 150))
            .cation(Constituent.POTASSIUM, between(random, 1, 10))
            .cation(Constituent.CALCIUM, between(random, 3, 40))
            .cation(Constituent.MAGNESIUM, between(random, 0, 8));
        double carbonate = between(random, 0.3, 0.7);
        double chloride = (1 - carbonate) * between(random, 0.3, 0.7);
        return mix.anions(Constituent.HYDROGEN_CARBONATE, carbonate, Constituent.CHLORIDE, chloride, Constituent.SULFATE, 1 - carbonate - chloride)
            .add(Constituent.METASILICIC_ACID, between(random, 20, 110))
            .add(Constituent.METABORIC_ACID, between(random, 0, 5));
    }

    private static double between(RandomSource random, double low, double high) {
        return low + random.nextDouble() * (high - low);
    }

    private static final class Mix {
        private final EnumMap<Constituent, Float> amounts = new EnumMap<>(Constituent.class);
        private double cations;

        Mix cation(Constituent ion, double milligrams) {
            cations += ion.milliEquivalents(milligrams);
            return add(ion, milligrams);
        }

        /** Anions with these shares of the cations' milli-equivalents, so the analysis balances. */
        Mix anions(Object... shares) {
            for (int index = 0; index < shares.length; index += 2) {
                var ion = (Constituent) shares[index];
                double share = Math.max(0, (Double) shares[index + 1]);
                add(ion, share * cations * ion.molarMass() / ion.charge());
            }
            return this;
        }

        Mix add(Constituent constituent, double amount) {
            if (amount > 0) {
                amounts.merge(constituent, (float) amount, Float::sum);
            }
            return this;
        }

        Composition build(double ph) {
            return new Composition(ph, Map.copyOf(amounts));
        }
    }
}
