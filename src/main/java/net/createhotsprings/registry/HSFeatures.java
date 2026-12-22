package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.worldgen.SpringPoolFeature;
import net.createhotsprings.worldgen.HydrothermalVentFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** World generation: the natural pools over hot springs that well up at the surface. */
public final class HSFeatures {
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, CreateHotSprings.MOD_ID);

    public static final Supplier<SpringPoolFeature> SPRING_POOL = FEATURES.register("spring_pool", () -> new SpringPoolFeature(false));
    public static final Supplier<SpringPoolFeature> ALPINE_POOL = FEATURES.register("alpine_pool", () -> new SpringPoolFeature(true));

    public static final Supplier<net.createhotsprings.worldgen.YellowstonePoolFeature> YELLOWSTONE_POOL = FEATURES.register("yellowstone_pool",
        net.createhotsprings.worldgen.YellowstonePoolFeature::new);

    public static final Supplier<HydrothermalVentFeature> HYDROTHERMAL_VENT = FEATURES.register("hydrothermal_vent",
        HydrothermalVentFeature::new);

    public static final Supplier<net.createhotsprings.worldgen.HellValleyFeature> HELL_VALLEY = FEATURES.register("hell_valley",
        net.createhotsprings.worldgen.HellValleyFeature::new);

    public static final Supplier<net.createhotsprings.worldgen.CaveSpringFeature> CAVE_SPRING = FEATURES.register("cave_spring",
        net.createhotsprings.worldgen.CaveSpringFeature::new);
    public static final Supplier<net.createhotsprings.river.RiverSpringFeature> RIVER_SPRING = FEATURES.register("river_spring",
        net.createhotsprings.river.RiverSpringFeature::new);

    private HSFeatures() { }

    public static void register(IEventBus bus) {
        FEATURES.register(bus);
    }
}
