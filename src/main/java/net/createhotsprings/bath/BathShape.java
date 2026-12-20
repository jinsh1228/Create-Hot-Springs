package net.createhotsprings.bath;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The inside of a bath as its spout finds it: the open cells level with the spout, walled in by bath walls, all of one depth (one or two
 * blocks) down to a floor of bath walls or drains. The water stands in these cells; no fluid block is placed in the world.
 */
public record BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains) {
    public static final TagKey<Block> WALLS = TagKey.create(Registries.BLOCK, CreateHotSprings.id("bath_walls"));
    public static final int MIN_SIZE = 2;
    public static final int MAX_SIZE = 16;
    public static final int MAX_DEPTH = 2;
    public static final int MILLIBUCKETS_PER_CELL = 1000;

    public enum Problem {
        WHOLE("whole"),
        NO_ROOM("no_room"),
        OPEN("open"),
        FLOOR("floor"),
        TOO_SMALL("too_small"),
        TOO_LARGE("too_large"),
        SECOND_SPOUT("second_spout");

        private final String id;

        Problem(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    public static final BathShape NONE = new BathShape(Problem.NO_ROOM, BlockPos.ZERO, List.of(), 0, List.of());

    public BathShape {
        columns = List.copyOf(columns);
        drains = List.copyOf(drains);
    }

    public boolean whole() {
        return problem == Problem.WHOLE;
    }

    /** Millibuckets the bath holds when full. */
    public int capacity() {
        return whole() ? columns.size() * depth * MILLIBUCKETS_PER_CELL : 0;
    }

    /** The y of the lowest water cells; the floor is the layer below. */
    public int bottomY() {
        return columns.isEmpty() ? 0 : columns.getFirst().getY() - depth + 1;
    }

    /** The height of the water surface for {@code amount} millibuckets. */
    public double surface(int amount) {
        int capacity = capacity();
        return bottomY() + (capacity <= 0 ? 0 : depth * Math.min(1.0, amount / (double) capacity));
    }

    public boolean contains(int x, int z) {
        for (var column : columns) {
            if (column.getX() == x && column.getZ() == z) {
                return true;
            }
        }
        return false;
    }

    /** The space the water may fill, and a little above it, where bathers are looked for. */
    public AABB bounds() {
        if (columns.isEmpty()) {
            return new AABB(at);
        }
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (var column : columns) {
            minX = Math.min(minX, column.getX());
            minZ = Math.min(minZ, column.getZ());
            maxX = Math.max(maxX, column.getX());
            maxZ = Math.max(maxZ, column.getZ());
        }
        int top = columns.getFirst().getY();
        return new AABB(minX, bottomY(), minZ, maxX + 1, top + 2, maxZ + 1);
    }

    /** Whether a block may stand around or under the water. The spout and drains are bath walls too. */
    public static boolean wall(BlockState state) {
        return state.is(WALLS) || state.is(HSBlocks.SLUICE_GATE.get()) || spout(state) || state.is(HSBlocks.BATH_DRAIN.get());
    }

    /** A bath spout, or a natural pool's spring vent, which is one too. */
    public static boolean spout(BlockState state) {
        return state.getBlock() instanceof BathSpoutBlock;
    }

    /** Finds the inside of the bath in front of the spout at {@code spout} facing {@code facing}. */
    public static BathShape find(BlockGetter level, BlockPos spout, Direction facing) {
        if (level.getBlockState(spout).is(HSBlocks.POOL_INLET.get())) {
            return depression(level, spout);
        }
        return survey(level, spout, spout.relative(facing), false);
    }

    /** A waterfall needs no constructed spout. The impact cell itself is part of the water. */
    public static BathShape depression(BlockGetter level, BlockPos cell) {
        return survey(level, cell, cell, true);
    }

    private static BathShape survey(BlockGetter level, BlockPos spout, BlockPos start, boolean catchment) {
        if (!catchment && !level.getBlockState(start).isAir()) {
            return failed(Problem.NO_ROOM, start);
        }
        int limit = MAX_SIZE * MAX_SIZE;
        var columns = new ArrayList<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            columns.add(cell);
            if (columns.size() > limit) {
                return failed(Problem.TOO_LARGE, cell);
            }
            for (var direction : Direction.Plane.HORIZONTAL) {
                var next = cell.relative(direction);
                if (seen.contains(next)) {
                    continue;
                }
                var state = level.getBlockState(next);
                if (state.isAir()) {
                    seen.add(next);
                    queue.add(next);
                } else if (spout(state) && !next.equals(spout)) {
                    return failed(Problem.SECOND_SPOUT, next);
                } else if (!wall(state)) {
                    return failed(Problem.OPEN, next);
                }
            }
        }
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (var column : columns) {
            minX = Math.min(minX, column.getX());
            minZ = Math.min(minZ, column.getZ());
            maxX = Math.max(maxX, column.getX());
            maxZ = Math.max(maxZ, column.getZ());
        }
        if (maxX - minX + 1 > MAX_SIZE || maxZ - minZ + 1 > MAX_SIZE) {
            return failed(Problem.TOO_LARGE, start);
        }
        if (!catchment && (maxX - minX + 1 < MIN_SIZE || maxZ - minZ + 1 < MIN_SIZE)) {
            return failed(Problem.TOO_SMALL, start);
        }

        int depth;
        var below = level.getBlockState(start.below());
        if (wall(below)) {
            depth = 1;
        } else if (below.isAir() && wall(level.getBlockState(start.below(2)))) {
            depth = 2;
        } else {
            return failed(Problem.FLOOR, below.isAir() ? start.below(2) : start.below());
        }

        Set<Long> inside = new HashSet<>();
        for (var column : columns) {
            inside.add(columnKey(column.getX(), column.getZ()));
        }
        var drains = new ArrayList<BlockPos>();
        for (var column : columns) {
            for (int down = 1; down < depth; down++) {
                var cell = column.below(down);
                if (!level.getBlockState(cell).isAir()) {
                    return failed(Problem.FLOOR, cell);
                }
                for (var direction : Direction.Plane.HORIZONTAL) {
                    var next = cell.relative(direction);
                    if (inside.contains(columnKey(next.getX(), next.getZ()))) {
                        continue;
                    }
                    var state = level.getBlockState(next);
                    if (spout(state)) {
                        return failed(Problem.SECOND_SPOUT, next);
                    }
                    if (!wall(state)) {
                        return failed(Problem.OPEN, next);
                    }
                }
            }
            var floor = column.below(depth);
            var state = level.getBlockState(floor);
            if (spout(state)) {
                return failed(Problem.SECOND_SPOUT, floor);
            }
            if (!wall(state)) {
                return failed(Problem.FLOOR, floor);
            }
            if (state.is(HSBlocks.BATH_DRAIN.get())) {
                drains.add(floor);
            }
        }
        return new BathShape(Problem.WHOLE, spout, columns, depth, drains);
    }

    private static BathShape failed(Problem problem, BlockPos at) {
        return new BathShape(problem, at, List.of(), 0, List.of());
    }

    private static long columnKey(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putInt("problem", problem.ordinal());
        tag.putLong("at", at.asLong());
        tag.putInt("depth", depth);
        tag.put("columns", new LongArrayTag(columns.stream().mapToLong(BlockPos::asLong).toArray()));
        tag.put("drains", new LongArrayTag(drains.stream().mapToLong(BlockPos::asLong).toArray()));
        return tag;
    }

    public static BathShape load(CompoundTag tag) {
        if (!tag.contains("problem", Tag.TAG_INT)) {
            return NONE;
        }
        var problems = Problem.values();
        var columns = new ArrayList<BlockPos>();
        for (long packed : tag.getLongArray("columns")) {
            columns.add(BlockPos.of(packed));
        }
        var drains = new ArrayList<BlockPos>();
        for (long packed : tag.getLongArray("drains")) {
            drains.add(BlockPos.of(packed));
        }
        return new BathShape(problems[Math.floorMod(tag.getInt("problem"), problems.length)], BlockPos.of(tag.getLong("at")), columns,
            tag.getInt("depth"), drains);
    }
}
