package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumePorts;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class FlumeAttachmentGameTests {
    private static ChannelEntity place(GameTestHelper h, BlockPos pos, BlockState state) {
        h.setBlock(pos, state.setValue(ChannelBlock.FACING, Direction.EAST));
        return (ChannelEntity) h.getBlockEntity(pos);
    }

    private static BlockHitResult hit(GameTestHelper h, BlockPos pos, Direction side) {
        var absolute = h.absolutePos(pos);
        return new BlockHitResult(Vec3.atCenterOf(absolute), side, absolute, false);
    }

    private static void use(GameTestHelper h, Player player, BlockPos pos, Direction side, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        h.getBlockState(pos).useItemOn(stack, h.getLevel(), player, InteractionHand.MAIN_HAND, hit(h, pos, side));
    }

    @GameTest(template = "empty", batch = "flume_wrench")
    public static void wrenchDisconnectsBothEndsOfASlope(GameTestHelper h) {
        var top = new BlockPos(3, 3, 2);
        var slope = top.east().below();
        var source = place(h, top, HSBlocks.FLUME.get().defaultBlockState());
        var receiver = place(h, slope, HSBlocks.SLOPED_FLUME.get().defaultBlockState());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var wrench = new ItemStack(HSItems.FLUME_WRENCH.get());
        h.runAfterDelay(10, () -> {
            h.assertTrue(FlumePorts.open(source.getBlockState(), 1) && FlumePorts.open(receiver.getBlockState(), 8),
                "Slope joint opens automatically");
            use(h, player, slope, Direction.WEST, wrench);
            h.assertTrue(!FlumePorts.open(source.getBlockState(), 1) && !FlumePorts.open(receiver.getBlockState(), 8),
                "Closing the inlet also closes the upstream outlet");
            source.fill(BathGameTests.water(300, 343), 0, false);
            var restored = new ChannelEntity(receiver.getBlockPos(), receiver.getBlockState());
            restored.loadWithComponents(receiver.saveWithoutMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess());
            h.assertTrue(restored.isDisconnected(Direction.WEST), "Disconnected edge is saved");
            use(h, player, top, Direction.EAST, new ItemStack(HSItems.FLUME_PADDLE.get()));
        });
        h.runAfterDelay(25, () -> {
            h.assertTrue(source.amount() == 300 && receiver.amount() == 0, "Paddle and automatic updates respect the closure");
            use(h, player, top, Direction.EAST, wrench);
            h.assertTrue(FlumePorts.open(source.getBlockState(), 1) && FlumePorts.open(receiver.getBlockState(), 8),
                "Either end can reconnect the joint");
        });
        h.runAfterDelay(45, () -> {
            h.assertTrue(source.amount() == 0 && receiver.amount() == 300, "Reconnected slope transports water");
            h.succeed();
        });
    }

    private static ChannelEntity facing(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, facing));
        return (ChannelEntity) h.getBlockEntity(pos);
    }

    @GameTest(template = "empty", batch = "flume_auto")
    public static void flumesConnectByThemselvesLikePipes(GameTestHelper h) {
        // Two lines side by side running east, and a flume to the north of the first line's middle that points away from it.
        for (int x = 3; x <= 6; x++) {
            facing(h, new BlockPos(x, 2, 4), Direction.EAST);
            facing(h, new BlockPos(x, 2, 5), Direction.EAST);
        }
        var middle = new BlockPos(5, 2, 4);
        facing(h, middle.north(), Direction.NORTH);
        var alongside = new BlockPos(5, 2, 5);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        h.runAfterDelay(10, () -> {
            var line = h.getBlockState(middle);
            h.assertTrue(ChannelBlock.outputs(line) == 3 && FlumePorts.open(line, 1) && FlumePorts.open(line, 2),
                "A flume in a line opens to the next one and to a branch pointing away: " + line);
            h.assertTrue(FlumePorts.open(h.getBlockState(middle.north()), 8), "and the branch is fed at its back");
            var beside = h.getBlockState(alongside);
            h.assertTrue(ChannelBlock.outputs(beside) == 1 && !FlumePorts.open(beside, 2) && !FlumePorts.open(h.getBlockState(middle), 4),
                "Two lines running side by side do not feed each other: " + beside);
            use(h, player, middle, Direction.NORTH, new ItemStack(HSItems.FLUME_WRENCH.get()));
            line = h.getBlockState(middle);
            h.assertTrue(ChannelBlock.outputs(line) == 1 && !FlumePorts.open(h.getBlockState(middle.north()), 8),
                "The wrench cuts the connection that was not wanted: " + line);
            use(h, player, middle, Direction.NORTH, new ItemStack(HSItems.FLUME_WRENCH.get()));
            h.assertTrue(ChannelBlock.outputs(h.getBlockState(middle)) == 3, "and joins it again");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_wrench_branch")
    public static void wrenchClosesOnlySelectedBranch(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        place(h, pos.west(), HSBlocks.FLUME.get().defaultBlockState());
        var fork = place(h, pos, HSBlocks.FLUME.get().defaultBlockState());
        var north = place(h, pos.north(), HSBlocks.FLUME.get().defaultBlockState());
        var south = place(h, pos.south(), HSBlocks.FLUME.get().defaultBlockState());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        use(h, player, pos, Direction.NORTH, new ItemStack(HSItems.FLUME_WRENCH.get()));
        fork.fill(BathGameTests.water(400, 340), 0, false);
        h.runAfterDelay(40, () -> {
            h.assertTrue(north.amount() == 0 && south.amount() == 400, "Only the selected branch closes " + north.amount() + "/" + south.amount() + " " + fork.getBlockState());
            h.assertTrue(!FlumePorts.open(north.getBlockState(), 4), "Receiving side closes as well");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_lid")
    public static void lidsAttachRefundAndInsulateSlopes(GameTestHelper h) {
        var top = new BlockPos(3, 4, 2);
        var slope = top.east().below();
        var end = slope.east();
        var source = place(h, top, HSBlocks.FLUME.get().defaultBlockState());
        var middle = place(h, slope, HSBlocks.SLOPED_FLUME.get().defaultBlockState());
        var receiver = place(h, end, HSBlocks.FLUME.get().defaultBlockState());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var lids = new ItemStack(HSItems.FLUME_LID.get(), 3);
        use(h, player, top, Direction.UP, lids);
        use(h, player, top, Direction.UP, lids);
        use(h, player, slope, Direction.UP, lids);
        use(h, player, end, Direction.UP, lids);
        h.assertTrue(lids.isEmpty() && source.covered() && middle.covered() && receiver.covered(), "One lid per flume");
        var copy = new ChannelEntity(middle.getBlockPos(), middle.getBlockState());
        copy.loadWithComponents(middle.getUpdateTag(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(copy.covered(), "Cover survives serialization and client update");
        source.fill(BathGameTests.water(400, 343), 0, false);
        h.runAfterDelay(50, () -> {
            h.assertTrue(receiver.amount() == 400 && Math.abs(receiver.kelvin() - 343) < .06,
                "Covered flat and sloped reaches do not cool water");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setShiftKeyDown(true);
            h.getBlockState(end).useWithoutItem(h.getLevel(), player, hit(h, end, Direction.UP));
            h.assertTrue(!receiver.covered() && player.getInventory().contains(new ItemStack(HSItems.FLUME_LID.get())),
                "Sneaking with empty hand returns the lid");
            h.destroyBlock(slope);
            h.assertItemEntityCountIs(HSItems.FLUME_LID.get(), slope, 2, 1);
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_lid_snow")
    public static void coveredIdleWaterDoesNotMeltSnow(GameTestHelper h) {
        var pos = new BlockPos(4, 2, 2);
        var source = place(h, pos, HSBlocks.FLUME.get().defaultBlockState());
        var snow = pos.north();
        h.setBlock(snow, Blocks.SNOW_BLOCK);
        source.setCovered(true);
        source.fill(BathGameTests.water(400, 350), 0, false);
        h.runAfterDelay(45, () -> {
            h.assertTrue(h.getBlockState(snow).is(Blocks.SNOW_BLOCK) && Math.abs(source.kelvin() - 350) < .06,
                "Covered standing water keeps its heat and does not melt snow");
            source.setCovered(false);
        });
        h.runAfterDelay(90, () -> {
            h.assertTrue(!h.getBlockState(snow).is(Blocks.SNOW_BLOCK), "Uncovering restores snowmelt");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_lid_fall")
    public static void coveredWaterStillCoolsInFreefall(GameTestHelper h) {
        var top = new BlockPos(3, 4, 2);
        var bottom = top.east().below(2);
        var source = place(h, top, HSBlocks.FLUME.get().defaultBlockState());
        var receiver = place(h, bottom, HSBlocks.FLUME.get().defaultBlockState());
        source.togglePort(Direction.EAST);
        source.setCovered(true);
        receiver.setCovered(true);
        source.fill(BathGameTests.water(100, 343), 0, false);
        h.runAfterDelay(30, () -> {
            h.assertTrue(receiver.amount() == 100 && receiver.kelvin() < 342, "Airborne water still cools");
            h.succeed();
        });
    }
}
