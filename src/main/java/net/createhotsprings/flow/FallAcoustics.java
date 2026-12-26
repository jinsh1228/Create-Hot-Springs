package net.createhotsprings.flow;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotStreamBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

/**
 * How a waterfall sounds by its size and by the distance to it. Falling water that touches is one waterfall: its height and breadth make it louder,
 * deeper and heard from further off. Nothing here is of the client, so that it can be tested.
 */
public final class FallAcoustics {
    /** How far the greatest falls are heard, in blocks. */
    public static final float FARTHEST = 112;
    /** How far a fall is heard at most between a cave and the open: the rock keeps the rest in. */
    public static final float SHELTERED = 40;
    /** Columns this far apart are still one fall: its strands may leave a gap. */
    private static final int GAP = 2;
    /** Water this far along a fall counts half as much to the ear as that right before it. */
    private static final float NEAR = 24;
    /** The power of a fall that is as loud as any can be. */
    private static final float MOST = 220;

    /**
     * One unbroken column of falling water.
     *
     * @param bottom the lowest block of it
     * @param body   how much water comes down, 1 for a full block of it
     * @param open   whether it can be seen from the sky
     */
    public record Column(int x, int z, int bottom, int top, float body, boolean open) {
        public int height() {
            return top - bottom + 1;
        }

        /** What it adds to the noise of a fall. A single step hardly splashes. */
        float power() {
            return body * (float) Math.pow(Math.min(40, height() - .5f), 1.2);
        }

        boolean touches(Column other) {
            return Math.abs(x - other.x) <= GAP && Math.abs(z - other.z) <= GAP && bottom <= other.top + 1 && other.bottom <= top + 1;
        }

        /** By its top, which stays where it is while the water is still on its way down. */
        public long key() {
            return BlockPos.asLong(x, top, z);
        }
    }

    /**
     * Where a fall is heard from and how much of it there is to hear.
     *
     * @param column   the column nearest to the ear
     * @param x        the nearest point of the fall, and the same for y and z
     * @param distance from the ear to that point
     * @param size     from 0 for a trickle down one step to 1 for the greatest falls
     * @param open     whether any of it can be seen from the sky
     */
    public record Heard(Column column, double x, double y, double z, double distance, float size, boolean open) { }

    private FallAcoustics() { }

    /**
     * Whether a block is water on its way down that this mod lets be heard. Ordinary water is, only where it has been given the look of a fall:
     * without that it sounds as in the game without this mod. The water of hot springs always is.
     */
    public static boolean sounds(BlockState state, boolean naturalWater) {
        if (state.is(Blocks.WATER)) {
            return naturalWater && state.getFluidState().getValue(FlowingFluid.FALLING);
        }
        return state.is(HSBlocks.HOT_STREAM.get()) && state.getValue(HotStreamBlock.FALLING);
    }

    /** Sorts columns into the falls they belong to. */
    public static List<List<Column>> falls(List<Column> columns) {
        var places = new java.util.HashMap<Long, List<Integer>>();
        for (int i = 0; i < columns.size(); i++) {
            var column = columns.get(i);
            places.computeIfAbsent(BlockPos.asLong(column.x(), 0, column.z()), place -> new ArrayList<>(1)).add(i);
        }
        var falls = new ArrayList<List<Column>>();
        var taken = new boolean[columns.size()];
        var next = new java.util.ArrayDeque<Integer>();
        for (int first = 0; first < columns.size(); first++) {
            if (taken[first]) {
                continue;
            }
            taken[first] = true;
            next.add(first);
            var fall = new ArrayList<Column>();
            while (!next.isEmpty()) {
                var column = columns.get(next.poll());
                fall.add(column);
                for (int dx = -GAP; dx <= GAP; dx++) {
                    for (int dz = -GAP; dz <= GAP; dz++) {
                        for (int i : places.getOrDefault(BlockPos.asLong(column.x() + dx, 0, column.z() + dz), List.of())) {
                            if (!taken[i] && column.touches(columns.get(i))) {
                                taken[i] = true;
                                next.add(i);
                            }
                        }
                    }
                }
            }
            falls.add(fall);
        }
        return falls;
    }

    /** A fall as heard at a place. Only the water around the nearest point makes its size, or a long cascade would roar from end to end. */
    public static Heard heard(List<Column> fall, double earX, double earY, double earZ) {
        Column nearest = null;
        double best = Double.MAX_VALUE;
        boolean open = false;
        for (var column : fall) {
            double dx = column.x() + .5 - earX;
            double dy = Mth.clamp(earY, column.bottom(), column.top() + 1) - earY;
            double dz = column.z() + .5 - earZ;
            double squared = dx * dx + dy * dy + dz * dz;
            open |= column.open();
            if (squared < best) {
                best = squared;
                nearest = column;
            }
        }
        double y = Mth.clamp(earY, nearest.bottom(), nearest.top() + 1);
        float power = 0;
        for (var column : fall) {
            float dx = column.x() - nearest.x();
            float dz = column.z() - nearest.z();
            power += column.power() / (1 + (dx * dx + dz * dz) / (NEAR * NEAR));
        }
        return new Heard(nearest, nearest.x() + .5, y, nearest.z() + .5, Math.sqrt(best), size(power), open);
    }

    public static float size(float power) {
        return (float) Mth.clamp(Math.log(Math.max(1, power)) / Math.log(MOST), 0, 1);
    }

    /** How far a fall of a size is heard. */
    public static float range(float size) {
        return Mth.lerp(size, 24, FARTHEST);
    }

    /**
     * How far it is heard where the sky is more or less shut out. The range grows and shrinks little by little, or a fall would break off at the
     * very block where the last light of the sky ends.
     *
     * @param open from 0 where no sky is seen to 1 in the open
     */
    public static float range(float size, float open) {
        float full = range(size);
        return Mth.lerp(Mth.clamp(open, 0, 1), Math.min(full, SHELTERED), full);
    }

    /** How open a place is by the light of the sky there. */
    public static float open(int skyLight) {
        return Mth.clamp(skyLight / 12f, 0, 1);
    }

    /** How loud it is close by. */
    public static float volume(float size) {
        return Mth.lerp(size, .55f, 1);
    }

    /** How close one has to be for it to be as loud as it gets. A broad fall is loud all over its foot. */
    public static float reference(float size) {
        return Mth.lerp(size, 4, 16);
    }

    /**
     * How much of a sound arrives over a distance, 1 up to the reference. Beyond that it falls off about as sound does in the open, and over the second
     * half of the range it dies away altogether, so that there is no place where it starts or stops.
     */
    public static float carry(double distance, float reference, float range) {
        if (distance >= range) {
            return 0;
        }
        float spread = distance <= reference ? 1 : (float) Math.pow(reference / distance, .8);
        float end = (float) Mth.clamp(distance / range * 2 - 1, 0, 1);
        return spread * (1 - end * end * (3 - 2 * end));
    }
}
