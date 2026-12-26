package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The shower spout of a waterfall bath: fed by a flume's end, it lets a thin stream fall into a flume below. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class ShowerSpoutGameTests {
    private static ChannelEntity flume(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, facing));
        return (ChannelEntity) h.getBlockEntity(pos);
    }

    private static NozzleEntity spout(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, HSBlocks.SHOWER_SPOUT.get().defaultBlockState().setValue(NozzleBlock.FACING, facing));
        return (NozzleEntity) h.getBlockEntity(pos);
    }

    @GameTest(template = "empty", batch = "shower_spout", timeoutTicks = 300)
    public static void aFlumeFeedsTheSpoutAndTheStreamIsThin(GameTestHelper h) {
        var feed = flume(h, new BlockPos(2, 3, 2), Direction.EAST);
        var spout = spout(h, new BlockPos(3, 3, 2), Direction.EAST);
        var trough = flume(h, new BlockPos(4, 1, 2), Direction.EAST);
        h.setBlock(new BlockPos(5, 1, 2), Blocks.STONE);
        h.runAfterDelay(5, () -> {
            h.assertTrue(ChannelBlock.outputs(feed.getBlockState()) == 1, "The flume's end opens onto the spout: " + feed.getBlockState());
            feed.fill(BathGameTests.water(160, 330), 0, false);
        });
        int[] peak = new int[1];
        for (int tick = 10; tick < 200; tick++) {
            h.runAfterDelay(tick, () -> peak[0] = Math.max(peak[0], spout.flow()));
        }
        h.runAfterDelay(220, () -> {
            h.assertTrue(feed.amount() == 0 && spout.amount() == 0, "The flume and the spout empty: " + feed.amount() + " " + spout.amount());
            h.assertTrue(trough.amount() == 160, "All of the water reaches the flume below: " + trough.amount());
            h.assertTrue(peak[0] > 0 && peak[0] <= NozzleEntity.RATE * NozzleEntity.INTERVAL,
                "The stream is thin, at most " + NozzleEntity.RATE * NozzleEntity.INTERVAL + " mB an interval: " + peak[0]);
            h.assertTrue(trough.kelvin() < 330 && trough.kelvin() > 273, "It cools as it falls");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "shower_spout", timeoutTicks = 200)
    public static void standingUnderTheStreamGivesLongHaste(GameTestHelper h) {
        var feed = flume(h, new BlockPos(2, 3, 2), Direction.EAST);
        var spout = spout(h, new BlockPos(3, 3, 2), Direction.EAST);
        h.runAfterDelay(5, () -> feed.fill(BathGameTests.water(400, 330), 0, false));
        net.minecraft.world.entity.LivingEntity[] pigs = new net.minecraft.world.entity.LivingEntity[2];
        h.runAfterDelay(30, () -> {
            // One pig where the arc lands, standing on what it lands on; the other well away from it.
            h.assertTrue(spout.flow() > 0, "The stream runs");
            double reach = NozzleEntity.reach(spout.flow(), h.absolutePos(new BlockPos(3, 3, 2)).getY() + .22 - spout.bottom());
            double y = spout.bottom() - h.absolutePos(BlockPos.ZERO).getY();
            pigs[0] = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new net.minecraft.world.phys.Vec3(4 + reach, y, 2.5));
            pigs[1] = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new net.minecraft.world.phys.Vec3(11.5, y, 2.5));
        });
        h.runAfterDelay(80, () -> {
            var light = pigs[0].getEffect(net.createhotsprings.registry.HSMobEffects.LIGHTNESS);
            h.assertTrue(light != null && light.getDuration() > 10000 && light.getAmplifier() == 1, "Under the stream: long lightness " + light);
            h.assertTrue(!pigs[1].hasEffect(net.createhotsprings.registry.HSMobEffects.LIGHTNESS), "Away from it: none");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "shower_spout")
    public static void theSpoutTakesWaterByItsBackOnly(GameTestHelper h) {
        var pos = new BlockPos(3, 3, 2);
        spout(h, pos, Direction.EAST);
        var level = h.getLevel();
        var absolute = h.absolutePos(pos);
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, absolute, Direction.WEST) != null, "The back takes water");
        for (var side : new Direction[] {Direction.EAST, Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.DOWN}) {
            h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, absolute, side) == null, "No other side does: " + side);
        }
        var back = level.getCapability(Capabilities.FluidHandler.BLOCK, absolute, Direction.WEST);
        h.assertTrue(back.fill(BathGameTests.water(1000, 300), FluidAction.EXECUTE) == NozzleEntity.CAPACITY, "It holds " + NozzleEntity.CAPACITY + " mB");
        h.assertTrue(back.drain(10, FluidAction.EXECUTE).isEmpty(), "and cannot be drained");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "shower_spout")
    public static void theShapeTurnsWithTheSpoutAndMeetsItsBack(GameTestHelper h) {
        // The plate on the back touches the block face the spout is set against; the channel sits on the floor of the block.
        var expectedBack = new java.util.EnumMap<Direction, Direction>(Direction.class);
        expectedBack.put(Direction.NORTH, Direction.SOUTH);
        expectedBack.put(Direction.EAST, Direction.WEST);
        expectedBack.put(Direction.SOUTH, Direction.NORTH);
        expectedBack.put(Direction.WEST, Direction.EAST);
        for (var entry : expectedBack.entrySet()) {
            var bounds = NozzleBlock.shape(entry.getKey()).bounds();
            var back = entry.getValue();
            boolean touches = switch (back) {
                case SOUTH -> bounds.maxZ == 1;
                case NORTH -> bounds.minZ == 0;
                case EAST -> bounds.maxX == 1;
                default -> bounds.minX == 0;
            };
            h.assertTrue(touches, "A spout facing " + entry.getKey() + " touches its " + back + " face: " + bounds);
            h.assertTrue(bounds.minY == 0 && bounds.maxY < 1, "and sits at the floor like a flume, open above: " + bounds);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "shower_spout", timeoutTicks = 300)
    public static void theBathOutletNeedsCreateAndPoursBroadly(GameTestHelper h) {
        var pos = new BlockPos(3, 3, 2);
        h.setBlock(pos, HSBlocks.BATH_OUTLETS.get("diorite").get().defaultBlockState().setValue(NozzleBlock.FACING, Direction.EAST));
        var outlet = (NozzleEntity) h.getBlockEntity(pos);
        var back = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.WEST);
        h.assertTrue((back != null) == CreateHotSprings.hasCreate(), "Its back takes water only where Create is installed: " + back);
        if (back == null) {
            h.succeed();
            return;
        }
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.NORTH) == null, "but not its sides");
        var trough = flume(h, new BlockPos(4, 1, 2), Direction.EAST);
        h.setBlock(new BlockPos(5, 1, 2), Blocks.STONE);
        h.runAfterDelay(5, () -> h.assertTrue(back.fill(BathGameTests.water(500, 330), FluidAction.EXECUTE) == 500, "It holds 500 mB"));
        int[] peak = new int[1];
        for (int tick = 10; tick < 100; tick++) {
            h.runAfterDelay(tick, () -> peak[0] = Math.max(peak[0], outlet.flow()));
        }
        h.runAfterDelay(110, () -> {
            h.assertTrue(peak[0] > NozzleEntity.RATE * NozzleEntity.INTERVAL && peak[0] <= 16 * NozzleEntity.INTERVAL,
                "It pours more than a shower spout, at most 16 mB a tick: " + peak[0]);
            h.assertTrue(outlet.amount() == 0 && trough.amount() == 500, "All of it lands below: " + outlet.amount() + " " + trough.amount());
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "shower_spout", timeoutTicks = 300)
    public static void theCornerOutletPoursAlongTheDiagonal(GameTestHelper h) {
        var pos = new BlockPos(3, 3, 2);
        h.setBlock(pos, HSBlocks.CORNER_OUTLETS.get("granite").get().defaultBlockState().setValue(NozzleBlock.FACING, Direction.EAST));
        var outlet = (NozzleEntity) h.getBlockEntity(pos);
        h.assertTrue(outlet.mouthCell().equals(h.absolutePos(new BlockPos(4, 3, 3))), "It pours to the south-east: " + outlet.mouthCell());
        var west = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.WEST);
        var north = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.NORTH);
        boolean create = CreateHotSprings.hasCreate();
        h.assertTrue((west != null) == create && (north != null) == create, "Both faces behind it take pipes, with Create only");
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.EAST) == null
            && h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.SOUTH) == null, "but not the two in front");
        if (!create) {
            h.succeed();
            return;
        }
        var trough = flume(h, new BlockPos(4, 1, 3), Direction.EAST);
        h.setBlock(new BlockPos(5, 1, 3), Blocks.STONE);
        h.runAfterDelay(5, () -> h.assertTrue(north.fill(BathGameTests.water(500, 330), FluidAction.EXECUTE) == 500, "It takes water from the north"));
        h.runAfterDelay(120, () -> {
            h.assertTrue(outlet.amount() == 0 && trough.amount() == 500, "All of it lands diagonally below: " + outlet.amount() + " " + trough.amount());
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "shower_spout", timeoutTicks = 300)
    public static void aFlumeFeedsBothWoodenOutlets(GameTestHelper h) {
        var box = feedOutlet(h, HSBlocks.HINOKI_MASU.get(), 3);
        var log = feedOutlet(h, HSBlocks.LOG_SPOUT.get(), 10);
        h.succeedWhen(() -> {
            h.assertTrue(box.amount() == 500, "All the water comes out of the box: " + box.amount());
            h.assertTrue(log.amount() == 500, "All the water comes out of the log: " + log.amount());
        });
    }

    private static ChannelEntity feedOutlet(GameTestHelper h, NozzleBlock block, int x) {
        var feed = flume(h, new BlockPos(x - 1, 3, 2), Direction.EAST);
        var pos = new BlockPos(x, 3, 2);
        h.setBlock(pos, block.defaultBlockState().setValue(NozzleBlock.FACING, Direction.EAST));
        var outlet = (NozzleEntity) h.getBlockEntity(pos);
        h.assertTrue(outlet.fill(BathGameTests.water(600, 330), true) == 500 && outlet.amount() == 0, "The empty outlet holds 500 mB");
        var trough = flume(h, new BlockPos(x + 1, 1, 2), Direction.EAST);
        h.setBlock(new BlockPos(x + 2, 1, 2), Blocks.STONE);
        h.runAfterDelay(5, () -> feed.fill(BathGameTests.water(500, 330), 0, false));
        return trough;
    }

    @GameTest(template = "empty", batch = "shower_spout", timeoutTicks = 100)
    public static void theBoxStaysWetBetweenBatches(GameTestHelper h) {
        var pos = new BlockPos(3, 3, 2);
        h.setBlock(pos, HSBlocks.HINOKI_MASU.get().defaultBlockState().setValue(NozzleBlock.FACING, Direction.EAST));
        var box = (NozzleEntity) h.getBlockEntity(pos);
        var trough = flume(h, new BlockPos(4, 1, 2), Direction.EAST);
        h.setBlock(new BlockPos(5, 1, 2), Blocks.STONE);
        box.fill(BathGameTests.water(30, 330), false);
        h.runAfterDelay(11, () -> {
            h.assertTrue(box.flow() == 0 && box.getUpdateTag(h.getLevel().registryAccess()).getInt("Flow") == 30, "The stream stays in view between batches");
            box.fill(BathGameTests.water(30, 330), false);
        });
        h.runAfterDelay(35, () -> {
            h.assertTrue(box.getUpdateTag(h.getLevel().registryAccess()).getInt("Flow") == 0, "The stream stops when no more water arrives");
            h.assertTrue(trough.amount() == 60, "Only the two batches landed: " + trough.amount());
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "shower_spout", timeoutTicks = 300)
    public static void aFlumeFeedsTheRockOutletWithoutCreate(GameTestHelper h) {
        var feed = flume(h, new BlockPos(2, 3, 2), Direction.EAST);
        var pos = new BlockPos(3, 3, 2);
        h.setBlock(pos, HSBlocks.ROCK_OUTLET.get().defaultBlockState().setValue(NozzleBlock.FACING, Direction.EAST));
        var rock = (NozzleEntity) h.getBlockEntity(pos);
        var trough = flume(h, new BlockPos(4, 1, 2), Direction.EAST);
        h.setBlock(new BlockPos(5, 1, 2), Blocks.STONE);
        var below = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.DOWN);
        h.assertTrue((below != null) == CreateHotSprings.hasCreate(), "Only a Create pipe comes from below");
        h.runAfterDelay(5, () -> feed.fill(BathGameTests.water(300, 330), 0, false));
        h.succeedWhen(() -> {
            h.assertTrue(feed.amount() == 0 && rock.amount() == 0, "The flume and the rock empty: " + feed.amount() + " " + rock.amount());
            h.assertTrue(trough.amount() == 300, "All of the water runs out of the rock into the flume below: " + trough.amount());
        });
    }
}
