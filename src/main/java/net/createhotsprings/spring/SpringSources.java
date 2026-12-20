package net.createhotsprings.spring;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.config.HSConfig;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The springs of one dimension. What a chunk's spring is gets worked out again from the seed and kept only in memory; what is saved is the
 * water level of springs that have been pumped too hard (DESIGN.md 3.3). Levels recover lazily: a level is only brought up to date when it is
 * read or pumped, from the tick of its last over-pumping.
 */
public final class SpringSources extends SavedData {
    private static final String NAME = CreateHotSprings.MOD_ID + "_springs";
    /** Ticks a spring takes to recover from empty: one Minecraft day. */
    public static final long RECOVERY_TICKS = 24000;
    /** Ticks of pumping twice the yield that take a full spring to empty: half a day. */
    public static final long DRAWDOWN_TICKS = 12000;
    /** °C an empty spring rises cooler than its source temperature. */
    public static final double MAX_TEMPERATURE_DROP = 10;
    /** Share by which an empty spring's most rate falls. */
    public static final double MAX_RATE_DROP = 0.3;

    private final ServerLevel level;
    private final Map<Long, Optional<SpringSource>> cache = new HashMap<>();
    private final Map<Long, WaterLevel> levels = new HashMap<>();
    private final Map<Long, Pumped> pumped = new HashMap<>();
    private SimplexNoise noise;

    /** A spring's level from 0 (empty) to 1 (full) at {@code since}, recovering from then on. */
    private record WaterLevel(double level, long since) {
    }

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
        var source = level.getChunkSource();
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        int y = source.getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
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

    private static Optional<SpringSource> generated(ServerLevel level, ChunkPos chunk, double geothermal) {
        var settings = HSConfig.settings();
        var result = SpringGenerator.generate(level.getSeed(), level.dimension(), chunk, region(level, chunk), geothermal, settings);
        if (result.isEmpty() || result.get().region() != SpringRegion.LOWLAND || result.get().exposed()
            || result.get().data().sourceKelvin() < 298.15f || !SpringGenerator.lowlandExposure(level.getSeed(), chunk, settings)) {
            return result;
        }
        // Sample noise biomes without requesting adjacent chunks. A dry bank can border a river in the next chunk.
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        var gen = level.getChunkSource();
        int y = gen.getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, gen.randomState());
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

    /** Forgets the springs worked out so far, so that changed settings take effect. Water levels stay. */
    public synchronized void clearCache() {
        cache.clear();
        noise = null;
    }

    /** 0 when a spring is full, 1 when it is empty. */
    public synchronized double drawdown(ChunkPos chunk) {
        return 1 - level(chunk.toLong(), level.getGameTime());
    }

    /** The temperature water rises at now, lower than the source temperature while the spring is drawn down. */
    public double outletKelvin(ChunkPos chunk, SpringSource source) {
        return source.data().sourceKelvin() - MAX_TEMPERATURE_DROP * drawdown(chunk);
    }

    /** The most a spring gives in a tick while drawn down, before what wells on it have pumped this tick. */
    public int maxRate(ChunkPos chunk, SpringSource source) {
        return (int) Math.round(source.yield() * SpringSource.MAX_RATE_FACTOR * (1 - MAX_RATE_DROP * drawdown(chunk)));
    }

    /** mB wells may still pump from a spring this tick. Wells in one chunk share it. */
    public synchronized int available(ChunkPos chunk, SpringSource source) {
        return Math.max(0, maxRate(chunk, source) - pumpedThisTick(chunk.toLong()));
    }

    /** mB pumped from the spring so far this tick, by every well on it. */
    public synchronized int pumpedThisTick(ChunkPos chunk) {
        return pumpedThisTick(chunk.toLong());
    }

    private int pumpedThisTick(long key) {
        var entry = pumped.get(key);
        return entry != null && entry.tick() == level.getGameTime() ? entry.amount() : 0;
    }

    /** Records water taken from a spring. What goes over its yield in a tick lowers its level. */
    public synchronized void pump(ChunkPos chunk, SpringSource source, int amount) {
        if (amount <= 0) {
            return;
        }
        long key = chunk.toLong();
        long now = level.getGameTime();
        int before = pumpedThisTick(key);
        int after = before + amount;
        pumped.put(key, new Pumped(now, after));
        int excess = Math.max(0, after - source.yield()) - Math.max(0, before - source.yield());
        if (excess > 0) {
            double current = level(key, now);
            double lowered = Math.max(0, current - excess / ((double) source.yield() * DRAWDOWN_TICKS));
            // Ticks of over-pumping do not count toward recovery.
            levels.put(key, new WaterLevel(lowered, now + 1));
            setDirty();
        }
    }

    private double level(long key, long now) {
        var entry = levels.get(key);
        if (entry == null) {
            return 1;
        }
        double recovered = Mth.clamp(entry.level() + Math.max(0, now - entry.since()) / (double) RECOVERY_TICKS, 0, 1);
        if (recovered >= 1) {
            levels.remove(key);
            setDirty();
        }
        return recovered;
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var list = new ListTag();
        long now = level.getGameTime();
        for (var key : levels.keySet().toArray(Long[]::new)) {
            if (level(key, now) >= 1) {
                continue;
            }
            var entry = levels.get(key);
            var chunk = new ChunkPos(key);
            var spring = new CompoundTag();
            spring.putInt("x", chunk.x);
            spring.putInt("z", chunk.z);
            spring.putDouble("level", entry.level());
            spring.putLong("since", entry.since());
            list.add(spring);
        }
        tag.put("levels", list);
        return tag;
    }

    private static SpringSources load(ServerLevel level, CompoundTag tag) {
        var sources = new SpringSources(level);
        for (var element : tag.getList("levels", Tag.TAG_COMPOUND)) {
            var spring = (CompoundTag) element;
            long key = ChunkPos.asLong(spring.getInt("x"), spring.getInt("z"));
            sources.levels.put(key, new WaterLevel(Mth.clamp(spring.getDouble("level"), 0, 1), spring.getLong("since")));
        }
        return sources;
    }
}
