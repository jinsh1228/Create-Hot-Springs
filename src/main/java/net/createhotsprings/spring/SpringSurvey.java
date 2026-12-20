package net.createhotsprings.spring;

import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;

/**
 * What the geothermal meter reads over a chunk: how strong the reaction is, a band the source temperature lies in, which way the
 * strongest geothermal reaction within two chunks lies, and which way the nearest cold mineral spring lies. A cold spring (under 25 °C)
 * reads as a cold spring, not as a weak reaction, and is never taken for the strongest. The meter never tells the spring type: only
 * an analysis of a sample does (DESIGN.md 4).
 */
public record SpringSurvey(Strength strength, Optional<Band> band, Optional<Heading> strongest, Optional<Heading> cold) {
    /** Chunks around the one read that the meter compares. */
    public static final int RANGE = 2;
    /** Springs this hot react strongly, and send steam up at the surface. */
    public static final double STRONG_CELSIUS = 60;
    private static final String KEY = CreateHotSprings.MOD_ID + ".meter.";

    public enum Strength {
        NONE("none"),
        /** A cold mineral spring: water under 25 °C, so no geothermal reaction, but a spring all the same. */
        COLD("cold"),
        WEAK("weak"),
        STRONG("strong");

        private final String id;

        Strength(String id) {
            this.id = id;
        }

        public Component displayName() {
            return Component.translatable(KEY + "strength." + id);
        }
    }

    /** Bands of source temperature in °C, so that the meter gives an estimate rather than the value. */
    public enum Band {
        COLD(5, 25),
        WARM(25, 40),
        HOT(40, 60),
        VERY_HOT(60, 80),
        BOILING(80, 100);

        private final int low;
        private final int high;

        Band(int low, int high) {
            this.low = low;
            this.high = high;
        }

        public static Band of(double celsius) {
            // To the hundredth of a degree a spring is stored to, as SpringClassification.Temperature does.
            double rounded = Math.round(celsius * 100) / 100.0;
            for (var band : values()) {
                if (rounded < band.high) {
                    return band;
                }
            }
            return BOILING;
        }

        public int low() {
            return low;
        }

        public int high() {
            return high;
        }
    }

    /** Where the strongest reaction is: here, or one of eight compass points. */
    public enum Heading {
        HERE("here"),
        SOUTH("south"),
        SOUTH_WEST("south_west"),
        WEST("west"),
        NORTH_WEST("north_west"),
        NORTH("north"),
        NORTH_EAST("north_east"),
        EAST("east"),
        SOUTH_EAST("south_east");

        private final String id;

        Heading(String id) {
            this.id = id;
        }

        /** The compass point of an offset in chunks, x to the east and z to the south. */
        public static Heading of(int dx, int dz) {
            if (dx == 0 && dz == 0) {
                return HERE;
            }
            // Clockwise from south, as Minecraft's yaw runs.
            double degrees = Math.toDegrees(Math.atan2(-dx, dz));
            int sector = Math.floorMod((int) Math.round(degrees / 45), 8);
            return values()[1 + sector];
        }

        public Component displayName() {
            return Component.translatable(KEY + "heading." + id);
        }
    }

    public static Strength strength(Optional<SpringSource> source) {
        return source.map(SpringSurvey::strength).orElse(Strength.NONE);
    }

    private static Strength strength(SpringSource spring) {
        double kelvin = spring.data().sourceKelvin();
        if (SpringClassification.Temperature.of(kelvin) == SpringClassification.Temperature.COLD) {
            return Strength.COLD;
        }
        return kelvin - 273.15 >= STRONG_CELSIUS ? Strength.STRONG : Strength.WEAK;
    }

    public static SpringSurvey read(SpringSources sources, ChunkPos chunk) {
        var here = sources.source(chunk);
        Heading strongest = null;
        double hottest = Double.NEGATIVE_INFINITY;
        Heading cold = null;
        int nearest = Integer.MAX_VALUE;
        for (int dx = -RANGE; dx <= RANGE; dx++) {
            for (int dz = -RANGE; dz <= RANGE; dz++) {
                var source = dx == 0 && dz == 0 ? here : sources.source(new ChunkPos(chunk.x + dx, chunk.z + dz));
                if (source.isEmpty()) {
                    continue;
                }
                if (strength(source.get()) == Strength.COLD) {
                    if (dx * dx + dz * dz < nearest) {
                        nearest = dx * dx + dz * dz;
                        cold = Heading.of(dx, dz);
                    }
                    continue;
                }
                double kelvin = source.get().data().sourceKelvin();
                if (kelvin > hottest) {
                    hottest = kelvin;
                    strongest = Heading.of(dx, dz);
                }
            }
        }
        return new SpringSurvey(strength(here), here.map(spring -> Band.of(spring.data().sourceKelvin() - 273.15)), Optional.ofNullable(strongest),
            Optional.ofNullable(cold));
    }

    /** One line for the action bar. */
    public Component message() {
        Component reading = Component.translatable(KEY + (strength == Strength.COLD ? "here_cold" : "here"), strength.displayName());
        if (band.isPresent()) {
            reading = Component.translatable(KEY + "with_band", reading, band.get().low(), band.get().high());
        }
        Component around = strongest.map(heading -> Component.translatable(KEY + "strongest", heading.displayName()))
            .orElse(Component.translatable(KEY + "nothing_around"));
        Component message = Component.translatable(KEY + "message", reading, around);
        // Standing on a cold spring already says so; otherwise point to the nearest one.
        if (cold.isPresent() && cold.get() != Heading.HERE) {
            message = Component.translatable(KEY + "message", message, Component.translatable(KEY + "cold", cold.get().displayName()));
        }
        return message;
    }
}
