package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;
import java.util.function.Supplier;

import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotRivers;
import net.createhotsprings.river.Overgrowth;
import net.createhotsprings.river.ValleyWaters;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** A large alpine basin described entirely by seed, source and undecorated terrain.
 * Each feature invocation builds only its own chunk of the same plan.
 */
public final class AlpinePool {
    public static final int GRID_CHUNKS = 12;
    public static final int MAX_WIDTH = 96;
    public static final int MAX_DEPTH = 8;
    /** Blocks across a cell of the grid. */
    static final int GRID = GRID_CHUNKS * 16;
    /** How far from the shore the ground is shaped. */
    public static final int APRON = 12;
    /** The share of the lakes among trees that is kept, on mountains as in valleys: a lake in a forest is a rare find. */
    static final double FOREST_SHARE = .12;
    private static final Map<ServerLevel, Map<Key, Optional<Site>>> CACHE = new WeakHashMap<>();
    private static final Map<ServerLevel, Map<Key, Optional<Site>>> MOUNTAINS = new WeakHashMap<>();

    private static final Map<Site, List<SideVents.Mouth>> MOUTHS = new ConcurrentHashMap<>();

    private record Key(int x, int z, SpringGenerator.Settings settings) { }

    private AlpinePool() { }

    /** What a lake lies on, which decides its shape, its water and what runs into it. */
    public enum Kind {
        /** On the top of a mountain. */
        SUMMIT("summit"),
        /** Sunk into the top of a mountain, with the walls of a crater round it. */
        CRATER("crater"),
        /** On a high mountainside. */
        SLOPE("slope"),
        /** Between mountains, filling the floor of a valley. */
        VALLEY("valley"),
        /** On the mountains above a hell valley, into which it falls. */
        ABOVE_HELL("above_hell"),
        /** On the floor of a hell valley. */
        HELL("hell");

        private final String id;

        Kind(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        /** Whether the lake lies low between slopes, so that rivers from above run into it. */
        public boolean low() {
            return this == VALLEY || this == HELL;
        }

        /** Whether the lake has a spring of its own instead of the one under the chunk of its vent. */
        boolean ownSpring() {
            return this == VALLEY || this == HELL || this == ABOVE_HELL;
        }
    }

    /** A lake: a place in its water at the height of the surface, its vent on the western shore, and its shore. */
    public record Site(BlockPos centre, BlockPos vent, LakeOutline outline, SpringRegion region, Kind kind) {
        /** An oval lake whose vent stands due west of its middle. */
        public Site(BlockPos centre, int radiusX, int radiusZ, double phase, SpringRegion region, Kind kind) {
            this(centre, west(centre, radiusX, new LakeOutline.Oval(centre.getX(), centre.getZ(), radiusX, radiusZ, phase)),
                new LakeOutline.Oval(centre.getX(), centre.getZ(), radiusX, radiusZ, phase), region, kind);
        }

        public Site(BlockPos centre, int radiusX, int radiusZ, double phase, SpringRegion region) {
            this(centre, radiusX, radiusZ, phase, region, Kind.SLOPE);
        }

        private static BlockPos west(BlockPos centre, int radiusX, LakeOutline outline) {
            int x = centre.getX() - radiusX - 2;
            while (outline.distance(x + 1, centre.getZ()) >= 0) {
                x++;
            }
            return new BlockPos(x, centre.getY(), centre.getZ());
        }

        /** The same spring under a lake of another shape. */
        public Site shaped(LakeOutline.Drawn shore) {
            return new Site(shore.middle(centre.getX(), centre.getZ(), centre.getY()), vent, shore, region, kind);
        }

        public boolean summit() {
            return kind == Kind.SUMMIT || kind == Kind.CRATER;
        }

        public double distance(int x, int z) {
            return outline.distance(x, z);
        }

        public boolean water(int x, int z) {
            return distance(x, z) < 0;
        }

        /** Terraced bed, one block at the shore and up to eight at the centre. */
        public int depth(int x, int z) {
            double distance = distance(x, z);
            return distance >= 0 ? 0 : outline.depth(-distance);
        }

        public boolean intersects(ChunkPos chunk) {
            int around = APRON + 2;
            return chunk.getMaxBlockX() >= outline.minX() - around && chunk.getMinBlockX() <= outline.maxX() + around
                && chunk.getMaxBlockZ() >= outline.minZ() - around && chunk.getMinBlockZ() <= outline.maxZ() + around;
        }

        /** Iron stains the basins of a hell valley, as it does the ponds there. */
        public SpringPool.Materials materials() {
            if (region == SpringRegion.HELL_VALLEY && SpringGenerator.ironValleyPool(new ChunkPos(vent))) {
                return new SpringPool.Materials(List.of(HSBlocks.RUSTY_ROCK.get(), HSBlocks.RUSTY_ROCK.get(), HSBlocks.ALTERED_CLAY.get()),
                    HSBlocks.RUSTY_ROCK.get());
            }
            var materials = SpringPool.Materials.of(region);
            // Ores, gravel and pockets of earth grow into plain stone later on and would open the bed. Sinter is left alone.
            return kind == Kind.VALLEY && (materials.floor() == Blocks.STONE || materials.floor() == Blocks.CLAY)
                ? new SpringPool.Materials(List.of(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.CALCITE), Blocks.CALCITE) : materials;
        }

        /** The rock laid under the bed and its steps. */
        private Block lining() {
            return kind == Kind.VALLEY || region == SpringRegion.HELL_VALLEY ? materials().floor() : Blocks.TUFF;
        }

        @Override
        public String toString() {
            return "Site[" + kind.id() + " " + centre.toShortString() + ", vent " + vent.toShortString() + ", " + region.id() + ", " + outline + "]";
        }
    }

    /** Finds the site for a grid cell without loading any chunks. Grid coordinates use floor division, including negatives. */
    public static Optional<Site> site(ServerLevel level, int gridX, int gridZ) {
        return remember(CACHE, level, gridX, gridZ, () -> mountain(level, gridX, gridZ).or(() -> ValleyLakes.survey(level, gridX, gridZ)));
    }

    /** The same for the lakes on summits and mountainsides alone, which takes less work where nothing else is asked for. */
    public static Optional<Site> mountain(ServerLevel level, int gridX, int gridZ) {
        return remember(MOUNTAINS, level, gridX, gridZ, () -> surveySummit(level, gridX, gridZ).or(() -> surveySlope(level, gridX, gridZ))
            .filter(lake -> !nearValley(level, lake) && (roll(level.getSeed(), gridX, gridZ) < FOREST_SHARE || !wooded(level, lake)))
            .map(lake -> shape(level, lake)));
    }

    /** The lot of a cell, from 0 to 1, by which lakes are thinned out. */
    static double roll(long seed, int gridX, int gridZ) {
        return RandomSource.create(seed ^ ChunkPos.asLong(gridX, gridZ) ^ 0x3C6E_F372_FE94_F82BL).nextDouble();
    }

    /** Whether trees stand round most of a lake. Only the biomes are looked up, no chunk is loaded. */
    static boolean wooded(ServerLevel level, Site lake) {
        var chunks = level.getChunkSource();
        var biomes = chunks.getGenerator().getBiomeSource();
        var centre = lake.centre();
        int reach = (lake.outline().maxX() - lake.outline().minX() + lake.outline().maxZ() - lake.outline().minZ()) / 4 + APRON;
        int woods = 0;
        for (int turn = 0; turn < 8; turn++) {
            int x = centre.getX() + (int) Math.round(reach * Math.cos(turn * Math.PI / 4));
            int z = centre.getZ() + (int) Math.round(reach * Math.sin(turn * Math.PI / 4));
            var biome = biomes.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(centre.getY() + 4), QuartPos.fromBlock(z), chunks.randomState().sampler());
            if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE) || biome.is(Biomes.WINDSWEPT_FOREST)) {
                woods++;
            }
        }
        return woods >= 4;
    }

    private static Optional<Site> remember(Map<ServerLevel, Map<Key, Optional<Site>>> cache, ServerLevel level, int gridX, int gridZ,
        Supplier<Optional<Site>> survey) {
        if (!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)) {
            return Optional.empty();
        }
        Map<Key, Optional<Site>> plans;
        synchronized (cache) {
            plans = cache.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>());
        }
        if (plans.size() >= 1024) {
            plans.clear();
        }
        return plans.computeIfAbsent(new Key(gridX, gridZ, HSConfig.settings()), key -> survey.get());
    }

    /** The lakes above a hell valley are planned together with its rivers. */
    static boolean nearValley(ServerLevel level, Site lake) {
        int reach = ValleyWaters.HALF + Math.max(lake.outline().maxX() - lake.outline().minX(), lake.outline().maxZ() - lake.outline().minZ()) / 2
            + APRON + 2;
        return HellValleys.middle(level, lake.centre().getX(), lake.centre().getZ(), reach).isPresent();
    }

    /** Gives a lake on a mountain a shape of its own. Its spring and its place are settled before. */
    private static Site shape(ServerLevel level, Site site) {
        var random = RandomSource.create(level.getSeed() ^ site.vent().asLong() ^ 0x2B7E_1516_28AE_D2A6L);
        boolean crater = site.kind() == Kind.CRATER;
        var form = crater ? random.nextInt(3) == 0 ? LakeOutline.Form.ISLANDS : LakeOutline.Form.OVAL : LakeOutline.Form.any(random, ((LakeOutline.Oval) site.outline()).radiusX());
        var oval = (LakeOutline.Oval) site.outline();
        double size = crater ? .78 : 1;
        var shore = form.draw(site.vent(), (int) (oval.radiusX() * size), (int) (oval.radiusZ() * size), random);
        var shaped = site.shaped(shore);
        // Whatever the shape, the lake keeps to the cell of the grid it was found in.
        return LakeBasin.inside(shore, Math.floorDiv(site.vent().getX(), GRID) * GRID, Math.floorDiv(site.vent().getZ(), GRID) * GRID, GRID, APRON + 1)
            ? shaped : site;
    }

    /** The spring a lake draws from. */
    public static Optional<SpringSource> source(ServerLevel level, Site site) {
        var chunk = new ChunkPos(site.vent());
        return switch (site.kind()) {
            case HELL, ABOVE_HELL -> Optional.of(SpringGenerator.valleySource(level.getSeed(), level.dimension(), chunk));
            case VALLEY -> Optional.of(SpringGenerator.lakeSource(level.getSeed(), level.dimension(), chunk, site.region(), HSConfig.settings()));
            default -> SpringSources.generated(level, chunk);
        };
    }

    /** The spring of the lake whose vent stands here, where it is not the one under the chunk. */
    public static Optional<SpringSource> source(ServerLevel level, BlockPos vent) {
        return covering(level, new ChunkPos(vent)).filter(site -> site.kind().ownSpring() && site.vent().equals(vent)).flatMap(site -> source(level, site));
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
        int bestHeight = Integer.MIN_VALUE;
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
                    || height <= bestHeight
                    || !summitTerrain(x, z, rx, rz, height, terrain)) {
                    continue;
                }
                double phase = random.nextDouble() * Math.PI;
                boolean crater = random.nextInt(5) < 2;
                best = new Site(new BlockPos(x, height - (crater ? 7 + random.nextInt(4) : 0), z), rx, rz, phase,
                    source.get().region(), crater ? Kind.CRATER : Kind.SUMMIT);
                bestHeight = height;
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
        var materials = site.materials();
        var lining = site.lining();
        var mouths = mouths(site);
        boolean drawn = site.outline() instanceof LakeOutline.Drawn;
        var vent = site.vent();
        boolean ventChunk = new ChunkPos(vent).equals(chunk);
        int bottom = ventChunk ? SpringColumn.reach(level, vent) : 0;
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
                // Trees next door may reach over into the chunk: they are not the ground of the shore.
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                int original = Overgrowth.ground(level, x, z, top);
                double blend = Math.clamp((distance - 2) / (APRON - 2), 0, 1);
                blend = blend * blend * (3 - 2 * blend);
                int target = water ? y - site.depth(x, z) : rim ? y : (int) Math.round(y + (original - y) * blend);
                var random = RandomSource.create(cell.asLong() ^ site.centre().asLong());
                // Slightly raised deposits beyond the continuous water-retaining lip.
                if (!water && !rim && distance > 1 && distance < 4 && random.nextInt(4) == 0) {
                    target++;
                }
                double island = site.outline().island(x, z);
                if (island > 0) {
                    // An island rises from its rim to a low mound, or as much of the old ground as its slopes can hold.
                    target = Math.clamp(original, y + (int) (island * .55), y + (int) (island * 1.1));
                }
                var ground = drawn ? level.getBlockState(cell.atY(original)) : Blocks.STONE.defaultBlockState();
                target = Math.clamp(target, level.getMinBuildHeight() + 1, level.getMaxBuildHeight() - 2);
                Overgrowth.dig(level, cell, top, target, water ? y + Overgrowth.HEADROOM : Math.max(original, target));
                // Line the risers as well as the floor, even where the original terrain contains caves.
                int support = target - 2;
                if (water || rim) {
                    for (var direction : Direction.Plane.HORIZONTAL) {
                        support = Math.min(support, y - site.depth(x + direction.getStepX(), z + direction.getStepZ()));
                    }
                }
                for (int fill = Math.max(level.getMinBuildHeight(), Math.min(original, support)); fill < target; fill++) {
                    level.setBlock(cell.atY(fill), (water || rim ? lining : Blocks.TUFF).defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                BlockState surface;
                if (water) {
                    surface = materials.floor().defaultBlockState();
                } else if (drawn) {
                    surface = shore(site, materials, cell, ground, rim, island > 0 ? island : distance, random);
                } else if (!rim && blend > .65) {
                    surface = Blocks.STONE.defaultBlockState();
                } else {
                    surface = (random.nextInt(4) == 0 || distance < 2 ? Blocks.CALCITE : materials.rim().get(random.nextInt(materials.rim().size())))
                        .defaultBlockState();
                }
                level.setBlock(cell.atY(target), surface, Block.UPDATE_CLIENTS);
                if (surface.is(BlockTags.DIRT) && target != original) {
                    level.setBlock(cell.atY(target - 1), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                if (cell.equals(vent)) {
                    level.setBlock(cell, HSBlocks.SPRING_VENT.get().defaultBlockState()
                        .setValue(BathSpoutBlock.FACING, Direction.EAST), Block.UPDATE_CLIENTS);
                    SpringColumn.fill(level, vent, bottom);
                }
            }
        }
        for (var mouth : mouths) {
            if (new ChunkPos(mouth.pos()).equals(chunk)) {
                SideVents.set(level, mouth);
            }
        }
        return built;
    }

    /** Where the spring comes up besides the vent. It follows from the plan of the lake, so every chunk of it finds the same places. */
    public static List<SideVents.Mouth> mouths(Site site) {
        if (MOUTHS.size() >= 256) {
            MOUTHS.clear();
        }
        return MOUTHS.computeIfAbsent(site, AlpinePool::findMouths);
    }

    private static List<SideVents.Mouth> findMouths(Site site) {
        var outline = site.outline();
        var shore = new ArrayList<SideVents.Mouth>();
        var bed = new ArrayList<SideVents.Mouth>();
        int y = site.centre().getY();
        int columns = 0;
        for (int x = outline.minX() - 1; x <= outline.maxX() + 1; x++) {
            for (int z = outline.minZ() - 1; z <= outline.maxZ() + 1; z++) {
                int depth = site.depth(x, z);
                if (depth > 0) {
                    columns++;
                    if (SideVents.bed(depth)) {
                        bed.add(new SideVents.Mouth(new BlockPos(x, y - depth, z), Direction.UP));
                    }
                    continue;
                }
                for (var side : Direction.Plane.HORIZONTAL) {
                    if (site.water(x + side.getStepX(), z + side.getStepZ())) {
                        shore.add(new SideVents.Mouth(new BlockPos(x, y, z), side));
                        break;
                    }
                }
            }
        }
        return SideVents.spread(shore, bed, site.vent(), SideVents.count(columns), RandomSource.create(site.vent().asLong() ^ 0x51DE_7E47L));
    }

    /** The minerals of the water lie in a belt of changing width along the shore. Beyond it the ground of the place comes back. */
    private static BlockState shore(Site site, SpringPool.Materials materials, BlockPos pos, BlockState ground, boolean rim, double away, RandomSource random) {
        boolean hell = site.region() == SpringRegion.HELL_VALLEY;
        double patch = LakeOutline.wave(pos.getX() / 6.5 + 31, pos.getZ() / 6.5 - 17);
        boolean natural = ground.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES) && ground.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
            && !(ground.getBlock() instanceof net.minecraft.world.level.block.FallingBlock);
        double belt = (site.kind() == Kind.VALLEY ? 2.6 : 4.6) + 2.4 * patch;
        if (!rim && natural && away > belt + .8 * random.nextDouble()) {
            return ground;
        }
        if (!hell) {
            return (random.nextInt(4) == 0 || away < 2 ? Blocks.CALCITE : materials.rim().get(random.nextInt(materials.rim().size()))).defaultBlockState();
        }
        return materials.rim().get(random.nextInt(materials.rim().size())).defaultBlockState();
    }

    /** Blocks from the shore that yunohana reaches. */
    private static final double DEPOSITS = 6;

    /**
     * The yunohana of the lake's spring, in patches along the shore outside the rim. It is laid once the rivers are cut and the trees stand, so
     * that neither meets the clusters. Every chunk of the lake finds the same patches.
     */
    public static int deposits(WorldGenLevel level, ChunkPos chunk, Site site) {
        if (!site.intersects(chunk)) {
            return 0;
        }
        var mix = source(level.getLevel(), site).map(spring -> MineralMix.of(spring.data())).orElse(MineralMix.NONE);
        return mix.isEmpty() ? 0 : deposits(level, chunk, site, mix);
    }

    public static int deposits(LevelAccessor level, ChunkPos chunk, Site site, MineralMix mix) {
        var rim = site.materials().rim();
        int placed = 0;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                double distance = site.distance(x, z);
                if (distance <= 0 || distance > DEPOSITS || LakeOutline.wave(x / 6.5 + 31, z / 6.5 - 17) < .12) {
                    continue;
                }
                var ground = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
                var random = RandomSource.create(ground.asLong() ^ 0x6A09_E667_F3BC_C908L);
                if (random.nextInt(5) >= 2 || Math.abs(ground.getY() - site.centre().getY()) > 4) {
                    continue;
                }
                var state = level.getBlockState(ground);
                if (!(SpringPool.ground(state) || rim.contains(state.getBlock())) || !level.getBlockState(ground.above()).isAir() || wet(level, site, ground)) {
                    continue;
                }
                YunohanaDeposits.deposit(level, ground, random, mix);
                placed++;
            }
        }
        return placed;
    }

    /** Whether water stands beside a block: yunohana holds no bath and no river. Only the block's own chunk is read. */
    private static boolean wet(LevelAccessor level, Site site, BlockPos ground) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                var beside = ground.offset(dx, 0, dz);
                if (site.water(beside.getX(), beside.getZ())
                    || new ChunkPos(beside).equals(new ChunkPos(ground)) && !level.getBlockState(beside).getFluidState().isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }
}
