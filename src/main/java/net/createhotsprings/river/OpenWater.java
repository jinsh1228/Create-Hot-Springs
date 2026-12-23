package net.createhotsprings.river;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.TerrainDensity;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.Tags;

/**
 * Tells whether the water in a cave is that of the sea or of a river: whether one can swim out of it, at the height of the sea, to an ocean or
 * a river under the open sky. Like {@link SeaCaves} it asks only the noise of the terrain, so it loads no chunk. Used by one thread.
 */
final class OpenWater {
    /** How far from where it starts a way out is looked for. */
    private static final int REACH = 128;
    /** Layers of cells over the water that must be open for it to lie under the sky. */
    private static final int SKY_LAYERS = 6;
    /** Every so many corners along a way out the generator is asked whether water stands there: caves may be dry below the sea's surface. */
    private static final int SOUNDING = 4;
    /** How often it may be asked in all, since it takes milliseconds to answer. */
    private static final int SOUNDINGS = 24;

    private final NoiseBasedChunkGenerator generator;
    private final RandomState random;
    private final LevelHeightAccessor heights;
    private final DensityFunction density;
    private final int sea;
    private final int width;
    private final int layer;
    private final Long2BooleanOpenHashMap open = new Long2BooleanOpenHashMap();
    /** Corners from which no way out was found. */
    private final LongOpenHashSet shut = new LongOpenHashSet();
    private final Long2BooleanOpenHashMap wet = new Long2BooleanOpenHashMap();

    OpenWater(NoiseBasedChunkGenerator generator, RandomState random, LevelHeightAccessor heights) {
        this.generator = generator;
        this.random = random;
        this.heights = heights;
        sea = generator.getSeaLevel();
        width = generator.generatorSettings().value().noiseSettings().getCellWidth();
        layer = generator.generatorSettings().value().noiseSettings().getCellHeight();
        density = density(random);
    }

    /** The density of the terrain, with what is shared between the layers of a column worked out once. */
    static DensityFunction density(RandomState random) {
        Map<DensityFunction, DensityFunction> shared = new HashMap<>();
        return TerrainDensity.with(random, function -> shared.computeIfAbsent(function, TerrainSampler::cached)).orElse(random.router().finalDensity());
    }

    /** What the water at a place belongs to: a sea cave for the sea, a cave for a river, and nothing for water that is shut in. */
    Optional<SpringRegion> from(int fromX, int fromZ) {
        var dry = new LongOpenHashSet();
        while (true) {
            var before = new Long2LongOpenHashMap();
            var queue = new ArrayDeque<Long>();
            long start = ChunkPos.asLong(Math.floorDiv(fromX, width), Math.floorDiv(fromZ, width));
            if (!shut.contains(start) && !dry.contains(start) && open(start)) {
                before.put(start, start);
                queue.add(start);
            }
            long out = 0;
            SpringRegion found = null;
            while (!queue.isEmpty()) {
                long corner = queue.remove();
                found = outside(corner);
                if (found != null) {
                    out = corner;
                    break;
                }
                for (int side = 0; side < 4; side++) {
                    int x = ChunkPos.getX(corner) + (side == 0 ? 1 : side == 1 ? -1 : 0);
                    int z = ChunkPos.getZ(corner) + (side == 2 ? 1 : side == 3 ? -1 : 0);
                    long next = ChunkPos.asLong(x, z);
                    if (!before.containsKey(next) && !dry.contains(next) && Math.abs(x * width - fromX) <= REACH
                        && Math.abs(z * width - fromZ) <= REACH && open(next)) {
                        before.put(next, corner);
                        queue.add(next);
                    }
                }
            }
            if (found == null) {
                shut.addAll(before.keySet());
                return Optional.empty();
            }
            var way = new ArrayList<Long>();
            for (long corner = out;; corner = before.get(corner)) {
                way.add(corner);
                if (before.get(corner) == corner) {
                    break;
                }
            }
            boolean blocked = false;
            for (int i = 0; i < way.size() && !blocked; i += SOUNDING) {
                long corner = way.get(i);
                if (!wet.containsKey(corner) && wet.size() >= SOUNDINGS) {
                    return Optional.empty();
                }
                if (!wet(corner)) {
                    // Water stands or does not over areas wider than this: go round.
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            dry.add(ChunkPos.asLong(ChunkPos.getX(corner) + dx, ChunkPos.getZ(corner) + dz));
                        }
                    }
                    blocked = true;
                }
            }
            if (!blocked) {
                return Optional.of(found);
            }
        }
    }

    /** Whether there is no rock at a corner of the terrain's cells in the topmost block of water, between two layers of cells. */
    private boolean open(long corner) {
        return open.computeIfAbsent(corner, key -> {
            int over = Math.ceilDiv(sea, layer) * layer;
            double share = (sea - 1 - (over - layer)) / (double) layer;
            return density(corner, over) * share + density(corner, over - layer) * (1 - share) <= 0;
        });
    }

    private boolean wet(long corner) {
        return wet.computeIfAbsent(corner, key -> generator.getBaseColumn(x(corner), z(corner), heights, random).getBlock(sea - 1).getFluidState().is(Fluids.WATER));
    }

    private SpringRegion outside(long corner) {
        var biome = biome(generator, random, x(corner), sea, z(corner));
        boolean ocean = biome.is(BiomeTags.IS_OCEAN) || biome.is(Tags.Biomes.IS_OCEAN);
        if (!ocean && !biome.is(BiomeTags.IS_RIVER) && !biome.is(Tags.Biomes.IS_RIVER)) {
            return null;
        }
        int over = Math.ceilDiv(sea, layer) * layer;
        for (int up = 0; up <= SKY_LAYERS; up++) {
            if (density(corner, over + up * layer) > 0) {
                return null;
            }
        }
        return ocean ? SpringRegion.SEA_CAVE : SpringRegion.CAVE;
    }

    private double density(long corner, int y) {
        return density.compute(new DensityFunction.SinglePointContext(x(corner), y, z(corner)));
    }

    private int x(long corner) {
        return ChunkPos.getX(corner) * width;
    }

    private int z(long corner) {
        return ChunkPos.getZ(corner) * width;
    }

    static Holder<Biome> biome(NoiseBasedChunkGenerator generator, RandomState random, int x, int y, int z) {
        return generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), random.sampler());
    }
}
