package net.createhotsprings.town;

import java.util.Arrays;

/**
 * The final heights of a town's troughs. While the town is planned, every trough lies as low as the way to its baths allows, which on a steep hill
 * makes a stair of single troughs with a short fall after each. This works out the heights again, over the same columns: water runs down in slopes
 * or gathers in one high fall, and falls keep their distance from each other.
 *
 * <p>Each line is a tree, so the best heights come from its ends: for every trough and every height it could lie at, the least cost of all below it.
 */
final class TownProfile {
    /** A trough that waits for one high fall may stand this high above the ground. */
    static final int MAX_STAND = 10;
    /** Troughs with a fall behind them and another ahead should be at least this many. */
    private static final int APART = 5;
    private static final int RUNS = TownFlumes.MAX_RUN;
    private static final int LEVELS = MAX_STAND + 1;
    private static final int STATES = RUNS * APART;
    private static final float NEVER = Float.POSITIVE_INFINITY;

    private static final float FALL = 7;
    /** A step of a single block is never wanted: it becomes a slope, or part of a higher fall. */
    private static final float STEP = 1000;
    /** The level troughs on the deck of a tower, which run on into the line where that begins at the same height. */
    private static final int DECK = 3;
    private static final float SLOPE = .8F;
    /** What a fall costs more when the next one is so many troughs away. A single trough between two falls is what looks like a stair. */
    private static final float[] NEAR = {0, 40, 18, 8, 3, 0};
    /** A trough that begins or ends over a street or a river has no post under that end. */
    private static final float LOOSE = 14;

    private static final int LEVEL = 0;
    private static final int SLOPING = 1;
    private static final int FALLING = 2;

    private final TownFlumes flumes;
    private final TownGrid grid;
    /** For every trough, by height above its ground, level troughs from it on and troughs to the next fall: the cost of it and all below. */
    private final float[][] cost;
    /** The states of up to three troughs after it that go with that cost. */
    private final int[][][] picks;

    TownProfile(TownFlumes flumes, TownGrid grid) {
        this.flumes = flumes;
        this.grid = grid;
        int count = flumes.cells.size();
        cost = new float[count][];
        picks = new int[count][][];
    }

    private static int state(int height, int run, int near) {
        return (height * RUNS + run - 1) * APART + near - 1;
    }

    /** Give every trough its final height. The heights it has already always remain possible. */
    void apply() {
        var index = new int[TownGrid.SIZE * TownGrid.SIZE];
        for (int i = 0; i < flumes.cells.size(); i++) {
            index[flumes.cells.get(i)] = i;
        }
        for (int i = flumes.cells.size() - 1; i >= 0; i--) {
            survey(i, index);
        }
        int[] chosen = new int[flumes.cells.size()];
        Arrays.fill(chosen, -1);
        for (int i = 0; i < chosen.length; i++) {
            int cell = flumes.cells.get(i);
            if (flumes.parent(cell) < 0) {
                chosen[i] = first(i);
                if (chosen[i] >= 0) {
                    flumes.place(cell, grid.surface(cell) + chosen[i] / STATES, false);
                    flumes.drop(flumes.line(cell), joins(i, chosen[i]) ? 0 : 2);
                }
            }
            if (chosen[i] < 0) {
                // A line without a better way keeps the heights it was planned with.
                continue;
            }
            var below = flumes.children(cell);
            for (int k = 0; k < below.size(); k++) {
                int child = below.get(k);
                int pick = picks[i][k][chosen[i]];
                chosen[index[child]] = pick >> 2;
                flumes.place(child, grid.surface(child) + (pick >> 2) / STATES, (pick & 3) == SLOPING);
            }
        }
    }

    private int first(int i) {
        int best = -1;
        float least = NEVER;
        for (int state = 0; state < cost[i].length; state++) {
            int height = state / STATES;
            if (height > TownFlumes.MAX_TRESTLE || cost[i][state] == NEVER) {
                continue;
            }
            // The tower stands as high as its first trough where the water runs on level, and higher where it falls into that.
            float total = cost[i][state] + (joins(i, state) ? height * .8F : FALL + NEAR[near(state)] + (height + 2) * .8F);
            if (total < least) {
                least = total;
                best = state;
            }
        }
        return best;
    }

    /**
     * Whether the deck of the tower can lie level with the first trough: above the ground, and with few enough level troughs to follow. The sluice gate takes
     * up a part of the run as well: water out of a gate comes one trough less far than water that falls in.
     */
    private boolean joins(int i, int state) {
        int cell = flumes.cells.get(i);
        return grid.surface(cell) + state / STATES > flumes.floor(cell) && state / APART % RUNS + 1 <= RUNS - DECK - 1;
    }

    private static int near(int state) {
        return state % APART + 1;
    }

    private void survey(int i, int[] index) {
        int cell = flumes.cells.get(i);
        int ground = grid.surface(cell);
        int lowest = flumes.floor(cell);
        cost[i] = new float[LEVELS * STATES];
        Arrays.fill(cost[i], NEVER);
        var below = flumes.children(cell);
        picks[i] = new int[below.size()][LEVELS * STATES];
        var tap = flumes.tap(cell);
        for (int height = Math.max(0, lowest - ground); height < LEVELS; height++) {
            float own = height * .22F + Math.max(0, height - TownFlumes.MAX_TRESTLE) * .8F;
            int level = ground + height;
            if (tap != null) {
                if (level == tap.inlet() && tap.run() < RUNS) {
                    cost[i][state(height, tap.run() + 1, APART)] = own;
                } else if (level > tap.inlet()) {
                    cost[i][state(height, 1, 1)] = own + FALL + (grid.spanned(cell) ? LOOSE : 0) + (level == tap.inlet() + 1 ? STEP : 0);
                }
                continue;
            }
            for (int k = 0; k < below.size(); k++) {
                add(i, k, height, own, level, cell, below.get(k), index[below.get(k)]);
            }
        }
    }

    /** Take one more of the troughs after a trough into account, for one height. */
    private void add(int i, int k, int height, float own, int level, int cell, int child, int c) {
        float[] each = new float[STATES];
        int[] pick = new int[STATES];
        Arrays.fill(each, NEVER);
        int ground = grid.surface(child);
        boolean ahead = flumes.ahead(child);
        float loose = (grid.spanned(cell) ? LOOSE : 0) + (grid.spanned(child) ? LOOSE : 0);
        for (int state = 0; state < cost[c].length; state++) {
            float rest = cost[c][state];
            if (rest == NEVER) {
                continue;
            }
            int at = ground + state / STATES;
            int run = state / APART % RUNS + 1;
            int near = near(state);
            int next = Math.min(APART, near + 1);
            if (at == level && run < RUNS) {
                offer(each, pick, run * APART + next - 1, rest, state << 2 | LEVEL);
            }
            // A slope has to run straight on. It cannot itself end in a fall.
            if (at == level - 1 && ahead && near != 1) {
                offer(each, pick, next - 1, rest + SLOPE, state << 2 | SLOPING);
            }
            if (at < level) {
                offer(each, pick, 0, rest + FALL + loose + NEAR[near] + (at == level - 1 ? STEP : 0), state << 2 | FALLING);
            }
        }
        int base = height * STATES;
        if (k == 0) {
            for (int s = 0; s < STATES; s++) {
                cost[i][base + s] = each[s] + own;
                picks[i][0][base + s] = pick[s];
            }
            return;
        }
        // Where the water divides, the longest level run and the nearest fall of all the branches count.
        float[] before = Arrays.copyOfRange(cost[i], base, base + STATES);
        int[][] earlier = new int[k][];
        for (int j = 0; j < k; j++) {
            earlier[j] = Arrays.copyOfRange(picks[i][j], base, base + STATES);
        }
        Arrays.fill(cost[i], base, base + STATES, NEVER);
        for (int a = 0; a < STATES; a++) {
            if (before[a] == NEVER) {
                continue;
            }
            for (int b = 0; b < STATES; b++) {
                float total = before[a] + each[b];
                int s = Math.max(a / APART, b / APART) * APART + Math.min(a % APART, b % APART);
                if (total < cost[i][base + s]) {
                    cost[i][base + s] = total;
                    for (int j = 0; j < k; j++) {
                        picks[i][j][base + s] = earlier[j][a];
                    }
                    picks[i][k][base + s] = pick[b];
                }
            }
        }
    }

    private static void offer(float[] each, int[] pick, int state, float total, int from) {
        if (total < each[state]) {
            each[state] = total;
            pick[state] = from;
        }
    }
}
