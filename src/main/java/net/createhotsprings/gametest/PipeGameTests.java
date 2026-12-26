package net.createhotsprings.gametest;

import static net.createhotsprings.gametest.BathGameTests.*;

import java.util.List;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.pipe.EmbeddedPipeBlock;
import net.createhotsprings.pipe.EmbeddedPipeBlockEntity;
import net.createhotsprings.pipe.EmbeddedPipes;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Create's pipes with hot spring water in them: the heat it keeps, the falls at open ends, the outlets fed from below and the filled-in pipes. */
@PrefixGameTestTemplate(false)
public class PipeGameTests {
    private static final String NS = "japanese_hot_springs";
    private static final BlockPos SOURCE = new BlockPos(1, 3, 2);

    private static BlockState pipe(Direction... sides) {
        var state = AllBlocks.FLUID_PIPE.getDefaultState();
        for (var side : Direction.values()) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), List.of(sides).contains(side));
        }
        return state;
    }

    /** A tank and a running pump that pushes its water east out of (2, y, z). */
    private static void pump(GameTestHelper h, BlockPos tank, FluidStack water) {
        var pump = tank.east();
        h.setBlock(tank, AllBlocks.FLUID_TANK.get());
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        h.setBlock(pump.south(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        h.setBlock(pump.south().west(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        h.runAfterDelay(4, () -> {
            tank(h, tank).fill(water, FluidAction.EXECUTE);
            ((CreativeMotorBlockEntity) h.getBlockEntity(pump.south().west())).generatedSpeed.setValue(128);
        });
    }

    private static net.neoforged.neoforge.fluids.capability.templates.FluidTank tank(GameTestHelper h, BlockPos pos) {
        return ((FluidTankBlockEntity) h.getBlockEntity(pos)).getTankInventory();
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes", timeoutTicks = 400)
    public static void waterKeepsItsHeatInAPipe(GameTestHelper h) {
        var spring = chloride(h, 90);
        for (int x = 3; x <= 12; x++) {
            h.setBlock(new BlockPos(x, 3, 2), pipe(Direction.EAST, Direction.WEST));
        }
        var end = new BlockPos(13, 3, 2);
        h.setBlock(end, AllBlocks.FLUID_TANK.get());
        pump(h, SOURCE, hotSpringWater(spring, 4000, 363.15));
        h.succeedWhen(() -> {
            var arrived = tank(h, end).getFluid();
            h.assertTrue(arrived.getAmount() == 4000, "All of the water arrives: " + arrived.getAmount());
            h.assertTrue(WaterTemperature.kelvin(arrived) == 363.15, "as hot as it left, to the last digit: " + WaterTemperature.kelvin(arrived));
            h.assertTrue(spring.equals(arrived.get(HSComponents.SPRING.get())), "with its minerals");
        });
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes", timeoutTicks = 400)
    public static void hotSpringWaterFallsFromAnOpenEnd(GameTestHelper h) {
        for (int x = 3; x <= 5; x++) {
            h.setBlock(new BlockPos(x, 4, 2), pipe(Direction.EAST, Direction.WEST));
        }
        var trough = trough(h, new BlockPos(6, 2, 2));
        pump(h, SOURCE.above(), hotSpringWater(chloride(h, 90), 400, 363.15));
        h.succeedWhen(() -> {
            h.assertTrue(trough.amount() == 400, "Every drop falls into the flume below: " + trough.amount());
            h.assertTrue(trough.kelvin() < 363.15 && trough.kelvin() > 355, "It cools only by the fall: " + trough.kelvin());
            h.assertBlockPresent(Blocks.AIR, new BlockPos(6, 4, 2));
        });
    }

    /** A flume with nowhere to run on to: it mixes what falls into it and holds it. */
    private static ChannelEntity trough(GameTestHelper h, BlockPos pos) {
        h.setBlock(pos.east(), Blocks.STONE);
        h.setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        return (ChannelEntity) h.getBlockEntity(pos);
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes", timeoutTicks = 400)
    public static void anUprightEndPoursDownAndABlockedFallHoldsThePipeBack(GameTestHelper h) {
        // A bare pipe straightens itself when nothing is below it, a framed one keeps its bend.
        var bend = new BlockPos(3, 4, 2);
        h.setBlock(bend, EmbeddedPipes.BLOCK.get().defaultBlockState().setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.DOWN), true)
            .setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.WEST), true));
        var trough = trough(h, new BlockPos(3, 2, 2));
        var blocked = new BlockPos(8, 2, 2);
        h.setBlock(blocked, AllBlocks.FLUID_TANK.get());
        pump(h, SOURCE.above(), hotSpringWater(chloride(h, 60), 1500, 333.15));
        h.runAfterDelay(5, () -> {
            // Create's tanks do not mix waters of different heat, so this one takes nothing.
            tank(h, blocked).fill(hotSpringWater(chloride(h, 60), 100, 300), FluidAction.EXECUTE);
            h.setBlock(blocked.above(2), EmbeddedPipes.BLOCK.get().defaultBlockState()
                .setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.DOWN), true)
                .setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.WEST), true));
        });
        h.runAfterDelay(10, () -> {
            var stream = ((net.createhotsprings.flow.PipeStream.Holder) end(h, blocked.above(2), Direction.DOWN)).hotSprings$stream();
            int taken = stream.fill(hotSpringWater(chloride(h, 60), 5000, 333.15), false);
            h.assertTrue(taken == net.createhotsprings.flow.PipeStream.CAPACITY, "An end holds 640 mB: " + taken);
        });
        h.runAfterDelay(200, () -> {
            h.assertTrue(trough.amount() == 1500, "It all falls straight down: " + trough.amount());
            var stream = ((net.createhotsprings.flow.PipeStream.Holder) end(h, blocked.above(2), Direction.DOWN)).hotSprings$stream();
            h.assertTrue(stream.amount() == net.createhotsprings.flow.PipeStream.CAPACITY && tank(h, blocked).getFluidAmount() == 100,
                "Water that cannot fall waits in the pipe: " + stream.amount());
            h.succeed();
        });
    }

    private static com.simibubi.create.content.fluids.FlowSource end(GameTestHelper h, BlockPos pos, Direction side) {
        var pipe = com.simibubi.create.content.fluids.FluidPropagator.getPipe(h.getLevel(), h.absolutePos(pos));
        var connection = pipe.getConnection(side);
        connection.manageSource(h.getLevel(), h.absolutePos(pos), h.getBlockEntity(pos));
        return ((net.createhotsprings.mixin.create.PipeConnectionAccessor) connection).hotSprings$source().orElseThrow();
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes", timeoutTicks = 400)
    public static void aPipeThroughTheRimFillsTheBath(GameTestHelper h) {
        buildBath(h);
        h.setBlock(new BlockPos(3, 3, 0), pipe(Direction.SOUTH, Direction.NORTH));
        h.runAfterDelay(5, () -> {
            var stream = ((net.createhotsprings.flow.PipeStream.Holder) end(h, new BlockPos(3, 3, 0), Direction.SOUTH)).hotSprings$stream();
            h.assertTrue(stream.fill(hotSpringWater(chloride(h, 60), 600, 333.15), false) == 600, "It takes 600 mB");
        });
        h.runAfterDelay(30, () -> {
            var bath = spout(h);
            h.assertTrue(bath.water().amount() == 600, "The water falls into the bath: " + bath.water().amount());
            h.assertTrue(bath.water().mainSpring().isPresent(), "as the spring's water");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes", timeoutTicks = 400)
    public static void plainWaterKeepsCreatesOwnBehaviour(GameTestHelper h) {
        h.setBlock(new BlockPos(3, 3, 2), pipe(Direction.EAST, Direction.WEST));
        pump(h, SOURCE, new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 2000));
        h.succeedWhen(() -> h.assertBlockPresent(Blocks.WATER, new BlockPos(4, 3, 2)));
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes", timeoutTicks = 200)
    public static void theOutletsTakeAPipeFromBelow(GameTestHelper h) {
        int i = 0;
        for (var block : HSBlocks.OUTLET_BLOCKS.values()) {
            var pos = new BlockPos(1 + i % 7 * 2, 3, 1 + i / 7 * 2);
            h.setBlock(pos.below(), pipe(Direction.DOWN, Direction.UP));
            h.setBlock(pos, block.get().defaultBlockState().setValue(NozzleBlock.FACING, Direction.SOUTH));
            var fluid = Capabilities.FluidHandler.BLOCK;
            var at = h.absolutePos(pos);
            h.assertTrue(h.getLevel().getCapability(fluid, at, Direction.DOWN) != null, block.getId() + " takes water from below");
            h.assertTrue(h.getLevel().getCapability(fluid, at, Direction.NORTH) != null, block.getId() + " takes water from behind");
            h.assertTrue(h.getLevel().getCapability(fluid, at, Direction.UP) == null && h.getLevel().getCapability(fluid, at, Direction.SOUTH) == null,
                "but not from above or in front");
            i++;
        }
        var spout = new BlockPos(15, 3, 2);
        h.setBlock(spout, HSBlocks.SHOWER_SPOUT.get());
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(spout), Direction.DOWN) == null, "A shower spout keeps to its back");
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes", timeoutTicks = 400)
    public static void aPumpFeedsTheRockOutletFromBelow(GameTestHelper h) {
        var outlet = new BlockPos(3, 4, 2);
        h.setBlock(new BlockPos(3, 3, 2), pipe(Direction.WEST, Direction.UP));
        h.setBlock(outlet, HSBlocks.ROCK_OUTLET.get().defaultBlockState().setValue(NozzleBlock.FACING, Direction.EAST));
        var trough = trough(h, new BlockPos(4, 2, 2));
        pump(h, SOURCE, hotSpringWater(chloride(h, 60), 1500, 333.15));
        h.succeedWhen(() -> {
            h.assertTrue(((NozzleEntity) h.getBlockEntity(outlet)).amount() == 0, "The rock runs dry in the end");
            h.assertTrue(trough.amount() == 1500, "All of it lands below: " + trough.amount());
        });
    }

    private static void use(GameTestHelper h, Player player, ItemStack stack, BlockPos pos, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var at = h.absolutePos(pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(at).relative(face, .5), face, at, false);
        var state = h.getLevel().getBlockState(at);
        if (!state.useItemOn(stack, h.getLevel(), player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
            stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        }
    }

    private static List<Item> drops(GameTestHelper h, BlockPos pos) {
        var at = h.absolutePos(pos);
        return Block.getDrops(h.getLevel().getBlockState(at), h.getLevel(), at, h.getLevel().getBlockEntity(at)).stream().map(ItemStack::getItem).toList();
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes", timeoutTicks = 400)
    public static void aPipeIsFilledInAndTheWaterRunsOn(GameTestHelper h) {
        for (int x = 3; x <= 6; x++) {
            h.setBlock(new BlockPos(x, 3, 2), pipe(Direction.EAST, Direction.WEST));
        }
        var end = new BlockPos(7, 3, 2);
        h.setBlock(end, AllBlocks.FLUID_TANK.get());
        pump(h, SOURCE, hotSpringWater(chloride(h, 60), 4000, 333.15));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pos = new BlockPos(4, 3, 2);
        h.runAfterDelay(20, () -> {
            int before = tank(h, end).getFluidAmount();
            h.assertTrue(before > 0 && before < 4000, "Water is on its way: " + before);
            var frames = new ItemStack(EmbeddedPipes.FRAME.get(), 2);
            use(h, player, frames, pos, Direction.UP);
            h.assertTrue(frames.getCount() == 1, "One frame is used");
            var state = h.getBlockState(pos);
            h.assertTrue(state.getBlock() instanceof EmbeddedPipeBlock && state.getValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.EAST))
                && state.getValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.WEST))
                && !state.getValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.UP)), "The framed pipe joins the same sides: " + state);
            h.assertTrue(drops(h, pos).equals(List.of(AllBlocks.FLUID_PIPE.asItem(), EmbeddedPipes.FRAME.get())), "It drops the pipe and the frame");
            for (var refused : List.of(Items.CHEST, Items.STONE_SLAB, Items.TORCH, Items.STICK)) {
                var stack = new ItemStack(refused, 1);
                use(h, player, stack, pos, Direction.UP);
                h.assertTrue(h.getBlockState(pos).getValue(EmbeddedPipeBlock.FILL) == EmbeddedPipeBlock.Fill.FRAME, refused + " does not fill the frame");
                h.setBlock(pos.above(), Blocks.AIR);
            }
            var boulder = net.createhotsprings.registry.HSDecor.get("bath_boulder");
            use(h, player, new ItemStack(boulder), pos, Direction.UP);
            h.assertTrue(((EmbeddedPipeBlockEntity) h.getBlockEntity(pos)).material().is(boulder), "The boulder of an open-air bath fills it too");
            ((EmbeddedPipeBlockEntity) h.getBlockEntity(pos)).empty();
            var logs = new ItemStack(Items.OAK_LOG, 3);
            use(h, player, logs, pos, Direction.NORTH);
            var filled = (EmbeddedPipeBlockEntity) h.getBlockEntity(pos);
            h.assertTrue(logs.getCount() == 2 && h.getBlockState(pos).getValue(EmbeddedPipeBlock.FILL) == EmbeddedPipeBlock.Fill.SOLID, "A log fills it");
            h.assertTrue(filled.material().getValue(BlockStateProperties.AXIS) == Direction.Axis.Z, "and lies the way it was put in: " + filled.material());
            h.assertTrue(drops(h, pos).equals(List.of(AllBlocks.FLUID_PIPE.asItem(), EmbeddedPipes.FRAME.get(), Items.OAK_LOG)), "All three come back");
            var saved = filled.saveWithFullMetadata(h.getLevel().registryAccess());
            var loaded = (EmbeddedPipeBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(h.absolutePos(pos), h.getBlockState(pos), saved,
                h.getLevel().registryAccess());
            h.assertTrue(loaded.material() == filled.material() && loaded.item().is(Items.OAK_LOG), "The block in the frame is saved");
        });
        h.runAfterDelay(200, () -> {
            var arrived = tank(h, end).getFluid();
            h.assertTrue(arrived.getAmount() == 4000 && WaterTemperature.kelvin(arrived) == 333.15, "The water runs on through it, as hot: " + arrived);
            h.succeed();
        });
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes")
    public static void aWrenchTakesTheBlockAndThenTheFrameOff(GameTestHelper h) {
        var pos = new BlockPos(4, 3, 2);
        h.setBlock(pos, AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        use(h, player, new ItemStack(EmbeddedPipes.FRAME.get()), pos, Direction.UP);
        use(h, player, new ItemStack(Items.GLASS), pos, Direction.UP);
        h.assertTrue(h.getBlockState(pos).getValue(EmbeddedPipeBlock.FILL) == EmbeddedPipeBlock.Fill.CLEAR, "One sees through glass: " + h.getBlockState(pos));
        h.assertTrue(!h.getBlockState(pos).isSolidRender(h.getLevel(), h.absolutePos(pos)), "and what is behind it is drawn");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var at = h.absolutePos(pos);
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        EmbeddedPipes.BLOCK.get().onWrenched(h.getBlockState(pos), context);
        h.assertTrue(h.getBlockState(pos).getValue(EmbeddedPipeBlock.FILL) == EmbeddedPipeBlock.Fill.FRAME
            && player.getInventory().countItem(Items.GLASS) == 1, "The first turn gives the glass back");
        EmbeddedPipes.BLOCK.get().onWrenched(h.getBlockState(pos), context);
        var state = h.getBlockState(pos);
        h.assertTrue(state.is(AllBlocks.FLUID_PIPE.get()) && state.getValue(PipeBlock.EAST) && state.getValue(PipeBlock.WEST), "The second leaves the pipe: " + state);
        h.assertTrue(player.getInventory().countItem(EmbeddedPipes.FRAME.get()) == 1, "and gives the frame back");
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes")
    public static void aFilledInPipeHoldsTheWaterOfABath(GameTestHelper h) {
        buildBath(h);
        var pos = new BlockPos(3, 2, 0);
        h.setBlock(pos, EmbeddedPipes.BLOCK.get().defaultBlockState().setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.SOUTH), true)
            .setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(Direction.NORTH), true));
        ((EmbeddedPipeBlockEntity) h.getBlockEntity(pos)).fill(Blocks.STONE_BRICKS.defaultBlockState(), new ItemStack(Items.STONE_BRICKS));
        h.runAfterDelay(5, () -> {
            h.assertTrue(spout(h).shape().whole(), "The pipe in the wall does not break the bath");
            var stream = ((net.createhotsprings.flow.PipeStream.Holder) end(h, pos, Direction.SOUTH)).hotSprings$stream();
            stream.fill(hotSpringWater(chloride(h, 60), 640, 333.15), false);
        });
        h.runAfterDelay(20, () -> {
            h.assertTrue(spout(h).water().amount() == 640, "and pours into it: " + spout(h).water().amount());
            h.succeed();
        });
    }

    @GameTest(templateNamespace = NS, template = "empty", batch = "pipes")
    public static void aLoadedOpenEndSyncsWhenItsFlowStops(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(4, 4, 2));
        var server = h.getLevel();
        var registries = server.registryAccess();
        var stream = new net.createhotsprings.flow.PipeStream(pos, Direction.EAST);
        h.assertTrue(stream.fill(hotSpringWater(chloride(h, 60), 80, 343.15), false) == 80, "Accepts hot spring water");
        var stopped = new boolean[1];
        for (int delay = 0; delay < net.createhotsprings.flow.PipeStream.INTERVAL; delay++) {
            h.runAfterDelay(delay + 1, () -> stream.tick(server));
        }
        h.runAfterDelay(net.createhotsprings.flow.PipeStream.INTERVAL + 2, () -> {
            h.assertTrue(stream.flow() == 80 && stream.amount() == 0,
                "Poured before saving: flow=" + stream.flow() + " amount=" + stream.amount());
            var saved = stream.save(registries);
            var restored = new net.createhotsprings.flow.PipeStream(pos, Direction.EAST);
            restored.load(saved, registries);
            h.assertTrue(restored.flow() == 80, "Loaded stream carries its previous flow: " + restored.flow());
            for (int delay = 0; delay < net.createhotsprings.flow.PipeStream.INTERVAL; delay++) {
                h.runAfterDelay(delay + 1, () -> {
                    if (restored.tick(server)) {
                        stopped[0] = true;
                    }
                });
            }
            h.runAfterDelay(net.createhotsprings.flow.PipeStream.INTERVAL + 2, () -> {
                h.assertTrue(stopped[0] && restored.flow() == 0,
                    "Loaded open end must notify clients when flow stops: told=" + stopped[0] + " flow=" + restored.flow());
                h.succeed();
            });
        });
    }
}
