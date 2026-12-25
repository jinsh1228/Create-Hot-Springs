package net.createhotsprings.worldgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.createhotsprings.bath.BasinPlan;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Terralith's Yellowstone is dotted with puddles of plain water in sulfur-yellow ground. Here they become hot sulfur springs: every body of
 * surface water there is dug out into a natural pool as {@link BathShape} finds one (walled by yellow and orange terracotta, fed by a spring
 * vent that stands in a Yellowstone chunk, whose spring is always a sulfur spring), and yunohana is scattered on the ground round it.
 *
 * <p>It runs over a chunk and the chunks round it, after Terralith's own features, and is safe to run again: a body of water is only changed
 * once it lies wholly inside the area with room for its surroundings, so a neighbouring chunk can finish what this one could not see whole.
 * Water it cannot take (too large or too deep for a bath, a body that reaches another biome, or one with no chunk of its own to draw a spring
 * from) stays as it is.
 */
public final class YellowstonePools {
    /** Blocks beyond the chunk that are looked at: the whole 3 by 3 chunks a feature may touch. */
    private static final int REACH = 16;
    private static final int MAX_CELLS = 12000;
    private static final int DEPOSIT_REACH = 3;
    // Reserve room for deposits and their neighbours; this also covers BiomeManager's two-block quart sampling margin.
    private static final int CONVERSION_MARGIN = DEPOSIT_REACH + 1;

    private YellowstonePools() { }

    /** A body of water found at the surface: its cells and the height of its surface. */
    private record Body(Set<BlockPos> cells, int surface) { }

    /**
     * Converts the bodies of water in and round a chunk.
     *
     * @param inBiome whether a block's biome is Yellowstone
     * @param springChunk whether a chunk has a Yellowstone spring a vent can draw from
     * @return how many pools were made
     */
    public static int convert(LevelAccessor level, ChunkPos chunk, RandomSource random, Predicate<BlockPos> inBiome, Predicate<ChunkPos> springChunk) {
        return convert(level, chunk, random, inBiome, pos -> false, springChunk);
    }

    /** As above; {@code caldera} says whether a block is in the Caldera, whose pools are lined with basalt and blackstone instead of terracotta. */
    public static int convert(LevelAccessor level, ChunkPos chunk, RandomSource random, Predicate<BlockPos> inBiome, Predicate<BlockPos> caldera,
        Predicate<ChunkPos> springChunk) {
        int minX = chunk.getMinBlockX() - REACH;
        int maxX = chunk.getMaxBlockX() + REACH;
        int minZ = chunk.getMinBlockZ() - REACH;
        int maxZ = chunk.getMaxBlockZ() + REACH;
        Set<BlockPos> seen = new HashSet<>();
        int made = 0;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                var pos = new BlockPos(x, y, z);
                if (!water(level.getBlockState(pos)) || seen.contains(pos)) {
                    continue;
                }
                var body = flood(level, pos, seen, minX, maxX, minZ, maxZ, inBiome);
                if (body != null && make(level, body, random, springChunk, caldera.test(pos))) {
                    made++;
                }
            }
        }
        return made;
    }

    private static boolean water(BlockState state) {
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }

    /** The water connected to {@code start}, or null when it is not wholly inside the area and in Yellowstone, or too large. */
    private static Body flood(LevelAccessor level, BlockPos start, Set<BlockPos> seen, int minX, int maxX, int minZ, int maxZ,
        Predicate<BlockPos> inBiome) {
        var cells = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        cells.add(start);
        seen.add(start);
        boolean whole = true;
        int surface = Integer.MIN_VALUE;
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            if (whole && (cell.getX() < minX + CONVERSION_MARGIN || cell.getX() > maxX - CONVERSION_MARGIN
                || cell.getZ() < minZ + CONVERSION_MARGIN || cell.getZ() > maxZ - CONVERSION_MARGIN
                || cells.size() > MAX_CELLS)) {
                whole = false;
            }
            // Finish visiting rejected water so later surface columns do not flood the same body again.
            for (var direction : Direction.values()) {
                var next = cell.relative(direction);
                if (cells.contains(next)) {
                    continue;
                }
                if (next.getX() < minX || next.getX() > maxX || next.getZ() < minZ || next.getZ() > maxZ) {
                    whole = false;
                    continue;
                }
                if (water(level.getBlockState(next))) {
                    cells.add(next);
                    seen.add(next);
                    queue.add(next);
                    continue;
                }
                if (direction == Direction.UP) {
                    surface = Math.max(surface, cell.getY());
                    if (whole && !inBiome.test(cell)) {
                        whole = false;
                    }
                }
            }
        }
        return whole && cells.size() <= MAX_CELLS ? new Body(cells, surface) : null;
    }

    private static boolean make(LevelAccessor level, Body body, RandomSource random, Predicate<ChunkPos> springChunk, boolean caldera) {
        int top = body.surface();
        // Columns of the pool, each with the cells of water it holds at or below the common surface.
        Map<Long, List<BlockPos>> columns = new HashMap<>();
        Set<BlockPos> sealed = new HashSet<>();
        for (var cell : body.cells()) {
            if (cell.getY() > top) {
                return false;
            }
            columns.computeIfAbsent(BlockPos.asLong(cell.getX(), 0, cell.getZ()), key -> new ArrayList<>()).add(cell);
        }
        Set<BlockPos> pool = new HashSet<>();
        for (var column : columns.values()) {
            int highest = column.stream().mapToInt(BlockPos::getY).max().orElseThrow();
            if (highest < top || column.size() > AlpinePool.MAX_DEPTH) {
                // A column whose water stands lower than the rest cannot be part of one flat pool: it is filled in to the surface instead.
                if (highest < top) {
                    sealed.addAll(column);
                    continue;
                }
                return false;
            }
            pool.addAll(column);
        }
        if (pool.isEmpty() || pool.size() > MAX_CELLS) {
            return false;
        }
        var rim = caldera ? new Block[] {Blocks.BASALT, Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.TUFF}
            : new Block[] {Blocks.YELLOW_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.ORANGE_TERRACOTTA};
        var floor = caldera ? Blocks.BLACKSTONE : Blocks.YELLOW_TERRACOTTA;
        // A vent in the wall at the surface, on solid ground, over a shaft that reaches bedrock, in a chunk with a spring.
        var candidates = new ArrayList<BlockPos>(pool.stream().filter(cell -> cell.getY() == top).toList());
        candidates.sort((a, b) -> Long.compare(a.asLong(), b.asLong()));
        Set<BlockPos> connected = new HashSet<>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(candidates.getFirst());
        connected.add(candidates.getFirst());
        while (!queue.isEmpty()) {
            var cell = queue.removeFirst();
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = cell.relative(side);
                if (pool.contains(next) && connected.add(next)) {
                    queue.add(next);
                }
            }
        }
        if (connected.size() != candidates.size()) {
            return false;
        }
        // A previously generated vent can be reused only if it faces this pool and is its sole controller.
        BlockPos existing = null;
        for (var cell : pool) {
            for (var side : Direction.values()) {
                if (side == Direction.UP) {
                    continue;
                }
                var next = cell.relative(side);
                if (pool.contains(next)) {
                    continue;
                }
                var state = level.getBlockState(next);
                if (!BathShape.spout(state)) {
                    continue;
                }
                if (cell.getY() != top || !side.getAxis().isHorizontal() || !state.is(HSBlocks.SPRING_VENT.get())
                    || !pool.contains(next.relative(state.getValue(BathSpoutBlock.FACING)))
                    || !springChunk.test(new ChunkPos(next)) || existing != null && !existing.equals(next)) {
                    return false;
                }
                existing = next;
            }
        }
        BlockPos vent = null;
        Direction towards = null;
        int bottom = 0;
        for (var cell : candidates) {
            if (existing != null) {
                break;
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = cell.relative(side);
                if (pool.contains(next) || sealed.contains(next) || !springChunk.test(new ChunkPos(next))) {
                    continue;
                }
                var state = level.getBlockState(next);
                boolean bank = SpringPool.ground(state) || state.isAir() && SpringPool.ground(level.getBlockState(next.below()));
                if (!bank || !level.getBlockState(next.above()).isAir()) {
                    continue;
                }
                var depth = SpringColumn.bottom(level, next);
                if (depth.isEmpty()) {
                    continue;
                }
                vent = next;
                towards = side.getOpposite();
                bottom = depth.getAsInt();
                break;
            }
            if (vent != null) {
                break;
            }
        }
        if (vent == null && existing == null) {
            return false;
        }
        // Dig out the water, fill in the columns that stood low, and line the pool: walls all round, a floor under every column.
        for (var cell : sealed) {
            level.setBlock(cell, rim[random.nextInt(rim.length)].defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (var cell : sealed) {
            var column = cell;
            for (int y = cell.getY() + 1; y <= top; y++) {
                var up = column.atY(y);
                if (!pool.contains(up) && !sealed.contains(up) && !level.getBlockState(up).canOcclude()) {
                    level.setBlock(up, rim[random.nextInt(rim.length)].defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        // Sand above a submerged shelf would fall into the empty basin once the water is removed.
        // Give it a permanent base while retaining the contour of the shoreline.
        for (var cell : pool) {
            var above = cell.above();
            var state = level.getBlockState(above);
            if (!pool.contains(above) && state.getBlock() instanceof FallingBlock
                && (state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL))) {
                level.setBlock(above, rim[random.nextInt(rim.length)].defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        for (var cell : pool) {
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (var cell : pool) {
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = cell.relative(side);
                if (!pool.contains(next) && !lining(level.getBlockState(next))) {
                    level.setBlock(next, rim[random.nextInt(rim.length)].defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
            var below = cell.below();
            if (!pool.contains(below) && !lining(level.getBlockState(below))) {
                level.setBlock(below, floor.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        if (vent != null) {
            level.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, towards), Block.UPDATE_CLIENTS);
            SpringColumn.fill(level, vent, bottom);
        }
        BasinPlan.of(pool, top, floor).keep(level, vent != null ? vent : existing);
        scatter(level, pool, top, random, caldera);
        return true;
    }

    /** Generated lining must stay in place even if a datapack includes falling blocks in bath_walls. */
    private static boolean lining(BlockState state) {
        return state.is(HSBlocks.HOT_STREAM.get()) || BathShape.wall(state) && !(state.getBlock() instanceof FallingBlock);
    }

    /** Yunohana on the yellow ground round the pool, with clusters on some of it, as a sulfur spring leaves. */
    private static void scatter(LevelAccessor level, Set<BlockPos> pool, int top, RandomSource random, boolean caldera) {
        Set<BlockPos> done = new HashSet<>();
        // The rim stays terracotta: the pool's walls must be made of something a bath accepts, which yunohana is not.
        Set<Long> lined = new HashSet<>();
        for (var cell : pool) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    lined.add(BlockPos.asLong(cell.getX() + dx, 0, cell.getZ() + dz));
                }
            }
        }
        for (var cell : pool) {
            if (cell.getY() != top) {
                continue;
            }
            for (int dx = -DEPOSIT_REACH; dx <= DEPOSIT_REACH; dx++) {
                for (int dz = -DEPOSIT_REACH; dz <= DEPOSIT_REACH; dz++) {
                    var column = cell.offset(dx, 0, dz);
                    var key = new BlockPos(column.getX(), 0, column.getZ());
                    if (!done.add(key) || lined.contains(key.asLong())) {
                        continue;
                    }
                    int distance = Math.max(Math.abs(dx), Math.abs(dz));
                    if (random.nextFloat() >= (distance <= 2 ? .3f : .15f)) {
                        continue;
                    }
                    int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ()) - 1;
                    var ground = new BlockPos(column.getX(), y, column.getZ());
                    var state = level.getBlockState(ground);
                    if (pool.contains(ground) || Math.abs(y - top) > 2 || !(caldera ? SpringPool.ground(state) : state.is(net.minecraft.tags.BlockTags.TERRACOTTA))
                        || !level.getBlockState(ground.above()).isAir()) {
                        continue;
                    }
                    YunohanaDeposits.deposit(level, ground, random, CloudyMineral.SULFUR);
                }
            }
        }
    }
}
