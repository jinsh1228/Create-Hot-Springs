package net.createhotsprings.town;

import static net.createhotsprings.town.TownBuilding.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Rotation;

/**
 * Lays a hot spring town out on natural ground: a square in the middle where the streets meet, a main street down to the gate and another up the
 * slope, lanes in the other directions, buildings one by one where they fit with their doors to the street, and the troughs that bring the water
 * of the spring towers to every bath. Works from heights alone, so it can run before any chunk exists, and gives the same town for the same
 * ground and random source.
 */
public final class TownPlanner {
    private static final double MAIN_HALF = 2.6;
    private static final double LANE_HALF = 1.6;
    /** Radius of the square in the middle of the town, where the streets meet. */
    private static final int SQUARE = 13;
    /** Blocks between a door and the street at most. */
    private static final int MAX_APPROACH = 12;
    private static final int MAX_TOWERS = 16;
    private static final int MAX_LOTS = 40;
    private static final int ATTEMPTS = 3;
    /** A town has at least this many buildings, one of them a bathhouse. */
    public static final int LEAST_BUILDINGS = 12;

    /** A spring the town draws from. */
    public record Spring(long chunk, double kelvin) {}

    /**
     * One template in place. The origin is where its cell 0, 0, 0 lies; rotation turns it about there. outlet is the temperature a spring tower
     * lets its water out at, and 0 for everything else.
     */
    public record Lot(TownBuilding building, BlockPos origin, Rotation rotation, int[] springs, int heated, double outlet) {
        Lot(TownBuilding building, BlockPos origin, Rotation rotation, int[] springs, int heated) {
            this(building, origin, rotation, springs, heated, 0);
        }

        /** The world position of a template cell. */
        public BlockPos at(int x, int y, int z) {
            return origin.offset(new BlockPos(x, y, z).rotate(rotation));
        }
    }

    /** One trough, on a post or on a beam across a street. ports holds the sides opened by hand for falls; outputs every side water leaves by; both in the bits of FlumePorts. fall is how far water drops into it, and rate the mB per tick it is planned for. */
    public record Trough(BlockPos pos, Direction facing, Direction from, boolean slope, int ports, int outputs, boolean covered, boolean post, boolean beam, int line,
        int fall, float rate, int cuts) {}

    final TownGrid grid;
    private final RandomSource random;
    private final TownRoads roads;
    private final TownFlumes flumes;
    private final List<Spring> springs;
    /** The air at a place. */
    private final ToDoubleFunction<BlockPos> ambient;
    private final List<TownRoads.Road> streets = new ArrayList<>();
    private final List<Lot> lots = new ArrayList<>();
    private final List<Lot> props = new ArrayList<>();
    private final List<Lot> towers = new ArrayList<>();
    private final List<Trough> troughs = new ArrayList<>();
    private final short[] low = new short[TownGrid.SIZE * TownGrid.SIZE];
    private final short[] high = new short[TownGrid.SIZE * TownGrid.SIZE];
    private final boolean[] rail = new boolean[TownGrid.SIZE * TownGrid.SIZE];
    /** How many of the streets, from the first on, are main ones, and where lanes branch off them. */
    private int mains;
    private final List<int[]> joints = new ArrayList<>();
    private int squareX;
    private int squareZ;

    private TownPlanner(TownTerrain terrain, int centerX, int centerZ, List<Spring> springs, ToDoubleFunction<BlockPos> ambient,
            RandomSource random) {
        this.random = random;
        this.springs = springs;
        this.ambient = ambient;
        grid = new TownGrid(terrain, centerX, centerZ);
        roads = new TownRoads(grid, random);
        flumes = new TownFlumes(grid);
    }

    /** A finished town where the air is equally warm everywhere. */
    public static TownPlanner plan(TownTerrain terrain, int centerX, int centerZ, List<Spring> springs, double ambient, RandomSource random) {
        return plan(terrain, centerX, centerZ, springs, at -> ambient, random);
    }

    /** A finished town, or null where the ground has no room for one. */
    public static TownPlanner plan(TownTerrain terrain, int centerX, int centerZ, List<Spring> springs, ToDoubleFunction<BlockPos> ambient,
            RandomSource random) {
        // A layout can leave no room for a bathhouse. Another one on the same ground often does.
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            var town = new TownPlanner(terrain, centerX, centerZ, springs, ambient, random);
            if (town.build(centerX, centerZ)) {
                return town;
            }
        }
        return null;
    }

    public List<Lot> lots() {
        return lots;
    }

    public List<Lot> props() {
        return props;
    }

    /** Spring towers. Their origin is that of the template; the legs below reach down to the ground. */
    public List<Lot> towers() {
        return towers;
    }

    public List<Trough> troughs() {
        return troughs;
    }

    public BlockPos square() {
        return new BlockPos(squareX, grid.height[grid.at(squareX, squareZ)], squareZ);
    }

    /** The layer of the finished ground: that of streets and plots, or the natural one. */
    public int surface(int x, int z) {
        return grid.surface(grid.at(x, z));
    }

    /** Whether people walk on a column: a street, the square or the path to a door. */
    public boolean road(int x, int z) {
        return grid.road(grid.at(x, z));
    }

    int low(int cell) {
        return low[cell];
    }

    int high(int cell) {
        return high[cell];
    }

    boolean rail(int cell) {
        return rail[cell];
    }

    private boolean build(int cx, int cz) {
        if (!streets(cx, cz)) {
            return false;
        }
        roads.tidy(c -> !grid.stream(c));
        roads.trim();
        gate();
        if (!buildings()) {
            return false;
        }
        // The paths to the doors meet the streets and each other. Ground that carries or lies under troughs is settled already.
        roads.tidy(c -> !flumes.has(c) && !grid.stream(c));
        finishFlumes();
        greenery();
        blend();
        return true;
    }

    // --- streets --------------------------------------------------------------------------------------------------------------------

    private int land(int x, int z) {
        return grid.ground(grid.at(x, z));
    }

    private boolean streets(int cx, int cz) {
        countUsed();
        // The square takes the flattest dry spot near the middle, as every street starts from it.
        double least = Double.MAX_VALUE;
        for (int x = -28; x <= 28; x += 4) {
            for (int z = -28; z <= 28; z += 4) {
                int px = cx + x;
                int pz = cz + z;
                double uneven = spread(px - SQUARE - 2, pz - SQUARE - 2, 2 * SQUARE + 5, 2 * SQUARE + 5) * 1.5 + Math.hypot(x, z) * .25
                    + (grid.wet(grid.at(px, pz)) ? 40 : 0) + (clear(px - SQUARE - 3, pz - SQUARE - 3, px + SQUARE + 3, pz + SQUARE + 3) ? 0 : 60);
                if (uneven < least) {
                    least = uneven;
                    squareX = px;
                    squareZ = pz;
                }
            }
        }
        if (least > 48) {
            return false;
        }
        int sum = 0;
        for (int x = -8; x <= 8; x += 8) {
            for (int z = -8; z <= 8; z += 8) {
                sum += land(squareX + x, squareZ + z);
            }
        }
        int level = Math.max(Math.round(sum / 9F), grid.terrain.waterLine() + 1);
        roads.square(squareX, squareZ, SQUARE, level);
        // The main street climbs steadily through the square, from the gate at the low end to the high end of the town.
        double best = -Double.MAX_VALUE;
        double angle = 0;
        for (int k = 0; k < 16; k++) {
            double a = k * Math.PI / 8;
            double dx = Math.cos(a);
            double dz = Math.sin(a);
            double score = random.nextDouble() * 4;
            int before = land(edge(squareX - dx * 80, grid.minX), edge(squareZ - dz * 80, grid.minZ));
            int first = before;
            for (int s = -72; s <= 88; s += 8) {
                int x = edge(squareX + dx * s, grid.minX);
                int z = edge(squareZ + dz * s, grid.minZ);
                int h = land(x, z);
                score -= Math.max(0, h - before) * 1.5 + Math.max(0, before - h - 3) * .8;
                score -= grid.wet(grid.at(x, z)) ? 4 : 0;
                before = h;
            }
            score += Math.min(28, first - before) * .8;
            if (score > best) {
                best = score;
                angle = a;
            }
        }
        for (int way = 0; way < 2; way++) {
            double a = angle + way * Math.PI;
            var end = end(level, a, way == 0 ? 74 : 60, way == 0 ? 98 : 84);
            var main = roads.route(squareX, squareZ, end.getX(), end.getZ(), level, SQUARE + 1, MAIN_HALF, TownGrid.MAIN);
            if (main == null || main.length() < 48) {
                if (way == 0) {
                    return false;
                }
                continue;
            }
            // Lanes leave the street level.
            int[] joints = main.length() < 70 ? new int[]{main.length() * 2 / 3} : new int[]{main.length() / 2 - 2, main.length() - 20};
            for (int joint : joints) {
                TownRoads.pin(main.level(), joint - 3, joint + 3, main.level()[joint]);
            }
            if (way == 0) {
                TownRoads.pin(main.level(), main.length() - 9, main.length() - 1, main.level()[main.length() - 1]);
            }
            roads.pave(main);
            streets.add(main);
            mains = streets.size();
            this.joints.add(joints);
        }
        int banks = streets.size();
        riverside(level);
        reserve();
        int most = mains + (streets.size() > banks ? 6 : 4);
        // Lanes straight from the square to the other sides come before those that branch off further out.
        double skew = random.nextDouble() * .3 - .15;
        for (double turn : new double[]{.5, -.5, .25, -.75, .75, -.25}) {
            if (streets.size() < most) {
                lane(squareX, squareZ, level, SQUARE + 1, angle + turn * Math.PI + skew, 52, 80);
            }
        }
        int side = random.nextBoolean() ? 1 : -1;
        for (int s = 0; s < mains; s++) {
            for (int joint : joints.get(s)) {
                lane(streets.get(s), joint, side);
                side = -side;
            }
        }
        return true;
    }

    /** Streets along both banks of the river that passes nearest to the square, a way down to them and a bridge between them. */
    private void riverside(int level) {
        List<BlockPos> river = null;
        int near = 0;
        double least = 64;
        for (var course : grid.rivers.courses()) {
            for (int i = 6; i < course.size() - 6; i++) {
                double d = Math.hypot(course.get(i).getX() - squareX, course.get(i).getZ() - squareZ);
                if (d < least) {
                    least = d;
                    river = course;
                    near = i;
                }
            }
        }
        if (river == null) {
            return;
        }
        var normal = TownRoads.normal(river, near);
        var middle = river.get(near);
        int side = (squareX - middle.getX()) * normal[0] + (squareZ - middle.getZ()) * normal[1] > 0 ? 1 : -1;
        var bank = roads.beside(river, Math.max(0, near - 6), Math.min(river.size() - 1, near + 6), side, LANE_HALF);
        var start = bank.get(bank.size() / 2);
        var down = roads.route(squareX, squareZ, (int) Math.round(start[0]), (int) Math.round(start[1]), level, SQUARE + 1, LANE_HALF, TownGrid.LANE);
        if (down == null) {
            return;
        }
        roads.pave(down);
        streets.add(down);
        double here = down.level()[down.length() - 1];
        promenade(river, near, side, here);
        // The bridge meets the other bank at its own height.
        var other = roads.beside(river, Math.max(0, near - 6), Math.min(river.size() - 1, near + 6), -side, LANE_HALF);
        var end = other.get(other.size() / 2);
        if (!grid.inside((int) Math.round(end[0]), (int) Math.round(end[1]), 12)) {
            return;
        }
        var bridge = roads.along(TownRoads.walk(List.of(start, end)), here, 2, MAIN_HALF - .5, TownGrid.LANE);
        if (bridge == null) {
            return;
        }
        roads.pave(bridge);
        promenade(river, near, -side, bridge.level()[bridge.length() - 1]);
    }

    /** The street on one bank, up and down the river from the place it is reached at. */
    private void promenade(List<BlockPos> river, int near, int side, double level) {
        for (int way : new int[]{-1, 1}) {
            int far = Math.clamp(near + way * 78, 0, river.size() - 1);
            if (Math.abs(far - near) < 16) {
                continue;
            }
            var line = roads.beside(river, near, far, side, LANE_HALF);
            int length = 0;
            int along = 0;
            while (length < line.size()) {
                int x = (int) Math.round(line.get(length)[0]);
                int z = (int) Math.round(line.get(length)[1]);
                if (!grid.inside(x, z, 12) || grid.stream(grid.at(x, z)) || grid.wet(grid.at(x, z))) {
                    break;
                }
                // Where it meets another street and would run on in it, it ends.
                along = length > 8 && grid.road(grid.at(x, z)) ? along + 1 : 0;
                if (along > 7) {
                    break;
                }
                length++;
            }
            if (length < 16) {
                continue;
            }
            var road = roads.along(line.subList(0, length), level, 3, LANE_HALF, TownGrid.LANE);
            if (road != null) {
                roads.pave(road);
                streets.add(road);
            }
        }
    }

    /** Where a main street can end on even ground, at a height it can reach. */
    private BlockPos end(int level, double angle, int near, int far) {
        double best = Double.MAX_VALUE;
        var end = BlockPos.ZERO;
        for (int turn = -3; turn <= 3; turn++) {
            for (int reach = near; reach <= far; reach += 6) {
                int x = edge(squareX + Math.cos(angle + turn * .15) * reach, grid.minX);
                int z = edge(squareZ + Math.sin(angle + turn * .15) * reach, grid.minZ);
                double length = Math.hypot(x - squareX, z - squareZ);
                double steep = Math.max(0, Math.abs(land(x, z) - level) - .3 * length);
                double score = steep * 3 + spread(x - 8, z - 8, 17, 17) * 1.5 + (grid.wet(grid.at(x, z)) ? 25 : 0) + (grid.stream(grid.at(x, z)) ? 60 : 0)
                    + Math.abs(turn) * 2 - length * .25;
                if (score < best) {
                    best = score;
                    end = new BlockPos(x, 0, z);
                }
            }
        }
        return end;
    }

    private static int edge(double at, int min) {
        return Math.clamp(Math.round(at), min + 12, min + TownGrid.SIZE - 13);
    }

    private void lane(TownRoads.Road main, int joint, int side) {
        var heading = main.heading(joint);
        lane((int) Math.round(main.x()[joint]), (int) Math.round(main.z()[joint]), main.level()[joint], 4,
            Math.atan2(heading[0] * side, -heading[1] * side), 38, 60);
    }

    private void lane(int x, int z, double level, int flat, double angle, int near, int far) {
        double best = Double.MAX_VALUE;
        int toX = 0;
        int toZ = 0;
        for (int turn = -3; turn <= 3; turn++) {
            for (int reach = near; reach <= far; reach += 7) {
                int px = (int) Math.round(x + Math.cos(angle + turn * .22) * reach);
                int pz = (int) Math.round(z + Math.sin(angle + turn * .22) * reach);
                if (!grid.inside(px, pz, 14) || grid.wet(grid.at(px, pz)) || grid.stream(grid.at(px, pz))) {
                    continue;
                }
                double crowd = 0;
                for (var street : streets) {
                    for (int i = 0; i < street.length(); i += 4) {
                        crowd = Math.max(crowd, 40 - Math.hypot(street.x()[i] - px, street.z()[i] - pz));
                    }
                }
                double score = Math.max(0, Math.abs(land(px, pz) - level) - .3 * reach) * 3 + Math.abs(land(px, pz) - level) * .4 + Math.abs(turn) * 2 + crowd * 1.5 - reach * .2 + random.nextDouble() * 4;
                if (score < best) {
                    best = score;
                    toX = px;
                    toZ = pz;
                }
            }
        }
        if (best > 45) {
            return;
        }
        var lane = roads.route(x, z, toX, toZ, level, flat, LANE_HALF, TownGrid.LANE);
        if (lane != null && lane.length() > 24 && !doubles(lane)) {
            roads.pave(lane);
            streets.add(lane);
        }
    }

    /** Whether a lane would run beside another street for a good part of its way, which leaves no room for houses between them. */
    private boolean doubles(TownRoads.Road lane) {
        int close = 0;
        for (int i = 18; i < lane.length(); i++) {
            int at = i;
            boolean beside = streets.stream().anyMatch(street -> java.util.stream.IntStream.range(0, street.length() / 3)
                .anyMatch(k -> Math.hypot(street.x()[k * 3] - lane.x()[at], street.z()[k * 3] - lane.z()[at]) < 13));
            close += beside ? 1 : 0;
        }
        return close > 8;
    }

    /** Difference between the highest and the lowest ground of a rectangle. */
    private int spread(int x0, int z0, int width, int depth) {
        int least = Integer.MAX_VALUE;
        int most = Integer.MIN_VALUE;
        for (int x = x0; x < x0 + width; x += 4) {
            for (int z = z0; z < z0 + depth; z += 4) {
                if (!grid.inside(x, z, 0)) {
                    return 99;
                }
                int h = land(x, z);
                least = Math.min(least, h);
                most = Math.max(most, h);
            }
        }
        return most - least;
    }

    private void gate() {
        var main = streets.getFirst();
        int i = main.length() - 5;
        var heading = main.heading(i);
        // The gate looks outward, and stands square to the compass.
        var out = Direction.getNearest(heading[0], 0, heading[1]);
        int x = (int) Math.round(main.x()[i]);
        int z = (int) Math.round(main.z()[i]);
        var lot = place(TOWN_GATE, x, z, out, grid.height[grid.at(x, z)]);
        for (int u = 0; u < TOWN_GATE.size.getX(); u++) {
            for (int v = 0; v < TOWN_GATE.size.getZ(); v++) {
                var p = lot.at(u, 0, v);
                if (!grid.inside(p.getX(), p.getZ(), 2)) {
                    return;
                }
            }
        }
        for (int u = 0; u < TOWN_GATE.size.getX(); u++) {
            for (int v = 0; v < TOWN_GATE.size.getZ(); v++) {
                var p = lot.at(u, 0, v);
                int c = grid.at(p.getX(), p.getZ());
                grid.built[c] = true;
                if (!grid.road(c)) {
                    grid.set(c, TownGrid.SHOULDER, lot.origin().getY() + 1);
                }
            }
        }
        props.add(lot);
    }

    // --- buildings ------------------------------------------------------------------------------------------------------------------

    /** The turn that makes a template face the given way. */
    private static Rotation facing(Direction front) {
        return switch (front) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /** A template with its door at x, z, facing front, on ground at the given level. */
    private static Lot place(TownBuilding building, int x, int z, Direction front, int level) {
        var turn = facing(front);
        var origin = new BlockPos(x, level - 1, z).subtract(new BlockPos(building.door, 0, 0).rotate(turn));
        return new Lot(building, origin, turn, new int[]{0, 1, 2}, 0);
    }

    /** A place for a building beside a street. */
    private record Site(Lot lot, int door, Direction front, int approach, int road, double cost) {}

    /** Counts of used columns north-west of each corner, so that a whole footprint is checked at once. */
    private final int[] used = new int[(TownGrid.SIZE + 1) * (TownGrid.SIZE + 1)];

    private void countUsed() {
        int n = TownGrid.SIZE + 1;
        for (int i = 1; i < n; i++) {
            for (int j = 1; j < n; j++) {
                int c = (i - 1) * TownGrid.SIZE + j - 1;
                boolean taken = grid.fixed(c) || grid.built[c] || flumes.has(c) || grid.stream(c);
                used[i * n + j] = used[(i - 1) * n + j] + used[i * n + j - 1] - used[(i - 1) * n + j - 1] + (taken ? 1 : 0);
            }
        }
    }

    /** Whether a rectangle is free, as of the last count. */
    private boolean clear(int x0, int z0, int x1, int z1) {
        if (!grid.inside(x0, z0, 3) || !grid.inside(x1, z1, 3)) {
            return false;
        }
        int n = TownGrid.SIZE + 1;
        int i0 = (x0 - grid.minX) * n;
        int i1 = (x1 - grid.minX + 1) * n;
        int j0 = z0 - grid.minZ;
        int j1 = z1 - grid.minZ + 1;
        return used[i1 + j1] - used[i0 + j1] - used[i1 + j0] + used[i0 + j0] == 0;
    }

    private Site site(TownBuilding building, int x, int z, Direction back, double liking) {
        var front = back.getOpposite();
        int street = grid.at(x, z);
        if (!grid.road(street)) {
            return null;
        }
        // Walk away from the street until the house fits.
        int edge = 1;
        while (edge < 14) {
            int px = x + back.getStepX() * edge;
            int pz = z + back.getStepZ() * edge;
            if (!grid.inside(px, pz, 4)) {
                return null;
            }
            if (!grid.road(grid.at(px, pz))) {
                break;
            }
            edge++;
        }
        int bx = back.getStepX();
        int bz = back.getStepZ();
        int road = grid.at(x + bx * (edge - 1), z + bz * (edge - 1));
        // Template x runs to the left as seen from the street, z runs away from it.
        int ax = bz;
        int az = -bx;
        int width = building.size.getX();
        int depth = building.size.getZ();
        int margin = building.inlets.isEmpty() ? 1 : 3;
        for (int gap = 3; gap <= MAX_APPROACH; gap++) {
            int px = x + bx * (edge + gap);
            int pz = z + bz * (edge + gap);
            // The two corners of the footprint, with its margin.
            int left = -building.door - margin;
            int right = width - 1 - building.door + margin;
            int back1 = depth - 1 + margin;
            int x0 = px + ax * left - bx * margin;
            int z0 = pz + az * left - bz * margin;
            int x1 = px + ax * right + bx * back1;
            int z1 = pz + az * right + bz * back1;
            if (!clear(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1))) {
                continue;
            }
            for (int i = 0; i < gap; i++) {
                int c = grid.at(x + bx * (edge + i), z + bz * (edge + i));
                if (grid.fixed(c) && grid.kind[c] != TownGrid.SHOULDER || grid.built[c] || grid.stream(c)) {
                    return null;
                }
            }
            int n = 0;
            int wet = 0;
            int sum = 0;
            int least = Integer.MAX_VALUE;
            int most = Integer.MIN_VALUE;
            int corner = grid.at(px - ax * building.door, pz - az * building.door);
            int right4 = 4 * (ax * TownGrid.SIZE + az);
            int back4 = 4 * (bx * TownGrid.SIZE + bz);
            for (int u = 0; u < width; u += 4, corner += right4) {
                for (int v = 0, c = corner; v < depth; v += 4, c += back4) {
                    int h = grid.ground(c);
                    n++;
                    wet += grid.wet(c) ? 1 : 0;
                    sum += h;
                    least = Math.min(least, h);
                    most = Math.max(most, h);
                }
            }
            int level = grid.height[road];
            int step = Math.min(gap - 1, 6);
            int base = Math.clamp(Math.round(sum / (float) n), level - step, level + step);
            base = Math.max(base, grid.terrain.waterLine() + 1);
            if (Math.abs(base - level) > step || wet * 3 > n || base - least > 12 || most - base > 14) {
                return null;
            }
            double cost = Math.abs(sum / (double) n - base) * 1.6 + (most - least) * .7 + gap * .5 + Math.abs(base - level) * .4 + liking;
            return new Site(place(building, px, pz, front, base), grid.at(px, pz), front, gap, level, cost);
        }
        return null;
    }

    /** Where a building would best stand, given how far down the main street it belongs. Best places first. */
    private List<Site> sites(TownBuilding building, double fraction, boolean lanes) {
        var found = new ArrayList<Site>();
        countUsed();
        // The square is lined with buildings on all sides that no street takes.
        for (var side : TownGrid.SIDES) {
            for (int i = -SQUARE + 3; i <= SQUARE - 3; i += 2) {
                int out = (int) Math.sqrt(SQUARE * SQUARE - i * i) - 1;
                int x = squareX + side.getStepX() * out + side.getStepZ() * i;
                int z = squareZ + side.getStepZ() * out + side.getStepX() * i;
                var site = site(building, x, z, side, fraction * 40 + (lanes ? 14 : 0) + random.nextDouble() * 3);
                if (site != null) {
                    found.add(site);
                }
            }
        }
        for (int s = 0; s < streets.size(); s++) {
            var street = streets.get(s);
            boolean main = s < mains;
            for (int i = main ? SQUARE + 3 : 10; i < street.length() - (main ? 14 : 0); i += 3) {
                double want = main ? Math.abs((i - SQUARE) / (double) (street.length() - SQUARE) - fraction) * 40 + (lanes ? 14 : 0) : lanes ? 0 : 9;
                int x = (int) Math.round(street.x()[i]);
                int z = (int) Math.round(street.z()[i]);
                if (!grid.inside(x, z, 6)) {
                    continue;
                }
                for (var side : TownGrid.SIDES) {
                    // A shrine closes the view at the end of its lane.
                    var site = site(building, x, z, side, want + random.nextDouble() * 3
                        + (building == SHRINE ? (street.length() - i) * .4 : 0));
                    if (site != null) {
                        found.add(site);
                    }
                }
            }
        }
        found.sort(java.util.Comparator.comparingDouble(Site::cost));
        return found;
    }

    /** The plot of the greatest bathhouse, kept free of lanes until the buildings are raised. */
    private Site reserved;

    /** Set a plot aside while there still is one of that size beside a main street. */
    private void reserve() {
        reserved = sites(SPA_PALACE, .35, false).stream().findFirst().orElse(null);
        if (reserved != null) {
            plot(reserved.lot(), TownGrid.LOT);
        }
    }

    private void plot(Lot lot, byte kind) {
        for (int u = 0; u < lot.building().size.getX(); u++) {
            for (int v = 0; v < lot.building().size.getZ(); v++) {
                var p = lot.at(u, 0, v);
                grid.set(grid.at(p.getX(), p.getZ()), kind, lot.origin().getY() + 1);
            }
        }
    }

    private void settleReserved() {
        if (reserved == null) {
            return;
        }
        plot(reserved.lot(), TownGrid.WILD);
        var before = before();
        if (!settle(reserved)) {
            restore(before);
            // Now that the lanes lie, another plot may do.
            raise(SPA_PALACE, .5, true);
        }
    }

    /** Everything the plan can take back after a failed attempt. */
    private record Before(byte[] kind, short[] height, TownFlumes.Mark flumes, int towers) {}

    private Before before() {
        return new Before(grid.kind.clone(), grid.height.clone(), flumes.mark(), towers.size());
    }

    private void restore(Before before) {
        System.arraycopy(before.kind(), 0, grid.kind, 0, grid.kind.length);
        System.arraycopy(before.height(), 0, grid.height, 0, grid.height.length);
        flumes.restore(before.flumes());
        while (towers.size() > before.towers()) {
            mark(towers.removeLast(), false);
        }
    }

    private void mark(Lot tower, boolean built) {
        for (int u = 0; u < tower.building().size.getX(); u++) {
            for (int v = 0; v < tower.building().size.getZ(); v++) {
                var p = tower.at(u, 0, v);
                grid.built[grid.at(p.getX(), p.getZ())] = built;
            }
        }
    }

    private boolean raise(TownBuilding building, double fraction, boolean lanes) {
        int tries = 0;
        int lastDoor = -1;
        for (var site : sites(building, fraction, lanes)) {
            if (tries >= (building.inlets.isEmpty() ? 6 : building.bathhouse() ? 32 : 16)) {
                break;
            }
            // Neighbouring places fail for the same reason, so try a different one.
            if (lastDoor >= 0 && Math.abs(grid.x(site.door()) - grid.x(lastDoor)) + Math.abs(grid.z(site.door()) - grid.z(lastDoor)) < 6) {
                continue;
            }
            lastDoor = site.door();
            tries++;
            var before = before();
            if (settle(site)) {
                return true;
            }
            restore(before);
        }
        return false;
    }

    private boolean settle(Site site) {
        var lot = site.lot();
        var building = lot.building();
        int base = lot.origin().getY() + 1;
        for (int u = 0; u < building.size.getX(); u++) {
            for (int v = 0; v < building.size.getZ(); v++) {
                var p = lot.at(u, 0, v);
                grid.set(grid.at(p.getX(), p.getZ()), TownGrid.LOT, base);
            }
        }
        // The path from the door: three wide where there is room, with a step wherever it has to climb.
        var across = site.front().getClockWise();
        int cell = site.door();
        boolean crossed = false;
        for (int i = 1; i <= site.approach(); i++) {
            cell = grid.next(cell, site.front());
            int level = base + Math.round((site.road() - base) * (i - 1) / (float) site.approach());
            for (int w = -1; w <= 1; w++) {
                int c = w == 0 ? cell : grid.next(cell, w < 0 ? across.getOpposite() : across);
                if (c < 0 || grid.built[c] || grid.road(c) && w != 0 || grid.kind[c] == TownGrid.LOT || grid.stream(c)) {
                    continue;
                }
                grid.set(c, TownGrid.APPROACH, level);
                crossed |= flumes.has(c);
            }
        }
        if (crossed && !flumes.settle()) {
            return false;
        }
        int[] supply = {0, 1, 2};
        for (var inlet : building.inlets) {
            var side = lot.rotation().rotate(inlet.side());
            var tap = new TownFlumes.Tap(outside(lot, inlet), side.getOpposite(), lot.origin().getY() + inlet.y(), inlet.run(), inlet.spring(), inlet.indoor());
            int line = water(tap);
            if (line < 0) {
                return false;
            }
            supply[inlet.spring()] = flumes.heads.get(line).spring();
        }
        lots.add(new Lot(building, lot.origin(), lot.rotation(), supply, 0));
        return true;
    }

    /** The column of the last trough before an inlet. */
    private int outside(Lot lot, TownBuilding.Inlet inlet) {
        var p = lot.at(inlet.x(), inlet.y(), inlet.z()).relative(lot.rotation().rotate(inlet.side()));
        return grid.at(p.getX(), p.getZ());
    }

    // --- water ----------------------------------------------------------------------------------------------------------------------

    /** Bring water to an inlet: from a line of its own spring, else from a new tower, else from any line. Gives the line, or -1. */
    private int water(TownFlumes.Tap tap) {
        int spring = tap.spring() % springs.size();
        var survey = flumes.new Survey(tap, 420);
        if (flumes.taps.size() > 0 && survey.join(spring)) {
            return flumes.line(tap.cell());
        }
        // The towers gather round the square, from where the troughs follow the streets. One that cannot reach the bath stands nearer to it.
        if (towers.size() < MAX_TOWERS && tower(survey, tap, spring)) {
            return flumes.line(tap.cell());
        }
        if (survey.join(-1)) {
            return flumes.line(tap.cell());
        }
        return -1;
    }

    /** A place for a spring tower: what the way to the bath costs, and what the place itself does. */
    private record Spot(int head, Direction flow, int ground, double way, double place) {}

    /** Stand a new spring tower uphill if possible. It stands near the square if its water runs to the bath from there, and near the bath otherwise. */
    private boolean tower(TownFlumes.Survey survey, TownFlumes.Tap tap, int spring) {
        var spots = new ArrayList<Spot>();
        countUsed();
        int low = grid.ground(tap.cell());
        for (int i = 0; i < survey.reached.size(); i++) {
            int c = survey.reached.getInt(i);
            int x = grid.x(c);
            int z = grid.z(c);
            if (((x | z) & 1) != 0 || !grid.inside(x, z, 14) || grid.road(c)) {
                continue;
            }
            double way = survey.cost(c);
            double stilts = survey.stilts(c);
            if (way > 400 || way < 6 || stilts > TownFlumes.MAX_TRESTLE - .5) {
                continue;
            }
            double far = Math.max(0, Math.hypot(x - squareX, z - squareZ) - 22) * .6;
            for (var flow : TownGrid.SIDES) {
                // The tower stands behind its first trough, with that at the middle of its front.
                int ax = flow.getStepX();
                int az = flow.getStepZ();
                int middleX = x - ax * 5;
                int middleZ = z - az * 5;
                if (!clear(middleX - 4, middleZ - 4, middleX + 4, middleZ + 4)) {
                    continue;
                }
                int ground = Integer.MIN_VALUE;
                int least = Integer.MAX_VALUE;
                boolean wet = false;
                for (int u = -4; u <= 4; u += 4) {
                    for (int v = 1; v <= 9; v += 4) {
                        int h = c - (ax * v + az * u) * TownGrid.SIZE - az * v - ax * u;
                        ground = Math.max(ground, grid.ground(h));
                        least = Math.min(least, grid.ground(h));
                        wet |= grid.wet(h);
                    }
                }
                spots.add(new Spot(c, flow, ground, way, Math.max(0, stilts) * 2 - Math.min(8, ground - low) * 1.5 + ground - least
                    + (wet ? 12 : 0) + far));
            }
        }
        return tower(spots, survey, spring, .1) || tower(spots, survey, spring, 1.2);
    }

    /** Try the best places, given how much each trough on the way counts. */
    private boolean tower(List<Spot> spots, TownFlumes.Survey survey, int spring, double length) {
        spots.sort(java.util.Comparator.comparingDouble(spot -> spot.way() * length + spot.place()));
        int tries = 0;
        int last = -1;
        for (var spot : spots) {
            int x = grid.x(spot.head());
            int z = grid.z(spot.head());
            if (last >= 0 && Math.abs(grid.x(last) - x) + Math.abs(grid.z(last) - z) < 5) {
                continue;
            }
            if (++tries > 8) {
                break;
            }
            last = spot.head();
            var lot = place(SPRING_TOWER, x - spot.flow().getStepX(), z - spot.flow().getStepZ(), spot.flow(), 0);
            var before = flumes.mark();
            mark(lot, true);
            if (flumes.head(spot.head(), spot.flow(), spring, spot.ground()) && survey.from(flumes.heads.size() - 1)) {
                towers.add(lot);
                return true;
            }
            mark(lot, false);
            flumes.restore(before);
        }
        return false;
    }

    // --- what to build -------------------------------------------------------------------------------------------------------------

    /** Gives false where no bathhouse fits, which makes the rest not worth the work. */
    private boolean buildings() {
        settleReserved();
        // Baths need the best ground and shape the water lines, so the great ones come first.
        boolean great = raise(GRAND_BATH, .12, false);
        boolean bath = raise(great ? PUBLIC_BATH_B : PUBLIC_BATH_A, great ? .7 : .15, false);
        // Ground too steep for either still has room for the small one.
        if (!great && !bath && !raise(PUBLIC_BATH_B, .75, false) && !raise(HILLSIDE_BATH, .3, false) && !raise(HILLSIDE_BATH, .5, true)) {
            return false;
        }
        // Either the greatest inn has the first choice of a plot, or one whose guests share a great bath.
        boolean shared = random.nextBoolean();
        if (!shared) {
            raise(INN_PALACE, .35, false);
        }
        raise(shared ? INN_SPA_A : INN_SPA_B, .3, true);
        raise(OPEN_AIR_BATH, .45, true);
        // The inns with baths of their own are deep, and find no room once the narrower houses line the streets. Which comes first differs from town to town.
        var inns = new ArrayList<>(List.of(INN_GARDEN_A, shared ? INN_PALACE : INN_SPA_A));
        java.util.Collections.rotate(inns, random.nextInt(inns.size()));
        for (var inn : inns) {
            raise(inn, .5, true);
        }
        raise(INN_GRAND_A, .4, false);
        raise(FOOT_BATH, .12, false);
        raise(STEAM_BATH, .3, true);
        raise(INN_GRAND_B, .65, false);
        raise(INN_GARDEN_B, .8, true);
        raise(SHRINE, .1, true);
        if (!great && bath) {
            raise(PUBLIC_BATH_B, .75, false);
        }
        raise(FOOT_CAFE, .25, false);
        raise(PRIVATE_BATH, .4, true);
        raise(TEA_HOUSE, .2, false);
        raise(SHOP_SWEETS, .25, false);
        raise(KEEPER_HUT, .1, false);
        raise(SHOP_GIFTS, .85, false);
        raise(INN_STREET_B, .85, false);
        raise(INN_STREET_A, .3, true);
        raise(SHOP_NOODLES, .5, false);
        if (great) {
            raise(PUBLIC_BATH_A, .5, true);
        }
        raise(FOOT_BATH, .8, false);
        // Give smaller towns a second inn before the remaining space is filled with shops.
        while (residentCapacity() < 30 && raise(INN_STREET_A, .5, true)) {
            // Each accepted inn contributes its own beds and baths.
        }
        // Fill the gaps that are left with houses that fit them.
        // Every other one has a bath of its own.
        TownBuilding[] small = {SHOP_SWEETS, PRIVATE_BATH, INN_STREET_A, FOOT_CAFE, SHOP_GIFTS, INN_SPA_B, STEAM_BATH, SHOP_NOODLES, FOOT_BATH, INN_STREET_B};
        int misses = 0;
        for (int i = random.nextInt(small.length); lots.size() < MAX_LOTS && misses < small.length; i++) {
            misses = raise(small[i % small.length], .15 + random.nextDouble() * .75, random.nextBoolean()) ? 0 : misses + 1;
        }
        return lots.size() >= LEAST_BUILDINGS && residentCapacity() >= 30;
    }

    private int residentCapacity() {
        return lots.stream().mapToInt(lot -> TownResidentSpawns.capacity(lot.building())).sum();
    }

    // --- finishing ------------------------------------------------------------------------------------------------------------------

    private static int bit(Direction front, Direction side) {
        return side == front ? 1 : side == front.getCounterClockWise() ? 2 : side == front.getClockWise() ? 4 : 8;
    }

    /**
     * The sides on which another trough, or a plot with troughs and spouts of its own, lies beside this one without belonging to its way. Troughs
     * side by side join by themselves, so where a line turns back beside itself the water would take the short cut. These joints are cut.
     */
    private int cuts(int cell) {
        int cuts = 0;
        for (var side : TownGrid.SIDES) {
            int next = grid.next(cell, side);
            boolean linked = side == flumes.incoming(cell).getOpposite() || flumes.children(cell).contains(next)
                || flumes.tap(cell) != null && side == flumes.facing(cell);
            if (next >= 0 && !linked && (flumes.has(next) || grid.built[next] || grid.kind[next] == TownGrid.LOT)) {
                cuts |= bit(flumes.facing(cell), side);
            }
        }
        return cuts;
    }

    private void finishFlumes() {
        new TownProfile(flumes, grid).apply();
        var heat = new TownHeat(flumes, grid, springs, ambient);
        var posts = posts();
        for (int cell : flumes.cells) {
            var facing = flumes.facing(cell);
            int ports = 0;
            int outputs = 0;
            for (int child : flumes.children(cell)) {
                int bit = bit(facing, flumes.way(cell, child));
                outputs |= bit;
                if (flumes.falls(child)) {
                    ports |= bit;
                }
            }
            if (flumes.tap(cell) != null) {
                ports |= flumes.level(cell) > flumes.tap(cell).inlet() ? 1 : 0;
                outputs |= 1;
            }
            troughs.add(new Trough(new BlockPos(grid.x(cell), flumes.level(cell), grid.z(cell)), facing, flumes.incoming(cell).getOpposite(),
                flumes.slope(cell), ports, outputs, heat.covered(cell), posts.contains(cell),
                grid.road(cell) || grid.stream(cell) && !grid.fixed(cell), flumes.line(cell), flumes.fall(cell), (float) heat.rate(cell), cuts(cell)));
        }
        for (int i = 0; i < towers.size(); i++) {
            var tower = towers.get(i);
            // The spout of the tower is on its layer 2.
            int spring = flumes.heads.get(i).spring();
            double outlet = heat.outlet(i);
            towers.set(i, new Lot(SPRING_TOWER, tower.origin().atY(flumes.outlet(i) - 2), tower.rotation(), new int[]{spring, spring, spring},
                outlet > springs.get(spring).kelvin() ? 7 : 0, outlet));
        }
        for (int i = 0; i < lots.size(); i++) {
            var lot = lots.get(i);
            int heated = 0;
            for (var inlet : lot.building().inlets) {
                if (heat.arrival(flumes.tap(outside(lot, inlet))) < TownLine.LEAST) {
                    heated |= 1 << inlet.spring();
                }
            }
            lots.set(i, new Lot(lot.building(), lot.origin(), lot.rotation(), lot.springs(), heated));
        }
    }

    /** At most this many troughs lie between two posts. */
    private static final int SPAN = 3;

    /**
     * The troughs that stand on posts of their own. Every piece of trough between two falls has one under each end and more on the way, so that
     * none hangs in the air. Posts stand on either side of a street or a river, and a beam bears the troughs between them.
     */
    private Set<Integer> posts() {
        var posts = new HashSet<Integer>();
        // For every trough, the first one of the piece it belongs to, and the troughs since the last post.
        var first = new HashMap<Integer, Integer>();
        var since = new HashMap<Integer, Integer>();
        var grounded = new HashSet<Integer>();
        for (int cell : flumes.cells) {
            int parent = flumes.parent(cell);
            var children = flumes.children(cell);
            boolean begins = parent < 0 || flumes.lands(cell);
            var tap = flumes.tap(cell);
            boolean ends = parent < 0 || tap != null && flumes.level(cell) > tap.inlet() || children.stream().anyMatch(flumes::falls);
            boolean kerb = parent >= 0 && grid.spanned(parent) || children.stream().anyMatch(grid::spanned);
            int gone = begins ? 0 : since.get(parent) + 1;
            first.put(cell, begins ? cell : first.get(parent));
            if (!grid.spanned(cell)) {
                if (begins || ends || kerb || children.size() > 1 || gone > SPAN) {
                    posts.add(cell);
                    gone = 0;
                }
                grounded.add(first.get(cell));
            }
            since.put(cell, gone);
        }
        for (int cell : flumes.cells) {
            // A piece that lies over a street altogether still has to stand on something.
            if (first.get(cell) == cell && !grounded.contains(cell)) {
                posts.add(cell);
            }
        }
        return posts;
    }

    private boolean room(int x, int z, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (!grid.inside(x + dx, z + dz, 1)) {
                    return false;
                }
                int c = grid.at(x + dx, z + dz);
                if (grid.kind[c] == TownGrid.LOT || grid.built[c] || flumes.has(c) || grid.stream(c)) {
                    return false;
                }
            }
        }
        return true;
    }

    private void prop(TownBuilding building, int x, int z, int level, Direction front) {
        var lot = place(building, x, z, front, level);
        int middle = building.size.getZ() / 2;
        props.add(new Lot(building, lot.origin().offset(new BlockPos(0, 0, -middle).rotate(lot.rotation())), lot.rotation(), lot.springs(), 0));
        grid.built[grid.at(x, z)] = true;
    }

    private void greenery() {
        // An old cherry tree on the square with benches round it.
        int level = grid.height[grid.at(squareX, squareZ)];
        if (room(squareX, squareZ, 5)) {
            prop(CHERRY_A, squareX, squareZ, level, Direction.NORTH);
            for (var side : TownGrid.SIDES) {
                int x = squareX + side.getStepX() * 7;
                int z = squareZ + side.getStepZ() * 7;
                if (room(x, z, 2)) {
                    prop(BENCH, x, z, level, side);
                }
            }
        }
        for (int i = 0; i < 12; i++) {
            int x = squareX + (int) Math.round(Math.cos((i + .5) * Math.PI / 6) * (SQUARE - .5));
            int z = squareZ + (int) Math.round(Math.sin((i + .5) * Math.PI / 6) * (SQUARE - .5));
            if (room(x, z, 0) && grid.kind[grid.at(x, z)] == TownGrid.PLAZA) {
                prop(STREET_LAMP, x, z, level, Direction.NORTH);
            }
        }
        for (int s = 0; s < streets.size(); s++) {
            var street = streets.get(s);
            int side = 1;
            for (int i = s < mains ? SQUARE + 2 : 8; i < street.length() - 3; i += 7) {
                var heading = street.heading(i);
                side = -side;
                double edge = street.half() + 1.1;
                int x = (int) Math.round(street.x()[i] - heading[1] * side * edge);
                int z = (int) Math.round(street.z()[i] + heading[0] * side * edge);
                if (!grid.inside(x, z, 2)) {
                    continue;
                }
                int c = grid.at(x, z);
                if (grid.kind[c] == TownGrid.SHOULDER && !grid.built[c] && !flumes.has(c)) {
                    prop(STREET_LAMP, x, z, grid.height[c], Direction.NORTH);
                }
            }
            for (int i = 6; i < street.length() - 4; i += 5) {
                var heading = street.heading(i);
                int turn = random.nextBoolean() ? 1 : -1;
                double off = street.half() + 5 + random.nextInt(5);
                int x = (int) Math.round(street.x()[i] - heading[1] * turn * off);
                int z = (int) Math.round(street.z()[i] + heading[0] * turn * off);
                if (!grid.inside(x, z, 8) || !room(x, z, 5) || grid.wet(grid.at(x, z)) || grid.fixed(grid.at(x, z))) {
                    continue;
                }
                int c = grid.at(x, z);
                int road = (int) Math.round(street.level()[i]);
                if (Math.abs(grid.ground(c) - road) > 6) {
                    continue;
                }
                // Trees stand on ground of their own, which keeps their roots in the earth.
                grid.set(c, TownGrid.SHOULDER, Math.clamp(grid.ground(c), road - 3, road + 3));
                var tree = List.of(CHERRY_A, CHERRY_B, CHERRY_C, CHERRY_B, PINE_A).get(random.nextInt(5));
                prop(tree, x, z, grid.height[c], TownGrid.SIDES[random.nextInt(4)]);
            }
        }
    }

    /** Lead the wild ground up or down to what was built: earth slopes where the hill is cut, stepped stone walls where it is filled. */
    private void blend() {
        Arrays.fill(low, Short.MIN_VALUE);
        Arrays.fill(high, Short.MAX_VALUE);
        for (int c = 0; c < grid.kind.length; c++) {
            if (grid.fixed(c)) {
                low[c] = grid.height[c];
                high[c] = grid.height[c];
            }
        }
        for (var tower : towers) {
            for (int u = 0; u < 9; u++) {
                for (int v = 0; v < 9; v++) {
                    var p = tower.at(u, 0, v);
                    int c = grid.at(p.getX(), p.getZ());
                    if (!grid.fixed(c)) {
                        high[c] = (short) (p.getY());
                    }
                }
            }
        }
        for (var trough : troughs) {
            int c = grid.at(trough.pos().getX(), trough.pos().getZ());
            if (!grid.fixed(c) && !grid.stream(c)) {
                high[c] = (short) (trough.pos().getY() - 1);
            }
        }
        for (int ring = 1; ring <= 8; ring++) {
            short[] lower = low.clone();
            short[] upper = high.clone();
            for (int c = 0; c < low.length; c++) {
                // A river shapes its own rim and bed.
                if (grid.fixed(c) || grid.stream(c)) {
                    continue;
                }
                for (var side : TownGrid.SIDES) {
                    int next = grid.next(c, side);
                    if (next < 0) {
                        continue;
                    }
                    if (low[next] != Short.MIN_VALUE) {
                        // Beyond a few blocks no bank is heaped up. There the plot keeps a sheer stone wall.
                        int bank = low[next] - (ring < 3 ? 2 : 1);
                        if (bank - grid.ground(c) <= 4) {
                            lower[c] = (short) Math.max(lower[c], bank);
                        }
                    }
                    if (high[next] != Short.MAX_VALUE) {
                        upper[c] = (short) Math.min(upper[c], high[next] + (ring == 1 ? 1 : ring % 2 + 1));
                    }
                }
            }
            System.arraycopy(lower, 0, low, 0, low.length);
            System.arraycopy(upper, 0, high, 0, high.length);
        }
        cutThrough();
        for (int c = 0; c < low.length; c++) {
            if (grid.fixed(c)) {
                rail[c] = grid.kind[c] == TownGrid.SHOULDER && !grid.built[c] && !flumes.has(c) && !ending(c) && steep(c);
            } else if (!grid.stream(c) && (low[c] != Short.MIN_VALUE || high[c] != Short.MAX_VALUE)) {
                grid.kind[c] = TownGrid.BLEND;
                low[c] = (short) Math.min(low[c], high[c]);
            }
        }
    }

    /** Where the hill is still higher than the end of the slope, carry the slope on into it, so that no sheer face of earth is left over the street. */
    private void cutThrough() {
        var front = new ArrayList<Integer>();
        for (int c = 0; c < high.length; c++) {
            if (!grid.fixed(c) && high[c] != Short.MAX_VALUE && grid.ground(c) > high[c]) {
                front.add(c);
            }
        }
        for (int step = 0; step < 16 && !front.isEmpty(); step++) {
            var next = new ArrayList<Integer>();
            for (int c : front) {
                for (var side : TownGrid.SIDES) {
                    int beside = grid.next(c, side);
                    int rise = high[c] + 2;
                    if (beside >= 0 && !grid.fixed(beside) && !grid.stream(beside) && high[beside] > rise && grid.ground(beside) > rise) {
                        high[beside] = (short) rise;
                        next.add(beside);
                    }
                }
            }
            front = next;
        }
    }

    /** Whether a street ends here, which stays open to walk on into the country. */
    private boolean ending(int cell) {
        for (var street : streets) {
            int last = street.length() - 1;
            if (Math.hypot(grid.x(cell) - street.x()[last], grid.z(cell) - street.z()[last]) < 5) {
                return true;
            }
        }
        return false;
    }

    /** Whether a cell of the edge of a street has open ground beside it. */
    private boolean outer(int cell) {
        for (int step : TownGrid.STEPS) {
            if (!grid.fixed(cell + step)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the ground falls away beside a street, so that a railing is due. */
    private boolean steep(int cell) {
        if (grid.stream(cell)) {
            return true;
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int beside = cell + dx * TownGrid.SIZE + dz;
                if (grid.inside(grid.x(cell), grid.z(cell), 3) && grid.stream(beside) && !grid.fixed(beside) && grid.water[beside] <= grid.height[cell] - 2) {
                    return outer(cell);
                }
            }
        }
        for (var side : TownGrid.SIDES) {
            int next = grid.next(cell, side);
            if (next >= 0 && !grid.fixed(next) && grid.ground(next) <= grid.height[cell] - 3) {
                return true;
            }
        }
        return false;
    }
}
