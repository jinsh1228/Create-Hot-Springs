package net.createhotsprings.gametest;

import java.util.ArrayList;
import java.util.Map;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.config.HSConfig;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.Settling;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The shortcuts that spare the game work give what the full work would have given. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class ShortcutGameTests {
    @GameTest(template = "empty", batch = "shortcut_springs")
    public static void chunksRuledOutEarlyHaveNoSpringInAnyRegion(GameTestHelper h) {
        var settings = HSConfig.settings();
        int out = 0;
        int springs = 0;
        for (long seed : new long[] {12345, -7, 991827364554637281L}) {
            var noise = SpringGenerator.geothermalNoise(seed);
            for (int x = -60; x < 60; x++) {
                for (int z = -60; z < 60; z++) {
                    var chunk = new ChunkPos(x * 7, z * 11);
                    double geothermal = SpringGenerator.geothermal(noise, chunk);
                    boolean possible = SpringGenerator.possible(seed, chunk, geothermal, settings);
                    out += possible ? 0 : 1;
                    for (var region : SpringRegion.values()) {
                        if (region.surfaceWaterSprings() || region.underground()) {
                            continue;
                        }
                        boolean spring = SpringGenerator.generate(seed, Level.OVERWORLD, chunk, region, geothermal, settings).isPresent();
                        springs += spring ? 1 : 0;
                        h.assertTrue(possible || !spring, "Ruled out, but " + region + " has a spring at " + chunk);
                    }
                }
            }
        }
        h.assertTrue(springs > 1000 && out > 3 * 120 * 120 / 2, "Both cases occur, and most chunks are ruled out: " + springs + ", " + out);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "shortcut_shape")
    public static void aBathLooksAgainOnlyAtWhatChanged(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var level = h.getLevel();
        var at = h.absolutePos(BathGameTests.SPOUT);
        var first = BathShape.find(level, at, Direction.EAST);
        h.assertTrue(first.whole() && BathShape.find(level, at, Direction.EAST, first) == first, "An unchanged bath keeps its shape");
        h.setBlock(new BlockPos(4, 2, 3), Blocks.STONE_BRICKS);
        var second = BathShape.find(level, at, Direction.EAST, first);
        h.assertTrue(second != first && second.equals(BathShape.find(level, at, Direction.EAST)) && second.columns().size() == 8, "A filled corner is seen");
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 4; z++) {
                var column = h.absolutePos(new BlockPos(x, 2, z));
                h.assertTrue(second.contains(column.getX(), column.getZ()) == second.columns().contains(column), "Same columns either way: " + x + ", " + z);
            }
        }
        h.setBlock(new BlockPos(5, 2, 2), Blocks.AIR);
        h.assertTrue(!BathShape.find(level, at, Direction.EAST, second).whole(), "So is a gap in the rim");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "shortcut_packets", timeoutTicks = 400)
    public static void clientsKeepTheShapeThatUpdatesLeaveOut(GameTestHelper h) {
        BathGameTests.buildBath(h);
        var level = h.getLevel();
        var registries = level.registryAccess();
        var spring = BathGameTests.chloride(h, 41);
        h.runAfterDelay(2, () -> BathGameTests.inlet(h, Direction.WEST).fill(BathGameTests.hotSpringWater(spring, 3000, 314), IFluidHandler.FluidAction.EXECUTE));
        h.runAfterDelay(250, () -> {
            var bath = BathGameTests.spout(h);
            var client = new BathSpoutBlockEntity(bath.getBlockPos(), bath.getBlockState());
            var whole = bath.getUpdateTag(registries);
            h.assertTrue(whole.contains("shape") && !whole.contains("basin_plan"), "A chunk brings the whole bath");
            client.loadWithComponents(whole, registries);
            h.assertTrue(client.shape().equals(bath.shape()), "with its shape");
            BathGameTests.inlet(h, Direction.WEST).fill(BathGameTests.hotSpringWater(spring, 2000, 314), IFluidHandler.FluidAction.EXECUTE);
            var update = ((ClientboundBlockEntityDataPacket) bath.getUpdatePacket()).getTag();
            h.assertTrue(!update.contains("shape"), "An update to those who have it leaves it out");
            client.loadWithComponents(update, registries);
            h.assertTrue(client.shape().equals(bath.shape()) && client.water().amount() == bath.water().amount() && client.water().amount() == 5000,
                "and changes only the water");
            h.setBlock(new BlockPos(4, 2, 3), Blocks.STONE_BRICKS);
            bath.refreshShape();
            var changed = ((ClientboundBlockEntityDataPacket) bath.getUpdatePacket()).getTag();
            client.loadWithComponents(changed, registries);
            h.assertTrue(client.shape().equals(bath.shape()) && client.shape().columns().size() == 8, "A new shape is sent");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "shortcut_settling")
    public static void rememberedSettlingIsTheSameSettling(GameTestHelper h) {
        var memory = new Settling.Memory();
        for (float sulfur : new float[] {4, 4, 4, 30, 30, 4, 0}) {
            var data = new SpringData(h.getLevel().dimension(), 0, 0, 343f, 5.5f,
                Map.of(Constituent.HYDROGEN_SULFIDE, sulfur, Constituent.SODIUM, 200f, Constituent.CHLORIDE, 310f));
            FluidStack plain = BathGameTests.hotSpringWater(data, 100, 343);
            FluidStack remembered = plain.copy();
            for (int pass = 0; pass < 3; pass++) {
                var full = Settling.pass(plain);
                plain = full.water();
                h.assertTrue(memory.pass(remembered).equals(full.left()) && plain.get(HSComponents.SPRING.get()).equals(remembered.get(HSComponents.SPRING.get())),
                    "The same sulfur settles from " + sulfur + " in pass " + pass);
            }
        }
        h.succeed();
    }

    /** A flume fed on every other batch runs steadily in the eyes of the client, and is seen to stop soon after it does. */
    @GameTest(template = "empty", batch = "shortcut_flow", timeoutTicks = 200)
    public static void aFlumeFedInTurnsRunsSteadilyAndStops(GameTestHelper h) {
        var pos = new BlockPos(3, 4, 2);
        h.setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        h.setBlock(pos.east().below(3), Blocks.STONE);
        var channel = (ChannelEntity) h.getBlockEntity(pos);
        channel.togglePort(Direction.EAST);
        var registries = h.getLevel().registryAccess();
        var flows = new ArrayList<Integer>();
        for (int tick = 0; tick < 100; tick++) {
            int now = tick;
            h.runAfterDelay(tick + 1, () -> {
                if (now % 10 == 0 && now < 60) {
                    channel.fill(BathGameTests.water(40, 330), 0, false);
                }
                if (now >= 25) {
                    var client = new ChannelEntity(channel.getBlockPos(), channel.getBlockState());
                    client.loadWithComponents(channel.getUpdateTag(registries), registries);
                    flows.add(client.flow());
                }
            });
        }
        h.runAfterDelay(110, () -> {
            h.assertTrue(flows.subList(0, 30).stream().allMatch(flow -> flow == 40), "Steady between the batches: " + flows);
            h.assertTrue(flows.subList(flows.size() - 20, flows.size()).stream().allMatch(flow -> flow == 0), "Stopped after the last: " + flows);
            h.succeed();
        });
    }

    /** A flume with standing water still tells clients when its intermittent flow stops, and clients drop the fall at once. */
    @GameTest(template = "empty", batch = "shortcut_flow_stop", timeoutTicks = 150)
    public static void aStoppedFlumeWithStandingWaterSyncsZeroFlow(GameTestHelper h) {
        var top = new BlockPos(3, 4, 2);
        var low = new BlockPos(4, 2, 2);
        h.setBlock(top, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        h.setBlock(low, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        h.setBlock(low.east(), Blocks.STONE);
        var upper = (ChannelEntity) h.getBlockEntity(top);
        upper.togglePort(Direction.EAST);
        var registries = h.getLevel().registryAccess();
        var client = new ChannelEntity(upper.getBlockPos(), upper.getBlockState());
        for (int tick = 0; tick < 40; tick += 10) {
            h.runAfterDelay(tick + 1, () -> upper.fill(BathGameTests.water(40, 330), 0, false));
        }
        h.runAfterDelay(26, () -> {
            client.loadWithComponents(upper.getUpdateTag(registries), registries);
            h.assertTrue(client.flow() == 40 && client.fall(0) == 2,
                "Client sees the active fall: flow=" + client.flow() + " fall=" + client.fall(0));
        });
        h.runAfterDelay(36, () -> {
            // Block the outlet so the upper trough keeps standing water after its intermittent flow stops.
            h.setBlock(top.east(), Blocks.STONE);
            upper.fill(BathGameTests.water(40, 330), 0, false);
        });
        h.runAfterDelay(70, () -> {
            int sentFlow;
            try {
                var field = ChannelEntity.class.getDeclaredField("sentFlow");
                field.setAccessible(true);
                sentFlow = field.getInt(upper);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            h.assertTrue(upper.amount() > 0 && sentFlow == 0,
                "Server synced zero flow despite standing water: amount=" + upper.amount() + " sentFlow=" + sentFlow);
            client.loadWithComponents(upper.getUpdateTag(registries), registries);
            h.assertTrue(client.flow() == 0 && client.fall(0) == -1,
                "Client clears the fall immediately on Flow=0: flow=" + client.flow() + " fall=" + client.fall(0));
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "shortcut_board")
    public static void aBoardFindsTheNearestBath(GameTestHelper h) {
        BathGameTests.buildBath(h);
        // A second bath, and the board between them, nearer to it.
        for (int x = 9; x <= 13; x++) {
            for (int z = 0; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.SMOOTH_STONE);
                h.setBlock(new BlockPos(x, 2, z), x == 9 || x == 13 || z == 0 || z == 4 ? Blocks.STONE_BRICKS : Blocks.AIR);
            }
        }
        var far = new BlockPos(9, 2, 2);
        h.setBlock(far, HSBlocks.BATH_SPOUT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST));
        var wall = new BlockPos(6, 3, 2);
        h.setBlock(wall, HSBlocks.NOTICE_BOARD.get());
        h.runAfterDelay(5, () -> {
            var board = (NoticeBoardBlockEntity) h.getBlockEntity(wall);
            board.look();
            h.assertTrue(board.bath().filter(h.absolutePos(far)::equals).isPresent(), "Three blocks away against five: " + board.bath());
            h.setBlock(far, Blocks.STONE_BRICKS);
            board.look();
            h.assertTrue(board.bath().filter(h.absolutePos(BathGameTests.SPOUT)::equals).isPresent(), "The other when that is gone: " + board.bath());
            h.succeed();
        });
    }
}
