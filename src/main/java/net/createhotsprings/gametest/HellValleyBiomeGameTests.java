package net.createhotsprings.gametest;

import com.mojang.logging.LogUtils;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.HellValleyBiomes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HellValleyBiomeGameTests {
    private static final long SEED = 12345L;

    @GameTest(template = "empty")
    public static void hellValleyIsSelectedAndLocatable(GameTestHelper h) {
        // GameTest worlds are flat. Use the real registered Overworld preset, noise settings,
        // biome registry and sampler to exercise world generation without loading distant chunks.
        var registries = h.getLevel().registryAccess();
        var presets = registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
        var preset = presets.getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
        var source = MultiNoiseBiomeSource.createFromPreset(preset);
        var direct = MultiNoiseBiomeSource.createFromList(preset.value().parameters());
        var nether = MultiNoiseBiomeSource.createFromPreset(presets.getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.NETHER));
        var biome = registries.registryOrThrow(Registries.BIOME).getHolderOrThrow(HellValleyBiomes.KEY);
        h.assertTrue(biome.is(BiomeTags.IS_OVERWORLD) && SpringRegion.of(biome) == SpringRegion.HELL_VALLEY,
            "Hell Valley is a registered sulfur-spring Overworld biome");
        h.assertTrue(!source.possibleBiomes().contains(biome), "Warm the original possible-biome cache before installation");
        h.assertTrue(HellValleyBiomes.install(source, biome) && HellValleyBiomes.install(direct, biome),
            "Both preset and direct-list multi-noise sources support installation");
        h.assertTrue(source.possibleBiomes().contains(biome) && direct.possibleBiomes().contains(biome),
            "Hell Valley is advertised to the locate command and the feature sorter");
        h.assertTrue(!nether.possibleBiomes().contains(biome), "Unmodified Nether sources do not advertise Hell Valley");

        var candidate = Climate.target(0.2F, 0.0F, 0.35F, -0.1F, 0.0F, 0.3F);
        h.assertTrue(source.getNoiseBiome(candidate).is(HellValleyBiomes.KEY)
            && direct.getNoiseBiome(candidate).is(HellValleyBiomes.KEY), "An inland geothermal climate selects the new biome");
        h.assertTrue(!source.getNoiseBiome(Climate.target(0.2F, 0.0F, -0.8F, -0.1F, 0.0F, 0.3F)).is(HellValleyBiomes.KEY),
            "Ocean climate is excluded");
        h.assertTrue(!source.getNoiseBiome(Climate.target(0.2F, 0.0F, 0.35F, -0.1F, 0.9F, 0.3F)).is(HellValleyBiomes.KEY),
            "Deep biome selection is preserved");

        var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var generator = new NoiseBasedChunkGenerator(source, settings);
        generator.validate();
        var state = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), SEED);
        var sampler = state.sampler();
        BlockPos found = null;
        for (int x = -4096; x <= 4096 && found == null; x += 64) {
            for (int z = -4096; z <= 4096; z += 64) {
                int qx = QuartPos.fromBlock(x);
                int qz = QuartPos.fromBlock(z);
                if (!source.getNoiseBiome(qx, QuartPos.fromBlock(192), qz, sampler).is(HellValleyBiomes.KEY)) {
                    continue;
                }
                int y = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, h.getLevel(), state) - 1;
                int qy = QuartPos.fromBlock(y);
                if (y >= settings.value().seaLevel()
                        && source.getNoiseBiome(qx, qy, qz, sampler).is(HellValleyBiomes.KEY)
                        && source.getNoiseBiome(qx + 1, qy, qz, sampler).is(HellValleyBiomes.KEY)
                        && source.getNoiseBiome(qx, qy, qz + 1, sampler).is(HellValleyBiomes.KEY)) {
                    found = new BlockPos(x, y, z);
                    break;
                }
            }
        }
        h.assertTrue(found != null, "Seed " + SEED + " has a contiguous surface Hell Valley patch within 4096 blocks");
        var located = source.findClosestBiome3d(found, 64, 32, 16, holder -> holder.is(HellValleyBiomes.KEY),
            sampler, h.getLevel());
        h.assertTrue(located != null && located.getSecond().is(HellValleyBiomes.KEY), "The real biome locate algorithm finds Hell Valley");
        LogUtils.getLogger().info("Hell Valley sample, seed {}: {}", SEED, found);
        h.succeed();
    }
}
