package net.createhotsprings.bath;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringType;

/**
 * The kinds of yunohana a water leaves where it runs or wells up, each with its strength: how many times over the water meets what makes the
 * spring type of that kind, from 1 to {@link #STRONGEST}. A water of several spring types leaves every kind that suits one of them, by strength.
 */
public record MineralMix(Map<CloudyMineral, Double> strengths) {
    public static final MineralMix NONE = new MineralMix(Map.of());
    /** So that the scarcer of two kinds is still found, however strong the other is. */
    public static final double STRONGEST = 5;
    /** The metasilicic acid that makes a spring a hot spring by law, mg/kg. */
    private static final double SILICA_MILLIGRAMS = 50;

    public static MineralMix of(SpringData spring) {
        var found = SpringClassification.of(spring);
        var strengths = new EnumMap<CloudyMineral, Double>(CloudyMineral.class);
        for (var mineral : CloudyMineral.values()) {
            if (mineral == CloudyMineral.SULFUR ? !found.types().contains(SpringType.SULFUR) : !mineral.suits(found)) {
                continue;
            }
            strengths.put(mineral, Math.clamp(switch (mineral) {
                case SULFUR -> found.totalSulfur() / SpringClassification.SULFUR_MILLIGRAMS;
                case IRON -> (spring.amount(Constituent.FERROUS) + spring.amount(Constituent.FERRIC)) / SpringClassification.IRON_MILLIGRAMS;
                case LIME -> found.dissolvedSolids() / SpringClassification.SALT_MILLIGRAMS;
                case ALUM -> spring.amount(Constituent.HYDROGEN) / SpringClassification.HYDROGEN_MILLIGRAMS;
                case SILICA -> spring.amount(Constituent.METASILICIC_ACID) / SILICA_MILLIGRAMS;
            }, 1, STRONGEST));
        }
        return strengths.isEmpty() ? NONE : new MineralMix(Collections.unmodifiableMap(strengths));
    }

    public boolean isEmpty() {
        return strengths.isEmpty();
    }

    public double strength(CloudyMineral mineral) {
        return strengths.getOrDefault(mineral, 0.0);
    }

    /** The kind that a roll from 0 to 1 falls on, each taking the share its strength gives it. There must be one. */
    public CloudyMineral pick(double roll) {
        double left = roll * strengths.values().stream().mapToDouble(Double::doubleValue).sum();
        CloudyMineral last = null;
        for (var entry : strengths.entrySet()) {
            last = entry.getKey();
            left -= entry.getValue();
            if (left < 0) {
                break;
            }
        }
        return last;
    }
}
