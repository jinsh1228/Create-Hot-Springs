package net.createhotsprings.flow;

import java.util.ArrayDeque;
import java.util.HashSet;

import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** A bounded vertical ray. A blocked outlet retains its water, an open cliff spills it. */
record Landing(BlockPos pos, int drop, boolean open, boolean resetsGrade) {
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
            if ((channel.slope() && channel.facing() != direction)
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

    int receive(ServerLevel level, Direction direction, FluidStack stack, int grade) {
        if (open) {
            var pool = drop == 0 ? find(level, pos, true) : basin(level, pos, true);
            return pool == null ? stack.getAmount() : pool.pour(stack, FluidAction.EXECUTE);
        }
        if (level.getBlockEntity(pos) instanceof ChannelEntity channel) {
            if (drop == 0 && (direction == channel.facing().getOpposite() || channel.isDisconnected(direction.getOpposite()))) {
                return 0;
            }
            boolean levelTransfer = drop == 0 && !resetsGrade;
            return channel.fillFrom(stack, levelTransfer ? grade + 1 : 0, direction.getOpposite(), levelTransfer);
        }
        if (level.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath) {
            return bath.pour(stack, FluidAction.EXECUTE);
        }
        var target = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, drop == 0 ? direction.getOpposite() : Direction.UP);
        return target == null ? 0 : target.fill(stack, FluidAction.EXECUTE);
    }

    /** Prefer an existing bath (including a two-deep one) before claiming an empty depression. */
    static BathSpoutBlockEntity basin(ServerLevel level, BlockPos cell, boolean create) {
        if (level.getBlockEntity(cell) instanceof BathSpoutBlockEntity bath) {
            return bath.shape().whole() ? bath : null;
        }
        // Use the generation plan to locate the vent on the opposite shore without a lake-wide search.
        var alpine = net.createhotsprings.worldgen.AlpinePool.covering(level, new net.minecraft.world.level.ChunkPos(cell));
        if (alpine.isPresent()) {
            var vent = alpine.get().vent();
            if (cell.getY() <= vent.getY() && level.hasChunkAt(vent)
                && level.getBlockEntity(vent) instanceof BathSpoutBlockEntity lake && lake.vent()
                && lake.shape().whole() && lake.shape().bottomY(cell) <= cell.getY()) {
                return lake;
            }
        }
        if (!level.getBlockState(cell).isAir()) {
            return null;
        }
        if (create && level.getBlockState(cell.above()).isAir()) {
            var upper = find(level, cell.above(), true);
            if (upper != null) {
                return upper;
            }
        }
        return find(level, cell, create);
    }

    private static BathSpoutBlockEntity find(ServerLevel level, BlockPos cell, boolean create) {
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
                    if (level.getBlockEntity(next) instanceof BathSpoutBlockEntity bath && bath.shape().whole()
                        && bath.shape().contains(cell.getX(), cell.getZ())) {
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
        if (!create || !BathShape.depression(level, cell).whole()) {
            return null;
        }
        // The controller occupies an air cell and renders the same surface as a constructed bath.
        if (level.setBlockAndUpdate(cell, HSBlocks.POOL_INLET.get().defaultBlockState())
            && level.getBlockEntity(cell) instanceof BathSpoutBlockEntity bath) {
            bath.refreshShape();
            if (bath.shape().whole()) {
                return bath;
            }
            level.removeBlock(cell, false);
        }
        return null;
    }
}
