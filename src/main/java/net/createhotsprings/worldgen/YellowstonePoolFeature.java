package net.createhotsprings.worldgen;

import java.util.HashMap;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Turns Terralith's Yellowstone puddles into hot sulfur springs (see {@link YellowstonePools}). Placed after Terralith's own features. */
public class YellowstonePoolFeature extends Feature<NoneFeatureConfiguration> {
    private static final TagKey<Biome> YELLOWSTONE = TagKey.create(Registries.BIOME, CreateHotSprings.id("yellowstone"));

    public YellowstonePoolFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var server = level.getLevel();
        // Working out a chunk's spring samples the terrain, so each chunk is asked once.
        Map<ChunkPos, Boolean> springs = new HashMap<>();
        return YellowstonePools.convert(level, new ChunkPos(context.origin()), context.random(),
            pos -> level.getBiome(pos).is(YELLOWSTONE),
            chunk -> springs.computeIfAbsent(chunk, key ->
                SpringSources.generated(server, key).filter(spring -> spring.region() == SpringRegion.YELLOWSTONE).isPresent())) > 0;
    }
}
