package net.createhotsprings.worldgen;

import java.util.List;
import java.util.Optional;

import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * A natural pool (野湯) where a hot spring wells up at the surface: a small basin one block deep, dug into the ground of the spring's chunk,
 * walled by a rim of the local rock and fed by a spring vent in the rim. It is a whole bath as {@link net.createhotsprings.bath.BathShape}
 * finds one, so everything a bath does works here too.
 */
public final class SpringPool {
    /** Blocks across the compact pool with its rim. */
    public static final int SIZE = 5;
    /** The most the ground under the pool may rise and fall, in blocks. */
    public static final int MAX_SPREAD = 2;
    /** Blocks of air cleared over the pool and its rim. */
    public static final int CLEARANCE = 4;
    private static final int TRIES = 48;

    /** The stone-brick curb and floor of a self-flowing artesian well (自噴井戸). */
    public static Materials artesianWell() {
        return ARTESIAN;
    }

    private static final Materials ARTESIAN = new Materials(List.of(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS), Blocks.STONE_BRICKS);

    /** What the rim and the floor are made of: the sinter and rock of volcanic peaks, the stones of the hills, the sand of the desert. */
    public record Materials(List<Block> rim, Block floor) {
        public static Materials of(SpringRegion region) {
            return switch (region) {
                case PEAKS -> new Materials(List.of(Blocks.CALCITE, Blocks.CALCITE, Blocks.TUFF), Blocks.CALCITE);
                case STONY_PEAKS -> new Materials(List.of(Blocks.CALCITE, Blocks.STONE, Blocks.DIORITE), Blocks.CALCITE);
                case FOOTHILLS, SNOWY -> new Materials(List.of(Blocks.STONE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE), Blocks.STONE);
                case BADLANDS -> new Materials(List.of(Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.WHITE_TERRACOTTA), Blocks.TERRACOTTA);
                case ARID -> new Materials(List.of(Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE), Blocks.SANDSTONE);
                case COAST, STONY_SHORE -> new Materials(List.of(Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE), Blocks.STONE);
                case YELLOWSTONE -> new Materials(List.of(Blocks.YELLOW_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.ORANGE_TERRACOTTA), Blocks.YELLOW_TERRACOTTA);
                case CALDERA, HELL_VALLEY -> new Materials(List.of(Blocks.BASALT, Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.TUFF), Blocks.BLACKSTONE);
                case CAVE -> new Materials(List.of(Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK, Blocks.DRIPSTONE_BLOCK), Blocks.DRIPSTONE_BLOCK);
                case SEA_CAVE -> new Materials(List.of(Blocks.CALCITE, Blocks.CALCITE, Blocks.SMOOTH_BASALT, Blocks.DRIPSTONE_BLOCK), Blocks.CALCITE);
                case SWAMP -> new Materials(List.of(Blocks.PACKED_MUD, Blocks.MUD), Blocks.CLAY);
                case LOWLAND, NONE -> new Materials(List.of(Blocks.STONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE), Blocks.STONE);
            };
        }
    }

    /** Where in a chunk a pool goes: the middle of its basin, at the height of the water, and the side of its rim the vent stands on. */
    public record Site(BlockPos centre, Direction ventSide, int radiusX, int radiusZ) {
        public Site(BlockPos centre, Direction ventSide) {
            this(centre, ventSide, 1, 1);
        }

        public BlockPos vent() {
            int radius = ventSide.getAxis() == Direction.Axis.X ? radiusX : radiusZ;
            return centre.relative(ventSide, radius + 1);
        }

        boolean inside(int dx, int dz) {
            return Math.abs(dx) <= radiusX && Math.abs(dz) <= radiusZ
                && (radiusX == 1 && radiusZ == 1 || Math.abs(dx) < radiusX || Math.abs(dz) < radiusZ);
        }

        boolean footprint(int dx, int dz) {
            return radiusX == 1 && radiusZ == 1 && Math.abs(dx) <= 2 && Math.abs(dz) <= 2
                || inside(dx, dz) || inside(dx + 1, dz) || inside(dx - 1, dz) || inside(dx, dz + 1) || inside(dx, dz - 1);
        }
    }

    private SpringPool() {
    }

    /**
     * The flattest place in the chunk for a pool, on natural ground that is not under water, or none when the chunk has none flat enough.
     * The pool stays inside the chunk, as the world generator lets a feature write only so far.
     */
    public static Optional<Site> find(LevelAccessor level, ChunkPos chunk, RandomSource random) {
        Site best = null;
        int bestSpread = Integer.MAX_VALUE;
        for (int attempt = 0; attempt < TRIES && bestSpread > 0; attempt++) {
            // Broad, rounded pools where there is room, compact ones in narrow clearings and riverbanks.
            int rx = attempt < TRIES / 2 ? 1 + random.nextInt(2) : 1;
            int rz = attempt < TRIES / 2 ? 1 + random.nextInt(2) : 1;
            int x = chunk.getMinBlockX() + rx + 1 + random.nextInt(14 - 2 * rx);
            int z = chunk.getMinBlockZ() + rz + 1 + random.nextInt(14 - 2 * rz);
            var side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            var outline = new Site(new BlockPos(x, 0, z), side, rx, rz);
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            boolean ground = true;
            for (int dx = -rx - 1; dx <= rx + 1 && ground; dx++) {
                for (int dz = -rz - 1; dz <= rz + 1 && ground; dz++) {
                    if (!outline.footprint(dx, dz)) {
                        continue;
                    }
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - 1;
                    var pos = new BlockPos(x + dx, top, z + dz);
                    if (level.getBlockState(pos).is(Blocks.SNOW)) {
                        pos = pos.below();
                        top--;
                    }
                    ground = ground(level.getBlockState(pos));
                    low = Math.min(low, top);
                    high = Math.max(high, top);
                }
            }
            if (!ground || high - low > MAX_SPREAD || high - low >= bestSpread
                || low <= level.getMinBuildHeight() + 1 || low + CLEARANCE >= level.getMaxBuildHeight()) {
                continue;
            }
            var site = new Site(new BlockPos(x, low, z), side, rx, rz);
            if (!clear(level, site) || SpringColumn.bottom(level, site.vent()).isEmpty()) {
                continue;
            }
            best = site;
            bestSpread = high - low;
        }
        return Optional.ofNullable(best);
    }

    /** Places a complete natural pool and its conduit, after the entire site has been surveyed. */
    public static boolean place(LevelAccessor level, ChunkPos chunk, SpringRegion region, RandomSource random) {
        return place(level, chunk, region, random, Materials.of(region));
    }

    /** As {@link #place(LevelAccessor, ChunkPos, SpringRegion, RandomSource)}, in the given materials. */
    public static boolean place(LevelAccessor level, ChunkPos chunk, SpringRegion region, RandomSource random, Materials materials) {
        var site = find(level, chunk, random);
        if (site.isEmpty()) {
            return false;
        }
        var vent = site.get().vent();
        var bottom = SpringColumn.bottom(level, vent);
        if (bottom.isEmpty()) {
            return false;
        }
        build(level, site.get(), region, random, bottom.getAsInt(), materials);
        return true;
    }

    /** Natural ground a pool may be dug into: not water, ice over water, a tree or anything built. */
    public static boolean ground(BlockState state) {
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.TERRACOTTA)
            || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.CALCITE) || state.is(Blocks.GRAVEL)
            || state.is(Blocks.COBBLED_DEEPSLATE) || state.is(Blocks.BASALT) || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.BLACKSTONE)
            || state.is(Blocks.OBSIDIAN) || state.is(Blocks.CLAY) || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE);
    }

    /** Keep trunks, built blocks, water and other obstructions intact throughout the excavated volume. */
    private static boolean clear(LevelAccessor level, Site site) {
        for (int dx = -site.radiusX() - 1; dx <= site.radiusX() + 1; dx++) {
            for (int dz = -site.radiusZ() - 1; dz <= site.radiusZ() + 1; dz++) {
                if (!site.footprint(dx, dz)) {
                    continue;
                }
                for (int up = -1; up <= CLEARANCE; up++) {
                    var state = level.getBlockState(site.centre().offset(dx, up, dz));
                    if (!(ground(state) || state.isAir() || state.is(Blocks.SNOW) || state.is(BlockTags.LEAVES)
                        || state.is(BlockTags.FLOWERS) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
                        || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN) || state.is(Blocks.DEAD_BUSH))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Digs the pool at {@code site}: clears the air over it, lays the rim and the floor, and stands the vent in the rim facing in. */
    public static void build(LevelAccessor level, Site site, SpringRegion region, RandomSource random) {
        var bottom = SpringColumn.bottom(level, site.vent());
        if (bottom.isPresent()) {
            build(level, site, region, random, bottom.getAsInt(), Materials.of(region));
        }
    }

    private static void build(LevelAccessor level, Site site, SpringRegion region, RandomSource random, int bottom, Materials materials) {
        var centre = site.centre();
        for (int dx = -site.radiusX() - 1; dx <= site.radiusX() + 1; dx++) {
            for (int dz = -site.radiusZ() - 1; dz <= site.radiusZ() + 1; dz++) {
                if (!site.footprint(dx, dz)) {
                    continue;
                }
                for (int up = 1; up <= CLEARANCE; up++) {
                    var above = centre.offset(dx, up, dz);
                    if (!level.getBlockState(above).isAir()) {
                        level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                var cell = centre.offset(dx, 0, dz);
                boolean inside = site.inside(dx, dz);
                if (inside) {
                    level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(cell.below(), materials.floor().defaultBlockState(), Block.UPDATE_CLIENTS);
                } else {
                    var existing = level.getBlockState(cell);
                    if (region == SpringRegion.LOWLAND && ground(existing) && BathShape.wall(existing) && random.nextInt(3) == 0) {
                        continue;
                    }
                    var rim = materials.rim().get(random.nextInt(materials.rim().size()));
                    level.setBlock(cell, rim.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        var vent = site.vent();
        level.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, site.ventSide().getOpposite()),
            Block.UPDATE_CLIENTS);
        SpringColumn.fill(level, vent, bottom);
        if (materials == ARTESIAN) {
            // The stone head of an artesian well stands over the vent.
            level.setBlock(vent.above(), HSBlocks.ARTESIAN_WELL.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
