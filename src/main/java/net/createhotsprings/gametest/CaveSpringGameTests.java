package net.createhotsprings.gametest;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BasinPlan;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.CavernAir;
import net.createhotsprings.bath.SpringVentBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.RiverSpringFeature;
import net.createhotsprings.river.RiverSprings;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.CaveSpring;
import net.createhotsprings.worldgen.DrippingSinterBlock;
import net.createhotsprings.worldgen.SpringPool;
import net.createhotsprings.worldgen.SteamVentBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Hot springs in caves and sea caves, and what grows round them. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaveSpringGameTests {
    private static final ChunkPos CHUNK = new ChunkPos(5, -7);
    private static final BlockPos CENTRE = new BlockPos(3, 2, 2);

    private CaveSpringGameTests() { }

    @GameTest(template = "empty")
    public static void sourcesAreTheSameEveryTimeAndKeepToTheirRegion(GameTestHelper h) {
        var settings = SpringGenerator.Settings.DEFAULT;
        for (var region : List.of(SpringRegion.CAVE, SpringRegion.SEA_CAVE)) {
            h.assertTrue(region.underground(), region + " is underground");
            for (int i = 0; i < 400; i++) {
                var chunk = new ChunkPos(i * 3, 200 - i);
                var source = SpringGenerator.caveSource(9L, Level.OVERWORLD, chunk, region, settings);
                h.assertTrue(source.equals(SpringGenerator.caveSource(9L, Level.OVERWORLD, chunk, region, settings)), "Same world, same spring");
                double celsius = source.data().sourceKelvin() - 273.15;
                h.assertTrue(celsius >= region.defaultMinCelsius() - .01 && celsius <= region.defaultMaxCelsius() + .01, region + " at " + celsius + " °C");
                h.assertTrue(source.region() == region && source.ventFlow() > 0, "Its own region, and it flows");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void candidatesKeepTheirDistance(GameTestHelper h) {
        var settings = SpringGenerator.Settings.DEFAULT;
        for (var kind : CaveSpring.Kind.values()) {
            int found = 0;
            for (int x = 0; x < 90; x++) {
                for (int z = 0; z < 90; z++) {
                    if (!SpringGenerator.caveCandidate(3L, new ChunkPos(x, z), SpringRegion.CAVE, kind.spacing, settings)) {
                        continue;
                    }
                    found++;
                    for (int dx = 0; dx <= kind.spacing; dx++) {
                        for (int dz = -kind.spacing; dz <= kind.spacing; dz++) {
                            h.assertTrue(dx == 0 && dz == 0 || !SpringGenerator.caveCandidate(3L, new ChunkPos(x + dx, z + dz), SpringRegion.CAVE,
                                kind.spacing, settings), "Two candidates within " + kind.spacing + " chunks");
                        }
                    }
                }
            }
            double share = found / 8100.0 * (2 * kind.spacing + 1) * (2 * kind.spacing + 1);
            h.assertTrue(Math.abs(share - 1) < .15, "One in each neighbourhood: " + kind + " " + share);
        }
        h.succeed();
    }

    /** A cavern 32 blocks across and up to 17 high, with an uneven floor at about y 20. */
    private static BlockState cavern(BlockPos pos, int radius, int height) {
        int y = pos.getY();
        if (y <= -60) {
            return Blocks.BEDROCK.defaultBlockState();
        }
        double x = pos.getX() - CHUNK.getMinBlockX() - 8;
        double z = pos.getZ() - CHUNK.getMinBlockZ() - 8;
        double bump = .6 * Math.sin(x * .7) * Math.cos(z * .6);
        double from = Math.hypot(x, z) / radius;
        boolean inside = from < 1 && y > 20 + bump && y < 20 + height * Math.sqrt(1 - from * from);
        return (inside || y > 62 ? Blocks.AIR : Blocks.STONE).defaultBlockState();
    }

    /** Checks the basin as the world would. */
    private static BathShape basin(GameTestHelper h, WorldGenLevel level, CaveSpring.Made made) {
        var vent = level.getBlockState(made.vent());
        h.assertTrue(vent.is(HSBlocks.SPRING_VENT.get()), "A vent feeds it");
        var shape = BathShape.find(level, made.vent(), vent.getValue(BathSpoutBlock.FACING));
        h.assertTrue(shape.whole(), made.kind() + " basin holds water: " + shape.problem() + " at " + shape.at());
        h.assertTrue(shape.columns().size() == made.columns() && made.columns() >= made.kind().minArea, "All of it is one bath: " + shape.columns().size());
        for (var column : shape.columns()) {
            for (int up = 1; up <= 2; up++) {
                var pos = column.above(up);
                h.assertTrue(level.getBlockState(pos).getCollisionShape(level, pos).isEmpty(), "Head room over the water: " + level.getBlockState(pos));
            }
        }
        return shape;
    }

    @GameTest(template = "empty")
    public static void aGreatCavernHoldsALake(GameTestHelper h) {
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(h, writes, false, pos -> cavern(pos, 20, 17));
        var made = CaveSpring.place(level, CHUNK, CaveSpring.Kind.LAKE, 63, RandomSource.create(4)).orElseThrow();
        var shape = basin(h, level, made);
        h.assertTrue(shape.columns().size() >= 200 && shape.depth() >= 3, "A lake: " + shape.columns().size() + ", " + shape.depth() + " deep");
        h.assertTrue(writes.get(made.vent()).getValue(SpringVentBlock.ORIGIN) == SpringVentBlock.Origin.CAVE, "A cave spring");
        for (var block : List.of(HSBlocks.DRIPPING_SINTER.get(), Blocks.POINTED_DRIPSTONE, HSBlocks.STEAM_VENT.get(), HSBlocks.SULFUR_CRYSTAL.get(),
            Blocks.GLOW_LICHEN)) {
            h.assertTrue(writes.values().stream().anyMatch(state -> state.is(block)), "It grows " + block);
        }
        Map<BlockPos, BlockState> again = new HashMap<>();
        CaveSpring.place(terrain(h, again, false, pos -> cavern(pos, 20, 17)), CHUNK, CaveSpring.Kind.LAKE, 63, RandomSource.create(4));
        h.assertTrue(writes.equals(again), "The same cave grows the same lake");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void aSmallCaveHoldsAPoolAndNoLake(GameTestHelper h) {
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(h, writes, false, pos -> cavern(pos, 7, 7));
        h.assertTrue(CaveSpring.place(level, CHUNK, CaveSpring.Kind.LAKE, 63, RandomSource.create(4)).isEmpty() && writes.isEmpty(),
            "Too small for a lake, and left alone");
        var made = CaveSpring.place(level, CHUNK, CaveSpring.Kind.POOL, 63, RandomSource.create(4)).orElseThrow();
        h.assertTrue(basin(h, level, made).columns().size() <= 60, "A small pool: " + made.columns());
        writes.clear();
        h.assertTrue(CaveSpring.place(terrain(h, writes, false, pos -> cavern(pos, 0, 0)), CHUNK, CaveSpring.Kind.POOL, 63, RandomSource.create(4)).isEmpty()
            && writes.isEmpty(), "Nothing in solid rock");
        h.succeed();
    }

    /** Water standing in a cave, far below the sea or not, leaves no place for a spring. A pond in one corner of a dry cave does. */
    @GameTest(template = "empty")
    public static void aFloodedCaveHoldsNoSpringAtAnyDepth(GameTestHelper h) {
        Map<BlockPos, BlockState> writes = new HashMap<>();
        int middle = CHUNK.getMinBlockX() + 8;
        Function<BlockPos, BlockState> flooded = pos -> {
            var state = cavern(pos, 20, 17);
            return state.isAir() && pos.getY() <= 21 && pos.getX() > middle ? Blocks.WATER.defaultBlockState() : state;
        };
        for (var kind : CaveSpring.Kind.values()) {
            h.assertTrue(CaveSpring.place(terrain(h, writes, false, flooded), CHUNK, kind, 63, RandomSource.create(4)).isEmpty() && writes.isEmpty(),
                "No " + kind + " in a flooded cave");
        }
        Function<BlockPos, BlockState> pond = pos -> {
            var state = cavern(pos, 20, 17);
            return state.isAir() && pos.getY() <= 21 && pos.getX() > middle + 13 ? Blocks.WATER.defaultBlockState() : state;
        };
        h.assertTrue(CaveSpring.place(terrain(h, writes, false, pond), CHUNK, CaveSpring.Kind.LAKE, 63, RandomSource.create(4)).isPresent(),
            "A pond does not make a flooded cave");
        h.succeed();
    }

    /** A cliff over the sea, with a cave of shallow sea water running 24 blocks into it. A ledge lies along one side of it. */
    private static BlockState cliff(BlockPos pos) {
        int y = pos.getY();
        if (y <= -60) {
            return Blocks.BEDROCK.defaultBlockState();
        }
        int x = pos.getX() - CHUNK.getMinBlockX() - 8;
        int z = pos.getZ() - CHUNK.getMinBlockZ();
        boolean cave = Math.abs(x) <= 14 && z >= -8 && y > (x > 5 ? 62 : 60) && y < 74 - Math.abs(x) / 2;
        if (z > 18 ? y > 50 : cave) {
            return (y <= 62 ? Blocks.WATER : Blocks.AIR).defaultBlockState();
        }
        return (y > 80 ? Blocks.AIR : Blocks.STONE).defaultBlockState();
    }

    /** Pools dotted about in a cave the sea stands in would look like nothing nature made: only its hot ground is there. */
    @GameTest(template = "empty")
    public static void aCaveTheSeaStandsInHasNoBasinOfItsOwn(GameTestHelper h) {
        Map<BlockPos, BlockState> writes = new HashMap<>();
        Function<BlockPos, BlockState> dry = pos -> {
            var state = cliff(pos);
            return state.is(Blocks.WATER) ? Blocks.STONE.defaultBlockState() : state;
        };
        h.assertTrue(CaveSpring.place(terrain(h, writes, true, dry), CHUNK, CaveSpring.Kind.POOL, 63, RandomSource.create(4)).isPresent(),
            "The same cave without the sea has room for a pool");
        writes.clear();
        for (var kind : CaveSpring.Kind.values()) {
            h.assertTrue(CaveSpring.place(terrain(h, writes, true, CaveSpringGameTests::cliff), CHUNK, kind, 63, RandomSource.create(4)).isEmpty()
                && writes.isEmpty(), "No " + kind + " beside the sea");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void hotGroundShowsOnTheFloorOfASeaCaveAndNotOnTheLandOverIt(GameTestHelper h) {
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(h, writes, true, CaveSpringGameTests::cliff);
        int x = CHUNK.getMinBlockX() + 8;
        int z = CHUNK.getMinBlockZ() + 8;
        boolean ring = false;
        for (long salt = 0; salt < 6; salt++) {
            writes.clear();
            var field = new RiverSprings.Field(x, z, 14, salt, BathGameTests.chloride(h, 60), 63);
            h.assertTrue(RiverSpringFeature.place(level, CHUNK, field, RandomSource.create(salt * 0x9E3779B97F4A7C15L)), "It shows");
            for (var write : writes.entrySet()) {
                var pos = write.getKey();
                var state = write.getValue();
                h.assertTrue(new ChunkPos(pos).equals(CHUNK), "Inside its chunk: " + pos);
                h.assertTrue(pos.getY() < 80, "Nothing on the land over the cave: " + state + " at " + pos);
                if (state.is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
                    h.assertTrue(pos.getY() == 60 && level.getBlockState(pos.above(2)).getFluidState().is(net.minecraft.world.level.material.Fluids.WATER),
                        "Hot gravel lies under the sea: " + pos);
                }
            }
            for (var block : List.of(HSBlocks.HOT_SPRING_GRAVEL.get(), Blocks.GRAVEL, Blocks.LIGHT, Blocks.GLOW_LICHEN, HSBlocks.DRIPPING_SINTER.get())) {
                h.assertTrue(writes.values().stream().anyMatch(state -> state.is(block)), "It shows " + block);
            }
            h.assertTrue(writes.values().stream().noneMatch(state -> state.is(HSBlocks.SPRING_VENT.get())), "No basin of its own");
            ring |= writes.values().stream().anyMatch(state -> state.is(Blocks.COBBLESTONE));
            Map<BlockPos, BlockState> again = new HashMap<>();
            RiverSpringFeature.place(terrain(h, again, true, CaveSpringGameTests::cliff), CHUNK, field, RandomSource.create(salt * 0x9E3779B97F4A7C15L));
            h.assertTrue(writes.equals(again), "The same cave, the same ground");
        }
        h.assertTrue(ring, "Somebody bathed here before");
        h.succeed();
    }

    /** A stand-in for the 3 by 3 chunks a feature may touch. Anything outside them fails, as it would in the game. */
    private static WorldGenLevel terrain(GameTestHelper h, Map<BlockPos, BlockState> writes, boolean coast, Function<BlockPos, BlockState> ground) {
        var biome = h.getLevel().registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(coast ? Biomes.BEACH : Biomes.PLAINS);
        return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getMinBuildHeight":
                        return -64;
                    case "getMaxBuildHeight":
                        return 320;
                    case "getLevel":
                        return h.getLevel();
                    case "hasChunk":
                        return false;
                    case "isEmptyBlock":
                        return writes.getOrDefault(args[0], ground.apply((BlockPos) args[0])).isAir();
                    case "getBlockEntity":
                    case "scheduleTick":
                        return null;
                    case "getBiome":
                        check((BlockPos) args[0], 2);
                        return biome;
                    case "getHeight":
                        for (int y = 100; y > -64; y--) {
                            if (!ground.apply(new BlockPos((int) args[1], y, (int) args[2])).isAir()) {
                                return y + 1;
                            }
                        }
                        return -64;
                    case "getBlockState":
                        check((BlockPos) args[0], 0);
                        return writes.getOrDefault(args[0], ground.apply((BlockPos) args[0]));
                    case "getFluidState":
                        check((BlockPos) args[0], 0);
                        return writes.getOrDefault(args[0], ground.apply((BlockPos) args[0])).getFluidState();
                    case "setBlock":
                        check((BlockPos) args[0], 0);
                        writes.put(((BlockPos) args[0]).immutable(), (BlockState) args[1]);
                        return true;
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            });
    }

    private static void check(BlockPos pos, int margin) {
        if (pos.getX() < CHUNK.getMinBlockX() - 16 + margin || pos.getX() > CHUNK.getMaxBlockX() + 16 - margin
            || pos.getZ() < CHUNK.getMinBlockZ() - 16 + margin || pos.getZ() > CHUNK.getMaxBlockZ() + 16 - margin) {
            throw new IllegalStateException("Outside the chunks a feature may touch: " + pos);
        }
    }

    // ---- In a real world ----

    private static BlockPos caveVent(GameTestHelper h) {
        SpringPool.build(h.getLevel(), new SpringPool.Site(h.absolutePos(CENTRE), Direction.WEST), SpringRegion.CAVE, RandomSource.create(7));
        var vent = CENTRE.relative(Direction.WEST, 2);
        h.setBlock(vent, h.getBlockState(vent).setValue(SpringVentBlock.ORIGIN, SpringVentBlock.Origin.CAVE));
        return vent;
    }

    /** What the chunks round a cave spring do to its basin when they are decorated after it. */
    @GameTest(template = "empty", batch = "cave_vent_mended", timeoutTicks = 100)
    public static void aCaveVentMendsWhatLaterChunksDidToItsBasin(GameTestHelper h) {
        var pos = caveVent(h);
        var level = h.getLevel();
        var shape = BathShape.find(level, h.absolutePos(pos), Direction.EAST);
        h.assertTrue(shape.whole(), "Whole as dug");
        var vent = (BathSpoutBlockEntity) h.getBlockEntity(pos);
        vent.plan(new BasinPlan(shape.columns(), shape.columns().stream().mapToInt(shape::depthAt).toArray()));
        vent.loadWithComponents(vent.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        h.setBlock(CENTRE.west(), Blocks.DRIPSTONE_BLOCK);
        h.setBlock(CENTRE.west().above(), Blocks.DRIPSTONE_BLOCK);
        h.setBlock(CENTRE.north(), HSBlocks.SULFUR_CRYSTAL.get());
        h.setBlock(CENTRE.below(), Blocks.WATER);
        h.setBlock(CENTRE.east(2), Blocks.AIR);
        h.setBlock(CENTRE.north(2), Blocks.SCULK);
        h.succeedWhen(() -> {
            h.assertTrue(vent.shape().whole() && vent.shape().columns().size() == shape.columns().size(), "Mended: " + vent.shape().problem());
            h.assertTrue(vent.water().amount() == vent.capacity(), "And filled");
            h.assertBlockPresent(Blocks.DRIPSTONE_BLOCK, CENTRE.east(2));
            h.assertBlockPresent(Blocks.SCULK, CENTRE.north(2));
            h.assertBlockPresent(Blocks.AIR, CENTRE.west().above());
            h.assertTrue(!vent.saveWithoutMetadata(level.registryAccess()).contains("basin_plan"), "Once and for all");
        });
    }

    /** Wherever a spring comes up, its pool fills, whatever the chunks round it did to the basin afterwards. */
    @GameTest(template = "empty", batch = "open_vent_mended", timeoutTicks = 100)
    public static void anOpenPoolMendsWhatLaterChunksDidToItsBasin(GameTestHelper h) {
        SpringPool.build(h.getLevel(), new SpringPool.Site(h.absolutePos(CENTRE), Direction.WEST), SpringRegion.LOWLAND, RandomSource.create(7));
        var vent = (BathSpoutBlockEntity) h.getBlockEntity(CENTRE.relative(Direction.WEST, 2));
        int columns = BathShape.find(h.getLevel(), vent.getBlockPos(), Direction.EAST).columns().size();
        h.assertTrue(columns > 1, "Dug");
        h.setBlock(CENTRE.below(), Blocks.AIR);
        h.setBlock(CENTRE.east(2), Blocks.AIR);
        h.setBlock(CENTRE.north(), Blocks.OAK_LOG);
        h.succeedWhen(() -> {
            h.assertTrue(vent.shape().whole() && vent.shape().columns().size() == columns, "Mended: " + vent.shape().problem());
            h.assertTrue(vent.water().amount() == vent.capacity(), "And filled");
            h.assertBlockPresent(Blocks.AIR, CENTRE.north());
        });
    }

    @GameTest(template = "empty", batch = "open_vent_partial_basin", timeoutTicks = 100)
    public static void aPartiallyFilledBasinRetainsItsPlannedShape(GameTestHelper h) {
        SpringPool.build(h.getLevel(), new SpringPool.Site(h.absolutePos(CENTRE), Direction.WEST),
            SpringRegion.LOWLAND, RandomSource.create(7));
        var vent = (BathSpoutBlockEntity) h.getBlockEntity(CENTRE.relative(Direction.WEST, 2));
        // A strip of sediment closes off a third of the pool, leaving a valid 2 by 3 bath.
        for (int dz = -1; dz <= 1; dz++) {
            h.setBlock(CENTRE.offset(1, 0, dz), Blocks.RED_SAND);
            h.setBlock(CENTRE.offset(1, -1, dz), Blocks.STONE);
        }
        h.assertTrue(BathShape.find(h.getLevel(), vent.getBlockPos(), Direction.EAST).capacity() == 6000,
            "The damaged pool still surveys as a whole smaller bath");
        h.succeedWhen(() -> {
            h.assertTrue(vent.shape().whole() && vent.capacity() == 9000, "The planned nine columns are restored");
            h.assertTrue(vent.water().amount() == 9000, "The whole repaired pool fills");
            h.assertBlockPresent(Blocks.AIR, CENTRE.east());
        });
    }

    @GameTest(template = "empty", batch = "caldera_shared_rim", timeoutTicks = 120)
    public static void adjacentVolcanicMouthsShareOnePool(GameTestHelper h) {
        for (var cell : List.of(CENTRE, CENTRE.east())) {
            h.setBlock(cell.below(), Blocks.BLACKSTONE);
            h.setBlock(cell.north(), Blocks.BLACKSTONE);
            h.setBlock(cell.south(), Blocks.BLACKSTONE);
        }
        var vent = HSBlocks.SPRING_VENT.get().defaultBlockState();
        h.setBlock(CENTRE.west(), vent.setValue(BathSpoutBlock.FACING, Direction.EAST));
        h.setBlock(CENTRE.east(2), vent.setValue(BathSpoutBlock.FACING, Direction.WEST));
        var first = (BathSpoutBlockEntity) h.getBlockEntity(CENTRE.west());
        var second = (BathSpoutBlockEntity) h.getBlockEntity(CENTRE.east(2));
        second.plan(BasinPlan.of(List.of(h.absolutePos(CENTRE.east())), second.getBlockPos().getY(), Blocks.BLACKSTONE));
        second.fillFromAfar(h.getLevel());
        h.assertBlockPresent(Blocks.BLACKSTONE, CENTRE.east(2));
        h.succeedWhen(() -> {
            h.assertTrue(first.shape().whole() && first.capacity() == 2000, "Both adjacent mouths remain open");
            h.assertTrue(first.water().amount() == 2000, "One spring fills both cells");
        });
    }

    /** The hollow of an older world that somebody has made a cellar of stays a cellar. */
    @GameTest(template = "empty")
    public static void aBasinSomebodyBuiltInIsTold(GameTestHelper h) {
        var plan = new BasinPlan(java.util.List.of(h.absolutePos(CENTRE), h.absolutePos(CENTRE.east())), new int[] {1, 1}, Blocks.STONE.defaultBlockState());
        h.setBlock(CENTRE, Blocks.OAK_LOG);
        h.assertTrue(!plan.settled(h.getLevel()), "A tree is no house");
        h.setBlock(CENTRE.east(), Blocks.OAK_PLANKS);
        h.assertTrue(plan.settled(h.getLevel()), "Boards are");
        h.succeed();
    }

    /** Sculk spreads again whenever something dies near it, and ore may lie in any rock. */
    @GameTest(template = "empty", batch = "cave_vent_sculk")
    public static void sculkAndOreHoldTheWaterOfANaturalPool(GameTestHelper h) {
        var pos = caveVent(h);
        h.setBlock(CENTRE, Blocks.SCULK_VEIN.defaultBlockState().setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(Direction.DOWN), true));
        h.setBlock(CENTRE.below(), Blocks.SCULK_CATALYST);
        h.setBlock(CENTRE.east(2), Blocks.DEEPSLATE_COAL_ORE);
        h.setBlock(CENTRE.north(2), Blocks.SCULK);
        var shape = BathShape.find(h.getLevel(), h.absolutePos(pos), Direction.EAST);
        h.assertTrue(shape.whole() && shape.contains(h.absolutePos(CENTRE).getX(), h.absolutePos(CENTRE).getZ()), "Whole: " + shape.problem());
        h.succeed();
    }

    @GameTest(template = "empty", batch = "cave_vent", timeoutTicks = 120)
    public static void aCaveVentPoursItsOwnSpringAndQuenchesLava(GameTestHelper h) {
        var pos = caveVent(h);
        var level = h.getLevel();
        var expected = SpringGenerator.caveSource(level.getSeed(), level.dimension(), new ChunkPos(h.absolutePos(pos)), SpringRegion.CAVE,
            net.createhotsprings.config.HSConfig.settings());
        h.runAfterDelay(25, () -> {
            var vent = (BathSpoutBlockEntity) h.getBlockEntity(pos);
            h.assertTrue(vent.underground() && vent.shape().whole() && vent.water().amount() == vent.capacity(), "Filled: " + vent.shape());
            h.assertTrue(vent.water().mainSpring().orElseThrow().equals(expected.data()), "With the cave's spring, not the chunk's");
            h.setBlock(CENTRE.above(), Blocks.LAVA);
            h.setBlock(CENTRE, Blocks.LAVA.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 8));
            h.runAfterDelay(60, () -> {
                h.assertBlockPresent(Blocks.SMOOTH_BASALT, CENTRE.above());
                h.assertTrue(vent.shape().whole(), "The lava set and the bath is whole: " + vent.shape().problem());
                h.setBlock(CENTRE, Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 8));
                h.assertTrue(BathShape.find(level, h.absolutePos(pos), Direction.EAST).whole(), "A cascade joins the pool");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "cavern_air", skyAccess = true)
    public static void aClosedCaveKeepsItsVapour(GameTestHelper h) {
        for (int x = 1; x <= 6; x++) {
            for (int y = 1; y <= 4; y++) {
                for (int z = 0; z <= 4; z++) {
                    boolean rock = x == 1 || x == 6 || z == 0 || z == 4 || y == 1 || y == 4;
                    h.setBlock(new BlockPos(x, y, z), rock ? Blocks.STONE : Blocks.AIR);
                }
            }
        }
        var water = List.of(h.absolutePos(new BlockPos(3, 1, 2)));
        var closed = CavernAir.survey(h.getLevel(), water);
        h.assertTrue(closed.closed() == 1 && closed.cells().size() == 4 * 2 * 3, "Shut in: " + closed.closed() + ", " + closed.cells().size());
        h.assertTrue(closed.saturation(80) == 1 && closed.saturation(45) > .5f && closed.saturation(45) < 1 && closed.saturation(20) == 0,
            "Hotter water, thicker vapour");
        for (int z = 1; z <= 3; z++) {
            h.setBlock(new BlockPos(5, 4, z), Blocks.AIR);
        }
        var holed = CavernAir.survey(h.getLevel(), water);
        h.assertTrue(holed.closed() < .7f && holed.closed() > .1f, "A hole in the roof lets some out: " + holed.closed());
        for (int x = 2; x <= 5; x++) {
            for (int z = 1; z <= 3; z++) {
                h.setBlock(new BlockPos(x, 4, z), Blocks.AIR);
            }
        }
        h.assertTrue(CavernAir.survey(h.getLevel(), water).saturation(80) == 0, "Under the sky none stays");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void waterDripsFromTheTipOfTheStalactite(GameTestHelper h) {
        var sinter = new BlockPos(3, 4, 2);
        h.setBlock(sinter, HSBlocks.DRIPPING_SINTER.get());
        var level = h.getLevel();
        double bare = DrippingSinterBlock.outlet(level, h.absolutePos(sinter)).y;
        h.assertTrue(bare == h.absolutePos(sinter).getY(), "From its underside: " + bare);
        var tip = Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN);
        level.setBlock(h.absolutePos(sinter.below()), tip.setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP), Block.UPDATE_CLIENTS);
        double hanging = DrippingSinterBlock.outlet(level, h.absolutePos(sinter)).y;
        h.assertTrue(hanging > h.absolutePos(sinter).getY() - 1 && hanging < h.absolutePos(sinter).getY(), "From the tip: " + hanging);
        h.setBlock(sinter.below(), Blocks.STONE);
        h.assertTrue(DrippingSinterBlock.outlet(level, h.absolutePos(sinter)) == null, "Not when it is covered");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "steam_vent", timeoutTicks = 700, skyAccess = true)
    public static void aSteamVentScaldsWhoeverStandsOnIt(GameTestHelper h) {
        var open = new BlockPos(3, 1, 2);
        var shut = new BlockPos(9, 1, 2);
        h.setBlock(open, HSBlocks.STEAM_VENT.get());
        h.setBlock(shut, HSBlocks.STEAM_VENT.get());
        h.setBlock(shut.above(), Blocks.STONE);
        h.assertTrue(SteamVentBlock.reach(h.getLevel(), h.absolutePos(open)) == SteamVentBlock.HEIGHT, "Six blocks up");
        h.assertTrue(SteamVentBlock.reach(h.getLevel(), h.absolutePos(shut)) == 0, "Stopped by a lid");
        var scalded = h.spawnWithNoFreeWill(EntityType.COW, open.above());
        var spared = h.spawnWithNoFreeWill(EntityType.COW, shut.above(2));
        h.succeedWhen(() -> {
            h.assertTrue(scalded.getHealth() < scalded.getMaxHealth(), "It has not blown yet");
            h.assertTrue(spared.getHealth() == spared.getMaxHealth(), "The lid holds");
        });
    }
}
