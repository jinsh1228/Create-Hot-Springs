package net.createhotsprings.bath;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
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
public final class BathShape {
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
    /** Up to this many cells round the bath are kept as a table; anything wider (only damaged data) in a map. */
    private static final int MAX_TABLE = 1 << 16;

    private final Problem problem;
    private final BlockPos at;
    private final List<BlockPos> columns;
    private final int depth;
    private final List<BlockPos> drains;
    private final List<BlockPos> mouths;
    private final boolean uniform;
    private final boolean hinoki;
    private final boolean muddy;
    private final AABB bounds;
    /** How many columns are at least so deep, by depth. */
    private final int[] layerAreas;
    private final int capacity;
    /** One more than the depth of every column in the rectangle round the bath, by x and then z, and 0 beside the bath. */
    private final byte[] table;
    private final Long2IntOpenHashMap sparse;
    private final int minX;
    private final int minZ;
    private final int sizeX;
    private final int sizeZ;

    public BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains) {
        this(problem, at, columns, depth, drains, Map.of(), false, false);
    }

    public BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains, Map<Long, Integer> columnDepths) {
        this(problem, at, columns, depth, drains, columnDepths, false, false);
    }

    /** {@code columnDepths} is empty when every column is as deep as {@code depth}. */
    public BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains, Map<Long, Integer> columnDepths,
            boolean hinoki, boolean muddy) {
        this(problem, at, columns, depth, drains, columnDepths, hinoki, muddy, List.of());
    }

    public BathShape(Problem problem, BlockPos at, List<BlockPos> columns, int depth, List<BlockPos> drains, Map<Long, Integer> columnDepths,
            boolean hinoki, boolean muddy, List<BlockPos> mouths) {
        this.problem = problem;
        this.at = at;
        this.columns = List.copyOf(columns);
        this.depth = depth;
        this.drains = List.copyOf(drains);
        this.mouths = List.copyOf(mouths);
        this.uniform = columnDepths.isEmpty();
        this.hinoki = hinoki;
        this.muddy = muddy;
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (var column : this.columns) {
            x0 = Math.min(x0, column.getX());
            z0 = Math.min(z0, column.getZ());
            x1 = Math.max(x1, column.getX());
            z1 = Math.max(z1, column.getZ());
        }
        if (this.columns.isEmpty()) {
            bounds = new AABB(at);
            minX = 0;
            minZ = 0;
            sizeX = 0;
            sizeZ = 0;
            table = new byte[0];
            sparse = null;
        } else {
            // The space the water may fill, and a little above it, where bathers are looked for.
            int top = this.columns.getFirst().getY();
            bounds = new AABB(x0, top - depth + 1, z0, x1 + 1, top + 2, z1 + 1);
            minX = x0;
            minZ = z0;
            long wide = (long) x1 - x0 + 1;
            long deep = (long) z1 - z0 + 1;
            if (wide * deep <= MAX_TABLE && depth < Byte.MAX_VALUE) {
                sizeX = (int) wide;
                sizeZ = (int) deep;
                table = new byte[sizeX * sizeZ];
                sparse = null;
            } else {
                sizeX = 0;
                sizeZ = 0;
                table = new byte[0];
                sparse = new Long2IntOpenHashMap(this.columns.size());
            }
        }
        layerAreas = new int[depth + 1];
        for (var column : this.columns) {
            int local = uniform ? depth : columnDepths.getOrDefault(columnKey(column.getX(), column.getZ()), depth);
            layerAreas[local]++;
            if (sparse != null) {
                sparse.put(columnKey(column.getX(), column.getZ()), local + 1);
            } else {
                table[(column.getX() - minX) * sizeZ + column.getZ() - minZ] = (byte) (local + 1);
            }
        }
        for (int layer = depth - 1; layer >= 1; layer--) {
            layerAreas[layer] += layerAreas[layer + 1];
        }
        int held = 0;
        if (problem == Problem.WHOLE) {
            for (int layer = 1; layer <= depth; layer++) {
                held += layerAreas[layer] * MILLIBUCKETS_PER_CELL;
            }
        }
        capacity = held;
    }

    /** One more than the depth of a column of the bath, or 0 beside it. */
    private int look(int x, int z) {
        if (sparse != null) {
            return sparse.getOrDefault(columnKey(x, z), 0);
        }
        int dx = x - minX;
        int dz = z - minZ;
        return dx < 0 || dz < 0 || dx >= sizeX || dz >= sizeZ ? 0 : table[dx * sizeZ + dz];
    }

    public Problem problem() {
        return problem;
    }

    /** Where the problem is, or the spout. */
    public BlockPos at() {
        return at;
    }

    /** The cells at the top of the water, one for each column. */
    public List<BlockPos> columns() {
        return columns;
    }

    /** The depth of the deepest column. */
    public int depth() {
        return depth;
    }

    public List<BlockPos> drains() {
        return drains;
    }

    /** The side vents in the walls and the floor that open into the bath. */
    public List<BlockPos> mouths() {
        return mouths;
    }

    /** Whether every column is as deep as the others. */
    public boolean uniform() {
        return uniform;
    }

    public boolean hinoki() {
        return hinoki;
    }

    public boolean muddy() {
        return muddy;
    }

    public AABB bounds() {
        return bounds;
    }

    public int capacity() {
        return capacity;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof BathShape shape && problem == shape.problem && depth == shape.depth && uniform == shape.uniform
            && hinoki == shape.hinoki && muddy == shape.muddy && at.equals(shape.at) && Arrays.equals(table, shape.table)
            && Objects.equals(sparse, shape.sparse) && columns.equals(shape.columns) && drains.equals(shape.drains)
            && mouths.equals(shape.mouths);
    }

    @Override
    public int hashCode() {
        return Objects.hash(problem, at, columns, depth, drains, hinoki, muddy, mouths);
    }

    @Override
    public String toString() {
        return "BathShape[" + problem + " at " + at.toShortString() + ", " + columns.size() + " columns, depth " + depth + "]";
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
        return Math.max(0, look(x, z) - 1);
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
        if (uniform) {
            return bottomY() + depth * Math.min(1.0, amount / (double) capacity());
        }
        int remaining = amount;
        for (int layer = depth; layer >= 1; layer--) {
            int volume = layerAreas[layer] * MILLIBUCKETS_PER_CELL;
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
            volume += layerAreas[layer] * height * MILLIBUCKETS_PER_CELL;
        }
        return (int) Math.round(volume);
    }

    public boolean contains(int x, int z) {
        return look(x, z) != 0;
    }

    public boolean containsWater(int x, double y, int z, double surface) {
        int bottom = bottomY(x, z);
        return contains(x, z) && surface > bottom && y >= bottom - 0.01 && y < surface;
    }

    /** Whether a block may stand around or under the water. The spout and drains are bath walls too. */
    public static boolean wall(BlockState state) {
        return state.is(WALLS) || state.is(HSBlocks.SLUICE_GATE.get()) || spout(state) || bathFitting(state);
    }

    /** Natural shorelines may contain settled sand or gravel. A falling stack must have a solid base. */
    private static boolean settled(BlockGetter level, BlockPos pos) {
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
        int traits = traits(level.getBlockState(pos), true);
        // A hot river leaves a natural pool over its lip. The running water stands as high as the pool's.
        return (traits & WALL) != 0 || (traits & LOOSE) != 0 && settled(level, pos);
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
        return find(level, spout, facing, null);
    }

    /** The same; {@code known} itself is returned when nothing has changed since it was found, so that a look at a standing bath builds nothing. */
    public static BathShape find(BlockGetter level, BlockPos spout, Direction facing, BathShape known) {
        var state = level.getBlockState(spout);
        if (state.is(HSBlocks.POOL_INLET.get())) {
            return survey(level, spout, spout, true, known);
        }
        if (state.is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
            return net.createhotsprings.river.RiverPool.survey(level, spout, net.createhotsprings.river.RiverPool.UNKNOWN_LEVEL).shape();
        }
        return survey(level, spout, spout.relative(facing), false, known);
    }

    /** A waterfall needs no constructed spout. The impact cell itself is part of the water. */
    public static BathShape depression(BlockGetter level, BlockPos cell) {
        return survey(level, cell, cell, true, null);
    }

    private static final int OPEN = 1;
    private static final int SPOUT = 2;
    private static final int WALL = 4;
    /** Sand and gravel, which hold water in nature only on a solid base. */
    private static final int LOOSE = 8;
    private static final int WOOD = 16;
    private static final int FITTING = 32;
    private static final int MUD = 64;
    private static final int DRAIN = 128;
    /** A side vent, which has to open into the bath to count. */
    private static final int MOUTH = 256;

    /** What the survey asks about a block, whatever stands round it. */
    private static int traits(BlockState state, boolean natural) {
        int traits = open(state, natural) ? OPEN : 0;
        if (spout(state)) {
            traits |= SPOUT;
        }
        if (natural && (HotStreamBlock.river(state) || sculk(state) || state.is(Tags.Blocks.ORES) || state.is(Blocks.MOSS_BLOCK))) {
            traits |= WALL;
        } else if (!natural || !(state.getBlock() instanceof FallingBlock)) {
            traits |= wall(state) ? WALL : 0;
        } else if (wall(state) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)) {
            traits |= LOOSE;
        }
        if (state.is(HINOKI_WALLS)) {
            traits |= WOOD;
        }
        if (bathFitting(state)) {
            traits |= FITTING;
        }
        if (state.is(Blocks.MUD)) {
            traits |= MUD;
        }
        if (state.is(HSBlocks.BATH_DRAIN.get())) {
            traits |= DRAIN;
        }
        if (state.getBlock() instanceof SmallVentBlock) {
            traits |= MOUTH;
        }
        return traits;
    }

    /** Reads the blocks of one survey: neighbouring cells mostly lie in the same chunk and are mostly of the same few kinds. */
    private static final class Reader {
        private static final int KINDS = 16;
        private final BlockCache blocks;
        private final boolean natural;
        private final BlockState[] kinds = new BlockState[KINDS];
        private final int[] traits = new int[KINDS];

        private final boolean town;

        Reader(BlockGetter level, boolean natural, boolean town) {
            this.town = town;
            blocks = new BlockCache(level);
            this.natural = natural;
        }

        int at(int x, int y, int z) {
            var state = blocks.state(x, y, z);
            int slot = System.identityHashCode(state) >>> 3 & KINDS - 1;
            if (kinds[slot] != state) {
                kinds[slot] = state;
                traits[slot] = town && state.is(Blocks.RED_SAND) ? LOOSE : BathShape.traits(state, natural);
            }
            return traits[slot];
        }

        // Adjacent terraces can share a rim. Only the opening of another
        // natural vent, not its back, side or top, feeds this basin.
        boolean secondSpout(int found, int x, int y, int z, Direction towardPool) {
            if ((found & SPOUT) == 0) {
                return false;
            }
            var state = blocks.state(x, y, z);
            return !natural || !(state.getBlock() instanceof SpringVentBlock vent) || vent.mouth(state) == towardPool;
        }

        /** Notes a side vent that opens into the bath. Only from the cell before it, so once. */
        void mouth(int found, int x, int y, int z, Direction towardPool, List<BlockPos> mouths) {
            if ((found & MOUTH) != 0 && SmallVentBlock.opens(blocks.state(x, y, z), towardPool)) {
                mouths.add(new BlockPos(x, y, z));
            }
        }

        boolean wall(int found, int x, int y, int z) {
            return (found & WALL) != 0 || (found & LOOSE) != 0 && settled(blocks.level(), new BlockPos(x, y, z));
        }
    }

    /** The cells a survey has come to: a table round its start, and a set for a long gutter that leaves it. */
    private static final class Seen {
        private final int size;
        private final int x0;
        private final int z0;
        private final long[] bits;
        private LongOpenHashSet far;

        Seen(BlockPos start, int reach) {
            size = 2 * reach + 1;
            x0 = start.getX() - reach;
            z0 = start.getZ() - reach;
            bits = new long[(size * size + 63) / 64];
        }

        private int index(int x, int z) {
            int dx = x - x0;
            int dz = z - z0;
            return dx < 0 || dz < 0 || dx >= size || dz >= size ? -1 : dx * size + dz;
        }

        boolean has(int x, int z) {
            int index = index(x, z);
            return index < 0 ? far != null && far.contains(columnKey(x, z)) : (bits[index >> 6] >>> index & 1) != 0;
        }

        void add(int x, int z) {
            int index = index(x, z);
            if (index >= 0) {
                bits[index >> 6] |= 1L << index;
                return;
            }
            if (far == null) {
                far = new LongOpenHashSet();
            }
            far.add(columnKey(x, z));
        }
    }

    private static final Direction[] SIDES = { Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST };

    private static BathShape survey(BlockGetter level, BlockPos spout, BlockPos start, boolean catchment, BathShape known) {
        if (!loaded(level, spout) || !loaded(level, start)) {
            return NONE;
        }
        var spoutState = level.getBlockState(spout);
        boolean natural = !catchment && spoutState.getBlock() instanceof SpringVentBlock;
        boolean town = !natural && !catchment && level instanceof net.minecraft.world.level.Level
            && level.getBlockEntity(spout) instanceof BathSpoutBlockEntity bath && bath.townBath();
        var reader = new Reader(level, natural, town);
        int top = start.getY();
        if (!catchment && (reader.at(start.getX(), top, start.getZ()) & OPEN) == 0) {
            return failed(Problem.NO_ROOM, start);
        }
        boolean hasWood = false;
        boolean hinoki = !natural && !catchment && spoutState.is(HSBlocks.BATH_SPOUT.get());
        boolean muddy = hinoki;
        int maxSize = natural ? AlpinePool.MAX_WIDTH : MAX_SIZE;
        int limit = maxSize * maxSize;
        int expected = known == null ? 16 : known.columns.size() + 1;
        // The columns in the order they were found, which is the order they are looked at in.
        var xs = new IntArrayList(expected);
        var zs = new IntArrayList(expected);
        var seen = new Seen(start, maxSize);
        xs.add(start.getX());
        zs.add(start.getZ());
        seen.add(start.getX(), start.getZ());
        var mouths = new ArrayList<BlockPos>(0);
        for (int index = 0; index < xs.size(); index++) {
            int x = xs.getInt(index);
            int z = zs.getInt(index);
            if (index + 1 > limit) {
                return failed(Problem.TOO_LARGE, new BlockPos(x, top, z));
            }
            for (var direction : SIDES) {
                int nx = x + direction.getStepX();
                int nz = z + direction.getStepZ();
                if (seen.has(nx, nz)) {
                    continue;
                }
                if (!reader.blocks.loaded(nx, nz)) {
                    return NONE;
                }
                int found = reader.at(nx, top, nz);
                if ((found & OPEN) != 0) {
                    seen.add(nx, nz);
                    xs.add(nx);
                    zs.add(nz);
                } else if (reader.secondSpout(found, nx, top, nz, direction.getOpposite()) && !(nx == spout.getX() && top == spout.getY() && nz == spout.getZ())) {
                    return failed(Problem.SECOND_SPOUT, new BlockPos(nx, top, nz));
                } else if (!reader.wall(found, nx, top, nz)) {
                    return failed(Problem.OPEN, new BlockPos(nx, top, nz));
                } else {
                    reader.mouth(found, nx, top, nz, direction.getOpposite(), mouths);
                    if (hinoki && (found & WOOD) != 0) {
                        hasWood = true;
                    } else if (hinoki && (found & FITTING) == 0) {
                        hinoki = false;
                    }
                }
            }
        }
        int count = xs.size();
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (int index = 0; index < count; index++) {
            minX = Math.min(minX, xs.getInt(index));
            minZ = Math.min(minZ, zs.getInt(index));
            maxX = Math.max(maxX, xs.getInt(index));
            maxZ = Math.max(maxZ, zs.getInt(index));
        }
        if (maxX - minX + 1 > maxSize || maxZ - minZ + 1 > maxSize) {
            return failed(Problem.TOO_LARGE, start);
        }
        if (!natural && !catchment && (maxX - minX + 1 < MIN_SIZE || maxZ - minZ + 1 < MIN_SIZE)) {
            return failed(Problem.TOO_SMALL, start);
        }

        int depth;
        var below = level.getBlockState(start.below());
        if (natural) {
            depth = 0;
        } else if (reader.wall(reader.at(start.getX(), top - 1, start.getZ()), start.getX(), top - 1, start.getZ())) {
            depth = 1;
        } else if (open(below, natural) && reader.wall(reader.at(start.getX(), top - 2, start.getZ()), start.getX(), top - 2, start.getZ())) {
            depth = 2;
        } else {
            return failed(Problem.FLOOR, below.isAir() ? start.below(2) : start.below());
        }

        int sizeZ = maxZ - minZ + 1;
        // One more than the depth of each column, as in the shape's own table.
        var table = new byte[(maxX - minX + 1) * sizeZ];
        int maxDepth = depth;
        boolean uniform = true;
        int first = 0;
        for (int index = 0; index < count; index++) {
            int x = xs.getInt(index);
            int z = zs.getInt(index);
            int localDepth = depth;
            if (natural) {
                localDepth = 1;
                while (localDepth <= AlpinePool.MAX_DEPTH && (reader.at(x, top - localDepth, z) & OPEN) != 0) {
                    localDepth++;
                }
                if (localDepth > AlpinePool.MAX_DEPTH) {
                    return failed(Problem.FLOOR, new BlockPos(x, top - AlpinePool.MAX_DEPTH, z));
                }
            }
            table[(x - minX) * sizeZ + z - minZ] = (byte) (localDepth + 1);
            maxDepth = Math.max(maxDepth, localDepth);
            first = index == 0 ? localDepth : first;
            uniform &= localDepth == first;
        }
        var drains = new ArrayList<BlockPos>();
        for (int index = 0; index < count; index++) {
            int x = xs.getInt(index);
            int z = zs.getInt(index);
            int localDepth = table[(x - minX) * sizeZ + z - minZ] - 1;
            for (int down = 1; down < localDepth; down++) {
                int y = top - down;
                if ((reader.at(x, y, z) & OPEN) == 0) {
                    return failed(Problem.FLOOR, new BlockPos(x, y, z));
                }
                for (var direction : SIDES) {
                    int nx = x + direction.getStepX();
                    int nz = z + direction.getStepZ();
                    if (nx >= minX && nx <= maxX && nz >= minZ && nz <= maxZ && table[(nx - minX) * sizeZ + nz - minZ] - 1 > down) {
                        continue;
                    }
                    int found = reader.at(nx, y, nz);
                    if (reader.secondSpout(found, nx, y, nz, direction.getOpposite())) {
                        return failed(Problem.SECOND_SPOUT, new BlockPos(nx, y, nz));
                    }
                    if (!reader.wall(found, nx, y, nz)) {
                        return failed(Problem.OPEN, new BlockPos(nx, y, nz));
                    }
                    reader.mouth(found, nx, y, nz, direction.getOpposite(), mouths);
                    if (hinoki && (found & WOOD) != 0) {
                        hasWood = true;
                    } else if (hinoki && (found & FITTING) == 0) {
                        hinoki = false;
                    }
                }
            }
            int floor = top - localDepth;
            int found = reader.at(x, floor, z);
            muddy &= (found & MUD) != 0;
            if (reader.secondSpout(found, x, floor, z, Direction.UP) && !(x == spout.getX() && floor == spout.getY() && z == spout.getZ())) {
                return failed(Problem.SECOND_SPOUT, new BlockPos(x, floor, z));
            }
            if (!reader.wall(found, x, floor, z)) {
                return failed(Problem.FLOOR, new BlockPos(x, floor, z));
            }
            reader.mouth(found, x, floor, z, Direction.UP, mouths);
            if (hinoki && (found & WOOD) != 0) {
                hasWood = true;
            } else if (hinoki && (found & FITTING) == 0) {
                hinoki = false;
            }
            if ((found & DRAIN) != 0) {
                drains.add(new BlockPos(x, floor, z));
            }
        }
        boolean wooden = hinoki && hasWood;
        if (known != null && known.whole() && known.depth == maxDepth && known.uniform == uniform && known.hinoki == wooden && known.muddy == muddy
                && known.minX == minX && known.minZ == minZ && known.sizeZ == sizeZ && known.at.equals(spout) && known.columns.size() == count
                && known.drains.equals(drains) && known.mouths.equals(mouths) && Arrays.equals(known.table, table) && sameOrder(known.columns, xs, top, zs)) {
            return known;
        }
        var columns = new ArrayList<BlockPos>(count);
        var depths = uniform ? Map.<Long, Integer>of() : new Long2IntOpenHashMap(count);
        for (int index = 0; index < count; index++) {
            int x = xs.getInt(index);
            int z = zs.getInt(index);
            columns.add(new BlockPos(x, top, z));
            if (!uniform) {
                depths.put(columnKey(x, z), table[(x - minX) * sizeZ + z - minZ] - 1);
            }
        }
        return new BathShape(Problem.WHOLE, spout, columns, maxDepth, drains, depths, wooden, muddy, mouths);
    }

    private static boolean sameOrder(List<BlockPos> columns, IntArrayList xs, int y, IntArrayList zs) {
        for (int index = 0; index < columns.size(); index++) {
            var column = columns.get(index);
            if (column.getX() != xs.getInt(index) || column.getZ() != zs.getInt(index) || column.getY() != y) {
                return false;
            }
        }
        return true;
    }

    private static boolean open(BlockState state, boolean natural) {
        // Snow settles on the floor of an empty bath in the open. The first warm water melts it.
        if (state.isAir() || state.is(Blocks.SNOW) || state.is(HSBlocks.HERB_BAG.get())
                || state.getBlock() instanceof net.createhotsprings.block.TowelBlock) {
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
                if (level instanceof ServerLevel server && !server.hasChunk(x, z)) {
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
        if (!uniform) {
            tag.putIntArray("column_depths", columns.stream().mapToInt(this::depthAt).toArray());
        }
        tag.put("drains", new LongArrayTag(drains.stream().mapToLong(BlockPos::asLong).toArray()));
        if (!mouths.isEmpty()) {
            tag.put("mouths", new LongArrayTag(mouths.stream().mapToLong(BlockPos::asLong).toArray()));
        }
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
        var mouths = new ArrayList<BlockPos>();
        for (long packed : tag.getLongArray("mouths")) {
            mouths.add(BlockPos.of(packed));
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
            tag.getInt("depth"), drains, depths, tag.getBoolean("hinoki"), tag.getBoolean("muddy"), mouths);
    }
}
