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
    public static final int CLEAR = 0x405AA8D8;
    /** Sulfur water turns milky blue-white. */
    public static final int SULFUR = 0xFFF4F3E5;
    /** Acidic water is pale green. */
    public static final int ACIDIC = 0xA098CDA0;
    /** Iron that has already oxidised to iron(III) colours the water reddish brown. */
    public static final int FERRIC = 0xFFBA713B;

    /** Murky water turns a dull green, unlike the natural milky white of sulfur water (DESIGN.md 11.2). */
    public static final int MURKY = 0xC8789060;
    /** Rotten water is darker still. */
    public static final int ROTTEN = 0xF04A4524;

    private BathWaterColor() { }

    /** The same water in a blue grotto, where the light comes up through it. It belongs to the place, so water drawn off loses it. */
    public static int grotto(int colour) {
        int plain = colour & 0xFFFFFF;
        if (plain == (MURKY & 0xFFFFFF) || plain == (ROTTEN & 0xFFFFFF)) {
            return colour;
        }
        int red = ((colour >> 16 & 255) + 2 * 0x2C) / 3;
        int green = ((colour >> 8 & 255) + 2 * 0xA6) / 3;
        int blue = ((colour & 255) + 2 * 0xF4) / 3;
        return Math.max(colour >>> 24, 0xA8) << 24 | red << 16 | green << 8 | blue;
    }

    public static int of(BathWater water) {
        return water.colour();
    }

    public static int of(FluidStack stack) {
        var treatment = stack.get(HSComponents.TREATMENT.get());
        var quality = treatment == null ? BathHygiene.Quality.FRESH
            : BathHygiene.Quality.of(treatment.dirt(), treatment.bacteria());
        return of(stack.get(HSComponents.SPRING.get()), quality, treatment == null ? Cloud.NONE : treatment.cloud());
    }

    /** Keep the most recent sample per channel. Flow, volume and temperature change much more often than chemistry. */
    public static final class Sample {
        private SpringData spring;
        private BathHygiene.Quality quality;
        private Cloud cloud = Cloud.NONE;
        private int color = CLEAR;

        public int of(FluidStack stack) {
            var analysis = stack.get(HSComponents.SPRING.get());
            var treatment = stack.get(HSComponents.TREATMENT.get());
            var condition = treatment == null ? BathHygiene.Quality.of(0, 0)
                : BathHygiene.Quality.of(treatment.dirt(), treatment.bacteria());
            return of(analysis, condition, treatment == null ? Cloud.NONE : treatment.cloud());
        }

        int of(SpringData analysis, BathHygiene.Quality condition, Cloud stirred) {
            if (condition != quality || !stirred.equals(cloud) || !Objects.equals(analysis, spring)) {
                spring = analysis;
                quality = condition;
                cloud = stirred;
                color = BathWaterColor.of(analysis, condition, stirred);
            }
            return color;
        }
    }

    /** The colour of water that minerals were stirred into, which make it both more opaque and more like them. */
    public static int of(SpringData analysis, BathHygiene.Quality quality, Cloud cloud) {
        return cloud.over(of(analysis, quality), quality == BathHygiene.Quality.MURKY || quality == BathHygiene.Quality.ROTTEN);
    }

    public static int of(SpringData analysis, BathHygiene.Quality quality) {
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
        long seed = visualSeed(analysis);
        double turbidity = turbidity(seed);
        double hue = (seed >>> 16 & 0xffff) / 65535.0;

        // Vanilla water sprites already have alpha 180/255. Low vertex alpha
        // keeps the bottom visible, while the high end uses the full sprite opacity.
        var classification = SpringClassification.of(analysis);
        if (classification.types().contains(SpringType.SULFUR)) {
            return palette(0x709ABFCF, SULFUR, turbidity, hue);
        }
        if (classification.specials().contains(SpringClassification.Special.FERRIC_IRON)) {
            return palette(0x809E5330, FERRIC, turbidity, hue);
        }
        if (classification.types().contains(SpringType.ACIDIC)) {
            return palette(0x465AA8B1, ACIDIC, turbidity, hue);
        }
        return palette(0x305AA8D8, 0x706FC8B9, turbidity, hue);
    }

    /** The same source-derived turbidity used for water opacity and mineral deposits. */
    public static float turbidity(SpringData analysis) {
        return analysis == null ? 0 : (float) turbidity(visualSeed(analysis));
    }

    private static double turbidity(long seed) {
        return (seed & 0xffff) / 65535.0;
    }

    private static long visualSeed(SpringData analysis) {
        // A source retains its visual variation when drawn into tanks, flumes or baths.
        // Use the location string rather than ResourceKey identity or mutable analysis values.
        long seed = analysis.chunk().toLong() ^ (long) analysis.dimension().location().toString().hashCode() * 0x9E3779B97F4A7C15L;
        seed = (seed ^ (seed >>> 30)) * 0xBF58476D1CE4E5B9L;
        seed = (seed ^ (seed >>> 27)) * 0x94D049BB133111EBL;
        return seed ^ (seed >>> 31);
    }

    /** Interpolate opacity and hue independently so equally cloudy springs can have different colours. */
    private static int palette(int low, int high, double turbidity, double hue) {
        int alpha = interpolate(low >>> 24, high >>> 24, turbidity);
        int red = interpolate(low >> 16 & 255, high >> 16 & 255, hue);
        int green = interpolate(low >> 8 & 255, high >> 8 & 255, hue);
        int blue = interpolate(low & 255, high & 255, hue);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int interpolate(int low, int high, double fraction) {
        return (int) Math.round(low + (high - low) * fraction);
    }
}
