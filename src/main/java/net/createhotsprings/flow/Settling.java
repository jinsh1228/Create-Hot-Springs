package net.createhotsprings.flow;

import java.util.EnumMap;
import java.util.Map;

import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * What an open flume does to the spring water that runs through it, one pass for each flume it leaves (DESIGN.md 7.1, 14): some of its
 * carbon dioxide and hydrogen sulfide go into the air, some of its iron(II) oxidises, and some of its minerals settle on the boards as yunohana:
 * the sulfur itself, and the other kinds by the spring types of the water ({@link MineralMix}).
 * Nothing is added to the water, so water treated this way is neither added water nor heated and can still be 源泉かけ流し.
 */
public final class Settling {
    /** Shares of the gases that leave, of the iron(II) that oxidises and of the sulfur that settles, per flume. */
    public static final double GAS_ESCAPE = 0.05;
    public static final double FERROUS_OXIDISED = 0.02;
    public static final double SULFUR_SETTLED = 0.003;
    /** mg of the other kinds that settle from a kilogram of water, per flume, for each strength of the kind in it. */
    public static final double MINERAL_SETTLED = 0.04;
    /** mg of settled sulfur, or of another mineral, that make one yunohana. */
    public static final double SULFUR_PER_YUNOHANA = 50;
    /** The most sulfur yunohana a flume holds, and the most of all the other kinds together. They lie on its floor and walls and never stop the water. */
    public static final int MAX_YUNOHANA = 16;
    private static final double SULFUR_MOLAR_MASS = 32.06;

    private Settling() {
    }

    /** The water after one pass, and what it left in mg per kg of water. */
    public record Result(FluidStack water, Map<CloudyMineral, Double> left) {
        /** The sulfur alone. */
        public double settled() {
            return left.getOrDefault(CloudyMineral.SULFUR, 0.0);
        }
    }

    /** The spring data of the water after one pass, and what it left in mg per kg of water. */
    private record Pass(SpringData spring, Map<CloudyMineral, Double> left) {
    }

    /** Remembers the last pass, for a flume through which the same water runs time after time. */
    public static final class Memory {
        private SpringData before;
        private Pass after;

        /** Changes the spring data on {@code stack} as one pass does, and returns what it left in mg per kg of water. */
        public Map<CloudyMineral, Double> pass(FluidStack stack) {
            var spring = stack.get(HSComponents.SPRING.get());
            if (spring == null) {
                return Map.of();
            }
            if (!spring.equals(before)) {
                after = Settling.pass(spring);
                before = spring;
            }
            stack.set(HSComponents.SPRING.get(), after.spring());
            return after.left();
        }
    }

    public static Result pass(FluidStack stack) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring == null) {
            return new Result(stack, Map.of());
        }
        var pass = pass(spring);
        var out = stack.copy();
        out.set(HSComponents.SPRING.get(), pass.spring());
        return new Result(out, pass.left());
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
        var left = new EnumMap<CloudyMineral, Double>(CloudyMineral.class);
        MineralMix.of(spring).strengths().forEach((mineral, strength) -> left.put(mineral, strength * MINERAL_SETTLED));
        left.remove(CloudyMineral.SULFUR);
        if (settled > 0) {
            left.put(CloudyMineral.SULFUR, settled);
        }
        return new Pass(new SpringData(spring.dimension(), spring.chunkX(), spring.chunkZ(), spring.sourceKelvin(), spring.ph(), amounts), left);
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
