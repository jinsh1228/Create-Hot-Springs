package net.createhotsprings.gametest;

import java.util.List;
import java.util.Optional;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.town.HillsideTown;
import net.createhotsprings.town.OnsenTown;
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
import net.minecraft.world.level.block.Rotation;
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
        for (var floor : List.of(net.minecraft.world.level.block.Blocks.PRISMARINE_BRICKS,
                net.minecraft.world.level.block.Blocks.SEA_LANTERN)) {
            h.assertTrue(net.createhotsprings.bath.BathShape.wall(floor.defaultBlockState()), "Town bath floor must hold water");
        }
        int vents = 0;
        int intakes = 0;
        int saunaStoves = 0;
        int chairs = 0;
        var plan = new TownPlan(List.of(0L, 0L, 1L, 0L, 2L, 0L));
        var size = new net.minecraft.core.Vec3i(32, 36, 32);
        for (int tx = 0; tx < 6; tx++) {
            for (int tz = 0; tz < 6; tz++) {
                var template = manager.get(CreateHotSprings.id(OnsenTown.tileName(tx, tz))).orElseThrow();
                h.assertTrue(template.getSize().equals(size), "Every tile has the fixed size");
                saunaStoves += template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), HSBlocks.SAUNA_STOVE.get()).size();
                chairs += template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), HSBlocks.REST_CHAIR.get()).size();
                vents += template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), HSBlocks.SPRING_VENT.get()).size();
                var origin = OnsenTown.tileOrigin(BlockPos.ZERO, tx, tz, Rotation.NONE);
                for (var block : List.of(HSBlocks.SPRING_VENT.get(), HSBlocks.BATH_SPOUT.get())) {
                    for (var info : template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block)) {
                        if (info.nbt() == null || !info.nbt().contains("town_intake")) {
                            continue;
                        }
                        intakes++;
                        int lane = info.nbt().getInt("town_line");
                        var receiver = new BlockPos(-4 + lane * 4, 0, 13);
                        for (var rotation : Rotation.values()) {
                            var settings = new StructurePlaceSettings().setRotation(rotation);
                            var processed = plan.processBlock(level, origin, origin, info, info, settings);
                            var offset = BlockPos.of(processed.nbt().getLong("town_offset"));
                            var actual = origin.offset(info.pos()).rotate(rotation).offset(offset);
                            h.assertTrue(actual.equals(receiver.rotate(rotation)), "Intake targets its rotated receiver across tiles");
                            h.assertTrue(processed.nbt().getLong("town_supply") == lane, "Intake uses its assigned spring");
                        }
                    }
                }
            }
        }
        h.assertTrue(vents == 3 && intakes == 8, "Three sources, four baths and one footbath");
        h.assertTrue(saunaStoves == 2 && chairs >= 8, "Both wings have a sauna and open-air seating");
        var town = access.registryOrThrow(Registries.STRUCTURE).getOrThrow(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE, id));
        var flat = new FlatLevelSource(FlatLevelGeneratorSettings.getDefault(access.lookupOrThrow(Registries.BIOME),
            access.lookupOrThrow(Registries.STRUCTURE_SET), access.lookupOrThrow(Registries.PLACED_FEATURE)));
        for (int i = 0; i < 4096; i++) {
            var pos = new ChunkPos(i, 2);
            var start = town.generate(access, flat, flat.getBiomeSource(), level.getChunkSource().randomState(),
                manager, 42L, pos, 0, level, town.biomes()::contains);
            if (start.isValid()) {
                var pieces = start.getPieces();
                h.assertTrue(pieces.size() == 36, "Town has 36 pieces");
                int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
                int maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
                int centerPieces = 0;
                for (int a = 0; a < pieces.size(); a++) {
                    var bounds = pieces.get(a).getBoundingBox();
                    h.assertTrue(bounds.getXSpan() == 32 && bounds.getYSpan() == 36 && bounds.getZSpan() == 32,
                        "Rotated tile dimensions");
                    minX = Math.min(minX, bounds.minX());
                    minZ = Math.min(minZ, bounds.minZ());
                    maxX = Math.max(maxX, bounds.maxX());
                    maxZ = Math.max(maxZ, bounds.maxZ());
                    if (bounds.isInside(pos.getMiddleBlockPosition(-60))) {
                        centerPieces++;
                    }
                    for (int b = 0; b < a; b++) {
                        h.assertTrue(!bounds.intersects(pieces.get(b).getBoundingBox()), "Tiles must not overlap");
                    }
                }
                h.assertTrue(maxX - minX + 1 == 192 && maxZ - minZ + 1 == 192 && centerPieces == 1,
                    "Rotated town must cover the full footprint around its spring");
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

    /** Use the Overworld noise terrain at the natural screenshot site, even on the flat test server. */
    @GameTest(template = "empty")
    public static void naturalTownSite(GameTestHelper h) {
        var level = h.getLevel();
        var access = level.registryAccess();
        var preset = access.registryOrThrow(Registries.WORLD_PRESET)
            .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL);
        var generator = preset.createWorldDimensions().overworld();
        var random = net.minecraft.world.level.levelgen.RandomState.create(
            access.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD),
            access.lookupOrThrow(Registries.NOISE), 12345L);
        var state = generator.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, 12345L);
        var id = CreateHotSprings.id("onsen_town");
        var placement = access.registryOrThrow(Registries.STRUCTURE_SET).get(id).placement();
        var town = access.registryOrThrow(Registries.STRUCTURE).get(id);
        var pos = new ChunkPos(960, 1426);
        h.assertTrue(placement.isStructureChunk(state, pos.x, pos.z), "Spread and village exclusion");
        var start = town.generate(access, generator, generator.getBiomeSource(), random,
            level.getStructureManager(), 12345L, pos, 0, level, town.biomes()::contains);
        h.assertTrue(start.isValid() && start.getPieces().size() == 36, "Complete town on noise terrain");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void hillSite(GameTestHelper h) {
        var level = h.getLevel();
        var access = level.registryAccess();
        var preset = access.registryOrThrow(Registries.WORLD_PRESET)
            .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL);
        var generator = preset.createWorldDimensions().overworld();
        var random = net.minecraft.world.level.levelgen.RandomState.create(
            access.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD),
            access.lookupOrThrow(Registries.NOISE), 12345L);
        var state = generator.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, 12345L);
        var id = CreateHotSprings.id("hillside_town");
        var placement = access.registryOrThrow(Registries.STRUCTURE_SET).get(id).placement();
        var town = access.registryOrThrow(Registries.STRUCTURE).get(id);
        for (var pos : List.of(new ChunkPos(836, 507), new ChunkPos(667, 816))) {
            h.assertTrue(placement.isStructureChunk(state, pos.x, pos.z), "Expected natural hillside site " + pos);
            var start = town.generate(access, generator, generator.getBiomeSource(), random,
                level.getStructureManager(), 12345L, pos, 0, level, town.biomes()::contains);
            var pieces = start.getPieces();
            h.assertTrue(start.isValid() && pieces.size() == 20, "Incomplete hillside " + pos);
            for (int i = 0; i < pieces.size(); i++) {
                var box = pieces.get(i).getBoundingBox();
                h.assertTrue(box.getXSpan() == 32 && box.getZSpan() == 32 && box.getYSpan() == 64,
                    "Unexpected tile dimensions");
                for (int j = 0; j < i; j++) {
                    h.assertTrue(!box.intersects(pieces.get(j).getBoundingBox()), "Overlapping hillside pieces");
                }
            }
            h.assertTrue(pieces.getFirst().getBoundingBox().minY() - pieces.get(4).getBoundingBox().minY() == 48,
                "Incorrect hillside rise");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void hillsidePlumbing(GameTestHelper h) {
        var level = h.getLevel();
        var plan = new TownPlan(List.of(10L, 0L, 11L, 0L, 12L, 0L));
        int intakes = 0;
        var headers = new java.util.HashSet<BlockPos>();
        for (int tx = 0; tx < 4; tx++) {
            for (int tz = 0; tz < 5; tz++) {
                var tile = level.getStructureManager().get(CreateHotSprings.id("hillside_town/" + tx + "_" + tz)).orElseThrow();
                var origin = HillsideTown.tileOrigin(BlockPos.ZERO, tx, tz, Rotation.NONE);
                for (var block : List.of(HSBlocks.SPRING_VENT.get(), HSBlocks.BATH_SPOUT.get())) {
                    for (var info : tile.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block)) {
                        var pos = origin.offset(info.pos());
                        if (info.nbt() == null || !info.nbt().contains("town_intake")) {
                            headers.add(pos);
                            continue;
                        }
                        intakes++;
                        int lane = info.nbt().getInt("town_line");
                        var target = new BlockPos(9 + 4 * lane, 23, -36);
                        for (var rotation : Rotation.values()) {
                            var settings = new StructurePlaceSettings().setRotation(rotation);
                            var transformed = plan.processBlock(level, origin, origin, info, info, settings);
                            var offset = BlockPos.of(transformed.nbt().getLong("town_offset"));
                            h.assertTrue(pos.rotate(rotation).offset(offset).equals(target.rotate(rotation)), "Broken hill connection");
                            h.assertTrue(transformed.nbt().getLong("town_supply") == 10 + lane, "Wrong hill spring");
                        }
                    }
                }
            }
        }
        h.assertTrue(intakes == 8 && headers.size() == 3, "Three vents, three headers and five baths");
        for (int lane = 0; lane < 3; lane++) {
            h.assertTrue(headers.contains(new BlockPos(9 + 4 * lane, 23, -36)), "Missing hill header");
        }
        h.succeed();
    }
}
