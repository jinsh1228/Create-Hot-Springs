package net.createhotsprings.spring;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Works out a chunk's spring from the world seed alone, so the same seed always gives the same springs and nothing about them has to be
 * saved (DESIGN.md 3.1). The chunk's region comes from its surface biome; see {@link SpringSources} for that and for the cache.
 */
public final class SpringGenerator {
    /** Chunks over which the geothermal strength changes: hot spring towns cluster at this scale. */
    public static final double GEOTHERMAL_SCALE_CHUNKS = 24;
    public static final int MIN_YIELD = 1;
    public static final int MAX_YIELD = 10;
    private static final long CHANCE_SALT = 0x5EED_0F_5B1A6L;
    private static final long VALUE_SALT = 0x0D_5E_77A1_C0DEL;
    private static final long NOISE_SALT = 0x6E07_4E21_A1L;
    private static final long COLD_CHANCE_SALT = 0xC01D_5EED_17L;
    private static final long COLD_VALUE_SALT = 0xC01D_0A1E_33L;
    private static final long EXPOSED_SALT = 0x0B5E_4ED_9001L;
    private static final long ARTESIAN_WELL_SALT = 0x4A27_E51A_77E1L;
    /** Share of the artesian springs that the world generator builds a self-flowing well over. */
    public static final double ARTESIAN_WELL_SHARE = .3;
    /** Source temperatures of cold mineral springs, °C: below the 25 °C of a hot spring by law. */
    public static final double COLD_MIN_CELSIUS = 8;
    public static final double COLD_MAX_CELSIUS = 24;
    /**
     * The kinds of water a cold mineral spring rises with. Only kinds that meet a therapeutic threshold whatever their temperature: a cold
     * spring with little in it would be neither a hot spring by law nor a therapeutic one. Real cold mineral springs are mostly carbon dioxide,
     * iron, sulfur and radon springs.
     */
    public static final Map<SpringArchetype, Integer> COLD_WEIGHTS = Map.of(SpringArchetype.CARBON_DIOXIDE, 4, SpringArchetype.IRON, 3,
        SpringArchetype.SULFUR, 2, SpringArchetype.RADIOACTIVE, 1);

    public record RegionSettings(double chance, double minCelsius, double maxCelsius, double coldChance, double exposedShare) {
    }

    public record Settings(double chanceMultiplier, double artesianShare, Map<SpringRegion, RegionSettings> regions, double coldMinCelsius,
        double coldMaxCelsius) {
        public static final Settings DEFAULT = defaults();

        private static Settings defaults() {
            var regions = new EnumMap<SpringRegion, RegionSettings>(SpringRegion.class);
            for (var region : SpringRegion.values()) {
                regions.put(region, new RegionSettings(region.defaultChance(), region.defaultMinCelsius(), region.defaultMaxCelsius(),
                    region.defaultColdChance(), region.defaultExposedShare()));
            }
            return new Settings(1.0, 0.1, Map.copyOf(regions), COLD_MIN_CELSIUS, COLD_MAX_CELSIUS);
        }

        public RegionSettings region(SpringRegion region) {
            return regions.getOrDefault(region, new RegionSettings(0, 25, 25, 0, 0));
        }
    }

    private SpringGenerator() {
    }

    /** The geothermal strength of a chunk, 0 to 1: a smooth field that is the same for a seed. */
    public static double geothermal(long seed, ChunkPos chunk) {
        return geothermal(geothermalNoise(seed), chunk);
    }

    /** The noise behind {@link #geothermal(long, ChunkPos)}, to keep for a seed rather than build per chunk. */
    public static SimplexNoise geothermalNoise(long seed) {
        return new SimplexNoise(new XoroshiroRandomSource(seed ^ NOISE_SALT));
    }

    public static double geothermal(SimplexNoise noise, ChunkPos chunk) {
        double value = noise.getValue(chunk.x / GEOTHERMAL_SCALE_CHUNKS, chunk.z / GEOTHERMAL_SCALE_CHUNKS);
        return Mth.clamp((value + 1) / 2, 0, 1);
    }

    /** How much more or less often springs rise for a geothermal strength: 0.25 times at 0, once at 0.5, twice at 1. */
    public static double geothermalFactor(double geothermal) {
        return geothermal < 0.5 ? 0.25 + 1.5 * geothermal : 1 + 2 * (geothermal - 0.5);
    }

    /** How much more or less often cold mineral springs rise: twice where the geothermal field is weakest, never where it is strongest. */
    public static double coldFactor(double geothermal) {
        return 2 * (1 - geothermal);
    }

    /** Cheap upper bound before a summit survey samples the biome and terrain height. */
    public static boolean possibleExposedMountain(long seed, ChunkPos chunk, Settings settings) {
        double roll = unit(hash(seed ^ CHANCE_SALT, chunk));
        double exposure = unit(hash(seed ^ EXPOSED_SALT, chunk));
        for (var region : MOUNTAINS) {
            var values = settings.region(region);
            if (exposure < values.exposedShare()
                && roll < values.chance() * settings.chanceMultiplier() * geothermalFactor(geothermal(seed, chunk))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the rolls of a chunk leave room for a spring in any region where springs are a matter of chance. Where they do not, the biome and
     * the height of the ground, which take far longer to work out, need not be known.
     */
    public static boolean possible(long seed, ChunkPos chunk, double geothermal, Settings settings) {
        double hot = unit(hash(seed ^ CHANCE_SALT, chunk));
        double cold = unit(hash(seed ^ COLD_CHANCE_SALT, chunk));
        for (var region : BY_CHANCE) {
            var values = settings.region(region);
            if (hot < values.chance() * settings.chanceMultiplier() * geothermalFactor(geothermal)
                || cold < values.coldChance() * settings.chanceMultiplier() * coldFactor(geothermal)) {
                return true;
            }
        }
        return false;
    }

    private static final SpringRegion[] BY_CHANCE = Arrays.stream(SpringRegion.values())
        .filter(region -> !region.surfaceWaterSprings() && !region.underground()).toArray(SpringRegion[]::new);

    private static final SpringRegion[] MOUNTAINS = { SpringRegion.PEAKS, SpringRegion.STONY_PEAKS, SpringRegion.FOOTHILLS };

    /**
     * A chunk's spring: a hot spring by its region's chance, or else, by a roll of its own, a cold mineral spring (DESIGN.md 3.2). The cold roll
     * only fills chunks without a hot spring, so adding cold springs left every hot spring of a seed as it was. Whether a hot spring wells up
     * at the surface is a roll of its own too, so it changes nothing else about the spring.
     */
    /** Keep the high-altitude siting roll independent of cooling during ascent. */
    private static double bedTemperature(SpringRegion region, RegionSettings limits, double roll) {
        double min = limits.minCelsius();
        if ((region == SpringRegion.PEAKS || region == SpringRegion.STONY_PEAKS)
                && min == 38 && limits.maxCelsius() == 98) {
            min = 50;
        }
        return Mth.lerp(roll, min, limits.maxCelsius());
    }

    public static double bedCelsius(long seed, ChunkPos chunk, SpringRegion region, Settings settings) {
        if (region == SpringRegion.HELL_VALLEY) {
            return valleySource(seed, Level.OVERWORLD, chunk).data().sourceKelvin() - 273.15;
        }
        double bias = Math.pow(2, 1 - 2 * geothermal(seed, chunk));
        var random = new XoroshiroRandomSource(hash(seed ^ VALUE_SALT, chunk));
        return bedTemperature(region, settings.region(region), Math.pow(random.nextDouble(), bias));
    }

    public static boolean ironValleyPool(ChunkPos chunk) {
        return Math.floorMod(chunk.x + 2 * chunk.z, 3) == 0;
    }

    public static SpringSource valleySource(long seed, ResourceKey<Level> dimension, ChunkPos chunk) {
        var random = new XoroshiroRandomSource(hash(seed ^ VALUE_SALT, chunk));
        var type = ironValleyPool(chunk) ? SpringArchetype.IRON : SpringArchetype.SULFUR;
        var mix = type.compose(random);
        var minerals = new EnumMap<>(mix.constituents());
        if (type == SpringArchetype.IRON) {
            minerals.put(Constituent.FERRIC, minerals.remove(Constituent.FERROUS));
        }
        var data = new SpringData(dimension, chunk.x, chunk.z, 358.15f + random.nextInt(14), (float) mix.ph(), minerals);
        return new SpringSource(data, 9, true, SpringRegion.HELL_VALLEY, type, false);
    }

    private static final long CAVE_SALT = 0x4CA7_E5EA_60D1L;

    /**
     * The spring a vent inside a cave draws, from the seed and the vent's chunk alone. It is separate from the spring a wellhead at the surface
     * would find under the same chunk, so caves change nothing about the other springs of a seed.
     */
    public static SpringSource caveSource(long seed, ResourceKey<Level> dimension, ChunkPos chunk, SpringRegion region, Settings settings) {
        var limits = settings.region(region);
        var always = Map.of(region, new RegionSettings(1, limits.minCelsius(), limits.maxCelsius(), 0, 1));
        return generate(seed ^ CAVE_SALT ^ region.ordinal(), dimension, chunk, region, 0.5,
            new Settings(1, settings.artesianShare(), always, settings.coldMinCelsius(), settings.coldMaxCelsius())).orElseThrow();
    }

    private static final long LAKE_SALT = 0x1A4E_5B07_90C3L;

    /** The spring that fills a lake between mountains, from the seed and its vent's chunk alone: hot enough to steam, with the minerals of its region. */
    public static SpringSource lakeSource(long seed, ResourceKey<Level> dimension, ChunkPos chunk, SpringRegion region, Settings settings) {
        var limits = settings.region(region);
        var always = Map.of(region, new RegionSettings(1, Math.max(44, limits.minCelsius()), Math.max(66, limits.maxCelsius()), 0, 1));
        return generate(seed ^ LAKE_SALT, dimension, chunk, region, 0.5,
            new Settings(1, settings.artesianShare(), always, settings.coldMinCelsius(), settings.coldMaxCelsius())).orElseThrow();
    }

    /**
     * Whether a chunk is searched for a cave: its roll must beat those of every chunk within {@code spacing}, which keeps searches, and so the
     * springs they find, apart without looking at any neighbour's terrain. The region's chance then thins them out.
     */
    public static boolean caveCandidate(long seed, ChunkPos chunk, SpringRegion region, int spacing, Settings settings) {
        long salted = seed ^ CAVE_SALT * (spacing + 1) ^ region.ordinal();
        return highest(salted, chunk, spacing)
            && unit(hash(salted ^ CHANCE_SALT, chunk)) < settings.region(region).chance() * settings.chanceMultiplier();
    }

    /** Whether a chunk's roll beats those of every chunk within {@code spacing}. */
    private static boolean highest(long salted, ChunkPos chunk, int spacing) {
        long roll = hash(salted, chunk);
        for (int dx = -spacing; dx <= spacing; dx++) {
            for (int dz = -spacing; dz <= spacing; dz++) {
                if ((dx != 0 || dz != 0) && hash(salted, new ChunkPos(chunk.x + dx, chunk.z + dz)) >= roll) {
                    return false;
                }
            }
        }
        return true;
    }

    private static final long MOUNTAIN_COLD_SALT = 0x3C0D_57EA_4C1FL;
    /** Chunks between the mountainsides that are searched for a cold spring, and the share of those that are. */
    public static final int MOUNTAIN_COLD_SPACING = 3;
    public static final double MOUNTAIN_COLD_CHANCE = .5;
    /** Source temperatures of the cold springs that run out of mountainsides, °C. */
    public static final double MOUNTAIN_COLD_MIN_CELSIUS = 4;
    public static final double MOUNTAIN_COLD_MAX_CELSIUS = 10;

    /**
     * The water that runs out of a mountainside as a cold mineral spring (冷鉱泉の湧き水), from the seed and the chunk alone: carbon dioxide water
     * at 10 °C at most. It is separate from the spring a wellhead finds under the chunk, so it changes nothing about the other springs of a seed.
     */
    public static SpringData mountainColdSpring(long seed, ResourceKey<Level> dimension, ChunkPos chunk) {
        var random = new XoroshiroRandomSource(hash(seed ^ MOUNTAIN_COLD_SALT ^ VALUE_SALT, chunk));
        double celsius = Mth.lerp(random.nextDouble(), MOUNTAIN_COLD_MIN_CELSIUS, MOUNTAIN_COLD_MAX_CELSIUS);
        var composition = SpringArchetype.CARBON_DIOXIDE.compose(random);
        // Rounded down, so that the temperature a sheet shows never exceeds the highest.
        float kelvin = (float) (Math.floor((celsius + 273.15) / SpringData.PRECISION) * SpringData.PRECISION);
        return new SpringData(dimension, chunk.x, chunk.z, kelvin, (float) composition.ph(), composition.constituents());
    }

    /** Whether a chunk is searched for a mountainside that a cold spring can run out of. */
    public static boolean mountainColdCandidate(long seed, ChunkPos chunk, double chance) {
        return highest(seed ^ MOUNTAIN_COLD_SALT, chunk, MOUNTAIN_COLD_SPACING)
            && unit(hash(seed ^ MOUNTAIN_COLD_SALT ^ CHANCE_SALT, chunk)) < chance;
    }

    public static Optional<SpringSource> generate(long seed, ResourceKey<Level> dimension, ChunkPos chunk, SpringRegion region, double geothermal,
        Settings settings) {
        var regionSettings = settings.region(region);
        if (region == SpringRegion.HELL_VALLEY) {
            return Optional.of(valleySource(seed, dimension, chunk));
        }
        // Yellowstone and the Caldera have a spring in every chunk, however weak the geothermal field: its puddles all need one to be fed from.
        double chance = regionSettings.chance() * settings.chanceMultiplier() * (region.surfaceWaterSprings() ? 1 : geothermalFactor(geothermal));
        if (chance <= 0 || unit(hash(seed ^ CHANCE_SALT, chunk)) >= chance) {
            return cold(seed, dimension, chunk, region, geothermal, settings);
        }
        var random = new XoroshiroRandomSource(hash(seed ^ VALUE_SALT, chunk));
        // A strong field pulls the temperature and the yield toward the top of their ranges, a weak one toward the bottom.
        double bias = Math.pow(2, 1 - 2 * geothermal);
        double celsius = bedTemperature(region, regionSettings, Math.pow(random.nextDouble(), bias));
        // Independent roll: leave the existing draws for yield, composition and exposure untouched.
        double cooling = unit(hash(seed ^ 0x31A89ED45B70C621L, chunk));
        double lower = Math.max(38.1, regionSettings.minCelsius());
        double upper = Math.min(41.9, regionSettings.maxCelsius());
        if (celsius >= 42 && cooling < .2 && lower <= upper) {
            celsius = Mth.lerp(cooling * 5, lower, upper);
        }
        int yield = MIN_YIELD + (int) Math.round(Math.pow(random.nextDouble(), bias) * (MAX_YIELD - MIN_YIELD));
        boolean artesian = random.nextDouble() < settings.artesianShare();
        var archetype = pick(region, random.nextInt(total(region)));
        var composition = archetype.compose(random);
        var data = new SpringData(dimension, chunk.x, chunk.z, (float) (celsius + 273.15), (float) composition.ph(), composition.constituents());
        boolean exposed = unit(hash(seed ^ EXPOSED_SALT, chunk)) < regionSettings.exposedShare();
        return Optional.of(new SpringSource(data, yield, artesian, region, archetype, exposed));
    }

    /**
     * Whether a chunk's artesian spring flows out of a stone well built over it (自噴井戸). A roll of its own, so it changes nothing else about
     * the spring; the share is {@link #ARTESIAN_WELL_SHARE} of the artesian ones, which are themselves a tenth of the springs.
     */
    public static boolean artesianWell(long seed, ChunkPos chunk) {
        return unit(hash(seed ^ ARTESIAN_WELL_SALT, chunk)) < ARTESIAN_WELL_SHARE;
    }

    static boolean lowlandExposure(long seed, ChunkPos chunk, Settings settings) {
        return unit(hash(seed ^ EXPOSED_SALT, chunk)) < settings.region(SpringRegion.LOWLAND).exposedShare() * 8;
    }

    private static Optional<SpringSource> cold(long seed, ResourceKey<Level> dimension, ChunkPos chunk, SpringRegion region, double geothermal,
        Settings settings) {
        double chance = settings.region(region).coldChance() * settings.chanceMultiplier() * coldFactor(geothermal);
        if (chance <= 0 || unit(hash(seed ^ COLD_CHANCE_SALT, chunk)) >= chance) {
            return Optional.empty();
        }
        var random = new XoroshiroRandomSource(hash(seed ^ COLD_VALUE_SALT, chunk));
        double celsius = Mth.lerp(random.nextDouble(), settings.coldMinCelsius(), settings.coldMaxCelsius());
        int yield = MIN_YIELD + (int) Math.round(random.nextDouble() * random.nextDouble() * (MAX_YIELD - MIN_YIELD));
        boolean artesian = random.nextDouble() < settings.artesianShare();
        var archetype = pick(COLD_WEIGHTS, random.nextInt(total(COLD_WEIGHTS)));
        var composition = archetype.compose(random);
        var data = new SpringData(dimension, chunk.x, chunk.z, (float) (celsius + 273.15), (float) composition.ph(), composition.constituents());
        return Optional.of(new SpringSource(data, yield, artesian, region, archetype));
    }

    private static int total(SpringRegion region) {
        return total(region.weights());
    }

    private static int total(Map<SpringArchetype, Integer> weights) {
        int total = 0;
        for (int weight : weights.values()) {
            total += weight;
        }
        return Math.max(1, total);
    }

    /** The kind of water at a roll below the region's total weight, in a fixed order so a seed always picks the same one. */
    private static SpringArchetype pick(SpringRegion region, int roll) {
        return pick(region.weights(), roll);
    }

    private static SpringArchetype pick(Map<SpringArchetype, Integer> weights, int roll) {
        for (var archetype : SpringArchetype.values()) {
            int weight = weights.getOrDefault(archetype, 0);
            if (roll < weight) {
                return archetype;
            }
            roll -= weight;
        }
        return SpringArchetype.SIMPLE;
    }

    /** A well-mixed 64-bit hash of a seed and a chunk (SplitMix64's finalizer). */
    static long hash(long seed, ChunkPos chunk) {
        long value = seed + 0x9E3779B97F4A7C15L * chunk.x + 0xC2B2AE3D27D4EB4FL * chunk.z;
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    /** The top 53 bits of a hash as a number from 0 up to 1. */
    private static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }
}
