package net.createhotsprings.worldgen;

import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;

import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotRivers;
import net.createhotsprings.river.ValleyWaters;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** A large alpine basin described entirely by seed, source and undecorated terrain.
 * Each feature invocation builds only its own chunk of the same plan.
 */
public final class AlpinePool {
    public static final int GRID_CHUNKS = 12;
    public static final int MAX_WIDTH = 96;
    public static final int MAX_DEPTH = 8;
    private static final int APRON = 12;
    private static final Map<ServerLevel, Map<Key, Optional<Site>>> CACHE = new WeakHashMap<>();

    private record Key(int x, int z, SpringGenerator.Settings settings) { }

    private AlpinePool() { }

    public record Site(BlockPos centre, int radiusX, int radiusZ, double phase, SpringRegion region, boolean summit) {
        public Site(BlockPos centre, int radiusX, int radiusZ, double phase, SpringRegion region) {
            this(centre, radiusX, radiusZ, phase, region, false);
        }

        public double distance(int x, int z) {
            double dx = (x - centre.getX()) / (double) radiusX;
            double dz = (z - centre.getZ()) / (double) radiusZ;
            double angle = Math.atan2(dz, dx);
            double outline = 1 + 0.09 * Math.sin(3 * angle) + 0.06 * Math.sin(5 * angle) * Math.cos(phase)
                + 0.035 * Math.sin(7 * angle) * Math.sin(phase);
            return (Math.hypot(dx, dz) - outline) * Math.min(radiusX, radiusZ);
        }

        public boolean water(int x, int z) {
            return distance(x, z) < 0;
        }

        /** Terraced bed, one block at the shore and up to eight at the centre. */
        public int depth(int x, int z) {
            double distance = distance(x, z);
            if (distance >= 0) {
                return 0;
            }
            double inland = -distance / Math.min(radiusX, radiusZ);
            return 1 + (int) (Math.clamp(inland, 0, 1) * (MAX_DEPTH - 1));
        }

        public BlockPos vent() {
            int x = centre.getX() - radiusX - 2;
            while (!water(x + 1, centre.getZ())) {
                x++;
            }
            return new BlockPos(x, centre.getY(), centre.getZ());
        }

        public boolean intersects(ChunkPos chunk) {
            double extent = 1.19 + APRON / (double) Math.min(radiusX, radiusZ);
            int extentX = (int) Math.ceil(radiusX * extent) + 2;
            int extentZ = (int) Math.ceil(radiusZ * extent) + 2;
            return chunk.getMaxBlockX() >= centre.getX() - extentX && chunk.getMinBlockX() <= centre.getX() + extentX
                && chunk.getMaxBlockZ() >= centre.getZ() - extentZ && chunk.getMinBlockZ() <= centre.getZ() + extentZ;
        }
    }

    /** Finds the site for a grid cell without loading any chunks. Grid coordinates use floor division, including negatives. */
    public static Optional<Site> site(ServerLevel level, int gridX, int gridZ) {
        if (!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)) {
            return Optional.empty();
        }
        Map<Key, Optional<Site>> plans;
        synchronized (CACHE) {
            plans = CACHE.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>());
        }
        if (plans.size() >= 1024) {
            plans.clear();
        }
        return plans.computeIfAbsent(new Key(gridX, gridZ, HSConfig.settings()), key -> survey(level, gridX, gridZ));
    }

    private static Optional<Site> survey(ServerLevel level, int gridX, int gridZ) {
        var summit = surveySummit(level, gridX, gridZ);
        var site = summit.isPresent() ? summit : surveySlope(level, gridX, gridZ);
        return site.filter(lake -> !nearValley(level, lake));
    }

    /** The lakes above a hell valley are planned together with its rivers. */
    private static boolean nearValley(ServerLevel level, Site lake) {
        int reach = ValleyWaters.HALF + (int) Math.ceil(Math.max(lake.radiusX(), lake.radiusZ()) * 1.19) + APRON + 2;
        return HellValleys.middle(level, lake.centre().getX(), lake.centre().getZ(), reach).isPresent();
    }

    /** The vent must lie on a genuine exposed spring. Survey a bounded grid of source chunks
     * and prefer bowls on high ground that falls away on all sides. */
    private static Optional<Site> surveySummit(ServerLevel level, int gridX, int gridZ) {
        var chunks = level.getChunkSource();
        var generator = chunks.getGenerator();
        IntBinaryOperator terrain = (x, z) -> generator.getBaseHeight(x, z,
            Heightmap.Types.WORLD_SURFACE_WG, level, chunks.randomState()) - 1;
        int minimum = Math.max(140, generator.getSeaLevel() + 77);
        Site best = null;
        // These interior slots leave room for the entire lake and apron within the grid cell.
        for (int dz = 3; dz <= 8; dz++) {
            for (int dx = 2; dx <= 5; dx++) {
                var anchor = new ChunkPos(gridX * GRID_CHUNKS + dx, gridZ * GRID_CHUNKS + dz);
                if (!SpringGenerator.possibleExposedMountain(level.getSeed(), anchor, HSConfig.settings())) {
                    continue;
                }
                var source = SpringSources.generated(level, anchor);
                if (source.isEmpty() || !source.get().exposed() || SpringGenerator.bedCelsius(level.getSeed(), anchor, source.get().region(), HSConfig.settings()) < 48
                    || !MountainPool.mountain(source.get().region())) {
                    continue;
                }
                var random = RandomSource.create(level.getSeed() ^ anchor.toLong() ^ 0x58B064AED19275C3L);
                int rx = 30 + random.nextInt(5);
                int rz = 25 + random.nextInt(6);
                int x = anchor.getMiddleBlockX() + rx;
                int z = anchor.getMiddleBlockZ();
                if (terrain.applyAsInt(x, z) < minimum) {
                    continue;
                }
                int[] heights = new int[25];
                int index = 0;
                for (int iz = -2; iz <= 2; iz++) {
                    for (int ix = -2; ix <= 2; ix++) {
                        heights[index++] = terrain.applyAsInt(x + ix * rx / 2, z + iz * rz / 2);
                    }
                }
                Arrays.sort(heights);
                int height = heights[12];
                if (height < minimum || height >= level.getMaxBuildHeight() - 8
                    || heights[0] < height - 30 || heights[24] > height + 35
                    || best != null && height <= best.centre().getY()
                    || !summitTerrain(x, z, rx, rz, height, terrain)) {
                    continue;
                }
                best = new Site(new BlockPos(x, height, z), rx, rz, random.nextDouble() * Math.PI,
                    source.get().region(), true);
            }
        }
        return Optional.ofNullable(best);
    }

    /** A lake on a local summit has lower terrain beyond the shore in every direction,
     * with appreciable relief rather than merely a high plateau or a mountainside. */
    public static boolean summitTerrain(int x, int z, int rx, int rz, int height, IntBinaryOperator terrain) {
        int lower = 0;
        int relief = 0;
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            int east = (int) Math.round((rx + 32) * Math.cos(angle));
            int south = (int) Math.round((rz + 32) * Math.sin(angle));
            int delta = height - terrain.applyAsInt(x + east, z + south);
            if (delta < -5) {
                return false;
            }
            if (delta >= 8) {
                lower++;
            }
            relief += delta;
        }
        return lower >= 6 && relief >= 8 * 12;
    }

    private static Optional<Site> surveySlope(ServerLevel level, int gridX, int gridZ) {
        long seed = level.getSeed() ^ ChunkPos.asLong(gridX, gridZ) ^ 0x6D2CE591AFB36741L;
        var random = RandomSource.create(seed);
        int offset = random.nextInt(6);
        Site highest = null;
        double bestTemperature = 0;
        for (int i = 0; i < 6; i++) {
            int slot = (i + offset) % 6;
            var anchor = new ChunkPos(gridX * GRID_CHUNKS + 1 + slot % 2, gridZ * GRID_CHUNKS + 4 + 2 * (slot / 2));
            if (!SpringGenerator.possibleExposedMountain(level.getSeed(), anchor, HSConfig.settings())) {
                continue;
            }
            var source = SpringSources.generated(level, anchor);
            if (source.isEmpty() || !source.get().exposed() || SpringGenerator.bedCelsius(level.getSeed(), anchor, source.get().region(), HSConfig.settings()) < 48
                || !MountainPool.mountain(source.get().region())) {
                continue;
            }
            int rx = 32 + random.nextInt(7);
            int rz = 26 + random.nextInt(8);
            int x = anchor.getMiddleBlockX() + rx;
            int z = anchor.getMiddleBlockZ();
            int[] heights = new int[25];
            int index = 0;
            var chunks = level.getChunkSource();
            var generator = chunks.getGenerator();
            for (int dz = -2; dz <= 2; dz++) {
                for (int dx = -2; dx <= 2; dx++) {
                    heights[index++] = generator.getBaseHeight(x + dx * rx / 2, z + dz * rz / 2,
                        Heightmap.Types.WORLD_SURFACE_WG, level, chunks.randomState()) - 1;
                }
            }
            Arrays.sort(heights);
            int height = heights[10];
            if (height < Math.max(120, generator.getSeaLevel() + 55) || heights[0] < height - 50
                || heights[24] > height + 50 || height >= level.getMaxBuildHeight() - 8) {
                continue;
            }
            double phase = random.nextDouble() * Math.PI;
            double temperature = SpringGenerator.bedCelsius(level.getSeed(), anchor, source.get().region(), HSConfig.settings());
            if (highest == null || height > highest.centre().getY()
                || height == highest.centre().getY() && temperature > bestTemperature) {
                highest = new Site(new BlockPos(x, height, z), rx, rz, phase, source.get().region());
                bestTemperature = temperature;
            }
        }
        return Optional.ofNullable(highest);
    }

    public static Optional<Site> covering(ServerLevel level, ChunkPos chunk) {
        var valley = HotRivers.valley(level, chunk);
        if (valley.isPresent()) {
            return valley.get().lakes().stream().filter(site -> site.intersects(chunk)).findFirst();
        }
        return site(level, Math.floorDiv(chunk.x, GRID_CHUNKS), Math.floorDiv(chunk.z, GRID_CHUNKS))
            .filter(site -> site.intersects(chunk));
    }

    /** The broad mineral shore fades into the original mountain over an irregular twelve-block apron. */
    public static boolean placeChunk(LevelAccessor level, ChunkPos chunk, Site site) {
        if (!site.intersects(chunk)) {
            return false;
        }
        var materials = SpringPool.Materials.of(site.region());
        var vent = site.vent();
        boolean ventChunk = new ChunkPos(vent).equals(chunk);
        var bottom = ventChunk ? SpringColumn.bottom(level, vent) : OptionalInt.empty();
        if (ventChunk && bottom.isEmpty()) {
            return false;
        }
        int y = site.centre().getY();
        boolean built = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                double distance = site.distance(x, z);
                if (distance >= APRON) {
                    continue;
                }
                built = true;
                var cell = new BlockPos(x, y, z);
                boolean water = distance < 0;
                boolean rim = !water && (site.water(x - 1, z) || site.water(x + 1, z)
                    || site.water(x, z - 1) || site.water(x, z + 1));
                int original = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                double blend = Math.clamp((distance - 2) / (APRON - 2), 0, 1);
                blend = blend * blend * (3 - 2 * blend);
                int target = water ? y - site.depth(x, z) : rim ? y : (int) Math.round(y + (original - y) * blend);
                var random = RandomSource.create(cell.asLong() ^ site.centre().asLong());
                // Slightly raised deposits beyond the continuous water-retaining lip.
                if (!water && !rim && distance > 1 && distance < 4 && random.nextInt(4) == 0) {
                    target++;
                }
                target = Math.clamp(target, level.getMinBuildHeight() + 1, level.getMaxBuildHeight() - 2);
                for (int clear = original; clear > target; clear--) {
                    level.setBlock(cell.atY(clear), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                // Line the risers as well as the floor, even where the original terrain contains caves.
                int support = target - 2;
                if (water || rim) {
                    for (var direction : Direction.Plane.HORIZONTAL) {
                        support = Math.min(support, y - site.depth(x + direction.getStepX(), z + direction.getStepZ()));
                    }
                }
                for (int fill = Math.max(level.getMinBuildHeight(), Math.min(original, support)); fill < target; fill++) {
                    level.setBlock(cell.atY(fill), Blocks.TUFF.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                Block surface = water ? materials.floor() : random.nextInt(4) == 0 || distance < 2
                    ? Blocks.CALCITE : materials.rim().get(random.nextInt(materials.rim().size()));
                if (!water && !rim && blend > .65) {
                    surface = Blocks.STONE;
                }
                level.setBlock(cell.atY(target), surface.defaultBlockState(), Block.UPDATE_CLIENTS);
                if (cell.equals(vent)) {
                    level.setBlock(cell, HSBlocks.SPRING_VENT.get().defaultBlockState()
                        .setValue(BathSpoutBlock.FACING, Direction.EAST), Block.UPDATE_CLIENTS);
                    SpringColumn.fill(level, vent, bottom.getAsInt());
                }
            }
        }
        return built;
    }
}
