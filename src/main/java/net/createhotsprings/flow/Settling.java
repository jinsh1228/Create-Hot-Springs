package net.createhotsprings.flow;

import java.util.EnumMap;

import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * What an open flume does to the spring water that runs through it, one pass for each flume it leaves (DESIGN.md 7.1, 14): some of its
 * carbon dioxide and hydrogen sulfide go into the air, some of its iron(II) oxidises, and some of its sulfur settles on the boards as yunohana.
 * Nothing is added to the water, so water treated this way is neither added water nor heated and can still be 源泉かけ流し.
 */
public final class Settling {
    /** Shares of the gases that leave, of the iron(II) that oxidises and of the sulfur that settles, per flume. */
    public static final double GAS_ESCAPE = 0.05;
    public static final double FERROUS_OXIDISED = 0.02;
    public static final double SULFUR_SETTLED = 0.003;
    /** mg of settled sulfur that make one yunohana, and the most a flume holds. */
    public static final double SULFUR_PER_YUNOHANA = 50;
    public static final int MAX_YUNOHANA = 16;
    private static final double SULFUR_MOLAR_MASS = 32.06;

    private Settling() {
    }

    /** The water after one pass, and the sulfur it left in mg per kg of water. */
    public record Result(FluidStack water, double settled) {
    }

    /** The spring data of the water after one pass, and the sulfur it left in mg per kg of water. */
    private record Pass(SpringData spring, double settled) {
    }

    /** Remembers the last pass, for a flume through which the same water runs time after time. */
    public static final class Memory {
        private SpringData before;
        private Pass after;

        /** Changes the spring data on {@code stack} as one pass does, and returns the sulfur it left in mg per kg of water. */
        public double pass(FluidStack stack) {
            var spring = stack.get(HSComponents.SPRING.get());
            if (spring == null) {
                return 0;
            }
            if (!spring.equals(before)) {
                after = Settling.pass(spring);
                before = spring;
            }
            stack.set(HSComponents.SPRING.get(), after.spring());
            return after.settled();
        }
    }

    public static Result pass(FluidStack stack) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring == null) {
            return new Result(stack, 0);
        }
        var pass = pass(spring);
        var out = stack.copy();
        out.set(HSComponents.SPRING.get(), pass.spring());
        return new Result(out, pass.settled());
    }

    private static final Constituent[] SULFUR = {Constituent.HYDROGEN_SULFIDE, Constituent.HYDROSULFIDE, Constituent.THIOSULFATE};

    private static Pass pass(SpringData spring) {
        var amounts = new EnumMap<Constituent, Float>(Constituent.class);
        amounts.putAll(spring.constituents());
        double settled = 0;
        for (var sulfur : SULFUR) {
            double value = amounts.getOrDefault(sulfur, 0f);
            double leaves = value * SULFUR_SETTLED;
            settled += leaves * sulfurAtoms(sulfur) * SULFUR_MOLAR_MASS / sulfur.molarMass();
            value -= leaves;
            if (sulfur == Constituent.HYDROGEN_SULFIDE) {
                value *= 1 - GAS_ESCAPE;
            }
            put(amounts, sulfur, value);
        }
        put(amounts, Constituent.CARBON_DIOXIDE, amounts.getOrDefault(Constituent.CARBON_DIOXIDE, 0f) * (1 - GAS_ESCAPE));
        double ferrous = amounts.getOrDefault(Constituent.FERROUS, 0f);
        put(amounts, Constituent.FERROUS, ferrous * (1 - FERROUS_OXIDISED));
        put(amounts, Constituent.FERRIC, amounts.getOrDefault(Constituent.FERRIC, 0f) + ferrous * FERROUS_OXIDISED);
        return new Pass(new SpringData(spring.dimension(), spring.chunkX(), spring.chunkZ(), spring.sourceKelvin(), spring.ph(), amounts), settled);
    }

    private static int sulfurAtoms(Constituent constituent) {
        return constituent == Constituent.THIOSULFATE ? 2 : 1;
    }

    private static void put(EnumMap<Constituent, Float> amounts, Constituent constituent, double value) {
        if (value > 1e-4) {
            amounts.put(constituent, (float) value);
        } else {
            amounts.remove(constituent);
        }
    }
}
