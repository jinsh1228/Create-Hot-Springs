package net.createhotsprings.worldgen;

import com.mojang.logging.LogUtils;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import org.slf4j.Logger;

/**
 * The density of the terrain with caches of our own in it. Mods that speed up the generator may replace the density with code that only takes
 * their own caches: C2ME compiles it and keeps the original beside it. Where nothing takes our caches, the caller has to ask the generator for
 * each height, which is slower but always works.
 */
public final class TerrainDensity {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** The method that C2ME adds to every noise router. It answers null for a router that was not compiled. */
    private static final String ORIGINAL = "c2me$getOriginalNoiseRouter";
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    private TerrainDensity() {
    }

    /** The final density of the terrain with the visitor applied, or nothing where it cannot be applied. */
    public static Optional<DensityFunction> with(RandomState random, DensityFunction.Visitor visitor) {
        return with(original(random.router()).finalDensity(), visitor);
    }

    /** Applies the visitor, or answers nothing where the function does not take what the visitor puts in. */
    public static Optional<DensityFunction> with(DensityFunction density, DensityFunction.Visitor visitor) {
        try {
            return Optional.of(density.mapAll(visitor));
        } catch (RuntimeException | LinkageError problem) {
            if (WARNED.compareAndSet(false, true)) {
                LOGGER.warn("The terrain density {} does not take our caches. Heights come from the chunk generator, which is slower.",
                    density.getClass().getName(), problem);
            }
            return Optional.empty();
        }
    }

    private static NoiseRouter original(NoiseRouter router) {
        try {
            return router.getClass().getMethod(ORIGINAL).invoke(router) instanceof NoiseRouter kept ? kept : router;
        } catch (ReflectiveOperationException absent) {
            return router;
        }
    }
}
