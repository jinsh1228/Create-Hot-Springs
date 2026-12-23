package net.createhotsprings.worldgen;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Optional;

import net.createhotsprings.spring.SpringRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

/**
 * The shore of a lake as the distance of every column from it. It is either an oval or drawn column by column, so that a lake may have bays, a
 * waist, islands, or follow the feet of the mountains round it.
 */
public sealed interface LakeOutline {
    /** Blocks to the shore, negative over the water. */
    double distance(int x, int z);

    /** The first and last columns the water may take up. */
    int minX();

    int maxX();

    int minZ();

    int maxZ();

    /** The depth of the water at a place {@code inland} blocks from the shore. */
    int depth(double inland);

    /** Blocks from the shore of an island to a place on it, 0 anywhere else. */
    default double island(int x, int z) {
        return 0;
    }

    /** An oval with a slightly uneven shore. */
    record Oval(int x, int z, int radiusX, int radiusZ, double phase) implements LakeOutline {
        @Override
        public double distance(int px, int pz) {
            double dx = (px - x) / (double) radiusX;
            double dz = (pz - z) / (double) radiusZ;
            double angle = Math.atan2(dz, dx);
            double outline = 1 + 0.09 * Math.sin(3 * angle) + 0.06 * Math.sin(5 * angle) * Math.cos(phase)
                + 0.035 * Math.sin(7 * angle) * Math.sin(phase);
            return (Math.hypot(dx, dz) - outline) * Math.min(radiusX, radiusZ);
        }

        @Override
        public int minX() {
            return x - (int) Math.ceil(radiusX * 1.19);
        }

        @Override
        public int maxX() {
            return x + (int) Math.ceil(radiusX * 1.19);
        }

        @Override
        public int minZ() {
            return z - (int) Math.ceil(radiusZ * 1.19);
        }

        @Override
        public int maxZ() {
            return z + (int) Math.ceil(radiusZ * 1.19);
        }

        @Override
        public int depth(double inland) {
            return 1 + (int) (Math.clamp(inland / Math.min(radiusX, radiusZ), 0, 1) * (AlpinePool.MAX_DEPTH - 1));
        }
    }

    /** A shore of any shape, drawn from the columns under water. */
    final class Drawn implements LakeOutline {
        /** Columns kept round the water. The ground is shaped no further out than this. */
        private static final int AROUND = 14;
        /** Islands smaller than this are left out, as nothing could stand on them. */
        private static final int LEAST_ISLAND = 21;

        private final int minX;
        private final int minZ;
        private final int maxX;
        private final int maxZ;
        private final int wide;
        private final int deep;
        private final float[] distance;
        private final boolean[] island;
        private final int columns;
        private final double inland;
        private final int hash;

        private Drawn(int minX, int minZ, int maxX, int maxZ, boolean[] water, boolean[] island, int columns) {
            this.minX = minX;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxZ = maxZ;
            this.island = island;
            this.columns = columns;
            wide = maxX - minX + 1 + 2 * AROUND;
            deep = maxZ - minZ + 1 + 2 * AROUND;
            double[] toWater = squares(water, true, wide, deep);
            double[] toLand = squares(water, false, wide, deep);
            distance = new float[water.length];
            double furthest = 0;
            for (int at = 0; at < distance.length; at++) {
                distance[at] = (float) (water[at] ? .5 - Math.sqrt(toLand[at]) : Math.sqrt(toWater[at]) - .5);
                furthest = Math.max(furthest, -distance[at]);
            }
            inland = furthest;
            hash = 31 * (31 * minX + minZ) + Arrays.hashCode(distance);
        }

        /**
         * The lake that holds together with a column, out of all those {@code wet} says are under water. {@code wet} is a square of columns row by
         * row from north to south, whose outermost columns are dry.
         */
        static Optional<Drawn> of(boolean[] wet, int fromX, int fromZ, int wide, int seed) {
            int deep = wet.length / wide;
            if (!wet[seed]) {
                return Optional.empty();
            }
            var water = flood(wet, true, wide, seed);
            var outside = flood(water, false, wide, 0);
            // What is neither water nor joined to the land round the lake is an island. Specks of land go under.
            var island = new boolean[water.length];
            for (int at = 0; at < water.length; at++) {
                if (water[at] || outside[at] || island[at]) {
                    continue;
                }
                var land = flood(water, false, wide, at);
                int size = 0;
                for (boolean dry : land) {
                    size += dry ? 1 : 0;
                }
                for (int i = 0; i < land.length; i++) {
                    if (land[i]) {
                        water[i] = size < LEAST_ISLAND;
                        island[i] = size >= LEAST_ISLAND;
                    }
                }
            }
            int x0 = wide;
            int z0 = deep;
            int x1 = 0;
            int z1 = 0;
            int columns = 0;
            for (int at = 0; at < water.length; at++) {
                if (water[at]) {
                    x0 = Math.min(x0, at % wide);
                    x1 = Math.max(x1, at % wide);
                    z0 = Math.min(z0, at / wide);
                    z1 = Math.max(z1, at / wide);
                    columns++;
                }
            }
            int across = x1 - x0 + 1 + 2 * AROUND;
            int down = z1 - z0 + 1 + 2 * AROUND;
            var cut = new boolean[across * down];
            var dry = new boolean[across * down];
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    int to = (z - z0 + AROUND) * across + x - x0 + AROUND;
                    cut[to] = water[z * wide + x];
                    dry[to] = island[z * wide + x];
                }
            }
            return Optional.of(new Drawn(fromX + x0, fromZ + z0, fromX + x1, fromZ + z1, cut, dry, columns));
        }

        /** The same shore somewhere else. */
        Drawn moved(int dx, int dz) {
            var water = new boolean[distance.length];
            for (int at = 0; at < water.length; at++) {
                water[at] = distance[at] < 0;
            }
            return new Drawn(minX + dx, minZ + dz, maxX + dx, maxZ + dz, water, island, columns);
        }

        /** The columns joined to one of the same kind, over their sides. */
        private static boolean[] flood(boolean[] wet, boolean kind, int wide, int seed) {
            var joined = new boolean[wet.length];
            var queue = new ArrayDeque<Integer>();
            joined[seed] = true;
            queue.add(seed);
            while (!queue.isEmpty()) {
                int at = queue.poll();
                int x = at % wide;
                for (int side = 0; side < 4; side++) {
                    int next = side == 0 ? at - 1 : side == 1 ? at + 1 : side == 2 ? at - wide : at + wide;
                    if (side == 0 && x == 0 || side == 1 && x == wide - 1 || next < 0 || next >= wet.length || joined[next] || wet[next] != kind) {
                        continue;
                    }
                    joined[next] = true;
                    queue.add(next);
                }
            }
            return joined;
        }

        /** The square of the distance from every column to the nearest one that is wet, or dry: first along the rows, then across them. */
        private static double[] squares(boolean[] water, boolean wet, int wide, int deep) {
            int[] along = new int[water.length];
            int far = wide + deep;
            for (int z = 0; z < deep; z++) {
                int gap = far;
                for (int x = 0; x < wide; x++) {
                    gap = water[z * wide + x] == wet ? 0 : Math.min(far, gap + 1);
                    along[z * wide + x] = gap;
                }
                gap = far;
                for (int x = wide - 1; x >= 0; x--) {
                    gap = water[z * wide + x] == wet ? 0 : Math.min(far, gap + 1);
                    along[z * wide + x] = Math.min(along[z * wide + x], gap);
                }
            }
            double[] squares = new double[water.length];
            for (int x = 0; x < wide; x++) {
                for (int z = 0; z < deep; z++) {
                    double best = Double.POSITIVE_INFINITY;
                    for (int step = 0; step < deep && step * step < best; step++) {
                        if (z - step >= 0) {
                            best = Math.min(best, step * step + Mth.square((double) along[(z - step) * wide + x]));
                        }
                        if (z + step < deep) {
                            best = Math.min(best, step * step + Mth.square((double) along[(z + step) * wide + x]));
                        }
                    }
                    squares[z * wide + x] = best;
                }
            }
            return squares;
        }

        /** Blocks from the shore to the place furthest from it. */
        double inland() {
            return inland;
        }

        /** How many columns are under water. */
        public int columns() {
            return columns;
        }

        /** The place furthest from the shore, as near as can be to {@code x} and {@code z} among those that are nearly as far. */
        BlockPos middle(int x, int z, int y) {
            BlockPos best = null;
            for (int at = 0; at < distance.length; at++) {
                if (distance[at] <= Math.min(-.5, .5 - .85 * inland)) {
                    var place = new BlockPos(minX - AROUND + at % wide, y, minZ - AROUND + at / wide);
                    if (best == null || Math.hypot(place.getX() - x, place.getZ() - z) < Math.hypot(best.getX() - x, best.getZ() - z)) {
                        best = place;
                    }
                }
            }
            return best;
        }

        @Override
        public double distance(int x, int z) {
            int i = x - minX + AROUND;
            int k = z - minZ + AROUND;
            int ni = Math.clamp(i, 0, wide - 1);
            int nk = Math.clamp(k, 0, deep - 1);
            double near = distance[nk * wide + ni];
            return ni == i && nk == k ? near : near + Math.hypot(i - ni, k - nk);
        }

        @Override
        public int minX() {
            return minX;
        }

        @Override
        public int maxX() {
            return maxX;
        }

        @Override
        public int minZ() {
            return minZ;
        }

        @Override
        public int maxZ() {
            return maxZ;
        }

        @Override
        public int depth(double inland) {
            // A narrow lake has steeper sides than a broad one, but never a cliff right under the shore.
            return 1 + Math.min(AlpinePool.MAX_DEPTH - 1, (int) (inland / Math.max(1.6, this.inland / (AlpinePool.MAX_DEPTH - .5))));
        }

        @Override
        public double island(int x, int z) {
            int i = x - minX + AROUND;
            int k = z - minZ + AROUND;
            return i >= 0 && k >= 0 && i < wide && k < deep && island[k * wide + i] ? distance[k * wide + i] : 0;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Drawn drawn && hash == drawn.hash && minX == drawn.minX && minZ == drawn.minZ && maxX == drawn.maxX
                && maxZ == drawn.maxZ && Arrays.equals(distance, drawn.distance);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public String toString() {
            return "Drawn[" + minX + ".." + maxX + ", " + minZ + ".." + maxZ + ", " + columns + " columns]";
        }
    }

    /** The shapes of the lakes that do not follow the ground. */
    enum Form {
        /** One round basin. */
        OVAL,
        /** Two basins that have run into each other, with a waist between them. */
        GOURD,
        /** A bow round a spur of the mountain. */
        CRESCENT,
        /** A basin with bays on every side. */
        BAYS,
        /** A basin with an island or two. */
        ISLANDS;

        private static final Form[] ANY = { OVAL, GOURD, GOURD, CRESCENT, CRESCENT, BAYS, BAYS, ISLANDS, ISLANDS };

        /** A small lake has no room for bays. */
        public static Form any(RandomSource random, int radius) {
            var form = ANY[random.nextInt(ANY.length)];
            return form == BAYS && radius < 26 ? GOURD : form;
        }

        /**
         * Draws a lake of this shape about as large as an oval of the given radii. Its western shore touches {@code vent}, so that a lake may take
         * any shape over the spring that feeds it.
         */
        public Drawn draw(BlockPos vent, int radiusX, int radiusZ, RandomSource random) {
            int half = AlpinePool.MAX_WIDTH / 2 + 2;
            int wide = 2 * half + 1;
            double[][] basins = basins(random);
            double[][] islands = islands(random);
            double shiftX = random.nextDouble() * 1000;
            double shiftZ = random.nextDouble() * 1000;
            var wet = new boolean[wide * wide];
            int seed = 0;
            double deepest = Double.POSITIVE_INFINITY;
            for (int k = 1; k < wide - 1; k++) {
                for (int i = 1; i < wide - 1; i++) {
                    // Everything is laid out for a circle of radius 1 and stretched afterwards.
                    double x = (i - half) / (double) radiusX;
                    double z = (k - half) / (double) radiusZ;
                    double shore = Double.POSITIVE_INFINITY;
                    for (double[] basin : basins) {
                        shore = join(shore, Math.hypot(x - basin[0], z - basin[1]) - basin[2]);
                    }
                    double uneven = .1 * wave(shiftX + i / 11.0, shiftZ + k / 11.0) + .045 * wave(shiftZ + i / 4.6, shiftX + k / 4.6);
                    shore += uneven;
                    for (double[] land : islands) {
                        shore = Math.max(shore, land[2] - Math.hypot(x - land[0], z - land[1]) - .8 * uneven);
                    }
                    wet[k * wide + i] = shore < 0;
                    if (shore < deepest) {
                        deepest = shore;
                        seed = k * wide + i;
                    }
                }
            }
            var drawn = Drawn.of(wet, -half, -half, wide, seed).orElseThrow();
            // The vent stands on the western shore, in the row where the water begins furthest west of the middle.
            int row = 0;
            int west = Integer.MAX_VALUE;
            for (int z = drawn.minZ(); z <= drawn.maxZ(); z++) {
                int x = drawn.minX();
                while (x <= drawn.maxX() && drawn.distance(x, z) >= 0) {
                    x++;
                }
                int away = 2 * x + Math.abs(z);
                if (away < west) {
                    west = away;
                    row = z;
                }
            }
            int x = drawn.minX();
            while (drawn.distance(x, row) >= 0) {
                x++;
            }
            return drawn.moved(vent.getX() + 1 - x, vent.getZ() - row);
        }

        /** Circles that make up the water: x, z and radius. */
        private double[][] basins(RandomSource random) {
            double turn = random.nextDouble() * Math.PI * 2;
            return switch (this) {
                case OVAL, ISLANDS -> new double[][] { { 0, 0, this == OVAL ? .95 : 1.02 } };
                case GOURD -> {
                    double small = .4 + .14 * random.nextDouble();
                    double x = Math.cos(turn);
                    double z = Math.sin(turn);
                    yield new double[][] { { -.4 * x, -.4 * z, .66 }, { .62 * x, .62 * z, small } };
                }
                case CRESCENT -> {
                    var bow = new double[13][];
                    double span = Math.toRadians(190 + 50 * random.nextDouble());
                    for (int i = 0; i < bow.length; i++) {
                        double part = i / (bow.length - 1.0) - .5;
                        double angle = turn + part * span;
                        // Broad in the middle of the bow, narrow at its horns.
                        bow[i] = new double[] { .66 * Math.cos(angle), .66 * Math.sin(angle), .4 - .5 * part * part * 1.7 };
                    }
                    yield bow;
                }
                case BAYS -> {
                    // Broad and narrow bays at uneven distances, so that they do not stand round the middle like the points of a star.
                    int bays = 4 + random.nextInt(2);
                    var basins = new double[bays + 2][];
                    basins[0] = new double[] { 0, 0, .46 };
                    basins[1] = new double[] { .3 * Math.cos(turn + 1), .3 * Math.sin(turn + 1), .44 };
                    for (int i = 0; i < bays; i++) {
                        double angle = turn + (i + .85 * random.nextDouble()) * 2 * Math.PI / bays;
                        double size = .15 + .23 * random.nextDouble();
                        double out = .94 - size - .2 * random.nextDouble();
                        basins[i + 2] = new double[] { out * Math.cos(angle), out * Math.sin(angle), size };
                    }
                    yield basins;
                }
            };
        }

        /** Circles left dry in the water. */
        private double[][] islands(RandomSource random) {
            if (this != ISLANDS) {
                return new double[0][];
            }
            double turn = random.nextDouble() * Math.PI * 2;
            var large = new double[] { .3 * Math.cos(turn), .3 * Math.sin(turn), .2 + .1 * random.nextDouble() };
            if (random.nextInt(3) == 0) {
                return new double[][] { large };
            }
            double other = turn + Math.PI * (.75 + .5 * random.nextDouble());
            return new double[][] { large, { .5 * Math.cos(other), .5 * Math.sin(other), .12 + .05 * random.nextDouble() } };
        }
    }

    /** The nearer of two shores, rounded where they meet. */
    private static double join(double a, double b) {
        if (a == Double.POSITIVE_INFINITY) {
            return b;
        }
        double t = Math.clamp(.5 + .5 * (b - a) / .22, 0, 1);
        return Mth.lerp(t, b, a) - .22 * t * (1 - t);
    }

    /** -1 to 1, smooth from one whole number to the next. */
    static double wave(double x, double z) {
        int cx = Mth.floor(x);
        int cz = Mth.floor(z);
        return Mth.lerp2(Mth.smoothstep(x - cx), Mth.smoothstep(z - cz), corner(cx, cz), corner(cx + 1, cz), corner(cx, cz + 1), corner(cx + 1, cz + 1));
    }

    private static double corner(int x, int z) {
        long mixed = BlockPos.asLong(x, 17, z) * 0x9E3779B97F4A7C15L;
        mixed = (mixed ^ mixed >>> 29) * 0xBF58476D1CE4E5B9L;
        return ((mixed ^ mixed >>> 32) >>> 11) * 0x1.0p-52 - 1;
    }
}
