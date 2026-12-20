package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.worldgen.SpringPoolFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** World generation: the natural pools over hot springs that well up at the surface. */
public final class HSFeatures {
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, CreateHotSprings.MOD_ID);

    public static final Supplier<SpringPoolFeature> SPRING_POOL = FEATURES.register("spring_pool", SpringPoolFeature::new);

    private HSFeatures() { }

    public static void register(IEventBus bus) {
        FEATURES.register(bus);
    }
}
