package net.createhotsprings.worldgen;

import java.util.List;
import java.util.Optional;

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
 * A natural pool (野湯) where a hot spring wells up at the surface: a 3×3 basin one block deep, dug into the ground of the spring's chunk,
 * walled by a rim of the local rock and fed by a spring vent in the rim. It is a whole bath as {@link net.createhotsprings.bath.BathShape}
 * finds one, so everything a bath does works here too.
 */
public final class SpringPool {
    /** Blocks across the pool with its rim. */
    public static final int SIZE = 5;
    /** The most the ground under the pool may rise and fall, in blocks. */
    public static final int MAX_SPREAD = 2;
    /** Blocks of air cleared over the pool and its rim. */
    public static final int CLEARANCE = 4;
    private static final int TRIES = 16;
    private static final int RADIUS = SIZE / 2;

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
                case SWAMP -> new Materials(List.of(Blocks.PACKED_MUD, Blocks.MUD), Blocks.CLAY);
                case LOWLAND, NONE -> new Materials(List.of(Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE), Blocks.COBBLESTONE);
            };
        }
    }

    /** Where in a chunk a pool goes: the middle of its basin, at the height of the water, and the side of its rim the vent stands on. */
    public record Site(BlockPos centre, Direction ventSide) {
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
        int span = 16 - 2 * RADIUS;
        for (int attempt = 0; attempt < TRIES && bestSpread > 0; attempt++) {
            int x = chunk.getMinBlockX() + RADIUS + random.nextInt(span);
            int z = chunk.getMinBlockZ() + RADIUS + random.nextInt(span);
            var side = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            boolean ground = true;
            for (int dx = -RADIUS; dx <= RADIUS && ground; dx++) {
                for (int dz = -RADIUS; dz <= RADIUS && ground; dz++) {
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - 1;
                    ground = ground(level.getBlockState(new BlockPos(x + dx, top, z + dz)));
                    low = Math.min(low, top);
                    high = Math.max(high, top);
                }
            }
            if (!ground || high - low > MAX_SPREAD || high - low >= bestSpread || !clear(level, x, low, z)) {
                continue;
            }
            best = new Site(new BlockPos(x, low, z), side);
            bestSpread = high - low;
        }
        return Optional.ofNullable(best);
    }

    /** Natural ground a pool may be dug into: not water, ice over water, a tree or anything built. */
    static boolean ground(BlockState state) {
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.TERRACOTTA)
            || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.CALCITE) || state.is(Blocks.GRAVEL)
            || state.is(Blocks.BASALT) || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.BLACKSTONE)
            || state.is(Blocks.OBSIDIAN) || state.is(Blocks.CLAY) || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE);
    }

    /** No tree trunk stands in the space cleared over the pool, which would leave its crown floating. */
    private static boolean clear(LevelAccessor level, int x, int y, int z) {
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                for (int up = 1; up <= CLEARANCE; up++) {
                    if (level.getBlockState(new BlockPos(x + dx, y + up, z + dz)).is(BlockTags.LOGS)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Digs the pool at {@code site}: clears the air over it, lays the rim and the floor, and stands the vent in the rim facing in. */
    public static void build(LevelAccessor level, Site site, SpringRegion region, RandomSource random) {
        var materials = Materials.of(region);
        var centre = site.centre();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                for (int up = 1; up <= CLEARANCE; up++) {
                    var above = centre.offset(dx, up, dz);
                    if (!level.getBlockState(above).isAir()) {
                        level.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                var cell = centre.offset(dx, 0, dz);
                boolean inside = Math.abs(dx) < RADIUS && Math.abs(dz) < RADIUS;
                if (inside) {
                    level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(cell.below(), materials.floor().defaultBlockState(), Block.UPDATE_CLIENTS);
                } else {
                    var rim = materials.rim().get(random.nextInt(materials.rim().size()));
                    level.setBlock(cell, rim.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        var vent = centre.relative(site.ventSide(), RADIUS);
        level.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, site.ventSide().getOpposite()),
            Block.UPDATE_CLIENTS);
    }
}
