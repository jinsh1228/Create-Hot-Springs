package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.bath.MineralMix;
import net.createhotsprings.block.YunohanaBlock;
import net.createhotsprings.block.YunohanaClusterBlock;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.Settling;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.worldgen.YunohanaDeposits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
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
        int placed = YunohanaDeposits.around(level, chunk, vent, Direction.EAST, RandomSource.create(11), new MineralMix(Map.of(CloudyMineral.SULFUR, 1.0)));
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

    /** Whatever the seed makes of it, a spring leaves the kinds of yunohana that suit its types, and no others. */
    @GameTest(template = "empty", batch = "yunohana_kinds", timeoutTicks = 40)
    public static void everySpringLeavesTheKindsThatSuitIt(GameTestHelper h) {
        var all = EnumSet.noneOf(CloudyMineral.class);
        int mixed = 0;
        for (var archetype : SpringArchetype.values()) {
            for (long seed = 0; seed < 200; seed++) {
                var water = archetype.compose(new XoroshiroRandomSource(seed));
                var spring = new SpringData(Level.OVERWORLD, 0, 0, 318.15f, (float) water.ph(), water.constituents());
                var found = SpringClassification.of(spring);
                var mix = MineralMix.of(spring);
                h.assertTrue(!mix.isEmpty(), "Something settles from every " + archetype);
                for (var mineral : CloudyMineral.values()) {
                    boolean suits = mineral == CloudyMineral.SULFUR ? YunohanaDeposits.sulfurSpring(spring) : mineral.suits(found);
                    double strength = mix.strength(mineral);
                    h.assertTrue(suits ? strength >= 1 && strength <= MineralMix.STRONGEST : strength == 0, mineral + " from " + found.types() + ": " + strength);
                }
                all.addAll(mix.strengths().keySet());
                mixed += mix.strengths().size() > 1 ? 1 : 0;
            }
        }
        h.assertTrue(all.size() == CloudyMineral.values().length && mixed > 100, "Every kind is found, and mixed springs too: " + all + " " + mixed);
        var plain = new SpringData(Level.OVERWORLD, 0, 0, 288.15f, 7, Map.of());
        h.assertTrue(MineralMix.of(plain).isEmpty(), "Water that is no hot spring leaves nothing");
        h.succeed();
    }

    /** Two kinds lie in patches, each as many as its share. */
    @GameTest(template = "empty", batch = "yunohana_shares", timeoutTicks = 40)
    public static void mixedKindsLieInPatches(GameTestHelper h) {
        var mix = new MineralMix(new EnumMap<>(Map.of(CloudyMineral.IRON, 1.0, CloudyMineral.LIME, 3.0)));
        int lime = 0;
        int alike = 0;
        for (int x = 0; x < 200; x++) {
            for (int z = 0; z < 200; z++) {
                var kind = YunohanaDeposits.kind(mix, new BlockPos(x, 64, z));
                lime += kind == CloudyMineral.LIME ? 1 : 0;
                alike += kind == YunohanaDeposits.kind(mix, new BlockPos(x + 1, 70, z)) ? 1 : 0;
            }
        }
        h.assertTrue(Math.abs(lime / 40000.0 - .75) < .03, "Three quarters are lime: " + lime / 40000.0);
        // Strewn block by block, five neighbours in eight would be alike.
        h.assertTrue(alike / 40000.0 > .8, "and neighbours are mostly of one kind: " + alike / 40000.0);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "yunohana_other_kinds", timeoutTicks = 40)
    public static void everyKindGrowsAndDropsItsOwn(GameTestHelper h) {
        var level = h.getLevel();
        var abs = h.absolutePos(BLOCK);
        h.setBlock(BLOCK.east(2), Blocks.WATER);
        for (var mineral : CloudyMineral.values()) {
            for (var side : Direction.values()) {
                if (side != Direction.DOWN) {
                    h.setBlock(BLOCK.relative(side), Blocks.AIR);
                }
            }
            h.setBlock(BLOCK, HSBlocks.YUNOHANA_BLOCKS.get(mineral).get());
            var random = RandomSource.create(7);
            for (int i = 0; i < 400; i++) {
                YunohanaBlock.grow(level, abs, random);
            }
            var top = h.getBlockState(BLOCK.above());
            h.assertTrue(top.is(HSBlocks.YUNOHANA_CLUSTERS.get(mineral).get()) && top.getValue(YunohanaClusterBlock.AGE) == 3, mineral + " grows its own: " + top);
            var drops = Block.getDrops(top, level, abs, null, null, new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(drops.size() == 1 && drops.get(0).is(HSItems.yunohana(mineral)) && drops.get(0).getCount() >= 2, "and drops its own: " + drops);
            var block = Block.getDrops(h.getBlockState(BLOCK), level, abs, null, null, new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(block.size() == 1 && block.get(0).is(HSItems.YUNOHANA_BLOCKS.get(mineral).get()), "as does its block: " + block);
        }
        h.succeed();
    }

    /** Mixed water fills the boards by its shares; however much lies there the water runs on, and nothing is lost on the way to the rake or the disk. */
    @GameTest(template = "empty", batch = "yunohana_mixed_flume", timeoutTicks = 40)
    public static void aFlumeKeepsEachKindApart(GameTestHelper h) {
        var spring = new SpringData(Level.OVERWORLD, 0, 0, 368.15f, 2, Map.of(Constituent.HYDROGEN, 2f, Constituent.FERROUS, 80f,
            Constituent.HYDROGEN_SULFIDE, 10f));
        var left = Settling.pass(BathGameTests.hotSpringWater(spring, 1000, 368.15)).left();
        h.assertTrue(left.keySet().equals(EnumSet.of(CloudyMineral.SULFUR, CloudyMineral.IRON, CloudyMineral.ALUM)), "Three kinds settle: " + left);
        BathGameTests.near(h, left.get(CloudyMineral.IRON), 2 * left.get(CloudyMineral.ALUM), 1e-6, "by their strengths, 4 and 2");
        var pos = new BlockPos(1, 2, 2);
        for (int x = 0; x < 2; x++) {
            h.setBlock(pos.east(x), HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        }
        var flume = (ChannelEntity) h.getBlockEntity(pos);
        flume.settle(Map.of(CloudyMineral.IRON, 2.0, CloudyMineral.ALUM, 1.0), 100000);
        h.assertTrue(flume.yunohana(CloudyMineral.IRON) == 10 && flume.yunohana(CloudyMineral.ALUM) == 5, "The two share the room of 16: "
            + flume.yunohana(CloudyMineral.IRON) + " " + flume.yunohana(CloudyMineral.ALUM));
        flume.settle(Map.of(CloudyMineral.SULFUR, 1.0), 100000);
        h.assertTrue(flume.yunohana(CloudyMineral.SULFUR) == Settling.MAX_YUNOHANA && flume.yunohana() == 31, "and leave the sulfur its own");
        var copy = new ChannelEntity(flume.getBlockPos(), flume.getBlockState());
        copy.loadWithComponents(flume.saveWithoutMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(copy.holds(flume.deposits()), "All of it is saved");
        var water = BathGameTests.hotSpringWater(spring, 500, 368.15);
        h.assertTrue(flume.fill(water, 0, false) == 500, "The flume takes water");
        h.runAfterDelay(30, () -> {
            var next = (ChannelEntity) h.getBlockEntity(pos.east());
            h.assertTrue(next.amount() > 0 || next.flow() > 0, "and a coat of every kind at its thickest does not stop it");
            var taken = flume.takeYunohana();
            h.assertTrue(taken.size() == 3 && taken.stream().mapToInt(ItemStack::getCount).sum() == 31 && flume.yunohana() == 0, "The rake takes them all: " + taken);
            h.succeed();
        });
    }
}
