package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.createhotsprings.bath.BasinPlan;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

/** Carve a bench into the upper slope, supporting the downhill lip with mineral deposits.
 * The entire footprint is surveyed before the first write, entirely within the feature's chunk.
 */
public final class MountainPool {
    private record Ground(BlockPos pos, int top, boolean water) { }
    private record Site(List<Ground> footprint, BlockPos vent, Direction downhill, int score) { }

    private MountainPool() { }

    public static boolean mountain(SpringRegion region) {
        return region == SpringRegion.PEAKS || region == SpringRegion.STONY_PEAKS || region == SpringRegion.FOOTHILLS;
    }

    /** Independent of spring generation and terrain suitability; one in twelve exposed mountain springs is a candidate. */
    public static boolean largeCandidate(ChunkPos chunk, long seed) {
        return new XoroshiroRandomSource(seed ^ chunk.toLong() ^ 0xE379A2B8C5416F0DL).nextInt(12) == 0;
    }

    /** Try a broad mineral basin first, with its own randomness so a failed attempt leaves ordinary pools unchanged. */
    public static boolean placeLarge(LevelAccessor level, ChunkPos chunk, SpringRegion region, long seed) {
        var rng = new XoroshiroRandomSource(seed ^ chunk.toLong() ^ 0xB9714D5A283CE607L);
        Site best = null;
        for (int attempt = 0; attempt < 12; attempt++) {
            int length = 5 + rng.nextInt(2);
            int width = 6;
            int margin = Math.max(length, width) + 1;
            var centre = new BlockPos(chunk.getMinBlockX() + margin + rng.nextInt(16 - 2 * margin), 0,
                chunk.getMinBlockZ() + margin + rng.nextInt(16 - 2 * margin));
            var downhill = Direction.Plane.HORIZONTAL.getRandomDirection(rng);
            int slope = Integer.MIN_VALUE;
            for (var side : Direction.Plane.HORIZONTAL) {
                int delta = height(level, centre.relative(side.getOpposite(), length + 1)) - height(level, centre.relative(side, length + 1));
                if (delta > slope) {
                    downhill = side;
                    slope = delta;
                }
            }
            var candidate = survey(level, centre, downhill, length, width, rng, true);
            if (candidate != null && (best == null || candidate.score() > best.score())) {
                best = candidate;
            }
        }
        if (best == null) {
            return false;
        }
        var bottom = SpringColumn.bottom(level, best.vent());
        if (bottom.isEmpty()) {
            return false;
        }
        build(level, best, region, rng);
        SpringColumn.fill(level, best.vent(), bottom.getAsInt());
        return true;
    }

    public static boolean place(LevelAccessor level, ChunkPos chunk, SpringRegion region, RandomSource rng) {
        Site best = null;
        for (int attempt = 0; attempt < 12; attempt++) {
            int along = 2 + rng.nextInt(2);
            int across = 2 + rng.nextInt(3);
            int margin = Math.max(along, across) + 1;
            int x = chunk.getMinBlockX() + margin + rng.nextInt(16 - 2 * margin);
            int z = chunk.getMinBlockZ() + margin + rng.nextInt(16 - 2 * margin);
            var centre = new BlockPos(x, 0, z);
            var downhill = Direction.Plane.HORIZONTAL.getRandomDirection(rng);
            int slope = Integer.MIN_VALUE;
            for (var side : Direction.Plane.HORIZONTAL) {
                int delta = height(level, centre.relative(side.getOpposite(), along + 1)) - height(level, centre.relative(side, along + 1));
                if (delta > slope) {
                    downhill = side;
                    slope = delta;
                }
            }
            var candidate = survey(level, centre, downhill, along, across, rng, false);
            if (candidate != null && (best == null || candidate.score() > best.score())) {
                best = candidate;
            }
        }
        // A narrow shelf along a contour can fit where a normal bowl would cut through the cliff.
        if (best == null && SpringSources.tectonic(level.registryAccess())) {
            for (int attempt = 0; attempt < 12 && best == null; attempt++) {
                var centre = new BlockPos(chunk.getMinBlockX() + 3 + rng.nextInt(10), 0,
                    chunk.getMinBlockZ() + 3 + rng.nextInt(10));
                var downhill = Direction.Plane.HORIZONTAL.getRandomDirection(rng);
                int lowest = Integer.MAX_VALUE;
                for (var side : Direction.Plane.HORIZONTAL) {
                    int h = height(level, centre.relative(side, 2));
                    if (h < lowest) {
                        lowest = h;
                        downhill = side;
                    }
                }
                best = survey(level, centre, downhill, 1, 2, rng, false);
            }
        }
        if (best == null) {
            return false;
        }
        var bottom = SpringColumn.bottom(level, best.vent());
        if (bottom.isEmpty()) {
            return false;
        }
        build(level, best, region, rng);
        SpringColumn.fill(level, best.vent(), bottom.getAsInt());
        return true;
    }

    private static void build(LevelAccessor level, Site best, SpringRegion region, RandomSource rng) {
        var rocks = SpringPool.Materials.of(region);
        for (var ground : best.footprint()) {
            var pos = ground.pos();
            var over = pos.atY(ground.top() + 2);
            if (level.getBlockState(over).is(Blocks.TALL_GRASS)) {
                level.setBlock(over, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            for (int y = ground.top() + 1; y > pos.getY(); y--) {
                level.setBlock(pos.atY(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            for (int y = pos.getY() - 1; y >= Math.min(pos.getY() - 1, ground.top()); y--) {
                Block floor = y == pos.getY() - 1 ? rocks.floor() : Blocks.TUFF;
                level.setBlock(pos.atY(y), floor.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            Block surface = ground.water() ? Blocks.AIR : rng.nextInt(4) == 0 ? Blocks.CALCITE
                : rocks.rim().get(rng.nextInt(rocks.rim().size()));
            level.setBlock(pos, surface.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlock(best.vent(), HSBlocks.SPRING_VENT.get().defaultBlockState()
            .setValue(BathSpoutBlock.FACING, best.downhill()), Block.UPDATE_CLIENTS);
        BasinPlan.of(best.footprint().stream().filter(Ground::water).map(Ground::pos).toList(), best.vent().getY(), rocks.floor())
            .keep(level, best.vent());
    }

    private static int height(LevelAccessor level, BlockPos pos) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - 1;
        return level.getBlockState(pos.atY(y)).is(Blocks.SNOW) ? y - 1 : y;
    }

    private static Site survey(LevelAccessor level, BlockPos centre, Direction downhill, int length, int width, RandomSource rng, boolean large) {
        Set<BlockPos> inside = new LinkedHashSet<>();
        for (int i = -length; i <= length; i++) {
            int radius = (int) Math.round(width * Math.sqrt(1 - Math.pow(i / (length + .25), 2)));
            int left = Math.max(1, radius - rng.nextInt(2));
            int right = Math.max(1, radius - rng.nextInt(2));
            for (int j = -left; j <= right; j++) {
                inside.add(centre.relative(downhill, i).relative(downhill.getClockWise(), j));
            }
        }
        if (large && (inside.size() < 90 || inside.size() > 145)) {
            return null;
        }
        var footprint = new LinkedHashSet<>(inside);
        for (var cell : inside) {
            for (var side : Direction.Plane.HORIZONTAL) {
                footprint.add(cell.relative(side));
            }
        }
        var terrain = new ArrayList<Ground>();
        for (var pos : footprint) {
            int top = height(level, pos);
            if (top <= level.getMinBuildHeight() + 5 || top >= level.getMaxBuildHeight() - 3
                || !SpringPool.ground(level.getBlockState(pos.atY(top)))) {
                return null;
            }
            terrain.add(new Ground(pos, top, inside.contains(pos)));
        }
        terrain.sort(Comparator.comparingInt(Ground::top));
        int low = terrain.getFirst().top();
        int high = terrain.getLast().top();
        if (high - low > 9) {
            return null;
        }
        int y = terrain.get(terrain.size() / 2).top();
        var bench = new ArrayList<Ground>();
        for (var column : terrain) {
            if (column.top() < y - 4 || column.top() > y + 5) {
                return null;
            }
            for (int check = Math.min(column.top(), y - 1); check <= Math.max(y + 1, column.top() + 1); check++) {
                var state = level.getBlockState(column.pos().atY(check));
                if (!(SpringPool.ground(state) || state.isAir() || state.is(Blocks.SNOW)
                    || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN))) {
                    return null;
                }
            }
            bench.add(new Ground(column.pos().atY(y), column.top(), column.water()));
        }
        int score = y + Math.min(4, high - low) * 2 + width + length;
        var vent = centre.relative(downhill.getOpposite(), length + 1).atY(y);
        if (SpringColumn.bottom(level, vent).isEmpty()) {
            return null;
        }
        return new Site(bench, vent, downhill, score);
    }
}
