package net.createhotsprings.spring;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.worldgen.HellValleyBiomeSource;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.level.saveddata.SavedData;

/** Per-world spring cache and flow metering. Withdrawal never changes a source. */
public final class SpringSources extends SavedData {
    private static final String NAME = CreateHotSprings.MOD_ID + "_springs";
    private final ServerLevel level;
    private final Map<Long, Optional<SpringSource>> cache = new HashMap<>();
    private final Map<Long, Pumped> pumped = new HashMap<>();
    private SimplexNoise noise;

    private record Pumped(long tick, int amount) {
    }

    /** Creates isolated state for tests. Live worlds use get(level). */
    public SpringSources(ServerLevel level) {
        this.level = level;
    }

    public static SpringSources get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(() -> new SpringSources(level),
            (tag, registries) -> load(level, tag)), NAME);
    }

    /** The spring under a chunk, if it has one. */
    public synchronized Optional<SpringSource> source(ChunkPos chunk) {
        return cache.computeIfAbsent(chunk.toLong(), key -> generated(level, chunk, geothermal(chunk)));
    }

    /** The geothermal strength over a chunk, 0 to 1, which the geothermal meter reads. */
    public synchronized double geothermal(ChunkPos chunk) {
        if (noise == null) {
            noise = SpringGenerator.geothermalNoise(level.getSeed());
        }
        return SpringGenerator.geothermal(noise, chunk);
    }

    /** The region of the biome at the middle of a chunk's surface, as the world generator places it, whether or not the chunk is loaded. */
    public SpringRegion region(ChunkPos chunk) {
        return region(level, chunk);
    }

    private static final ResourceLocation TECTONIC_TERRAIN = ResourceLocation.fromNamespaceAndPath("tectonic", "base_terrain");

    /** Check the loaded terrain pack, including data-pack installations without a mod entry. */
    public static boolean tectonic(RegistryAccess access) {
        return access.registryOrThrow(Registries.DENSITY_FUNCTION).containsKey(TECTONIC_TERRAIN);
    }

    private static SpringRegion region(ServerLevel level, ChunkPos chunk) {
        return region(level, chunk, height(level, chunk));
    }

    /** The height of the ground at the middle of a chunk. The generator works a whole column of noise out for it. */
    private static int height(ServerLevel level, ChunkPos chunk) {
        var source = level.getChunkSource();
        return source.getGenerator().getBaseHeight(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), Heightmap.Types.WORLD_SURFACE_WG, level,
            source.randomState());
    }

    /** The region of a chunk whose ground is known to lie at a height, worked out without any saved data. */
    public static SpringRegion region(ServerLevel level, ChunkPos chunk, int y) {
        var source = level.getChunkSource();
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        var region = SpringRegion.of(level.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y - 1), QuartPos.fromBlock(z)));
        return region.atElevation(y - 1 - source.getGenerator().getSeaLevel(), tectonic(level.registryAccess()));
    }

    /**
     * The seed's spring under a chunk, worked out afresh without the cache or any saved data: for the world generator, whose threads must not
     * touch a level's saved data. It is the spring {@link #source(ChunkPos)} gives, unless a GameTest placed another.
     */
    public static Optional<SpringSource> generated(ServerLevel level, ChunkPos chunk) {
        return generated(level, chunk, SpringGenerator.geothermal(level.getSeed(), chunk));
    }

    /** Whether a chunk may lie in a region where every chunk has a spring: in a hell valley, or anywhere if the world has biomes of that kind. */
    private static boolean alwaysSprings(ServerLevel level, ChunkPos chunk) {
        var biomes = level.getChunkSource().getGenerator().getBiomeSource();
        var known = kinds;
        if (known.biomes().get() != biomes) {
            boolean everywhere = false;
            boolean valleys = false;
            for (var biome : biomes.possibleBiomes()) {
                var region = SpringRegion.of(biome);
                valleys |= region == SpringRegion.HELL_VALLEY;
                everywhere |= region.surfaceWaterSprings() && region != SpringRegion.HELL_VALLEY;
            }
            known = new Kinds(new WeakReference<>(biomes), everywhere, valleys);
            kinds = known;
        }
        if (known.everywhere()) {
            return true;
        }
        if (!(biomes instanceof HellValleyBiomeSource source)) {
            return known.valleys();
        }
        var valleys = source.chs$valleys(level.getChunkSource().randomState().sampler());
        return valleys == null ? known.valleys() : valleys.contains(QuartPos.toBlock(QuartPos.fromBlock(chunk.getMiddleBlockX())),
            QuartPos.toBlock(QuartPos.fromBlock(chunk.getMiddleBlockZ())));
    }

    /** What kinds of ground a biome source has. */
    private record Kinds(WeakReference<BiomeSource> biomes, boolean everywhere, boolean valleys) { }

    private static volatile Kinds kinds = new Kinds(new WeakReference<>(null), false, false);

    /**
     * The springs worked out so far, for every thread: the generator asks for the same chunk in several steps, and the server again when it sends
     * the chunk. They hold for the settings they were made with.
     */
    private record Known(SpringGenerator.Settings settings, Map<Long, Optional<SpringSource>> springs) { }

    private static final Map<ServerLevel, Known> KNOWN = new WeakHashMap<>();
    private static final int MOST_KNOWN = 16384;

    private static Optional<SpringSource> generated(ServerLevel level, ChunkPos chunk, double geothermal) {
        var settings = HSConfig.settings();
        Known known;
        synchronized (KNOWN) {
            known = KNOWN.get(level);
            if (known == null || !known.settings().equals(settings)) {
                known = new Known(settings, new ConcurrentHashMap<>());
                KNOWN.put(level, known);
            }
        }
        var spring = known.springs().get(chunk.toLong());
        if (spring == null) {
            spring = generate(level, chunk, geothermal, settings);
            if (known.springs().size() >= MOST_KNOWN) {
                known.springs().clear();
            }
            known.springs().put(chunk.toLong(), spring);
        }
        return spring;
    }

    private static Optional<SpringSource> generate(ServerLevel level, ChunkPos chunk, double geothermal, SpringGenerator.Settings settings) {
        if (!SpringGenerator.possible(level.getSeed(), chunk, geothermal, settings) && !alwaysSprings(level, chunk)) {
            return Optional.empty();
        }
        int y = height(level, chunk);
        var result = SpringGenerator.generate(level.getSeed(), level.dimension(), chunk, region(level, chunk, y), geothermal, settings);
        if (result.isEmpty() || result.get().region() != SpringRegion.LOWLAND || result.get().exposed()
            || result.get().data().sourceKelvin() < 298.15f || !SpringGenerator.lowlandExposure(level.getSeed(), chunk, settings)) {
            return result;
        }
        // Sample noise biomes without requesting adjacent chunks. A dry bank can border a river in the next chunk.
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        var gen = level.getChunkSource();
        boolean forest = level.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y - 1), QuartPos.fromBlock(z))
            .is(net.minecraft.tags.BiomeTags.IS_FOREST);
        for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if (forest || level.getUncachedNoiseBiome(QuartPos.fromBlock(x + dir.getStepX() * 12),
                QuartPos.fromBlock(gen.getGenerator().getSeaLevel()), QuartPos.fromBlock(z + dir.getStepZ() * 12))
                .is(net.minecraft.tags.BiomeTags.IS_RIVER)) {
                var spring = result.get();
                return Optional.of(new SpringSource(spring.data(), spring.yield(), spring.artesian(), spring.region(), spring.archetype(), true));
            }
        }
        return result;
    }

    /** Puts a spring under a chunk in place of the seed's until the cache is cleared or the server stops. For GameTests. */
    public synchronized void place(ChunkPos chunk, Optional<SpringSource> source) {
        cache.put(chunk.toLong(), source);
    }

    /** Forgets the springs worked out so far, so that changed settings take effect. */
    public synchronized void clearCache() {
        cache.clear();
        noise = null;
    }

    public double drawdown(ChunkPos chunk) {
        return 0;
    }

    public double outletKelvin(ChunkPos chunk, SpringSource source) {
        return source.data().sourceKelvin();
    }

    public int maxRate(ChunkPos chunk, SpringSource source) {
        return Integer.MAX_VALUE;
    }

    public int available(ChunkPos chunk, SpringSource source) {
        return maxRate(chunk, source);
    }

    public synchronized int pumpedThisTick(ChunkPos chunk) {
        return pumpedThisTick(chunk.toLong());
    }

    private int pumpedThisTick(long key) {
        var entry = pumped.get(key);
        return entry != null && entry.tick() == level.getGameTime() ? entry.amount() : 0;
    }

    /** Records water taken from a spring. */
    public synchronized void pump(ChunkPos chunk, SpringSource source, int amount) {
        if (amount <= 0) {
            return;
        }
        long key = chunk.toLong();
        long now = level.getGameTime();
        int before = pumpedThisTick(key);
        pumped.put(key, new Pumped(now, (int) Math.min(Integer.MAX_VALUE, (long) before + amount)));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return tag;
    }

    private static SpringSources load(ServerLevel level, CompoundTag tag) {
        return new SpringSources(level);
    }
}
