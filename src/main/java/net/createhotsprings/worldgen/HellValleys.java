package net.createhotsprings.worldgen;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;

import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotRiverPlan;
import net.createhotsprings.river.HotRivers;
import net.createhotsprings.river.TerrainSampler;
import net.createhotsprings.river.Together;
import net.createhotsprings.river.ValleyWaters;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.worldgen.HellValley.Column;
import net.createhotsprings.worldgen.HellValley.Ground;
import net.createhotsprings.worldgen.HellValley.Pond;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** The hell valleys of a world: their plans, worked out from the seed without loading a chunk, and the carving of each chunk's own columns. */
public final class HellValleys {
    /** Rock laid at least this deep, so that caves and lava under the floor stay shut. */
    private static final int SKIN = 4;
    /** Raised ground is filled down to at most this far below the surface. */
    private static final int DEEPEST = 24;
    private static final int CACHED = 512;
    private static final Map<ServerLevel, Plans> CACHE = new WeakHashMap<>();

    private HellValleys() { }

    /** The squares of one level. */
    private static final class Plans implements HellValley.Source {
        private final ServerLevel level;
        private final MultiNoiseBiomeSource biomes;
        private final Map<Long, boolean[]> outlines = new ConcurrentHashMap<>();
        private final Map<Long, short[]> heights = new ConcurrentHashMap<>();
        private final Map<Long, Optional<HellValley>> valleys = new ConcurrentHashMap<>();

        Plans(ServerLevel level) {
            this.level = level;
            biomes = level.dimension().equals(Level.OVERWORLD)
                && level.getChunkSource().getGenerator().getBiomeSource() instanceof MultiNoiseBiomeSource noise ? noise : null;
        }

        private static <T> void room(Map<Long, T> cache, int most) {
            if (cache.size() >= most) {
                cache.clear();
            }
        }

        @Override
        public boolean[] valley(int tileX, int tileZ) {
            return outlines.computeIfAbsent(ChunkPos.asLong(tileX, tileZ), key -> {
                boolean[] inside = new boolean[HellValley.POINTS * HellValley.POINTS];
                var sampler = level.getChunkSource().randomState().sampler();
                for (int at = 0; at < inside.length; at++) {
                    inside[at] = HellValleyBiomes.surface(biomes, sampler,
                        QuartPos.fromBlock(tileX * HellValley.TILE + at % HellValley.POINTS * HellValley.STEP),
                        QuartPos.fromBlock(tileZ * HellValley.TILE + at / HellValley.POINTS * HellValley.STEP));
                }
                return inside;
            });
        }

        @Override
        public short[] heights(int tileX, int tileZ) {
            var known = heights.get(ChunkPos.asLong(tileX, tileZ));
            return known != null ? known : heights(TerrainSampler.of(level), tileX, tileZ);
        }

        private short[] heights(IntBinaryOperator terrain, int tileX, int tileZ) {
            return heights.computeIfAbsent(ChunkPos.asLong(tileX, tileZ), key -> {
                short[] values = new short[HellValley.POINTS * HellValley.POINTS];
                for (int at = 0; at < values.length; at++) {
                    values[at] = (short) terrain.applyAsInt(tileX * HellValley.TILE + at % HellValley.POINTS * HellValley.STEP,
                        tileZ * HellValley.TILE + at / HellValley.POINTS * HellValley.STEP);
                }
                return values;
            });
        }

        Optional<HellValley> at(int x, int z) {
            if (biomes == null) {
                return Optional.empty();
            }
            int tileX = Math.floorDiv(x, HellValley.TILE);
            int tileZ = Math.floorDiv(z, HellValley.TILE);
            long key = ChunkPos.asLong(tileX, tileZ);
            var found = valleys.get(key);
            if (found == null) {
                room(outlines, 4 * CACHED);
                room(heights, 4 * CACHED);
                room(valleys, CACHED);
                found = HellValley.of(level.getSeed(), tileX, tileZ, level.getSeaLevel(), this);
                valleys.put(key, found);
            }
            return found;
        }
    }

    private static Plans plans(ServerLevel level) {
        synchronized (CACHE) {
            return CACHE.computeIfAbsent(level, Plans::new);
        }
    }

    /** The plan of the square a column lies in, where a valley changes it. */
    public static Optional<HellValley> at(ServerLevel level, int x, int z) {
        return plans(level).at(x, z);
    }

    /** The middle of the valley whose square of {@code half} blocks to every side holds a place. */
    public static Optional<BlockPos> middle(ServerLevel level, int x, int z, int half) {
        var biomes = plans(level).biomes;
        if (biomes == null) {
            return Optional.empty();
        }
        var valleys = ((HellValleyBiomeSource) (Object) biomes).chs$valleys(level.getChunkSource().randomState().sampler());
        return valleys == null ? Optional.empty() : valleys.near(x, z, half);
    }

    /** The ground of the valleys as their rivers need it. */
    public static ValleyWaters.Ground ground(ServerLevel level) {
        var plans = plans(level);
        var terrain = TerrainSampler.of(level);
        return new ValleyWaters.Ground() {
            @Override
            public int height(int x, int z) {
                int height = terrain.applyAsInt(x, z);
                return plans.at(x, z).map(valley -> valley.floor(x, z, height)).orElse(height);
            }

            @Override
            public double depth(int x, int z) {
                return plans.at(x, z).map(valley -> valley.depthInside(x, z)).orElse(0.0);
            }

            @Override
            public double shore(int x, int z) {
                return plans.at(x, z).map(valley -> valley.nearPond(x, z)).orElse(Double.POSITIVE_INFINITY);
            }
        };
    }

    /**
     * The same over a square whose every column will be needed, about {@code half} blocks to every side of {@code middle}. The heights are most of
     * the work on a valley, so several threads work them out at once.
     */
    public static IntBinaryOperator carved(ServerLevel level, BlockPos middle, int half) {
        var plans = plans(level);
        var shared = new ConcurrentHashMap<Long, double[]>();
        int fromX = Math.floorDiv(middle.getX() - half, HellValley.TILE);
        int fromZ = Math.floorDiv(middle.getZ() - half, HellValley.TILE);
        int wide = Math.floorDiv(middle.getX() + half, HellValley.TILE) - fromX + 1;
        int deep = Math.floorDiv(middle.getZ() + half, HellValley.TILE) - fromZ + 1;
        Together.each(wide * deep, () -> {
            var terrain = TerrainSampler.of(level, shared);
            return tile -> plans.heights(terrain, fromX + tile % wide, fromZ + tile / wide);
        });
        return carved(level, TerrainSampler.of(level, shared));
    }

    /** The ground as it is once the valleys are carved out of the terrain. */
    public static IntBinaryOperator carved(ServerLevel level, IntBinaryOperator terrain) {
        var plans = plans(level);
        return (x, z) -> {
            int height = terrain.applyAsInt(x, z);
            return plans.at(x, z).map(valley -> valley.height(x, z, height)).orElse(height);
        };
    }

    /** Whether the biome of a place is a hell valley. */
    public static boolean biome(LevelAccessor level, BlockPos pos) {
        return level.getBiome(pos).is(HellValleyBiomes.KEY);
    }

    /** The spring that feeds the ponds and geysers of a chunk of the valley. */
    public static SpringSource source(ServerLevel level, BlockPos pos) {
        var chunk = new ChunkPos(pos);
        return SpringSources.get(level).source(chunk)
            .filter(spring -> spring.region() == net.createhotsprings.spring.SpringRegion.HELL_VALLEY)
            .orElseGet(() -> SpringGenerator.valleySource(level.getSeed(), level.dimension(), chunk));
    }

    // ---- Carving ----

    /** Carves the chunk's part of a valley before anything grows or flows there. */
    public static boolean generate(WorldGenLevel level, ChunkPos chunk) {
        var valley = at(level.getLevel(), chunk.getMinBlockX(), chunk.getMinBlockZ());
        if (valley.isEmpty()) {
            return false;
        }
        var plan = HotRivers.plan(level.getLevel(), chunk);
        var lakes = HotRivers.valley(level.getLevel(), chunk).map(HotRivers.Valley::lakes).orElse(List.of());
        return carve(level, chunk, valley.get(), HotRivers.buildings(level, chunk), pond -> crossed(plan, pond) || flooded(lakes, pond),
            (x, z) -> lakes.stream().anyMatch(lake -> lake.distance(x, z) < AlpinePool.APRON + 1));
    }

    /** Whether the shore of a lake reaches the place of a pond. */
    private static boolean flooded(List<AlpinePool.Site> lakes, Pond pond) {
        return lakes.stream().anyMatch(lake -> lake.distance(pond.x(), pond.z()) < pond.radius() * 1.3 + AlpinePool.APRON + 3);
    }

    /** Whether a river runs through the place of a pond after all. It then takes the pond's place. */
    private static boolean crossed(HotRiverPlan plan, Pond pond) {
        int reach = (int) Math.ceil(pond.radius() * 1.3) + 3;
        for (int cx = pond.x() - reach >> 4; cx <= pond.x() + reach >> 4; cx++) {
            for (int cz = pond.z() - reach >> 4; cz <= pond.z() + reach >> 4; cz++) {
                for (var column : plan.columns(new ChunkPos(cx, cz))) {
                    if (column.edge() < 2 && pond.shore(column.x(), column.z()) < 2.5) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Builds the columns of one chunk by its plan. Only the vents of ponds reach further down than the rock at the surface. */
    static boolean carve(LevelAccessor level, ChunkPos chunk, HellValley valley, List<BoundingBox> buildings, java.util.function.Predicate<Pond> dry,
        HotRiverPlan.Places bare) {
        var columns = new Column[18 * 18];
        int[] tops = new int[18 * 18];
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = chunk.getMinBlockX() + dx;
                int z = chunk.getMinBlockZ() + dz;
                int at = (dz + 1) * 18 + dx + 1;
                tops[at] = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                columns[at] = valley.column(x, z, tops[at]);
            }
        }
        var random = RandomSource.create(valley.seed() ^ chunk.toLong() * 0x632B_E59B_D9B4_E019L);
        boolean changed = false;
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int at = (dz + 1) * 18 + dx + 1;
                var column = columns[at];
                if (column == null) {
                    continue;
                }
                int lowest = column.height();
                for (int side : new int[] { at - 1, at + 1, at - 18, at + 18 }) {
                    if (columns[side] != null) {
                        lowest = Math.min(lowest, columns[side].height());
                    }
                }
                var pos = new BlockPos(chunk.getMinBlockX() + dx, 0, chunk.getMinBlockZ() + dz);
                changed |= column(level, pos, column, tops[at], lowest, valley, buildings, dry, bare, random);
            }
        }
        for (var pond : valley.ponds()) {
            var vent = pond.vent();
            if (new ChunkPos(vent).equals(chunk) && !dry.test(pond) && !built(buildings, vent.getX(), vent.getZ(), vent.getY(), vent.getY())) {
                set(level, vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.SOUTH));
                SpringColumn.fill(level, vent, SpringColumn.reach(level, vent));
            }
        }
        return changed;
    }

    private static boolean built(List<BoundingBox> buildings, int x, int z, int low, int high) {
        return buildings.stream().anyMatch(box -> box.intersects(x, z, x, z) && box.maxY() >= low - SKIN && box.minY() <= high + 2);
    }

    private static void set(LevelAccessor level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    private static boolean column(LevelAccessor level, BlockPos at, Column column, int top, int lowest, HellValley valley,
        List<BoundingBox> buildings, java.util.function.Predicate<Pond> dry, HotRiverPlan.Places bare, RandomSource random) {
        int height = column.height();
        int x = at.getX();
        int z = at.getZ();
        var old = level.getBlockState(at.atY(top));
        boolean flooded = !old.getFluidState().isEmpty();
        if (height < level.getMinBuildHeight() + DEEPEST || height >= level.getMaxBuildHeight() - 4 || flooded && height <= top
            || column.ground() == Ground.TURF && height == top || built(buildings, x, z, Math.min(height, top), Math.max(height, top))) {
            return false;
        }
        for (int y = top; y > height; y--) {
            set(level, at.atY(y), Blocks.AIR.defaultBlockState());
        }
        boolean pond = column.pond() != null && !dry.test(column.pond());
        int solid = height;
        if (pond && column.water()) {
            solid = height - column.pond().depth(column.shore());
            for (int y = height; y > solid; y--) {
                set(level, at.atY(y), Blocks.AIR.defaultBlockState());
            }
        }
        int least = Math.min(solid - SKIN, lowest - 1);
        for (int y = solid; y > solid - DEEPEST; y--) {
            var pos = at.atY(y);
            if (y < least && level.getBlockState(pos).blocksMotion()) {
                break;
            }
            set(level, pos, rock(valley, column, pos, solid, old, pond));
        }
        // Nothing stands where a lake is about to be dug.
        if (!bare.test(x, z)) {
            decorate(level, at.atY(height), column, random);
            if (pond && !column.water() && !column.rim()) {
                shore(level, at.atY(height), column, valley);
            }
        }
        return true;
    }

    private static BlockState rock(HellValley valley, Column column, BlockPos pos, int solid, BlockState old, boolean pond) {
        int below = solid - pos.getY();
        if (pond && column.water()) {
            return (column.pond().iron() ? HSBlocks.RUSTY_ROCK : HSBlocks.SILICA_ROCK).get().defaultBlockState();
        }
        if (pond && column.rim() && below == 0) {
            return (column.pond().iron() ? HSBlocks.RUSTY_ROCK : HSBlocks.SILICA_ROCK).get().defaultBlockState();
        }
        if (below == 0) {
            return column.ground() == Ground.TURF && old.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES) ? old : state(column.ground());
        }
        if (below <= 2 && (column.ground() == Ground.TURF || column.ground() == Ground.SOIL)) {
            return old.is(BlockTags.DIRT) || column.ground() == Ground.SOIL ? Blocks.DIRT.defaultBlockState() : old;
        }
        return state(valley.rock(pos.getX(), pos.getY(), pos.getZ(), Math.max(1, column.slope()), column.gully(), 0));
    }

    static BlockState state(Ground ground) {
        return (switch (ground) {
            case TURF -> Blocks.GRASS_BLOCK;
            case SOIL -> Blocks.COARSE_DIRT;
            case ASH -> HSBlocks.FUMAROLE_ASH.get();
            case SILICA -> HSBlocks.SILICA_ROCK.get();
            case CLAY -> HSBlocks.ALTERED_CLAY.get();
            case RUST -> HSBlocks.RUSTY_ROCK.get();
            case SULFUR -> HSBlocks.YUNOHANA_BLOCK.get();
        }).defaultBlockState();
    }

    /** Blocks from the shore of a pond that yunohana reaches. */
    private static final double POND_DEPOSITS = 4.5;

    /** The yunohana the water of a pond leaves round it. */
    private static void shore(LevelAccessor level, BlockPos ground, Column column, HellValley valley) {
        var random = RandomSource.create(ground.asLong() ^ 0x3C6E_F372_FE94_F82BL);
        if (column.shore() > POND_DEPOSITS || column.mouth() != null && column.fromMouth() < column.mouth().reach() || random.nextInt(4) != 0
            || !level.getBlockState(ground.above()).isAir()) {
            return;
        }
        var water = SpringGenerator.valleySource(valley.seed(), Level.OVERWORLD, new ChunkPos(column.pond().vent())).data();
        YunohanaDeposits.deposit(level, ground, random, MineralMix.of(water));
    }

    /** What stands on the ground: vents, crystals round them, and the last dead plants at the edge. */
    private static void decorate(LevelAccessor level, BlockPos ground, Column column, RandomSource random) {
        var above = ground.above();
        double roll = random.nextDouble();
        if (column.mouth() != null && column.fromMouth() < column.mouth().reach() && column.shore() > 3) {
            boolean middle = column.fromMouth() < .5;
            if (middle || !column.mouth().geyser() && column.fromMouth() > 1.2 && roll < .06) {
                var block = HSBlocks.GEYSER.get();
                set(level, ground, block.defaultBlockState().setValue(GeyserBlock.FUMAROLE, !(middle && column.mouth().geyser())));
                level.scheduleTick(ground, block, random.nextInt(12) + 1);
            } else if (column.ground() == Ground.SULFUR && roll < .22) {
                YunohanaDeposits.cluster(level, above, Direction.UP, random, CloudyMineral.SULFUR);
            }
            return;
        }
        if (column.ground() == Ground.SOIL) {
            if (roll < .07) {
                set(level, above, Blocks.DEAD_BUSH.defaultBlockState());
            } else if (roll < .095 && column.slope() < 1) {
                int height = 2 + random.nextInt(4);
                for (int y = 0; y < height; y++) {
                    set(level, above.above(y), Blocks.SPRUCE_LOG.defaultBlockState());
                }
            }
        }
    }
}
