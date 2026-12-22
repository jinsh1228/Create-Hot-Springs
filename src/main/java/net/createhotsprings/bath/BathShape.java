package net.createhotsprings.bath;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Map;
import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.server.level.ServerLevel;
import net.createhotsprings.worldgen.AlpinePool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;

/**
 * The inside of a bath as its spout finds it: the open cells level with the spout, walled in by bath walls, down to a floor of bath walls or drains. Constructed baths have a uniform depth; natural pools may have terraces. The water stands in these cells; no fluid block is placed in the world.
 */
public record BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains, Map<Long, Integer> columnDepths, boolean hinoki, boolean muddy, AABB bounds, List<Integer> layerAreas, int capacity) {
    public static final TagKey<Block> WALLS = TagKey.create(Registries.BLOCK, CreateHotSprings.id("bath_walls"));
    public static final TagKey<Block> HINOKI_WALLS = TagKey.create(Registries.BLOCK, CreateHotSprings.id("hinoki_walls"));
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

    public BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains) {
        this(problem, at, columns, depth, drains, Map.of(), false);
    }

    public BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains, Map<Long, Integer> columnDepths) {
        this(problem, at, columns, depth, drains, columnDepths, false);
    }

    public BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains,
            Map<Long, Integer> columnDepths, boolean hinoki) {
        this(problem, at, columns, depth, drains, columnDepths, hinoki, false, null, null, 0);
    }

    public BathShape {
        columns = List.copyOf(columns);
        drains = List.copyOf(drains);
        // The boxed Long hash (x XOR z) clusters almost all nearby lake columns.
        columnDepths = columnDepths.isEmpty() ? Map.of()
            : it.unimi.dsi.fastutil.longs.Long2IntMaps.unmodifiable(new Long2IntOpenHashMap(columnDepths));
        bounds = measure(at, columns, depth);
        layerAreas = measureLayers(columns, depth, columnDepths);
        capacity = 0;
        if (problem == Problem.WHOLE) {
            for (int layer = 1; layer <= depth; layer++) {
                capacity += layerAreas.get(layer) * MILLIBUCKETS_PER_CELL;
            }
        }
    }

    public boolean whole() {
        return problem == Problem.WHOLE;
    }

    /** The y of the lowest water cells; the floor is the layer below. */
    public int bottomY() {
        return columns.isEmpty() ? 0 : columns.getFirst().getY() - depth + 1;
    }

    /** The depth at a horizontal coordinate, or zero outside the bath. */
    public int depthAt(int x, int z) {
        if (!columnDepths.isEmpty()) {
            return columnDepths.getOrDefault(columnKey(x, z), 0);
        }
        return contains(x, z) ? depth : 0;
    }

    public int depthAt(BlockPos column) {
        return depthAt(column.getX(), column.getZ());
    }

    /** Lowest water-cell Y at this column. Outside the bath, returns the full surface height. */
    public int bottomY(int x, int z) {
        return columns.isEmpty() ? 0 : columns.getFirst().getY() + 1 - depthAt(x, z);
    }

    public int bottomY(BlockPos column) {
        return bottomY(column.getX(), column.getZ());
    }

    /** The height of the water surface for {@code amount} millibuckets. */
    public double surface(int amount) {
        if (!whole() || amount <= 0) {
            return bottomY();
        }
        if (columnDepths.isEmpty()) {
            return bottomY() + depth * Math.min(1.0, amount / (double) capacity());
        }
        int remaining = amount;
        for (int layer = depth; layer >= 1; layer--) {
            int volume = layerAreas.get(layer) * MILLIBUCKETS_PER_CELL;
            if (remaining <= volume) {
                return bottomY() + depth - layer + remaining / (double) volume;
            }
            remaining -= volume;
        }
        return bottomY() + depth;
    }

    /** Millibuckets held strictly below a horizontal plane, including partial cells. */
    public int amountAtSurface(double surface) {
        if (!whole()) {
            return 0;
        }
        double volume = 0;
        for (int layer = depth; layer >= 1; layer--) {
            double height = Math.clamp(surface - (bottomY() + depth - layer), 0, 1);
            volume += layerAreas.get(layer) * height * MILLIBUCKETS_PER_CELL;
        }
        return (int) Math.round(volume);
    }

    private static List<Integer> measureLayers(List<BlockPos> columns, int depth, Map<Long, Integer> columnDepths) {
        int[] areas = new int[depth + 1];
        if (columnDepths.isEmpty()) {
            areas[depth] = columns.size();
        } else {
            for (int localDepth : columnDepths.values()) {
                areas[localDepth]++;
            }
        }
        for (int layer = depth - 1; layer >= 1; layer--) {
            areas[layer] += areas[layer + 1];
        }
        return java.util.Arrays.stream(areas).boxed().toList();
    }

    public boolean contains(int x, int z) {
        if (!columnDepths.isEmpty()) {
            return columnDepths.containsKey(columnKey(x, z));
        }
        for (var column : columns) {
            if (column.getX() == x && column.getZ() == z) {
                return true;
            }
        }
        return false;
    }

    public boolean containsWater(int x, double y, int z, double surface) {
        int bottom = bottomY(x, z);
        return contains(x, z) && surface > bottom && y >= bottom - 0.01 && y < surface;
    }

    /** The space the water may fill, and a little above it, where bathers are looked for. */
    private static AABB measure(BlockPos at, List<BlockPos> columns, int depth) {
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
        return new AABB(minX, top - depth + 1, minZ, maxX + 1, top + 2, maxZ + 1);
    }

    /** Whether a block may stand around or under the water. The spout and drains are bath walls too. */
    public static boolean wall(BlockState state) {
        return state.is(WALLS) || state.is(HSBlocks.SLUICE_GATE.get()) || spout(state) || bathFitting(state);
    }

    /** Natural shorelines may contain settled sand or gravel. A falling stack must have a solid base. */
    private static boolean wall(BlockGetter level, BlockPos pos, BlockState state, boolean natural) {
        // A hot river leaves a natural pool over its lip. The running water stands as high as the pool's.
        if (natural && state.is(HSBlocks.HOT_STREAM.get())) {
            return true;
        }
        if (natural && (sculk(state) || state.is(Tags.Blocks.ORES) || state.is(Blocks.MOSS_BLOCK))) {
            return true;
        }
        if (!natural || !(state.getBlock() instanceof FallingBlock)) {
            return wall(state);
        }
        if (!wall(state) && !state.is(BlockTags.SAND) && !state.is(Blocks.GRAVEL)) {
            return false;
        }
        for (var below = pos.below(); below.getY() >= level.getMinBuildHeight(); below = below.below()) {
            var support = level.getBlockState(below);
            if (FallingBlock.isFree(support) || !support.blocksMotion()) {
                return false;
            }
            if (!(support.getBlock() instanceof FallingBlock)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the block at {@code pos} holds the water of a natural pool. */
    static boolean naturalWall(BlockGetter level, BlockPos pos) {
        return wall(level, pos, level.getBlockState(pos), true);
    }

    /** The solid growth of the deep dark. It takes over the rock of a pool without letting the water out. */
    static boolean sculk(BlockState state) {
        return state.is(Blocks.SCULK) || state.is(Blocks.SCULK_CATALYST) || state.is(Blocks.SCULK_SENSOR) || state.is(Blocks.SCULK_SHRIEKER);
    }

    /** A functional part of a constructed bath's lining. */
    private static boolean bathFitting(BlockState state) {
        return state.is(HSBlocks.BATH_SPOUT.get())
            || state.is(HSBlocks.VIBRA.get()) || state.is(HSBlocks.BATH_DRAIN.get()) || state.is(HSBlocks.SLUICE_GATE.get())
            || state.is(HSBlocks.JET_NOZZLE.get()) || state.is(HSBlocks.BATH_ELECTRODE.get());
    }

    /** A bath spout, or a natural pool's spring vent, which is one too. */
    public static boolean spout(BlockState state) {
        return state.getBlock() instanceof BathSpoutBlock;
    }

    /** Finds the inside of the bath in front of the spout at {@code spout} facing {@code facing}. */
    public static BathShape find(BlockGetter level, BlockPos spout, Direction facing) {
        var state = level.getBlockState(spout);
        if (state.is(HSBlocks.POOL_INLET.get())) {
            return depression(level, spout);
        }
        if (state.is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
            return net.createhotsprings.river.RiverPool.survey(level, spout, net.createhotsprings.river.RiverPool.UNKNOWN_LEVEL).shape();
        }
        return survey(level, spout, spout.relative(facing), false);
    }

    /** A waterfall needs no constructed spout. The impact cell itself is part of the water. */
    public static BathShape depression(BlockGetter level, BlockPos cell) {
        return survey(level, cell, cell, true);
    }

    private static BathShape survey(BlockGetter level, BlockPos spout, BlockPos start, boolean catchment) {
        if (!loaded(level, spout) || !loaded(level, start)) {
            return NONE;
        }
        boolean natural = !catchment && level.getBlockState(spout).is(HSBlocks.SPRING_VENT.get());
        if (!catchment && !open(level.getBlockState(start), natural)) {
            return failed(Problem.NO_ROOM, start);
        }
        boolean hasWood = false;
        boolean hinoki = !natural && !catchment && level.getBlockState(spout).is(HSBlocks.BATH_SPOUT.get());
        boolean muddy = hinoki;
        int maxSize = natural ? AlpinePool.MAX_WIDTH : MAX_SIZE;
        int limit = maxSize * maxSize;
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
                if (!loaded(level, next)) {
                    return NONE;
                }
                var state = level.getBlockState(next);
                if (open(state, natural)) {
                    seen.add(next);
                    queue.add(next);
                } else if (spout(state) && !next.equals(spout)) {
                    return failed(Problem.SECOND_SPOUT, next);
                } else if (!wall(level, next, state, natural)) {
                    return failed(Problem.OPEN, next);
                } else if (hinoki && state.is(HINOKI_WALLS)) {
                    hasWood = true;
                } else if (hinoki && !bathFitting(state)) {
                    hinoki = false;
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
        if (maxX - minX + 1 > maxSize || maxZ - minZ + 1 > maxSize) {
            return failed(Problem.TOO_LARGE, start);
        }
        if (!catchment && (maxX - minX + 1 < MIN_SIZE || maxZ - minZ + 1 < MIN_SIZE)) {
            return failed(Problem.TOO_SMALL, start);
        }

        int depth;
        var below = level.getBlockState(start.below());
        if (natural) {
            depth = 0;
        } else if (wall(below)) {
            depth = 1;
        } else if (open(below, natural) && wall(level.getBlockState(start.below(2)))) {
            depth = 2;
        } else {
            return failed(Problem.FLOOR, below.isAir() ? start.below(2) : start.below());
        }

        var depths = new Long2IntOpenHashMap(columns.size());
        int maxDepth = depth;
        for (var column : columns) {
            int localDepth = depth;
            if (natural) {
                localDepth = 1;
                while (localDepth <= AlpinePool.MAX_DEPTH && open(level.getBlockState(column.below(localDepth)), true)) {
                    localDepth++;
                }
                if (localDepth > AlpinePool.MAX_DEPTH) {
                    return failed(Problem.FLOOR, column.below(AlpinePool.MAX_DEPTH));
                }
            }
            depths.put(columnKey(column.getX(), column.getZ()), localDepth);
            maxDepth = Math.max(maxDepth, localDepth);
        }
        var drains = new ArrayList<BlockPos>();
        for (var column : columns) {
            int localDepth = depths.get(columnKey(column.getX(), column.getZ()));
            for (int down = 1; down < localDepth; down++) {
                var cell = column.below(down);
                if (!open(level.getBlockState(cell), natural)) {
                    return failed(Problem.FLOOR, cell);
                }
                for (var direction : Direction.Plane.HORIZONTAL) {
                    var next = cell.relative(direction);
                    if (depths.getOrDefault(columnKey(next.getX(), next.getZ()), 0) > down) {
                        continue;
                    }
                    var state = level.getBlockState(next);
                    if (spout(state)) {
                        return failed(Problem.SECOND_SPOUT, next);
                    }
                    if (!wall(level, next, state, natural)) {
                        return failed(Problem.OPEN, next);
                    }
                    if (hinoki && state.is(HINOKI_WALLS)) {
                        hasWood = true;
                    } else if (hinoki && !bathFitting(state)) {
                        hinoki = false;
                    }
                }
            }
            var floor = column.below(localDepth);
            var state = level.getBlockState(floor);
            muddy &= state.is(Blocks.MUD);
            if (spout(state)) {
                return failed(Problem.SECOND_SPOUT, floor);
            }
            if (!wall(level, floor, state, natural)) {
                return failed(Problem.FLOOR, floor);
            }
            if (hinoki && state.is(HINOKI_WALLS)) {
                hasWood = true;
            } else if (hinoki && !bathFitting(state)) {
                hinoki = false;
            }
            if (state.is(HSBlocks.BATH_DRAIN.get())) {
                drains.add(floor);
            }
        }
        int deepest = maxDepth;
        boolean uniform = depths.values().stream().allMatch(localDepth -> localDepth == deepest);
        return new BathShape(Problem.WHOLE, spout, columns, maxDepth, drains, uniform ? Map.of() : depths, hinoki && hasWood, muddy, null, null, 0);
    }

    private static boolean open(BlockState state, boolean natural) {
        // Snow settles on the floor of an empty bath in the open. The first warm water melts it.
        if (state.isAir() || state.is(Blocks.SNOW) || state.is(HSBlocks.HERB_BAG.get())) {
            return true;
        }
        if (!natural || state.hasBlockEntity()) {
            return false;
        }
        // Submerged vegetation is part of the water volume, never a substitute for a sealed lake bed.
        var block = state.getBlock();
        // A cascade that runs into the pool joins it. Standing water is another body of water.
        return block == net.minecraft.world.level.block.Blocks.WATER && !state.getFluidState().isSource()
            || block == net.minecraft.world.level.block.Blocks.VINE
            || block == net.minecraft.world.level.block.Blocks.GLOW_LICHEN
            || block == net.minecraft.world.level.block.Blocks.SCULK_VEIN
            || block instanceof net.minecraft.world.level.block.BushBlock
            || block instanceof net.minecraft.world.level.block.GrowingPlantBlock
            || block == net.minecraft.world.level.block.Blocks.HANGING_ROOTS
            || block == net.minecraft.world.level.block.Blocks.POINTED_DRIPSTONE;
    }

    static boolean loaded(BlockGetter level, BlockPos pos) {
        return !(level instanceof ServerLevel reader) || reader.hasChunkAt(pos);
    }

    /** Verify all participating chunks, including the rim, before a controller ticks or accesses its drains. */
    public boolean loaded(BlockGetter level) {
        if (!whole()) {
            return true;
        }
        var bounds = bounds();
        int minX = ((int) bounds.minX - 1) >> 4;
        int maxX = (int) bounds.maxX >> 4;
        int minZ = ((int) bounds.minZ - 1) >> 4;
        int maxZ = (int) bounds.maxZ >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!loaded(level, new BlockPos(x << 4, bottomY(), z << 4))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static BathShape failed(Problem problem, BlockPos at) {
        return new BathShape(problem, at, List.of(), 0, List.of());
    }

    public static long columnKey(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putInt("problem", problem.ordinal());
        tag.putLong("at", at.asLong());
        tag.putInt("depth", depth);
        if (muddy) tag.putBoolean("muddy", true);
        if (hinoki) {
            tag.putBoolean("hinoki", true);
        }
        tag.put("columns", new LongArrayTag(columns.stream().mapToLong(BlockPos::asLong).toArray()));
        if (!columnDepths.isEmpty()) {
            tag.putIntArray("column_depths", columns.stream().mapToInt(this::depthAt).toArray());
        }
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
        var depths = new Long2IntOpenHashMap(columns.size());
        int[] savedDepths = tag.getIntArray("column_depths");
        if (savedDepths.length == columns.size()) {
            for (int i = 0; i < savedDepths.length; i++) {
                var column = columns.get(i);
                depths.put(columnKey(column.getX(), column.getZ()), savedDepths[i]);
            }
        }
        return new BathShape(problems[Math.floorMod(tag.getInt("problem"), problems.length)], BlockPos.of(tag.getLong("at")), columns,
            tag.getInt("depth"), drains, depths, tag.getBoolean("hinoki"), tag.getBoolean("muddy"), null, null, 0);
    }
}
