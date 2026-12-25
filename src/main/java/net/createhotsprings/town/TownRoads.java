package net.createhotsprings.town;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.util.RandomSource;

/** Streets that wind along the ground from a source square, with steps wherever the ground rises. */
final class TownRoads {
    /** The steepest street: one step every other block. */
    private static final double GRADE = 0.5;
    /** Grid of the route search. */
    private static final int STEP = 8;
    private static final int NODES = TownGrid.SIZE / STEP + 1;

    /** One street. Points lie about a block apart. */
    record Road(double[] x, double[] z, double[] level, double half, byte kind) {
        int length() {
            return x.length;
        }

        /** Unit direction of travel. */
        double[] heading(int i) {
            int a = Math.max(0, i - 3);
            int b = Math.min(length() - 1, i + 3);
            double dx = x[b] - x[a];
            double dz = z[b] - z[a];
            double d = Math.max(1e-6, Math.hypot(dx, dz));
            return new double[]{dx / d, dz / d};
        }
    }

    private final TownGrid grid;
    private final RandomSource random;
    private final double[] whim = new double[NODES * NODES];

    TownRoads(TownGrid grid, RandomSource random) {
        this.grid = grid;
        this.random = random;
        for (int i = 0; i < whim.length; i++) {
            whim[i] = random.nextDouble();
        }
    }

    private int node(int x, int z) {
        int i = Math.clamp(Math.round((x - grid.minX) / (float) STEP), 1, NODES - 2);
        int j = Math.clamp(Math.round((z - grid.minZ) / (float) STEP), 1, NODES - 2);
        return i * NODES + j;
    }

    private int cell(int node) {
        return grid.at(grid.minX + node / NODES * STEP, grid.minZ + node % NODES * STEP);
    }

    /** The easiest way over the ground, or null where there is none. */
    private List<Integer> search(int from, int to) {
        double[] cost = new double[NODES * NODES];
        int[] back = new int[NODES * NODES];
        Arrays.fill(cost, Double.MAX_VALUE);
        Arrays.fill(back, -1);
        record Step(int node, double cost) {}
        var queue = new PriorityQueue<Step>(java.util.Comparator.comparingDouble(Step::cost));
        cost[from] = 0;
        queue.add(new Step(from, 0));
        while (!queue.isEmpty()) {
            var step = queue.poll();
            if (step.node() == to) {
                break;
            }
            if (step.cost() > cost[step.node()]) {
                continue;
            }
            int i = step.node() / NODES;
            int j = step.node() % NODES;
            for (int di = -1; di <= 1; di++) {
                for (int dj = -1; dj <= 1; dj++) {
                    int a = i + di;
                    int b = j + dj;
                    if (di == 0 && dj == 0 || a < 1 || b < 1 || a > NODES - 2 || b > NODES - 2) {
                        continue;
                    }
                    int next = a * NODES + b;
                    double run = STEP * Math.hypot(di, dj);
                    double slope = Math.abs(grid.ground(cell(next)) - grid.ground(cell(step.node()))) / run;
                    double price = run * (1 + 6 * slope * slope + (slope > GRADE ? 8 * (slope - GRADE) : 0) + 0.5 * whim[next]);
                    if (grid.wet(cell(next))) {
                        price += 2 * run;
                    }
                    if (grid.stream(cell(next))) {
                        // A bridge is fine, but no street runs along the bed, and none through a lake.
                        price += (grid.stream[cell(next)] == TownStream.LAKE ? 60 : 4) * run;
                    }
                    if (grid.fixed(cell(next)) && next != to) {
                        price += (grid.kind[cell(next)] == TownGrid.LOT ? 60 : 4) * run;
                    }
                    if (step.cost() + price < cost[next]) {
                        cost[next] = step.cost() + price;
                        back[next] = step.node();
                        queue.add(new Step(next, cost[next]));
                    }
                }
            }
        }
        if (back[to] < 0) {
            return null;
        }
        var way = new ArrayList<Integer>();
        for (int n = to; n >= 0; n = back[n]) {
            way.addFirst(n);
        }
        return way;
    }

    /** Lay out a street between two points. The start keeps the given level, or the level of the ground when it is NaN. */
    Road route(int fromX, int fromZ, int toX, int toZ, double start, int flat, double half, byte kind) {
        int from = node(fromX, fromZ);
        int to = node(toX, toZ);
        if (from == to) {
            return null;
        }
        var way = search(from, to);
        if (way == null) {
            return null;
        }
        // Every other node is enough to steer by. Rounding the corners off makes the bends of the street.
        var line = new ArrayList<double[]>();
        line.add(new double[]{fromX, fromZ});
        for (int i = 2; i < way.size() - 1; i += 2) {
            int c = cell(way.get(i));
            line.add(new double[]{grid.x(c), grid.z(c)});
        }
        line.add(new double[]{toX, toZ});
        for (int round = 0; round < 4; round++) {
            var smooth = new ArrayList<double[]>();
            smooth.add(line.getFirst());
            for (int i = 0; i + 1 < line.size(); i++) {
                var a = line.get(i);
                var b = line.get(i + 1);
                smooth.add(new double[]{a[0] * .75 + b[0] * .25, a[1] * .75 + b[1] * .25});
                smooth.add(new double[]{a[0] * .25 + b[0] * .75, a[1] * .25 + b[1] * .75});
            }
            smooth.add(line.getLast());
            line = smooth;
        }
        return along(walk(line), start, flat, half, kind);
    }

    /** A street over points about a block apart. Null where it would lead through a lake or along the bed of a river. */
    Road along(List<double[]> points, double start, int flat, double half, byte kind) {
        int n = points.size();
        double[] x = new double[n];
        double[] z = new double[n];
        double[] land = new double[n];
        for (int i = 0; i < n; i++) {
            x[i] = points.get(i)[0];
            z[i] = points.get(i)[1];
            int c = grid.at((int) Math.round(x[i]), (int) Math.round(z[i]));
            land[i] = grid.road(c) ? grid.height[c] : Math.max(grid.ground(c), grid.terrain.waterLine() + (grid.wet(c) ? 2 : 1));
        }
        var level = levels(land, start, flat);
        return bridge(x, z, level, half) ? new Road(x, z, level, half, kind) : null;
    }

    /** The least distance of a street from a plot. */
    private static final int PLOT = 4;

    /** Lift a street over the rivers it crosses, with a ramp on either side. False where it would stay over the water for too long. */
    private boolean bridge(double[] x, double[] z, double[] level, double half) {
        // The greatest building has its plot before the lanes are laid.
        for (int i = 0; i < x.length; i++) {
            int px = (int) Math.round(x[i]);
            int pz = (int) Math.round(z[i]);
            for (int dx = -PLOT; dx <= PLOT; dx += PLOT) {
                for (int dz = -PLOT; dz <= PLOT; dz += PLOT) {
                    if (grid.inside(px + dx, pz + dz, 0) && grid.kind[grid.at(px + dx, pz + dz)] == TownGrid.LOT) {
                        return false;
                    }
                }
            }
        }
        if (grid.rivers.isEmpty()) {
            return true;
        }
        int reach = (int) Math.ceil(half + 1.3);
        int wet = 0;
        for (int i = 0; i < level.length; i++) {
            int px = (int) Math.round(x[i]);
            int pz = (int) Math.round(z[i]);
            int need = Integer.MIN_VALUE;
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (grid.inside(px + dx, pz + dz, 0) && Math.hypot(dx, dz) <= half + 1.8) {
                        int c = grid.at(px + dx, pz + dz);
                        if (grid.stream[c] == TownStream.LAKE) {
                            return false;
                        }
                        if (grid.stream(c)) {
                            need = Math.max(need, TownStream.clearance(grid.water[c]));
                        }
                    }
                }
            }
            int middle = grid.at(px, pz);
            wet = grid.stream(middle) ? wet + 1 : 0;
            if (wet > 18) {
                return false;
            }
            if (need != Integer.MIN_VALUE) {
                for (int k = 0; k < level.length; k++) {
                    level[k] = Math.max(level[k], need - GRADE * Math.abs(k - i));
                }
            }
        }
        return true;
    }

    /** Halfway between the lowest street above the ground and the highest one below it, at the steepest grade allowed. */
    private static double[] levels(double[] land, double start, int flat) {
        int n = land.length;
        double grade = GRADE * .9;
        double[] over = land.clone();
        double[] under = land.clone();
        for (int i = 1; i < n; i++) {
            over[i] = Math.max(over[i], over[i - 1] - grade);
            under[i] = Math.min(under[i], under[i - 1] + grade);
        }
        for (int i = n - 2; i >= 0; i--) {
            over[i] = Math.max(over[i], over[i + 1] - grade);
            under[i] = Math.min(under[i], under[i + 1] + grade);
        }
        double[] level = new double[n];
        for (int i = 0; i < n; i++) {
            level[i] = (over[i] + under[i]) / 2;
        }
        // The far end meets the ground, so that one can walk on.
        pin(level, n - 1, n - 1, land[n - 1]);
        if (!Double.isNaN(start)) {
            pin(level, 0, flat, start);
        }
        return level;
    }

    /** Hold a street level around a crossing or a square, and lead it up or down to there. */
    static void pin(double[] level, int from, int to, double at) {
        for (int i = 0; i < level.length; i++) {
            double reach = GRADE * Math.max(0, Math.max(from - i, i - to));
            level[i] = Math.clamp(level[i], at - reach, at + reach);
        }
    }

    /** Points a step takes at the least where the street goes on the same way, and where it turns from up to down or back. */
    private static final int TREAD = 2;
    private static final int LANDING = 7;
    private static final int OFFSETS = 4;
    private static final int STATES = OFFSETS * LANDING * 3;

    /**
     * Turn the smooth level of a street into whole blocks. Rounding alone would put single steps up and down again wherever the street wavers
     * about half a block, so the steps are chosen for the whole street at once: near its level, two points apart, and with a landing
     * between the way up and the way down.
     */
    private void quantize(Road road) {
        double[] level = road.level();
        int n = level.length;
        // A state is the height over the least one tried here, the points since the last step (up to a landing), and which way that step went.
        double[] cost = new double[STATES];
        int[][] back = new int[n][STATES];
        Arrays.fill(cost, Double.MAX_VALUE);
        for (int o = 0; o < OFFSETS; o++) {
            cost[(o * LANDING + LANDING - 1) * 3] = off(road, 0, o);
        }
        for (int i = 1; i < n; i++) {
            double[] next = new double[STATES];
            Arrays.fill(next, Double.MAX_VALUE);
            int shift = least(level[i - 1]) - least(level[i]);
            for (int s = 0; s < STATES; s++) {
                if (cost[s] == Double.MAX_VALUE) {
                    continue;
                }
                int run = s / 3 % LANDING;
                int way = s % 3;
                for (int step = -1; step <= 1; step++) {
                    int o = s / 3 / LANDING + shift + step;
                    int turn = step == 0 ? way : step < 0 ? 1 : 2;
                    if (o < 0 || o >= OFFSETS || step != 0 && run + 1 < (way == 0 || way == turn ? TREAD : LANDING)) {
                        continue;
                    }
                    int t = (o * LANDING + (step == 0 ? Math.min(run + 1, LANDING - 1) : 0)) * 3 + turn;
                    double sum = cost[s] + off(road, i, o);
                    if (sum < next[t]) {
                        next[t] = sum;
                        back[i][t] = s;
                    }
                }
            }
            cost = next;
        }
        int best = 0;
        for (int s = 1; s < STATES; s++) {
            best = cost[s] < cost[best] ? s : best;
        }
        if (cost[best] == Double.MAX_VALUE) {
            return;
        }
        for (int i = n - 1; i >= 0; i--) {
            int o = best / 3 / LANDING;
            best = back[i][best];
            level[i] = least(level[i]) + o;
        }
    }

    private static int least(double level) {
        return (int) Math.floor(level) - 1;
    }

    /** How far a whole height is from the level of a street. Its ends join other ground, and a bridge must not come down on the water. */
    private double off(Road road, int i, int offset) {
        double level = road.level()[i];
        int height = least(level) + offset;
        double d = height - level;
        boolean end = i == 0 || i == road.length() - 1;
        boolean low = height < Math.round(level) && grid.stream(grid.at((int) Math.round(road.x()[i]), (int) Math.round(road.z()[i])));
        return d * d + (end && height != Math.round(level) ? 100 : 0) + (low ? 100 : 0);
    }

    /**
     * Even out the ground where streets and paths meet: no single row that stands up or lies deep between two others, and never more than one step
     * between neighbours. The square, plots and columns that may not change keep their height. Gives whether anything changed.
     */
    boolean tidy(java.util.function.IntPredicate free) {
        var open = new ArrayList<Integer>();
        for (int c = 0; c < grid.kind.length; c++) {
            if (grid.road(c) && grid.kind[c] != TownGrid.PLAZA && !grid.edge(c) && !grid.built[c] && free.test(c)) {
                open.add(c);
            }
        }
        boolean any = false;
        boolean changed = true;
        for (int round = 0; changed && round < 32; round++) {
            changed = false;
            for (int c : open) {
                int step = even(c);
                if (step != 0) {
                    grid.height[c] += (short) step;
                    changed = true;
                    any = true;
                }
            }
        }
        return any;
    }

    /** Which way a column has to move to lie evenly between its neighbours. */
    private int even(int c) {
        int lower = 0;
        int higher = 0;
        boolean cliff = false;
        for (int s = 0; s < 4; s++) {
            int next = c + TownGrid.STEPS[s];
            if (grid.walked(c, next)) {
                int d = grid.height[next] - grid.height[c];
                lower |= d < 0 ? 1 << s : 0;
                higher |= d > 0 ? 1 << s : 0;
                cliff |= d < -1;
            }
        }
        if (between(lower) && higher == 0 || cliff && !between(higher)) {
            return -1;
        }
        return between(higher) && lower == 0 ? 1 : 0;
    }

    /** Whether a set of sides has two opposite ones. */
    static boolean between(int sides) {
        return (sides & 5) == 5 || (sides & 10) == 10;
    }

    /** Keep the strip along the streets within the heights of the street beside it. */
    void trim() {
        for (int c = 0; c < grid.kind.length; c++) {
            if (grid.kind[c] != TownGrid.SHOULDER || grid.edge(c) || grid.built[c]) {
                continue;
            }
            int least = Integer.MAX_VALUE;
            int most = Integer.MIN_VALUE;
            for (int step : TownGrid.STEPS) {
                if (grid.road(c + step)) {
                    least = Math.min(least, grid.height[c + step]);
                    most = Math.max(most, grid.height[c + step]);
                }
            }
            if (least <= most) {
                grid.height[c] = (short) Math.clamp(grid.height[c], least, most);
            }
        }
    }

    /** Draw a street with a strip along both edges, which is kept free for troughs and lamps. */
    void pave(Road road) {
        quantize(road);
        double edge = road.half() + 1.3;
        int reach = (int) Math.ceil(edge);
        double[] nearest = new double[TownGrid.SIZE * TownGrid.SIZE];
        Arrays.fill(nearest, Double.MAX_VALUE);
        int[] point = new int[nearest.length];
        for (int i = 0; i < road.length(); i++) {
            int px = (int) Math.round(road.x()[i]);
            int pz = (int) Math.round(road.z()[i]);
            for (int x = px - reach; x <= px + reach; x++) {
                for (int z = pz - reach; z <= pz + reach; z++) {
                    double d = Math.hypot(x - road.x()[i], z - road.z()[i]);
                    if (d <= edge && grid.inside(x, z, 0) && d < nearest[grid.at(x, z)]) {
                        nearest[grid.at(x, z)] = d;
                        point[grid.at(x, z)] = i;
                    }
                }
            }
        }
        var laid = new ArrayList<Integer>();
        boolean[] own = new boolean[nearest.length];
        for (int c = 0; c < nearest.length; c++) {
            if (nearest[c] == Double.MAX_VALUE) {
                continue;
            }
            byte use = nearest[c] <= road.half() ? road.kind() : TownGrid.SHOULDER;
            if (grid.kind[c] < use) {
                grid.set(c, use, (int) Math.round(road.level()[point[c]]));
                laid.add(c);
                own[c] = true;
            }
        }
        // A bend or a crossing can leave more than one step between neighbours. Lower the higher one until it is a single step.
        boolean changed = true;
        for (int round = 0; changed && round < 24; round++) {
            changed = false;
            for (int c : laid) {
                for (var side : TownGrid.SIDES) {
                    int next = grid.next(c, side);
                    if (next < 0 || !grid.fixed(next) || grid.kind[next] == TownGrid.SHOULDER && grid.kind[c] != TownGrid.SHOULDER) {
                        continue;
                    }
                    if (grid.height[c] > grid.height[next] + 1) {
                        grid.height[c] = (short) (grid.height[next] + 1);
                        changed = true;
                    } else if (grid.height[c] < grid.height[next] - 1 && !own[next]) {
                        grid.height[c] = (short) (grid.height[next] - 1);
                        changed = true;
                    }
                }
            }
        }
    }

    /** Unit normal of a course at a point, to its left looking downstream. */
    static double[] normal(List<net.minecraft.core.BlockPos> course, int i) {
        var a = course.get(Math.max(0, i - 6));
        var b = course.get(Math.min(course.size() - 1, i + 6));
        double dx = b.getX() - a.getX();
        double dz = b.getZ() - a.getZ();
        double d = Math.max(1e-6, Math.hypot(dx, dz));
        return new double[]{dz / d, -dx / d};
    }

    /** Points of a street beside a river, on its left or right, about a block apart. The street stops where other ground is in its way. */
    List<double[]> beside(List<net.minecraft.core.BlockPos> course, int from, int to, int side, double half) {
        int count = Math.abs(to - from) + 1;
        int way = to < from ? -1 : 1;
        double[] off = new double[count];
        for (int k = 0; k < count; k++) {
            int i = from + way * k;
            var n = normal(course, i);
            double out = 0;
            // The far edge of the water, looked for across the river.
            for (double d = 0; d < 16; d += .5) {
                int x = (int) Math.round(course.get(i).getX() + .5 + n[0] * side * d);
                int z = (int) Math.round(course.get(i).getZ() + .5 + n[1] * side * d);
                if (grid.inside(x, z, 0) && grid.stream(grid.at(x, z))) {
                    out = d;
                } else if (d > out + 2.5) {
                    break;
                }
            }
            off[k] = out + half + 2.4;
        }
        double[] wide = new double[count];
        for (int k = 0; k < count; k++) {
            for (int j = Math.max(0, k - 5); j <= Math.min(count - 1, k + 5); j++) {
                wide[k] = Math.max(wide[k], off[j]);
            }
        }
        var line = new ArrayList<double[]>();
        for (int k = 0; k < count; k++) {
            double x = 0;
            double z = 0;
            int n = 0;
            for (int j = Math.max(0, k - 6); j <= Math.min(count - 1, k + 6); j++) {
                int i = from + way * j;
                var normal = normal(course, i);
                x += course.get(i).getX() + .5 + normal[0] * side * wide[j];
                z += course.get(i).getZ() + .5 + normal[1] * side * wide[j];
                n++;
            }
            line.add(new double[]{x / n, z / n});
        }
        return walk(line);
    }

    /** Points a block apart along a line. */
    static List<double[]> walk(List<double[]> line) {
        var points = new ArrayList<double[]>();
        points.add(line.getFirst());
        double rest = 1;
        for (int i = 0; i + 1 < line.size(); i++) {
            var a = line.get(i);
            var b = line.get(i + 1);
            double d = Math.hypot(b[0] - a[0], b[1] - a[1]);
            double walked = 0;
            while (d - walked >= rest) {
                walked += rest;
                rest = 1;
                points.add(new double[]{a[0] + (b[0] - a[0]) * walked / d, a[1] + (b[1] - a[1]) * walked / d});
            }
            rest -= d - walked;
        }
        return points;
    }

    /** A round square. */
    void square(int cx, int cz, int radius, int level) {
        for (int x = cx - radius - 2; x <= cx + radius + 2; x++) {
            for (int z = cz - radius - 2; z <= cz + radius + 2; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d <= radius + 1.3) {
                    grid.set(grid.at(x, z), d <= radius ? TownGrid.PLAZA : TownGrid.SHOULDER, level);
                }
            }
        }
    }
}
