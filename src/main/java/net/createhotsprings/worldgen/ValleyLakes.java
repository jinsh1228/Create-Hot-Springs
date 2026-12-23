package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;
import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.river.TerrainSampler;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/** The hot lakes that lie between mountains, one at most in a cell of the lakes' grid. */
public final class ValleyLakes {
    /** The least the mountains rise on both sides of a place, by the coarse noise, for its ground to be looked at. */
    private static final double RISE = 14;
    /** The same over the water, by the terrain itself. */
    private static final int WALLS = 16;
    private static final int TRIES = 3;
    /** The share of the cells that are searched at all. */
    private static final double SHARE = .6;
    /** Places tried in one cell are at least this far apart. */
    private static final int APART = 48;
    /** Chunks round a lake in which no village or other building of the surface may stand. */
    private static final int BUILDINGS = 7;
    private static final long SALT = 0x4C1F_93D7_0E25L;

    private ValleyLakes() { }

    /** The places of a square that lie deepest between mountains, the deepest first. Costs next to nothing. */
    static List<BlockPos> hollows(MountainValleys valleys, int minX, int minZ, int size) {
        record Hollow(BlockPos pos, double rise) { }
        var found = new ArrayList<Hollow>();
        for (int x = minX + 64; x <= minX + size - 64; x += MountainValleys.STEP) {
            for (int z = minZ + 64; z <= minZ + size - 64; z += MountainValleys.STEP) {
                double rise = valleys.between(x, z);
                if (rise >= RISE) {
                    found.add(new Hollow(new BlockPos(x, 0, z), rise));
                }
            }
        }
        found.sort(Comparator.comparingDouble((Hollow hollow) -> -hollow.rise()).thenComparingLong(hollow -> hollow.pos().asLong()));
        var places = new ArrayList<BlockPos>();
        for (var hollow : found) {
            if (places.size() < TRIES && places.stream().allMatch(other -> other.distSqr(hollow.pos()) >= APART * APART)) {
                places.add(hollow.pos());
            }
        }
        return places;
    }

    /** The lake a valley of a square holds, by the terrain alone. */
    public static Optional<LakeBasin.Basin> find(long seed, MountainValleys valleys, Supplier<IntBinaryOperator> terrain,
        int sea, int minX, int minZ, int size) {
        var places = hollows(valleys, minX, minZ, size);
        if (places.isEmpty()) {
            return Optional.empty();
        }
        var ground = terrain.get();
        var random = RandomSource.create(seed ^ ChunkPos.asLong(minX, minZ) ^ SALT);
        int margin = AlpinePool.APRON + 2;
        // The corners of the square are rounded off, so that no shore runs along its sides.
        double middle = size / 2.0;
        LakeBasin.Bounds bounds = (x, z) -> {
            double dx = Math.max(0, Math.abs(x + .5 - minX - middle) - middle + margin + 30);
            double dz = Math.max(0, Math.abs(z + .5 - minZ - middle) - middle + margin + 30);
            return 30 - Math.hypot(dx, dz);
        };
        for (var place : places) {
            // Water already lies in the valley, or a river runs through it.
            var lake = LakeBasin.find(ground, bounds, LakeBasin.VALLEY, place.getX(), place.getZ(), random)
                .filter(basin -> basin.centre().getY() >= sea + 5 && LakeBasin.enclosed(ground, basin, WALLS) && dry(ground, sea, basin));
            if (lake.isPresent()) {
                return lake;
            }
        }
        return Optional.empty();
    }

    private static boolean dry(IntBinaryOperator terrain, int sea, LakeBasin.Basin basin) {
        var shore = basin.outline();
        for (int x = shore.minX() - 12; x <= shore.maxX() + 12; x += 4) {
            for (int z = shore.minZ() - 12; z <= shore.maxZ() + 12; z += 4) {
                if (shore.distance(x, z) < 12 && terrain.applyAsInt(x, z) < sea) {
                    return false;
                }
            }
        }
        return true;
    }

    static Optional<AlpinePool.Site> survey(ServerLevel level, int gridX, int gridZ) {
        double roll = AlpinePool.roll(level.getSeed(), gridX, gridZ);
        if (roll >= SHARE) {
            return Optional.empty();
        }
        var settings = HSConfig.settings();
        var generator = level.getChunkSource().getGenerator();
        if (settings.chanceMultiplier() <= 0 || !(generator.getBiomeSource() instanceof MultiNoiseBiomeSource biomes)) {
            return Optional.empty();
        }
        var valleys = ((HellValleyBiomeSource) (Object) biomes).chs$valleys(level.getChunkSource().randomState().sampler());
        if (valleys == null) {
            return Optional.empty();
        }
        int size = AlpinePool.GRID;
        return find(level.getSeed(), valleys, () -> TerrainSampler.of(level), level.getSeaLevel(), gridX * size, gridZ * size, size).flatMap(basin -> {
            var centre = basin.centre();
            var region = SpringSources.region(level, new ChunkPos(centre), centre.getY() + 1);
            var limits = settings.region(region);
            if (region == SpringRegion.NONE || region == SpringRegion.COAST || region == SpringRegion.STONY_SHORE || region.surfaceWaterSprings()
                || limits.chance() <= 0 || limits.exposedShare() <= 0) {
                return Optional.empty();
            }
            var site = new AlpinePool.Site(centre, basin.vent(), basin.outline(), region, AlpinePool.Kind.VALLEY);
            return AlpinePool.nearValley(level, site) || roll >= AlpinePool.FOREST_SHARE && AlpinePool.wooded(level, site) || built(level, site)
                ? Optional.empty() : Optional.of(site);
        });
    }

    /**
     * Whether a village or another building of the surface is due near a lake. Their places follow from the seed, and only the biome is looked up.
     * The towns of this mod keep clear of the lakes themselves.
     */
    private static boolean built(ServerLevel level, AlpinePool.Site site) {
        var chunks = level.getChunkSource();
        var state = chunks.getGeneratorState();
        int fromX = (site.outline().minX() >> 4) - BUILDINGS;
        int toX = (site.outline().maxX() >> 4) + BUILDINGS;
        int fromZ = (site.outline().minZ() >> 4) - BUILDINGS;
        int toZ = (site.outline().maxZ() >> 4) + BUILDINGS;
        for (var set : state.possibleStructureSets()) {
            if (!(set.value().placement() instanceof RandomSpreadStructurePlacement placement) || set.unwrapKey()
                .filter(key -> key.location().getNamespace().equals(CreateHotSprings.MOD_ID)).isPresent()) {
                continue;
            }
            int spacing = placement.spacing();
            for (int x = Math.floorDiv(fromX, spacing); x <= Math.floorDiv(toX, spacing); x++) {
                for (int z = Math.floorDiv(fromZ, spacing); z <= Math.floorDiv(toZ, spacing); z++) {
                    var chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), x * spacing, z * spacing);
                    if (chunk.x < fromX || chunk.x > toX || chunk.z < fromZ || chunk.z > toZ || !placement.isStructureChunk(state, chunk.x, chunk.z)) {
                        continue;
                    }
                    if (set.value().structures().stream().map(StructureSet.StructureSelectionEntry::structure).map(Holder::value)
                        .anyMatch(structure -> structure.step() == GenerationStep.Decoration.SURFACE_STRUCTURES && grows(level, chunk, structure))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether the biome lets a structure stand at a chunk. Its first piece may be turned any way, so its middle lies in the chunk or just beside it. */
    private static boolean grows(ServerLevel level, ChunkPos chunk, Structure structure) {
        var chunks = level.getChunkSource();
        var generator = chunks.getGenerator();
        int y = generator.getBaseHeight(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), Heightmap.Types.WORLD_SURFACE_WG, level, chunks.randomState());
        for (int dx = -16; dx <= 16; dx += 8) {
            for (int dz = -16; dz <= 16; dz += 8) {
                if (structure.biomes().contains(generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(chunk.getMinBlockX() + dx), QuartPos.fromBlock(y),
                    QuartPos.fromBlock(chunk.getMinBlockZ() + dz), chunks.randomState().sampler()))) {
                    return true;
                }
            }
        }
        return false;
    }
}
