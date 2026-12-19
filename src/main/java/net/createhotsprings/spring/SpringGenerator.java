package net.createhotsprings.spring;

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

    public record RegionSettings(double chance, double minCelsius, double maxCelsius) {
    }

    public record Settings(double chanceMultiplier, double artesianShare, Map<SpringRegion, RegionSettings> regions) {
        public static final Settings DEFAULT = defaults();

        private static Settings defaults() {
            var regions = new EnumMap<SpringRegion, RegionSettings>(SpringRegion.class);
            for (var region : SpringRegion.values()) {
                regions.put(region, new RegionSettings(region.defaultChance(), region.defaultMinCelsius(), region.defaultMaxCelsius()));
            }
            return new Settings(1.0, 0.1, Map.copyOf(regions));
        }

        public RegionSettings region(SpringRegion region) {
            return regions.getOrDefault(region, new RegionSettings(0, 25, 25));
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

    public static Optional<SpringSource> generate(long seed, ResourceKey<Level> dimension, ChunkPos chunk, SpringRegion region, double geothermal,
        Settings settings) {
        var regionSettings = settings.region(region);
        double chance = regionSettings.chance() * settings.chanceMultiplier() * geothermalFactor(geothermal);
        if (chance <= 0 || unit(hash(seed ^ CHANCE_SALT, chunk)) >= chance) {
            return Optional.empty();
        }
        var random = new XoroshiroRandomSource(hash(seed ^ VALUE_SALT, chunk));
        // A strong field pulls the temperature and the yield toward the top of their ranges, a weak one toward the bottom.
        double bias = Math.pow(2, 1 - 2 * geothermal);
        double celsius = Mth.lerp(Math.pow(random.nextDouble(), bias), regionSettings.minCelsius(), regionSettings.maxCelsius());
        int yield = MIN_YIELD + (int) Math.round(Math.pow(random.nextDouble(), bias) * (MAX_YIELD - MIN_YIELD));
        boolean artesian = random.nextDouble() < settings.artesianShare();
        var archetype = pick(region, random.nextInt(total(region)));
        var composition = archetype.compose(random);
        var data = new SpringData(dimension, chunk.x, chunk.z, (float) (celsius + 273.15), (float) composition.ph(), composition.constituents());
        return Optional.of(new SpringSource(data, yield, artesian, region, archetype));
    }

    private static int total(SpringRegion region) {
        int total = 0;
        for (int weight : region.weights().values()) {
            total += weight;
        }
        return Math.max(1, total);
    }

    /** The kind of water at a roll below the region's total weight, in a fixed order so a seed always picks the same one. */
    private static SpringArchetype pick(SpringRegion region, int roll) {
        for (var archetype : SpringArchetype.values()) {
            int weight = region.weights().getOrDefault(archetype, 0);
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
