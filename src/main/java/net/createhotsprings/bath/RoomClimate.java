package net.createhotsprings.bath;

import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/**
 * The air of a bathroom in °C and as relative humidity (0 to 1), and the temperature out of doors. Water condenses on what is colder than the
 * dew point of that air: on window panes, which take on the cold behind them, and on the ceiling.
 */
public record RoomClimate(double celsius, double humidity, double outside) {
    /** The air of the bathroom around a position as this client sees it, or null where there is none. Set by the client. */
    public static Function<BlockPos, RoomClimate> sensed = pos -> null;

    /** How far the water of a bath warms the air of a closed room towards its own temperature. */
    private static final double WARMING = .6;
    private static final double SATURATED = .99;
    /** How far the inside of a pane is from the air of the room to what is behind it. */
    private static final double PANE = .6;
    private static final double CEILING = .35;
    /** Kelvin below the dew point at which a pane is wholly fogged. */
    private static final double FOGGED = 14;
    /** Sky light behind a pane from which on it faces the open air. */
    private static final int OPEN_AIR = 12;

    /** Seconds in which a clear pane fogs over at most, and in which a wholly fogged one clears once the air is dry. */
    public static final int FOGGING_SECONDS = 45;
    public static final int CLEARING_SECONDS = 40;
    /** Seconds in which the drops of a ceiling gather, and in which they stop once the air is dry. */
    public static final int GATHERING_SECONDS = 50;
    public static final int DRYING_SECONDS = 60;

    /** The air over water of {@code water} °C in a closed room that holds steam of {@code density} (0 to 1), or just the air without any. */
    public static RoomClimate of(double outside, double outsideHumidity, double water, float density) {
        double share = Math.sqrt(density);
        return new RoomClimate(outside + Math.max(0, water - outside) * WARMING * share,
            outsideHumidity + Math.max(0, SATURATED - outsideHumidity) * share, outside);
    }

    /** The temperature out of doors now: that of the biome, cooler at night, in rain and where it snows. */
    public static double outside(Level level, BlockPos pos) {
        var biome = level.getBiome(pos).value();
        double celsius = BathHygiene.ambientKelvin(biome.getBaseTemperature()) - 273.15;
        if (Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI) < 0) {
            celsius -= 5;
        }
        if (biome.hasPrecipitation()) {
            if (level.isRaining()) {
                celsius -= 3;
            }
            if (biome.coldEnoughToSnow(pos)) {
                celsius = Math.min(celsius, 0);
            }
        }
        return celsius;
    }

    public static double outsideHumidity(Level level, BlockPos pos) {
        var biome = level.getBiome(pos).value();
        if (!biome.hasPrecipitation()) {
            return .25;
        }
        return level.isRaining() ? .92 : .35 + .5 * Mth.clamp(biome.getModifiedClimateSettings().downfall(), 0, 1);
    }

    /** The air at a place without a bath: that of the open air. */
    public static RoomClimate open(Level level, BlockPos pos) {
        double outside = outside(level, pos);
        return new RoomClimate(outside, outsideHumidity(level, pos), outside);
    }

    /** The temperature at which this air begins to condense (Magnus formula). */
    public double dewPoint() {
        double gamma = Math.log(Math.max(.01, humidity)) + 17.62 * celsius / (243.12 + celsius);
        return 243.12 * gamma / (17.62 - gamma);
    }

    /** The temperature behind a pane that faces into {@code room} with its {@code side}. The house beside it is warmer than the open air. */
    public double beyond(Level level, @Nullable SteamRoom room, BlockPos pane, Direction side) {
        var behind = pane.relative(side.getOpposite());
        if (room != null && room.contains(behind)) {
            return celsius;
        }
        if (level.getBrightness(LightLayer.SKY, behind) >= OPEN_AIR) {
            return outside;
        }
        return Math.max(outside, (outside + 20) / 2);
    }

    /** How far a pane fogs with {@code beyond} °C behind it, 0 to 1. */
    public float window(double beyond) {
        double glass = celsius - PANE * (celsius - beyond);
        return clear((float) ((dewPoint() - glass) / FOGGED));
    }

    /** How many drops gather on the ceiling, 0 to 1. Even a warm one drips a little in saturated air. */
    public float ceiling() {
        double damp = Mth.clamp((humidity - .8) / .15, 0, 1);
        double cold = Mth.clamp((dewPoint() - celsius + CEILING * (celsius - outside)) / 5, 0, 1);
        return clear((float) (damp * (.35 + .65 * cold)));
    }

    private static float clear(float amount) {
        return amount < .05f ? 0 : Math.min(1, amount);
    }

    /** One second of a pane's fog on its way to {@code target}. */
    public static float fog(float now, float target) {
        return Mth.approach(now, target, now < target ? 1f / FOGGING_SECONDS : 1f / CLEARING_SECONDS);
    }

    /** One second of the drops on a ceiling on their way to {@code target}. */
    public static float drip(float now, float target) {
        return Mth.approach(now, target, now < target ? 1f / GATHERING_SECONDS : 1f / DRYING_SECONDS);
    }
}
