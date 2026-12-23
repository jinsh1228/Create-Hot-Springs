package net.createhotsprings.gametest;

import java.util.List;
import java.util.function.Consumer;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.RiverDigging;
import net.createhotsprings.river.RiverPool;
import net.createhotsprings.river.RiverReading;
import net.createhotsprings.river.RiverSpringFeature;
import net.createhotsprings.river.RiverSprings;
import net.createhotsprings.river.SeaCaves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Hot ground by a river (川湯): digging, damming and the mixing of the two waters. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class RiverSpringGameTests {
    /** The level of the river. Under it lies a bed of gravel, and beside it, up to x = 7, a bank one block higher. */
    private static final int RIVER = 3;
    private static final int BANK = 7;
    private static final BlockPos MIDDLE = new BlockPos(16, RIVER, 16);
    private static final double SPRING = 60;

    /** A river one block deep, 23 blocks wide, in a tub of stone. */
    private static void river(GameTestHelper h) {
        for (int x = 0; x < 32; x++) {
            for (int z = 0; z < 32; z++) {
                boolean edge = x == 0 || z == 0 || x == 31 || z == 31;
                h.setBlock(x, 1, z, Blocks.STONE);
                h.setBlock(x, 2, z, edge ? Blocks.STONE : Blocks.GRAVEL);
                h.setBlock(x, RIVER, z, edge ? Blocks.STONE : x <= BANK ? Blocks.GRAVEL : Blocks.WATER);
            }
        }
    }

    /** Lays hot ground under the river, with a pattern in which hot water rises at {@code wanted}. It is gone again when the test ends. */
    private static RiverSprings.Field field(GameTestHelper h, BlockPos wanted) {
        return field(h, wanted, RiverSprings.Field.UNDER_THE_SKY);
    }

    private static RiverSprings.Field field(GameTestHelper h, BlockPos wanted, int caveSea) {
        var at = h.absolutePos(wanted);
        var middle = h.absolutePos(new BlockPos(12, RIVER, 16));
        for (long salt = 0;; salt++) {
            var field = new RiverSprings.Field(middle.getX(), middle.getZ(), 14, salt, BathGameTests.chloride(h, (float) SPRING), caveSea);
            if (field.seeps(at.getX(), at.getZ())) {
                RiverSprings.place(h.getLevel(), field);
                h.testInfo.addListener(new net.minecraft.gametest.framework.GameTestListener() {
                    @Override
                    public void testStructureLoaded(net.minecraft.gametest.framework.GameTestInfo info) { }

                    @Override
                    public void testPassed(net.minecraft.gametest.framework.GameTestInfo info, net.minecraft.gametest.framework.GameTestRunner runner) {
                        RiverSprings.remove(info.getLevel(), field);
                    }

                    @Override
                    public void testFailed(net.minecraft.gametest.framework.GameTestInfo info, net.minecraft.gametest.framework.GameTestRunner runner) {
                        RiverSprings.remove(info.getLevel(), field);
                    }

                    @Override
                    public void testAddedForRerun(net.minecraft.gametest.framework.GameTestInfo from, net.minecraft.gametest.framework.GameTestInfo to,
                        net.minecraft.gametest.framework.GameTestRunner runner) { }
                });
                return field;
            }
        }
    }

    /** Stones round a pool three blocks across at {@link #MIDDLE}, whole but for {@code gaps}. */
    private static void ring(GameTestHelper h, BlockPos... gaps) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                var pos = MIDDLE.offset(dx, 0, dz);
                if (Math.max(Math.abs(dx), Math.abs(dz)) == 2 && !List.of(gaps).contains(pos)) {
                    h.setBlock(pos, Blocks.COBBLESTONE);
                }
            }
        }
    }

    private static BathSpoutBlockEntity seep(GameTestHelper h, BlockPos bed) {
        return (BathSpoutBlockEntity) h.getBlockEntity(bed);
    }

    private static void settle(GameTestHelper h, BathSpoutBlockEntity pool, int seconds) {
        for (int i = 0; i < seconds; i++) {
            pool.mixWithRiver(h.getLevel());
        }
    }

    private static double celsius(BathSpoutBlockEntity pool) {
        return pool.water().kelvin() - 273.15;
    }

    /** Where the two flows balance, in °C. */
    private static double balance(GameTestHelper h, int seeps, int quarters) {
        double river = RiverSprings.riverKelvin(h.getLevel(), h.absolutePos(MIDDLE)) - 273.15;
        double hot = seeps * BathSpoutBlockEntity.SEEP_RATE;
        double cold = quarters * BathSpoutBlockEntity.INLET_RATE;
        return (hot * SPRING + cold * river) / (hot + cold);
    }

    private static void balanced(GameTestHelper h, BathSpoutBlockEntity pool) {
        var ledger = pool.ledger();
        h.assertTrue(ledger.poured() == ledger.drained() + ledger.toDrains() + ledger.spilled() + pool.water().amount(),
            "Every millibucket is accounted for: " + ledger + " with " + pool.water().amount() + " mB left");
    }

    @GameTest(template = "empty")
    public static void hotGroundIsTheSameEveryTimeAndEndsAtItsRadius(GameTestHelper h) {
        var spring = BathGameTests.chloride(h, (float) SPRING);
        for (long salt = 1; salt <= 40; salt++) {
            var field = new RiverSprings.Field(100, -40, 16, salt, spring);
            var again = new RiverSprings.Field(100, -40, 16, salt, spring);
            int seeps = 0;
            int open = 0;
            for (int x = 80; x <= 120; x++) {
                for (int z = -60; z <= -20; z++) {
                    h.assertTrue(field.seeps(x, z) == again.seeps(x, z) && field.open(x, z) == again.open(x, z), "Same salt, same pattern");
                    h.assertTrue(field.heat(x, z) == 0 || Math.hypot(x - 100, z + 40) < 16, "No heat outside the radius");
                    h.assertTrue(field.seeps(x, z) || !field.open(x, z), "Only seeps break through");
                    seeps += field.seeps(x, z) ? 1 : 0;
                    open += field.open(x, z) ? 1 : 0;
                }
            }
            double share = seeps / (Math.PI * 16 * 16);
            h.assertTrue(share > 0.2 && share < 0.6, "Hot water rises in part of the patch: " + share);
            h.assertTrue(open > 0 && open < seeps / 2, "A few places are open by themselves: " + open + " of " + seeps);
        }
        h.succeed();
    }

    @GameTest(template = "river", batch = "river_dig", timeoutTicks = 200)
    public static void diggingTheBankDownToTheRiverBringsUpHotWater(GameTestHelper h) {
        river(h);
        var hole = new BlockPos(5, RIVER, 16);
        field(h, hole);
        var level = h.getLevel();
        var at = h.absolutePos(hole);
        h.assertTrue(RiverReading.read(level, at).orElseThrow().reaction() == RiverReading.Reaction.STRONG, "The meter tells where to dig");
        // Above the river's level nothing rises.
        h.setBlock(hole.above(), Blocks.AIR);
        h.assertTrue(!RiverDigging.dig(level, at.above()), "A hole above the river stays dry");
        h.assertBlockPresent(Blocks.GRAVEL, hole);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, at, level.getBlockState(at), player));
        h.setBlock(hole, Blocks.AIR);
        h.runAfterDelay(30, () -> {
            h.assertBlockPresent(HSBlocks.HOT_SPRING_GRAVEL.get(), hole.below());
            h.assertTrue(h.getBlockState(hole).getFluidState().isSource(), "The hole has filled: " + h.getBlockState(hole));
            var pool = seep(h, hole.below());
            h.assertTrue(pool.shape().whole() && pool.shape().columns().size() == 1 && pool.riverInlet() == 0, "A pool of its own: " + pool.shape());
            h.assertTrue(pool.water().amount() == pool.capacity(), "Full of hot water");
            BathGameTests.near(h, celsius(pool), SPRING, 0.5, "With nothing of the river in it, as hot as it rises");
            h.assertTrue(pool.water().mainSpring().isPresent(), "It is hot spring water");
            // Digged on to the river, it takes river water in.
            h.setBlock(new BlockPos(6, RIVER, 16), Blocks.WATER);
            h.setBlock(new BlockPos(7, RIVER, 16), Blocks.WATER);
            pool.requestCheck();
            h.runAfterDelay(25, () -> {
                h.assertTrue(pool.shape().whole() && pool.riverInlet() == RiverPool.OPEN_CELL, "A channel to the river is an inlet: "
                    + pool.shape() + ", " + pool.riverInlet());
                settle(h, pool, 200);
                BathGameTests.near(h, celsius(pool), balance(h, 1, 4), 0.5, "It cools to where the flows balance");
                balanced(h, pool);
                h.succeed();
            });
        });
    }

    /** A sea cave is no different from a river to whoever digs in it, but it lies near the height of the sea and under a roof. */
    @GameTest(template = "river", batch = "sea_cave_dig", timeoutTicks = 200)
    public static void diggingInASeaCaveBringsUpHotWaterToo(GameTestHelper h) {
        river(h);
        for (int x = 0; x < 32; x++) {
            for (int z = 0; z < 32; z++) {
                h.setBlock(x, 5, z, Blocks.STONE);
            }
        }
        var hole = new BlockPos(5, RIVER, 16);
        var field = field(h, hole, h.absolutePos(hole).getY() + 1);
        var level = h.getLevel();
        var at = h.absolutePos(hole);
        h.assertTrue(!RiverDigging.dig(level, at.above(20)), "Nothing rises on the land over the cave");
        var here = RiverReading.read(level, at).orElseThrow();
        h.assertTrue(here.cave() && here.reaction() == RiverReading.Reaction.STRONG, "The meter tells where to dig");
        h.assertTrue(RiverReading.read(level, at.above(20)).orElseThrow().reaction() == RiverReading.Reaction.OVER, "and, on the land above, what lies below");
        h.assertTrue(field.cave() && RiverSprings.at(level, at).orElseThrow().equals(field), "Its own ground");
        h.setBlock(hole, Blocks.AIR);
        h.assertTrue(RiverDigging.dig(level, at), "Hot water rises");
        ring(h, MIDDLE.west(2));
        h.setBlock(MIDDLE.below(), HSBlocks.HOT_SPRING_GRAVEL.get());
        h.runAfterDelay(30, () -> {
            var dug = seep(h, hole.below());
            h.assertTrue(dug.shape().whole() && dug.shape().columns().size() == 1 && dug.water().amount() == dug.capacity(), "The hole fills: " + dug.shape());
            var pool = seep(h, MIDDLE.below());
            h.assertTrue(pool.shape().whole() && pool.shape().columns().size() == 9 && pool.riverInlet() == RiverPool.OPEN_CELL, "Stones hold it: " + pool.shape());
            settle(h, pool, 200);
            BathGameTests.near(h, celsius(pool), balance(h, 1, 4), 0.5, "It settles where the two flows balance");
            h.assertTrue(pool.getUpdateTag(level.registryAccess()).getBoolean("sea_cave"), "Clients hear that it is the sea");
            balanced(h, pool);
            h.succeed();
        });
    }

    /**
     * Sea caves are found from the noise of the terrain alone, the same every time. There is shallow water under a roof where they are, and the
     * sea or a river reaches it.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void seaCavesAreShallowRoofedAndTheSameEveryTime(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var biomes = MultiNoiseBiomeSource.createFromPreset(
            registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        var generator = new NoiseBasedChunkGenerator(biomes, settings);
        var random = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), 1);
        var heights = LevelHeightAccessor.create(-64, 384);
        int found = 0;
        for (int[] cell : new int[][] {{12, 8}, {6, 5}, {0, 0}}) {
            int minX = cell[0] * 128 + 20;
            int minZ = cell[1] * 128 + 20;
            var site = SeaCaves.find(generator, random, heights, minX, minZ, 88, 5);
            h.assertTrue(site.equals(SeaCaves.find(generator, random, heights, minX, minZ, 88, 5)), "Same world, same cave");
            if (site.isEmpty()) {
                continue;
            }
            found++;
            int x = site.get().x();
            int z = site.get().z();
            h.assertTrue(x >= minX && x < minX + 88 && z >= minZ && z < minZ + 88, "Inside its square: " + site);
            var column = generator.getBaseColumn(x, z, heights, random);
            h.assertTrue(column.getBlock(62).is(Blocks.WATER) && column.getBlock(63).isAir() && !column.getBlock(57).is(Blocks.WATER), "Shallow water: " + site);
            h.assertTrue(generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, heights, random) > 70, "Under a roof: " + site);
        }
        h.assertTrue(found == 1, "One cave that opens onto a river, and none for the flooded cave at 864, 688, which is shut in by rock: " + found);
        h.succeed();
    }

    private static void ringed(GameTestHelper h, List<BlockPos> beds, Consumer<BathSpoutBlockEntity> check, BlockPos... gaps) {
        river(h);
        field(h, MIDDLE);
        for (var bed : beds) {
            h.setBlock(bed, HSBlocks.HOT_SPRING_GRAVEL.get());
        }
        ring(h, gaps);
        h.runAfterDelay(30, () -> check.accept(seep(h, beds.getFirst()).lead()));
    }

    @GameTest(template = "river", batch = "river_ring", timeoutTicks = 200)
    public static void aRingOfStonesHoldsTheHotWaterAndOneGapCoolsIt(GameTestHelper h) {
        var gap = MIDDLE.west(2);
        var beds = List.of(MIDDLE.below(), MIDDLE.offset(1, -1, 1), MIDDLE.offset(-1, -1, 1));
        ringed(h, beds, pool -> {
            h.assertTrue(pool.shape().whole() && pool.shape().columns().size() == 9, "Three by three: " + pool.shape());
            h.assertTrue(pool.riverSeeps() == 3 && pool.riverInlet() == 4, "Three seeps, one gap: " + pool.riverSeeps() + ", " + pool.riverInlet());
            for (var bed : beds) {
                h.assertTrue(seep(h, bed).lead() == pool, "One of them keeps the water for all");
            }
            h.assertTrue(celsius(pool) < 30, "The pool starts as the river water that stood there: " + celsius(pool));
            settle(h, pool, 200);
            double warm = celsius(pool);
            BathGameTests.near(h, warm, balance(h, 3, 4), 0.5, "It settles where the flows balance");
            h.assertTrue(pool.water().amount() == pool.capacity(), "Full to the river's level");
            balanced(h, pool);
            // A sluice gate in the gap, facing in, lets in half as much.
            h.setBlock(gap, HSBlocks.SLUICE_GATE.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST).setValue(ChannelBlock.OPENING, 2));
            pool.requestCheck();
            h.runAfterDelay(25, () -> {
                h.assertTrue(pool.shape().whole() && pool.riverInlet() == 2, "Half open: " + pool.riverInlet() + " " + pool.shape());
                settle(h, pool, 200);
                BathGameTests.near(h, celsius(pool), balance(h, 3, 2), 0.5, "Less river water, a hotter bath");
                h.setBlock(gap, Blocks.COBBLESTONE);
                pool.requestCheck();
                h.runAfterDelay(25, () -> {
                    h.assertTrue(pool.riverInlet() == 0, "Shut off");
                    settle(h, pool, 300);
                    h.assertTrue(celsius(pool) > SPRING - 2, "As hot as it rises: " + celsius(pool));
                    balanced(h, pool);
                    h.succeed();
                });
            });
        }, gap);
    }

    @GameTest(template = "river", batch = "river_open", timeoutTicks = 200)
    public static void aWideGapLosesTheHotWaterToTheRiver(GameTestHelper h) {
        ringed(h, List.of(MIDDLE.below()), pool -> {
            settle(h, pool, 60);
            h.assertTrue(pool.shape().whole() && !pool.openToRiver() && celsius(pool) > 25, "A bath at first");
            h.setBlock(MIDDLE.offset(-2, 0, 0), Blocks.WATER);
            h.setBlock(MIDDLE.offset(-2, 0, 1), Blocks.WATER);
            pool.requestCheck();
            h.runAfterDelay(25, () -> {
                h.assertTrue(pool.openToRiver() && !pool.shape().whole() && pool.water().isEmpty(), "Two blocks wide, it is the river: " + pool.shape());
                balanced(h, pool);
                var over = Vec3.atCenterOf(h.absolutePos(MIDDLE));
                var beside = Vec3.atCenterOf(h.absolutePos(MIDDLE.east(1)));
                double river = RiverSprings.riverKelvin(h.getLevel(), h.absolutePos(MIDDLE));
                double near = SpringWaterReading.find(h.getLevel(), over.add(0, 2, 0), over, h.absolutePos(MIDDLE)).orElseThrow().kelvin();
                double far = SpringWaterReading.find(h.getLevel(), beside.add(0, 2, 0), beside, h.absolutePos(MIDDLE.east(1))).orElseThrow().kelvin();
                h.assertTrue(near > far && far > river + 1, "The river is warmest over the gravel: " + near + ", " + far + ", " + river);
                h.succeed();
            });
        });
    }

    @GameTest(template = "river", batch = "river_lead", timeoutTicks = 200)
    public static void theWaterStaysWhenTheGravelThatKeepsItIsDugOut(GameTestHelper h) {
        var beds = List.of(MIDDLE.below(), MIDDLE.offset(1, -1, 1));
        ringed(h, beds, pool -> {
            settle(h, pool, 200);
            double before = celsius(pool);
            var other = beds.stream().map(bed -> seep(h, bed)).filter(seep -> seep != pool).findFirst().orElseThrow();
            var tag = pool.saveWithoutMetadata(h.getLevel().registryAccess());
            var copy = new BathSpoutBlockEntity(pool.getBlockPos(), pool.getBlockState());
            copy.loadWithComponents(tag, h.getLevel().registryAccess());
            h.assertTrue(copy.water().amount() == pool.water().amount() && Math.abs(copy.water().kelvin() - pool.water().kelvin()) < 0.01,
                "The water is saved: " + copy.water().amount());
            h.assertTrue(pool.deposit().stage() == 0 && !pool.deposit().ancient(), "A new bath starts clean");
            for (int ticks : new int[] { 40000, 40000, 40000 }) {
                pool.deposit().expose(new net.createhotsprings.spring.SpringData(h.getLevel().dimension(), 0, 0, 315.15f, 7f,
                    java.util.Map.of(net.createhotsprings.spring.Constituent.FERROUS, 20f)), ticks);
            }
            h.getLevel().setBlockAndUpdate(pool.getBlockPos(), Blocks.GRAVEL.defaultBlockState());
            h.runAfterDelay(25, () -> {
                h.assertTrue(other.lead() == other && other.shape().whole() && other.riverSeeps() == 1, "The other takes over");
                h.assertTrue(other.deposit().stage() == 3 && other.deposit().color() == 0xBE6034, "and the stains on the stones stay");
                h.assertTrue(other.stainedEdges().size() == 16, "all round it, corners too: " + other.stainedEdges().size());
                h.assertTrue(other.water().amount() == other.capacity() && celsius(other) > before - 6, "With the warm water: " + celsius(other));
                balanced(h, other);
                h.succeed();
            });
        });
    }

    @GameTest(template = "river", batch = "river_nature", timeoutTicks = 200, skyAccess = true)
    public static void anOldRingInTheRiverIsWarmEnoughToBatheIn(GameTestHelper h) {
        river(h);
        var field = field(h, MIDDLE);
        h.assertTrue(RiverSpringFeature.ring(h.getLevel(), h.absolutePos(MIDDLE), field, RandomSource.create(3)), "It fits the river");
        h.runAfterDelay(30, () -> {
            BathSpoutBlockEntity found = null;
            for (var pos : BlockPos.betweenClosed(MIDDLE.offset(-1, -1, -1), MIDDLE.offset(1, -1, 1))) {
                if (h.getBlockState(pos).is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
                    found = seep(h, pos).lead();
                }
            }
            h.assertTrue(found != null && found.shape().whole() && found.riverInlet() == 4, "A pool with one gap");
            settle(h, found, 200);
            h.assertTrue(celsius(found) > 36 && celsius(found) < 47, "Whoever built it knew what they did: " + celsius(found));
            h.assertTrue(h.getLevel().getFluidState(h.absolutePos(MIDDLE)).is(Fluids.WATER), "The water itself is ordinary water");
            var cow = h.spawn(EntityType.COW, MIDDLE);
            cow.setNoAi(true);
            var pool = found;
            h.runAfterDelay(80, () -> {
                double warm = celsius(pool);
                h.assertTrue(warm >= 38 && warm < 42, "A comfortable bath: " + warm);
                h.assertTrue(cow.hasEffect(MobEffects.REGENERATION), "Whoever stands in the water bathes in it");
                h.assertTrue(pool.deposit().ancient() && pool.deposit().stage() == 3, "The old stones are heavily stained");
                h.succeed();
            });
        });
    }
}
