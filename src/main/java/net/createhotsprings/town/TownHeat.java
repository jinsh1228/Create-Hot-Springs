package net.createhotsprings.town;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.core.BlockPos;

/**
 * How the water of a town comes to its baths at bathing heat. Troughs and falls cool it on the way, more the less of it runs there. Lids over some
 * of the troughs even out long and short ways, and the tower lets the water of the spring out just hot enough for the rest: its reservoir cools
 * what would still arrive too hot, and warms what would arrive too cold.
 */
final class TownHeat {
    /** What a full tower gives, in mB per tick. */
    private static final double SUPPLY = 4;
    /** The troughs on the deck of a tower, before its water falls to the first one of the line. */
    private static final int DECK = 3;
    /** Of the troughs to the farthest tub of a house, those that count: the nearer tubs get slightly hotter water, and it slightly cooler. */
    private static final double MIDDLE = .85;
    /** Water leaves a tower no hotter than this. */
    private static final double HOTTEST = 368.15;
    private static final double STEP = 2;
    /** How many times as much water, or how much less, than an even share a branch may be planned for. */
    private static final double MOST_SHARE = 8;
    private static final double LEAST_RATE = .2;
    private static final double MOST_RATE = 16;
    /** Closer to bathing heat than this is close enough. */
    private static final double CLOSE = .4;

    /** What comes of water on its way: {@code gain} times its temperature and {@code base}. */
    private record Way(double base, double gain) {
        private static final Way NONE = new Way(0, 1);

        /** Then through a place with this air where this share of the excess over the air is left. */
        Way then(double air, double left) {
            return new Way(air + (base - air) * left, gain * left);
        }

        double arrival(double outlet) {
            return base + gain * outlet;
        }

        /** The temperature to start at for water to arrive with bathing heat. */
        double needed() {
            return (TownLine.BATHING - base) / gain;
        }
    }

    private final TownFlumes flumes;
    private final TownGrid grid;
    private final List<TownPlanner.Spring> springs;
    /** By column: the mB per tick a trough is planned for, and the air there. */
    private final double[] rates = new double[TownGrid.SIZE * TownGrid.SIZE];
    private final double[] air = new double[rates.length];
    private final Map<Integer, List<TownFlumes.Tap>> beyond = new HashMap<>();
    private BitSet covered = new BitSet();
    private final double[] outlets;

    TownHeat(TownFlumes flumes, TownGrid grid, List<TownPlanner.Spring> springs, ToDoubleFunction<BlockPos> ambient) {
        this.flumes = flumes;
        this.grid = grid;
        this.springs = springs;
        outlets = new double[flumes.heads.size()];
        for (var tap : flumes.taps) {
            for (int c = tap.cell(); c >= 0; c = flumes.parent(c)) {
                beyond.computeIfAbsent(c, key -> new ArrayList<>()).add(tap);
            }
        }
        for (int cell : flumes.cells) {
            int all = beyond.get(flumes.heads.get(flumes.line(cell)).cell()).size();
            rates[cell] = SUPPLY * beyond.get(cell).size() / all;
            air[cell] = Math.max(BathHygiene.MIN_KELVIN, ambient.applyAsDouble(new BlockPos(grid.x(cell), flumes.level(cell), grid.z(cell))));
        }
        for (int line = 0; line < outlets.length; line++) {
            plan(line);
        }
    }

    boolean covered(int cell) {
        return covered.get(cell);
    }

    double rate(int cell) {
        return rates[cell];
    }

    /** The temperature the tower of a line lets its water out at. */
    double outlet(int line) {
        return outlets[line];
    }

    /** The temperature in the middle tub of a house. */
    double arrival(TownFlumes.Tap tap) {
        return way(tap, covered).arrival(outlets[flumes.line(tap.cell())]);
    }

    private static double left(double rate, int drop, boolean open) {
        double air = 300;
        return ChannelEntity.cooled(air + 1, air, rate, drop, open) - air;
    }

    private Way way(TownFlumes.Tap tap, BitSet lids) {
        var cells = new ArrayList<Integer>();
        for (int c = tap.cell(); c >= 0; c = flumes.parent(c)) {
            cells.add(c);
        }
        double start = air[cells.getLast()];
        var way = Way.NONE.then(start, Math.pow(left(TownLine.INDOOR_RATE, 0, true), DECK - 1))
            .then(start, left(TownLine.INDOOR_RATE, flumes.fall(cells.getLast()), true));
        for (int i = cells.size() - 1; i >= 0; i--) {
            int c = cells.get(i);
            int drop = i == 0 ? flumes.level(c) - tap.inlet() : flumes.falls(cells.get(i - 1)) ? flumes.level(c) - flumes.level(cells.get(i - 1)) : 0;
            way = way.then(air[c], left(rates[c], drop, !lids.get(c)));
        }
        double end = air[tap.cell()];
        return way.then(end, Math.pow(left(TownLine.INDOOR_RATE, 0, true), Math.max(0, tap.indoor() * MIDDLE - 1)))
            .then(end, left(TownLine.INDOOR_RATE, 1, true));
    }

    /** Choose the lids and the outlet of one line. */
    private void plan(int line) {
        var taps = flumes.taps.stream().filter(tap -> flumes.line(tap.cell()) == line).toList();
        var cells = flumes.cells.stream().filter(cell -> flumes.line(cell) == line).toList();
        var all = new BitSet();
        cells.stream().filter(cell -> !flumes.lands(cell)).forEach(all::set);
        var before = covered;
        double least = taps.stream().mapToDouble(tap -> way(tap, all).needed()).max().orElse(TownLine.BATHING);
        double source = springs.get(flumes.heads.get(line).spring()).kelvin();
        // The hotter the water sets out, the more of its cooling the open troughs can do.
        double most = Math.max(least, Math.min(source, HOTTEST));
        double best = Double.MAX_VALUE;
        for (double aim = least; aim <= most; aim += STEP) {
            var lids = uncover(cells, taps, all, aim);
            double outlet = outlet(taps, lids);
            double score = score(taps, lids, outlet, source);
            if (score < best) {
                best = score;
                outlets[line] = outlet;
                covered = lids;
            }
        }
        divide(cells, outlets[line]);
        // Few lines have ways so uneven that this is not enough. For those, look for the start that leaves the least to make up for.
        if (worst(taps, covered, outlets[line]) > CLOSE) {
            best = Double.MAX_VALUE;
            var even = new HashMap<Integer, Double>();
            cells.forEach(cell -> even.put(cell, SUPPLY * beyond.get(cell).size() / taps.size()));
            BitSet lidded = covered;
            Map<Integer, Double> divided = even;
            for (double aim = least; aim <= most; aim += 2 * STEP) {
                even.forEach((cell, rate) -> rates[cell] = rate);
                covered = uncover(cells, taps, all, aim);
                double outlet = outlet(taps, covered);
                for (int round = 0; round < 4 && worst(taps, covered, outlet) > CLOSE; round++) {
                    divide(cells, outlet);
                    outlet = outlet(taps, covered);
                }
                double score = score(taps, covered, outlet, source);
                if (score < best) {
                    best = score;
                    outlets[line] = outlet;
                    lidded = covered;
                    divided = new HashMap<>();
                    for (int cell : cells) {
                        divided.put(cell, rates[cell]);
                    }
                }
            }
            covered = lidded;
            divided.forEach((cell, rate) -> rates[cell] = rate);
        }
        covered.or(before);
    }

    /** The outlet that is right halfway between the bath that asks for the hottest water and the one that asks for the coolest. */
    private double outlet(List<TownFlumes.Tap> taps, BitSet lids) {
        var needed = taps.stream().mapToDouble(tap -> way(tap, lids).needed()).summaryStatistics();
        return (needed.getMin() + needed.getMax()) / 2;
    }

    private double worst(List<TownFlumes.Tap> taps, BitSet lids, double outlet) {
        return taps.stream().mapToDouble(tap -> Math.abs(way(tap, lids).arrival(outlet) - TownLine.BATHING)).max().orElse(0);
    }

    private double score(List<TownFlumes.Tap> taps, BitSet lids, double outlet, double source) {
        return Math.max(0, worst(taps, lids, outlet) - CLOSE) * 10 + Math.abs(source - outlet) * .02;
    }

    /**
     * Where lids alone cannot make up for ways of very different length, the water is divided to suit: a short branch is planned for a thinner
     * stream, which cools faster, and a long one for a fuller one.
     */
    private void divide(List<Integer> cells, double outlet) {
        for (int cell : cells) {
            int parent = flumes.parent(cell);
            if (parent >= 0 && flumes.children(parent).size() > 1) {
                share(cell, outlet);
            }
        }
    }

    /** Give the troughs from a fork to the next their share. */
    private void share(int start, double outlet) {
        var taps = beyond.get(start);
        if (Math.abs(error(taps, outlet)) < CLOSE) {
            return;
        }
        var own = new HashMap<Integer, Double>();
        for (int c = start; ; c = flumes.children(c).getFirst()) {
            own.put(c, rates[c]);
            if (flumes.children(c).size() != 1) {
                break;
            }
        }
        double low = 1 / MOST_SHARE;
        double high = MOST_SHARE;
        for (int i = 0; i < 10; i++) {
            double share = Math.sqrt(low * high);
            own.forEach((cell, rate) -> rates[cell] = Math.clamp(rate * share, LEAST_RATE, MOST_RATE));
            if (error(taps, outlet) > 0) {
                high = share;
            } else {
                low = share;
            }
        }
    }

    /** How much too hot water comes to these baths, halfway between the hottest and the coldest. */
    private double error(List<TownFlumes.Tap> taps, double outlet) {
        var arrivals = taps.stream().mapToDouble(tap -> way(tap, covered).arrival(outlet)).summaryStatistics();
        return (arrivals.getMin() + arrivals.getMax()) / 2 - TownLine.BATHING;
    }

    /** Take the lids off, from the tower on, wherever all the baths beyond still get water that is warm enough when it sets out at this heat. */
    private BitSet uncover(List<Integer> cells, List<TownFlumes.Tap> taps, BitSet all, double aim) {
        var lids = (BitSet) all.clone();
        var needed = new HashMap<TownFlumes.Tap, Double>();
        for (var tap : taps) {
            needed.put(tap, way(tap, lids).needed());
        }
        for (int cell : cells) {
            if (!lids.get(cell)) {
                continue;
            }
            // Each open trough asks for so much more at the start, by the rate it is planned for.
            double open = 1 / left(rates[cell], 0, true);
            double cold = air[cell];
            var served = beyond.get(cell);
            if (served.stream().allMatch(tap -> cold + (needed.get(tap) - cold) * open <= aim)) {
                lids.clear(cell);
                served.forEach(tap -> needed.compute(tap, (key, before) -> cold + (before - cold) * open));
            }
        }
        return lids;
    }
}
