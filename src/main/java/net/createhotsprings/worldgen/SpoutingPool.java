package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.Optional;

import com.mojang.logging.LogUtils;

import net.createhotsprings.bath.BasinPlan;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * A natural pool over a spring under pressure (噴き上がる野湯): a round basin with a low mound in the middle, out of which an upward vent throws
 * the water into the air. It is a whole bath like every other natural pool.
 */
public final class SpoutingPool {
    /** Blocks from the vent to the outermost cell of the rim. The pool stays inside its chunk. */
    public static final int REACH = 4;
    /** Blocks of air over the water, for what is thrown up. */
    private static final int CLEARANCE = 5;
    private static final int TRIES = 48;

    /** Where the pool goes: its middle at the height of the water, and what gives its shore a shape of its own. */
    public record Site(BlockPos centre, double phase) {
        /** The vent, under the one block of water over the mound. */
        public BlockPos vent() {
            return centre.below();
        }

        boolean inside(int dx, int dz) {
            double angle = Math.atan2(dz, dx);
            return Math.hypot(dx, dz) < 2.75 + .32 * Math.sin(3 * angle + phase) + .2 * Math.sin(5 * angle - 2 * phase);
        }

        boolean rim(int dx, int dz) {
            return !inside(dx, dz) && (inside(dx + 1, dz) || inside(dx - 1, dz) || inside(dx, dz + 1) || inside(dx, dz - 1));
        }

        /** One block along the shore and over the vent, two between them. */
        int depth(int dx, int dz) {
            if (!inside(dx, dz)) {
                return 0;
            }
            return (dx != 0 || dz != 0) && inside(dx + 1, dz) && inside(dx - 1, dz) && inside(dx, dz + 1) && inside(dx, dz - 1) ? 2 : 1;
        }
    }

    private SpoutingPool() { }

    /** Digs a pool in the chunk where there is level ground for one. */
    public static Optional<Site> place(LevelAccessor level, ChunkPos chunk, SpringRegion region, RandomSource random) {
        var site = find(level, chunk, random);
        if (site.isEmpty()) {
            return site;
        }
        var bottom = SpringColumn.bottom(level, site.get().vent());
        if (bottom.isEmpty()) {
            return Optional.empty();
        }
        build(level, site.get(), region, random);
        SpringColumn.fill(level, site.get().vent(), bottom.getAsInt());
        LogUtils.getLogger().debug("Spouting pool at {}", site.get().centre());
        return site;
    }

    /** The most level place in the chunk, on natural ground clear of water, trunks and anything built. */
    static Optional<Site> find(LevelAccessor level, ChunkPos chunk, RandomSource random) {
        Site best = null;
        int least = SpringPool.MAX_SPREAD + 1;
        for (int attempt = 0; attempt < TRIES && least > 0; attempt++) {
            int x = chunk.getMinBlockX() + REACH + random.nextInt(16 - 2 * REACH);
            int z = chunk.getMinBlockZ() + REACH + random.nextInt(16 - 2 * REACH);
            var outline = new Site(new BlockPos(x, 0, z), random.nextDouble() * Math.PI * 2);
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            boolean ground = true;
            for (int dx = -REACH; dx <= REACH && ground; dx++) {
                for (int dz = -REACH; dz <= REACH && ground; dz++) {
                    if (!outline.inside(dx, dz) && !outline.rim(dx, dz)) {
                        continue;
                    }
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - 1;
                    var state = level.getBlockState(new BlockPos(x + dx, top, z + dz));
                    if (state.is(Blocks.SNOW)) {
                        top--;
                        state = level.getBlockState(new BlockPos(x + dx, top, z + dz));
                    }
                    low = Math.min(low, top);
                    high = Math.max(high, top);
                    ground = SpringPool.ground(state) && high - low < least;
                }
            }
            if (ground && low > level.getMinBuildHeight() + 3 && high + CLEARANCE < level.getMaxBuildHeight()) {
                best = new Site(new BlockPos(x, low, z), outline.phase());
                least = high - low;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Lays the bed and the rim, clears the air over them and stands the vent on the mound in the middle. */
    public static void build(LevelAccessor level, Site site, SpringRegion region, RandomSource random) {
        var materials = SpringPool.Materials.of(region);
        var centre = site.centre();
        var water = new ArrayList<BlockPos>();
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                int depth = site.depth(dx, dz);
                if (depth == 0 && !site.rim(dx, dz)) {
                    continue;
                }
                var cell = centre.offset(dx, 0, dz);
                for (int up = CLEARANCE; up > 0; up--) {
                    clear(level, cell.above(up));
                }
                if (depth == 0) {
                    var existing = level.getBlockState(cell);
                    boolean ground = region == SpringRegion.LOWLAND && SpringPool.ground(existing) && BathShape.wall(existing) && random.nextInt(3) == 0;
                    if (!ground) {
                        set(level, cell, materials.rim().get(random.nextInt(materials.rim().size())).defaultBlockState());
                    }
                    continue;
                }
                for (int down = 0; down < depth; down++) {
                    clear(level, cell.below(down));
                    water.add(cell.below(down));
                }
                // The bed, and under a shallow column also the riser beside a deeper one.
                for (int down = depth; down <= 2; down++) {
                    set(level, cell.below(down), materials.floor().defaultBlockState());
                }
            }
        }
        var vent = site.vent();
        set(level, vent, HSBlocks.UPWARD_SPRING_VENT.get().defaultBlockState());
        BasinPlan.of(water, centre.getY(), materials.floor()).keep(level, vent);
    }

    private static void clear(LevelAccessor level, BlockPos pos) {
        if (!level.getBlockState(pos).isAir()) {
            set(level, pos, Blocks.AIR.defaultBlockState());
        }
    }

    private static void set(LevelAccessor level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }
}
