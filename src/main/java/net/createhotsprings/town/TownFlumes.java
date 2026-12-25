package net.createhotsprings.town;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;

/**
 * The troughs of a town. Each spring tower heads a tree that follows the streets and ends at the inlets of the baths. Heights are worked out
 * from the baths upstream, so water only ever runs down: level runs of at most eight troughs, slopes between them, and short falls where the ground
 * drops faster. The troughs keep as low as that allows, let into the ground where they can. They cross a street high enough to walk below, so
 * that its paving goes on without a break, and keep clear of the heads of the rivers and of the lakes.
 */
final class TownFlumes {
    /** A ninth level trough would hold the water back. */
    static final int MAX_RUN = 8;
    /** Room to walk under a trough. */
    static final int HEADROOM = 4;
    /** Troughs higher above the ground than this would tower over the street. Only {@link TownProfile} lets some stand higher, before a high fall. */
    static final int MAX_TRESTLE = 6;
    private static final int NONE = -1;

    /** One bath on the network: the last trough outside, the level of the inlet it runs on into, and how many level troughs follow there. */
    record Tap(int cell, Direction into, int inlet, int run, int spring, int indoor) {}

    /** Where a line begins: the first trough beyond the tower, and which of the town's springs it carries. */
    record Head(int cell, Direction flow, int spring) {}

    final List<Head> heads = new ArrayList<>();
    final List<Tap> taps = new ArrayList<>();
    /** Troughs in the order they were laid, always parents before children. */
    final List<Integer> cells = new ArrayList<>();
    private final TownGrid grid;
    private final int[] parent = new int[TownGrid.SIZE * TownGrid.SIZE];
    private final int[] line = new int[parent.length];
    private final int[] least = new int[parent.length];
    private final int[] level = new int[parent.length];
    private final int[] run = new int[parent.length];
    private final boolean[] slope = new boolean[parent.length];
    private final Tap[] ends = new Tap[parent.length];

    TownFlumes(TownGrid grid) {
        this.grid = grid;
        Arrays.fill(line, NONE);
        Arrays.fill(parent, NONE);
    }

    boolean has(int cell) {
        return line[cell] != NONE;
    }

    int line(int cell) {
        return line[cell];
    }

    int level(int cell) {
        return level[cell];
    }

    boolean slope(int cell) {
        return slope[cell];
    }

    Tap tap(int cell) {
        return ends[cell];
    }

    int parent(int cell) {
        return parent[cell];
    }

    List<Integer> children(int cell) {
        var out = new ArrayList<Integer>(3);
        for (var side : TownGrid.SIDES) {
            int next = grid.next(cell, side);
            if (next >= 0 && has(next) && parent[next] == cell) {
                out.add(next);
            }
        }
        return out;
    }

    Direction way(int from, int to) {
        return Direction.fromDelta(grid.x(to) - grid.x(from), 0, grid.z(to) - grid.z(from));
    }

    /** The direction water arrives in. */
    Direction incoming(int cell) {
        return parent[cell] == NONE ? heads.get(line[cell]).flow() : way(parent[cell], cell);
    }

    /** The direction a trough points in: on to its only outlet, or straight ahead at a branch. */
    Direction facing(int cell) {
        if (ends[cell] != null) {
            return ends[cell].into();
        }
        var below = children(cell);
        return below.size() == 1 ? way(cell, below.getFirst()) : incoming(cell);
    }

    int depth(int cell) {
        int n = 0;
        for (int c = cell; parent[c] != NONE; c = parent[c]) {
            n++;
        }
        return n;
    }

    /** How many baths a trough serves. */
    int served(int cell) {
        int n = 0;
        for (var tap : taps) {
            for (int c = tap.cell(); c != NONE; c = parent[c]) {
                if (c == cell) {
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    /** The level of the tower's own outlet. */
    int outlet(int head) {
        return level[heads.get(head).cell()] + drops.getOrDefault(head, 1);
    }

    /** How far water falls from each tower into the first trough of its line: not at all, or two blocks and more. */
    private final Map<Integer, Integer> drops = new HashMap<>();

    void drop(int head, int blocks) {
        drops.put(head, blocks);
    }

    /** Whether a trough has only one way on, and that straight ahead. */
    boolean ahead(int cell) {
        var below = children(cell);
        return ends[cell] == null && below.size() == 1 && parent[cell] != NONE && way(cell, below.getFirst()) == incoming(cell);
    }

    private boolean straight(int cell) {
        var below = children(cell);
        return ahead(cell)
            && (level[below.getFirst()] == level[cell] || slope[below.getFirst()]);
    }

    /** The least height of a trough: let into the ground, or over the heads of those who walk below. */
    private int lowest(int cell) {
        return grid.surface(cell) + (grid.road(cell) ? HEADROOM : 0);
    }

    /** The least level of a trough, also counting what the tower or the inlet at its end asks for. */
    int floor(int cell) {
        return Math.max(least[cell], lowest(cell));
    }

    /** Give a trough its final height. */
    void place(int cell, int at, boolean slopes) {
        level[cell] = at;
        slope[cell] = slopes;
    }

    /** Whether the water of the trough before drops into this one. */
    boolean falls(int cell) {
        return parent[cell] != NONE && level[parent[cell]] > level[cell] && !slope[cell];
    }

    /** How far water falls into a trough. */
    int fall(int cell) {
        return parent[cell] == NONE ? outlet(line[cell]) - level[cell] : falls(cell) ? level[parent[cell]] - level[cell] : 0;
    }

    /** Whether water falls into a trough from above, from the tower or from the trough before it. No lid can lie there. */
    boolean lands(int cell) {
        return fall(cell) > 0;
    }

    /** Work out every height again. False where some trestle would become too tall. */
    boolean settle() {
        for (int i = cells.size() - 1; i >= 0; i--) {
            int c = cells.get(i);
            int at = least[c];
            var below = children(c);
            for (int child : below) {
                slope[child] = false;
                int step = run[child] >= MAX_RUN || run[child] >= MAX_RUN - 1 && straight(child) ? 1 : 0;
                at = Math.max(at, level[child] + step);
            }
            int ground = grid.surface(c);
            at = Math.max(at, lowest(c));
            boolean on = ends[c] != null && at == ends[c].inlet();
            level[c] = at;
            run[c] = on ? ends[c].run() + 1 : 1;
            for (int child : below) {
                if (level[child] == at) {
                    run[c] = Math.max(run[c], 1 + run[child]);
                }
                slope[child] = level[child] == at - 1 && straight(child);
            }
            if (at - ground > MAX_TRESTLE) {
                return false;
            }
        }
        return true;
    }

    /** What a change may have to take back: everything laid after this. */
    record Mark(int cells, int heads, int taps) {}

    Mark mark() {
        return new Mark(cells.size(), heads.size(), taps.size());
    }

    void restore(Mark mark) {
        while (cells.size() > mark.cells()) {
            int c = cells.removeLast();
            line[c] = NONE;
            parent[c] = NONE;
            ends[c] = null;
            slope[c] = false;
        }
        heads.subList(mark.heads(), heads.size()).clear();
        taps.subList(mark.taps(), taps.size()).clear();
        settle();
    }

    /** Whether a trough may stand here: not in a building, and not touching a trough it does not belong to. */
    private boolean free(int cell, int join) {
        if (grid.built[cell] || grid.kind[cell] == TownGrid.LOT || has(cell) || grid.edge(cell)
                || grid.stream[cell] == TownStream.LAKE) {
            return false;
        }
        for (int step : TownGrid.STEPS) {
            if (has(cell + step) && cell + step != join) {
                return false;
            }
        }
        return true;
    }

    /** Begin a line at a tower. */
    boolean head(int cell, Direction flow, int spring, int ground) {
        if (!free(cell, NONE)) {
            return false;
        }
        lay(cell, NONE, heads.size());
        least[cell] = Math.max(least[cell], ground + 1);
        heads.add(new Head(cell, flow, spring));
        return true;
    }

    private void lay(int cell, int from, int number) {
        parent[cell] = from;
        line[cell] = number;
        least[cell] = Integer.MIN_VALUE;
        cells.add(cell);
    }

    private double price(int cell) {
        double price = switch (grid.kind[cell]) {
            case TownGrid.SHOULDER -> 1;
            case TownGrid.MAIN, TownGrid.LANE -> 8;
            case TownGrid.PLAZA, TownGrid.APPROACH -> 7;
            default -> 2.6;
        };
        if (!grid.fixed(cell)) {
            for (int step : TownGrid.STEPS) {
                if (grid.fixed(cell + step)) {
                    price = 1.7;
                }
            }
        }
        return price + (grid.wet(cell) ? .8 : 0) + (grid.stream(cell) ? 2 : 0);
    }

    /** What a survey works out for every state. There is only one survey at a time, so they all use these. */
    private final int[] cost = new int[TownGrid.SIZE * TownGrid.SIZE * 4];
    private final int[] back = new int[cost.length];
    /** About how high the water has to stand in each state to reach the inlet, in eighths of a level. */
    private final short[] height = new short[cost.length];
    /** What a trough costs on a column, 0 where that is not worked out yet and -1 where none may stand. */
    private final short[] prices = new short[TownGrid.SIZE * TownGrid.SIZE];

    /** Costs of leading water to an inlet, in tenths, for every column and every side it could come from. */
    final class Survey {
        private static final int FAR = Integer.MAX_VALUE;

        private final Tap tap;
        /** The columns a tower could feed the inlet from, each once. */
        final IntArrayList reached = new IntArrayList();

        Survey(Tap tap, int limit) {
            this.tap = tap;
            Arrays.fill(cost, FAR);
            Arrays.fill(prices, (short) 0);
            if (!free(tap.cell(), NONE)) {
                return;
            }
            // Costs are small whole numbers, so states wait in one list for each cost.
            var waiting = new IntArrayList[10 * limit + 1];
            int level = 8 * tap.inlet() + tap.run();
            for (int s = 0; s < 4; s++) {
                // The search runs upstream, so s is the way from a trough to the one before it.
                if (TownGrid.SIDES[s] != tap.into()) {
                    reach(waiting, tap.cell() * 4 + s, NONE, TownGrid.SIDES[s] == tap.into().getOpposite() ? 0 : 5, level);
                }
            }
            for (int now = 0; now < waiting.length; now++) {
                var states = waiting[now];
                for (int i = 0; states != null && i < states.size(); i++) {
                    int state = states.getInt(i);
                    if (cost[state] == now) {
                        spread(waiting, state, now);
                    }
                }
                waiting[now] = null;
            }
        }

        private void spread(IntArrayList[] waiting, int state, int now) {
            int cell = state >> 2;
            int way = state & 3;
            int next = cell + TownGrid.STEPS[way];
            int price = prices[next];
            if (price == 0) {
                price = !grid.edge(next) && free(next, NONE) ? (int) Math.round(10 * price(next)) : -1;
                prices[next] = (short) price;
                if (price > 0) {
                    reached.add(next);
                }
            }
            if (price < 0) {
                return;
            }
            // Water drops a level about every eight troughs. Where that lifts them too high above the ground, there is no way on.
            int ground = grid.surface(next);
            int level = height[state] + 1;
            if (level > 8 * (ground + MAX_TRESTLE) + 7) {
                return;
            }
            level = Math.max(level, 8 * lowest(next));
            // Going upstream the ground should rise with the water.
            int rise = ground - grid.surface(cell);
            price += now + (rise > 0 ? 2 * rise : -15 * rise);
            for (int s = 0; s < 4; s++) {
                if (s != (way + 2) % 4) {
                    reach(waiting, next * 4 + s, state, price + (s == way ? 0 : 30), level);
                }
            }
        }

        private void reach(IntArrayList[] waiting, int state, int from, int price, int level) {
            if (price < cost[state] && price < waiting.length) {
                cost[state] = price;
                back[state] = from;
                height[state] = (short) level;
                if (waiting[price] == null) {
                    waiting[price] = new IntArrayList();
                }
                waiting[price].add(state);
            }
        }

        /** How high above the ground a tower's first trough would stand here. */
        double stilts(int cell) {
            int best = 0;
            for (int s = 1; s < 4; s++) {
                if (cost[cell * 4 + s] < cost[cell * 4 + best]) {
                    best = s;
                }
            }
            return cost[cell * 4 + best] == FAR ? Double.MAX_VALUE : height[cell * 4 + best] / 8.0 - grid.surface(cell);
        }

        double cost(int cell) {
            int best = FAR;
            for (int s = 0; s < 4; s++) {
                best = Math.min(best, cost[cell * 4 + s]);
            }
            return best == FAR ? Double.MAX_VALUE : best / 10.0;
        }

        /** Tap an existing trough, trying the cheapest places first. A negative spring takes any water. */
        boolean join(int spring) {
            record Joint(int trunk, int state, double cost) {}
            var joints = new ArrayList<Joint>();
            for (int trunk : cells) {
                if (ends[trunk] != null || children(trunk).size() > 2 || spring >= 0 && heads.get(line[trunk]).spring() != spring) {
                    continue;
                }
                for (int s = 0; s < 4; s++) {
                    int cell = grid.next(trunk, TownGrid.SIDES[s]);
                    if (cell < 0 || TownGrid.SIDES[s] == incoming(trunk).getOpposite() || !free(cell, trunk)) {
                        continue;
                    }
                    for (int state : beyond(cell, trunk)) {
                        joints.add(new Joint(trunk, state, cost[state] / 10.0 + price(cell) + depth(trunk) * .15));
                    }
                }
            }
            joints.removeIf(joint -> !clear(joint.state(), grid.next(joint.state() / 4, TownGrid.SIDES[joint.state() % 4]), joint.trunk()));
            joints.sort(java.util.Comparator.comparingDouble(Joint::cost));
            var seen = new java.util.HashSet<Integer>();
            int tries = 0;
            for (var joint : joints) {
                if (tries >= 6 || !seen.add(joint.trunk())) {
                    continue;
                }
                tries++;
                var before = mark();
                int cell = grid.next(joint.state() / 4, TownGrid.SIDES[joint.state() % 4]);
                lay(cell, joint.trunk(), line[joint.trunk()]);
                follow(joint.state(), cell);
                if (settle()) {
                    return true;
                }
                restore(before);
            }
            return false;
        }

        /** Lead the water of a new tower here. */
        boolean from(int head) {
            int start = heads.get(head).cell();
            int first = NONE;
            int best = NONE;
            double least = Double.MAX_VALUE;
            for (int s = 0; s < 4; s++) {
                // Water leaves the tower forwards or sideways, never back into it.
                int cell = grid.next(start, TownGrid.SIDES[s]);
                if (cell < 0 || TownGrid.SIDES[s] == heads.get(head).flow().getOpposite() || !free(cell, start)) {
                    continue;
                }
                for (int state : beyond(cell, start)) {
                    if (cost[state] / 10.0 + price(cell) < least && clear(state, cell, start)) {
                        least = cost[state] / 10.0 + price(cell);
                        first = cell;
                        best = state;
                    }
                }
            }
            if (best == NONE) {
                return false;
            }
            lay(first, start, line[start]);
            follow(best, first);
            return settle();
        }

        /** The states the search has reached next to a trough that itself touches the line it starts from, which the search keeps clear of. */
        private List<Integer> beyond(int cell, int trunk) {
            var out = new ArrayList<Integer>(3);
            for (int t = 0; t < 4; t++) {
                int next = grid.next(cell, TownGrid.SIDES[t]);
                if (next >= 0 && next != trunk && cost[next * 4 + (t + 2) % 4] != FAR) {
                    out.add(next * 4 + (t + 2) % 4);
                }
            }
            return out;
        }

        /** Whether the way found before the tower stood still keeps clear of it and of its first trough. */
        private boolean clear(int state, int first, int start) {
            for (int s = state; s != NONE; s = back[s]) {
                if (s / 4 == first || s / 4 == start || !free(s / 4, NONE)) {
                    return false;
                }
            }
            return true;
        }

        private void follow(int state, int from) {
            int number = line[from];
            for (int s = state; s != NONE; s = back[s]) {
                lay(s / 4, from, number);
                from = s / 4;
            }
            // An inlet with a full level run behind it needs a step before it.
            least[from] = Math.max(least[from], tap.inlet() + (tap.run() >= MAX_RUN ? 1 : 0));
            ends[from] = tap;
            taps.add(tap);
        }
    }
}
