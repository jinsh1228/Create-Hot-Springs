package net.createhotsprings.gametest;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.YellowstonePools;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Terralith's Yellowstone puddles become hot sulfur springs. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public final class YellowstoneGameTests {
    private YellowstoneGameTests() { }

    @GameTest(template = "empty")
    public static void everyYellowstoneSpringIsSulfur(GameTestHelper h) {
        var settings = SpringGenerator.Settings.DEFAULT;
        for (long seed = 0; seed < 40; seed++) {
            for (int x = -4; x < 4; x++) {
                var source = SpringGenerator.generate(seed, Level.OVERWORLD, new ChunkPos(x, x * 3), SpringRegion.YELLOWSTONE,
                    SpringGenerator.geothermal(seed, new ChunkPos(x, x * 3)), settings);
                h.assertTrue(source.isPresent(), "Every Yellowstone chunk has a spring");
                h.assertTrue(source.get().data().sourceKelvin() >= 298.15f && !source.get().exposed(), "A hot spring that stays underground");
                h.assertTrue(SpringClassification.of(source.get().data()).totalSulfur() >= SpringClassification.SULFUR_MILLIGRAMS,
                    "A sulfur spring: " + source.get().data());
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void puddlesBecomeVentFedSulfurPools(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(writes);
        int made = YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> true, c -> true);
        h.assertTrue(made == 1, "One pool is made, not " + made);
        h.assertTrue(writes.values().stream().noneMatch(state -> state.is(Blocks.WATER)), "No plain water is written back");
        for (int x = chunk.getMinBlockX() + 4; x <= chunk.getMinBlockX() + 9; x++) {
            for (int z = chunk.getMinBlockZ() + 5; z <= chunk.getMinBlockZ() + 8; z++) {
                int lx = x - chunk.getMinBlockX();
                int lz = z - chunk.getMinBlockZ();
                if ((lx == 4 || lx == 9) && (lz == 5 || lz == 8)) {
                    continue;
                }
                h.assertTrue(level.getBlockState(new BlockPos(x, 62, z)).isAir(), "The puddle is dug out at " + x + "," + z);
            }
        }
        var vents = writes.entrySet().stream().filter(e -> e.getValue().is(HSBlocks.SPRING_VENT.get())).toList();
        h.assertTrue(vents.size() == 1, "Exactly one spring vent");
        var vent = vents.getFirst();
        var shape = BathShape.find(level, vent.getKey(), vent.getValue().getValue(BathSpoutBlock.FACING));
        h.assertTrue(shape.whole(), "The vent feeds a whole natural pool: " + shape);
        h.assertTrue(shape.columns().size() == 20, "The whole puddle is the pool: " + shape.columns().size());
        h.assertTrue(writes.values().stream().anyMatch(state -> state.is(HSBlocks.YUNOHANA_BLOCK.get())), "Yunohana lies on the yellow ground");
        int count = writes.size();
        h.assertTrue(YellowstonePools.convert(level, chunk, RandomSource.create(6), pos -> true, c -> true) == 0, "A second pass finds nothing to change");
        h.assertTrue(writes.size() == count, "A second pass changes nothing");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void calderaWaterBecomesBlackstoneSulfurPools(GameTestHelper h) {
        h.assertTrue(SpringRegion.terrainRegion(net.minecraft.resources.ResourceLocation.parse("terralith:caldera"), SpringRegion.NONE) == SpringRegion.CALDERA,
            "Terralith's caldera is its own region");
        var settings = SpringGenerator.Settings.DEFAULT;
        for (int x = -3; x < 3; x++) {
            var chunkPos = new ChunkPos(x, x * 5);
            var source = SpringGenerator.generate(7, Level.OVERWORLD, chunkPos, SpringRegion.CALDERA, SpringGenerator.geothermal(7, chunkPos), settings);
            h.assertTrue(source.isPresent() && SpringClassification.of(source.get().data()).totalSulfur() >= SpringClassification.SULFUR_MILLIGRAMS,
                "Every caldera chunk has a sulfur spring");
        }
        var chunk = new ChunkPos(2, -3);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        // Terralith's caldera floor is cobbled deepslate, which must count as ground for the vent.
        var level = terrain(writes, Blocks.COBBLED_DEEPSLATE);
        int made = YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> true, pos -> true, c -> true);
        h.assertTrue(made == 1, "The caldera's water is made into a pool: " + made);
        h.assertTrue(writes.values().stream().noneMatch(state -> state.is(Blocks.WATER) || state.is(Blocks.YELLOW_TERRACOTTA)),
            "lined with basalt and blackstone, not terracotta");
        var vent = writes.entrySet().stream().filter(e -> e.getValue().is(HSBlocks.SPRING_VENT.get())).findFirst().orElseThrow();
        h.assertTrue(BathShape.find(level, vent.getKey(), vent.getValue().getValue(BathSpoutBlock.FACING)).whole(), "and the vent feeds a whole pool");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void sandyShorelineAndOverhangAreStabilised(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        var shore = new BlockPos(chunk.getMinBlockX() + 10, 62, chunk.getMinBlockZ() + 6);
        var floor = shore.offset(-2, -2, 0);
        var overhang = shore.offset(-3, 1, 0);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        writes.put(shore, Blocks.SAND.defaultBlockState());
        writes.put(floor, Blocks.RED_SAND.defaultBlockState());
        writes.put(overhang, Blocks.SAND.defaultBlockState());
        var level = terrain(writes);
        h.assertTrue(YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> true, c -> true) == 1,
            "A sandy puddle can be converted");
        for (var pos : new BlockPos[] {shore, floor, overhang}) {
            h.assertTrue(level.getBlockState(pos).is(net.minecraft.tags.BlockTags.TERRACOTTA),
                "Unstable sand is replaced with terracotta at " + pos);
        }
        var vent = writes.entrySet().stream().filter(e -> e.getValue().is(HSBlocks.SPRING_VENT.get())).findFirst().orElseThrow();
        var shape = BathShape.find(level, vent.getKey(), vent.getValue().getValue(BathSpoutBlock.FACING));
        h.assertTrue(shape.whole() && shape.capacity() == 40000, "The entire two-deep pool can fill: " + shape);
        // Simulate an existing pool whose shoreline has since settled into sand.
        writes.put(shore, Blocks.SAND.defaultBlockState());
        writes.put(floor, Blocks.RED_SAND.defaultBlockState());
        h.assertTrue(BathShape.find(level, vent.getKey(), vent.getValue().getValue(BathSpoutBlock.FACING)).whole(),
            "A supported sandy lining is valid for a natural vent");
        writes.put(vent.getKey(), HSBlocks.BATH_SPOUT.get().defaultBlockState()
            .setValue(BathSpoutBlock.FACING, vent.getValue().getValue(BathSpoutBlock.FACING)));
        h.assertTrue(!BathShape.find(level, vent.getKey(), writes.get(vent.getKey()).getValue(BathSpoutBlock.FACING)).whole(),
            "The same sandy lining is invalid for an artificial spout");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void narrowCalderaPoolIsConvertedAboveUndergroundBiome(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(writes, chunk, Blocks.COBBLED_DEEPSLATE,
            pos -> pos.getX() == chunk.getMinBlockX() + 15
                && pos.getZ() >= chunk.getMinBlockZ() + 5 && pos.getZ() <= chunk.getMinBlockZ() + 8);
        var shore = new BlockPos(chunk.getMaxBlockX() - 1, 62, chunk.getMinBlockZ() + 6);
        writes.put(shore, Blocks.RED_SAND.defaultBlockState());
        h.assertTrue(YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> pos.getY() == 62,
            pos -> pos.getY() == 62, c -> true) == 1, "The surface biome determines eligibility");
        var vent = writes.entrySet().stream().filter(e -> e.getValue().is(HSBlocks.SPRING_VENT.get())).findFirst().orElseThrow();
        var shape = BathShape.find(level, vent.getKey(), vent.getValue().getValue(BathSpoutBlock.FACING));
        h.assertTrue(shape.whole() && shape.columns().size() == 4 && shape.capacity() == 8000,
            "The one-wide pool at the chunk edge retains all four columns: " + shape);
        h.assertTrue(!level.getBlockState(shore).is(Blocks.RED_SAND), "The falling red sand rim is stabilised");
        var shared = shore.east(2);
        var other = HSBlocks.SPRING_VENT.get().defaultBlockState();
        writes.put(shared, other.setValue(BathSpoutBlock.FACING, Direction.EAST));
        h.assertTrue(BathShape.find(level, vent.getKey(), vent.getValue().getValue(BathSpoutBlock.FACING)).whole(),
            "The back of the next terrace's vent seals the rim");
        writes.put(shared, other.setValue(BathSpoutBlock.FACING, Direction.WEST));
        h.assertTrue(BathShape.find(level, vent.getKey(), vent.getValue().getValue(BathSpoutBlock.FACING)).problem() == BathShape.Problem.SECOND_SPOUT,
            "Two vents feeding the same pool are still rejected");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void existingVentIsReusedOnlyWhenFacingPool(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        var pos = new BlockPos(chunk.getMinBlockX() + 3, 62, chunk.getMinBlockZ() + 6);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(writes);
        var vent = HSBlocks.SPRING_VENT.get().defaultBlockState();
        writes.put(pos, vent.setValue(BathSpoutBlock.FACING, Direction.WEST));
        h.assertTrue(YellowstonePools.convert(level, chunk, RandomSource.create(5), p -> true, c -> true) == 0,
            "A vent facing away cannot control this water");
        h.assertTrue(writes.size() == 1, "Rejected pool is intact");
        writes.put(pos, vent.setValue(BathSpoutBlock.FACING, Direction.EAST));
        h.assertTrue(YellowstonePools.convert(level, chunk, RandomSource.create(5), p -> true, c -> true) == 1,
            "The correctly facing vent can be reused");
        h.assertTrue(writes.values().stream().filter(state -> state.is(HSBlocks.SPRING_VENT.get())).count() == 1,
            "No second vent is placed");
        h.assertTrue(BathShape.find(level, pos, Direction.EAST).whole(), "The reused vent feeds a whole pool");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void waterOutsideYellowstoneStays(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(writes);
        h.assertTrue(YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> false, c -> true) == 0, "Other biomes keep their water");
        h.assertTrue(writes.isEmpty(), "Nothing is written");
        h.assertTrue(YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> true, c -> false) == 0, "No spring to draw from, no pool");
        h.assertTrue(writes.isEmpty(), "Nothing is written without a spring");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void generationBoundaryKeepsReadsAndWritesInside(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        // Exercise each outer edge and corner, including both signs of world coordinates.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                for (int margin = 0; margin <= 4; margin++) {
                    int x = dx < 0 ? -16 + margin : dx > 0 ? 31 - margin - 3 : 4;
                    int z = dz < 0 ? -16 + margin : dz > 0 ? 31 - margin - 3 : 5;
                    Map<BlockPos, BlockState> writes = new HashMap<>();
                    var level = terrain(writes, chunk, pos -> pos.getX() >= chunk.getMinBlockX() + x
                        && pos.getX() <= chunk.getMinBlockX() + x + 3 && pos.getZ() >= chunk.getMinBlockZ() + z
                        && pos.getZ() <= chunk.getMinBlockZ() + z + 3);
                    var biome = new BiomeManager((qx, qy, qz) -> {
                        checkColumn(chunk, qx * 4, qz * 4);
                        return null;
                    }, 42L);
                    int made = YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> {
                        // Both quart candidates on each axis must be safe, regardless of the biome zoom seed.
                        checkColumn(chunk, ((pos.getX() - 2) >> 2) * 4, ((pos.getZ() - 2) >> 2) * 4);
                        checkColumn(chunk, (((pos.getX() - 2) >> 2) + 1) * 4, (((pos.getZ() - 2) >> 2) + 1) * 4);
                        biome.getBiome(pos);
                        return true;
                    }, c -> {
                        checkColumn(chunk, c.getMinBlockX(), c.getMinBlockZ());
                        return true;
                    });
                    h.assertTrue(made == (margin == 4 ? 1 : 0), "Unexpected conversion at edge margin " + margin);
                    h.assertTrue(writes.isEmpty() == (margin < 4), "Only a pool with clearance may be changed");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void neighbouringPassCanConvertBoundaryWater(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        int x = chunk.getMinBlockX() - 17;
        int z = chunk.getMinBlockZ() + 5;
        Predicate<BlockPos> puddle = pos -> pos.getX() >= x && pos.getX() <= x + 3 && pos.getZ() >= z && pos.getZ() <= z + 3;
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(writes, chunk, puddle);
        h.assertTrue(YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> true, c -> true) == 0,
            "Water extending beyond the generation region must wait");
        h.assertTrue(writes.isEmpty(), "The clipped body stays intact");
        var neighbour = new ChunkPos(chunk.x - 1, chunk.z);
        var nextLevel = terrain(writes, neighbour, puddle);
        h.assertTrue(YellowstonePools.convert(nextLevel, neighbour, RandomSource.create(5), pos -> true, c -> true) == 1,
            "A neighbouring pass can convert the complete body");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rejectedBodyStopsBiomeSampling(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        var level = terrain(writes);
        int[] calls = {0};
        int made = YellowstonePools.convert(level, chunk, RandomSource.create(5), pos -> {
            calls[0]++;
            return false;
        }, c -> {
            throw new AssertionError("Rejected water must not look for spring vents");
        });
        h.assertTrue(made == 0 && writes.isEmpty(), "Rejected connected water is left intact");
        h.assertTrue(calls[0] == 1, "The rest of the rejected body is visited without biome sampling: " + calls[0]);
        h.succeed();
    }

    private static void checkColumn(ChunkPos chunk, int x, int z) {
        if (x < chunk.getMinBlockX() - 16 || x > chunk.getMaxBlockX() + 16
            || z < chunk.getMinBlockZ() - 16 || z > chunk.getMaxBlockZ() + 16) {
            throw new AssertionError("Worldgen accessed outside its 3x3 chunks: " + x + ", " + z);
        }
    }

    /** A flat yellow terracotta plain at y 62 over stone, bedrock at y -60 and below, with a two-deep puddle of 6 by 4 minus the corners (20 columns). */
    private static LevelAccessor terrain(Map<BlockPos, BlockState> writes) {
        return terrain(writes, Blocks.YELLOW_TERRACOTTA);
    }

    private static LevelAccessor terrain(Map<BlockPos, BlockState> writes, Block surface) {
        var chunk = new ChunkPos(2, -3);
        return terrain(writes, chunk, surface, pos -> {
            int x = pos.getX() - chunk.getMinBlockX();
            int z = pos.getZ() - chunk.getMinBlockZ();
            return x >= 4 && x <= 9 && z >= 5 && z <= 8 && !((x == 4 || x == 9) && (z == 5 || z == 8));
        });
    }

    private static LevelAccessor terrain(Map<BlockPos, BlockState> writes, ChunkPos chunk, Predicate<BlockPos> puddle) {
        return terrain(writes, chunk, Blocks.YELLOW_TERRACOTTA, puddle);
    }

    private static LevelAccessor terrain(Map<BlockPos, BlockState> writes, ChunkPos chunk, Block surface, Predicate<BlockPos> puddle) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getMinBuildHeight":
                        return -64;
                    case "getMaxBuildHeight":
                        return 320;
                    case "getHeight":
                        checkColumn(chunk, (int) args[1], (int) args[2]);
                        return 63;
                    case "getBlockEntity":
                        return null;
                    case "getBlockState": {
                        var pos = (BlockPos) args[0];
                        checkColumn(chunk, pos.getX(), pos.getZ());
                        int y = pos.getY();
                        var block = y <= -60 ? Blocks.BEDROCK : y > 62 ? Blocks.AIR : y == 62 ? surface : Blocks.STONE;
                        if (puddle.test(pos) && (y == 62 || y == 61)) {
                            block = Blocks.WATER;
                        }
                        return writes.getOrDefault(pos, block.defaultBlockState());
                    }
                    case "setBlock": {
                        var pos = (BlockPos) args[0];
                        checkColumn(chunk, pos.getX(), pos.getZ());
                        writes.put(pos.immutable(), (BlockState) args[1]);
                        return true;
                    }
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            });
    }
}
