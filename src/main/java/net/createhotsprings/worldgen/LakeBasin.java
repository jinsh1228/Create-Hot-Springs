package net.createhotsprings.worldgen;

import java.util.ArrayDeque;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Lakes that fill the ground as they find it. The water rises in a hollow between mountains until its shore runs along the feet of the slopes;
 * only where the valley is open does a low bank hold it. Everything follows from the noise terrain, and nothing is loaded.
 */
public final class LakeBasin {
    /** What is asked of a lake: how many columns it covers, how far it may reach from its lowest place and how high its banks may be. */
    public record Wish(int least, int most, int reach, int banks, double natural) { }

    /** Between mountains, and on the floor of a hell valley. */
    public static final Wish VALLEY = new Wish(850, 4200, 47, 11, .55);
    public static final Wish FLOOR = new Wish(420, 1900, 34, 7, .3);

    /** A lake that fits: its shore, the place its spring rises on the western side, and its middle, both at the height of the water. */
    public record Basin(LakeOutline.Drawn outline, BlockPos vent, BlockPos centre) { }

    /** Where a lake may lie: how many blocks a place is inside the ground it is given. */
    public interface Bounds {
        double room(int x, int z);

        default boolean open(int x, int z) {
            return room(x, z) > 0;
        }
    }

    /** Blocks between the places the first look at the ground is taken at, which are those the noise of the terrain is worked out at. */
    private static final int COARSE = 4;
    /** Most a lake rises over its lowest ground. */
    private static final int DEEPEST = 13;
    /** Blocks the shore is smoothed over. */
    private static final int SMOOTH = 3;
    private static final double CLOSED = 1000;
    /** Blocks over which the ground is taken to rise toward the end of the room for a lake. */
    private static final double END = 14;

    private final IntBinaryOperator terrain;
    private final Bounds bounds;
    private final Wish wish;
    private final int x;
    private final int z;
    private final double shiftX;
    private final double shiftZ;

    private LakeBasin(IntBinaryOperator terrain, Bounds bounds, Wish wish, int x, int z, RandomSource random) {
        this.terrain = terrain;
        this.bounds = bounds;
        this.wish = wish;
        this.x = x;
        this.z = z;
        shiftX = random.nextInt(4096);
        shiftZ = random.nextInt(4096);
    }

    /** The lake about the lowest ground near a place, if the ground holds one. */
    public static Optional<Basin> find(IntBinaryOperator terrain, Bounds bounds, Wish wish, int x, int z, RandomSource random) {
        int lowX = x;
        int lowZ = z;
        int low = Integer.MAX_VALUE;
        for (int dx = -24; dx <= 24; dx += 8) {
            for (int dz = -24; dz <= 24; dz += 8) {
                if (bounds.open(x + dx, z + dz)) {
                    int height = terrain.applyAsInt(x + dx, z + dz);
                    if (height < low) {
                        low = height;
                        lowX = x + dx;
                        lowZ = z + dz;
                    }
                }
            }
        }
        return low == Integer.MAX_VALUE ? Optional.empty() : new LakeBasin(terrain, bounds, wish, lowX, lowZ, random).fill(low);
    }

    /** The ground as the water sees it. It rises toward the furthest a lake may reach, so that the lake ends in a round bay there. */
    private double ground(int px, int pz) {
        double room = bounds.room(px, pz);
        if (room <= 0) {
            return CLOSED;
        }
        double out = Math.hypot(px - x, pz - z) / wish.reach();
        if (out >= 1) {
            return CLOSED;
        }
        double uneven = LakeOutline.wave(shiftX + px / 19.0, shiftZ + pz / 19.0);
        double end = Math.clamp(Math.max((out + .1 * uneven - .72) / .28, 1 - room / (END + 6 * uneven)), 0, 1);
        return terrain.applyAsInt(px, pz) + 34 * end * end + 1.3 * LakeOutline.wave(shiftZ + px / 7.0, shiftX + pz / 7.0);
    }

    private Optional<Basin> fill(int low) {
        int side = 2 * (wish.reach() / COARSE + 3) + 1;
        double[] coarse = new double[side * side];
        int[] bare = new int[side * side];
        for (int at = 0; at < coarse.length; at++) {
            int px = x + (at % side - side / 2) * COARSE;
            int pz = z + (at / side - side / 2) * COARSE;
            coarse[at] = ground(px, pz);
            bare[at] = terrain.applyAsInt(px, pz);
        }
        int best = 0;
        double bestScore = 0;
        for (int level = low + 3; level <= low + DEEPEST; level++) {
            double score = score(coarse, bare, side, level);
            if (score > bestScore) {
                bestScore = score;
                best = level;
            }
        }
        return bestScore <= 0 ? Optional.empty() : draw(best);
    }

    /** How good a lake the water makes at a height: large, and held by the ground rather than by banks. 0 where it does not do at all. */
    private double score(double[] ground, int[] bare, int side, int level) {
        var wet = new boolean[ground.length];
        var queue = new ArrayDeque<Integer>();
        int start = side * side / 2;
        if (ground[start] > level) {
            return 0;
        }
        wet[start] = true;
        queue.add(start);
        int columns = 0;
        int shores = 0;
        int held = 0;
        while (!queue.isEmpty()) {
            int at = queue.poll();
            columns += COARSE * COARSE;
            for (int next : new int[] { at - 1, at + 1, at - side, at + side }) {
                if (wet[next]) {
                    continue;
                }
                if (ground[next] <= level) {
                    wet[next] = true;
                    queue.add(next);
                    continue;
                }
                shores++;
                held += bare[next] >= level - 1 ? 1 : 0;
                if (bare[next] < level - wish.banks()) {
                    return 0;
                }
            }
        }
        double share = held / (double) shores;
        if (columns < wish.least() || columns > wish.most() || share < wish.natural()) {
            return 0;
        }
        return share * 2 + Math.min(1, columns / (.6 * wish.most()));
    }

    private Optional<Basin> draw(int level) {
        int half = wish.reach() + 2;
        int wide = 2 * half + 1;
        double[] ground = new double[wide * wide];
        for (int at = 0; at < ground.length; at++) {
            // Walls next to the water must not push its shore away, only decide which side of it a column is on.
            ground[at] = Math.clamp(ground(x - half + at % wide, z - half + at / wide) - level, -6, 6);
        }
        ground = blur(blur(ground, wide), wide);
        var wet = new boolean[ground.length];
        for (int k = 1; k < wide - 1; k++) {
            for (int i = 1; i < wide - 1; i++) {
                wet[k * wide + i] = ground[k * wide + i] < .5;
            }
        }
        int seed = half * wide + half;
        var drawn = LakeOutline.Drawn.of(wet, x - half, z - half, wide, seed);
        if (drawn.isEmpty() || drawn.get().columns() < wish.least() || drawn.get().inland() < 7
            || drawn.get().maxX() - drawn.get().minX() >= AlpinePool.MAX_WIDTH || drawn.get().maxZ() - drawn.get().minZ() >= AlpinePool.MAX_WIDTH) {
            return Optional.empty();
        }
        var outline = drawn.get();
        long sumX = 0;
        long sumZ = 0;
        BlockPos vent = null;
        int bestScore = Integer.MAX_VALUE;
        for (int pz = outline.minZ(); pz <= outline.maxZ(); pz++) {
            for (int px = outline.minX(); px <= outline.maxX(); px++) {
                if (outline.distance(px, pz) >= 0) {
                    continue;
                }
                sumX += px;
                sumZ += pz;
                if (outline.distance(px - 1, pz) < 0 || outline.island(px - 1, pz) > 0) {
                    continue;
                }
                // The spring rises at the foot of a slope, not out of a bank.
                int score = 3 * Math.abs(terrain.applyAsInt(px - 4, pz) - level - 3) + Math.abs(pz - z) / 4;
                if (score < bestScore) {
                    bestScore = score;
                    vent = new BlockPos(px - 1, level, pz);
                }
            }
        }
        var middle = outline.middle((int) (sumX / outline.columns()), (int) (sumZ / outline.columns()), level);
        return Optional.of(new Basin(outline, vent, middle));
    }

    private static double[] blur(double[] values, int wide) {
        double[] once = new double[values.length];
        double[] twice = new double[values.length];
        int deep = values.length / wide;
        for (int k = 0; k < deep; k++) {
            for (int i = 0; i < wide; i++) {
                for (int n = -SMOOTH; n <= SMOOTH; n++) {
                    once[k * wide + i] += values[k * wide + Mth.clamp(i + n, 0, wide - 1)] / (2 * SMOOTH + 1);
                }
            }
        }
        for (int k = 0; k < deep; k++) {
            for (int i = 0; i < wide; i++) {
                for (int n = -SMOOTH; n <= SMOOTH; n++) {
                    twice[k * wide + i] += once[Mth.clamp(k + n, 0, deep - 1) * wide + i] / (2 * SMOOTH + 1);
                }
            }
        }
        return twice;
    }

    /** Whether mountains rise on both sides of a lake across at least two of four axes, beyond its shore. */
    static boolean enclosed(IntBinaryOperator terrain, Basin basin, int rise) {
        int level = basin.centre().getY();
        int[][] axes = { { 1, 0 }, { 0, 1 }, { 1, 1 }, { 1, -1 } };
        int across = 0;
        for (int[] axis : axes) {
            boolean both = true;
            for (int way = -1; way <= 1 && both; way += 2) {
                boolean high = false;
                for (int far = 32; far <= 144 && !high; far += 16) {
                    double length = Math.hypot(axis[0], axis[1]);
                    high = terrain.applyAsInt(basin.centre().getX() + (int) Math.round(way * axis[0] * far / length),
                        basin.centre().getZ() + (int) Math.round(way * axis[1] * far / length)) >= level + rise;
                }
                both = high;
            }
            across += both ? 1 : 0;
        }
        return across >= 2;
    }

    /** Checks at once whether the whole of a lake lies inside a square, with room for its banks. */
    public static boolean inside(LakeOutline outline, int minX, int minZ, int size, int margin) {
        return outline.minX() >= minX + margin && outline.minZ() >= minZ + margin && outline.maxX() < minX + size - margin
            && outline.maxZ() < minZ + size - margin;
    }
}
