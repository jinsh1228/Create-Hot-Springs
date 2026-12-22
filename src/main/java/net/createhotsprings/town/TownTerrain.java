package net.createhotsprings.town;

import java.util.Arrays;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;

/** The natural ground a town is planned on, before any chunk of it exists. */
public interface TownTerrain {
    /** The layer of the highest solid block. */
    int ground(int x, int z);

    /** Whether water stands on that ground. */
    boolean wet(int x, int z);

    /** The layer of the highest water block of seas and rivers. */
    int waterLine();

    /** The hot rivers and lakes that will be there, in a square of ground. */
    default TownStream stream(int minX, int minZ, int size) {
        return TownStream.NONE;
    }

    /** Finds the rivers in a square of ground, given its corner and its width. */
    interface Rivers {
        TownStream of(int minX, int minZ, int size);
    }

    /** Noise heights on a four-block grid, taken only where the plan asks for them, and interpolated between. */
    final class Noise implements TownTerrain {
        private static final int STEP = 4;
        private static final int MARGIN = 2;
        private static final int UNKNOWN = Integer.MIN_VALUE;

        private final Structure.GenerationContext context;
        private final TownColumns columns;
        private final int minX;
        private final int minZ;
        private final int size;
        private final int[] heights;
        private final boolean[] water;
        private final int waterLine;
        private final Rivers rivers;

        public Noise(Structure.GenerationContext context, int centerX, int centerZ, int radius, Rivers rivers) {
            this.context = context;
            this.rivers = rivers;
            columns = (centerX & 3) == 0 && (centerZ & 3) == 0 ? TownColumns.of(context) : null;
            size = 2 * (radius / STEP + MARGIN) + 1;
            minX = centerX - (radius / STEP + MARGIN) * STEP;
            minZ = centerZ - (radius / STEP + MARGIN) * STEP;
            heights = new int[size * size];
            Arrays.fill(heights, UNKNOWN);
            water = new boolean[size * size];
            waterLine = context.chunkGenerator().getSeaLevel() - 1;
        }

        @Override
        public TownStream stream(int minX, int minZ, int size) {
            return rivers.of(minX, minZ, size);
        }

        private int sample(int i, int j) {
            int index = Math.clamp(i, 0, size - 1) * size + Math.clamp(j, 0, size - 1);
            if (heights[index] == UNKNOWN) {
                if (((index / size | index % size) & 1) != 0 && even(index)) {
                    return index;
                }
                int x = minX + index / size * STEP;
                int z = minZ + index % size * STEP;
                int top = columns == null ? height(x, z, Heightmap.Types.OCEAN_FLOOR_WG) : columns.top(x, z, near(index));
                water[index] = top < waterLine && (columns != null || height(x, z, Heightmap.Types.WORLD_SURFACE_WG) > top);
                heights[index] = top;
            }
            return index;
        }

        /** Fill in a column between others by their heights where those are nearly level, which saves most of the work on plains. */
        private boolean even(int index) {
            int i = index / size;
            int j = index % size;
            int least = Integer.MAX_VALUE;
            int most = Integer.MIN_VALUE;
            int sum = 0;
            int wet = 0;
            // The ends of the edge this column halves, or the corners of the square it lies in the middle of.
            for (int k = 0; k < 4; k++) {
                int a = i + ((i & 1) == 0 ? 0 : (k & 1) * 2 - 1);
                int b = j + ((j & 1) == 0 ? 0 : (k & 2) - 1);
                if (a < 0 || b < 0 || a >= size || b >= size) {
                    return false;
                }
                int near = sample(a, b);
                least = Math.min(least, heights[near]);
                most = Math.max(most, heights[near]);
                sum += heights[near];
                wet += water[near] ? 1 : 0;
            }
            if (most - least > 2 || wet % 4 != 0) {
                return false;
            }
            heights[index] = Math.round(sum / 4F);
            water[index] = wet > 0;
            return true;
        }

        /** The height of a column next to this one, if any is known yet. */
        private int near(int index) {
            int i = index / size;
            int j = index % size;
            int best = UNKNOWN;
            for (int a = Math.max(0, i - 2); a <= Math.min(size - 1, i + 2); a++) {
                for (int b = Math.max(0, j - 2); b <= Math.min(size - 1, j + 2); b++) {
                    best = Math.max(best, heights[a * size + b]);
                }
            }
            return best;
        }

        private int height(int x, int z, Heightmap.Types type) {
            return context.chunkGenerator().getBaseHeight(x, z, type, context.heightAccessor(), context.randomState()) - 1;
        }

        @Override
        public int ground(int x, int z) {
            int i = Math.floorDiv(x - minX, STEP);
            int j = Math.floorDiv(z - minZ, STEP);
            double u = Math.floorMod(x - minX, STEP) / (double) STEP;
            double v = Math.floorMod(z - minZ, STEP) / (double) STEP;
            double near = heights[sample(i, j)];
            if (u == 0 && v == 0) {
                return (int) near;
            }
            double right = heights[sample(i + 1, j)];
            double below = heights[sample(i, j + 1)];
            double far = heights[sample(i + 1, j + 1)];
            return (int) Math.round((near * (1 - u) + right * u) * (1 - v) + (below * (1 - u) + far * u) * v);
        }

        @Override
        public boolean wet(int x, int z) {
            return water[sample(Math.floorDiv(x - minX + STEP / 2, STEP), Math.floorDiv(z - minZ + STEP / 2, STEP))];
        }

        @Override
        public int waterLine() {
            return waterLine;
        }
    }
}
