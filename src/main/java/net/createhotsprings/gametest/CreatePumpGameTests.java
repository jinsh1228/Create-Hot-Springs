package net.createhotsprings.gametest;

import static net.createhotsprings.gametest.BathGameTests.*;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createhotsprings.bath.BathDrainBlockEntity;
import net.createhotsprings.bath.BathFilterBlock;
import net.createhotsprings.bath.DrainMode;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.WaterTemperature;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public class CreatePumpGameTests {
    @GameTest(templateNamespace = "japanese_hot_springs", template = "empty", batch = "bath_create_pump", timeoutTicks = 400)
    public static void aCreatePumpFillsTheBathThroughTheSpout(GameTestHelper h) {
        buildBath(h);
        var spring = chloride(h, 68);
        var pump = SPOUT.above();
        var tank = pump.above();
        var cog = SPOUT.west().above();
        var motor = SPOUT.west();
        h.setBlock(tank, AllBlocks.FLUID_TANK.get());
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.DOWN));
        h.setBlock(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        h.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP));
        h.runAfterDelay(4, () -> {
            ((FluidTankBlockEntity) h.getBlockEntity(tank)).getTankInventory()
                .fill(hotSpringWater(spring, 4000, 314.15), IFluidHandler.FluidAction.EXECUTE);
            ((CreativeMotorBlockEntity) h.getBlockEntity(motor)).generatedSpeed.setValue(256);
        });
        h.succeedWhen(() -> {
            var spout = spout(h);
            h.assertTrue(spout.water().amount() >= 1000, "The pump fills the bath: " + spout.water().amount());
            h.assertTrue(spout.water().mainSpring().isPresent(), "with the spring's water");
            near(h, spout.water().kelvin(), 314.15, 0.2, "at its temperature");
            assertBalanced(h, spout);
        });
    }

    @GameTest(templateNamespace = "japanese_hot_springs", template = "empty", batch = "create_heat")
    public static void blazeBurnerReheatsBath(GameTestHelper h) {
        buildBath(h);
        h.runAfterDelay(3, () -> {
            var bath = spout(h);
            bath.pour(hotSpringWater(chloride(h, 20), 4000, 293.15), IFluidHandler.FluidAction.EXECUTE);
            h.setBlock(SPOUT.below(2), AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL,
                    com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED));
            bath.age(20);
            near(h, bath.water().kelvin(), 293.65, 0.05, "A burner adds 8360 joules per second");
            h.assertTrue(bath.water().heatedShare() == 1, "The bath records reheating");
            h.succeed();
        });
    }

    /** A tank over a kindled burner is a boiler: with water in it, the boiler under the bath heats like the burner; dry, it gives nothing. */
    @GameTest(templateNamespace = "japanese_hot_springs", template = "empty", batch = "create_heat")
    public static void aCreateBoilerHeatsTheBathOnlyWithWater(GameTestHelper h) {
        buildBath(h);
        h.runAfterDelay(3, () -> {
            var bath = spout(h);
            bath.pour(hotSpringWater(chloride(h, 20), 4000, 293.15), IFluidHandler.FluidAction.EXECUTE);
            var tank = SPOUT.below(2);
            h.setBlock(tank.below(), AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL,
                    com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED));
            h.setBlock(tank, AllBlocks.FLUID_TANK.get());
            bath.age(20);
            h.assertTrue(bath.water().kelvin() <= 293.15, "A dry boiler gives no heat: " + bath.water().kelvin());
            ((FluidTankBlockEntity) h.getBlockEntity(tank)).getTankInventory()
                .fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 2000), IFluidHandler.FluidAction.EXECUTE);
            bath.age(20);
            near(h, bath.water().kelvin(), 293.65, 0.05, "A boiler with water gives its burner's heat");
            h.assertTrue(bath.water().heatedShare() == 1, "The bath records reheating");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = "japanese_hot_springs", template = "empty", batch = "create_reuse")
    public static void filteredWaterCanBeReheatedAndReturned(GameTestHelper h) {
        buildBath(h);
        var filter = new BlockPos(8, 2, 2);
        var tank = new BlockPos(11, 2, 2);
        h.setBlock(DRAIN, HSBlocks.BATH_DRAIN.get());
        h.setBlock(filter, HSBlocks.BATH_FILTER.get().defaultBlockState().setValue(BathFilterBlock.FACING, Direction.EAST));
        h.setBlock(tank.below(), AllBlocks.BLAZE_BURNER.getDefaultState().setValue(
            com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL,
            com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED));
        h.setBlock(tank, AllBlocks.FLUID_TANK.get());
        com.simibubi.create.content.processing.burner.BlazeBurnerBlock.tryInsert(h.getBlockState(tank.below()),
            h.getLevel(), h.absolutePos(tank.below()), net.minecraft.world.item.Items.COAL.getDefaultInstance(), false, false, false);
        h.runAfterDelay(5, () -> {
            var bath = spout(h);
            var execute = IFluidHandler.FluidAction.EXECUTE;
            bath.pour(hotSpringWater(chloride(h, 35), 4000, 308.15), execute);
            bath.soil(40, 0);
            var drain = (BathDrainBlockEntity) h.getBlockEntity(DRAIN);
            drain.setMode(DrainMode.DRAIN);
            var fluid = Capabilities.FluidHandler.BLOCK;
            var level = h.getLevel();
            var sample = level.getCapability(fluid, h.absolutePos(DRAIN), Direction.DOWN).drain(1000, execute);
            drain.setMode(DrainMode.CLOSED);
            var inlet = level.getCapability(fluid, h.absolutePos(filter), Direction.WEST);
            h.assertTrue(inlet.fill(sample, execute) == 1000, "Filter accepts withdrawn water");
            var filtered = level.getCapability(fluid, h.absolutePos(filter), Direction.EAST).drain(1000, execute);
            var buffer = level.getCapability(fluid, h.absolutePos(tank), Direction.UP);
            h.assertTrue(buffer.fill(filtered, execute) == 1000, "Tank accepts filtered water");
            h.runAfterDelay(35, () -> {
                var hot = buffer.drain(1000, execute);
                h.assertTrue(WaterTemperature.kelvin(hot) > 310, "Boiler output " + hot + " K=" + WaterTemperature.kelvin(hot) + " burner=" + h.getBlockState(tank.below()));
                h.assertTrue(sample.get(HSComponents.SPRING.get()).equals(hot.get(HSComponents.SPRING.get())),
                    "Reheating preserves minerals");
                h.assertTrue(inlet(h, Direction.WEST).fill(hot, execute) == 1000, "Return through spout");
                h.assertTrue(bath.water().amount() == 4000 && bath.water().dirt() < 39
                    && bath.water().circulatedShare() > .2 && bath.water().heatedShare() > 0,
                    "Same volume, cleaner water, circulated and reheated");
                h.succeed();
            });
        });
    }
}
