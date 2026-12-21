package net.createhotsprings.worldgen;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringRegion;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** Installs the geothermal biome in the Overworld's existing multi-noise source. */
@EventBusSubscriber(modid = CreateHotSprings.MOD_ID)
public final class HellValleyBiomes {
    public static final ResourceKey<Biome> KEY = ResourceKey.create(Registries.BIOME,
        ResourceLocation.fromNamespaceAndPath(CreateHotSprings.MOD_ID, "hell_valley"));

    private HellValleyBiomes() {
    }

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        var registries = event.getServer().registryAccess();
        var generator = registries.registryOrThrow(Registries.LEVEL_STEM).get(LevelStem.OVERWORLD).generator();
        var biome = registries.registryOrThrow(Registries.BIOME).getHolderOrThrow(KEY);
        if (install(generator.getBiomeSource(), biome)) {
            // World creation may already have validated the generator's feature order.
            generator.refreshFeaturesPerStep();
        }
    }

    public static boolean install(BiomeSource source, Holder<Biome> biome) {
        if (source instanceof HellValleyBiomeSource injectable) {
            injectable.chs$installHellValley(biome);
            return true;
        }
        return false;
    }

    /** A narrow, continuous intersection of inland, erosion, humidity and ridge noise.
     * Depth is near the surface or above it, so the underlying cave biomes survive.
     */
    public static boolean matches(Climate.TargetPoint climate, Holder<Biome> original) {
        if (climate.depth() > Climate.quantizeCoord(0.22F)
                || climate.continentalness() < Climate.quantizeCoord(0.12F)
                || climate.erosion() < Climate.quantizeCoord(-0.40F)
                || climate.erosion() > Climate.quantizeCoord(0.25F)
                || climate.humidity() < Climate.quantizeCoord(-0.18F)
                || climate.humidity() > Climate.quantizeCoord(0.25F)
                || climate.weirdness() < Climate.quantizeCoord(0.12F)
                || climate.weirdness() > Climate.quantizeCoord(0.52F)) {
            return false;
        }
        var region = SpringRegion.of(original);
        return region != SpringRegion.NONE && region != SpringRegion.COAST
            && region != SpringRegion.STONY_SHORE && !region.surfaceWaterSprings();
    }
}
