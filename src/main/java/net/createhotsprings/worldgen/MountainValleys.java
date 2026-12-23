package net.createhotsprings.worldgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Finds the valleys between the mountains of a world: ground that has clearly higher ground on both sides in nearly every direction. The
 * heights come from the depth noise of the climate, so nothing is loaded or generated, and any terrain that keeps to that noise is read
 * as it is. Of the valleys near each other only the best is chosen, so the chosen ones never lie side by side.
 */
public final class MountainValleys {
    /** Blocks between the places the height is read at. */
    public static final int STEP = 16;
    private static final int CELLS = 32;
    private static final int TILE = CELLS * STEP;
    /** Steps the mountains may be away from the ground between them. */
    private static final int REACH = 14;
    /** Steps the mountains may be away from a lake between them. */
    private static final int FLANK = 8;
    /** Steps around a place that must hold enough of the valley. */
    private static final int AROUND = 6;
    private static final int BLUR = 2;
    private static final int HALO = AROUND + BLUR;
    /** How far the mountains rise over the middle of a valley, and over its edge, in blocks. */
    private static final double DEEP = 24;
    private static final double EDGE = 9;
    /** How many places of the valley there must be around, and how many of them deep. */
    private static final int LEAST = 22;
    private static final int LEAST_DEEP = 8;
    /** A chosen valley has at least this many places. */
    private static final int LEAST_PLACES = 52;
    /** Mountains count that rise this many blocks over the middle within so many steps, and they must do so on so many of eight sides. */
    private static final double RISE = 26;
    private static final int SIGHT = 19;
    private static final int LEAST_SIDES = 6;
    private static final int CACHED = 1024;
    /** Steps across a square that offers one valley at most, and the least distance between the middles of two chosen ones. */
    private static final int REGION = 64;
    /** Steps a chosen valley reaches from its middle. */
    private static final int EXTENT = 16;
    /** The least distance between the middles of two chosen valleys, in blocks. */
    public static final int APART = REGION * STEP;
    /** The furthest a chosen valley reaches from its middle, in blocks. */
    public static final int REACHES = EXTENT * STEP;
    private static final float[] NONE = new float[0];
    private static final double[] KERNEL = { .038, .238, .448, .238, .038 };
    private static final int[][] SIDES = { { 1, 0 }, { 1, 1 }, { 0, 1 }, { -1, 1 }, { -1, 0 }, { -1, -1 }, { 0, -1 }, { 1, -1 } };
    private static final int[][] AXES = { { 1, 0 }, { 0, 1 }, { 1, 1 }, { 1, -1 } };

    /** One for each thread, as what it keeps in between is not shared. */
    private final ThreadLocal<DensityFunction> depth;
    private final double lowest;
    private final double blocksPerDepth;
    private final Map<Long, float[]> heights = new ConcurrentHashMap<>();
    private final Map<Long, float[]> hollows = new ConcurrentHashMap<>();
    private final Map<Long, Optional<Site>> offered = new ConcurrentHashMap<>();
    private final Map<Long, Optional<Valley>> chosen = new ConcurrentHashMap<>();
    private final Map<Long, float[]> valleys = new ConcurrentHashMap<>();

    /** The best place of a square, on the grid. */
    private record Site(int i, int k, int score) {
        boolean better(Site other) {
            return score != other.score ? score > other.score : i != other.i ? i > other.i : k > other.k;
        }

        double distance(Site other) {
            return Math.hypot(i - other.i, k - other.k);
        }
    }

    /** A chosen valley: its middle and the places on the grid that hang together with it. */
    private record Valley(Site middle, Set<Long> places) { }

    /** {@code lowest} is the lowest ground, in blocks, that is not left to the rivers and the sea. */
    public MountainValleys(DensityFunction depth, double lowest) {
        this.depth = ThreadLocal.withInitial(() -> remembering(depth));
        this.lowest = lowest;
        double fall = sample(0, 64, 0) - sample(0, 128, 0);
        blocksPerDepth = fall > 1e-6 ? 64 / fall : 0;
    }

    private double sample(int x, int y, int z) {
        return depth.get().compute(new DensityFunction.SinglePointContext(x, y, z));
    }

    /**
     * The same function, but every part of it that is used more than once is worked out once for each place. The splines of terrain mods ask
     * for the same few noises hundreds of times over.
     */
    private static DensityFunction remembering(DensityFunction function) {
        Map<DensityFunction, DensityFunction> shared = new HashMap<>();
        return TerrainDensity.with(function, part -> shared.computeIfAbsent(part, Last::new)).orElse(function);
    }

    /** Whether the column belongs to a valley. */
    public boolean contains(int x, int z) {
        int tileX = Math.floorDiv(x, TILE);
        int tileZ = Math.floorDiv(z, TILE);
        long key = ChunkPos.asLong(tileX, tileZ);
        var field = remember(valleys, key, () -> select(tileX, tileZ));
        if (field.length == 0) {
            return false;
        }
        double u = (x - tileX * TILE) / (double) STEP;
        double v = (z - tileZ * TILE) / (double) STEP;
        int i = (int) u;
        int k = (int) v;
        int row = CELLS + 1;
        return Mth.lerp2(u - i, v - k, field[k * row + i], field[k * row + i + 1], field[(k + 1) * row + i], field[(k + 1) * row + i + 1]) > EDGE;
    }

    /** Threads that need the same thing wait for the first one to work it out. What is made only asks the maps declared before its own. */
    private static <T> T remember(Map<Long, T> cache, long key, Supplier<T> make) {
        var known = cache.get(key);
        if (known != null) {
            return known;
        }
        if (cache.size() >= CACHED) {
            cache.clear();
        }
        return cache.computeIfAbsent(key, missing -> make.get());
    }

    /** The middle of the chosen valley of the square of {@link #APART} blocks a place lies in. */
    public Optional<BlockPos> middle(int x, int z) {
        return chosen(Math.floorDiv(x, APART), Math.floorDiv(z, APART))
            .map(valley -> new BlockPos(valley.middle().i() * STEP, 0, valley.middle().k() * STEP));
    }

    /** The middle of the chosen valley whose square of {@code half} blocks to every side holds a place. */
    public Optional<BlockPos> near(int x, int z, int half) {
        int regionX = Math.floorDiv(x, APART);
        int regionZ = Math.floorDiv(z, APART);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                var middle = middle((regionX + dx) * APART, (regionZ + dz) * APART)
                    .filter(at -> x >= at.getX() - half && x < at.getX() + half && z >= at.getZ() - half && z < at.getZ() + half);
                if (middle.isPresent()) {
                    return middle;
                }
            }
        }
        return Optional.empty();
    }

    /**
     * How far the ground rises on both sides of a place within {@link #FLANK} steps, looking along the two axes across the valley. Unlike a valley
     * that is chosen, this may be a narrow one, and need not be closed at its ends.
     */
    public double between(int x, int z) {
        int i = Math.floorDiv(x + STEP / 2, STEP);
        int k = Math.floorDiv(z + STEP / 2, STEP);
        double here = height(i, k);
        if (here < lowest) {
            return 0;
        }
        double first = 0;
        double second = 0;
        for (int[] axis : AXES) {
            int steps = (int) Math.round(FLANK / Math.hypot(axis[0], axis[1]));
            double ahead = here;
            double behind = here;
            for (int step = 1; step <= steps; step++) {
                ahead = Math.max(ahead, height(i + axis[0] * step, k + axis[1] * step));
                behind = Math.max(behind, height(i - axis[0] * step, k - axis[1] * step));
            }
            double rise = Math.min(ahead, behind) - here;
            second = Math.max(second, Math.min(first, rise));
            first = Math.max(first, rise);
        }
        return second;
    }

    /** The rise over a place on the grid wherever it is part of any valley. */
    private float hollow(int i, int k) {
        int tileX = Math.floorDiv(i, CELLS);
        int tileZ = Math.floorDiv(k, CELLS);
        var field = remember(hollows, ChunkPos.asLong(tileX, tileZ), () -> survey(tileX, tileZ));
        return field.length == 0 ? 0 : field[Math.floorMod(k, CELLS) * CELLS + Math.floorMod(i, CELLS)];
    }

    private Optional<Site> offered(int regionX, int regionZ) {
        return remember(offered, ChunkPos.asLong(regionX, regionZ), () -> {
            Site best = null;
            for (int i = regionX * REGION; i < (regionX + 1) * REGION; i += 2) {
                for (int k = regionZ * REGION; k < (regionZ + 1) * REGION; k += 2) {
                    if (hollow(i, k) <= EDGE) {
                        continue;
                    }
                    int score = 0;
                    for (int dx = -EXTENT / 2; dx <= EXTENT / 2; dx += 2) {
                        for (int dz = -EXTENT / 2; dz <= EXTENT / 2; dz += 2) {
                            double rise = hollow(i + dx, k + dz);
                            score += rise > DEEP ? 3 : rise > EDGE ? 2 : 0;
                        }
                    }
                    var site = new Site(i, k, score);
                    if ((best == null || site.better(best)) && enclosed(i, k)) {
                        best = site;
                    }
                }
            }
            return Optional.ofNullable(best);
        });
    }

    /** Whether mountains rise around a place on nearly every side, not only across the valley. */
    private boolean enclosed(int i, int k) {
        double floor = height(i, k);
        int sides = 0;
        for (int[] side : SIDES) {
            for (int far = 2; far <= SIGHT; far++) {
                double length = Math.hypot(side[0], side[1]);
                if (height(i + (int) Math.round(side[0] * far / length), k + (int) Math.round(side[1] * far / length)) >= floor + RISE) {
                    sides++;
                    break;
                }
            }
        }
        return sides >= LEAST_SIDES;
    }

    private Optional<Valley> chosen(int regionX, int regionZ) {
        return remember(chosen, ChunkPos.asLong(regionX, regionZ), () -> {
            var site = offered(regionX, regionZ);
            for (int dx = -1; dx <= 1 && site.isPresent(); dx++) {
                for (int dz = -1; dz <= 1 && site.isPresent(); dz++) {
                    var middle = site.get();
                    if ((dx != 0 || dz != 0) && offered(regionX + dx, regionZ + dz)
                        .filter(other -> other.distance(middle) < REGION && other.better(middle)).isPresent()) {
                        site = Optional.empty();
                    }
                }
            }
            return site.map(middle -> new Valley(middle, spread(middle))).filter(valley -> valley.places().size() >= LEAST_PLACES);
        });
    }

    /** The places that hang together with the middle of a valley, no further from it than a valley may reach. */
    private Set<Long> spread(Site middle) {
        var places = new HashSet<Long>();
        var queue = new ArrayDeque<int[]>();
        places.add(ChunkPos.asLong(middle.i(), middle.k()));
        queue.add(new int[] { middle.i(), middle.k() });
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            for (int[] step : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
                int i = at[0] + step[0];
                int k = at[1] + step[1];
                if (Math.hypot(i - middle.i(), k - middle.k()) <= EXTENT && hollow(i, k) > EDGE && places.add(ChunkPos.asLong(i, k))) {
                    queue.add(new int[] { i, k });
                }
            }
        }
        return places;
    }

    /** The rises of a square and its far edges, held at the edge of a valley where none was chosen. */
    private float[] select(int tileX, int tileZ) {
        var near = new ArrayList<Valley>();
        int regionX = Math.floorDiv(tileX * CELLS, REGION);
        int regionZ = Math.floorDiv(tileZ * CELLS, REGION);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                chosen(regionX + dx, regionZ + dz).ifPresent(near::add);
            }
        }
        float[] field = new float[(CELLS + 1) * (CELLS + 1)];
        boolean any = false;
        for (int k = 0; k <= CELLS && !near.isEmpty(); k++) {
            for (int i = 0; i <= CELLS; i++) {
                long place = ChunkPos.asLong(tileX * CELLS + i, tileZ * CELLS + k);
                boolean inside = near.stream().anyMatch(valley -> valley.places().contains(place));
                float rise = hollow(tileX * CELLS + i, tileZ * CELLS + k);
                field[k * (CELLS + 1) + i] = inside ? rise : Math.min(rise, (float) EDGE);
                any |= inside;
            }
        }
        return any ? field : NONE;
    }

    /** About how high the ground lies at a place on the grid, before the finer noise. */
    private float height(int i, int k) {
        int tileX = Math.floorDiv(i, CELLS);
        int tileZ = Math.floorDiv(k, CELLS);
        var tile = remember(heights, ChunkPos.asLong(tileX, tileZ), () -> {
            float[] values = new float[CELLS * CELLS];
            for (int n = 0; n < values.length; n++) {
                values[n] = (float) (64 + blocksPerDepth * sample((tileX * CELLS + n % CELLS) * STEP, 64, (tileZ * CELLS + n / CELLS) * STEP));
            }
            return values;
        });
        return tile[Math.floorMod(k, CELLS) * CELLS + Math.floorMod(i, CELLS)];
    }

    /** How far the mountains rise over each place of a square, 0 outside the valleys. */
    private float[] survey(int tileX, int tileZ) {
        int wide = CELLS + 2 * HALO;
        int span = wide + 2 * REACH;
        int firstX = tileX * CELLS - HALO - REACH;
        int firstZ = tileZ * CELLS - HALO - REACH;
        float[] ground = new float[span * span];
        float low = Float.POSITIVE_INFINITY;
        float high = Float.NEGATIVE_INFINITY;
        for (int k = 0; k < span; k++) {
            for (int i = 0; i < span; i++) {
                float height = height(firstX + i, firstZ + k);
                ground[k * span + i] = height;
                low = Math.min(low, height);
                high = Math.max(high, height);
            }
        }
        if (high < lowest + DEEP || high - low < DEEP) {
            return NONE;
        }
        double[] sunk = new double[wide * wide];
        for (int k = 0; k < wide; k++) {
            for (int i = 0; i < wide; i++) {
                sunk[k * wide + i] = sunk(ground, span, i + REACH, k + REACH);
            }
        }
        sunk = blur(sunk, wide);
        float[] field = new float[CELLS * CELLS];
        boolean any = false;
        for (int k = 0; k < CELLS; k++) {
            for (int i = 0; i < CELLS; i++) {
                double value = sunk[(k + HALO) * wide + i + HALO];
                if (value > 0 && broad(sunk, wide, i + HALO, k + HALO)) {
                    field[k * CELLS + i] = (float) value;
                    any |= value > EDGE;
                }
            }
        }
        return any ? field : NONE;
    }

    /** The rise to the lower side of the valley, looking along three of the four axes: the open ends of a long valley do not count. */
    private double sunk(float[] ground, int span, int i, int k) {
        double here = ground[k * span + i];
        if (here < lowest) {
            return 0;
        }
        double[] rises = new double[AXES.length];
        for (int axis = 0; axis < AXES.length; axis++) {
            int dx = AXES[axis][0];
            int dz = AXES[axis][1];
            int steps = (int) Math.round(REACH / Math.hypot(dx, dz));
            double ahead = here;
            double behind = here;
            for (int step = 1; step <= steps; step++) {
                ahead = Math.max(ahead, ground[(k + dz * step) * span + i + dx * step]);
                behind = Math.max(behind, ground[(k - dz * step) * span + i - dx * step]);
            }
            rises[axis] = Math.min(ahead, behind) - here;
        }
        Arrays.sort(rises);
        return rises[1];
    }

    private static double[] blur(double[] values, int wide) {
        double[] once = new double[values.length];
        double[] twice = new double[values.length];
        for (int k = 0; k < wide; k++) {
            for (int i = 0; i < wide; i++) {
                for (int n = -BLUR; n <= BLUR; n++) {
                    once[k * wide + i] += KERNEL[n + BLUR] * values[k * wide + Math.clamp(i + n, 0, wide - 1)];
                }
            }
        }
        for (int k = 0; k < wide; k++) {
            for (int i = 0; i < wide; i++) {
                for (int n = -BLUR; n <= BLUR; n++) {
                    twice[k * wide + i] += KERNEL[n + BLUR] * once[Math.clamp(k + n, 0, wide - 1) * wide + i];
                }
            }
        }
        return twice;
    }

    /** Leaves out clefts and hollows too small or too shallow to hold a landscape of their own. */
    private static boolean broad(double[] sunk, int wide, int i, int k) {
        int valley = 0;
        int deep = 0;
        for (int dz = -AROUND; dz <= AROUND; dz++) {
            for (int dx = -AROUND; dx <= AROUND; dx++) {
                if (dx * dx + dz * dz <= AROUND * AROUND) {
                    double value = sunk[(k + dz) * wide + i + dx];
                    valley += value > EDGE ? 1 : 0;
                    deep += value > DEEP ? 1 : 0;
                }
            }
        }
        return valley >= LEAST && deep >= LEAST_DEEP;
    }

    /** Keeps the value of the last place it was asked for. */
    private static final class Last implements DensityFunction.SimpleFunction {
        private final DensityFunction wrapped;
        private boolean filled;
        private int x;
        private int y;
        private int z;
        private double value;

        Last(DensityFunction wrapped) {
            this.wrapped = wrapped;
        }

        @Override
        public double compute(FunctionContext at) {
            if (!filled || at.blockX() != x || at.blockY() != y || at.blockZ() != z) {
                value = wrapped.compute(at);
                x = at.blockX();
                y = at.blockY();
                z = at.blockZ();
                filled = true;
            }
            return value;
        }

        @Override
        public double minValue() {
            return wrapped.minValue();
        }

        @Override
        public double maxValue() {
            return wrapped.maxValue();
        }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            return wrapped.codec();
        }
    }
}
