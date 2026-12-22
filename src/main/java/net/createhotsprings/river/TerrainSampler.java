package net.createhotsprings.river;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.createhotsprings.worldgen.TerrainDensity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * The height of the undecorated terrain at many places close together. The generator's own query works out four columns of noise for every
 * answer; this keeps the columns, which neighbouring places share, and interpolates between them as the generator does. Used by one thread.
 */
public final class TerrainSampler implements IntBinaryOperator {
    private static final double CLEARLY_AIR = -0.35;

    private final DensityFunction density;
    private final int width;
    private final int height;
    private final int minY;
    private final int layers;
    private final int sea;
    private final Long2ObjectOpenHashMap<double[]> columns = new Long2ObjectOpenHashMap<>();
    /** Columns that samplers of the same terrain on other threads have worked out, if there are any. */
    private Map<Long, double[]> shared;

    private TerrainSampler(DensityFunction density, int width, int height, int minY, int layers, int sea) {
        this.density = density;
        this.width = width;
        this.height = height;
        this.minY = minY;
        this.layers = layers;
        this.sea = sea;
    }

    /** The highest block of a column, water included, for any generator. */
    public static IntBinaryOperator of(ServerLevel level) {
        return of(level, null);
    }

    /** The same with columns shared between threads that each have a sampler of their own. */
    public static IntBinaryOperator of(ServerLevel level, ConcurrentHashMap<Long, double[]> shared) {
        var chunks = level.getChunkSource();
        var generator = chunks.getGenerator();
        if (!(generator instanceof NoiseBasedChunkGenerator noise)) {
            return heights(level);
        }
        var sampler = of(noise.generatorSettings().value(), chunks.randomState(), level);
        if (sampler.isEmpty()) {
            return heights(level);
        }
        sampler.get().shared = shared;
        return sampler.get();
    }

    /** As {@link #of(ServerLevel)}, for a noise generator that has no level yet. Nothing where the density does not take our caches. */
    public static Optional<TerrainSampler> of(NoiseGeneratorSettings settings, RandomState state, LevelHeightAccessor accessor) {
        var cells = settings.noiseSettings().clampToHeightAccessor(accessor);
        Map<DensityFunction, DensityFunction> shared = new HashMap<>();
        var density = TerrainDensity.with(state, function -> shared.computeIfAbsent(function, TerrainSampler::cached));
        return density.map(function -> new TerrainSampler(function, cells.getCellWidth(), cells.getCellHeight(), cells.minY(), cells.height() / cells.getCellHeight(),
            settings.seaLevel()));
    }

    /** The generator's own answer for every column. */
    private static IntBinaryOperator heights(ServerLevel level) {
        var chunks = level.getChunkSource();
        return (x, z) -> chunks.getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, chunks.randomState()) - 1;
    }

    private static DensityFunction cached(DensityFunction function) {
        if (function instanceof DensityFunctions.MarkerOrMarked marker) {
            Object type = marker.type();
            String name = type instanceof StringRepresentable named ? named.getSerializedName() : "";
            return name.equals("flat_cache") || name.equals("cache_2d") ? new Flat(marker.wrapped(), name.equals("flat_cache")) : marker.wrapped();
        }
        return function;
    }

    @Override
    public int applyAsInt(int x, int z) {
        int cx = Math.floorDiv(x, width) * width;
        int cz = Math.floorDiv(z, width) * width;
        double fx = (x - cx) / (double) width;
        double fz = (z - cz) / (double) width;
        double[] a = column(cx, cz);
        double[] b = fx > 0 ? column(cx + width, cz) : a;
        double[] c = fz > 0 ? column(cx, cz + width) : a;
        double[] d = fx > 0 && fz > 0 ? column(cx + width, cz + width) : fx > 0 ? b : c;
        double above = -1;
        for (int layer = layers; layer >= 0; layer--) {
            double value = Mth.lerp2(fx, fz, a[layer], b[layer], c[layer], d[layer]);
            if (value > 0) {
                // The highest block between two layers whose interpolated density is still solid.
                double t = layer == layers ? 0 : value / (value - above);
                int y = minY + layer * height + Math.min(height - 1, Mth.ceil(t * height) - 1);
                return Math.max(y, sea - 1);
            }
            above = value;
        }
        return sea - 1;
    }

    /** Densities at the corners of the noise cells of one column, from the top down to well inside the rock. */
    private double[] column(int x, int z) {
        long key = ChunkPos.asLong(x, z);
        double[] values = columns.get(key);
        if (values != null) {
            return values;
        }
        if (shared != null) {
            values = shared.get(key);
            if (values != null) {
                columns.put(key, values);
                return values;
            }
        }
        values = new double[layers + 1];
        int solid = 0;
        for (int layer = layers; layer >= 0; layer--) {
            int y = minY + layer * height;
            if (solid >= 6 || y < sea - 2 * height) {
                // Below the surface nothing matters any more. A neighbour may still be open here, so keep the last sign.
                values[layer] = solid > 0 ? values[layer + 1] : 1;
                continue;
            }
            values[layer] = density.compute(new DensityFunction.SinglePointContext(x, y, z));
            solid = values[layer] > 0 ? solid + 1 : 0;
            if (values[layer] < CLEARLY_AIR && layer > 0 && y - height > sea) {
                values[layer - 1] = values[layer];
                layer--;
            }
        }
        columns.put(key, values);
        if (shared != null) {
            shared.put(key, values);
        }
        return values;
    }

    /** Remembers the last column, as the noise that only depends on the place is asked for at every height. */
    private static final class Flat implements DensityFunction.SimpleFunction {
        private final DensityFunction wrapped;
        private final boolean ground;
        private boolean filled;
        private int x;
        private int z;
        private double value;

        Flat(DensityFunction wrapped, boolean ground) {
            this.wrapped = wrapped;
            this.ground = ground;
        }

        @Override
        public double compute(FunctionContext context) {
            if (!filled || x != context.blockX() || z != context.blockZ()) {
                x = context.blockX();
                z = context.blockZ();
                value = wrapped.compute(ground ? new SinglePointContext(x, 0, z) : context);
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
