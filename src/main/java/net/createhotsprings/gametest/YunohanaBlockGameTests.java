package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.block.YunohanaBlock;
import net.createhotsprings.block.YunohanaClusterBlock;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.worldgen.YunohanaDeposits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class YunohanaBlockGameTests {
    private static final BlockPos BLOCK = new BlockPos(2, 2, 2);

    @GameTest(template = "empty", batch = "yunohana_growth", timeoutTicks = 40)
    public static void aYunohanaBlockGrowsClustersOnlyBesideWater(GameTestHelper h) {
        h.setBlock(BLOCK, HSBlocks.YUNOHANA_BLOCK.get());
        var level = h.getLevel();
        var random = RandomSource.create(7);
        var abs = h.absolutePos(BLOCK);
        for (int i = 0; i < 400; i++) {
            YunohanaBlock.grow(level, abs, random);
        }
        for (var side : Direction.values()) {
            h.assertTrue(h.getBlockState(BLOCK.relative(side)).isAir() || side == Direction.DOWN,
                "A dry yunohana block grows nothing on " + side + ": " + h.getBlockState(BLOCK.relative(side)));
        }
        h.setBlock(BLOCK.east(2), Blocks.WATER);
        for (int i = 0; i < 400; i++) {
            YunohanaBlock.grow(level, abs, random);
        }
        int buds = 0;
        int full = 0;
        for (var side : Direction.values()) {
            var state = h.getBlockState(BLOCK.relative(side));
            if (state.is(HSBlocks.YUNOHANA_CLUSTER.get())) {
                buds++;
                h.assertTrue(state.getValue(YunohanaClusterBlock.FACING) == side, "A cluster points away from its block: " + state);
                if (state.getValue(YunohanaClusterBlock.AGE) == YunohanaClusterBlock.MAX_AGE) {
                    full++;
                }
            }
        }
        h.assertTrue(buds >= 3 && full >= 1, "Beside water the block grew clusters on its free faces, up to full: " + buds + " " + full);
        h.assertTrue(h.getBlockState(BLOCK.below()).is(Blocks.STONE) || !h.getBlockState(BLOCK.below()).is(HSBlocks.YUNOHANA_CLUSTER.get()),
            "and none inside the floor");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "yunohana_drops", timeoutTicks = 40)
    public static void onlyAFullClusterDropsYunohana(GameTestHelper h) {
        var level = h.getLevel();
        var abs = h.absolutePos(BLOCK);
        var pickaxe = new ItemStack(Items.IRON_PICKAXE);
        var cluster = HSBlocks.YUNOHANA_CLUSTER.get().defaultBlockState();
        for (int age = 0; age <= 3; age++) {
            var drops = Block.getDrops(cluster.setValue(YunohanaClusterBlock.AGE, age), level, abs, null, null, pickaxe);
            int yunohana = drops.stream().filter(drop -> drop.is(HSItems.YUNOHANA.get())).mapToInt(ItemStack::getCount).sum();
            if (age < 3) {
                h.assertTrue(drops.isEmpty(), "A cluster of age " + age + " drops nothing: " + drops);
            } else {
                h.assertTrue(yunohana >= 2 && yunohana <= 4, "A full cluster drops 2 to 4 yunohana: " + drops);
            }
        }
        var block = Block.getDrops(HSBlocks.YUNOHANA_BLOCK.get().defaultBlockState(), level, abs, null, null, pickaxe);
        h.assertTrue(block.size() == 1 && block.get(0).is(HSItems.YUNOHANA_BLOCK.get()), "The block drops itself: " + block);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "yunohana_deposits", timeoutTicks = 60)
    public static void depositsStayOutsideThePoolAndTheChunk(GameTestHelper h) {
        var level = h.getLevel();
        var chunk = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        int y = h.absolutePos(BlockPos.ZERO).getY() + 24;
        int cx = chunk.getMiddleBlockX();
        int cz = chunk.getMiddleBlockZ();
        // A flat dirt platform over the whole chunk, with a 3×3 basin ringed by stone and a vent in the west of the ring.
        for (int x = chunk.getMinBlockX() - 2; x <= chunk.getMaxBlockX() + 2; x++) {
            for (int z = chunk.getMinBlockZ() - 2; z <= chunk.getMaxBlockZ() + 2; z++) {
                level.setBlock(new BlockPos(x, y - 1, z), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                for (int up = 0; up < 6; up++) {
                    level.setBlock(new BlockPos(x, y + up, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    level.setBlock(new BlockPos(cx + dx, y, cz + dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        var vent = new BlockPos(cx - 2, y, cz);
        level.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        int placed = YunohanaDeposits.around(level, chunk, vent, Direction.EAST, RandomSource.create(11));
        h.assertTrue(placed > 4, "Yunohana blocks lay round the pool: " + placed);
        int found = 0;
        int clusters = 0;
        for (int x = chunk.getMinBlockX() - 3; x <= chunk.getMaxBlockX() + 3; x++) {
            for (int z = chunk.getMinBlockZ() - 3; z <= chunk.getMaxBlockZ() + 3; z++) {
                boolean inChunk = chunk.getMinBlockX() <= x && x <= chunk.getMaxBlockX() && chunk.getMinBlockZ() <= z && z <= chunk.getMaxBlockZ();
                boolean pool = Math.abs(x - cx) <= 2 && Math.abs(z - cz) <= 2;
                for (int dy = -1; dy <= 2; dy++) {
                    var pos = new BlockPos(x, y + dy, z);
                    var state = level.getBlockState(pos);
                    if (state.is(HSBlocks.YUNOHANA_CLUSTER.get())) {
                        clusters++;
                    }
                    if (state.is(HSBlocks.YUNOHANA_BLOCK.get())) {
                        found++;
                    }
                    if (state.is(HSBlocks.YUNOHANA_BLOCK.get()) || state.is(HSBlocks.YUNOHANA_CLUSTER.get())) {
                        h.assertTrue(inChunk, "Nothing outside the chunk: " + pos);
                        h.assertTrue(!pool, "Nothing in the pool or its rim: " + pos);
                        if (state.is(HSBlocks.YUNOHANA_CLUSTER.get())) {
                            h.assertTrue(state.canSurvive(level, pos), "Every cluster stands on a block: " + pos);
                        }
                    }
                }
            }
        }
        h.assertTrue(found == placed, "and the count matches: " + found + " " + placed);
        h.assertTrue(clusters > 0, "with clusters standing on some of them");
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                h.assertTrue(level.getBlockState(new BlockPos(cx + dx, y, cz + dz)).isAir(), "The basin is still empty");
            }
        }
        // Clean up the platform.
        for (int x = chunk.getMinBlockX() - 2; x <= chunk.getMaxBlockX() + 2; x++) {
            for (int z = chunk.getMinBlockZ() - 2; z <= chunk.getMaxBlockZ() + 2; z++) {
                for (int up = -1; up < 8; up++) {
                    level.setBlock(new BlockPos(x, y + up, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "yunohana_sulfur", timeoutTicks = 20)
    public static void onlySulfurSpringsGetDeposits(GameTestHelper h) {
        h.assertTrue(YunohanaDeposits.sulfurSpring(BathExtrasGameTests.sulfur(h)), "A sulfur spring gets them");
        h.assertTrue(!YunohanaDeposits.sulfurSpring(BathGameTests.chloride(h, 68)), "A chloride spring does not");
        h.succeed();
    }
}
