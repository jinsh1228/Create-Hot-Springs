package net.createhotsprings.gametest;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.SpringPool;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SmallPoolGameTests {
    @GameTest(template = "empty")
    public static void smallPoolsFitDryForestRiverbanks(GameTestHelper h) {
        var chunk = new ChunkPos(-3, 7);
        var sizes = new HashSet<Integer>();
        for (int seed = 0; seed < 16; seed++) {
            Map<BlockPos, BlockState> writes = new HashMap<>();
            var level = terrain(chunk, writes, true);
            h.assertTrue(SpringPool.place(level, chunk, SpringRegion.LOWLAND, RandomSource.create(seed)), "A dry clearing fits the pool");
            var vents = writes.entrySet().stream().filter(entry -> entry.getValue().is(HSBlocks.SPRING_VENT.get())).toList();
            h.assertTrue(vents.size() == 1, "Exactly one vent");
            var vent = vents.getFirst();
            var shape = BathShape.find(level, vent.getKey(), vent.getValue().getValue(BathSpoutBlock.FACING));
            h.assertTrue(shape.whole() && shape.depth() == 1, "A complete shallow pool: " + shape);
            int cells = shape.columns().size();
            h.assertTrue(cells >= 9 && cells <= 21, "Small basin has " + cells + " water cells");
            sizes.add(cells);
            for (int y = vent.getKey().getY() - 1; y > -60; y--) {
                // The test terrain has a cave at y 10 to 15: the shaft must not stand in it, and must be sealed where it meets it.
                var written = writes.get(vent.getKey().atY(y));
                if (y >= 10 && y <= 15) {
                    h.assertTrue(written == null || written.is(Blocks.POINTED_DRIPSTONE), "No water pillar in the cave at " + y);
                } else if (y == 16 || y == 9) {
                    h.assertTrue(written.is(Blocks.CALCITE) || written.is(Blocks.TUFF), "The shaft is sealed at the cave edge " + y);
                } else {
                    h.assertTrue(written.is(HSBlocks.SPRING_COLUMN.get()), "Continuous shaft at " + y);
                }
            }
            h.assertTrue(writes.get(vent.getKey().atY(15)) != null, "A stalactite hangs from the cave ceiling");
            h.assertTrue(!writes.containsKey(vent.getKey().atY(-60)), "Bedrock stays intact");
            h.assertTrue(writes.keySet().stream().noneMatch(pos -> pos.getX() < chunk.getMinBlockX() + 4), "River is untouched");
            h.assertTrue(writes.keySet().stream().noneMatch(pos -> pos.getX() == chunk.getMaxBlockX()), "Tree trunks are untouched");
        }
        h.assertTrue(sizes.size() > 1, "Pool sizes vary with the seed");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void noBedrockMeansNoExcavation(GameTestHelper h) {
        var chunk = new ChunkPos(2, -3);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        h.assertTrue(!SpringPool.place(terrain(chunk, writes, false), chunk, SpringRegion.LOWLAND, RandomSource.create(3)),
            "Reject a column without bedrock");
        h.assertTrue(writes.isEmpty(), "The rejected site is unchanged");
        h.succeed();
    }

    private static LevelAccessor terrain(ChunkPos chunk, Map<BlockPos, BlockState> writes, boolean bedrock) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getMinBuildHeight":
                        return -64;
                    case "getMaxBuildHeight":
                        return 320;
                    case "getHeight": {
                        int x = (int) args[1];
                        int z = (int) args[2];
                        requireChunk(chunk, new BlockPos(x, 0, z));
                        return x == chunk.getMaxBlockX() ? 68 : 64;
                    }
                    case "getBlockEntity":
                        return null;
                    case "getBlockState": {
                        var pos = (BlockPos) args[0];
                        requireChunk(chunk, pos);
                        int x = pos.getX() - chunk.getMinBlockX();
                        int y = pos.getY();
                        var block = y <= -60 && bedrock ? Blocks.BEDROCK : y < 63 ? Blocks.STONE : Blocks.AIR;
                        if (y == 63) {
                            block = x < 4 ? Blocks.WATER : Blocks.GRASS_BLOCK;
                        } else if (x == 15 && y >= 64 && y <= 67) {
                            block = Blocks.OAK_LOG;
                        } else if (y >= 10 && y <= 15) {
                            block = Blocks.AIR;
                        }
                        return writes.getOrDefault(pos, block.defaultBlockState());
                    }
                    case "setBlock": {
                        var pos = (BlockPos) args[0];
                        requireChunk(chunk, pos);
                        writes.put(pos.immutable(), (BlockState) args[1]);
                        return true;
                    }
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            });
    }

    private static void requireChunk(ChunkPos chunk, BlockPos pos) {
        if (!new ChunkPos(pos).equals(chunk)) {
            throw new AssertionError("Access outside pool chunk: " + pos);
        }
    }
}
