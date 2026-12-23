package net.createhotsprings.spring;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/**
 * Kinds of ground a chunk's surface biome stands for, after real hot spring regions: volcanic peaks and their foothills give hot acidic and
 * sulfur springs, plains give deep groundwater, coasts give old seawater, and granite gives radon (DESIGN.md 3.2). Hot springs rise most
 * often in the mountains, and there most often well up at the surface.
 */
public enum SpringRegion {
    PEAKS("peaks", 0.20, 38, 98, 0.01, 0.55, weights(SpringArchetype.ACIDIC, 4, SpringArchetype.SULFUR, 4, SpringArchetype.SULFATE, 3, SpringArchetype.CHLORIDE, 1)),
    /** Stony peaks: volcanic peaks that are also granite. */
    STONY_PEAKS("stony_peaks", 0.20, 38, 98, 0.01, 0.55,
        weights(SpringArchetype.ACIDIC, 4, SpringArchetype.SULFUR, 4, SpringArchetype.SULFATE, 3, SpringArchetype.CHLORIDE, 1, SpringArchetype.RADIOACTIVE, 3)),
    FOOTHILLS("foothills", 0.14, 35, 75, 0.04, 0.35,
        weights(SpringArchetype.SIMPLE, 4, SpringArchetype.SULFUR, 3, SpringArchetype.CARBON_DIOXIDE, 3, SpringArchetype.HYDROGEN_CARBONATE, 1)),
    BADLANDS("badlands", 0.06, 40, 80, 0.01, 0.03, weights(SpringArchetype.SULFATE, 4, SpringArchetype.IRON, 4, SpringArchetype.SIMPLE, 1)),
    ARID("arid", 0.03, 30, 60, 0.01, 0.02, weights(SpringArchetype.SULFATE, 4, SpringArchetype.CHLORIDE, 4, SpringArchetype.SIMPLE, 1)),
    COAST("coast", 0.06, 30, 80, 0.02, 0.02, weights(SpringArchetype.CHLORIDE, 5, SpringArchetype.IODINE, 3, SpringArchetype.SIMPLE, 1)),
    /** Stony shores: a coast that is also granite. */
    STONY_SHORE("stony_shore", 0.06, 30, 80, 0.02, 0.02,
        weights(SpringArchetype.CHLORIDE, 5, SpringArchetype.IODINE, 3, SpringArchetype.SIMPLE, 1, SpringArchetype.RADIOACTIVE, 3)),
    SNOWY("snowy", 0.05, 35, 75, 0.02, 0.03, weights(SpringArchetype.SIMPLE, 4, SpringArchetype.CHLORIDE, 3, SpringArchetype.SULFUR, 1)),
    LOWLAND("lowland", 0.03, 25, 50, 0.04, 0.02,
        weights(SpringArchetype.SIMPLE, 4, SpringArchetype.HYDROGEN_CARBONATE, 3, SpringArchetype.IODINE, 2, SpringArchetype.CHLORIDE, 1)),
    /** Terralith's Yellowstone: every spring there is a hot sulfur spring, and it is wherever its puddles are (DESIGN.md 3.4). */
    YELLOWSTONE("yellowstone", 1.0, 55, 95, 0, 0, weights(SpringArchetype.SULFUR, 1)),
    /** Terralith's Caldera: like Yellowstone, every spring there is a hot sulfur spring, and it is wherever its lakes are. */
    CALDERA("caldera", 1.0, 55, 95, 0, 0, weights(SpringArchetype.SULFUR, 1)),
    /** Hot iron and sulfur springs feed the mineral pools and geysers. */
    HELL_VALLEY("hell_valley", 1.0, 85, 98, 0, 0, weights(SpringArchetype.SULFUR, 2, SpringArchetype.IRON, 1)),
    /** Springs that rise into a cavern, found by {@link net.createhotsprings.worldgen.CaveSpring}: volcanic gas and limestone water. */
    CAVE("cave", 1.0, 40, 92, 0, 1,
        weights(SpringArchetype.SULFUR, 5, SpringArchetype.HYDROGEN_CARBONATE, 3, SpringArchetype.SULFATE, 2)),
    /**
     * Hot ground inside a sea cave (海食洞), found by {@link net.createhotsprings.river.RiverSprings}: mostly old seawater, hot enough to mix with
     * the sea as a river spring does with the river.
     */
    SEA_CAVE("sea_cave", 1.0, 45, 90, 0, 1,
        weights(SpringArchetype.CHLORIDE, 5, SpringArchetype.IODINE, 2, SpringArchetype.SULFUR, 2)),
    SWAMP("swamp", 0.04, 25, 45, 0.03, 0.02, weights(SpringArchetype.HYDROGEN_CARBONATE, 4, SpringArchetype.IRON, 3, SpringArchetype.SIMPLE, 1)),
    /** Oceans, rivers, caves and other dimensions: no wellhead could stand on the spring. */
    NONE("none", 0, 25, 25, 0, 0, Map.of());

    private static final Set<ResourceKey<Biome>> PEAK_BIOMES = Set.of(Biomes.JAGGED_PEAKS, Biomes.FROZEN_PEAKS);
    private static final Set<ResourceKey<Biome>> FOOTHILL_BIOMES = Set.of(Biomes.MEADOW, Biomes.GROVE, Biomes.SNOWY_SLOPES, Biomes.WINDSWEPT_HILLS,
        Biomes.WINDSWEPT_GRAVELLY_HILLS, Biomes.WINDSWEPT_FOREST, Biomes.CHERRY_GROVE);
    private static final Set<ResourceKey<Biome>> ARID_BIOMES = Set.of(Biomes.DESERT, Biomes.SAVANNA, Biomes.SAVANNA_PLATEAU, Biomes.WINDSWEPT_SAVANNA);
    private static final Set<ResourceKey<Biome>> COAST_BIOMES = Set.of(Biomes.BEACH, Biomes.SNOWY_BEACH);
    private static final Set<ResourceKey<Biome>> SNOWY_BIOMES = Set.of(Biomes.SNOWY_PLAINS, Biomes.ICE_SPIKES, Biomes.SNOWY_TAIGA);
    private static final Set<ResourceKey<Biome>> SWAMP_BIOMES = Set.of(Biomes.SWAMP, Biomes.MANGROVE_SWAMP);
    private static final Set<ResourceKey<Biome>> NO_SPRING_BIOMES = Set.of(Biomes.DEEP_DARK, Biomes.DRIPSTONE_CAVES, Biomes.LUSH_CAVES,
        Biomes.MUSHROOM_FIELDS, Biomes.THE_VOID);

    private final String id;
    private final double defaultChance;
    private final double defaultMinCelsius;
    private final double defaultMaxCelsius;
    private final double defaultColdChance;
    private final double defaultExposedShare;
    private final Map<SpringArchetype, Integer> weights;

    SpringRegion(String id, double defaultChance, double defaultMinCelsius, double defaultMaxCelsius, double defaultColdChance,
        double defaultExposedShare, Map<SpringArchetype, Integer> weights) {
        this.id = id;
        this.defaultColdChance = defaultColdChance;
        this.defaultExposedShare = defaultExposedShare;
        this.defaultChance = defaultChance;
        this.defaultMinCelsius = defaultMinCelsius;
        this.defaultMaxCelsius = defaultMaxCelsius;
        this.weights = weights;
    }

    private static Map<SpringArchetype, Integer> weights(Object... pairs) {
        var weights = new EnumMap<SpringArchetype, Integer>(SpringArchetype.class);
        for (int index = 0; index < pairs.length; index += 2) {
            weights.put((SpringArchetype) pairs[index], (Integer) pairs[index + 1]);
        }
        return Map.copyOf(weights);
    }

    /** Key-based so the same mapping works for the mod and the data pack, without loading either. */
    public static SpringRegion terrainRegion(ResourceLocation id, SpringRegion fallback) {
        if (id.equals(net.createhotsprings.worldgen.HellValleyBiomes.KEY.location())) {
            return HELL_VALLEY;
        }
        if (!id.getNamespace().equals("terralith")) {
            return fallback;
        }
        String path = id.getPath();
        if (path.startsWith("cave/") || path.startsWith("skylands_")) {
            return NONE;
        }
        return switch (path) {
            case "yellowstone" -> YELLOWSTONE;
            case "caldera" -> CALDERA;
            case "volcanic_crater", "volcanic_peaks", "emerald_peaks",
                "haze_mountain", "scarlet_mountains", "frozen_cliffs" -> PEAKS;
            case "rocky_mountains", "granite_cliffs", "stony_spires", "yosemite_cliffs", "basalt_cliffs",
                "windswept_spires", "white_cliffs" -> STONY_PEAKS;
            case "alpine_grove", "alpine_highlands", "forested_highlands", "highlands", "jungle_mountains",
                "sakura_grove", "snowy_cherry_grove", "temperate_highlands", "yosemite_lowlands",
                "blooming_plateau", "sakura_valley", "savanna_slopes" -> FOOTHILLS;
            case "gravel_beach" -> STONY_SHORE;
            case "orchid_swamp", "ice_marsh" -> SWAMP;
            case "deep_warm_ocean", "warm_river" -> NONE;
            case "amethyst_canyon", "bryce_canyon", "painted_mountains", "savanna_badlands", "snowy_badlands",
                "warped_mesa", "white_mesa" -> BADLANDS;
            case "arid_highlands", "ancient_sands", "desert_canyon", "desert_oasis", "desert_spires",
                "gravel_desert", "lush_desert", "red_oasis", "sandstone_valley" -> ARID;
            case "glacial_chasm", "snowy_maple_forest", "snowy_shield", "siberian_grove", "siberian_taiga",
                "wintry_forest", "wintry_lowlands" -> SNOWY;
            default -> fallback;
        };
    }

    /** Regions whose surface water is all turned into hot sulfur springs, and whose every chunk has a spring to feed them. */
    public boolean surfaceWaterSprings() {
        return this == YELLOWSTONE || this == CALDERA || this == HELL_VALLEY;
    }

    /** Regions of springs that rise underground, which no chunk's own spring belongs to. */
    public boolean underground() {
        return this == CAVE || this == SEA_CAVE;
    }

    /** Tectonic can lift ordinarily lowland biomes well above the tree line. */
    public SpringRegion atElevation(int aboveSea, boolean tectonic) {
        if (tectonic && aboveSea >= 96 && (this == LOWLAND || this == SNOWY)) {
            return FOOTHILLS;
        }
        return this;
    }

    /** The region of a surface biome. Overworld land biomes the table does not name count as lowland. */
    public static SpringRegion of(Holder<Biome> biome) {
        var key = biome.unwrapKey();
        var fallback = classify(biome);
        return key.isPresent() ? terrainRegion(key.get().location(), fallback) : fallback;
    }

    private static SpringRegion classify(Holder<Biome> biome) {
        if (biome.is(Biomes.STONY_PEAKS)) {
            return STONY_PEAKS;
        }
        if (biome.is(Biomes.STONY_SHORE)) {
            return STONY_SHORE;
        }
        if (is(biome, PEAK_BIOMES)) {
            return PEAKS;
        }
        // Other mods' mountains count as foothills.
        if (is(biome, FOOTHILL_BIOMES) || biome.is(BiomeTags.IS_MOUNTAIN)) {
            return FOOTHILLS;
        }
        if (biome.is(BiomeTags.IS_BADLANDS)) {
            return BADLANDS;
        }
        if (is(biome, ARID_BIOMES)) {
            return ARID;
        }
        if (is(biome, COAST_BIOMES)) {
            return COAST;
        }
        if (is(biome, SNOWY_BIOMES)) {
            return SNOWY;
        }
        if (is(biome, SWAMP_BIOMES)) {
            return SWAMP;
        }
        if (!biome.is(BiomeTags.IS_OVERWORLD) || biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || is(biome, NO_SPRING_BIOMES)) {
            return NONE;
        }
        return LOWLAND;
    }

    private static boolean is(Holder<Biome> biome, Set<ResourceKey<Biome>> keys) {
        return biome.unwrapKey().map(keys::contains).orElse(false);
    }

    public String id() {
        return id;
    }

    public double defaultChance() {
        return defaultChance;
    }

    public double defaultMinCelsius() {
        return defaultMinCelsius;
    }

    public double defaultMaxCelsius() {
        return defaultMaxCelsius;
    }

    /** Chance of a cold mineral spring (冷鉱泉) per chunk that has no hot spring, before the geothermal strength. */
    public double defaultColdChance() {
        return defaultColdChance;
    }

    /**
     * Share of the hot springs here that well up at the surface into a natural pool (野湯) of their own, rather than staying underground
     * for a wellhead to find. Most in the mountains, where real wild hot springs are.
     */
    public double defaultExposedShare() {
        return defaultExposedShare;
    }

    /** How often each kind of water rises here, relative to the others. */
    public Map<SpringArchetype, Integer> weights() {
        return weights;
    }
}
