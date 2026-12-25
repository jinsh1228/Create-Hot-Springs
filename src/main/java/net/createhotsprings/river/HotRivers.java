package net.createhotsprings.river;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;
import java.util.function.ToDoubleBiFunction;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotRiverPlan.Column;
import net.createhotsprings.river.HotRiverPlan.Head;
import net.createhotsprings.river.HotRiverPlan.Kind;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.town.TownRiver;
import net.createhotsprings.worldgen.AlpinePool;
import net.createhotsprings.worldgen.HellValleys;
import net.createhotsprings.worldgen.MountainPool;
import net.createhotsprings.worldgen.SpringColumn;
import net.createhotsprings.worldgen.SpringPool;
import net.createhotsprings.worldgen.YunohanaDeposits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

/**
 * Hot rivers in the world: which lakes and mountain springs feed one, and the digging of a chunk's own columns of it. The plan of a square of
 * {@value #REGION_CHUNKS} chunks comes from the seed and the terrain's noise, so chunks may be generated in any order.
 */
public final class HotRivers {
    /** Two by two cells of the lakes' grid, so a lake never lies across the edge. */
    public static final int REGION_CHUNKS = 2 * AlpinePool.GRID_CHUNKS;
    /** One exposed mountain spring in this many becomes the head of a river. */
    private static final int HEAD_CHANCE = 4;
    private static final int MOST_SPRINGS = 4;
    private static final int MOST_VALLEY_SPRINGS = 4;
    private static final long VALLEY_SALT = 0x5D1C_77A3_9E21L;
    private static final double LEAST_HEAD_KELVIN = 318.15;
    private static final int CACHED = 48;
    private static final Map<ServerLevel, Map<Key, HotRiverPlan>> CACHE = new WeakHashMap<>();

    private static final Map<ServerLevel, Map<Key, Valley>> VALLEYS = new WeakHashMap<>();
    /** Ordinary rivers keep this far from the square of a hell valley's waters, so that their banks stay outside. */
    private static final int CLEAR = 24;

    /** The waters of a hell valley: the lakes above it, sometimes one on its floor, and all the rivers of its square. */
    public record Valley(HotRiverPlan plan, List<AlpinePool.Site> lakes) { }

    private record Key(int x, int z, SpringGenerator.Settings settings) { }

    private HotRivers() { }

    public static HotRiverPlan plan(ServerLevel level, ChunkPos chunk) {
        var valley = valley(level, chunk);
        if (valley.isPresent()) {
            return valley.get().plan();
        }
        return region(level, Math.floorDiv(chunk.x, REGION_CHUNKS), Math.floorDiv(chunk.z, REGION_CHUNKS));
    }

    /** The waters of the hell valley in whose square a chunk lies. They take the place of the ordinary rivers and lakes there. */
    public static Optional<Valley> valley(ServerLevel level, ChunkPos chunk) {
        return HellValleys.middle(level, chunk.getMinBlockX(), chunk.getMinBlockZ(), ValleyWaters.HALF).map(middle -> {
            Map<Key, Valley> valleys;
            synchronized (VALLEYS) {
                valleys = VALLEYS.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>());
            }
            if (valleys.size() >= CACHED) {
                valleys.clear();
            }
            return valleys.computeIfAbsent(new Key(middle.getX(), middle.getZ(), HSConfig.settings()), key -> survey(level, middle));
        });
    }

    private static Valley survey(ServerLevel level, BlockPos middle) {
        var carved = HellValleys.carved(level, middle, ValleyWaters.HALF);
        // Many places for a lake are tried over the same ground.
        var known = new Long2IntOpenHashMap();
        IntBinaryOperator terrain = (x, z) -> known.computeIfAbsent(ChunkPos.asLong(x, z), key -> carved.applyAsInt(x, z));
        long seed = level.getSeed();
        int sea = level.getSeaLevel();
        var inside = HellValleys.ground(level);
        var lakes = ValleyWaters.waters(seed, middle, sea, terrain, inside);
        int minX = middle.getX() - ValleyWaters.HALF;
        int minZ = middle.getZ() - ValleyWaters.HALF;
        var heads = new ArrayList<Head>();
        if (HSConfig.hotRivers()) {
            for (var lake : lakes) {
                heads.add(ValleyWaters.head(seed, lake));
            }
            heads.addAll(valleySprings(level, minX >> 4, minZ >> 4, terrain));
        }
        return new Valley(HotRiverPlan.survey(seed, minX, minZ, ValleyWaters.SIZE, terrain, sea, air(level, terrain), lakes, heads,
            inside::closed, inside::floor), lakes);
    }

    /** The temperature running water cools to at a place. */
    private static ToDoubleBiFunction<Integer, Integer> air(ServerLevel level, IntBinaryOperator terrain) {
        var chunks = level.getChunkSource();
        return (x, z) -> BathHygiene.ambientKelvin(chunks.getGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x),
            QuartPos.fromBlock(terrain.applyAsInt(x, z)), QuartPos.fromBlock(z), chunks.randomState().sampler()).value().getBaseTemperature());
    }

    /** The rivers of a square of the overworld, worked out once and without loading a chunk. */
    public static HotRiverPlan region(ServerLevel level, int regionX, int regionZ) {
        Map<Key, HotRiverPlan> plans;
        synchronized (CACHE) {
            plans = CACHE.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>());
        }
        if (plans.size() >= CACHED) {
            plans.clear();
        }
        return plans.computeIfAbsent(new Key(regionX, regionZ, HSConfig.settings()), key -> survey(level, regionX, regionZ));
    }

    /** Where a hot spring town stands by the river of a lake in a square, if there is one. Squares without a lake are ruled out first. */
    public static Optional<ChunkPos> town(ServerLevel level, int regionX, int regionZ) {
        if (!HSConfig.hotRivers()) {
            return Optional.empty();
        }
        for (int i = 0; i < 4; i++) {
            if (AlpinePool.mountain(level, regionX * 2 + i % 2, regionZ * 2 + i / 2).isPresent()) {
                return region(level, regionX, regionZ).town().map(ChunkPos::new);
            }
        }
        return Optional.empty();
    }

    private static HotRiverPlan survey(ServerLevel level, int regionX, int regionZ) {
        var terrain = TerrainSampler.of(level);
        var lakes = new ArrayList<AlpinePool.Site>();
        var heads = new ArrayList<Head>();
        if (level.dimension().equals(Level.OVERWORLD) && HSConfig.hotRivers()) {
            for (int dx = 0; dx < 2; dx++) {
                for (int dz = 0; dz < 2; dz++) {
                    AlpinePool.site(level, regionX * 2 + dx, regionZ * 2 + dz).ifPresent(lakes::add);
                }
            }
            for (var lake : lakes) {
                AlpinePool.source(level, lake).ifPresent(source -> heads.add(new Head(lake.centre(), Optional.of(lake),
                    source.data(), source.data().sourceKelvin(), HotRiverPlan.LAKE_FLOW, lake.region())));
            }
            heads.sort(Comparator.comparingInt(head -> head.centre().getY()));
            heads.addAll(springs(level, regionX, regionZ, terrain, lakes));
        }
        int size = REGION_CHUNKS * 16;
        int half = ValleyWaters.HALF + CLEAR;
        return HotRiverPlan.survey(level.getSeed(), regionX * size, regionZ * size, size, terrain, level.getSeaLevel(), air(level, terrain), lakes,
            heads, (x, z) -> HellValleys.middle(level, x, z, half).isPresent(), (x, z) -> true);
    }

    private static List<Head> springs(ServerLevel level, int regionX, int regionZ, IntBinaryOperator terrain, List<AlpinePool.Site> lakes) {
        var found = new ArrayList<Head>();
        long seed = level.getSeed();
        for (int dx = 2; dx < REGION_CHUNKS - 2 && found.size() < MOST_SPRINGS; dx++) {
            for (int dz = 2; dz < REGION_CHUNKS - 2 && found.size() < MOST_SPRINGS; dz++) {
                var chunk = new ChunkPos(regionX * REGION_CHUNKS + dx, regionZ * REGION_CHUNKS + dz);
                if (!candidate(seed, chunk) || !SpringGenerator.possibleExposedMountain(seed, chunk, HSConfig.settings())
                    || lakes.stream().anyMatch(lake -> lake.intersects(chunk))
                    || HellValleys.middle(level, chunk.getMinBlockX(), chunk.getMinBlockZ(), ValleyWaters.HALF + CLEAR).isPresent()) {
                    continue;
                }
                var source = SpringSources.generated(level, chunk);
                if (source.isEmpty() || !source.get().exposed() || !MountainPool.mountain(source.get().region())
                    || source.get().data().sourceKelvin() < LEAST_HEAD_KELVIN) {
                    continue;
                }
                int x = chunk.getMinBlockX() + 8;
                int z = chunk.getMinBlockZ() + 8;
                int middle = terrain.applyAsInt(x, z);
                int low = middle;
                int high = middle;
                for (int ox = -4; ox <= 4; ox += 4) {
                    for (int oz = -4; oz <= 4; oz += 4) {
                        int height = terrain.applyAsInt(x + ox, z + oz);
                        low = Math.min(low, height);
                        high = Math.max(high, height);
                    }
                }
                if (high - low > 9 || low < level.getSeaLevel() + 8) {
                    continue;
                }
                found.add(new Head(new BlockPos(x, Math.min(middle, (low + high) / 2), z), Optional.empty(), source.get().data(),
                    source.get().data().sourceKelvin(), source.get().yield(), source.get().region()));
            }
        }
        found.sort(Comparator.comparingInt((Head head) -> -head.flow()).thenComparingLong(head -> head.centre().asLong()));
        return found;
    }

    /** Springs at the feet of the walls of a hell valley. Their water gathers in the lowest part of it or joins the river from a lake. */
    private static List<Head> valleySprings(ServerLevel level, int fromX, int fromZ, IntBinaryOperator terrain) {
        var found = new ArrayList<Head>();
        long seed = level.getSeed();
        for (int dx = 2; dx < ValleyWaters.SIZE / 16 - 2; dx++) {
            for (int dz = 2; dz < ValleyWaters.SIZE / 16 - 2; dz++) {
                var chunk = new ChunkPos(fromX + dx, fromZ + dz);
                int x = chunk.getMinBlockX() + 8;
                int z = chunk.getMinBlockZ() + 8;
                if (!candidate(seed ^ VALLEY_SALT, chunk)) {
                    continue;
                }
                var valley = HellValleys.at(level, x, z);
                if (valley.isEmpty() || valley.get().depthInside(x, z) < 22) {
                    continue;
                }
                int middle = terrain.applyAsInt(x, z);
                int low = middle;
                int high = middle;
                boolean free = true;
                for (int ox = -4; ox <= 4; ox += 4) {
                    for (int oz = -4; oz <= 4; oz += 4) {
                        int height = terrain.applyAsInt(x + ox, z + oz);
                        low = Math.min(low, height);
                        high = Math.max(high, height);
                        var column = valley.get().column(x + ox, z + oz, middle);
                        free &= column == null || column.shore() > 4;
                    }
                }
                if (!free || high - low > 5) {
                    continue;
                }
                var source = SpringGenerator.valleySource(seed, level.dimension(), chunk);
                found.add(new Head(new BlockPos(x, Math.min(middle, (low + high) / 2), z), Optional.empty(), source.data(),
                    source.data().sourceKelvin(), source.yield(), source.region(), true));
            }
        }
        found.sort(Comparator.comparingInt((Head head) -> -head.centre().getY()).thenComparingLong(head -> head.centre().asLong()));
        return found.size() > MOST_VALLEY_SPRINGS ? found.subList(0, MOST_VALLEY_SPRINGS) : found;
    }

    private static boolean candidate(long seed, ChunkPos chunk) {
        return new XoroshiroRandomSource(seed ^ chunk.toLong() ^ 0x4F1BBCDCBFA53E0BL).nextInt(HEAD_CHANCE) == 0;
    }

    /** Whether a river rises in the chunk, so that its basin takes the place of the spring's ordinary pool. */
    public static boolean rises(ServerLevel level, ChunkPos chunk) {
        return candidate(level.getSeed(), chunk) && plan(level, chunk).basin(chunk).isPresent();
    }

    /** Digs the chunk's part before anything grows, and leaves the record of its water with the chunk. */
    public static boolean generate(WorldGenLevel level, ChunkPos chunk) {
        var plan = plan(level.getLevel(), chunk);
        if (plan.columns(chunk).isEmpty()) {
            return false;
        }
        var structures = TownRiver.of(level, chunk);
        var water = place(level, chunk, plan, structures::blocked, structures.town() ? structures : null);
        if (water.isEmpty()) {
            return false;
        }
        level.getChunk(chunk.x, chunk.z).setData(HSAttachments.STREAM, water.get());
        return true;
    }

    /** The pieces of structures standing in the chunk. Their starts are known before anything is built. */
    public static List<BoundingBox> buildings(WorldGenLevel level, ChunkPos chunk) {
        var boxes = new ArrayList<BoundingBox>();
        if (!(level instanceof net.minecraft.server.level.WorldGenRegion region)) {
            return boxes;
        }
        for (var start : level.getLevel().structureManager().forWorldGenRegion(region).startsForStructure(chunk, structure -> true)) {
            for (var piece : start.getPieces()) {
                var box = piece.getBoundingBox();
                if (box.intersects(chunk.getMinBlockX(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), chunk.getMaxBlockZ())) {
                    boxes.add(box.inflatedBy(1));
                }
            }
        }
        return boxes;
    }

    /** Builds the columns of one chunk round whatever is blocked. */
    public static Optional<StreamChunk> place(LevelAccessor level, ChunkPos chunk, HotRiverPlan plan, Predicate<BlockPos> blocked) {
        return place(level, chunk, plan, blocked, null);
    }

    /** Builds the columns of one chunk. Nothing outside the chunk is read or written. */
    private static Optional<StreamChunk> place(LevelAccessor level, ChunkPos chunk, HotRiverPlan plan, Predicate<BlockPos> blocked, TownRiver town) {
        var columns = plan.columns(chunk);
        if (columns.isEmpty()) {
            return Optional.empty();
        }
        var record = new StreamChunk.Builder(plan);
        for (var column : columns) {
            var surface = new BlockPos(column.x(), column.surface(), column.z());
            if (blocked.test(surface) || blocked.test(surface.atY(column.top()))) {
                continue;
            }
            // Trees next door may reach over into the chunk: what is dug through starts at their tips, the ground lies below.
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, column.x(), column.z()) - 1;
            if (town != null) {
                if (town.built(column.x(), column.z())) {
                    quay(level, column, Overgrowth.ground(level, column.x(), column.z(), top));
                    continue;
                }
                if (town.lid(column.x(), column.z()) != TownRiver.OPEN) {
                    top = town.lid(column.x(), column.z()) - 1;
                    while (top > column.surface() && level.getBlockState(surface.atY(top)).isAir()) {
                        top--;
                    }
                }
            }
            int original = Overgrowth.ground(level, column.x(), column.z(), top);
            var ground = level.getBlockState(surface.atY(original));
            boolean flooded = !ground.getFluidState().isEmpty() && !ground.is(HSBlocks.HOT_STREAM.get());
            // A lake may stand higher than the surveyed pool. Keep the lake below the
            // impact, but never cut a vertical slit through the curtain above it.
            if (ground.is(Blocks.WATER) && column.kind() == Kind.WATER && column.falls()
                    && original >= column.surface() && original < column.top()) {
                Overgrowth.dig(level, surface, top, column.top(), column.top() + Overgrowth.HEADROOM);
                for (int y = original; y <= column.top(); y++) {
                    set(level, surface.atY(y), HotStreamBlock.water(y, original, column.top(), column.direction(), 8));
                }
                record.add(column, original - 1, original);
                continue;
            }
            if (flooded && (column.kind() == Kind.BANK || original >= column.surface())) {
                continue;
            }
            switch (column.kind()) {
                case WATER, BASIN -> dig(level, column, plan, original, top);
                case BANK -> bank(level, column, plan, original, top, ground);
                case VENT -> vent(level, column, plan, original, top);
            }
            if (town != null && column.lip() && original >= column.floor()) {
                set(level, surface.atY(column.floor()), TownRiver.quay(column.x(), column.floor(), column.z()));
            }
            if (column.kind() == Kind.WATER) {
                record.add(column);
            }
        }
        return record.build();
    }

    /** The foot of a street or a house beside the bed is faced with stone, down to the rim of the water. */
    private static void quay(LevelAccessor level, Column column, int top) {
        for (int y = column.surface() - 1; y < top; y++) {
            var pos = new BlockPos(column.x(), y, column.z());
            if (level.getBlockState(pos).is(net.minecraft.tags.BlockTags.OVERWORLD_CARVER_REPLACEABLES)) {
                set(level, pos, TownRiver.quay(column.x(), y, column.z()));
            }
        }
    }

    private static void set(LevelAccessor level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    private static void footing(LevelAccessor level, Column column, int original, int top) {
        var pos = new BlockPos(column.x(), top, column.z());
        int from = Math.max(Math.min(original + 1, column.foot()), top - HotRiverPlan.MAX_FOOTING);
        for (int y = Math.max(level.getMinBuildHeight() + 1, from); y < top; y++) {
            if (y > original || !level.getBlockState(pos.atY(y)).blocksMotion() || y >= column.foot()) {
                set(level, pos.atY(y), Blocks.TUFF.defaultBlockState());
            }
        }
    }

    private static void dig(LevelAccessor level, Column column, HotRiverPlan plan, int original, int top) {
        var pos = new BlockPos(column.x(), column.surface(), column.z());
        Overgrowth.dig(level, pos, top, column.top(), column.top() + Overgrowth.HEADROOM);
        footing(level, column, original, column.floor());
        set(level, pos.atY(column.floor()), floor(column, plan));
        for (int y = column.floor() + 1; y <= column.top(); y++) {
            set(level, pos.atY(y), column.kind() == Kind.BASIN ? Blocks.AIR.defaultBlockState() : HotStreamBlock.water(column, y));
        }
    }

    private static void vent(LevelAccessor level, Column column, HotRiverPlan plan, int original, int top) {
        var pos = new BlockPos(column.x(), column.surface(), column.z());
        Overgrowth.dig(level, pos, top, column.surface(), column.surface() + Overgrowth.HEADROOM);
        footing(level, column, original, column.surface());
        int bottom = SpringColumn.reach(level, pos);
        set(level, pos, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, facing(plan, pos)));
        SpringColumn.fill(level, pos, bottom);
        net.createhotsprings.worldgen.PlannedBasins.head(plan, new ChunkPos(pos), pos).ifPresent(basin -> basin.keep(level, pos));
    }

    private static Direction facing(HotRiverPlan plan, BlockPos vent) {
        for (var river : plan.rivers()) {
            var centre = river.head().centre();
            if (river.head().lake().isEmpty() && centre.distManhattan(vent) < 6) {
                return Direction.getNearest(centre.getX() - vent.getX(), 0, centre.getZ() - vent.getZ());
            }
        }
        return Direction.EAST;
    }

    private static void bank(LevelAccessor level, Column column, HotRiverPlan plan, int original, int top, BlockState ground) {
        int target = Math.clamp(original, column.floor(), Math.max(column.floor(), column.cut()));
        var pos = new BlockPos(column.x(), target, column.z());
        var random = RandomSource.create(pos.asLong() ^ 0x2545F4914F6CDD1DL);
        double celsius = plan.reaches().get(column.reach()).kelvin() - 273.15;
        // What hangs over the bank stays; only what stood on the ground that goes is taken with it.
        Overgrowth.dig(level, pos, top, target, Math.max(original, target));
        footing(level, column, original, target);
        boolean frozen = ground.is(Blocks.SNOW_BLOCK) || ground.is(Blocks.POWDER_SNOW) || ground.is(Blocks.ICE) || ground.is(Blocks.PACKED_ICE)
            || ground.is(Blocks.SNOW);
        boolean lip = column.edge() <= 1.45 || column.beside();
        if (!lip && column.edge() > 1.45 + random.nextDouble() * 1.6 && !(frozen && column.edge() < thaw(celsius) + 1)) {
            // The ground of the place reaches down to the water where nothing stops it.
            if (target != original) {
                set(level, pos, ground.blocksMotion() ? ground : Blocks.STONE.defaultBlockState());
            }
            return;
        }
        var water = plan.reaches().get(column.reach()).water();
        if (!column.beside() && target > column.surface() - 3 && celsius >= 36 && random.nextInt(9) == 0) {
            var mix = MineralMix.of(water);
            if (!mix.isEmpty()) {
                YunohanaDeposits.deposit(level, pos, random, mix);
                return;
            }
        }
        if (lip && !column.beside() && celsius < 44 && target <= original && ground.is(Blocks.GRASS_BLOCK) && random.nextInt(3) > 0) {
            set(level, pos, ground);
            return;
        }
        set(level, pos, rock(column, celsius, random));
    }

    private static BlockState rock(Column column, double celsius, RandomSource random) {
        if (celsius >= 44 || column.beside()) {
            var rim = SpringPool.Materials.of(column.region()).rim();
            return (random.nextInt(3) == 0 ? Blocks.CALCITE : rim.get(random.nextInt(rim.size()))).defaultBlockState();
        }
        return (switch (random.nextInt(6)) {
            case 0, 1 -> Blocks.STONE;
            case 2 -> Blocks.COBBLESTONE;
            case 3 -> Blocks.ANDESITE;
            case 4 -> Blocks.TUFF;
            default -> celsius < 38 ? Blocks.MOSSY_COBBLESTONE : Blocks.CALCITE;
        }).defaultBlockState();
    }

    /** 0 to 1 and even over a few blocks, so that the stones of a bed lie in patches instead of a chequered pattern. */
    private static double patch(int x, int z, int salt) {
        double scale = 3.7;
        int cx = Mth.floor(x / scale);
        int cz = Mth.floor(z / scale);
        double fx = Mth.smoothstep(x / scale - cx);
        double fz = Mth.smoothstep(z / scale - cz);
        double jitter = (RandomSource.create(BlockPos.asLong(x, salt, z)).nextDouble() - 0.5) * 0.16;
        return Math.clamp(Mth.lerp2(fx, fz, corner(cx, cz, salt), corner(cx + 1, cz, salt), corner(cx, cz + 1, salt),
            corner(cx + 1, cz + 1, salt)) + jitter, 0, 1);
    }

    private static double corner(int x, int z, int salt) {
        return new XoroshiroRandomSource(BlockPos.asLong(x, salt, z) * 0x9E3779B97F4A7C15L).nextDouble();
    }

    /** Sinter where the water is hot, ochre where it carries iron, stones and gravel where it has cooled. */
    private static BlockState floor(Column column, HotRiverPlan plan) {
        var reach = plan.reaches().get(column.reach());
        double celsius = reach.kelvin() - 273.15;
        if (column.kind() == Kind.BASIN) {
            return SpringPool.Materials.of(column.region()).floor().defaultBlockState();
        }
        double patch = patch(column.x(), column.z(), 1);
        if (celsius >= 48) {
            return (patch > 0.62 ? Blocks.TUFF : Blocks.CALCITE).defaultBlockState();
        }
        if (celsius >= 40) {
            return (patch > 0.7 ? Blocks.CALCITE : patch > 0.5 ? Blocks.TUFF : patch > 0.3 ? Blocks.STONE : Blocks.ANDESITE).defaultBlockState();
        }
        return (patch > 0.66 ? Blocks.GRAVEL : patch > 0.5 ? Blocks.STONE : patch > 0.34 ? Blocks.ANDESITE : Blocks.MOSSY_COBBLESTONE)
            .defaultBlockState();
    }

    /** How many blocks from the water its warmth keeps free of snow. */
    public static int thaw(double celsius) {
        return celsius >= 70 ? 4 : celsius >= 50 ? 3 : celsius >= 40 ? 2 : celsius >= 30 ? 1 : 0;
    }

    /** Takes the fresh snow off the banks once the generator has laid it. */
    public static void thaw(LevelAccessor level, ChunkPos chunk, HotRiverPlan plan) {
        for (var column : plan.columns(chunk)) {
            if (column.edge() > thaw(plan.reaches().get(column.reach()).kelvin() - 273.15) + 0.5) {
                continue;
            }
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.x(), column.z());
            for (int y = top + 1; y >= top - 1; y--) {
                var pos = new BlockPos(column.x(), y, column.z());
                var state = level.getBlockState(pos);
                if (state.is(Blocks.SNOW)) {
                    set(level, pos, Blocks.AIR.defaultBlockState());
                } else if (state.getBlock() instanceof SnowyDirtBlock && state.getValue(SnowyDirtBlock.SNOWY)) {
                    set(level, pos, state.setValue(SnowyDirtBlock.SNOWY, false));
                }
            }
        }
    }
}
