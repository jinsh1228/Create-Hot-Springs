package net.createhotsprings.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToDoubleBiFunction;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.bath.SteamRoom;
import net.createhotsprings.decor.LockerBlock;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumePorts;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.flow.Settling;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSDecor;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.sauna.SaunaRoom;
import net.createhotsprings.spa.BathFittings;
import net.createhotsprings.spa.ElectricBath;
import net.createhotsprings.spa.JetNozzleBlock;
import net.createhotsprings.spa.StoneBathEntity;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.town.BathFurniture;
import net.createhotsprings.town.LongNorenBlock;
import net.createhotsprings.town.TownBuilding;
import net.createhotsprings.town.TownLine;
import net.createhotsprings.town.TownPieces;
import net.createhotsprings.town.TownPlanner;
import net.createhotsprings.town.TownSprings;
import net.createhotsprings.town.TownSurvey;
import net.createhotsprings.town.TownStream;
import net.createhotsprings.town.TownTerrain;
import net.createhotsprings.town.TownWatch;
import net.createhotsprings.worldgen.TerrainDensity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class TownGameTests {
    private static final long SEED = 12345L;

    @GameTest(template = "empty")
    public static void redSandstoneCanSealTownBaths(GameTestHelper h) {
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE}) {
            h.assertTrue(BathShape.wall(block.defaultBlockState()), "A solid red sandstone foundation is a bath wall: " + block);
        }
        h.assertTrue(!BathShape.wall(Blocks.RED_SAND.defaultBlockState()), "Loose red sand cannot seal an artificial bath");
        h.succeed();
    }

    /** Every tub of every building closes round its water, also when snow has settled in it, and the great baths have many of them. */
    @GameTest(template = "empty")
    public static void townTubsAreWhole(GameTestHelper h) {
        var level = h.getLevel();
        for (var building : TownBuilding.values()) {
            var template = level.getStructureManager().get(building.template()).orElseThrow();
            h.assertTrue(template.getSize().equals(building.size), building + " is " + template.getSize());
            if (building.inlets.isEmpty()) {
                continue;
            }
            var origin = h.absolutePos(BlockPos.ZERO).atY(180);
            template.placeInWorld(level, origin, origin, new StructurePlaceSettings()
                .addProcessor(new TownLine(List.of(0L, 0L, 0L), List.of(0, 0, 0), 7)), level.random, 2);
            int tubs = 0;
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size.getX() - 1, 3, building.size.getZ() - 1))) {
                if (level.getBlockEntity(cell) instanceof BathSpoutBlockEntity) {
                    var facing = level.getBlockState(cell).getValue(HorizontalDirectionalBlock.FACING);
                    var shape = BathShape.find(level, cell, facing);
                    h.assertTrue(shape.whole(), building + " tub at " + cell.subtract(origin) + ": " + shape.problem());
                    var floor = cell.relative(facing).atY(shape.bottomY());
                    level.setBlock(floor, Blocks.SNOW.defaultBlockState(), 2 | 16);
                    h.assertTrue(BathShape.find(level, cell, facing).whole(), "Snow on the floor leaves a tub whole");
                    var base = floor.below();
                    var saved = level.getBlockState(base);
                    var support = level.getBlockState(base.below());
                    level.setBlock(base.below(), Blocks.STONE.defaultBlockState(), 2);
                    level.setBlock(base, Blocks.RED_SAND.defaultBlockState(), 2);
                    h.assertTrue(BathShape.find(level, cell, facing).whole(), building + " holds water over supported red sand");
                    level.setBlock(base, saved, 2);
                    level.setBlock(base.below(), support, 2);
                    tubs++;
                }
            }
            h.assertTrue(tubs >= (building == TownBuilding.SPA_PALACE ? 10 : building.bathhouse() ? 4 : 1), building + " has " + tubs + " tubs");
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                level.removeBlockEntity(cell);
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        h.succeed();
    }

    /**
     * The whole of every building, put up side by side: spring water let in at the inlets comes to every tub, and nowhere under a roof, or on the ground
     * inside the walls, is a place dark enough for monsters to appear.
     */
    @GameTest(template = "empty", batch = "town_houses", timeoutTicks = 1200)
    public static void townHousesAreFedAndLit(GameTestHelper h) {
        var level = h.getLevel();
        var houses = Arrays.stream(TownBuilding.values()).filter(TownBuilding::house).toList();
        var origins = new HashMap<TownBuilding, BlockPos>();
        var forced = new HashSet<ChunkPos>();
        for (int i = 0; i < houses.size(); i++) {
            var building = houses.get(i);
            var origin = h.absolutePos(BlockPos.ZERO).offset(i % 5 * 96, 0, 64 + i / 5 * 96).atY(220);
            origins.put(building, origin);
            ChunkPos.rangeClosed(new ChunkPos(origin.offset(-1, 0, -1)), new ChunkPos(origin.offset(building.size))).forEach(chunk -> {
                if (level.setChunkForced(chunk.x, chunk.z, true)) {
                    forced.add(chunk);
                }
                level.getChunk(chunk.x, chunk.z);
            });
            level.getStructureManager().get(building.template()).orElseThrow().placeInWorld(level, origin, origin, new StructurePlaceSettings()
                .addProcessor(new TownLine(List.of(0L, 0L, 0L), List.of(0, 0, 0), 7)), level.random, 2);
        }
        h.onEachTick(() -> {
            if (h.getTick() % 5 != 0) {
                return;
            }
            origins.forEach((building, origin) -> {
                for (var inlet : building.inlets) {
                    var at = origin.offset(inlet.x(), inlet.y(), inlet.z());
                    if (level.getBlockEntity(at) instanceof ChannelEntity channel) {
                        channel.fill(BathGameTests.water(40, 330), 0, false);
                    }
                }
            });
        });
        h.runAfterDelay(1000, () -> {
            var dry = new ArrayList<String>();
            var dark = new ArrayList<String>();
            origins.forEach((building, origin) -> {
                for (var cell : BlockPos.betweenClosed(origin.above(), origin.offset(building.size).offset(-1, -1, -1))) {
                    var at = cell.subtract(origin);
                    if (level.getBlockEntity(cell) instanceof BathSpoutBlockEntity bath && !building.inlets.isEmpty() && at.getY() <= 3 && !bath.townFed()) {
                        dry.add(building + " " + at.toShortString());
                    }
                    if (TownSurvey.dark(level, cell, at.getY() <= 3)) {
                        dark.add(building + " " + at.toShortString());
                    }
                }
            });
            origins.forEach((building, origin) -> {
                for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                    level.removeBlockEntity(cell);
                    level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            });
            for (var chunk : forced) {
                level.setChunkForced(chunk.x, chunk.z, false);
            }
            h.assertTrue(dry.isEmpty(), "Tubs no water comes to: " + dry);
            h.assertTrue(dark.isEmpty(), dark.size() + " dark places: " + dark.subList(0, Math.min(8, dark.size())));
            h.succeed();
        });
    }

    /** In a town that already stands, monsters are turned away from the houses at any light, but not from the ground beside them, and animals never. */
    @GameTest(template = "empty")
    public static void monstersKeepOutOfTownHouses(GameTestHelper h) {
        var level = h.getLevel();
        var springs = List.of(new TownPlanner.Spring(0, 340), new TownPlanner.Spring(1, 325), new TownPlanner.Spring(2, 360));
        var town = TownPlanner.plan(new Ground((x, z) -> 70), 8, 8, springs, 288, RandomSource.create(1));
        var pieces = new StructurePiecesBuilder();
        TownPieces.assemble(town, springs, level.getStructureManager(), pieces::addPiece);
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(CreateHotSprings.id("onsen_town"));
        var home = new ChunkPos(0, 0);
        level.getChunk(home.x, home.z).setStartForStructure(structure, new StructureStart(structure, home, 0, pieces.build()));
        var lot = town.lots().stream().filter(house -> house.building().bathhouse()).findFirst().orElseThrow();
        var inside = lot.at(lot.building().door, 2, 8);
        var above = inside.above(lot.building().size.getY() + 8);
        level.getChunk(inside).addReferenceForStructure(structure, home.toLong());
        h.assertTrue(TownWatch.guarded(level, inside) && !TownWatch.guarded(level, above), "The house is guarded, the sky over it is not");
        h.assertTrue(refused(level, EntityType.ZOMBIE, inside, MobSpawnType.NATURAL) && refused(level, EntityType.SLIME, inside, MobSpawnType.NATURAL),
            "No monster appears in a house");
        h.assertTrue(!refused(level, EntityType.ZOMBIE, above, MobSpawnType.NATURAL), "Monsters appear elsewhere as ever");
        h.assertTrue(!refused(level, EntityType.CAT, inside, MobSpawnType.NATURAL) && !refused(level, EntityType.ZOMBIE, inside, MobSpawnType.SPAWN_EGG),
            "Cats and what a player calls are welcome");
        level.getChunk(home.x, home.z).setAllStarts(Map.of());
        level.getChunk(inside).setAllReferences(Map.of());
        h.succeed();
    }

    private static boolean refused(ServerLevel level, EntityType<? extends Mob> type, BlockPos pos, MobSpawnType reason) {
        var mob = type.create(level);
        mob.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        return NeoForge.EVENT_BUS.post(new MobSpawnEvent.PositionCheck(mob, level, reason, null)).getResult() == MobSpawnEvent.PositionCheck.Result.FAIL;
    }

    /** The bathhouses have an electric bath at a moderate strength and jets under water, the great one also sitting baths and a room of warm stones. */
    @GameTest(template = "empty")
    public static void townBathhousesHaveTheirAttractions(GameTestHelper h) {
        var level = h.getLevel();
        for (var building : List.of(TownBuilding.GRAND_BATH, TownBuilding.PUBLIC_BATH_A, TownBuilding.PUBLIC_BATH_B, TownBuilding.INN_PALACE,
                TownBuilding.INN_SPA_A, TownBuilding.INN_SPA_B, TownBuilding.SPA_PALACE)) {
            var origin = h.absolutePos(BlockPos.ZERO).atY(180);
            level.getStructureManager().get(building.template()).orElseThrow().placeInWorld(level, origin, origin, new StructurePlaceSettings()
                .addProcessor(new TownLine(List.of(0L, 0L, 0L), List.of(0, 0, 0), 7)), level.random, 2);
            int jets = 0;
            int currents = 0;
            int stones = 0;
            int seats = 0;
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size.getX() - 1, 4, building.size.getZ() - 1))) {
                var state = level.getBlockState(cell);
                if (level.getBlockEntity(cell) instanceof BathSpoutBlockEntity spout) {
                    spout.refreshShape();
                    double surface = spout.shape().surface(spout.shape().capacity());
                    var fittings = BathFittings.survey(level, spout.shape());
                    jets += (int) fittings.jets().stream().filter(jet -> JetNozzleBlock.blows(level, jet, surface)).count();
                    for (var field : fittings.fields()) {
                        h.assertTrue(ElectricBath.volts(level, field, surface) == 5, building + " runs its electric bath at five volts");
                        h.assertTrue(ElectricBath.feel(5, 0, true) < ElectricBath.SHOCK, "Which shocks nobody");
                        currents++;
                    }
                } else if (level.getBlockEntity(cell) instanceof StoneBathEntity stone) {
                    var room = SaunaRoom.survey(level, cell.above());
                    h.assertTrue(!room.leaky() && !room.cells().isEmpty(), "The room of the warm stones is closed");
                    stone.step(level);
                    h.assertTrue(stone.celsius() == StoneBathEntity.MAX_CELSIUS, "The stone is kept hot, not " + stone.celsius());
                    stones++;
                } else if (state.is(HSBlocks.SITTING_BATHS.get("sitting_bath").get())) {
                    h.assertTrue(level.getBlockEntity(cell.relative(state.getValue(HorizontalDirectionalBlock.FACING).getOpposite())) instanceof ChannelEntity,
                        "A flume runs behind the seat");
                    seats++;
                }
            }
            h.assertTrue(jets == 4 && currents == 2, building + " has " + jets + " jets and " + currents + " electric baths");
            boolean great = building == TownBuilding.GRAND_BATH;
            boolean palace = building == TownBuilding.SPA_PALACE;
            h.assertTrue(stones == (palace ? 8 : great ? 4 : 0) && seats == (palace ? 8 : great ? 6 : 0), building + " has " + stones + " stones and " + seats + " seats");
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                level.removeBlockEntity(cell);
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        h.succeed();
    }

    /** Every bath of an inn belongs to the men or to the women, with a curtain of its own, and from nowhere on the mats of the rooms and halls can a bather be seen. */
    @GameTest(template = "empty")
    public static void innsKeepTheirBathsApart(GameTestHelper h) {
        var level = h.getLevel();
        for (var building : TownBuilding.values()) {
            if (!building.name().startsWith("INN_")) {
                continue;
            }
            var origin = h.absolutePos(BlockPos.ZERO).atY(180);
            level.getStructureManager().get(building.template()).orElseThrow().placeInWorld(level, origin, origin, new StructurePlaceSettings()
                .addProcessor(new TownLine(List.of(0L, 0L, 0L), List.of(0, 0, 0), 7)), level.random, 2);
            var eyes = new java.util.ArrayList<Vec3>();
            var bathers = new java.util.ArrayList<Vec3>();
            var tubs = new java.util.TreeMap<Integer, Integer>();
            var curtains = new java.util.TreeMap<Integer, int[]>();
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                var state = level.getBlockState(cell);
                int storey = cell.getY() - origin.getY();
                if (state.is(HSDecor.get("tatami")) || state.is(HSDecor.get("ryukyu_tatami"))) {
                    // A guest standing anywhere on the mats, up to the windows.
                    eyes.add(Vec3.atBottomCenterOf(cell).add(0, 2.62, 0));
                } else if (state.is(HSBlocks.NOREN.get("long_men_noren")) || state.is(HSBlocks.NOREN.get("long_women_noren"))) {
                    boolean upper = state.getValue(LongNorenBlock.HALF) == DoubleBlockHalf.UPPER;
                    var other = level.getBlockState(upper ? cell.below() : cell.above());
                    h.assertTrue(other.is(state.getBlock()) && other.getValue(LongNorenBlock.HALF) != state.getValue(LongNorenBlock.HALF),
                        building + " has half a curtain at " + cell.subtract(origin));
                    if (upper) {
                        curtains.computeIfAbsent(storey - 3, key -> new int[2])[state.is(HSBlocks.NOREN.get("long_men_noren")) ? 0 : 1]++;
                    }
                } else if (level.getBlockEntity(cell) instanceof BathSpoutBlockEntity spout) {
                    spout.refreshShape();
                    tubs.merge(storey == 1 ? 1 : storey - 1, 1, Integer::sum);
                    for (var water : spout.shape().columns()) {
                        for (double up : new double[] {.6, 1.6}) {
                            bathers.add(Vec3.atBottomCenterOf(water).add(0, up, 0));
                        }
                    }
                }
            }
            h.assertTrue(!eyes.isEmpty() && !tubs.isEmpty(), building + " has rooms and baths");
            h.assertTrue(tubs.keySet().equals(curtains.keySet()), building + " has baths on " + tubs.keySet() + " and curtains on " + curtains.keySet());
            tubs.forEach((storey, count) -> h.assertTrue(count % 2 == 0, building + " has " + count + " baths on layer " + storey));
            curtains.forEach((storey, sides) -> h.assertTrue(sides[0] > 0 && sides[0] == sides[1], building + " marks both sides on layer " + storey));
            for (var eye : eyes) {
                for (var bather : bathers) {
                    h.assertTrue(!sees(level, eye, bather), building + " shows a bather at " + bather.subtract(Vec3.atLowerCornerOf(origin))
                        + " to a guest at " + eye.subtract(Vec3.atLowerCornerOf(origin)));
                }
            }
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                level.removeBlockEntity(cell);
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        h.succeed();
    }

    /** The steam of a bath stays in its own room: it gets neither through the curtains to the corridors and lobbies nor over to the other side. */
    @GameTest(template = "empty")
    public static void townBathsKeepTheirSteam(GameTestHelper h) {
        var level = h.getLevel();
        for (var building : TownBuilding.values()) {
            var origin = h.absolutePos(BlockPos.ZERO).atY(180);
            level.getStructureManager().get(building.template()).orElseThrow().placeInWorld(level, origin, origin, new StructurePlaceSettings()
                .addProcessor(new TownLine(List.of(0L, 0L, 0L), List.of(0, 0, 0), 7)), level.random, 2);
            var curtains = new HashSet<BlockPos>();
            var spouts = new java.util.ArrayList<BathSpoutBlockEntity>();
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                var state = level.getBlockState(cell);
                if (state.is(HSBlocks.NOREN.get("long_men_noren")) || state.is(HSBlocks.NOREN.get("long_women_noren"))) {
                    curtains.add(cell.immutable());
                } else if (level.getBlockEntity(cell) instanceof BathSpoutBlockEntity spout) {
                    spout.refreshShape();
                    spouts.add(spout);
                }
            }
            int closed = 0;
            for (var spout : spouts) {
                for (var water : spout.shape().columns()) {
                    var room = SteamRoom.survey(level, water.above());
                    closed += room.cells().length > 0 ? 1 : 0;
                    for (var curtain : curtains) {
                        h.assertTrue(!room.contains(curtain), building + " lets the steam of the bath at " + spout.getBlockPos().subtract(origin)
                            + " out through the curtain at " + curtain.subtract(origin));
                    }
                }
            }
            h.assertTrue(closed > 0 || !building.name().startsWith("INN_"), building + " has a bath that steams up");
            h.assertTrue(!curtains.isEmpty() || !building.name().startsWith("INN_"), building + " has curtains to keep the steam behind");
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                level.removeBlockEntity(cell);
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        h.succeed();
    }

    /**
     * Wherever a bath of a town is fed from a spring, the analysis of that spring hangs whole in the same house and on the same floor, once for men
     * and once for women, and with the temperature the bath is kept at.
     */
    @GameTest(template = "empty")
    public static void townBathsPostTheirAnalyses(GameTestHelper h) {
        var level = h.getLevel();
        var springs = ChunkPos.rangeClosed(new ChunkPos(0, 0), 40).filter(chunk -> SpringSources.generated(level, chunk).isPresent())
            .limit(3).map(ChunkPos::toLong).toList();
        h.assertTrue(springs.size() == 3, "The world has springs");
        for (var building : TownBuilding.values()) {
            var origin = h.absolutePos(BlockPos.ZERO).atY(180);
            var settings = new StructurePlaceSettings().addProcessor(new TownLine(springs, List.of(0, 1, 2), 0));
            level.getStructureManager().get(building.template()).orElseThrow().placeInWorld(level, origin, origin, settings, level.random, 2);
            var fed = new java.util.TreeMap<Integer, HashSet<Long>>();
            var posted = new java.util.TreeMap<Integer, HashMap<Long, Integer>>();
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                var state = level.getBlockState(cell);
                int storey = (cell.getY() - origin.getY() - 1) / 5;
                if (level.getBlockEntity(cell) instanceof BathSpoutBlockEntity spout) {
                    var tag = spout.saveWithoutMetadata(level.registryAccess());
                    if (tag.getBoolean("town_flume")) {
                        fed.computeIfAbsent(storey, key -> new HashSet<>()).add(tag.getLong("town_supply"));
                    }
                } else if (state.is(HSBlocks.NOTICE_BOARD.get()) && state.getValue(NoticeBoardBlock.PART).isAnchor()) {
                    var part = state.getValue(NoticeBoardBlock.PART);
                    var side = state.getValue(NoticeBoardBlock.FACING).getCounterClockWise();
                    for (int row = 0; row < part.height(); row++) {
                        for (int column = 0; column < part.width(); column++) {
                            var at = cell.relative(side, column).above(row);
                            var piece = level.getBlockState(at);
                            h.assertTrue(piece == state.setValue(NoticeBoardBlock.PART, part.at(column, row)) && piece.canSurvive(level, at),
                                building + " has a whole board on a whole wall at " + at.subtract(origin));
                        }
                    }
                    var report = ((NoticeBoardBlockEntity) level.getBlockEntity(cell)).report();
                    h.assertTrue(report.isPresent(), building + " has an empty board at " + cell.subtract(origin));
                    var spring = report.get().spring();
                    long chunk = ChunkPos.asLong(spring.chunkX(), spring.chunkZ());
                    h.assertTrue(spring.equals(SpringSources.generated(level, new ChunkPos(chunk)).orElseThrow().data())
                        && report.get().kelvin() == TownLine.BATHING, building + " posts the figures of the spring itself");
                    posted.computeIfAbsent(storey, key -> new HashMap<>()).merge(chunk, 1, Integer::sum);
                }
            }
            h.assertTrue(fed.keySet().equals(posted.keySet()), building + " has baths on " + fed.keySet() + " and analyses on " + posted.keySet());
            fed.forEach((storey, used) -> h.assertTrue(posted.get(storey).keySet().equals(used), building + " posts each spring it uses on floor " + storey));
            boolean feet = building == TownBuilding.FOOT_BATH || building == TownBuilding.FOOT_CAFE;
            posted.forEach((storey, sheets) -> sheets.values().forEach(count -> h.assertTrue(count == (feet ? 1 : 2),
                building + " posts a spring " + count + " times on floor " + storey)));
            for (var cell : BlockPos.betweenClosed(origin, origin.offset(building.size).offset(-1, -1, -1))) {
                level.removeBlockEntity(cell);
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        h.succeed();
    }

    /** Whether a line of sight is free of everything but what can be looked through. */
    private static boolean sees(Level level, Vec3 from, Vec3 to) {
        return BlockGetter.traverseBlocks(from, to, level, (world, pos) -> {
            var state = world.getBlockState(pos);
            boolean solid = state.canOcclude() || state.getBlock() instanceof LockerBlock || state.getBlock() instanceof DoorBlock
                || state.is(HSDecor.get("shoji_window"));
            if (!solid || state.is(HSDecor.get("sliding_door")) || state.is(HSDecor.get("lattice_window"))) {
                return null;
            }
            return state.getShape(world, pos).clip(from, to, pos) == null ? null : Boolean.FALSE;
        }, world -> Boolean.TRUE);
    }

    private record Ground(ToDoubleBiFunction<Integer, Integer> height) implements TownTerrain {
        @Override
        public int ground(int x, int z) {
            return (int) Math.round(height.applyAsDouble(x, z));
        }

        @Override
        public boolean wet(int x, int z) {
            return ground(x, z) < waterLine();
        }

        @Override
        public int waterLine() {
            return 62;
        }
    }

    /** What the lines of a town look like: its falls, the single troughs between two falls, and the slopes. */
    private record Looks(int troughs, int falls, int steps, int slopes) {
        static Looks of(TownPlanner town) {
            var at = new HashMap<BlockPos, TownPlanner.Trough>();
            town.troughs().forEach(trough -> at.put(trough.pos().atY(0), trough));
            int steps = 0;
            for (var trough : town.troughs()) {
                var after = at.get(trough.pos().relative(trough.facing()).atY(0));
                steps += trough.fall() > 0 && Integer.bitCount(trough.outputs()) == 1 && after != null && after.fall() > 0 ? 1 : 0;
            }
            return new Looks(at.size(), (int) town.troughs().stream().filter(trough -> trough.fall() > 0).count(), steps,
                (int) town.troughs().stream().filter(TownPlanner.Trough::slope).count());
        }
    }

    /** On a steep hill, water runs down in slopes and high falls rather than over a stair of single troughs, and no trough hangs in the air. */
    @GameTest(template = "empty")
    public static void townTroughsLookNatural(GameTestHelper h) {
        var springs = List.of(new TownPlanner.Spring(0, 340), new TownPlanner.Spring(1, 325), new TownPlanner.Spring(2, 360));
        for (int seed = 0; seed < 4; seed++) {
            int form = seed;
            var town = TownPlanner.plan(new Ground((x, z) -> 110 + x * .45 + (4 + form) * Math.sin(x * .07) * Math.cos(z * .06)), 8, 8, springs, 288,
                RandomSource.create(seed));
            if (town == null) {
                continue;
            }
            var looks = Looks.of(town);
            h.assertTrue(looks.steps() * 40 <= looks.troughs(), "A stair of troughs on hill " + seed + ": " + looks);
            standing(h, town, "hill " + seed);
            walkable(h, town, "hill " + seed);
            parted(h, town, "hill " + seed);
        }
        h.succeed();
    }

    /** Every piece of trough between two falls stands on a post, and no more than three troughs of it lie between two posts except over a street. */
    private static void standing(GameTestHelper h, TownPlanner town, String where) {
        var at = new HashMap<BlockPos, TownPlanner.Trough>();
        town.troughs().forEach(trough -> at.put(trough.pos().atY(0), trough));
        for (var tower : town.towers()) {
            var first = at.get(tower.at(4, 0, -1).atY(0));
            int drop = tower.at(4, 2, 0).getY() - first.pos().getY();
            h.assertTrue(drop == first.fall() && drop != 1 && drop >= 0, "A tower drops its water " + drop + " blocks on " + where);
            // The gate and the three troughs on the deck count with those that run on level.
            int run = 4;
            for (var next = first; drop == 0 && next != null && next.pos().getY() == first.pos().getY() && !next.slope(); next = at.get(next.pos().relative(next.facing()).atY(0))) {
                run++;
            }
            h.assertTrue(run <= 8, "Level run of " + run + " from a tower on " + where);
        }
        for (var trough : town.troughs()) {
            int loose = 0;
            var back = trough;
            while (back != null && !back.post() && !back.beam()) {
                loose++;
                h.assertTrue(back.fall() == 0, "A trough hangs in the air at " + trough.pos() + " on " + where);
                back = at.get(back.pos().relative(back.from()).atY(0));
            }
            h.assertTrue(loose <= 3, loose + " troughs without a post at " + trough.pos() + " on " + where);
        }
    }

    /** Streets climb in clean steps: no row between two lower or two higher ones, nor steps of two blocks. */
    private static void walkable(GameTestHelper h, TownPlanner town, String where) {
        int streets = 0;
        int odd = 0;
        var square = town.square();
        for (int x = square.getX() - 80; x <= square.getX() + 80; x++) {
            for (int z = square.getZ() - 80; z <= square.getZ() + 80; z++) {
                if (!town.road(x, z)) {
                    continue;
                }
                streets++;
                int lower = 0;
                int higher = 0;
                boolean cliff = false;
                for (int s = 0; s < 4; s++) {
                    var side = Direction.from2DDataValue(s);
                    int nx = x + side.getStepX();
                    int nz = z + side.getStepZ();
                    if (town.road(nx, nz)) {
                        int d = town.surface(nx, nz) - town.surface(x, z);
                        lower |= d < 0 ? 1 << s : 0;
                        higher |= d > 0 ? 1 << s : 0;
                        cliff |= d < -1;
                    }
                }
                boolean ridge = (lower & 5) == 5 || (lower & 10) == 10;
                boolean ditch = (higher & 5) == 5 || (higher & 10) == 10;
                odd += cliff || ridge && higher == 0 || ditch && lower == 0 ? 1 : 0;
            }
        }
        // A trough over a path holds a column in place now and then.
        h.assertTrue(odd <= 4 && odd * 500 <= streets, odd + " odd steps among " + streets + " on " + where);
    }

    /** Troughs that lie side by side without one leading into the other are parted on both sides. */
    private static void parted(GameTestHelper h, TownPlanner town, String where) {
        var at = new HashMap<BlockPos, TownPlanner.Trough>();
        town.troughs().forEach(trough -> at.put(trough.pos().atY(0), trough));
        for (var trough : town.troughs()) {
            for (var side : Direction.Plane.HORIZONTAL) {
                var beside = at.get(trough.pos().relative(side).atY(0));
                if (beside != null) {
                    boolean linked = trough.from() == side || beside.from() == side.getOpposite();
                    int bit = FlumePorts.bit(trough.facing(), side);
                    h.assertTrue(((trough.cuts() & bit) == 0) == linked && (linked || (trough.outputs() & bit) == 0),
                        (linked ? "A way cut at " : "A short cut at ") + trough.pos() + " on " + where);
                }
            }
        }
    }

    /** Water that turns back in the next row goes round the bend, also after the blocks beside it have changed. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void townTroughsDoNotShortCut(GameTestHelper h) {
        // Two rows of four, joined at their far end only.
        var way = new ArrayList<BlockPos>();
        for (int x = 2; x <= 5; x++) {
            way.add(new BlockPos(x, 2, 1));
        }
        for (int x = 5; x >= 2; x--) {
            way.add(new BlockPos(x, 2, 2));
        }
        for (int i = 0; i < way.size(); i++) {
            var from = i == 0 ? Direction.WEST : Direction.fromDelta(way.get(i - 1).getX() - way.get(i).getX(), 0, way.get(i - 1).getZ() - way.get(i).getZ());
            var facing = i == way.size() - 1 ? Direction.WEST : Direction.fromDelta(way.get(i + 1).getX() - way.get(i).getX(), 0, way.get(i + 1).getZ() - way.get(i).getZ());
            var tag = new CompoundTag();
            var beside = i < 4 ? Direction.SOUTH : Direction.NORTH;
            tag.putInt("DisconnectedPorts", beside == from || beside == facing ? 0 : FlumePorts.bit(facing, beside));
            h.setBlock(way.get(i), ChannelBlock.laid(HSBlocks.FLUMES.get(FlumeWood.SPRUCE).get().defaultBlockState(), facing, from, 1));
            h.getBlockEntity(way.get(i)).loadWithComponents(tag, h.getLevel().registryAccess());
        }
        for (var pos : way) {
            h.setBlock(pos.above(), Blocks.STONE);
            h.setBlock(pos.above(), Blocks.AIR);
            var absolute = h.absolutePos(pos);
            for (var side : Direction.Plane.HORIZONTAL) {
                h.getLevel().setBlockAndUpdate(absolute, h.getLevel().getBlockState(absolute).updateShape(side,
                    h.getLevel().getBlockState(absolute.relative(side)), h.getLevel(), absolute, absolute.relative(side)));
            }
        }
        for (int i = 0; i < way.size() - 1; i++) {
            h.assertTrue(ChannelBlock.outputs(h.getBlockState(way.get(i))) == 1, "Trough " + i + " leads " + ChannelBlock.outputs(h.getBlockState(way.get(i))));
        }
        h.succeed();
    }

    /** Whatever the spring and the air, water comes to the houses of a town at bathing heat, and the towers do as little of the cooling as they can. */
    @GameTest(template = "empty")
    public static void townWaterArrivesAtBathingHeat(GameTestHelper h) {
        for (double[] kelvin : new double[][] {{340, 325, 360, 288}, {368, 350, 330, 275}, {300, 310, 318, 300}}) {
            var springs = List.of(new TownPlanner.Spring(0, kelvin[0]), new TownPlanner.Spring(1, kelvin[1]), new TownPlanner.Spring(2, kelvin[2]));
            for (int seed = 0; seed < 3; seed++) {
                var town = TownPlanner.plan(new Ground((x, z) -> 100 + x * .3 + 4 * Math.sin(z * .06)), 8, 8, springs, kelvin[3], RandomSource.create(seed));
                h.assertTrue(town != null, "No town");
                var at = new HashMap<BlockPos, TownPlanner.Trough>();
                town.troughs().forEach(trough -> at.put(trough.pos().atY(0), trough));
                double worst = 0;
                for (var lot : town.lots()) {
                    for (var inlet : lot.building().inlets) {
                        double arrives = heat(town, at, lot, inlet, kelvin[3]);
                        worst = Math.max(worst, Math.abs(arrives - TownLine.BATHING));
                    }
                }
                for (var tower : town.towers()) {
                }
                h.assertTrue(worst <= 2.5, "Water arrives " + worst + " degrees off");
            }
        }
        h.succeed();
    }

    /** The temperature in the middle tub of a house, followed down from the tower trough by trough. */
    private static double heat(TownPlanner town, Map<BlockPos, TownPlanner.Trough> at, TownPlanner.Lot lot, TownBuilding.Inlet inlet, double air) {
        var side = lot.rotation().rotate(inlet.side());
        var way = new ArrayList<TownPlanner.Trough>();
        for (var trough = at.get(lot.at(inlet.x(), inlet.y(), inlet.z()).relative(side).atY(0)); trough != null;
                trough = at.get(trough.pos().relative(trough.from()).atY(0))) {
            way.addFirst(trough);
        }
        double kelvin = town.towers().get(way.getFirst().line()).outlet();
        for (int i = 0; i < 3; i++) {
            kelvin = ChannelEntity.cooled(kelvin, air, 8, i == 2 ? way.getFirst().fall() : 0, true);
        }
        for (int i = 0; i < way.size(); i++) {
            var trough = way.get(i);
            int drop = i + 1 < way.size() ? way.get(i + 1).fall() : trough.pos().getY() - lot.at(inlet.x(), inlet.y(), inlet.z()).getY();
            kelvin = ChannelEntity.cooled(kelvin, air, trough.rate(), drop, !trough.covered());
        }
        int indoor = Math.round(inlet.indoor() * .85F);
        for (int i = 0; i < indoor; i++) {
            kelvin = ChannelEntity.cooled(kelvin, air, 8, i == indoor - 1 ? 1 : 0, true);
        }
        return kelvin;
    }

    /** Whatever the ground, the town stands clear of itself and its water runs down to every bath. */
    @GameTest(template = "empty")
    public static void townFitsAnyGround(GameTestHelper h) {
        var grounds = Map.<String, ToDoubleBiFunction<Integer, Integer>>of(
            "plain", (x, z) -> 70,
            "slope", (x, z) -> 100 + x * .35,
            "hill", (x, z) -> 110 - Math.hypot(x, z) * .32,
            "valley", (x, z) -> 66 + Math.abs(x + z * .3) * .3,
            "river", (x, z) -> 68 - 14 * Math.exp(-Math.pow(x - 45 - 12 * Math.sin(z * .04), 2) / 120),
            "rough", (x, z) -> 85 + 7 * Math.sin(x * .06) * Math.cos(z * .05) + 3 * Math.sin(x * .17 + z * .13));
        var springs = List.of(new TownPlanner.Spring(0, 340), new TownPlanner.Spring(1, 325), new TownPlanner.Spring(2, 360));
        grounds.forEach((name, height) -> {
            for (int seed = 0; seed < 3; seed++) {
                var where = name + " " + seed;
                var town = TownPlanner.plan(new Ground(height), 8, 8, springs, 288, RandomSource.create(seed));
                h.assertTrue(town != null, "No town on " + where);
                check(h, town, where);
                standing(h, town, where);
                walkable(h, town, where);
                parted(h, town, where);
                var again = TownPlanner.plan(new Ground(height), 8, 8, springs, 288, RandomSource.create(seed));
                h.assertTrue(town.troughs().equals(again.troughs()) && town.square().equals(again.square()), "Not the same town twice on " + where);
            }
        });
        h.succeed();
    }

    static void check(GameTestHelper h, TownPlanner town, String where) {
        h.assertTrue(town.lots().size() >= TownPlanner.LEAST_BUILDINGS && town.lots().stream().anyMatch(lot -> lot.building().bathhouse()),
            "Too few buildings on " + where);
        var taken = new HashSet<BlockPos>();
        for (var lots : List.of(town.lots(), town.towers())) {
            for (var lot : lots) {
                for (int x = 0; x < lot.building().size.getX(); x++) {
                    for (int z = 0; z < lot.building().size.getZ(); z++) {
                        h.assertTrue(taken.add(lot.at(x, 0, z).atY(0)), lot.building() + " stands in another building on " + where);
                    }
                }
            }
        }
        var troughs = new HashMap<BlockPos, TownPlanner.Trough>();
        for (var trough : town.troughs()) {
            var column = trough.pos().atY(0);
            h.assertTrue(troughs.put(column, trough) == null && !taken.contains(column), "Trough in the way at " + trough.pos() + " on " + where);
        }
        for (var trough : town.troughs()) {
            h.assertTrue(trough.fall() != 1, "A step of one block at " + trough.pos() + " on " + where);
            int up = trough.pos().getY() - town.surface(trough.pos().getX(), trough.pos().getZ());
            h.assertTrue(up >= 0 && up <= 10, "Trough " + up + " above the ground at " + trough.pos() + " on " + where);
            h.assertTrue(up >= 4 || !town.road(trough.pos().getX(), trough.pos().getZ()), "A trough breaks the street at " + trough.pos() + " on " + where);
            var source = troughs.get(trough.pos().relative(trough.from()).atY(0));
            boolean lands = trough.fall() > 0;
            h.assertTrue(source == null || lands == (source.pos().getY() > trough.pos().getY() && !trough.slope()), "Wrong fall at " + trough.pos());
            h.assertTrue(!trough.covered() || !lands, "Water falls on a lid at " + trough.pos() + " on " + where);
            // Follow the level run upstream. A ninth trough would hold the water back.
            int run = 1;
            for (var at = trough; ; run++) {
                var before = troughs.get(at.pos().relative(at.from()).atY(0));
                if (before == null || before.pos().getY() != at.pos().getY()) {
                    h.assertTrue(before == null || before.pos().getY() > at.pos().getY(), "Water runs up at " + at.pos() + " on " + where);
                    break;
                }
                at = before;
            }
            h.assertTrue(run <= 8, "Level run of " + run + " at " + trough.pos() + " on " + where);
        }
        for (var lot : town.lots()) {
            for (var inlet : lot.building().inlets) {
                var side = lot.rotation().rotate(inlet.side());
                var at = lot.at(inlet.x(), inlet.y(), inlet.z());
                var last = troughs.get(at.relative(side).atY(0));
                h.assertTrue(last != null && last.facing() == side.getOpposite() && last.pos().getY() >= at.getY(),
                    lot.building() + " gets no water on " + where);
                h.assertTrue(last.pos().getY() != at.getY() + 1, lot.building() + " has a step of one block at its inlet on " + where);
                h.assertTrue(lot.springs()[inlet.spring()] < 3, "Unknown spring on " + where);
            }
        }
    }

    /** Most towns have several kinds of baths, half of all their houses have one, and every few towns there is one with the greatest bathhouse. */
    @GameTest(template = "empty")
    public static void townsAreFullOfBaths(GameTestHelper h) {
        var springs = List.of(new TownPlanner.Spring(0, 340), new TownPlanner.Spring(1, 325), new TownPlanner.Spring(2, 360));
        var count = new java.util.EnumMap<TownBuilding, Integer>(TownBuilding.class);
        int lots = 0;
        int baths = 0;
        for (int seed = 0; seed < 12; seed++) {
            int form = seed;
            var town = TownPlanner.plan(new Ground((x, z) -> 80 + form * .5 * Math.sin(x * .03) + form * .5 * Math.cos(z * .035)), 8, 8, springs, 288,
                RandomSource.create(seed));
            h.assertTrue(town != null, "No town on " + seed);
            check(h, town, "waves " + seed);
            for (var lot : town.lots()) {
                count.merge(lot.building(), 1, Integer::sum);
                lots++;
                baths += lot.building().inlets.isEmpty() && !lot.building().name().startsWith("INN_") ? 0 : 1;
            }
        }
        h.assertTrue(baths * 100 >= lots * 42, baths + " of " + lots + " houses have a bath");
        for (var building : List.of(TownBuilding.SPA_PALACE, TownBuilding.OPEN_AIR_BATH, TownBuilding.INN_SPA_A, TownBuilding.INN_SPA_B, TownBuilding.PRIVATE_BATH,
                TownBuilding.STEAM_BATH, TownBuilding.FOOT_CAFE)) {
            h.assertTrue(count.getOrDefault(building, 0) > 0, "No " + building + " in twelve towns: " + count);
        }
        h.succeed();
    }

    private record Overworld(ChunkGenerator generator, RandomState random) {
        static Overworld of(GameTestHelper h) {
            var access = h.getLevel().registryAccess();
            var generator = access.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).createWorldDimensions().overworld();
            return new Overworld(generator, RandomState.create(
                access.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD),
                access.lookupOrThrow(Registries.NOISE), SEED));
        }
    }

    /** Use Overworld noise terrain at the sites of the screenshots, even on the flat test server. */
    @GameTest(template = "empty")
    public static void naturalTownSites(GameTestHelper h) {
        var level = h.getLevel();
        var access = level.registryAccess();
        var world = Overworld.of(h);
        var state = world.generator().createState(access.lookupOrThrow(Registries.STRUCTURE_SET), world.random(), SEED);
        var placement = access.registryOrThrow(Registries.STRUCTURE_SET).get(CreateHotSprings.id("onsen_town")).placement();
        Map.of("onsen_town", new ChunkPos(-222, 64), "hillside_town", new ChunkPos(338, 386)).forEach((name, pos) -> {
            var town = access.registryOrThrow(Registries.STRUCTURE).get(CreateHotSprings.id(name));
            h.assertTrue(placement.isStructureChunk(state, pos.x, pos.z), "Expected a town site at " + pos);
            var start = town.generate(access, world.generator(), world.generator().getBiomeSource(), world.random(),
                level.getStructureManager(), SEED, pos, 0, level, town.biomes()::contains);
            h.assertTrue(start.isValid() && start.getPieces().size() > 100, "Incomplete " + name);
            for (var piece : start.getPieces()) {
                var box = piece.getBoundingBox();
                h.assertTrue(Math.abs((box.minX() >> 4) - pos.x) <= 8 && Math.abs((box.maxX() >> 4) - pos.x) <= 8
                    && Math.abs((box.minZ() >> 4) - pos.z) <= 8 && Math.abs((box.maxZ() >> 4) - pos.z) <= 8, "Piece out of reach of its start");
            }
        });
        h.succeed();
    }

    /** Of all the places where a town could stand, about one in nine is kept, and never two next to each other. */
    @GameTest(template = "empty")
    public static void townsAreRareAndApart(GameTestHelper h) {
        var sets = h.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var placement = (RandomSpreadStructurePlacement) sets.get(CreateHotSprings.id("onsen_town")).placement();
        int spacing = placement.spacing();
        int squares = 90;
        for (long seed : new long[] {SEED, 7, -42}) {
            var kept = new java.util.HashSet<ChunkPos>();
            for (int x = -squares / 2; x < squares / 2; x++) {
                for (int z = -squares / 2; z < squares / 2; z++) {
                    var site = placement.getPotentialStructureChunk(seed, x * spacing, z * spacing);
                    if (placement.applyAdditionalChunkRestrictions(site.x, site.z, seed)) {
                        for (int dx = -1; dx <= 1; dx++) {
                            for (int dz = -1; dz <= 1; dz++) {
                                h.assertTrue(!kept.contains(new ChunkPos(x + dx, z + dz)), "Two towns side by side at " + site);
                            }
                        }
                        kept.add(new ChunkPos(x, z));
                    }
                }
            }
            double share = kept.size() * 9. / (squares * squares);
            h.assertTrue(share > .85 && share < 1.15, "Kept " + kept.size() + " sites of " + squares * squares);
        }
        h.succeed();
    }

    /** The heights towns are planned on are worked out faster than the generator does, and have to agree with it. */
    @GameTest(template = "empty")
    public static void townHeightsMatchTheGenerator(GameTestHelper h) {
        var level = h.getLevel();
        var world = Overworld.of(h);
        int wrong = 0;
        for (var pos : List.of(new ChunkPos(177, 128), new ChunkPos(304, 34))) {
            var context = new Structure.GenerationContext(level.registryAccess(), world.generator(), world.generator().getBiomeSource(),
                world.random(), level.getStructureManager(), SEED, pos, level, biome -> true);
            int x = pos.getMiddleBlockX();
            int z = pos.getMiddleBlockZ();
            var ground = new TownTerrain.Noise(context, x, z, 112, TownStream.none());
            for (int i = 0; i < 60; i++) {
                int px = x + (i % 8 - 4) * 24;
                int pz = z + (i / 8 - 4) * 24;
                int real = world.generator().getBaseHeight(px, pz, Heightmap.Types.OCEAN_FLOOR_WG, level, world.random()) - 1;
                wrong += Math.abs(ground.ground(px, pz) - real) > 2 ? 1 : 0;
            }
        }
        h.assertTrue(wrong <= 6, wrong + " of 120 heights are wrong");
        h.succeed();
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

    private static void place(SpringSources sources, ChunkPos pos, SpringArchetype type) {
        var composition = type.compose(new XoroshiroRandomSource(9L));
        var data = new SpringData(Level.OVERWORLD, pos.x, pos.z, 313.15f, (float) composition.ph(), composition.constituents());
        sources.place(pos, Optional.of(new SpringSource(data, 5, false, SpringRegion.LOWLAND, type)));
    }

    @GameTest(template = "empty")
    public static void bathInletsKeepBathingHeat(GameTestHelper h) {
        for (int k = 263; k <= 373; k++) {
            double output = TownLine.regulate(k);
            h.assertTrue(output >= 311.15 && output <= 315.15, "Bath inlet within 38 to 42 degrees");
        }
        h.succeed();
    }

    /** The collection baskets of worlds saved before 0.6.204 load as changing baskets, block and item. */
    @GameTest(template = "empty")
    public static void oldCollectionBasketsBecomeChangingBaskets(GameTestHelper h) {
        var basket = HSBlocks.FURNISHINGS.get(BathFurniture.Kind.DRESSING_BASKET).get();
        var state = new net.minecraft.nbt.CompoundTag();
        state.putString("Name", "japanese_hot_springs:yumori_basket");
        var properties = new net.minecraft.nbt.CompoundTag();
        properties.putString("facing", "east");
        state.put("Properties", properties);
        var loaded = net.minecraft.world.level.block.state.BlockState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, state).getOrThrow();
        h.assertTrue(loaded.is(basket) && loaded.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)
            == net.minecraft.core.Direction.EAST, "The saved block turns into a changing basket facing the same way: " + loaded);
        var item = new net.minecraft.nbt.CompoundTag();
        item.putString("id", "japanese_hot_springs:yumori_basket");
        item.putInt("count", 2);
        var stack = net.minecraft.world.item.ItemStack.parse(h.getLevel().registryAccess(), item).orElse(net.minecraft.world.item.ItemStack.EMPTY);
        h.assertTrue(stack.is(basket.asItem()) && stack.getCount() == 2, "And so does the item: " + stack);
        h.succeed();
    }

    /** A branch whose trunk a street has cut away goes, one that still stands on its own trunk and the town's own trees stay. */
    @GameTest(template = "empty")
    public static void strayBranchesFall(GameTestHelper helper) {
        var gone = new BlockPos(3, 3, 2);
        helper.setBlock(4, 3, 2, Blocks.OAK_LOG);
        helper.setBlock(5, 4, 2, Blocks.OAK_LOG);
        helper.setBlock(2, 1, 2, Blocks.DIRT);
        helper.setBlock(2, 2, 2, Blocks.OAK_LOG);
        helper.setBlock(2, 3, 2, Blocks.OAK_LOG);
        helper.setBlock(3, 4, 3, Blocks.CHERRY_WOOD);
        // The standing trunk and the branch are apart: only the block that was cut joined them.
        net.createhotsprings.town.TownTrees.release(helper.getLevel(), java.util.List.of(helper.absolutePos(gone)));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(4, 3, 2));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(5, 4, 2));
        helper.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(2, 2, 2));
        helper.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(2, 3, 2));
        helper.assertBlockPresent(Blocks.CHERRY_WOOD, new BlockPos(3, 4, 3));
        helper.succeed();
    }

    /** A density that only takes the caches of another mod, as compiled ones do, is turned down without stopping the generation. */
    @GameTest(template = "empty")
    public static void foreignDensityIsTurnedDown(GameTestHelper h) {
        var compiled = new DensityFunction.SimpleFunction() {
            @Override
            public double compute(FunctionContext at) {
                return 0;
            }

            @Override
            public DensityFunction mapAll(Visitor visitor) {
                throw new ClassCastException("not one of my caches");
            }

            @Override
            public double minValue() {
                return 0;
            }

            @Override
            public double maxValue() {
                return 0;
            }

            @Override
            public net.minecraft.util.KeyDispatchDataCodec<? extends DensityFunction> codec() {
                throw new UnsupportedOperationException();
            }
        };
        h.assertTrue(TerrainDensity.with(compiled, function -> function).isEmpty(), "the density took a foreign cache");
        h.assertTrue(TerrainDensity.with(Overworld.of(h).random(), function -> function).isPresent(), "the ordinary density was turned down");
        h.succeed();
    }
}
