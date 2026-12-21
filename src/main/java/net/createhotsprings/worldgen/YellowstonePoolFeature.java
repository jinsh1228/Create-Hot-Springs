package net.createhotsprings.worldgen;

import java.util.HashMap;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Turns Terralith's Yellowstone puddles into hot sulfur springs (see {@link YellowstonePools}). Placed after Terralith's own features. */
public class YellowstonePoolFeature extends Feature<NoneFeatureConfiguration> {
    private static final TagKey<Biome> YELLOWSTONE = TagKey.create(Registries.BIOME, CreateHotSprings.id("yellowstone"));

    private static final TagKey<Biome> CALDERA = TagKey.create(Registries.BIOME, CreateHotSprings.id("caldera"));

    public YellowstonePoolFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var server = level.getLevel();
        var chunk = level instanceof WorldGenRegion region ? region.getCenter() : new ChunkPos(context.origin());
        // Working out a chunk's spring samples the terrain, so each chunk is asked once.
        Map<ChunkPos, Boolean> springs = new HashMap<>();
        return YellowstonePools.convert(level, chunk, context.random(),
            pos -> level.getBiome(pos).is(YELLOWSTONE),
            pos -> level.getBiome(pos).is(CALDERA),
            candidate -> springs.computeIfAbsent(candidate, key ->
                SpringSources.generated(server, key).filter(spring -> spring.region().surfaceWaterSprings()).isPresent())) > 0;
    }
}
