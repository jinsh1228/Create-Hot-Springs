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

    @GameTest(template = "empty", batch = "shortcut_noise")
    public static void hoistedSmoothNoiseMatchesReferenceSeedHashBitForBit(GameTestHelper h) {
        double[] coords = {-1024.75, -17.3, -1.0, -0.001, 0.0, 0.37, 15.875, 339.625, 4096.125};
        for (double x : coords) {
            for (double y : coords) {
                for (double z : coords) {
                    int ix = net.minecraft.util.Mth.floor(x);
                    int iy = net.minecraft.util.Mth.floor(y);
                    int iz = net.minecraft.util.Mth.floor(z);
                    double fx = net.minecraft.util.Mth.smoothstep(x - ix);
                    double fy = net.minecraft.util.Mth.smoothstep(y - iy);
                    double fz = net.minecraft.util.Mth.smoothstep(z - iz);
                    double expected = net.minecraft.util.Mth.lerp3(fx, fy, fz,
                        refHash(ix, iy, iz), refHash(ix + 1, iy, iz), refHash(ix, iy + 1, iz), refHash(ix + 1, iy + 1, iz),
                        refHash(ix, iy, iz + 1), refHash(ix + 1, iy, iz + 1), refHash(ix, iy + 1, iz + 1), refHash(ix + 1, iy + 1, iz + 1));
                    double actual = net.createhotsprings.flow.ChannelEffects.smoothNoise(x, y, z);
                    h.assertTrue(Double.doubleToLongBits(expected) == Double.doubleToLongBits(actual),
                        "Noise mismatch at " + x + "," + y + "," + z + ": " + expected + " vs " + actual);
                }
            }
        }
        var level = h.getLevel();
        for (int dx = -8; dx <= 8; dx += 4) {
            for (int dz = -8; dz <= 8; dz += 4) {
                var pos = h.absolutePos(new BlockPos(8 + dx, 2, 8 + dz));
                float expected = level.getBiome(pos).value().getBaseTemperature();
                float first = net.createhotsprings.flow.ChannelEffects.climate(level, pos);
                float second = net.createhotsprings.flow.ChannelEffects.climate(level, pos);
                h.assertTrue(Float.floatToIntBits(expected) == Float.floatToIntBits(first)
                    && Float.floatToIntBits(expected) == Float.floatToIntBits(second),
                    "Cached climate matches biome temperature at " + pos);
            }
        }
        h.succeed();
    }

    private static double refHash(int x, int y, int z) {
        long s = net.minecraft.util.Mth.getSeed(x, y, z) * 0x9E3779B97F4A7C15L;
        return (s >>> 40) / (double) (1 << 24);
    }

    @GameTest(template = "empty", batch = "shortcut_room")
    public static void steamRoomDependsOnlyOnItsImmediateShell(GameTestHelper h) {
        for (int x = 0; x <= 6; x++) {
            for (int z = 0; z <= 6; z++) {
                var base = h.absolutePos(new BlockPos(x, 1, z));
                int top = Math.max(base.getY() + 22,
                    h.getLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, base.getX(), base.getZ()));
                for (int y = base.getY(); y <= top; y++) {
                    h.getLevel().setBlock(new BlockPos(base.getX(), y, base.getZ()), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 5; y++) {
                for (int z = 1; z <= 5; z++) {
                    boolean shell = x == 1 || x == 5 || y == 1 || y == 5 || z == 1 || z == 5;
                    h.setBlock(new BlockPos(x, y, z), shell ? (z == 1 && y >= 3 && y <= 4 && x >= 2 && x <= 4 ? Blocks.GLASS : Blocks.STONE_BRICKS) : Blocks.AIR);
                }
            }
        }
        var start = h.absolutePos(new BlockPos(3, 2, 3));
        var before = net.createhotsprings.bath.SteamRoom.survey(h.getLevel(), start);
        h.assertTrue(before.cells().length == 27 && before.panes().size() == 6,
            "Closed 3x3x3 room with 6 glass panes: cells=" + before.cells().length + " panes=" + before.panes().size());
        // Placing blocks outside the 1-block shell around the room air cells leaves the room survey identical.
        h.setBlock(new BlockPos(0, 3, 3), Blocks.STONE_BRICKS);
        h.setBlock(new BlockPos(6, 5, 3), Blocks.OAK_PLANKS);
        var outsideChanged = net.createhotsprings.bath.SteamRoom.survey(h.getLevel(), start);
        h.assertTrue(java.util.Arrays.equals(before.cells(), outsideChanged.cells())
            && before.panes().equals(outsideChanged.panes())
            && before.ceiling() == outsideChanged.ceiling(), "Changes outside the 1-block shell do not alter the room");
        // Opening a hole in the ceiling shell vents the room.
        h.setBlock(new BlockPos(3, 5, 3), Blocks.AIR);
        var vented = net.createhotsprings.bath.SteamRoom.survey(h.getLevel(), start);
        h.assertTrue(vented.cells().length == 0, "Opening the shell vents the room");
        h.succeed();
    }
}
