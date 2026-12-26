package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Flumes of every wood: each is a working flume of its own wood, and woods can be mixed in one run. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class FlumeWoodGameTests {
    @GameTest(template = "empty", batch = "flume_wood")
    public static void everyWoodHasWorkingFlumes(GameTestHelper h) {
        int x = 0;
        for (var wood : FlumeWood.values()) {
            var pos = new BlockPos(x++, 1, 1);
            h.setBlock(pos, HSBlocks.FLUMES.get(wood).get().defaultBlockState());
            h.setBlock(pos.south(), HSBlocks.SLOPED_FLUMES.get(wood).get().defaultBlockState());
            h.setBlock(pos.south(2), HSBlocks.HALF_SLOPED_FLUMES.get(wood).get().defaultBlockState());
            for (int row = 0; row < 3; row++) {
                var entity = h.getBlockEntity(pos.south(row));
                h.assertTrue(entity instanceof ChannelEntity, wood.woodName() + " flume has a channel entity");
                var block = (ChannelBlock) h.getBlockState(pos.south(row)).getBlock();
                h.assertTrue(block.wood() == wood, "The block knows its wood: " + wood.woodName());
            }
            h.assertTrue(HSItems.FLUMES.get(wood).get().getBlock() == HSBlocks.FLUMES.get(wood).get(), "Item places the " + wood.woodName() + " flume");
        }
        h.assertTrue(HSBlocks.FLUME.get() == HSBlocks.FLUMES.get(FlumeWood.SPRUCE).get(), "Spruce keeps the original flume");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "flume_wood")
    public static void mixedWoodsPassWaterOnAndTakeLids(GameTestHelper h) {
        var start = new BlockPos(2, 2, 2);
        var woods = new FlumeWood[] {FlumeWood.OAK, FlumeWood.DARK_OAK, FlumeWood.BAMBOO};
        for (int i = 0; i < woods.length; i++) {
            h.setBlock(start.east(i), HSBlocks.FLUMES.get(woods[i]).get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        }
        var first = (ChannelEntity) h.getBlockEntity(start);
        var last = (ChannelEntity) h.getBlockEntity(start.east(2));
        first.fill(BathGameTests.water(300, 330), 0, false);
        h.runAfterDelay(30, () -> {
            h.assertTrue(last.amount() > 0, "Water runs through flumes of three different woods");
            h.assertTrue(last.setCovered(true) && last.covered(), "A lid goes on a bamboo flume");
            h.assertTrue(last.setCovered(false) && !last.covered(), "and comes off again");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_wood")
    public static void wallLeavesTheFlumeOpen(GameTestHelper h) {
        var middle = new BlockPos(3, 2, 2);
        for (int x = -1; x <= 1; x++) {
            h.setBlock(middle.east(x), HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        }
        var channel = (ChannelEntity) h.getBlockEntity(middle);
        var at = h.absolutePos(middle);
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
        var before = level.getBlockState(at);
        channel.fill(BathGameTests.water(300, 330), 0, false);
        for (var part : new ItemStack[] {new ItemStack(HSItems.PIPE_FRAME.get()), new ItemStack(Blocks.STONE)}) {
            player.setItemInHand(InteractionHand.MAIN_HAND, part);
            level.getBlockState(at).useItemOn(part, level, player, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(part.isEmpty(), "One part used for the frame");
        }
        var framed = level.getBlockState(at);
        h.assertTrue(framed == before.setValue(ChannelBlock.FRAMED, true) && channel.lining() == Blocks.STONE.defaultBlockState(),
            "The lining leaves every port alone");
        var bore = Shapes.box(0, 2 / 16d, 3 / 16d, 1, 9 / 16d, 13 / 16d);
        h.assertTrue(!Shapes.joinIsNotEmpty(framed.getCollisionShape(level, at), bore, BooleanOp.AND), "The groove stays open end to end");
        h.assertTrue(channel.amount() == 300 && !channel.setCovered(true), "No water lost and no second cover");
        var saved = channel.saveWithoutMetadata(level.registryAccess());
        var copy = new ChannelEntity(at, framed);
        copy.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(copy.amount() == 300 && copy.lining() == Blocks.STONE.defaultBlockState(), "Water and wall reload together");
        var inlet = (ChannelEntity) h.getBlockEntity(middle.west());
        var end = (ChannelEntity) h.getBlockEntity(middle.east());
        inlet.fill(BathGameTests.water(300, 330), 0, false);
        h.runAfterDelay(40, () -> {
            h.assertTrue(end.amount() > 300 && inlet.amount() + channel.amount() + end.amount() == 600, "Both batches pass through the wall without loss");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setShiftKeyDown(true);
            level.getBlockState(at).useWithoutItem(level, player, hit);
            h.assertTrue(channel.framed() && channel.lining() == null, "The wall comes off first");
            player.getInventory().selected = 1;
            level.getBlockState(at).useWithoutItem(level, player, hit);
            h.assertTrue(player.getInventory().countItem(Blocks.STONE.asItem()) == 1 && player.getInventory().countItem(HSItems.PIPE_FRAME.get()) == 1,
                "The lining and frame come back once each");
            h.assertTrue(level.getBlockState(at) == before && level.getBlockEntity(at) == channel, "The same trough remains");
            h.succeed();
        });
    }

    @GameTest(template = "spring_basin", batch = "parallel_flumes", timeoutTicks = 120)
    public static void parallelCascadesConserveWater(GameTestHelper h) {
        // Nine independent lanes, each crossing a two-block drop into a lower trough.
        var state = HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST);
        for (int z = 1; z <= 9; z++) {
            for (int x = 1; x <= 9; x++) {
                if (x == 5) {
                    h.setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.AIR);
                    h.setBlock(new BlockPos(x, 3, z), net.minecraft.world.level.block.Blocks.AIR);
                }
                h.setBlock(new BlockPos(x, x < 5 ? 3 : 1, z), state);
            }
            h.setBlock(new BlockPos(10, 1, z), net.minecraft.world.level.block.Blocks.STONE);
        }
        for (int z = 1; z < 9; z++) {
            for (int x = 1; x <= 9; x++) {
                var part = (ChannelEntity) h.getBlockEntity(new BlockPos(x, x < 5 ? 3 : 1, z));
                h.assertTrue(part.toggleConnection(Direction.SOUTH).equals("disconnected"),
                    "Separate adjacent lanes at " + x + ", " + z);
            }
        }
        for (int z = 1; z <= 9; z++) {
            var inlet = (ChannelEntity) h.getBlockEntity(new BlockPos(1, 3, z));
            ((ChannelEntity) h.getBlockEntity(new BlockPos(4, 3, z))).togglePort(Direction.EAST);
            h.assertTrue(inlet.fill(BathGameTests.water(960, 350), 0, false) == 960, "Fill lane " + z);
        }
        h.runAfterDelay(75, () -> {
            for (int z = 1; z <= 9; z++) {
                int total = 0;
                for (int x = 1; x <= 9; x++) {
                    var part = (ChannelEntity) h.getBlockEntity(new BlockPos(x, x < 5 ? 3 : 1, z));
                    total += part.amount();
                    if (x == 9) {
                        h.assertTrue(part.amount() > 0, "Water reaches the last trough of lane " + z);
                    }
                }
                h.assertTrue(total == 960, "Water preserved in lane " + z + ": " + total);
            }
            h.succeed();
        });
    }
}
