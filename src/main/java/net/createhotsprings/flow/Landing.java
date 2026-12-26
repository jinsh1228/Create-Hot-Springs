package net.createhotsprings.flow;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.worldgen.AlpinePool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** A bounded vertical ray. A blocked outlet retains its water, an open cliff spills it. Water from the open end of an upright pipe has a vertical {@code direction}. */
public record Landing(BlockPos pos, int drop, boolean open, boolean resetsGrade) {
    static final int MAX_FALL = 256;

    static Landing trace(ServerLevel level, BlockPos start, BlockState source, Direction direction) {
        if (!level.hasChunkAt(start)) {
            return null;
        }
        var pos = start.mutable();
        int drop = 0;
        while (level.getBlockState(pos).isAir() && pos.getY() > level.getMinBuildHeight() && drop < MAX_FALL) {
            pos.move(Direction.DOWN);
            drop++;
        }
        int outlet = ChannelBlock.outletOffset(source);
        boolean slope = ChannelBlock.isSlope(source);
        if (level.getBlockEntity(pos) instanceof ChannelEntity channel) {
            int inlet = ChannelBlock.inletOffset(channel.getBlockState());
            int difference = 2 * drop + outlet - inlet;
            if (difference < 0 || difference % 2 != 0) {
                return null;
            }
            if ((channel.slope() && direction.getAxis().isHorizontal() && channel.facing() != direction)
                || (slope && channel.facing() == direction.getOpposite())) {
                return null;
            }
            return new Landing(pos.immutable(), difference / 2, false, slope || channel.slope());
        }
        if (outlet != 0) {
            return null;
        }
        if (BathShape.spout(level.getBlockState(pos)) || level.getBlockEntity(pos) != null) {
            return new Landing(pos.immutable(), drop, false, slope);
        }
        return drop == 0 ? null : new Landing(pos.above(), drop - 1, true, slope);
    }

    /**
     * The world height a stream lands on: the water of a bath it falls into, or the top of the ground under an open drop.
     * NaN where the landing is something else (a trough, a spout), whose own height the drawing knows.
     */
    float surface(ServerLevel server) {
        if (open) {
            var pool = basin(server, pos, false);
            if (pool != null && pool.shape().whole()) {
                return (float) pool.shape().surface(pool.water().amount());
            }
            var ground = pos.below();
            var shape = server.getBlockState(ground).getCollisionShape(server, ground);
            return ground.getY() + (shape.isEmpty() ? 0 : (float) shape.max(net.minecraft.core.Direction.Axis.Y)) + .02f;
        }
        if (server.getBlockEntity(pos) instanceof net.createhotsprings.bath.BathSpoutBlockEntity bath && bath.shape().whole()) {
            return (float) bath.shape().surface(bath.water().amount());
        }
        return Float.NaN;
    }

    int receive(ServerLevel level, Direction direction, FluidStack stack, int grade) {
        return receive(level, direction, stack, grade, 0);
    }

    int receive(ServerLevel level, Direction direction, FluidStack stack, int grade, int foam) {
        if (open) {
            var pool = drop == 0 ? find(level, pos, true) : basin(level, pos, true);
            return pool == null ? stack.getAmount() : pool.arrive(stack);
        }
        if (level.getBlockEntity(pos) instanceof ChannelEntity channel) {
            if (direction.getAxis().isVertical()) {
                return channel.struck(channel.fillFrom(stack, 0, direction.getOpposite(), false, 0));
            }
            if (drop == 0 && (direction == channel.facing().getOpposite() || channel.isDisconnected(direction.getOpposite()))) {
                return 0;
            }
            boolean levelTransfer = drop == 0 && !resetsGrade;
            int taken = channel.fillFrom(stack, levelTransfer ? grade + 1 : 0, direction.getOpposite(), levelTransfer, drop == 0 ? foam : 0);
            return drop == 0 ? taken : channel.struck(taken);
        }
        if (level.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath) {
            return bath.arrive(stack);
        }
        var target = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, drop == 0 ? direction.getOpposite() : Direction.UP);
        return target == null ? 0 : target.fill(stack, FluidAction.EXECUTE);
    }

    /**
     * The same for a cold spring that runs down a mountainside by itself. It fills a bath, a flume or a tank set under it, but unlike a flume it
     * never turns a hollow in the ground into a basin: there it only runs off.
     */
    int receiveSpring(ServerLevel level, Direction direction, FluidStack stack) {
        if (!open) {
            return receive(level, direction, stack, 0);
        }
        var pool = basin(level, pos, false);
        return pool == null ? stack.getAmount() : pool.arrive(stack);
    }

    private static final int LOOKUP_LIMIT = 1024;
    private static final int RETRY_TICKS = 20;
    private static final Map<ServerLevel, Map<BlockPos, Lookup>> LOOKUPS = new WeakHashMap<>();

    private record Lookup(BlockPos controller, long retryAt) {}

    /** Search only loaded chunks in the largest supported bath's footprint. */
    public static BathSpoutBlockEntity existing(ServerLevel level, BlockPos cell) {
        return existing(level, cell, false);
    }

    private static BathSpoutBlockEntity existing(ServerLevel level, BlockPos cell, boolean retryMiss) {
        if (!level.hasChunkAt(cell)) {
            return null;
        }
        var cache = LOOKUPS.computeIfAbsent(level, ignored -> new LinkedHashMap<>(16, .75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<BlockPos, Lookup> eldest) {
                return size() > LOOKUP_LIMIT;
            }
        });
        var cached = cache.get(cell);
        if (cached != null) {
            if (cached.controller() != null) {
                var at = cached.controller();
                if (level.hasChunkAt(at) && level.getBlockEntity(at) instanceof BathSpoutBlockEntity bath
                    && contains(level, bath, cell)) {
                    return bath;
                }
            } else if (!retryMiss && level.getGameTime() < cached.retryAt()) {
                return null;
            }
        }
        int radius = AlpinePool.MAX_WIDTH;
        for (int x = (cell.getX() - radius) >> 4; x <= (cell.getX() + radius) >> 4; x++) {
            for (int z = (cell.getZ() - radius) >> 4; z <= (cell.getZ() + radius) >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof BathSpoutBlockEntity bath && contains(level, bath, cell)) {
                        cache.put(cell.immutable(), new Lookup(bath.getBlockPos(), 0));
                        return bath;
                    }
                }
            }
        }
        cache.put(cell.immutable(), new Lookup(null, level.getGameTime() + RETRY_TICKS));
        return null;
    }

    /** The baths whose water may reach into a chunk, among the loaded ones. */
    public static List<BathSpoutBlockEntity> around(ServerLevel level, ChunkPos chunk) {
        var found = new ArrayList<BathSpoutBlockEntity>();
        int radius = (AlpinePool.MAX_WIDTH >> 4) + 1;
        for (int x = chunk.x - radius; x <= chunk.x + radius; x++) {
            for (int z = chunk.z - radius; z <= chunk.z + radius; z++) {
                var near = level.getChunkSource().getChunkNow(x, z);
                if (near == null) {
                    continue;
                }
                for (var entity : near.getBlockEntities().values()) {
                    if (entity instanceof BathSpoutBlockEntity bath && bath.shape().whole() && bath.shape().bounds().intersects(chunk.getMinBlockX(),
                        level.getMinBuildHeight(), chunk.getMinBlockZ(), chunk.getMaxBlockX() + 1, level.getMaxBuildHeight(), chunk.getMaxBlockZ() + 1)) {
                        found.add(bath);
                    }
                }
            }
        }
        return found;
    }

    /** Whether a place lies in a bath, up to its rim. */
    public static boolean contains(ServerLevel level, BathSpoutBlockEntity bath, BlockPos cell) {
        var shape = bath.shape();
        return !bath.isRemoved() && shape.whole() && shape.bounds().contains(cell.getCenter())
            && cell.getY() <= shape.columns().getFirst().getY()
            && shape.contains(cell.getX(), cell.getZ()) && shape.bottomY(cell) <= cell.getY()
            && shape.loaded(level);
    }

    /** Prefer an existing bath (including a two-deep one) before claiming an empty depression. */
    static BathSpoutBlockEntity basin(ServerLevel level, BlockPos cell, boolean create) {
        if (!level.hasChunkAt(cell)) {
            return null;
        }
        if (create && level.getBlockEntity(cell) instanceof BathSpoutBlockEntity bath) {
            return bath.shape().whole() && bath.shape().loaded(level) ? bath : null;
        }
        var existing = existing(level, cell, create);
        if (existing != null || !create || !level.getBlockState(cell).isAir()) {
            return existing;
        }
        if (level.getBlockState(cell.above()).isAir()) {
            var upper = find(level, cell.above(), true);
            if (upper != null) {
                return upper;
            }
        }
        return claim(level, cell);
    }

    private static BathSpoutBlockEntity find(ServerLevel level, BlockPos cell, boolean create) {
        var existing = existing(level, cell, create);
        return existing != null || !create ? existing : claim(level, cell);
    }

    private static BathSpoutBlockEntity claim(ServerLevel level, BlockPos cell) {
        // An unbroken straight path out of the allowed footprint already proves a leak.
        // Avoid flooding hundreds of empty cells above every shallow waterfall basin.
        var probe = cell.mutable();
        for (int n = 1; n <= BathShape.MAX_SIZE; n++) {
            probe.move(Direction.EAST);
            if (!level.hasChunkAt(probe)) {
                return null;
            }
            if (!level.getBlockState(probe).isAir()) {
                break;
            }
            if (n == BathShape.MAX_SIZE) {
                return null;
            }
        }
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        queue.add(cell);
        seen.add(cell);
        while (!queue.isEmpty()) {
            var current = queue.remove();
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = current.relative(side);
                if (!level.hasChunkAt(next)) {
                    return null;
                }
                BlockState state = level.getBlockState(next);
                if (BathShape.spout(state)) {
                    // A controller may have been surveyed since a cached miss.
                    if (level.getBlockEntity(next) instanceof BathSpoutBlockEntity bath && contains(level, bath, cell)) {
                        return bath;
                    }
                    return null;
                }
                if (state.isAir()) {
                    if (Math.abs(next.getX() - cell.getX()) >= BathShape.MAX_SIZE
                        || Math.abs(next.getZ() - cell.getZ()) >= BathShape.MAX_SIZE) {
                        return null;
                    }
                    if (seen.add(next)) {
                        queue.add(next);
                    }
                } else if (!BathShape.wall(state)) {
                    return null;
                }
            }
        }
        if (!BathShape.depression(level, cell).whole()) {
            return null;
        }
        // The controller occupies an air cell and renders the same surface as a constructed bath.
        if (level.setBlockAndUpdate(cell, HSBlocks.POOL_INLET.get().defaultBlockState())
            && level.getBlockEntity(cell) instanceof BathSpoutBlockEntity bath) {
            bath.refreshShape();
            if (bath.shape().whole()) {
                LOOKUPS.get(level).put(cell.immutable(), new Lookup(bath.getBlockPos(), 0));
                return bath;
            }
            level.removeBlock(cell, false);
        }
        return null;
    }
}
