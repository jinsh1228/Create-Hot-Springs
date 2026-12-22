package net.createhotsprings.gametest;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.worldgen.MountainPool;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class LargePoolGameTests {
    @GameTest(template = "empty")
    public static void largeCandidatesAreRareAndRepeatable(GameTestHelper h) {
        long seed = 8261973L;
        int count = 0;
        for (int x = -60; x < 60; x++) {
            for (int z = -50; z < 50; z++) {
                var chunk = new ChunkPos(x, z);
                boolean candidate = MountainPool.largeCandidate(chunk, seed);
                h.assertTrue(candidate == MountainPool.largeCandidate(chunk, seed), "Repeatable at " + chunk);
                if (candidate) {
                    count++;
                }
            }
        }
        h.assertTrue(count > 850 && count < 1150, "About one in twelve chunks: " + count);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void largeMountainPoolsAreWholeAndStayInTheirChunk(GameTestHelper h) {
        var chunk = new ChunkPos(-7, 13);
        for (long seed = 0; seed < 16; seed++) {
            Map<BlockPos, BlockState> writes = new HashMap<>();
            var level = slope(chunk, writes, false);
            h.assertTrue(MountainPool.placeLarge(level, chunk, SpringRegion.PEAKS, seed), "A basin fits the slope");
            var vents = writes.entrySet().stream().filter(e -> e.getValue().is(HSBlocks.SPRING_VENT.get())).toList();
            h.assertTrue(vents.size() == 1, "Exactly one spring vent");
            var vent = vents.getFirst();
            for (int y = vent.getKey().getY() - 1; y > -60; y--) {
                h.assertTrue(writes.get(vent.getKey().atY(y)).is(HSBlocks.SPRING_COLUMN.get()), "Continuous shaft at " + y);
            }
            h.assertTrue(!writes.containsKey(vent.getKey().atY(-60)), "Bedrock stays intact");
            var facing = vent.getValue().getValue(BathSpoutBlock.FACING);
            var shape = BathShape.find(level, vent.getKey(), facing);
            h.assertTrue(shape.whole() && shape.depth() == 1, "A whole, one-block-deep bath: " + shape);
            int cells = shape.columns().size();
            h.assertTrue(cells >= 90 && cells <= 145, "Large basin has " + cells + " water cells");
            h.assertTrue(shape.columns().stream().allMatch(pos -> new ChunkPos(pos).equals(chunk)), "Water stays in the chunk");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void unsuitableLargePoolSitesDoNotChangeTerrain(GameTestHelper h) {
        var chunk = new ChunkPos(7, -13);
        Map<BlockPos, BlockState> writes = new HashMap<>();
        h.assertTrue(!MountainPool.placeLarge(slope(chunk, writes, true), chunk, SpringRegion.PEAKS, 0),
            "No large pool on flooded terrain");
        h.assertTrue(writes.isEmpty(), "Survey rejects every site before changing any blocks");
        h.succeed();
    }

    /** A four-block slope in an isolated chunk. All terrain reads and writes must remain inside it. */
    private static LevelAccessor slope(ChunkPos chunk, Map<BlockPos, BlockState> writes, boolean flooded) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] { LevelAccessor.class },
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
                        return 101 + (x - chunk.getMinBlockX()) / 4;
                    }
                    case "getBlockEntity":
                        return null;
                    case "getBlockState": {
                        var pos = (BlockPos) args[0];
                        // Reading a neighbouring chunk is allowed (the shaft checks for caves beside it). Writes must stay inside.
                        int top = 100 + (pos.getX() - chunk.getMinBlockX()) / 4;
                        var ground = pos.getY() <= -60 ? Blocks.BEDROCK : flooded && pos.getY() == top ? Blocks.WATER : Blocks.STONE;
                        return writes.getOrDefault(pos, pos.getY() <= top ? ground.defaultBlockState() : Blocks.AIR.defaultBlockState());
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
