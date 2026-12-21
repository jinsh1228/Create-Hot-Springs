package net.createhotsprings.gametest;

import java.util.Optional;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.town.TownSprings;
import net.createhotsprings.town.TownPlan;
import net.createhotsprings.town.Yumori;
import net.createhotsprings.town.BathFurniture;
import net.createhotsprings.town.BasketEntity;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.flow.Settling;
import net.createhotsprings.registry.HSItems;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownGameTests {
    @GameTest(template = "empty")
    public static void townGeneration(GameTestHelper h) {
        var level = h.getLevel();
        var access = level.registryAccess();
        var id = CreateHotSprings.id("onsen_town");
        var manager = level.getStructureManager();
        var template = manager.get(id).orElseThrow();
        h.assertTrue(template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), HSBlocks.SPRING_VENT.get()).size() == 3,
            "Three independent headwaters");
        var town = access.registryOrThrow(Registries.STRUCTURE).getOrThrow(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE, id));
        var flat = new FlatLevelSource(FlatLevelGeneratorSettings.getDefault(access.lookupOrThrow(Registries.BIOME),
            access.lookupOrThrow(Registries.STRUCTURE_SET), access.lookupOrThrow(Registries.PLACED_FEATURE)));
        for (int i = 0; i < 4096; i++) {
            var pos = new ChunkPos(i, 2);
            var start = town.generate(access, flat, flat.getBiomeSource(), level.getChunkSource().randomState(),
                manager, 42L, pos, 0, level, town.biomes()::contains);
            if (start.isValid()) {
                var bounds = start.getPieces().getFirst().getBoundingBox();
                h.assertTrue(bounds.getXSpan() * bounds.getZSpan() == 57 * 77
                    && bounds.isInside(pos.getMiddleBlockPosition(-60)),
                    "Rotated town must include its spring and intake lines");
                h.succeed();
                return;
            }
        }
        h.fail("No valid town on the reference plain");
    }

    @GameTest(template = "empty")
    public static void separateTownIntakes(GameTestHelper h) {
        var sources = new SpringSources(h.getLevel());
        var center = new ChunkPos(0, 0);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                sources.place(new ChunkPos(x, z), Optional.empty());
            }
        }
        place(sources, center, SpringArchetype.CHLORIDE);
        place(sources, new ChunkPos(-1, -1), SpringArchetype.CHLORIDE);
        h.assertTrue(center.equals(TownSprings.select(sources, center, 1)), "Fall back to the central source");
        var sulfur = new ChunkPos(1, 0);
        var iron = new ChunkPos(2, 0);
        place(sources, sulfur, SpringArchetype.SULFUR);
        place(sources, iron, SpringArchetype.IRON);
        h.assertTrue(center.equals(TownSprings.select(sources, center, 0)), "Indoor baths use the local spring");
        h.assertTrue(sulfur.equals(TownSprings.select(sources, center, 1)), "Skip duplicate spring types");
        h.assertTrue(iron.equals(TownSprings.select(sources, center, 2)), "Third distinct spring for the footbath");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void climateAndHeatLoss(GameTestHelper h) {
        h.assertTrue(TownPlan.covers(333.15, 263.15) > TownPlan.covers(333.15, 303.15),
            "Cold air needs more insulation");
        h.assertTrue(TownPlan.covers(315.15, 288.15) > TownPlan.covers(368.15, 288.15),
            "Very hot springs need more open flumes");
        h.assertTrue(TownPlan.equipment(300, 263) >= 64, "Allow for a heat source on cold routes");
        for (int k = 263; k <= 373; k++) {
            double output = TownPlan.regulate(k);
            h.assertTrue(output >= 311.15 && output <= 315.15, "Bath inlet within 38 to 42 degrees");
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "yumori")
    public static void yumoriHarvest(GameTestHelper h) {
        var station = new BlockPos(2, 1, 2);
        var channel = station.east(2);
        h.setBlock(station, HSBlocks.FURNISHINGS.get(BathFurniture.Kind.YUMORI_BASKET).get());
        h.setBlock(channel, HSBlocks.FLUMES.get(FlumeWood.SPRUCE).get());
        var flume = (ChannelEntity) h.getBlockEntity(channel);
        var basket = (BasketEntity) h.getBlockEntity(station);
        flume.previewDeposit(Settling.MAX_YUNOHANA * Settling.SULFUR_PER_YUNOHANA);
        h.assertTrue(Yumori.harvest(h.getLevel(), h.absolutePos(station)), "Worker harvests full flume");
        h.assertTrue(basket.getItem(0).is(HSItems.YUNOHANA.get()) && basket.getItem(0).getCount() == 16
            && flume.yunohana() == 0, "Move the deposit into storage without duplication");
        for (int i = 0; i < basket.getContainerSize(); i++) {
            basket.setItem(i, new net.minecraft.world.item.ItemStack(HSItems.YUNOHANA.get(), 64));
        }
        flume.previewDeposit(Settling.SULFUR_PER_YUNOHANA);
        h.assertTrue(!Yumori.harvest(h.getLevel(), h.absolutePos(station)) && flume.yunohana() == 1,
            "A full basket leaves minerals in the flume");
        h.succeed();
    }

    private static void place(SpringSources sources, ChunkPos pos, SpringArchetype type) {
        var composition = type.compose(new XoroshiroRandomSource(9L));
        var data = new SpringData(Level.OVERWORLD, pos.x, pos.z, 313.15f, (float) composition.ph(), composition.constituents());
        sources.place(pos, Optional.of(new SpringSource(data, 5, false, SpringRegion.LOWLAND, type)));
    }
}
