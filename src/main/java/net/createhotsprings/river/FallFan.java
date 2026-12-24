package net.createhotsprings.river;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;

/**
 * How a whole fall opens on its way down. The water of a tall fall is thrown apart as it leaves the lip and keeps drifting while it falls ever
 * faster, so each strand follows a parabola and the fall lands several times as broad as the lip and well clear of the rock. How far a strand has gone depends only on where it left the lip and how far it has fallen, so all
 * columns of a fall open together and leave no slits. What lies below is not looked at: the edges may come down on the banks.
 *
 * @param x        the middle of the lip
 * @param z        the middle of the lip
 * @param out      the way the fall faces, or zero where the water comes from all around
 * @param half     half the breadth of the lip
 * @param strength a broad river opens further than a brook
 */
public record FallFan(double x, double z, Vec2 out, float half, float strength) {
    /** Falls no taller than this stay as narrow as their lip, those taller by {@link #OPENING} open as far as they can. */
    private static final float CLOSED = 4;
    private static final float OPENING = 5;
    /** How far the sides of the broadest fall have drifted after one block, and the head start that keeps the lip itself from opening flat. */
    private static final float THROW = .88f;
    private static final float START = .35f;
    /** No fall opens further than this to each side, however tall it is. */
    public static final float WIDEST = 11;
    private static final int MOST_COLUMNS = 1024;

    /** The columns of a river by place, null where there is no water. */
    @FunctionalInterface
    public interface Columns {
        StreamChunk.Water at(int x, int z);

        default boolean pool(int x, int y, int z) {
            return false;
        }
    }

    /** Looks the falls of a river up, each of them only once. For one pass over the water, as chunks may arrive later. */
    public static final class Falls {
        private final Columns columns;
        private final Map<Long, FallFan> known = new HashMap<>();

        public Falls(Columns columns) {
            this.columns = columns;
        }

        public Columns columns() {
            return columns;
        }

        /** The fall that a falling column belongs to. */
        public FallFan at(int x, int z) {
            var fan = known.get(BlockPos.asLong(x, 0, z));
            return fan != null ? fan : FallFan.find(columns, x, z, known);
        }
    }

    /** The height of the water that runs into a falling column from a side, or null. */
    public static Integer lip(Columns columns, int x, int z, StreamChunk.Water fall, Direction from) {
        if (fall.reach() == -1) {
            return (fall.feeds() & 1 << from.get2DDataValue()) != 0 ? fall.top() : null;
        }
        int ax = x + from.getStepX();
        int az = z + from.getStepZ();
        var above = columns.at(ax, az);
        if (above == null && ((fall.feeds() & (1 << from.get2DDataValue())) != 0 || columns.pool(ax, fall.top(), az))) {
            return fall.top();
        }
        return above != null && above.surface() > fall.surface() && above.surface() <= fall.top() ? above.surface() : null;
    }

    private static FallFan find(Columns columns, int x, int z, Map<Long, FallFan> known) {
        var seen = new HashSet<Long>();
        var queue = new ArrayDeque<BlockPos>();
        List<Vec2> lips = new ArrayList<>();
        List<Long> members = new ArrayList<>();
        float outX = 0;
        float outZ = 0;
        queue.add(new BlockPos(x, 0, z));
        seen.add(BlockPos.asLong(x, 0, z));
        while (!queue.isEmpty() && seen.size() < MOST_COLUMNS) {
            var pos = queue.remove();
            var fall = columns.at(pos.getX(), pos.getZ());
            if (fall == null || !fall.falls()) {
                continue;
            }
            boolean fed = false;
            for (var side : Direction.Plane.HORIZONTAL) {
                if (lip(columns, pos.getX(), pos.getZ(), fall, side) != null) {
                    fed = true;
                    lips.add(new Vec2(pos.getX() + .5f + side.getStepX() * .5f, pos.getZ() + .5f + side.getStepZ() * .5f));
                    outX -= side.getStepX();
                    outZ -= side.getStepZ();
                }
            }
            if (!fed) {
                continue;
            }
            members.add(pos.asLong());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    var next = pos.offset(dx, 0, dz);
                    var beside = columns.at(next.getX(), next.getZ());
                    if (beside != null && beside.falls() && Math.abs(beside.top() - fall.top()) <= 2 && seen.add(next.asLong())) {
                        queue.add(next);
                    }
                }
            }
        }
        if (lips.isEmpty()) {
            var closed = new FallFan(x + .5, z + .5, Vec2.ZERO, .5f, 0);
            known.put(BlockPos.asLong(x, 0, z), closed);
            return closed;
        }
        double middleX = lips.stream().mapToDouble(lip -> lip.x).average().orElseThrow();
        double middleZ = lips.stream().mapToDouble(lip -> lip.y).average().orElseThrow();
        float length = Mth.sqrt(outX * outX + outZ * outZ);
        var out = length < .3f * lips.size() ? Vec2.ZERO : new Vec2(outX / length, outZ / length);
        float half = 0;
        for (var lip : lips) {
            double dx = lip.x - middleX;
            double dz = lip.y - middleZ;
            half = Math.max(half, (float) (out == Vec2.ZERO ? Math.sqrt(dx * dx + dz * dz) : Math.abs(dz * out.x - dx * out.y)));
        }
        half += .5f;
        var fan = new FallFan(middleX, middleZ, out, half, Mth.clamp(.45f + .36f * half, .6f, 1.3f));
        members.forEach(member -> known.put(member, fan));
        return fan;
    }

    /**
     * How far the edge of the fall has moved out to the side after falling a distance. It drifts evenly in time, and the way fallen grows with the
     * square of the time: a parabola from the lip on.
     *
     * @param drop the height of the whole fall
     */
    public float opened(float fallen, float drop) {
        float loose = Mth.clamp((drop - CLOSED) / OPENING, 0, 1);
        float thrown = strength * loose * THROW * (Mth.sqrt(Math.max(0, fallen) + START) - Mth.sqrt(START));
        // Hardly held back before it comes near the limit.
        float near = thrown / WIDEST;
        return thrown / (float) Math.cbrt(1 + near * near * near);
    }

    /** How many times as broad as its lip the fall is after falling a distance. */
    public float breadth(float fallen, float drop) {
        return 1 + opened(fallen, drop) / half;
    }

    /** Where between the left (-1), the middle (0) and the right end (1) of the lip something leaves it, seen the way the fall faces. */
    public float sideways(double fromX, double fromZ) {
        return Mth.clamp((float) ((fromZ - z) * out.x - (fromX - x) * out.y) / half, -1, 1);
    }

    /**
     * How far water that left the lip at a place has drifted from its free fall.
     *
     * @param depth from 0 for the water nearest to the rock to 1 for the furthest
     */
    public Vec2 drift(double fromX, double fromZ, float fallen, float drop, float depth) {
        float open = opened(fallen, drop);
        float dx = (float) (fromX - x) / half;
        float dz = (float) (fromZ - z) / half;
        if (out == Vec2.ZERO) {
            return new Vec2(dx * open, dz * open);
        }
        float across = Mth.clamp(dz * out.x - dx * out.y, -1.1f, 1.1f) * open;
        // Seen from above the fall is round: deepest in its middle.
        float side = Mth.clamp(dz * out.x - dx * out.y, -1, 1);
        float away = (.55f + (depth - .5f) * (1.05f - .8f * side * side)) * open;
        return new Vec2(-out.y * across + out.x * away, out.x * across + out.y * away);
    }
}
