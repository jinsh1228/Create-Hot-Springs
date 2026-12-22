package net.createhotsprings.worldgen;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringRegion;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** Installs the geothermal biome in the Overworld's existing multi-noise source. */
@EventBusSubscriber(modid = CreateHotSprings.MOD_ID)
public final class HellValleyBiomes {
    public static final ResourceKey<Biome> KEY = ResourceKey.create(Registries.BIOME,
        ResourceLocation.fromNamespaceAndPath(CreateHotSprings.MOD_ID, "hell_valley"));

    /** Rivers and the sea keep the ground below this height. */
    public static final double LOWEST = 66;

    /** A valley ends about 40 blocks below its ground, so there is none below this height. */
    public static final int DEEPEST = 16;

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

    /**
     * The biome of a place in a valley between mountains, given in quarters of a chunk side: hell valley where the ground there is of a kind
     * that may turn into one. The underground biomes below it survive.
     */
    public static boolean replaces(Climate.TargetPoint climate, Holder<Biome> original) {
        if (climate.depth() > Climate.quantizeCoord(0.32F)) {
            return false;
        }
        var region = SpringRegion.of(original);
        return region != SpringRegion.NONE && region != SpringRegion.COAST && region != SpringRegion.STONY_SHORE && !region.surfaceWaterSprings();
    }

    /** Whether the surface of a column of the noise, given in quarters of a chunk side, belongs to a hell valley. Reads no chunk. */
    public static boolean surface(MultiNoiseBiomeSource source, Climate.Sampler sampler, int quartX, int quartZ) {
        var valleys = ((HellValleyBiomeSource) (Object) source).chs$valleys(sampler);
        if (valleys == null || !valleys.contains(QuartPos.toBlock(quartX), QuartPos.toBlock(quartZ))) {
            return false;
        }
        var climate = sampler.sample(quartX, 16, quartZ);
        var ground = new Climate.TargetPoint(climate.temperature(), climate.humidity(), climate.continentalness(), climate.erosion(), 0,
            climate.weirdness());
        return replaces(ground, source.getNoiseBiome(ground));
    }
}
