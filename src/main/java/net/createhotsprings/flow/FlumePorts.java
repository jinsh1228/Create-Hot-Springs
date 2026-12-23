package net.createhotsprings.flow;

import net.createhotsprings.bath.BathShape;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Connection geometry and routing use the same local port bits: front, left, right, back. */
public final class FlumePorts {
    public static final BooleanProperty FRONT = BooleanProperty.create("open_front");
    public static final BooleanProperty BACK = BooleanProperty.create("open_back");

    private FlumePorts() { }

    public static int bit(Direction front, Direction side) {
        return side == front ? 1 : side == front.getCounterClockWise() ? 2 : side == front.getClockWise() ? 4 : 8;
    }

    public static boolean open(BlockState state, int bit) {
        if (!state.hasProperty(FRONT)) {
            return true;
        }
        return switch (bit) {
            case 1 -> state.getValue(FRONT);
            case 8 -> state.getValue(BACK);
            case 2 -> state.hasProperty(ChannelBlock.INCOMING_LEFT) && state.getValue(ChannelBlock.INCOMING_LEFT);
            default -> state.hasProperty(ChannelBlock.INCOMING_RIGHT) && state.getValue(ChannelBlock.INCOMING_RIGHT);
        };
    }

    public static Direction selected(BlockHitResult hit, BlockState state) {
        var side = hit.getDirection();
        if (side.getAxis().isVertical()) {
            var delta = hit.getLocation().subtract(hit.getBlockPos().getCenter());
            side = Math.abs(delta.x) > Math.abs(delta.z) ? (delta.x < 0 ? Direction.WEST : Direction.EAST)
                : (delta.z < 0 ? Direction.NORTH : Direction.SOUTH);
        }
        return side;
    }

    private static boolean loaded(BlockGetter level, BlockPos pos) {
        return !(level instanceof LevelReader reader) || reader.hasChunkAt(pos);
    }

    /** A flat trough can receive from its back or sides; a slope receives from its high end. */
    private static boolean accepts(BlockGetter level, BlockPos pos, Direction side, int height) {
        var next = pos.relative(side);
        if (!loaded(level, next)) {
            return false;
        }
        var other = level.getBlockState(next);
        if (other.isAir() && height == 0) {
            other = level.getBlockState(next.below());
            height = 2;
        }
        if (other.getBlock() instanceof ChannelBlock block) {
            var front = other.getValue(ChannelBlock.FACING);
            if (block instanceof ChannelBlock.Gate || ChannelBlock.inletOffset(other) != height) {
                return false;
            }
            if (ChannelBlock.isSlope(other)) {
                return side == front;
            }
            return side != front.getOpposite();
        }
        if (other.getBlock() instanceof NozzleBlock) {
            // The shower spout takes water by its back, so a flume feeds it only from behind.
            return height == 0 && other.getValue(NozzleBlock.FACING) == side && ((NozzleBlock) other.getBlock()).kind() != NozzleBlock.Kind.SPRING;
        }
        return height == 0 && BathShape.spout(other);
    }


    /**
     * A flat flume takes water in by its back or sides and gives it out by its front or sides, so one placed facing the wrong way would hold the
     * water it is given. Turn it round when water is fed in at its front, or when the only way on lies behind it: the side the water comes
     * from becomes its back. A flume with manual ports or cut joints keeps its facing, since those are stored relative to it.
     */
    static BlockState orient(BlockState state, BlockGetter level, BlockPos pos) {
        if (!state.hasProperty(ChannelBlock.BRANCH) || ChannelBlock.isSlope(state)
            || level.getBlockEntity(pos) instanceof ChannelEntity channel && channel.hasSettings()) {
            return state;
        }
        var front = state.getValue(ChannelBlock.FACING);
        Direction feeder = null;
        boolean frontFed = false;
        boolean backFed = false;
        for (var side : Direction.Plane.HORIZONTAL) {
            if (feedsInto(level, pos.relative(side), side.getOpposite(), pos, 0, new java.util.HashSet<>(java.util.Set.of(pos)))) {
                feeder = feeder == null ? side : feeder;
                frontFed |= side == front;
                backFed |= side == front.getOpposite();
            }
        }
        if (feeder == null || backFed && !frontFed) {
            return state;
        }
        var behind = pos.relative(front.getOpposite());
        boolean blockedBehind = !backFed && loaded(level, behind) && accepts(level, pos, front.getOpposite(), 0);
        if (!frontFed && !blockedBehind) {
            return state;
        }
        return state.setValue(ChannelBlock.FACING, feeder.getOpposite());
    }

    /** Whether the block at {@code pos} gives water to the block next to it, in {@code toward}: a source, or a flume that is itself fed. */
    private static boolean feedsInto(BlockGetter level, BlockPos pos, Direction toward, BlockPos asker, int depth, java.util.Set<BlockPos> seen) {
        if (!loaded(level, pos)) {
            return false;
        }
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChannelBlock)) {
            return false;
        }
        var facing = state.getValue(ChannelBlock.FACING);
        if (state.getBlock() instanceof ChannelBlock.Gate) {
            return facing == toward;
        }
        if (ChannelBlock.isSlope(state)) {
            return facing == toward && ChannelBlock.outletOffset(state) == 0;
        }
        // A flat flume feeds a neighbour unless its own back is turned to it, and only when something feeds the flume in turn.
        if (facing.getOpposite() == toward || depth > 48 || !seen.add(pos)) {
            return false;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            if (side != toward && feedsInto(level, pos.relative(side), side.getOpposite(), pos, depth + 1, seen)) {
                return true;
            }
        }
        return false;
    }

    private static boolean feeds(BlockGetter level, BlockPos pos, Direction side, int height, boolean back) {
        var next = pos.relative(side).above(height / 2);
        if (!loaded(level, next) || height == 2 && !level.getBlockState(pos.above()).isAir()) {
            return false;
        }
        var other = level.getBlockState(next);
        return other.getBlock() instanceof ChannelBlock.Gate && height % 2 == 0
            && other.getValue(ChannelBlock.FACING) == side.getOpposite();
    }

    static boolean supports(BlockState state, Direction side) {
        return state.hasProperty(FRONT) && side.getAxis().isHorizontal()
            && (!ChannelBlock.isSlope(state) || side.getAxis() == state.getValue(ChannelBlock.FACING).getAxis());
    }

    private static int edgeHeight(BlockState state, Direction side) {
        return side == state.getValue(ChannelBlock.FACING) ? ChannelBlock.outletOffset(state)
            : side == state.getValue(ChannelBlock.FACING).getOpposite() ? ChannelBlock.inletOffset(state) : 0;
    }

    /** Find a matching physical rim, even before its block entity is created during placement. */
    private static BlockPos peerPos(BlockGetter level, BlockPos pos, BlockState state, Direction side) {
        if (!supports(state, side)) {
            return null;
        }
        int height = edgeHeight(state, side);
        var next = pos.relative(side);
        if (!loaded(level, next)) {
            return null;
        }
        for (int dy = -1; dy <= 1; dy++) {
            var candidate = next.offset(0, dy, 0);
            var other = level.getBlockState(candidate);
            if (!supports(other, side.getOpposite()) || height != dy * 2 + edgeHeight(other, side.getOpposite())) {
                continue;
            }
            // A raised inlet occupies the upper part of its column. A block there
            // interrupts the diagonal joint, from either side.
            if (dy < 0 && !level.getBlockState(next).isAir()
                || dy > 0 && !level.getBlockState(pos.above()).isAir()) {
                continue;
            }
            if ((ChannelBlock.isSlope(state) || ChannelBlock.isSlope(other))
                && !canJoin(state, other, side) && !canJoin(other, state, side.getOpposite())) {
                continue;
            }
            return candidate;
        }
        return null;
    }

    private static boolean canJoin(BlockState source, BlockState receiver, Direction side) {
        return side != source.getValue(ChannelBlock.FACING).getOpposite()
            && side != receiver.getValue(ChannelBlock.FACING).getOpposite()
            && (!ChannelBlock.isSlope(receiver) || receiver.getValue(ChannelBlock.FACING) == side);
    }

    static ChannelEntity peer(BlockGetter level, BlockPos pos, BlockState state, Direction side) {
        var candidate = peerPos(level, pos, state, side);
        return candidate != null && level.getBlockEntity(candidate) instanceof ChannelEntity channel ? channel : null;
    }

    static boolean disconnected(BlockGetter level, BlockPos pos, BlockState state, Direction side) {
        if (level.getBlockEntity(pos) instanceof ChannelEntity channel && channel.isDisconnected(side)) {
            return true;
        }
        var other = peer(level, pos, state, side);
        return other != null && other.isDisconnected(side.getOpposite());
    }

    /**
     * Every compatible neighbouring rim opens automatically. Outlets are derived independently of the open
     * rails, so a back or a facing inlet can connect without allowing water to run backwards.
     */
    static BlockState connected(BlockState state, BlockGetter level, BlockPos pos, int manual) {
        if (!state.hasProperty(FRONT)) {
            return state;
        }
        var front = state.getValue(ChannelBlock.FACING);
        int outputs = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            if (!supports(state, side)) {
                continue;
            }
            int bit = bit(front, side);
            int height = edgeHeight(state, side);
            boolean manualOpen = (manual & bit) != 0;
            boolean outlet = bit != 8 && (manualOpen || accepts(level, pos, side, height));
            boolean opened = !disconnected(level, pos, state, side)
                && (manualOpen || outlet || peerPos(level, pos, state, side) != null
                    || feeds(level, pos, side, height, bit == 8));
            if (opened && outlet) {
                outputs |= bit;
            }
            state = switch (bit) {
                case 1 -> state.setValue(FRONT, opened);
                case 2 -> state.setValue(ChannelBlock.INCOMING_LEFT, opened);
                case 4 -> state.setValue(ChannelBlock.INCOMING_RIGHT, opened);
                default -> state.setValue(BACK, opened);
            };
        }
        return state.hasProperty(ChannelBlock.BRANCH) ? state.setValue(ChannelBlock.BRANCH, outputs) : state;
    }
}
