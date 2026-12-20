package net.createhotsprings.bath;

import java.util.Objects;

import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.SpringData;
import net.neoforged.neoforge.fluids.FluidStack;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringType;

/** The colour of the bath water by what is in it (DESIGN.md 8.5), as ARGB. */
public final class BathWaterColor {
    /** Clear water, tinted only a little. */
    public static final int CLEAR = 0xB05AA8D8;
    /** Sulfur water turns milky blue-white. */
    public static final int SULFUR = 0xE0D0E4EC;
    /** Acidic water is pale green. */
    public static final int ACIDIC = 0xB89CCCA0;
    /** Iron that has already oxidised to iron(III) colours the water reddish brown. */
    public static final int FERRIC = 0xD0A86838;

    /** Murky water turns a dull green, unlike the natural milky white of sulfur water (DESIGN.md 11.2). */
    public static final int MURKY = 0xC8789060;
    /** Rotten water is darker still. */
    public static final int ROTTEN = 0xF04A4524;

    private BathWaterColor() { }

    public static int of(BathWater water) {
        return of(water.analysis().orElse(null), water.quality());
    }

    /** Keep the most recent sample per channel. Flow, volume and temperature change much more often than chemistry. */
    public static final class Sample {
        private SpringData spring;
        private BathHygiene.Quality quality;
        private int color = CLEAR;

        public int of(FluidStack stack) {
            var analysis = stack.get(HSComponents.SPRING.get());
            var treatment = stack.get(HSComponents.TREATMENT.get());
            var condition = treatment == null ? BathHygiene.Quality.of(0, 0)
                : BathHygiene.Quality.of(treatment.dirt(), treatment.bacteria());
            if (condition != quality || !Objects.equals(analysis, spring)) {
                spring = analysis;
                quality = condition;
                color = BathWaterColor.of(analysis, condition);
            }
            return color;
        }
    }

    private static int of(SpringData analysis, BathHygiene.Quality quality) {
        switch (quality) {
            case ROTTEN -> {
                return ROTTEN;
            }
            case MURKY -> {
                return MURKY;
            }
            default -> { }
        }
        if (analysis == null) {
            return CLEAR;
        }
        var classification = SpringClassification.of(analysis);
        if (classification.types().contains(SpringType.SULFUR)) {
            return SULFUR;
        }
        if (classification.specials().contains(SpringClassification.Special.FERRIC_IRON)) {
            return FERRIC;
        }
        if (classification.types().contains(SpringType.ACIDIC)) {
            return ACIDIC;
        }
        return CLEAR;
    }
}
