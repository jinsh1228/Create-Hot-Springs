package net.createhotsprings.gametest;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.YellowstonePools;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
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

    /** A flat yellow terracotta plain at y 62 over stone, bedrock at y -60 and below, with a two-deep puddle of 6 by 4 minus the corners (20 columns). */
    private static LevelAccessor terrain(Map<BlockPos, BlockState> writes) {
        var chunk = new ChunkPos(2, -3);
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getMinBuildHeight":
                        return -64;
                    case "getMaxBuildHeight":
                        return 320;
                    case "getHeight":
                        return 63;
                    case "getBlockState": {
                        var pos = (BlockPos) args[0];
                        int x = pos.getX() - chunk.getMinBlockX();
                        int z = pos.getZ() - chunk.getMinBlockZ();
                        int y = pos.getY();
                        boolean puddle = x >= 4 && x <= 9 && z >= 5 && z <= 8 && !((x == 4 || x == 9) && (z == 5 || z == 8));
                        var block = y <= -60 ? Blocks.BEDROCK : y > 62 ? Blocks.AIR : y == 62 ? Blocks.YELLOW_TERRACOTTA : Blocks.STONE;
                        if (puddle && (y == 62 || y == 61)) {
                            block = Blocks.WATER;
                        }
                        return writes.getOrDefault(pos, block.defaultBlockState());
                    }
                    case "setBlock":
                        writes.put(((BlockPos) args[0]).immutable(), (BlockState) args[1]);
                        return true;
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            });
    }
}
