package net.createhotsprings.river;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.IntStream;

import net.createhotsprings.spring.SpringRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.Fluids;

/**
 * Finds the sea caves (海食洞) that hot ground can lie in: broad caves with shallow water in them that opens onto the sea or a river. Only the noise of the terrain is
 * asked, so the answer follows from the world seed and no chunk is loaded. Nothing here knows about any terrain mod: a sea cave is whatever has
 * a floor close under the sea's surface, air over the water and a roof over that.
 */
public final class SeaCaves {
    /** Blocks between the places looked at, a multiple of the width of the cells the terrain is drawn from. */
    private static final int STEP = 8;
    /** How many places each way round the middle of a patch count towards how much shallow cave there is. */
    private static final int REACH = 2;
    /** The least of those 25 places that must be cave, about 250 blocks of floor. */
    private static final int LEAST = 4;
    /** Layers of cells over the water among which a roof must be found. */
    private static final int ROOF_LAYERS = 6;
    /**
     * Places asked of the generator itself, which alone knows whether water stands in a cave, but takes milliseconds to answer. They lie at
     * least {@link #APART} blocks from one another: beside a dry floor lies more dry floor.
     */
    private static final int ASKED = 8;
    private static final int APART = 16;
    /** Blocks of air wanted over the water. */
    private static final int HEADROOM = 4;

    /** The middle of a patch, and what kind of cave it is: one that opens onto the sea, or one that opens onto a river. */
    public record Site(int x, int z, SpringRegion region) { }

    private record Candidate(int x, int z, int caves) { }

    private SeaCaves() { }

    /**
     * The broadest shallow stretch of flooded cave whose middle lies within the square from {@code minX}, {@code minZ}, {@code size} blocks
     * long, with water no deeper than {@code maxDepth} over the middle.
     */
    static Optional<Site> find(ServerLevel level, int minX, int minZ, int size, int maxDepth) {
        var source = level.getChunkSource();
        return source.getGenerator() instanceof NoiseBasedChunkGenerator generator
            ? find(generator, source.randomState(), level, minX, minZ, size, maxDepth) : Optional.empty();
    }

    /** As above, for a generator that has no level yet. */
    public static Optional<Site> find(NoiseBasedChunkGenerator generator, RandomState random, LevelHeightAccessor heights, int minX, int minZ,
        int size, int maxDepth) {
        int sea = generator.getSeaLevel();
        var water = new OpenWater(generator, random, heights);
        var asked = new ArrayList<Candidate>();
        for (var candidate : candidates(generator, random, minX, minZ, size)) {
            if (asked.stream().anyMatch(before -> Math.hypot(before.x() - candidate.x(), before.z() - candidate.z()) < APART)) {
                continue;
            }
            // Broad caves shut in by rock are the commonest by far, and soon told.
            var region = water.from(candidate.x(), candidate.z());
            if (region.isEmpty()) {
                continue;
            }
            asked.add(candidate);
            var column = generator.getBaseColumn(candidate.x(), candidate.z(), heights, random);
            int depth = 0;
            while (depth <= maxDepth && column.getBlock(sea - 1 - depth).getFluidState().is(Fluids.WATER)) {
                depth++;
            }
            if (depth > 0 && depth <= maxDepth && IntStream.range(sea, sea + HEADROOM).allMatch(y -> column.getBlock(y).isAir())
                && !SpringRegion.of(OpenWater.biome(generator, random, candidate.x(), sea, candidate.z())).surfaceWaterSprings()) {
                return Optional.of(new Site(candidate.x(), candidate.z(), region.get()));
            }
            if (asked.size() >= ASKED) {
                break;
            }
        }
        return Optional.empty();
    }

    /** The places with enough shallow cave round them, the broadest first. */
    private static Iterable<Candidate> candidates(NoiseBasedChunkGenerator generator, RandomState random,
        int minX, int minZ, int size) {
        int sea = generator.getSeaLevel();
        int layer = generator.generatorSettings().value().noiseSettings().getCellHeight();
        var density = OpenWater.density(random);
        int left = Math.ceilDiv(minX, STEP) * STEP;
        int top = Math.ceilDiv(minZ, STEP) * STEP;
        int columns = Math.floorDiv(minX + size - 1 - left, STEP) + 1;
        int rows = Math.floorDiv(minZ + size - 1 - top, STEP) + 1;
        int width = columns + 2 * REACH;
        var cave = new boolean[width * (rows + 2 * REACH)];
        for (int i = 0; i < cave.length; i++) {
            cave[i] = cave(density, left + (i % width - REACH) * STEP, top + (i / width - REACH) * STEP, sea, layer);
        }
        var found = new ArrayList<Candidate>();
        for (int column = 0; column < columns; column++) {
            for (int row = 0; row < rows; row++) {
                int middle = (row + REACH) * width + column + REACH;
                if (!cave[middle]) {
                    continue;
                }
                int caves = 0;
                for (int dx = -REACH; dx <= REACH; dx++) {
                    for (int dz = -REACH; dz <= REACH; dz++) {
                        caves += cave[middle + dz * width + dx] ? 1 : 0;
                    }
                }
                if (caves >= LEAST) {
                    found.add(new Candidate(left + column * STEP, top + row * STEP, caves));
                }
            }
        }
        found.sort(Comparator.comparingInt(candidate -> -candidate.caves()));
        return found;
    }

    /** Whether the terrain at a corner of its cells is open just over the sea's surface, floored just under it and roofed. */
    private static boolean cave(DensityFunction density, int x, int z, int sea, int layer) {
        int open = Math.ceilDiv(sea, layer) * layer;
        if (solid(density, x, open, z) || !solid(density, x, open - layer, z)) {
            return false;
        }
        for (int up = 1; up <= ROOF_LAYERS; up++) {
            if (solid(density, x, open + up * layer, z)) {
                return true;
            }
        }
        return false;
    }

    private static boolean solid(DensityFunction density, int x, int y, int z) {
        return density.compute(new DensityFunction.SinglePointContext(x, y, z)) > 0;
    }

    /**
     * The top of the floor of a cave near the sea's surface, no higher than one block over the water and no deeper than a pool may be, or null
     * where there is rock or a drop. The height maps know only the land over the cave.
     */
    static BlockPos bed(BlockGetter level, int x, int z, int sea) {
        var at = new BlockPos.MutableBlockPos(x, sea + 1, z);
        if (!RiverPool.open(level.getBlockState(at))) {
            return null;
        }
        while (at.getY() >= sea - RiverPool.MAX_DEPTH) {
            if (!RiverPool.open(level.getBlockState(at.move(Direction.DOWN)))) {
                return at.immutable();
            }
        }
        return null;
    }
}
