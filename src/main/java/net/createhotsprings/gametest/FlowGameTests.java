package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumeFall;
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
    /** A flume; it connects itself to its neighbours (the last argument is no longer a setting and is ignored). */
    private static ChannelEntity flume(GameTestHelper h, BlockPos pos, Direction facing, int ignored) {
        h.setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, facing));
        return (ChannelEntity) h.getBlockEntity(pos);
    }

    @GameTest(template = "empty", batch = "flume_orientation")
    public static void flatFlumesTurnToFlowAwayFromTheirSource(GameTestHelper h) {
        // A run placed facing the source, then the gate that feeds it: every flume ends up facing downstream.
        for (int x = 4; x <= 7; x++) {
            flume(h, new BlockPos(x, 2, 2), Direction.WEST, 0);
        }
        h.setBlock(new BlockPos(3, 2, 2), HSBlocks.SLUICE_GATE.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        for (int x = 4; x <= 7; x++) {
            h.assertTrue(h.getBlockState(new BlockPos(x, 2, 2)).getValue(ChannelBlock.FACING) == Direction.EAST,
                "A flume turns to flow away from the gate: x=" + x);
        }
        // A flume placed last, facing the source, with its only way on behind it.
        var pos = new BlockPos(9, 2, 6);
        flume(h, pos.south(), Direction.SOUTH, 0);
        h.setBlock(pos.west(), HSBlocks.SLUICE_GATE.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        flume(h, pos, Direction.WEST, 0);
        h.assertTrue(h.getBlockState(pos).getValue(ChannelBlock.FACING) == Direction.EAST, "Fed at its front, it turns round");
        var side = new BlockPos(13, 2, 6);
        flume(h, side.north(), Direction.NORTH, 0);
        h.setBlock(side.west(), HSBlocks.SLUICE_GATE.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        flume(h, side, Direction.SOUTH, 0);
        h.assertTrue(h.getBlockState(side).getValue(ChannelBlock.FACING) == Direction.EAST,
            "A flume whose only way on is behind it turns so the water can leave");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "flume_spill")
    public static void excessWaterSpillsAtAClosedRim(GameTestHelper h) {
        var pos = new BlockPos(3, 3, 2);
        var rim = flume(h, pos, Direction.EAST, 0);
        rim.fill(BathGameTests.water(ChannelEntity.CAPACITY, 333), 0, false);
        var extra = BathGameTests.water(20, 333);
        h.assertTrue(rim.fill(extra, 0, true) == 20 && rim.spillRate() == 0, "Simulation has no spray");
        h.assertTrue(rim.fill(extra, 0, false) == 20 && rim.amount() == ChannelEntity.CAPACITY
            && rim.spillRate() == 20, "Only excess water spills over the rim");
        h.runAfterDelay(20, () -> {
            h.assertTrue(rim.spillRate() == 0 && rim.amount() == ChannelEntity.CAPACITY, "No ongoing leak");
            rim.togglePort(Direction.EAST);
            h.assertTrue(rim.fill(extra, 0, false) == 0, "An open waterfall must drain normally first");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "steam_climate")
    public static void flumeCurrentWhitensWithFlowAndSlope(GameTestHelper h) {
        float flat = FlumeFall.aeration(10, 0);
        float gentle = FlumeFall.aeration(10, .5f);
        float steep = FlumeFall.aeration(10, 1);
        h.assertTrue(0 < flat && flat < gentle && gentle < steep, "The same flow foams more on a steeper slope");
        for (float grade : new float[]{0, .5f, 1}) {
            h.assertTrue(FlumeFall.aeration(0, grade) == 0, "Standing water keeps its colour");
            h.assertTrue(FlumeFall.aeration(2, grade) < FlumeFall.aeration(10, grade)
                && FlumeFall.aeration(10, grade) < FlumeFall.aeration(20, grade)
                && FlumeFall.aeration(80, grade) < 1, "Stronger flows whiten without losing all spring colour");
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "steam_climate")
    public static void flumeFallFitsTheTrough(GameTestHelper h) {
        float middle = FlumeFall.strength(10, 3, 0);
        h.assertTrue(FlumeFall.strength(2, 1, 0) == 0 && FlumeFall.strength(80, 12, 0) == 1, "The fall stays within its two extremes");
        h.assertTrue(FlumeFall.strength(10, 1, 0) < middle && middle < FlumeFall.strength(10, 6, 0)
            && middle < FlumeFall.strength(10, 3, .5f), "Drop and slope brighten the water");
        float previous = 0;
        for (int flow = 1; flow <= 80; flow++) {
            var fall = new FlumeFall(.4f, -2.6f, 0, FlumeFall.strength(flow, 3, 0));
            h.assertTrue(flow == 1 || fall.half() >= previous && fall.half() - previous < .012f, "The sheet widens gradually");
            h.assertTrue(fall.half() < .3125f && Math.abs(fall.reach() - .5f) + .14f < .3125f, "Even a crosswise flume catches the fall");
            previous = fall.half();
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "steam_climate")
    public static void coldBiomesCondenseMoreSteam(GameTestHelper h) {
        h.assertTrue(ChannelEffects.cloudDensity(345, -.5f) == 1 && ChannelEffects.cloudDensity(345, .8f) < .4
            && ChannelEffects.cloudDensity(300, -.5f) == 0, "Only hot pools in cold air form dense clouds");
        double plain = ChannelEffects.condensation(.8f);
        double snow = ChannelEffects.condensation(0f);
        double peaks = ChannelEffects.condensation(-.7f);
        h.assertTrue(plain > 1 && snow > plain && peaks > snow, "Cold air increases visible mist");
        h.assertTrue(ChannelEffects.condensation(-3f) == peaks, "Extreme cold must remain bounded");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "closed_ports")
    public static void closedEndsHoldUntilOpened(GameTestHelper h) {
        var pos = new BlockPos(4, 4, 2);
        var ch = flume(h, pos, Direction.EAST, 0);
        h.setBlock(pos.east().below(3), Blocks.STONE);
        ch.fill(BathGameTests.water(400, 330), 0, false);
        h.runAfterDelay(15, () -> {
            h.assertTrue(ch.amount() == 400, "Closed end must hold water");
            ch.togglePort(Direction.EAST);
        });
        h.runAfterDelay(25, () -> {
            h.assertTrue(ch.amount() < 400, "Open end releases water");
            ch.togglePort(Direction.EAST);
            ch.fill(BathGameTests.water(100, 330), 0, false);
            int held = ch.amount();
            h.runAfterDelay(10, () -> {
                h.assertTrue(held > 0 && ch.amount() == held, "Reclosed end holds again");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "flume_colour")
    public static void splitFallsShowTheirOwnFlow(GameTestHelper h) {
        var pos = new BlockPos(3, 4, 2);
        var channel = flume(h, pos, Direction.EAST, 0);
        channel.togglePort(Direction.EAST);
        channel.togglePort(Direction.NORTH);
        channel.fill(BathGameTests.water(20, 330), 0, false);
        h.runAfterDelay(10, () -> {
            var registry = h.getLevel().registryAccess();
            var client = new ChannelEntity(channel.getBlockPos(), channel.getBlockState());
            client.loadWithComponents(channel.getUpdateTag(registry), registry);
            h.assertTrue(client.fall(0) > 0 && client.fall(1) > 0 && client.fallFlow(0) == 10 && client.fallFlow(1) == 10,
                "The two falls each carry half the batch between transfers");
            channel.togglePort(Direction.NORTH);
            channel.fill(BathGameTests.water(20, 330), 0, false);
            h.runAfterDelay(10, () -> {
                var tag = channel.getUpdateTag(registry);
                client.loadWithComponents(tag, registry);
                h.assertTrue(!tag.contains("FallAmounts") && client.fall(1) < 0 && client.fallFlow(0) == 10 && client.currentFlow() == 10,
                    "The single fall uses the whole batch over the two elapsed intervals");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "flume_colour")
    public static void mineralColoursSurviveAnEmptyWaterfallAndChangeOnDilution(GameTestHelper h) {
        var pos = new BlockPos(3, 4, 2);
        var channel = flume(h, pos, Direction.EAST, 0);
        h.setBlock(pos.east().below(3), Blocks.STONE);
        channel.togglePort(Direction.EAST);
        var sulfur = new SpringData(h.getLevel().dimension(), 0, 0, 343f, 7f,
            java.util.Map.of(Constituent.HYDROGEN_SULFIDE, 4f));
        var packet = BathGameTests.hotSpringWater(sulfur, 20, 343);
        channel.fill(packet, 0, false);
        int sulfurColor = BathWaterColor.of(packet);
        h.assertTrue(channel.waterColor() == sulfurColor, "Milky sulfur in the channel");
        h.runAfterDelay(10, () -> {
            var client = new ChannelEntity(channel.getBlockPos(), channel.getBlockState());
            client.loadWithComponents(channel.getUpdateTag(h.getLevel().registryAccess()), h.getLevel().registryAccess());
            h.assertTrue(channel.amount() == 0 && client.outgoingColor() == sulfurColor,
                "Last falling batch keeps its colour across the network");
            channel.fill(packet, 0, false);
            channel.fill(BathGameTests.water(180, 343), 0, false);
            h.assertTrue((channel.waterColor() >>> 24) <= 112 && channel.waterColor() != sulfurColor,
                "Dilution below the sulfur threshold changes the tint");
            var iron = new SpringData(h.getLevel().dimension(), 0, 0, 343f, 6f,
                java.util.Map.of(Constituent.FERRIC, 45f));
            var sample = new BathWaterColor.Sample();
            int rust = sample.of(BathGameTests.hotSpringWater(iron, 80, 343));
            h.assertTrue((rust >> 16 & 255) > (rust >> 8 & 255) && (rust >> 8 & 255) > (rust & 255),
                "Oxidised iron is brown at the same temperature");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_side")
    public static void aForkSplitsTheFlowByItselfAndTransportsWater(GameTestHelper h) {
        var pos = new BlockPos(4, 2, 2);
        flume(h, pos.west(), Direction.EAST, 0);
        var split = flume(h, pos, Direction.EAST, 4);
        var left = flume(h, pos.north(), Direction.EAST, 0);
        var right = flume(h, pos.south(), Direction.EAST, 0);
        h.setBlock(pos.north().east(), Blocks.STONE);
        h.setBlock(pos.south().east(), Blocks.STONE);
        split.fill(BathGameTests.water(400, 330), 0, false);
        h.runAfterDelay(40, () -> {
            h.assertTrue(left.amount() == 200 && right.amount() == 200, "Side runs receive equal shares: " + left.amount() + " / " + right.amount() + " " + split.getBlockState() + " " + left.getBlockState());
            h.assertTrue(left.getBlockState().getValue(ChannelBlock.INCOMING_RIGHT)
                && right.getBlockState().getValue(ChannelBlock.INCOMING_LEFT), "Both receiving rails are open");
            h.assertTrue(ChannelBlock.outputs(split.getBlockState()) == 6, "The fork's outlets are found by itself: " + split.getBlockState());
            h.setBlock(pos, Blocks.AIR);
            h.assertTrue(!left.getBlockState().getValue(ChannelBlock.INCOMING_RIGHT)
                && !right.getBlockState().getValue(ChannelBlock.INCOMING_LEFT), "Removing the split restores the rails");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_even_branches", timeoutTicks = 400)
    public static void everyEndBranchOfAFlumeTreeGetsTheSameShare(GameTestHelper h) {
        // One run east along z = 2 with a fork at x = 1 (a branch to the north) and a second fork at x = 4 (branches north and south): four end
        // branches in all, so each takes a quarter, not the 1/2, 1/4, 1/12, 1/12 that splitting at each fork alone would give.
        var origin = new BlockPos(0, 2, 2);
        var feed = flume(h, origin, Direction.EAST, 0);
        for (int x = 1; x <= 6; x++) {
            flume(h, origin.east(x), Direction.EAST, 0);
        }
        var heads = new ChannelEntity[] {
            flume(h, origin.east(1).north(), Direction.NORTH, 0),
            flume(h, origin.east(4).north(), Direction.NORTH, 0),
            flume(h, origin.east(4).south(), Direction.SOUTH, 0),
            (ChannelEntity) h.getBlockEntity(origin.east(5))};
        flume(h, origin.east(1).north(2), Direction.NORTH, 0);
        flume(h, origin.east(4).north(2), Direction.NORTH, 0);
        flume(h, origin.east(4).south(2), Direction.SOUTH, 0);
        int[] sums = new int[4];
        for (int t = 0; t < 300; t++) {
            int when = t;
            h.runAfterDelay(when, () -> {
                if (when % 5 == 0) {
                    feed.fill(BathGameTests.water(80, 330), 0, false);
                }
                if (when >= 150) {
                    for (int i = 0; i < 4; i++) {
                        sums[i] += heads[i].flow();
                    }
                }
            });
        }
        h.runAfterDelay(320, () -> {
            int total = sums[0] + sums[1] + sums[2] + sums[3];
            h.assertTrue(total > 0, "Water runs through the whole tree");
            for (int i = 0; i < 4; i++) {
                h.assertTrue(Math.abs(sums[i] * 4 - total) <= total / 20,
                    "Branch " + i + " gets a quarter of " + total + ": " + sums[0] + " " + sums[1] + " " + sums[2] + " " + sums[3]);
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_cross_flow")
    public static void crossDistributesWaterToThreeOutlets(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        var upstream = flume(h, pos.west(), Direction.EAST, 0);
        var center = flume(h, pos, Direction.EAST, 0);
        var east = flume(h, pos.east(), Direction.EAST, 0);
        var north = flume(h, pos.north(), Direction.NORTH, 0);
        var south = flume(h, pos.south(), Direction.SOUTH, 0);
        h.runAfterDelay(10, () -> {
            h.assertTrue(ChannelBlock.outputs(center.getBlockState()) == 7, "All three downstream outlets are open");
            upstream.fill(BathGameTests.water(480, 330), 0, false);
        });
        h.runAfterDelay(80, () -> {
            h.assertTrue(upstream.amount() == 0 && center.amount() == 0
                && east.amount() > 0 && north.amount() > 0 && south.amount() > 0,
                "All three branches receive actual water");
            h.assertTrue(east.amount() + north.amount() + south.amount() == 480, "Cross conserves water");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_parallel_flow")
    public static void parallelFlumesTransferWaterWithoutAnUpstreamNeighbour(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        var source = flume(h, pos, Direction.EAST, 0);
        var branch = flume(h, pos.north(), Direction.EAST, 0);
        var end = flume(h, pos.north().east(), Direction.EAST, 0);
        h.runAfterDelay(10, () -> {
            h.assertTrue(ChannelBlock.outputs(source.getBlockState()) == 2,
                "A parallel neighbour is an outlet without an upstream flume");
            source.fill(BathGameTests.water(400, 330), 0, false);
        });
        h.runAfterDelay(80, () -> {
            h.assertTrue(end.amount() == 400 && source.amount() == 0 && branch.amount() == 0,
                "All water reaches the parallel run's downstream end without returning to the source");
            h.assertTrue(source.amount() + branch.amount() + end.amount() == 400,
                "Lateral transfers conserve water");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_adjacent_flow")
    public static void adjacentRunsWithUpstreamNeighboursTransferWater(GameTestHelper h) {
        var pos = new BlockPos(5, 2, 2);
        var upstream = flume(h, pos.west(), Direction.EAST, 0);
        var source = flume(h, pos, Direction.EAST, 0);
        var dryUpstream = flume(h, pos.north().west(), Direction.EAST, 0);
        var branch = flume(h, pos.north(), Direction.EAST, 0);
        var end = flume(h, pos.north().east(), Direction.EAST, 0);
        h.runAfterDelay(10, () -> {
            h.assertTrue((ChannelBlock.outputs(source.getBlockState()) & 2) != 0
                && (ChannelBlock.outputs(branch.getBlockState()) & 4) != 0,
                "Both parallel outlets remain connected with upstream neighbours");
            upstream.fill(BathGameTests.water(400, 330), 3, false);
        });
        h.runAfterDelay(80, () -> {
            h.assertTrue(end.amount() == 400 && end.grade() == 6,
                "Lateral flow reaches the end without consuming grade on return trips");
            h.assertTrue(upstream.amount() + source.amount() + dryUpstream.amount() + branch.amount() + end.amount() == 400,
                "Connected runs conserve all their water");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "flume_pressure")
    public static void wellheadGivesNothingByItselfAndAStrokeFeedsAnOutwardFlume(GameTestHelper h) {
        var pos = new BlockPos(4, 2, 2);
        var chunk = new net.minecraft.world.level.ChunkPos(h.absolutePos(pos));
        var spring = SurveyGameTests.spring(h.getLevel().dimension(), chunk, 68, true);
        net.createhotsprings.spring.SpringSources.get(h.getLevel()).place(chunk, java.util.Optional.of(spring));
        h.setBlock(pos.below(2), Blocks.BEDROCK);
        h.setBlock(pos.below(), Blocks.LIGHTNING_ROD);
        h.setBlock(pos, HSBlocks.WELLHEAD.get());
        var east = flume(h, pos.east(), Direction.EAST, 0);
        var south = flume(h, pos.south(), Direction.SOUTH, 0);
        var inward = flume(h, pos.north(), Direction.SOUTH, 0);
        h.setBlock(pos.east(2), Blocks.STONE);
        h.setBlock(pos.south(2), Blocks.STONE);
        h.runAfterDelay(25, () -> {
            h.assertTrue(east.amount() == 0 && south.amount() == 0, "Not even an artesian wellhead pushes water by itself");
            var well = (net.createhotsprings.well.WellheadBlockEntity) h.getBlockEntity(pos);
            int sent = well.handPump(Direction.UP);
            h.assertTrue(sent > 0 && sent <= net.createhotsprings.well.WellheadBlockEntity.STROKE, "A stroke moves up to one stroke: " + sent);
            h.assertTrue(east.amount() + south.amount() == sent, "The stroke goes into the outward flumes: " + east.amount() + " + " + south.amount());
            h.assertTrue(inward.amount() == 0, "A flume facing the well takes nothing");
            h.assertTrue(Math.max(east.kelvin(), south.kelvin()) > 330, "At the spring's temperature: " + Math.max(east.kelvin(), south.kelvin()));
            h.assertTrue(well.handPump(Direction.UP) == 0, "Strokes wait for the interval");
            h.succeed();
        });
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

    @GameTest(template = "empty", batch = "gravity_slopes", timeoutTicks = 180)
    public static void foamFadesAlongTheLevelRun(GameTestHelper h) {
        var full = new BlockPos(1, 2, 1);
        var half = new BlockPos(1, 2, 3);
        h.setBlock(full, HSBlocks.SLOPED_FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        var ramp = HSBlocks.HALF_SLOPED_FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST);
        h.setBlock(half.west(), ramp);
        h.setBlock(half, ramp.setValue(ChannelBlock.UPPER, false));
        for (var start : new BlockPos[]{full, half}) {
            for (int i = 1; i <= 4; i++) {
                var part = flume(h, start.east(i), Direction.EAST, 0);
                if (i == 4) {
                    part.togglePort(Direction.EAST);
                }
            }
        }
        ((ChannelEntity) h.getBlockEntity(full)).fill(BathGameTests.water(1600, 330), 0, false);
        ((ChannelEntity) h.getBlockEntity(half.west())).fill(BathGameTests.water(1600, 330), 0, false);
        h.runAfterDelay(75, () -> {
            var registry = h.getLevel().registryAccess();
            for (var start : new BlockPos[]{full, half}) {
                float previous = start.equals(full) ? 1 : .5f;
                for (int i = 1; i <= 4; i++) {
                    var part = (ChannelEntity) h.getBlockEntity(start.east(i));
                    var client = new ChannelEntity(part.getBlockPos(), part.getBlockState());
                    client.loadWithComponents(part.getUpdateTag(registry), registry);
                    float foam = client.residualFoam();
                    h.assertTrue(client.flow() > 0, "The level section still carries water");
                    if (i <= (start.equals(full) ? 3 : 2)) {
                        h.assertTrue(foam > 0 && foam < previous, "The slope's foam fades downstream");
                    } else {
                        h.assertTrue(foam == 0, "Only the ordinary level current remains");
                    }
                    previous = foam;
                }
            }
            h.runAfterDelay(90, () -> {
                var part = (ChannelEntity) h.getBlockEntity(full.east());
                h.assertTrue(part.flow() == 0 && part.residualFoam() == 0, "Foam disappears when the current stops");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "gravity_slopes")
    public static void fallingWaterLeavesFoamInTheReceivingFlume(GameTestHelper h) {
        int[] drops = {1, 2, 2};
        int[] amounts = {20, 20, 5};
        var runs = new ChannelEntity[3][4];
        for (int i = 0; i < runs.length; i++) {
            var pos = new BlockPos(2, 2 + drops[i], 2 * i);
            var source = flume(h, pos, Direction.EAST, 0);
            source.togglePort(Direction.EAST);
            int amount = amounts[i];
            for (int t = 0; t < 85; t += ChannelEntity.INTERVAL) {
                h.runAfterDelay(t, () -> source.fill(BathGameTests.water(amount, 330), 0, false));
            }
            for (int j = 0; j < runs[i].length; j++) {
                runs[i][j] = flume(h, pos.east(j + 1).below(drops[i]), Direction.EAST, 0);
            }
            runs[i][runs[i].length - 1].togglePort(Direction.EAST);
        }
        h.runAfterDelay(85, () -> {
            var registry = h.getLevel().registryAccess();
            float[] first = new float[runs.length];
            for (int i = 0; i < runs.length; i++) {
                float previous = 0;
                for (int j = 0; j < runs[i].length; j++) {
                    var part = runs[i][j];
                    var client = new ChannelEntity(part.getBlockPos(), part.getBlockState());
                    client.loadWithComponents(part.getUpdateTag(registry), registry);
                    float foam = client.residualFoam();
                    h.assertTrue(client.flow() > 0, "No flow at run " + i + ", section " + j + ", stored " + part.amount());
                    if (j == 0) {
                        first[i] = foam;
                    } else {
                        h.assertTrue(previous > 0 ? foam < previous : foam == 0,
                            "Foam at run " + i + ", section " + j + " went from " + previous + " to " + foam);
                    }
                    previous = foam;
                }
                h.assertTrue(previous == 0, "The current returns to its own colour");
            }
            h.assertTrue(first[0] > 0 && first[0] < first[1] && first[2] > 0 && first[2] < first[1], "Both flow and drop increase the foam");
            h.succeed();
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

    @GameTest(template = "empty", batch = "gravity_gate_small_spring")
    public static void gateLimitsFlowFromUnlimitedSmallSpring(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var vent = BathGameTests.SPOUT;
        NaturalPoolGameTests.placeSpring(h, vent, 70, 1);
        h.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState()
            .setValue(net.createhotsprings.bath.BathSpoutBlock.FACING, Direction.EAST));
        var gate = new BlockPos(5, 2, 2);
        h.setBlock(gate, HSBlocks.SLUICE_GATE.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        var trough = flume(h, gate.east(), Direction.EAST, 0);
        h.setBlock(gate.east(2), Blocks.STONE);
        h.runAfterDelay(25, () -> {
            var pool = BathGameTests.spout(h);
            h.assertTrue(pool.unlimitedVent() && pool.water().amount() == 9000, "The small natural pool is full");
            long drained = pool.ledger().drained();
            h.assertTrue(trough.amount() == 0, "The closed gate retains the water");
            h.setBlock(gate, h.getBlockState(gate).setValue(ChannelBlock.OPENING, 4));
            h.runAfterDelay(40, () -> {
                h.assertTrue(trough.amount() == 160 && pool.ledger().drained() - drained == 160,
                    "An unlimited spring still supplies at most 4 mB/tick through a fully open gate");
                h.assertTrue(pool.water().amount() == 9000, "The spring replenishes every draw immediately");
                BathGameTests.assertBalanced(h, pool);
                h.setBlock(gate, h.getBlockState(gate).setValue(ChannelBlock.OPENING, 0));
                h.runAfterDelay(20, () -> {
                    h.assertTrue(trough.amount() == 160 && pool.ledger().drained() - drained == 160,
                        "Closing the gate stops even an unlimited spring");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty", batch = "gravity_gate_natural")
    public static void gateDrawsFromWideNaturalShore(GameTestHelper h) {
        // A manually shaped lake wider than the constructed bath limit, with its vent
        // at the opposite end and an irregular, supported sand shore beside the gate.
        for (int x = -4; x <= 15; x++) {
            for (int z = 0; z <= 4; z++) {
                var cell = new BlockPos(x, 2, z);
                boolean rim = x == -4 || x == 15 || z == 0 || z == 4 || x == 14 && z == 3;
                h.setBlock(cell.below(2), Blocks.STONE);
                h.setBlock(cell.below(), x == 5 && z == 2 ? Blocks.AIR : Blocks.STONE);
                h.setBlock(cell, rim ? Blocks.STONE : Blocks.AIR);
            }
        }
        h.setBlock(new BlockPos(14, 2, 0), Blocks.SAND);
        var vent = new BlockPos(-4, 2, 2);
        h.setBlock(vent, HSBlocks.SPRING_VENT.get().defaultBlockState()
            .setValue(net.createhotsprings.bath.BathSpoutBlock.FACING, Direction.EAST));
        var gate = new BlockPos(15, 2, 2);
        h.setBlock(gate, HSBlocks.SLUICE_GATE.get().defaultBlockState()
            .setValue(ChannelBlock.FACING, Direction.EAST));
        var first = flume(h, gate.east(), Direction.WEST, 0);
        h.setBlock(gate.east(2), Blocks.STONE);
        var dryGate = new BlockPos(14, 2, 4);
        h.setBlock(dryGate, HSBlocks.SLUICE_GATE.get().defaultBlockState()
            .setValue(ChannelBlock.FACING, Direction.SOUTH).setValue(ChannelBlock.OPENING, 4));
        var dryTrough = flume(h, dryGate.south(), Direction.SOUTH, 0);
        h.setBlock(dryGate.south(2), Blocks.STONE);
        var lake = (BathSpoutBlockEntity) h.getBlockEntity(vent);
        lake.refreshShape();
        h.assertTrue(lake.shape().whole() && lake.shape().bounds().getXsize() > 16 && lake.shape().depth() == 2,
            "A wide, stepped natural lake is a single bath");
        lake.pour(BathGameTests.water(lake.shape().capacity(), 343.15), FluidAction.EXECUTE);
        long drained = lake.ledger().drained();
        h.runAfterDelay(10, () -> {
            h.assertTrue(lake.ledger().drained() == drained && dryTrough.amount() == 0,
                "Closed gate and a gate outside the surveyed footprint retain the lake");
            h.setBlock(gate, h.getBlockState(gate).setValue(ChannelBlock.OPENING, 4));
            h.assertTrue(h.getBlockState(gate.east()).getValue(ChannelBlock.FACING) == Direction.EAST && first.amount() == 0,
                "A level flume placed facing the gate has turned round to take its outlet");
            h.runAfterDelay(40, () -> {
                var trough = (ChannelEntity) h.getBlockEntity(gate.east());
                h.assertTrue(trough.amount() == 160 && lake.ledger().drained() - drained == trough.amount(),
                    "The open gate supplies an ordinary straight flume at 4 mB/tick with no loss");
                trough.toggleConnection(Direction.WEST);
                h.runAfterDelay(20, () -> {
                    h.assertTrue(trough.amount() == 160 && dryTrough.amount() == 0 && lake.ledger().drained() - drained == 160,
                        "Cutting the inlet stops the gate without draining the lake");
                    h.succeed();
                });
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
        top.togglePort(Direction.EAST); lower.togglePort(Direction.EAST);
        top.fill(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 75), 400, 348.15), 0, false);
        h.runAfterDelay(65, () -> {
            var pool = (BathSpoutBlockEntity) h.getBlockEntity(new BlockPos(6, 1, 2));
            h.assertTrue(top.amount() + lower.amount() == 0 && pool.water().amount() == 400, "All the falling water is caught");
            h.assertTrue(pool.water().kelvin() < 347 && pool.water().mainSpring().isPresent(), "Cools and preserves minerals");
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
        top.togglePort(Direction.EAST);
        top.fill(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 75), 400, 348.15), 0, false);
        h.runAfterDelay(65, () -> {
            var pool = (BathSpoutBlockEntity) h.getBlockEntity(surface);
            h.assertTrue(pool.shape().depth() == 2 && pool.water().amount() == 400, "Depth " + pool.shape().depth() + ", caught " + pool.water().amount() + ", left " + top.amount());
            h.succeed();
        });
    }
}
