package net.createhotsprings.river;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * The pool over hot gravel (川湯) as the blocks around it make it: the water at river level that is shut off from the river, and the gaps
 * through which river water still comes in. The water is ordinary water blocks, so whatever stops water dams a pool. A gap one block wide is
 * an inlet; a wider one leaves the pool part of the river.
 *
 * @param inlet how much river water comes in, in quarters of a block of opening (a sluice gate opens by quarters)
 * @param seeps the hot gravel blocks in the bed, whose water all rises into this pool
 * @param dry   cells below the river's level that are part of the pool but have no water in them yet
 * @param river whether the water over the gravel is not shut off but open to a river or lake
 */
public record RiverPool(BathShape shape, int inlet, List<BlockPos> seeps, List<BlockPos> dry, boolean river) {
    public static final int UNKNOWN_LEVEL = Integer.MIN_VALUE;
    /** The most blocks a pool may be long or wide, and the most surface it may have. */
    public static final int MAX_WIDTH = 32;
    public static final int MAX_COLUMNS = 512;
    public static final int MAX_DEPTH = 8;
    /** Water that goes on for more than this many blocks beyond a gap is a river or a lake, not a corner of the pool. */
    private static final int RIVER_CELLS = 512;
    /** Quarters of a block of opening in a gap one block wide and deep. */
    public static final int OPEN_CELL = 4;
    /** Blocks around a hole looked over for the river that sets the water level in it. */
    public static final int RIVER_RANGE = 12;

    private static final Direction[] SPREAD = { Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN, Direction.UP };

    static RiverPool none(BathShape.Problem problem, BlockPos at, boolean river) {
        return new RiverPool(new BathShape(problem, at, List.of(), 0, List.of()), 0, List.of(), List.of(), river);
    }

    /** Water, air and anything water washes away. Ice over the river counts as the water it froze from. */
    public static boolean open(BlockState state) {
        if (state.getFluidState().is(Fluids.WATER) || state.getFluidState().is(Fluids.FLOWING_WATER) || state.is(Blocks.ICE)) {
            return true;
        }
        return state.getFluidState().isEmpty() && !state.blocksMotion()
            && !(state.getBlock() instanceof DoorBlock) && !(state.getBlock() instanceof SignBlock) && !state.is(HSBlocks.SLUICE_GATE.get())
            && !state.is(Blocks.LADDER) && !state.is(Blocks.SUGAR_CANE);
    }

    static boolean wet(BlockState state) {
        return state.getFluidState().is(Fluids.WATER) || state.is(Blocks.ICE);
    }

    /**
     * The y of the river's top water block near {@code pos}, or {@link #UNKNOWN_LEVEL} when no water within {@link #RIVER_RANGE} blocks
     * stands as high as {@code pos}: ground water rises in a hole as high as the river beside it.
     */
    public static int riverLevel(BlockGetter level, BlockPos pos) {
        var cursor = new BlockPos.MutableBlockPos();
        for (int ring = 0; ring <= RIVER_RANGE; ring++) {
            int best = UNKNOWN_LEVEL;
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    cursor.set(pos.getX() + dx, pos.getY(), pos.getZ() + dz);
                    if (!loaded(level, cursor)) {
                        continue;
                    }
                    int y = pos.getY();
                    while (y < pos.getY() + MAX_DEPTH && wet(level.getBlockState(cursor.setY(y)))) {
                        y++;
                    }
                    if (y > pos.getY()) {
                        best = Math.max(best, y - 1);
                    }
                }
            }
            if (best != UNKNOWN_LEVEL) {
                return best;
            }
        }
        return UNKNOWN_LEVEL;
    }

    /**
     * Finds the pool over the hot gravel at {@code seep}. {@code riverLevel} is the y water rises to there; when it is not known, the water
     * already standing over the gravel tells.
     */
    public static RiverPool survey(BlockGetter level, BlockPos seep, int riverLevel) {
        var above = seep.above();
        if (!loaded(level, above)) {
            return none(BathShape.Problem.NO_ROOM, above, false);
        }
        if (!open(level.getBlockState(above))) {
            return none(BathShape.Problem.NO_ROOM, above, false);
        }
        int top = above.getY();
        // As high as water stands, and up to the river's level where the hole is still dry. The level kept from when the hole was dug says
        // nothing of water that has risen over it since.
        while (top < seep.getY() + MAX_DEPTH && (wet(level.getBlockState(above.atY(top + 1)))
                || riverLevel != UNKNOWN_LEVEL && top < riverLevel && open(level.getBlockState(above.atY(top + 1))))) {
            top++;
        }
        RiverPool result = null;
        for (int y = top; y > seep.getY(); y--) {
            var found = new Survey(level, above.atY(y)).run(seep, false);
            if (found.river()) {
                // A hole one block wide beside the river is a pool of its own, with the river coming in at its mouth.
                var hole = new Survey(level, above.atY(y));
                if (hole.passage(hole.start)) {
                    var narrow = hole.run(seep, true);
                    // With the river at both ends it is no hole but a way the river runs through.
                    if (hole.mouths <= 1) {
                        found = narrow;
                    }
                }
            }
            if (found.shape().whole() || found.river()) {
                return found;
            }
            if (result == null) {
                result = found;
            }
            // Ground lower than the river lets the water out at the top; it may still stand deeper in the hole.
            if (wet(level.getBlockState(above.atY(y)))) {
                break;
            }
        }
        return result;
    }

    private static boolean loaded(BlockGetter level, BlockPos pos) {
        return !(level instanceof ServerLevel server) || server.hasChunkAt(pos);
    }

    /** The hot gravel block that keeps the water of the pool {@code cell} lies in, looked for among the blocks of the chunks round it. */
    public static Optional<BathSpoutBlockEntity> at(Level level, BlockPos cell) {
        int reach = (MAX_WIDTH + 15) / 16;
        for (int x = (cell.getX() >> 4) - reach; x <= (cell.getX() >> 4) + reach; x++) {
            for (int z = (cell.getZ() >> 4) - reach; z <= (cell.getZ() >> 4) + reach; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof BathSpoutBlockEntity pool && pool.riverbed() && holds(pool.shape(), cell)) {
                        return Optional.of(pool);
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static boolean holds(BathShape shape, BlockPos cell) {
        return shape.whole() && shape.contains(cell.getX(), cell.getZ()) && cell.getY() >= shape.bottomY(cell)
            && cell.getY() <= shape.columns().getFirst().getY();
    }

    /** How warm the river is just over hot gravel that is open to it: the rising water is soon lost in the current. */
    public static double plume(double spring, double river, double distance) {
        return river + (spring - river) * 0.45 * Math.max(0, 1 - distance / PLUME_RANGE);
    }

    /** Blocks from hot gravel within which the river still feels warm. */
    public static final int PLUME_RANGE = 4;

    /** One look at the blocks round a hole, with the water standing at the height of {@code start}. */
    private static final class Survey {
        private enum Beyond { POCKET, RIVER, LEAK, UNLOADED }

        private final BlockGetter level;
        private final BlockPos start;
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final Set<BlockPos> columns = new LinkedHashSet<>();
        private final Long2IntOpenHashMap depths = new Long2IntOpenHashMap();
        private final Map<BlockPos, Beyond> outside = new HashMap<>();
        /** The narrow gaps with the river beyond them. */
        private int mouths;

        Survey(BlockGetter level, BlockPos start) {
            this.level = level;
            this.start = start.immutable();
        }

        private BlockState state(BlockPos pos) {
            // An unloaded block counts as open; every step into one is checked before it is taken.
            return states.computeIfAbsent(pos, at -> loaded(level, at) ? level.getBlockState(at) : Blocks.VOID_AIR.defaultBlockState());
        }

        private boolean isOpen(BlockPos pos) {
            return open(state(pos));
        }

        /** A gap one block wide: walled on both sides, across it. */
        private boolean passage(BlockPos pos) {
            return !isOpen(pos.north()) && !isOpen(pos.south()) || !isOpen(pos.east()) && !isOpen(pos.west());
        }

        /** With {@code narrow}, the start is a gap itself, and every way out of it is looked through before it is entered. */
        RiverPool run(BlockPos seep, boolean narrow) {
            var gates = new ArrayDeque<BlockPos>();
            var queue = new ArrayDeque<BlockPos>();
            queue.add(start);
            columns.add(start);
            while (!queue.isEmpty()) {
                var cell = queue.remove();
                if (tooLarge(cell)) {
                    return none(wet(state(cell)) ? BathShape.Problem.TOO_LARGE : BathShape.Problem.OPEN, cell, wet(state(cell)));
                }
                for (var side : Direction.Plane.HORIZONTAL) {
                    var next = cell.relative(side);
                    if (columns.contains(next)) {
                        continue;
                    }
                    if (!loaded(level, next)) {
                        return none(BathShape.Problem.NO_ROOM, next, false);
                    }
                    if (!isOpen(next)) {
                        continue;
                    }
                    if (narrow || passage(next)) {
                        gates.add(next);
                    } else {
                        columns.add(next);
                        queue.add(next);
                    }
                }
            }
            // What lies beyond a narrow gap is a corner of the pool unless it goes on as the river.
            while (!gates.isEmpty()) {
                var gate = gates.remove();
                if (columns.contains(gate) || outside.containsKey(gate)) {
                    // A second gap onto water already found to be the river is a second mouth of it.
                    if (!columns.contains(gate) && outside.get(gate) == Beyond.RIVER) {
                        mouths++;
                    }
                    continue;
                }
                var beyond = beyond(gate);
                if (beyond == Beyond.UNLOADED) {
                    return none(BathShape.Problem.NO_ROOM, gate, false);
                }
                if (beyond == Beyond.LEAK) {
                    return none(BathShape.Problem.OPEN, gate, false);
                }
                if (beyond == Beyond.POCKET) {
                    addPocket(gate);
                } else {
                    mouths++;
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
                if (columns.size() > MAX_COLUMNS || maxX - minX >= MAX_WIDTH || maxZ - minZ >= MAX_WIDTH) {
                    return none(BathShape.Problem.TOO_LARGE, column, true);
                }
                int depth = 1;
                while (depth <= MAX_DEPTH && isOpen(column.below(depth))) {
                    depth++;
                }
                if (depth > MAX_DEPTH) {
                    return none(BathShape.Problem.FLOOR, column.below(MAX_DEPTH), wet(state(column)));
                }
                depths.put(BathShape.columnKey(column.getX(), column.getZ()), depth);
            }
            return measure(seep);
        }

        private boolean tooLarge(BlockPos cell) {
            return columns.size() > MAX_COLUMNS || Math.abs(cell.getX() - start.getX()) >= MAX_WIDTH || Math.abs(cell.getZ() - start.getZ()) >= MAX_WIDTH;
        }

        private void addPocket(BlockPos gate) {
            var queue = new ArrayDeque<BlockPos>();
            queue.add(gate);
            columns.add(gate);
            while (!queue.isEmpty()) {
                var cell = queue.remove();
                for (var side : Direction.Plane.HORIZONTAL) {
                    var next = cell.relative(side);
                    if (loaded(level, next) && isOpen(next) && outside.get(next) != Beyond.RIVER && columns.add(next)) {
                        queue.add(next);
                    }
                }
            }
        }

        /** Counts what comes in through the sides, layer by layer, and gathers the bed. */
        private RiverPool measure(BlockPos seep) {
            int inlet = 0;
            int deepest = 0;
            boolean uniform = true;
            var seeps = new ArrayList<BlockPos>();
            var dry = new ArrayList<BlockPos>();
            var drains = new ArrayList<BlockPos>();
            for (var column : columns) {
                int depth = depths.get(BathShape.columnKey(column.getX(), column.getZ()));
                uniform &= deepest == 0 || deepest == depth;
                deepest = Math.max(deepest, depth);
                for (int down = 0; down < depth; down++) {
                    var cell = column.below(down);
                    if (!state(cell).getFluidState().isSource() && !state(cell).is(Blocks.ICE)) {
                        dry.add(cell);
                    }
                    for (var side : Direction.Plane.HORIZONTAL) {
                        var next = cell.relative(side);
                        if (depths.getOrDefault(BathShape.columnKey(next.getX(), next.getZ()), 0) > down) {
                            continue;
                        }
                        var state = state(next);
                        if (state.is(HSBlocks.SLUICE_GATE.get())) {
                            var behind = next.relative(side);
                            if (state.getValue(ChannelBlock.FACING) == side.getOpposite() && loaded(level, behind) && wet(state(behind))
                                && beyond(behind) == Beyond.RIVER) {
                                inlet += state.getValue(ChannelBlock.OPENING);
                            }
                        } else if (open(state)) {
                            switch (beyond(next)) {
                                case RIVER -> inlet += OPEN_CELL;
                                case LEAK -> {
                                    return none(BathShape.Problem.OPEN, next, false);
                                }
                                case UNLOADED -> {
                                    return none(BathShape.Problem.NO_ROOM, next, false);
                                }
                                case POCKET -> { }
                            }
                        }
                    }
                }
                var floor = column.below(depth);
                if (state(floor).is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
                    seeps.add(floor);
                } else if (state(floor).is(HSBlocks.BATH_DRAIN.get())) {
                    drains.add(floor);
                }
            }
            var shape = new BathShape(BathShape.Problem.WHOLE, seep, new ArrayList<>(columns), deepest, drains, uniform ? Map.of() : depths);
            return new RiverPool(shape, inlet, seeps, dry, false);
        }

        /** What the open cells reached from {@code from}, no higher than the water and outside the pool, amount to. */
        private Beyond beyond(BlockPos from) {
            var known = outside.get(from);
            if (known != null) {
                return known;
            }
            var seen = new HashSet<BlockPos>();
            var queue = new ArrayDeque<BlockPos>();
            queue.add(from);
            seen.add(from);
            int water = 0;
            var result = Beyond.POCKET;
            while (!queue.isEmpty()) {
                var cell = queue.remove();
                if (wet(state(cell))) {
                    water++;
                }
                if (seen.size() > RIVER_CELLS) {
                    // A dry hollow this large would let the water run away.
                    result = water * 2 >= seen.size() - queue.size() ? Beyond.RIVER : Beyond.LEAK;
                    break;
                }
                for (var side : SPREAD) {
                    var next = cell.relative(side);
                    if (next.getY() > start.getY() || seen.contains(next) || columns.contains(next.atY(start.getY()))) {
                        continue;
                    }
                    if (!loaded(level, next)) {
                        // The river goes on past the edge of the loaded world.
                        result = wet(state(cell)) ? Beyond.RIVER : Beyond.UNLOADED;
                        queue.clear();
                        break;
                    }
                    if (isOpen(next)) {
                        if (outside.get(next) == Beyond.RIVER) {
                            result = Beyond.RIVER;
                            queue.clear();
                            break;
                        }
                        seen.add(next);
                        queue.add(next);
                    }
                }
            }
            for (var cell : seen) {
                outside.put(cell, result);
            }
            return result;
        }
    }
}
