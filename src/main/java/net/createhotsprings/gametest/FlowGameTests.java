package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class FlowGameTests {
    private static ChannelEntity flume(GameTestHelper h, BlockPos pos, Direction facing, int branch) {
        h.setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, facing).setValue(ChannelBlock.BRANCH, branch));
        return (ChannelEntity) h.getBlockEntity(pos);
    }

    @GameTest(template = "empty")
    public static void exposureAndDilution(GameTestHelper h) {
        double slow = ChannelEntity.cooled(353, 288, 1, 0, true);
        double fast = ChannelEntity.cooled(353, 288, 8, 0, true);
        double plunge = ChannelEntity.cooled(353, 288, 1, 9, true);
        h.assertTrue(288 < plunge && plunge < slow && slow < fast && fast < 353, "Cooling increases at low flow and over a fall");
        var part = flume(h, new BlockPos(2, 2, 2), Direction.EAST, 0);
        var hot = BathGameTests.hotSpringWater(BathGameTests.chloride(h, 75), 1000, 348.15);
        h.assertTrue(part.fill(hot, 8, false) == 0 && part.fill(hot, 0, true) == 1000 && part.amount() == 0, "Head limit and simulation");
        part.fill(hot, 0, false);
        part.fill(BathGameTests.water(1000, 298.15), 0, false);
        h.assertTrue(part.amount() == 2000 && Math.abs(part.kelvin() - 323.15) < .06, "Equal volumes mix to 50 C");
        var restored = new ChannelEntity(part.getBlockPos(), part.getBlockState());
        restored.loadWithComponents(part.saveWithoutMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(restored.amount() == 2000 && restored.kelvin() == part.kelvin(), "Save/load retains water and temperature");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "gravity_slopes")
    public static void slopesResetGradeAndChain(GameTestHelper h) {
        var start = new BlockPos(2, 4, 2);
        var top = flume(h, start, Direction.EAST, 0);
        var full = start.east().below();
        h.setBlock(full, HSBlocks.SLOPED_FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        var middle = flume(h, full.east(), Direction.EAST, 0);
        var upper = full.east(2).below();
        var half = HSBlocks.HALF_SLOPED_FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST);
        h.setBlock(upper, half);
        h.setBlock(upper.east(), half.setValue(ChannelBlock.UPPER, false));
        var lower = flume(h, upper.east(2), Direction.EAST, 0);
        h.setBlock(upper.east(3), Blocks.STONE);
        top.fill(BathGameTests.water(400, 343.15), ChannelEntity.MAX_GRADE, false);
        h.runAfterDelay(10, () -> {
            h.assertTrue(top.fall(0) == 0, "Entering a full slope is continuous, not a vertical fall");
            h.runAfterDelay(55, () -> {
                h.assertTrue(lower.amount() == 400 && lower.grade() == 0, "Both forms reset the grade and conserve water");
                h.assertTrue(top.amount() + middle.amount() == 0, "The upstream reaches have emptied");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "gravity_slopes_blocked")
    public static void slopesRejectUphillAndBackwardFlow(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 2);
        var upstream = flume(h, pos, Direction.EAST, 0);
        var full = HSBlocks.SLOPED_FLUME.get().defaultBlockState();
        h.setBlock(pos.east(), full.setValue(ChannelBlock.FACING, Direction.EAST));
        var uphill = (ChannelEntity) h.getBlockEntity(pos.east());
        var above = flume(h, pos.east(3).above(), Direction.EAST, 0);
        h.setBlock(pos.east(4), full.setValue(ChannelBlock.FACING, Direction.WEST));
        var backward = (ChannelEntity) h.getBlockEntity(pos.east(4));
        upstream.fill(BathGameTests.water(400, 343.15), 0, false);
        above.fill(BathGameTests.water(400, 343.15), 0, false);
        h.runAfterDelay(30, () -> {
            h.assertTrue(upstream.amount() == 400 && uphill.amount() == 0, "A slope inlet above the outlet rejects flow");
            h.assertTrue(above.amount() == 400 && backward.amount() == 0, "A reversed slope rejects flow");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "gravity_gate")
    public static void gateSuppliesTwoBranches(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var gate = new BlockPos(5, 2, 2);
        h.setBlock(gate, HSBlocks.SLUICE_GATE.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        var fork = flume(h, gate.east(), Direction.EAST, 4);
        var north = flume(h, gate.east().north(), Direction.NORTH, 0);
        var south = flume(h, gate.east().south(), Direction.SOUTH, 0);
        h.setBlock(gate.east().north(2), Blocks.STONE);
        h.setBlock(gate.east().south(2), Blocks.STONE);
        var bath = BathGameTests.spout(h);
        bath.refreshShape();
        bath.pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 70), 9000, 343.15), FluidAction.EXECUTE);
        h.runAfterDelay(10, () -> {
            h.assertTrue(bath.water().amount() == 9000, "Closed gate holds a full pool");
            h.setBlock(gate, h.getBlockState(gate).setValue(ChannelBlock.OPENING, 4));
            h.runAfterDelay(40, () -> {
                int out = 9000 - bath.water().amount();
                h.assertTrue(out == 160, "Open gate draws 4 mB/tick: " + out);
                h.assertTrue(north.amount() > 0 && north.amount() == south.amount(), "Branches split evenly");
                h.assertTrue(out == fork.amount() + north.amount() + south.amount(), "No duplication and no losses");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "gravity_drop")
    public static void waterfallFindsTroughAndCreatesPool(GameTestHelper h) {
        for (int x = 5; x <= 9; x++) {
            for (int z = 0; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                h.setBlock(new BlockPos(x, 1, z), x == 5 || x == 9 || z == 0 || z == 4 ? Blocks.STONE : Blocks.AIR);
            }
        }
        var top = flume(h, new BlockPos(4, 4, 2), Direction.EAST, 0);
        var lower = flume(h, new BlockPos(5, 2, 2), Direction.EAST, 0);
        top.fill(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 75), 400, 348.15), 0, false);
        h.runAfterDelay(65, () -> {
            var pool = (BathSpoutBlockEntity) h.getBlockEntity(new BlockPos(6, 1, 2));
            h.assertTrue(top.amount() + lower.amount() == 0 && pool.water().amount() == 400, "All the falling water is caught");
            h.assertTrue(pool.water().kelvin() < 344 && pool.water().mainSpring().isPresent(), "Cools and preserves minerals");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "gravity_small")
    public static void narrowTwoDeepPoolCatchesWater(GameTestHelper h) {
        var surface = new BlockPos(5, 2, 2);
        h.setBlock(surface, Blocks.AIR);
        h.setBlock(surface.below(), Blocks.AIR);
        h.setBlock(surface.below(2), Blocks.STONE);
        for (var side : Direction.Plane.HORIZONTAL) {
            h.setBlock(surface.relative(side), Blocks.STONE);
            h.setBlock(surface.below().relative(side), Blocks.STONE);
        }
        var top = flume(h, surface.above(2).west(), Direction.EAST, 0);
        top.fill(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 75), 400, 348.15), 0, false);
        h.runAfterDelay(65, () -> {
            var pool = (BathSpoutBlockEntity) h.getBlockEntity(surface);
            h.assertTrue(pool.shape().depth() == 2 && pool.water().amount() == 400, "Depth " + pool.shape().depth() + ", caught " + pool.water().amount() + ", left " + top.amount());
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "gravity_heater")
    public static void heaterRequiresIntactFirebox(GameTestHelper h) {
        var pos = new BlockPos(4, 2, 2);
        h.setBlock(pos, HSBlocks.SPRING_HEATER.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        var heater = (ChannelEntity) h.getBlockEntity(pos);
        var target = flume(h, pos.east(), Direction.EAST, 0);
        h.setBlock(pos.east(2), Blocks.STONE);
        h.assertTrue(!heater.stoke(), "Incomplete firebox refuses fuel");
        h.setBlock(pos.below(), Blocks.FURNACE);
        h.setBlock(pos.below().north(), Blocks.BRICKS);
        h.setBlock(pos.below().south(), Blocks.BRICKS);
        heater.fill(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 20), 200, 293.15), 0, false);
        h.assertTrue(heater.stoke(), "A complete firebox accepts coal");
        h.runAfterDelay(55, () -> {
            h.assertTrue(target.amount() == 200 && Math.abs(target.kelvin() - 314.15) < .05, "Stops heating at 41 C");
            h.assertTrue(heater.fuel() < 1600 && heater.fuel() > 1500, "Fuel charged only while heating");
            h.succeed();
        });
    }
}
