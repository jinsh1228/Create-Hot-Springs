package net.createhotsprings.config;

import java.util.EnumMap;
import java.util.Map;

import net.createhotsprings.river.RiverSprings;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Per-world settings of where springs rise. Springs are worked out from these each time, not saved, so changing them moves the springs of
 * chunks that nobody has pumped yet; a spring that was being pumped keeps only its water level.
 */
public final class HSConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue CHANCE_MULTIPLIER = BUILDER
        .comment("Multiplies every region's chance of a spring per chunk.")
        .defineInRange("springs.chanceMultiplier", 1.0, 0.0, 10.0);
    public static final ModConfigSpec.DoubleValue ARTESIAN_SHARE = BUILDER
        .comment("Share of springs under surface pressure (artesian); a rare few of the hot ones spout out of a natural pool when the chunk is generated.")
        .defineInRange("springs.artesianShare", SpringGenerator.Settings.DEFAULT.artesianShare(), 0.0, 1.0);
    private static final Map<SpringRegion, Region> REGIONS = new EnumMap<>(SpringRegion.class);

    static {
        for (var region : SpringRegion.values()) {
            if (region.defaultChance() <= 0 || region == SpringRegion.HELL_VALLEY) {
                continue;
            }
            String path = "regions." + region.id() + ".";
            if (region.underground()) {
                REGIONS.put(region, new Region(
                    BUILDER.comment(region == SpringRegion.SEA_CAVE
                        ? "Chance of a patch of hot ground per 128x128 block cell with a broad, shallow sea cave in it, before the geothermal strength. 0 for none."
                        : "Share of the candidate chunks that are searched for a cave to put a hot spring in; 0 turns these springs off.")
                        .defineInRange(path + "chance", region.defaultChance(), 0.0, 1.0),
                    BUILDER.comment("Lowest source temperature in °C.")
                        .defineInRange(path + "minCelsius", region.defaultMinCelsius(), 25.0, 98.0),
                    BUILDER.comment("Highest source temperature in °C.")
                        .defineInRange(path + "maxCelsius", region.defaultMaxCelsius(), 25.0, 98.0), null, null));
                continue;
            }
            REGIONS.put(region, new Region(
                BUILDER.comment("Chance of a spring per chunk, before the geothermal strength.")
                    .defineInRange(path + "chance", region.defaultChance(), 0.0, 1.0),
                BUILDER.comment("Lowest source temperature in °C (25 or more, so every spring is a hot spring by law).")
                    .defineInRange(path + "minCelsius", region.defaultMinCelsius(), 25.0, 98.0),
                BUILDER.comment("Highest source temperature in °C.")
                    .defineInRange(path + "maxCelsius", region.defaultMaxCelsius(), 25.0, 98.0),
                BUILDER.comment("Chance of a cold mineral spring (below 25 °C) per chunk without a hot spring, before the geothermal strength.")
                    .defineInRange(path + "coldChance", region.defaultColdChance(), 0.0, 1.0),
                BUILDER.comment("Share of the hot springs here that well up at the surface into a natural pool when the chunk is generated.")
                    .defineInRange(path + "exposedShare", region.defaultExposedShare(), 0.0, 1.0)));
        }
    }

    public static final ModConfigSpec.DoubleValue COLD_MIN_CELSIUS = BUILDER
        .comment("Lowest source temperature of cold mineral springs in °C.")
        .defineInRange("springs.coldMinCelsius", SpringGenerator.COLD_MIN_CELSIUS, 1.0, 24.9);
    public static final ModConfigSpec.DoubleValue COLD_MAX_CELSIUS = BUILDER
        .comment("Highest source temperature of cold mineral springs in °C (below 25, the least a hot spring rises at).")
        .defineInRange("springs.coldMaxCelsius", SpringGenerator.COLD_MAX_CELSIUS, 1.0, 24.9);

    public static final ModConfigSpec.DoubleValue MOUNTAIN_COLD_CHANCE = BUILDER
        .comment("Share of the candidate chunks (about one in 49) whose mountainsides, away from snow, are searched for a place where a cold mineral",
            "spring of 10 °C or less can run out; 0 turns these springs off.")
        .defineInRange("springs.mountainColdChance", SpringGenerator.MOUNTAIN_COLD_CHANCE, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue RIVER_CHANCE = BUILDER
        .comment("Chance of a patch of hot ground (kawayu) per 128x128 block cell with a river or lake in it, before the geothermal strength. 0 for none.")
        .defineInRange("river.chance", RiverSprings.DEFAULT_CHANCE, 0.0, 1.0);
    public static final ModConfigSpec.DoubleValue RIVER_MIN_CELSIUS = BUILDER
        .comment("Lowest temperature in °C at which water rises through hot river gravel.")
        .defineInRange("river.minCelsius", RiverSprings.DEFAULT_MIN_CELSIUS, 25.0, 98.0);
    public static final ModConfigSpec.DoubleValue RIVER_MAX_CELSIUS = BUILDER
        .comment("Highest temperature in °C at which water rises through hot river gravel.")
        .defineInRange("river.maxCelsius", RiverSprings.DEFAULT_MAX_CELSIUS, 25.0, 98.0);
    public static final ModConfigSpec.BooleanValue HOT_RIVERS = BUILDER
        .comment("Whether hot rivers run from the mountain lakes and some mountain springs when chunks are generated.")
        .define("worldgen.hotRivers", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private record Region(ModConfigSpec.DoubleValue chance, ModConfigSpec.DoubleValue minCelsius, ModConfigSpec.DoubleValue maxCelsius,
        ModConfigSpec.DoubleValue coldChance, ModConfigSpec.DoubleValue exposedShare) {
    }

    private HSConfig() {
    }

    /** The hot ground under rivers, as loaded or by default. */
    public static RiverSprings.Settings riverSettings() {
        if (!SPEC.isLoaded()) {
            return RiverSprings.Settings.DEFAULT;
        }
        double min = RIVER_MIN_CELSIUS.get();
        return new RiverSprings.Settings(RIVER_CHANCE.get(), min, Math.max(min, RIVER_MAX_CELSIUS.get()));
    }

    /** The hot ground in sea caves, as loaded or by default. */
    public static RiverSprings.Settings seaCaveSettings() {
        if (!SPEC.isLoaded()) {
            var cave = SpringRegion.SEA_CAVE;
            return new RiverSprings.Settings(cave.defaultChance(), cave.defaultMinCelsius(), cave.defaultMaxCelsius());
        }
        var cave = REGIONS.get(SpringRegion.SEA_CAVE);
        double min = cave.minCelsius().get();
        return new RiverSprings.Settings(cave.chance().get() * CHANCE_MULTIPLIER.get(), min, Math.max(min, cave.maxCelsius().get()));
    }

    /** The share of the candidate chunks searched for a cold spring in a mountainside. */
    public static double mountainColdChance() {
        return SPEC.isLoaded() ? MOUNTAIN_COLD_CHANCE.get() * CHANCE_MULTIPLIER.get() : SpringGenerator.MOUNTAIN_COLD_CHANCE;
    }

    public static boolean hotRivers() {
        return !SPEC.isLoaded() || HOT_RIVERS.get();
    }

    /** The settings as loaded, or the defaults before a world's settings are. */
    public static SpringGenerator.Settings settings() {
        if (!SPEC.isLoaded()) {
            return SpringGenerator.Settings.DEFAULT;
        }
        var regions = new EnumMap<SpringRegion, SpringGenerator.RegionSettings>(SpringRegion.class);
        REGIONS.forEach((region, values) -> {
            double min = values.minCelsius().get();
            double max = Math.max(min, values.maxCelsius().get());
            regions.put(region, new SpringGenerator.RegionSettings(values.chance().get(), min, max,
                values.coldChance() == null ? 0 : values.coldChance().get(), values.exposedShare() == null ? 1 : values.exposedShare().get()));
        });
        double coldMin = COLD_MIN_CELSIUS.get();
        return new SpringGenerator.Settings(CHANCE_MULTIPLIER.get(), ARTESIAN_SHARE.get(), regions, coldMin, Math.max(coldMin, COLD_MAX_CELSIUS.get()));
    }
}
