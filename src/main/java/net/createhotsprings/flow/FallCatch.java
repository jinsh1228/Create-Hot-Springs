package net.createhotsprings.flow;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * What becomes of a fall that comes down on a flume. A tall fall leaps far and opens wide, so a part of it comes down beside the flume: that strikes
 * the edge, is torn there and falls on to whatever lies below. Only for drawing and sound; the flume still takes all of the water. Heights are above the bottom of the block the
 * water leaves; {@code away} counts from the middle of that block the way the water goes, {@code across} to the right of it.
 *
 * @param rim  where the water passes the flume
 * @param held whether so low a fall keeps together that nothing misses the flume
 */
public record FallCatch(float rim, boolean held, List<Part> parts) {
    /** One block around the place where the water lands; {@code bottom} is NaN where a flume catches it. */
    public record Part(int across, int away, float bottom) {
        public boolean spills() {
            return !Float.isNaN(bottom);
        }

        // Nothing reaches beyond these blocks, so the outer ones have no end.
        public float left() {
            return across < 0 ? -FAR : across - .5f;
        }

        public float right() {
            return across > 0 ? FAR : across + .5f;
        }

        public float near() {
            return away == 1 ? -FAR : away - .5f;
        }

        public float far() {
            return away == LAST ? FAR : away + .5f;
        }
    }

    /**
     * Where a part of the water lands that has missed the flume.
     *
     * @param half  half its width across the fall
     * @param share how much of the fall it is
     * @param edge  the edge of the flume that tears it
     */
    public record Spill(float across, float away, float bottom, float half, float share, Edge edge) {
        public Vec3 at(BlockPos outlet, Direction side) {
            var right = side.getClockWise();
            return new Vec3(outlet.getX() + .5 + side.getStepX() * away + right.getStepX() * across, outlet.getY() + bottom,
                outlet.getZ() + .5 + side.getStepZ() * away + right.getStepZ() * across);
        }
    }

    /** The stretch of the flume's edge that water strikes, and the level way off from the flume, of length 1. */
    public record Edge(float fromAcross, float fromAway, float toAcross, float toAway, float outAcross, float outAway) { }

    /** The surface of a bath a client draws over a floor. */
    @FunctionalInterface
    public interface Baths {
        /** The world height of the water between two heights, or NaN. */
        double surface(Level level, double x, double z, double floor, double from);
    }

    public static Baths baths = (level, x, z, floor, from) -> Double.NaN;

    private static final float FAR = 8;
    private static final int LAST = 2;
    /** The height of a flume's walls. */
    private static final float WALLS = 9 / 16f;
    /** From less far above the walls all of the water stays in the flume. */
    private static final float LOW = 1.2f;
    /** Looked at no deeper than this below the flume. */
    private static final int DEEPEST = 64;
    /** Half the breadth of a fall where it lands, against that of the water in the flume it comes from, and half its depth. */
    private static final float BREADTH = 1.75f;
    private static final float DEPTH = .2f;
    private static final float LEAST = .03f;
    /** How far the edge throws the water off the flume on the whole, and how much broader that comes down. */
    private static final float THROWN = .3f;
    /** How far the leap and the spreading of the water that has missed the flume still go on, against those up to there. */
    private static final float ON = .5f;

    /** The falls of one outlet, looked at now and then and not in every frame. */
    public static final class Look {
        private FallCatch known;
        private BlockPos flume;
        private long at;

        /** What a fall from {@code lip} comes down on, or null where that is no flume or the flume and its neighbours catch all of it. */
        @Nullable
        public FallCatch look(Level level, BlockPos outlet, Direction side, BlockPos flume, float lip) {
            long now = Util.getMillis();
            if (!flume.equals(this.flume) || now - at >= ChannelEntity.LOOK_AGAIN) {
                known = FallCatch.look(level, outlet, side, flume, lip);
                this.flume = flume.immutable();
                at = now;
            }
            return known;
        }

        /** The lowest place water came down to beside the flume when last looked, or 0. */
        public float lowest() {
            return known == null ? 0 : Math.min(0, known.lowest());
        }
    }

    @Nullable
    public static FallCatch look(Level level, BlockPos outlet, Direction side, BlockPos flume, float lip) {
        if (!(level.getBlockEntity(flume) instanceof ChannelEntity trough)) {
            return null;
        }
        float rim = flume.getY() - outlet.getY() + WALLS + Math.min(trough.inletOffset(), trough.outletOffset());
        if (lip - rim < LOW) {
            return new FallCatch(rim, true, List.of());
        }
        var parts = new ArrayList<Part>();
        boolean spills = false;
        for (int away = 1; away <= LAST; away++) {
            for (int across = -1; across <= 1; across++) {
                var cell = flume.relative(side, away - 1).relative(side.getClockWise(), across);
                float bottom = level.getBlockEntity(cell) instanceof ChannelEntity ? Float.NaN
                    : (float) (below(level, cell, side, away, across, outlet.getY() + rim) - outlet.getY());
                parts.add(new Part(across, away, bottom));
                spills |= bottom < rim;
            }
        }
        return spills ? new FallCatch(rim, false, List.copyOf(parts)) : null;
    }

    /** The world height at which water that passes a height in a cell beside a flume lands. */
    private static double below(Level level, BlockPos cell, Direction side, int away, int across, double from) {
        // Close to the flume, where the water comes past it.
        double out = away == 1 ? .25 : -.3;
        double right = across * -.35;
        double x = .5 + side.getStepX() * out + side.getClockWise().getStepX() * right;
        double z = .5 + side.getStepZ() * out + side.getClockWise().getStepZ() * right;
        var at = cell.mutable();
        for (int step = 0; step <= DEEPEST && level.isInWorldBounds(at); step++) {
            var state = level.getBlockState(at);
            double top = Double.NaN;
            if (level.getBlockEntity(at) instanceof ChannelEntity) {
                top = .19;
            } else if (!state.getFluidState().isEmpty()) {
                top = state.getFluidState().getHeight(level, at) - .03;
            } else {
                for (var box : state.getCollisionShape(level, at).toAabbs()) {
                    if (box.minX <= x && x <= box.maxX && box.minZ <= z && z <= box.maxZ && !(box.maxY <= top)) {
                        top = box.maxY;
                    }
                }
            }
            if (!Double.isNaN(top)) {
                double found = at.getY() + top;
                double water = baths.surface(level, at.getX() + x, at.getZ() + z, found, from);
                // A wall beside the flume stops the water where it stands.
                return Math.min(from, Double.isNaN(water) ? found : water - .03);
            }
            at.move(Direction.DOWN);
        }
        return at.getY();
    }

    public float lowest() {
        float lowest = rim;
        for (var part : parts) {
            if (part.spills()) {
                lowest = Math.min(lowest, part.bottom());
            }
        }
        return lowest;
    }

    /** The leap and the spreading of the water at a time, of which it needs 1 to the flume: below it the air soon holds it. */
    public static float carried(float time) {
        return time <= 1 ? time : 1 + ON * (1 - (float) Math.exp(-(time - 1) / ON));
    }

    /** When water that has reached the flume after falling {@code height} has fallen {@code fallen}. */
    public static float time(float fallen, float height, float reach, float grade) {
        float bend = height - grade * reach;
        return (Mth.sqrt(Mth.square(grade * reach) + 4 * bend * fallen) - grade * reach) / (2 * bend);
    }

    /** Where in the flume the water strikes that it catches, as far from the outlet as the fall leaps. */
    public float strike(float away) {
        for (var part : parts) {
            if (part.across() == 0 && part.away() == LAST && part.spills()) {
                return Math.min(away, 1.2f);
            }
        }
        return away;
    }

    /** Where the water lands that misses the flume, for a fall from {@code lip} to {@code bottom} in the flume. */
    public List<Spill> spills(float lip, float bottom, float reach, float width) {
        float half = BREADTH * width;
        float middle = .5f + reach;
        var spills = new ArrayList<Spill>();
        for (var part : parts) {
            if (!part.spills() || part.bottom() >= rim - .05f) {
                continue;
            }
            float left = Math.max(-half, part.left());
            float right = Math.min(half, part.right());
            float near = Math.max(middle - DEPTH, part.near());
            float far = Math.min(middle + DEPTH, part.far());
            if (left >= right || near >= far) {
                continue;
            }
            float share = (right - left) * (far - near) / (4 * half * DEPTH);
            if (share < LEAST) {
                continue;
            }
            // Where another flume runs on ahead, water beside it has struck its side.
            boolean ahead = part.away() == LAST && parts.stream().anyMatch(other -> other.across() == 0 && other.away() == LAST && other.spills());
            boolean corner = ahead && part.across() != 0;
            float outAcross = corner ? part.across() * Mth.SQRT_OF_TWO / 2 : part.across();
            float outAway = corner ? Mth.SQRT_OF_TWO / 2 : ahead ? 1 : 0;
            float side = part.across() * .5f;
            var edge = new Edge(part.across() == 0 ? left : side, ahead ? LAST - .5f : near, part.across() == 0 ? right : side, ahead ? LAST - .5f : far,
                outAcross, outAway);
            spills.add(new Spill((left + right) / 2 + outAcross * THROWN, (near + far) / 2 + outAway * THROWN, part.bottom(),
                (right - left) / 2 + THROWN / 2, share, edge));
        }
        return spills;
    }
}
