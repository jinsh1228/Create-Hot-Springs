package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Optional;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.well.WellColumn;
import net.createhotsprings.well.WellheadBlockEntity;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A wellhead on a column of Create pipes standing on bedrock gives its chunk's spring, up to the spring's rate, and nothing once the column
 * breaks. Each test is its own batch, because it puts its own spring under the chunk it stands in.
 */
@PrefixGameTestTemplate(false)
public class WellheadGameTests {
    private static final BlockPos BEDROCK = new BlockPos(2, 1, 2);
    private static final BlockPos PIPE = new BlockPos(2, 2, 2);
    private static final BlockPos WELLHEAD = new BlockPos(2, 3, 2);

    private static SpringSource placeSpring(GameTestHelper h, boolean artesian, int yield) {
        var absolute = h.absolutePos(WELLHEAD);
        var chunk = new ChunkPos(absolute);
        var data = new SpringData(h.getLevel().dimension(), chunk.x, chunk.z, 341.15f, 8.1f,
            Map.of(Constituent.SODIUM, 2400f, Constituent.CHLORIDE, 3600f, Constituent.METASILICIC_ACID, 90f));
        var spring = new SpringSource(data, yield, artesian, SpringRegion.COAST, SpringArchetype.CHLORIDE);
        SpringSources.get(h.getLevel()).place(chunk, Optional.of(spring));
        return spring;
    }

    private static void buildWell(GameTestHelper h) {
        h.setBlock(BEDROCK, Blocks.BEDROCK);
        h.setBlock(PIPE, AllBlocks.FLUID_PIPE.get().getAxisState(Direction.Axis.Y));
        h.setBlock(WELLHEAD, HSBlocks.WELLHEAD.get());
    }

    private static IFluidHandler outlet(GameTestHelper h, Direction side) {
        var handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(WELLHEAD), side);
        h.assertTrue(handler != null || side == Direction.DOWN, "The wellhead has an outlet on " + side);
        return handler;
    }

    @GameTest(templateNamespace = CreateHotSprings.MOD_ID, template = "empty", batch = "wellhead_pump", timeoutTicks = 200)
    public static void aPumpDrawsTheSpringUpToItsRateUntilTheColumnBreaks(GameTestHelper h) {
        var spring = placeSpring(h, false, 5);
        buildWell(h);
        h.assertTrue(outlet(h, Direction.DOWN) == null, "No outlet into the column");
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                var wellhead = (WellheadBlockEntity) h.getBlockEntity(WELLHEAD);
                h.assertTrue(wellhead.column().whole(), "The column is whole: " + wellhead.column());
                h.assertTrue(wellhead.column().y() == h.absolutePos(PIPE).getY(), "Its bottom pipe stands on bedrock");
                var outlet = outlet(h, Direction.EAST);
                var simulated = outlet.drain(1000, IFluidHandler.FluidAction.SIMULATE);
                h.assertTrue(simulated.getAmount() == 10, "Twice the yield is on offer: " + simulated.getAmount());
                var water = outlet.drain(1000, IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(water.getAmount() == 10, "Drains twice the yield: " + water.getAmount());
                h.assertTrue(water.getFluid() == HSFluids.HOT_SPRING_WATER.source().get(), "Hot spring water");
                h.assertTrue(spring.data().equals(water.get(HSComponents.SPRING.get())), "Carries its spring");
                double kelvin = WaterTemperature.kelvin(water);
                h.assertTrue(Math.abs(kelvin - 341.15) < 0.11, "Rises at the source temperature: " + kelvin);
                h.assertTrue(outlet(h, Direction.NORTH).drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "Nothing more this tick, from any side");
                h.assertTrue(outlet.fill(water, IFluidHandler.FluidAction.EXECUTE) == 0, "Cannot be filled");
                var drawdown = SpringSources.get(h.getLevel()).drawdown(new ChunkPos(h.absolutePos(WELLHEAD)));
                h.assertTrue(drawdown > 0, "Pumping over the yield lowers the spring: " + drawdown);
            })
            .thenIdle(1)
            .thenExecute(() -> {
                var water = outlet(h, Direction.WEST).drain(new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), 3), IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(water.getAmount() == 3, "Next tick there is more: " + water.getAmount());
                var acid = outlet(h, Direction.WEST).drain(new FluidStack(HSFluids.ACIDIC_HOT_SPRING_WATER.source().get(), 3), IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(acid.isEmpty(), "Only its own water");
                // A pipe beside the column connects to it sideways.
                h.setBlock(PIPE.east(), AllBlocks.FLUID_PIPE.get().getAxisState(Direction.Axis.X));
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var wellhead = (WellheadBlockEntity) h.getBlockEntity(WELLHEAD);
                h.assertTrue(wellhead.column().problem() == WellColumn.Problem.BRANCHED, "A branch breaks the well: " + wellhead.column() + " " + h.getBlockState(PIPE) + " / " + h.getBlockState(PIPE.east()));
                h.assertTrue(outlet(h, Direction.EAST).drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "A broken well gives nothing");
                h.setBlock(PIPE.east(), Blocks.AIR);
                h.setBlock(PIPE, AllBlocks.FLUID_PIPE.get().getAxisState(Direction.Axis.Y));
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var wellhead = (WellheadBlockEntity) h.getBlockEntity(WELLHEAD);
                h.assertTrue(wellhead.column().whole(), "Mended: " + wellhead.column());
                h.setBlock(PIPE, Blocks.STONE);
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var wellhead = (WellheadBlockEntity) h.getBlockEntity(WELLHEAD);
                h.assertTrue(wellhead.column().problem() == WellColumn.Problem.NO_PIPE, "Stone is no casing: " + wellhead.column());
            })
            .thenSucceed();
    }

    @GameTest(templateNamespace = CreateHotSprings.MOD_ID, template = "empty", batch = "wellhead_artesian", timeoutTicks = 200)
    public static void anArtesianSpringFillsATankBesideTheWellheadWithoutAPump(GameTestHelper h) {
        var spring = placeSpring(h, true, 8);
        buildWell(h);
        var tank = WELLHEAD.east();
        h.setBlock(tank, AllBlocks.FLUID_TANK.get());
        int[] before = new int[1];
        h.startSequence()
            .thenIdle(3)
            .thenExecute(() -> {
                var handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(tank), Direction.WEST);
                h.assertTrue(handler != null, "The tank takes water");
                before[0] = handler.getFluidInTank(0).getAmount();
            })
            .thenIdle(20)
            .thenExecute(() -> {
                var handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(tank), Direction.WEST);
                var held = handler.getFluidInTank(0);
                h.assertTrue(held.getFluid() == HSFluids.HOT_SPRING_WATER.source().get(), "The tank holds hot spring water: " + held.getFluid());
                h.assertTrue(spring.data().equals(held.get(HSComponents.SPRING.get())), "With its spring");
                // A quarter of the yield a tick, for twenty ticks.
                int flowed = held.getAmount() - before[0];
                h.assertTrue(flowed >= 2 * 19 && flowed <= 2 * 21, "Flows a quarter of the yield a tick: " + flowed);
                h.assertTrue(spring.artesianFlow() == 2, "Artesian flow " + spring.artesianFlow());
                h.assertTrue(SpringSources.get(h.getLevel()).drawdown(new ChunkPos(h.absolutePos(WELLHEAD))) == 0, "Flowing by itself does not lower it");
                before[0] = held.getAmount();
                // A pump drawing every tick stops the flow into the tank.
                outlet(h, Direction.NORTH).drain(1000, IFluidHandler.FluidAction.EXECUTE);
            })
            .thenExecuteFor(10, () -> outlet(h, Direction.NORTH).drain(1000, IFluidHandler.FluidAction.EXECUTE))
            .thenExecute(() -> {
                var handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(tank), Direction.WEST);
                int flowed = handler.getFluidInTank(0).getAmount() - before[0];
                h.assertTrue(flowed <= 2, "Hardly any flow while a pump draws: " + flowed);
            })
            .thenSucceed();
    }

    @GameTest(templateNamespace = CreateHotSprings.MOD_ID, template = "empty", batch = "wellhead_create_pump", timeoutTicks = 400)
    public static void aRunningCreatePumpFillsATankFromTheWellheadNoFasterThanTheSpring(GameTestHelper h) {
        var spring = placeSpring(h, false, 3);
        buildWell(h);
        var pump = WELLHEAD.east();
        var tank = WELLHEAD.east(2);
        var cog = pump.north();
        var motor = cog.east();
        h.setBlock(tank, AllBlocks.FLUID_TANK.get());
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        h.setBlock(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        h.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST));
        long[] started = new long[1];
        h.runAfterDelay(4, () -> {
            ((CreativeMotorBlockEntity) h.getBlockEntity(motor)).generatedSpeed.setValue(256);
            started[0] = h.getLevel().getGameTime();
        });
        h.succeedWhen(() -> {
            h.assertTrue(started[0] > 0, "The motor runs");
            var held = ((FluidTankBlockEntity) h.getBlockEntity(tank)).getTankInventory().getFluid();
            h.assertTrue(held.getAmount() >= 100, "The tank fills: " + held.getAmount());
            h.assertTrue(spring.data().equals(held.get(HSComponents.SPRING.get())), "With the spring's water");
            long ticks = h.getLevel().getGameTime() - started[0];
            h.assertTrue(held.getAmount() <= ticks * spring.yield() * SpringSource.MAX_RATE_FACTOR,
                "No faster than the spring allows: " + held.getAmount() + " in " + ticks + " ticks");
        });
    }

    @GameTest(templateNamespace = CreateHotSprings.MOD_ID, template = "empty")
    public static void onlyStraightVerticalCreatePipesMakeACasing(GameTestHelper h) {
        var level = h.getLevel();
        h.assertTrue(WellColumn.pipe(AllBlocks.FLUID_PIPE.get().getAxisState(Direction.Axis.Y)) == WellColumn.Problem.WHOLE, "Copper pipe upright");
        h.assertTrue(WellColumn.pipe(AllBlocks.FLUID_PIPE.get().getAxisState(Direction.Axis.Z)) == WellColumn.Problem.BRANCHED, "Copper pipe on its side");
        h.assertTrue(WellColumn.pipe(AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y))
            == WellColumn.Problem.WHOLE, "Glass pipe upright");
        h.assertTrue(WellColumn.pipe(AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X))
            == WellColumn.Problem.BRANCHED, "Glass pipe on its side");
        h.assertTrue(WellColumn.pipe(AllBlocks.ENCASED_FLUID_PIPE.getDefaultState()) == WellColumn.Problem.WHOLE, "Encased pipe with no connections");
        h.assertTrue(WellColumn.pipe(AllBlocks.MECHANICAL_PUMP.getDefaultState()) == WellColumn.Problem.NOT_A_PIPE, "A pump is not casing");
        h.assertTrue(WellColumn.pipe(AllBlocks.FLUID_TANK.getDefaultState()) == WellColumn.Problem.NOT_A_PIPE, "A tank is not casing");

        // On bedrock with no pipe, and a column of mixed pipes.
        h.setBlock(new BlockPos(5, 1, 2), Blocks.BEDROCK);
        h.assertTrue(WellColumn.check(level, h.absolutePos(new BlockPos(5, 2, 2))).problem() == WellColumn.Problem.NO_PIPE, "Straight on bedrock");
        h.setBlock(new BlockPos(8, 1, 2), Blocks.BEDROCK);
        h.setBlock(new BlockPos(8, 2, 2), AllBlocks.GLASS_FLUID_PIPE.getDefaultState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
        h.setBlock(new BlockPos(8, 3, 2), AllBlocks.FLUID_PIPE.get().getAxisState(Direction.Axis.Y));
        var mixed = WellColumn.check(level, h.absolutePos(new BlockPos(8, 4, 2)));
        h.assertTrue(mixed.whole() && mixed.y() == h.absolutePos(new BlockPos(8, 2, 2)).getY(), "Glass and copper together: " + mixed);
        h.succeed();
    }
}
