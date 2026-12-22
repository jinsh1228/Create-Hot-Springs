package net.createhotsprings.town;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.createhotsprings.worldgen.TerrainDensity;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * Heights of the ground from the density of the terrain. The chunk generator answers for one column at a time and prepares all its caches anew for
 * each, which takes milliseconds. A town needs thousands of columns, so this keeps one set of caches and looks only near the surface.
 */
final class TownColumns {
    private static final int UNKNOWN = Integer.MIN_VALUE;
    /** How far above the ground of the column before the search begins. */
    private static final int MARGIN = 16;

    private DensityFunction density;
    private final NoiseSettings noise;
    private final int cell;
    /** The first of the interpolated values at the place asked for last, which is that of the ground without its narrow caves. */
    private double rock;

    private TownColumns(NoiseSettings noise) {
        this.noise = noise;
        cell = noise.getCellHeight();
    }

    /** Puts the caches of this survey into the density of the terrain. */
    private DensityFunction.Visitor caches() {
        return new DensityFunction.Visitor() {
            private final Map<DensityFunction, DensityFunction> seen = new HashMap<>();

            @Override
            public DensityFunction apply(DensityFunction function) {
                return seen.computeIfAbsent(function, this::replace);
            }

            private DensityFunction replace(DensityFunction function) {
                if (function instanceof DensityFunctions.HolderHolder holder) {
                    return holder.function().value();
                }
                if (function instanceof DensityFunctions.MarkerOrMarked marker) {
                    Object type = marker.type();
                    return switch (((StringRepresentable) type).getSerializedName()) {
                        case "interpolated" -> new Corners(marker.wrapped());
                        case "flat_cache" -> new Flat(marker.wrapped(), true);
                        case "cache_2d" -> new Flat(marker.wrapped(), false);
                        default -> marker.wrapped();
                    };
                }
                return function;
            }
        };
    }

    /** Null where the world is not made of noise, or not on the grid that towns are measured on, or where another mod keeps the noise to itself. */
    static TownColumns of(Structure.GenerationContext context) {
        if (!(context.chunkGenerator() instanceof NoiseBasedChunkGenerator generator)) {
            return null;
        }
        var noise = generator.generatorSettings().value().noiseSettings().clampToHeightAccessor(context.heightAccessor());
        if (noise.getCellWidth() != 4 || noise.height() < noise.getCellHeight()) {
            return null;
        }
        var columns = new TownColumns(noise);
        var density = TerrainDensity.with(context.randomState(), columns.caches());
        if (density.isEmpty()) {
            return null;
        }
        columns.density = density.get();
        return columns;
    }

    /**
     * The layer of the highest solid block. x and z have to be multiples of four, where the terrain is not interpolated sideways. The search
     * starts a little above near, the height of a column close by, which saves looking through the empty sky.
     */
    int top(int x, int z, int near) {
        int bottom = noise.minY();
        int start = Mth.floorDiv(bottom + noise.height(), cell) * cell;
        if (near != UNKNOWN) {
            start = Math.min(start, Mth.floorDiv(near + MARGIN, cell) * cell);
            while (start < bottom + noise.height() && solid(x, start, z)) {
                start += MARGIN / cell * cell;
            }
        }
        // Rock in the noise can still be hollow where a narrow cave runs through it. Then the blocks between the layers have to be looked at too.
        double upper = -1;
        for (int y = start; y >= bottom; y -= cell) {
            boolean solid = solid(x, y, z);
            double here = rock;
            if (solid || here > 0 || upper > 0) {
                for (int above = y + cell - 1; above > y; above--) {
                    if (solid(x, above, z)) {
                        return above;
                    }
                }
                if (solid) {
                    return y;
                }
            }
            upper = here;
        }
        return bottom;
    }

    private boolean solid(int x, int y, int z) {
        rock = Double.NaN;
        return density.compute(new DensityFunction.SinglePointContext(x, y, z)) > 0;
    }

    /** A value that is the same for a whole column. */
    private static final class Flat extends Kept {
        private final boolean ground;
        private int x = UNKNOWN;
        private int z = UNKNOWN;
        private double value;

        private Flat(DensityFunction wrapped, boolean ground) {
            super(wrapped);
            this.ground = ground;
        }

        @Override
        public double compute(FunctionContext at) {
            if (at.blockX() != x || at.blockZ() != z) {
                value = wrapped.compute(ground ? new SinglePointContext(at.blockX(), 0, at.blockZ()) : at);
                x = at.blockX();
                z = at.blockZ();
            }
            return value;
        }
    }

    /** A value worked out at the corners of the noise cells only, and drawn straight between them. */
    private final class Corners extends Kept {
        private final double[] values = new double[Mth.positiveCeilDiv(noise.height(), cell) + 3];
        private int x = UNKNOWN;
        private int z = UNKNOWN;

        private Corners(DensityFunction wrapped) {
            super(wrapped);
        }

        private double corner(int index) {
            int i = Math.clamp(index, 0, values.length - 1);
            if (Double.isNaN(values[i])) {
                values[i] = wrapped.compute(new SinglePointContext(x, (Mth.floorDiv(noise.minY(), cell) + i) * cell, z));
            }
            return values[i];
        }

        @Override
        public double compute(FunctionContext at) {
            if (at.blockX() != x || at.blockZ() != z) {
                Arrays.fill(values, Double.NaN);
                x = at.blockX();
                z = at.blockZ();
            }
            int index = Math.floorDiv(at.blockY(), cell) - Mth.floorDiv(noise.minY(), cell);
            int over = Math.floorMod(at.blockY(), cell);
            double below = corner(index);
            double value = over == 0 ? below : Mth.lerp(over / (double) cell, below, corner(index + 1));
            if (Double.isNaN(rock)) {
                rock = value;
            }
            return value;
        }
    }

    private abstract static class Kept implements DensityFunction.SimpleFunction {
        final DensityFunction wrapped;

        Kept(DensityFunction wrapped) {
            this.wrapped = wrapped;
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
        public net.minecraft.util.KeyDispatchDataCodec<? extends DensityFunction> codec() {
            throw new UnsupportedOperationException("Not for saving");
        }
    }
}
