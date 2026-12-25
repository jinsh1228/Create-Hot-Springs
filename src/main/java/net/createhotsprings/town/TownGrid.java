package net.createhotsprings.town;

import java.util.Arrays;
import net.minecraft.core.Direction;

/** The ground plan of one town: what every column is used for, and how high its finished ground lies. */
final class TownGrid {
    /** Blocks from the centre that a town may use. Pieces have to stay within eight chunks of the chunk that starts them. */
    static final int RADIUS = 112;
    static final int SIZE = 2 * RADIUS + 1;

    /** Uses of a column, in the order in which one road may overrule another. */
    static final byte WILD = 0;
    static final byte BLEND = 1;
    static final byte SHOULDER = 2;
    static final byte APPROACH = 3;
    static final byte LANE = 4;
    static final byte MAIN = 5;
    static final byte PLAZA = 6;
    static final byte LOT = 7;

    static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The way to the neighbouring cell on each of the sides. Only inner columns have all four. */
    static final int[] STEPS = {-1, SIZE, 1, -SIZE};

    final TownTerrain terrain;
    final int minX;
    final int minZ;
    final byte[] kind = new byte[SIZE * SIZE];
    final short[] height = new short[SIZE * SIZE];
    /** Columns that carry a building, a gate or a tower, which no trough may pass. */
    final boolean[] built = new boolean[SIZE * SIZE];
    /** What hot rivers and lakes need of each column, as in {@link TownStream}, and the highest block of their water there. */
    final byte[] stream = new byte[SIZE * SIZE];
    final short[] water = new short[SIZE * SIZE];
    final TownStream rivers;
    private final int[] ground = new int[SIZE * SIZE];

    TownGrid(TownTerrain terrain, int centerX, int centerZ) {
        this.terrain = terrain;
        minX = centerX - RADIUS;
        minZ = centerZ - RADIUS;
        Arrays.fill(ground, Integer.MIN_VALUE);
        rivers = terrain.stream(minX, minZ, SIZE);
        rivers.mark(this);
    }

    boolean inside(int x, int z, int margin) {
        return x >= minX + margin && z >= minZ + margin && x < minX + SIZE - margin && z < minZ + SIZE - margin;
    }

    int at(int x, int z) {
        return (x - minX) * SIZE + z - minZ;
    }

    int x(int cell) {
        return minX + cell / SIZE;
    }

    int z(int cell) {
        return minZ + cell % SIZE;
    }

    boolean edge(int cell) {
        int z = cell % SIZE;
        return cell < SIZE || cell >= SIZE * (SIZE - 1) || z == 0 || z == SIZE - 1;
    }

    /** The neighbouring cell, or -1 at the edge of the plan. */
    int next(int cell, Direction side) {
        int next = cell + side.getStepX() * SIZE + side.getStepZ();
        boolean out = side.getStepZ() != 0 ? next < 0 || next / SIZE != cell / SIZE : next < 0 || next >= SIZE * SIZE;
        return out ? -1 : next;
    }

    /** Natural ground, or the water line where water stands on it. */
    int ground(int cell) {
        if (ground[cell] == Integer.MIN_VALUE) {
            int x = x(cell);
            int z = z(cell);
            int top = terrain.ground(x, z);
            ground[cell] = terrain.wet(x, z) ? Math.max(top, terrain.waterLine()) : top;
        }
        return ground[cell];
    }

    boolean wet(int cell) {
        return terrain.wet(x(cell), z(cell));
    }

    /** Whether the water of a hot river or lake needs this column. */
    boolean stream(int cell) {
        return stream[cell] != TownStream.DRY;
    }

    boolean fixed(int cell) {
        return kind[cell] > BLEND;
    }

    boolean road(int cell) {
        return kind[cell] >= APPROACH && kind[cell] <= PLAZA;
    }

    /** Whether people walk on from a column to one beside it: along a street, or by a path through the door it leads to. */
    boolean walked(int cell, int next) {
        return road(next) || kind[next] == LOT && kind[cell] == APPROACH;
    }

    /** Whether a trough passes over a column where no post may stand: a street, or the water of a hot river. */
    boolean spanned(int cell) {
        return road(cell) || stream(cell);
    }

    /** The finished ground as far as it is known. */
    int surface(int cell) {
        return fixed(cell) ? height[cell] : stream[cell] == TownStream.DRY ? ground(cell) : TownStream.clearance(water[cell]);
    }

    void set(int cell, byte use, int level) {
        kind[cell] = use;
        height[cell] = (short) level;
    }
}
