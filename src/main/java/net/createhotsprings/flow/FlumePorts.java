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

    /**
     * Only a flush, correctly oriented joint opens by itself. A vertical gap requires the paddle. A side outlet ({@code lateral}) opens into a
     * flume that points away from this one, or, from a flume that is itself fed from behind, into the side of one running alongside whose own back is
     * fed by nothing (the start of a run). A fork starts new lines, and the middle of two parallel lines, or the starts of two, never feed each other.
     */
    private static boolean accepts(BlockGetter level, BlockPos pos, Direction side, int height, boolean lateral, boolean fed) {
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
            if (!lateral) {
                return side != front.getOpposite();
            }
            // To the side, a flume takes water from one that points away from it, or, if it runs alongside, at the start of its own run.
            return side == front || side != front.getOpposite() && height == 0 && fed
                && !feeds(level, next, front.getOpposite(), ChannelBlock.inletOffset(other), true);
        }
        return height == 0 && BathShape.spout(other);
    }

    private static boolean feeds(BlockGetter level, BlockPos pos, Direction side, int height, boolean back) {
        var next = pos.relative(side).above(height / 2);
        if (!loaded(level, next)) {
            return false;
        }
        var other = level.getBlockState(next);
        if (other.is(HSBlocks.WELLHEAD.get())) {
            return back && height == 0;
        }
        if (!(other.getBlock() instanceof ChannelBlock) || ChannelBlock.outletOffset(other) != height % 2) {
            return false;
        }
        int bit = bit(other.getValue(ChannelBlock.FACING), side.getOpposite());
        if (!other.hasProperty(ChannelBlock.INCOMING_LEFT)) {
            return bit == 1;
        }
        return (ChannelBlock.outputs(other) & bit) != 0 ||
            (bit != 8 && level.getBlockEntity(next) instanceof ChannelEntity part && (part.manualPorts() & bit) != 0);
    }

    static boolean supports(BlockState state, Direction side) {
        return state.hasProperty(FRONT) && side.getAxis().isHorizontal()
            && (!ChannelBlock.isSlope(state) || side.getAxis() == state.getValue(ChannelBlock.FACING).getAxis());
    }

    private static int edgeHeight(BlockState state, Direction side) {
        return side == state.getValue(ChannelBlock.FACING) ? ChannelBlock.outletOffset(state)
            : side == state.getValue(ChannelBlock.FACING).getOpposite() ? ChannelBlock.inletOffset(state) : 0;
    }

    /** Find the facing rim at the same world height, including joints one block up or down. */
    static ChannelEntity peer(BlockGetter level, BlockPos pos, BlockState state, Direction side) {
        int height = edgeHeight(state, side);
        var next = pos.relative(side);
        if (!loaded(level, next)) {
            return null;
        }
        for (int dy = -1; dy <= 1; dy++) {
            var candidate = next.offset(0, dy, 0);
            var other = level.getBlockState(candidate);
            if (supports(other, side.getOpposite()) && height == dy * 2 + edgeHeight(other, side.getOpposite())
                && level.getBlockEntity(candidate) instanceof ChannelEntity channel) {
                return channel;
            }
        }
        return null;
    }

    static boolean disconnected(BlockGetter level, BlockPos pos, BlockState state, Direction side) {
        if (level.getBlockEntity(pos) instanceof ChannelEntity channel && channel.isDisconnected(side)) {
            return true;
        }
        var other = peer(level, pos, state, side);
        return other != null && other.isDisconnected(side.getOpposite());
    }

    /**
     * The state a flume takes from what is around it, the way a pipe does. Water leaves by every side that something takes it at (the next
     * flume in line, a flume branching away to the side, a spout, or a side opened with the paddle) and enters from the sides that feed it. A
     * side cut with the wrench stays shut. {@code BRANCH} holds the outlets, so routing, the arrows and goggles read one value.
     */
    static BlockState connected(BlockState state, BlockGetter level, BlockPos pos, int manual) {
        if (!state.hasProperty(FRONT)) {
            return state;
        }
        var front = state.getValue(ChannelBlock.FACING);
        boolean flat = state.hasProperty(ChannelBlock.INCOMING_LEFT);
        boolean forward = (manual & 1) != 0 || accepts(level, pos, front, ChannelBlock.outletOffset(state), false, false);
        boolean back = (manual & 8) != 0 || feeds(level, pos, front.getOpposite(), ChannelBlock.inletOffset(state), true);
        state = state.setValue(FRONT, forward).setValue(BACK, back);
        int outputs = forward ? 1 : 0;
        if (flat) {
            var left = front.getCounterClockWise();
            var right = front.getClockWise();
            boolean outLeft = (manual & 2) != 0 || accepts(level, pos, left, 0, true, back);
            boolean outRight = (manual & 4) != 0 || accepts(level, pos, right, 0, true, back);
            boolean l = outLeft || feeds(level, pos, left, 0, false);
            boolean r = outRight || feeds(level, pos, right, 0, false);
            outputs |= (outLeft ? 2 : 0) | (outRight ? 4 : 0);
            state = state.setValue(ChannelBlock.INCOMING_LEFT, l).setValue(ChannelBlock.INCOMING_RIGHT, r);
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            if (supports(state, side) && open(state, bit(front, side)) && disconnected(level, pos, state, side)) {
                outputs &= ~bit(front, side);
                state = switch (bit(front, side)) {
                    case 1 -> state.setValue(FRONT, false);
                    case 2 -> state.setValue(ChannelBlock.INCOMING_LEFT, false);
                    case 4 -> state.setValue(ChannelBlock.INCOMING_RIGHT, false);
                    default -> state.setValue(BACK, false);
                };
            }
        }
        return flat ? state.setValue(ChannelBlock.BRANCH, outputs) : state;
    }
}
