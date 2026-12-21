package net.createhotsprings.gametest;

import static net.createhotsprings.gametest.BathGameTests.*;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public class CreatePumpGameTests {
    @GameTest(templateNamespace = "create_hot_springs", template = "empty", batch = "bath_create_pump", timeoutTicks = 400)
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

    @GameTest(templateNamespace = "create_hot_springs", template = "empty", batch = "create_heat")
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
    @GameTest(templateNamespace = "create_hot_springs", template = "empty", batch = "create_heat")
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
}
