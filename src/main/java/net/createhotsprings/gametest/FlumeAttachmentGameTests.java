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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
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

    private static boolean attach(GameTestHelper h, Player player, BlockPos source, Direction side, BlockItem item) {
        var stack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = hit(h, source, side);
        h.assertTrue(h.getBlockState(source).useItemOn(stack, h.getLevel(), player, InteractionHand.MAIN_HAND, hit)
            == net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION,
            "Holding a flume allows placement instead of changing the existing channel");
        return item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    @GameTest(template = "empty", batch = "flume_face_placement")
    public static void placementFollowsClickedOutletDownhill(GameTestHelper h) {
        // Three blocks of descent must finish above the template's stone floor at y=1.
        var start = new BlockPos(2, 5, 2);
        // The clicked side is a lateral outlet. The player is looking the other way.
        var source = facing(h, start, Direction.NORTH);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(90);
        var full = HSItems.SLOPED_FLUME.get();
        var half = HSItems.HALF_SLOPED_FLUME.get();
        var flat = HSItems.FLUME.get();

        var first = start.east().below();
        var second = first.east().below();
        var upper = second.east().below();
        var lower = upper.east();
        var end = lower.east();
        h.setBlock(first, Blocks.STONE);
        h.assertTrue(!attach(h, player, start, Direction.EAST, full) && h.getBlockState(first).is(Blocks.STONE)
            && h.getBlockState(first.above()).isAir(), "A blocked downhill placement does not fall back to another height");
        h.setBlock(first, Blocks.AIR);
        h.assertTrue(attach(h, player, start, Direction.EAST, full), "Full slope attaches one block below the clicked side");
        h.assertTrue(attach(h, player, first, Direction.EAST, full), "Full slopes chain downhill");
        h.assertTrue(attach(h, player, second, Direction.EAST, half), "Upper half starts at the full slope outlet");
        h.assertTrue(!attach(h, player, upper, Direction.EAST, flat)
            && !attach(h, player, upper, Direction.EAST, full), "A half-height outlet requires a matching half-height inlet");
        h.assertTrue(attach(h, player, upper, Direction.EAST, half), "Second half continues in the same block layer");
        h.assertTrue(attach(h, player, lower, Direction.EAST, flat), "Flat trough continues from the lower half outlet");
        h.assertTrue(!attach(h, player, first, Direction.UP, half)
            && !attach(h, player, first, Direction.WEST, full)
            && !attach(h, player, first, Direction.NORTH, full), "Upward, backward and lateral slope attachments are rejected");
        for (var pos : new BlockPos[] {first, second, upper, lower, end}) {
            h.assertTrue(h.getBlockState(pos).getValue(ChannelBlock.FACING) == Direction.EAST,
                "Every placed channel faces the clicked outlet");
        }
        h.assertTrue(h.getBlockState(upper).getValue(ChannelBlock.UPPER)
            && !h.getBlockState(lower).getValue(ChannelBlock.UPPER), "Half slopes alternate upper and lower");
        h.setBlock(end.east(), Blocks.STONE);
        h.runAfterDelay(10, () -> {
            h.assertTrue(open(source, Direction.EAST), "The clicked lateral outlet opens");
            for (var pos : new BlockPos[] {first, second, upper, lower}) {
                var channel = (ChannelEntity) h.getBlockEntity(pos);
                h.assertTrue(open(channel, Direction.WEST) && open(channel, Direction.EAST),
                    "Both visual ends of each connected slope open");
            }
            var firstChannel = (ChannelEntity) h.getBlockEntity(first);
            var wrench = new ItemStack(HSItems.FLUME_WRENCH.get());
            use(h, player, first, Direction.WEST, wrench);
            h.assertTrue(!open(source, Direction.EAST) && !open(firstChannel, Direction.WEST),
                "The wrench closes both ends of the new diagonal joint");
            use(h, player, start, Direction.EAST, wrench);
            h.assertTrue(open(source, Direction.EAST) && open(firstChannel, Direction.WEST),
                "The wrench restores the new diagonal joint from either end");
            source.fill(BathGameTests.water(300, 343), 0, false);
        });
        h.runAfterDelay(80, () -> {
            var receiver = (ChannelEntity) h.getBlockEntity(end);
            h.assertTrue(receiver.amount() == 300, "The downhill chain transports water continuously");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_half_placement")
    public static void halfSlopesAlternateAcrossBlockLayers(GameTestHelper h) {
        var start = new BlockPos(3, 4, 2);
        var source = place(h, start, HSBlocks.FLUME.get().defaultBlockState());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var half = HSItems.HALF_SLOPED_FLUME.get();
        var flat = HSItems.FLUME.get();
        h.assertTrue(attach(h, player, start, Direction.WEST, flat), "A flat inlet may be extended upstream at the same height");
        h.assertTrue(h.getBlockState(start.west()).getValue(ChannelBlock.FACING) == Direction.EAST,
            "The new upstream trough feeds the original");
        h.assertTrue(!attach(h, player, start, Direction.UP, flat), "Flat troughs do not attach above another trough");

        var previous = start;
        for (int i = 0; i < 4; i++) {
            h.assertTrue(attach(h, player, previous, Direction.EAST, half), "Attach the next half slope");
            previous = start.east(i + 1).below(i / 2 + 1);
            h.assertTrue(h.getBlockState(previous).is(HSBlocks.HALF_SLOPED_FLUME.get())
                && h.getBlockState(previous).getValue(ChannelBlock.UPPER) == (i % 2 == 0),
                "Upper and lower halves alternate as the block layer descends");
        }
        h.runAfterDelay(10, () -> {
            h.assertTrue(open(source, Direction.WEST) && open(source, Direction.EAST),
                "The original channel keeps its upstream and downstream connections");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_rim_geometry", timeoutTicks = 150)
    public static void slopeRimsRejectInvalidAttachments(GameTestHelper h) {
        var start = new BlockPos(4, 3, 2);
        var source = place(h, start, HSBlocks.FLUME.get().defaultBlockState());
        var slope = start.east().below();
        var receiver = place(h, slope, HSBlocks.SLOPED_FLUME.get().defaultBlockState());
        var uphill = place(h, slope.east(), HSBlocks.SLOPED_FLUME.get().defaultBlockState());
        h.runAfterDelay(10, () -> {
            h.assertTrue(open(source, Direction.EAST) && open(receiver, Direction.WEST),
                "A matching raised inlet opens to its upstream trough");
            h.assertTrue(!open(receiver, Direction.EAST) && !open(uphill, Direction.WEST),
                "An inlet above its neighbour's outlet keeps both rails closed");
            h.setBlock(slope.above(), Blocks.STONE);
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(!open(source, Direction.EAST) && !open(receiver, Direction.WEST),
                "An obstruction closes both ends of a diagonal joint");
            h.setBlock(slope.above(), Blocks.AIR);
        });
        h.runAfterDelay(95, () -> {
            h.assertTrue(open(source, Direction.EAST) && open(receiver, Direction.WEST),
                "Removing the obstruction restores the incoming joint");
            h.succeed();
        });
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

    private static boolean open(ChannelEntity entity, Direction side) {
        return FlumePorts.open(entity.getBlockState(), FlumePorts.bit(entity.facing(), side));
    }

    @GameTest(template = "empty", batch = "flume_auto")
    public static void flumesConnectByThemselvesLikePipes(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        var center = facing(h, pos, Direction.EAST);
        var north = facing(h, pos.north(), Direction.EAST);
        var south = facing(h, pos.south(), Direction.WEST);
        var east = facing(h, pos.east(), Direction.WEST);
        var west = facing(h, pos.west(), Direction.NORTH);
        h.runAfterDelay(10, () -> {
            h.assertTrue(open(center, Direction.NORTH) && open(north, Direction.SOUTH)
                && open(center, Direction.SOUTH) && open(south, Direction.NORTH)
                && open(center, Direction.EAST) && open(east, Direction.WEST)
                && open(center, Direction.WEST) && open(west, Direction.EAST),
                "All four rails open reciprocally, including parallel, opposing and perpendicular flumes");
            h.assertTrue(ChannelBlock.outputs(center.getBlockState()) == 6,
                "The back and facing outlet connect geometrically without allowing backward flow");
            facing(h, pos.north().west(), Direction.EAST);
            h.runAfterDelay(45, () -> {
                h.assertTrue(open(center, Direction.NORTH) && open(north, Direction.SOUTH),
                    "Parallel runs with upstream neighbours still connect");
                h.setBlock(pos.north(), Blocks.AIR);
                h.assertTrue(!open(center, Direction.NORTH) && open(center, Direction.SOUTH),
                    "Removing one neighbour closes only its rail");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "flume_wrench_cross")
    public static void wrenchCutsSurviveReloadAndNewNeighbours(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        var center = facing(h, pos, Direction.EAST);
        var north = facing(h, pos.north(), Direction.EAST);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var wrench = new ItemStack(HSItems.FLUME_WRENCH.get());
        h.runAfterDelay(10, () -> {
            use(h, player, pos.north(), Direction.SOUTH, wrench);
            h.assertTrue(!open(center, Direction.NORTH) && !open(north, Direction.SOUTH),
                "Cutting from the neighbour closes both ends");
            var registries = h.getLevel().registryAccess();
            var centerTag = center.saveWithoutMetadata(registries);
            var northTag = north.saveWithoutMetadata(registries);
            var restored = new ChannelEntity(center.getBlockPos(), center.getBlockState());
            restored.loadWithComponents(centerTag, registries);
            h.assertTrue(restored.isDisconnected(Direction.NORTH)
                && !restored.isDisconnected(Direction.SOUTH), "Only the selected cut is saved");
            center.loadWithComponents(centerTag, registries);
            north.loadWithComponents(northTag, registries);
            facing(h, pos.east(), Direction.NORTH);
            facing(h, pos.south(), Direction.SOUTH);
            facing(h, pos.west(), Direction.WEST);
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(!open(center, Direction.NORTH) && !open(north, Direction.SOUTH)
                && open(center, Direction.EAST) && open(center, Direction.SOUTH) && open(center, Direction.WEST),
                "New neighbours connect automatically while a saved cut persists");
            use(h, player, pos, Direction.SOUTH, wrench);
            use(h, player, pos, Direction.NORTH, wrench);
            h.assertTrue(open(center, Direction.NORTH) && open(north, Direction.SOUTH)
                && !open(center, Direction.SOUTH) && open(center, Direction.EAST) && open(center, Direction.WEST),
                "Reconnecting from the opposite end leaves other cuts intact");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_wrench_branch")
    public static void wrenchClosesOnlySelectedBranch(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        place(h, pos.west(), HSBlocks.FLUME.get().defaultBlockState());
        var fork = place(h, pos, HSBlocks.FLUME.get().defaultBlockState());
        var north = facing(h, pos.north(), Direction.NORTH);
        var south = facing(h, pos.south(), Direction.SOUTH);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        use(h, player, pos, Direction.NORTH, new ItemStack(HSItems.FLUME_WRENCH.get()));
        fork.fill(BathGameTests.water(400, 340), 0, false);
        h.runAfterDelay(40, () -> {
            h.assertTrue(north.amount() == 0 && south.amount() == 400, "Only the selected branch closes " + north.amount() + "/" + south.amount() + " " + fork.getBlockState());
            h.assertTrue(!open(north, Direction.SOUTH), "Receiving side closes as well");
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
            h.assertTrue(source.covered() && !receiver.covered(), "A fall knocks the lid off the trough it lands in, and no other");
            // The lid is thrown off in a random direction and may roll down from the trough.
            h.assertItemEntityCountIs(HSItems.FLUME_LID.get(), bottom, 5, 1);
            source.fill(BathGameTests.water(100, 343), 0, false);
            h.runAfterDelay(8, () -> {
                var player = h.makeMockPlayer(GameType.SURVIVAL);
                var lid = new ItemStack(HSItems.FLUME_LID.get());
                player.setItemInHand(InteractionHand.MAIN_HAND, lid);
                var at = h.absolutePos(bottom);
                lid.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(at.getCenter(), Direction.UP, at, false)));
                h.assertTrue(!receiver.covered() && lid.getCount() == 1, "No lid goes on under a fall");
                h.succeed();
            });
        });
    }
}
