package net.createhotsprings.gametest;

import java.util.Map;

import io.netty.buffer.Unpooled;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createkombinat.api.fluid.FluidStates;
import net.createkombinat.block.ExchangerStructure;
import net.createkombinat.gametest.ThermalControlGameTests;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.PhaseChange;
import net.createkombinat.transport.FluidHazards;
import net.createkombinat.transport.PipeMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class HotSpringWaterGameTests {
    private static final double SPRING_KELVIN = 358.15;
    private static final double COLD_KELVIN = 293.15;
    /** mB per pass that a 12-long exchanger can bring most of the way, as in Kombinat's own exchanger tests. */
    private static final int THIN = 8;

    /** A sodium chloride spring at 85 °C, near pH 7. */
    private static SpringData sodiumChlorideSpring() {
        return new SpringData(Level.OVERWORLD, 12, -7, (float) SPRING_KELVIN, 7.2f, Map.of(
            Constituent.SODIUM, 2000.004f,
            Constituent.CALCIUM, 300f,
            Constituent.CHLORIDE, 3500f,
            Constituent.HYDROGEN_CARBONATE, 200f,
            Constituent.SULFATE, 300f,
            Constituent.METASILICIC_ACID, 100f,
            Constituent.IODIDE, 0f));
    }

    private static FluidStack springWater(HSFluids.Entry fluid, int amount, double kelvin) {
        var stack = new FluidStack(fluid.source().get(), amount);
        stack.set(HSComponents.SPRING.get(), sodiumChlorideSpring());
        return FluidStates.with(stack, kelvin, FluidStates.pascal(stack));
    }

    @GameTest(template = "empty")
    public static void hotSpringWaterTakesKombinatsThermalAndTransportProperties(GameTestHelper h) {
        for (var entry : HSFluids.all()) {
            for (var form : entry.forms()) {
                double nominal = FluidStates.nominalKelvin(form);
                h.assertTrue(Math.abs(nominal - COLD_KELVIN) < 1e-6, entry.name() + " starts at room temperature: " + nominal);
            }
            double capacity = FluidThermal.heatCapacity(new FluidStack(entry.source().get(), 1000));
            h.assertTrue(Math.abs(capacity - 4180) < 1e-6, "1000 mB of " + entry.name() + " holds 4180 J/K, as water: " + capacity);
        }
        var neutral = springWater(HSFluids.HOT_SPRING_WATER, 1000, SPRING_KELVIN);
        var acidic = springWater(HSFluids.ACIDIC_HOT_SPRING_WATER, 1000, SPRING_KELVIN);
        h.assertTrue(FluidHazards.of(neutral).corrosion() == FluidHazards.Corrosion.NONE, "Hot spring water does not corrode");
        h.assertTrue(FluidHazards.of(acidic).corrosion() == FluidHazards.Corrosion.ACID, "Acidic hot spring water is an acid");
        h.assertTrue(!FluidStates.gas(neutral), "Hot spring water at 85 °C is a liquid");
        h.assertTrue(PipeMaterial.COPPER.carries(neutral), "Create's copper pipe carries hot spring water at 85 °C: " + PipeMaterial.COPPER.problem(neutral));
        h.assertTrue(!PipeMaterial.COPPER.carries(acidic), "Create's copper pipe does not carry acidic hot spring water");
        h.assertTrue(PipeMaterial.STAINLESS.carries(acidic), "Stainless steel pipe carries acidic hot spring water: " + PipeMaterial.STAINLESS.problem(acidic));
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void springDataKeepsTheAnalysisPrecisionAndSurvivesSavingAndTheNetwork(GameTestHelper h) {
        var spring = sodiumChlorideSpring();
        h.assertTrue(spring.amount(Constituent.SODIUM) == SpringData.PRECISION * 200000, "Amounts are rounded to 0.01 mg: " + spring.amount(Constituent.SODIUM));
        h.assertTrue(!spring.constituents().containsKey(Constituent.IODIDE), "An absent constituent is not listed");
        var saved = SpringData.CODEC.encodeStart(NbtOps.INSTANCE, spring).getOrThrow();
        h.assertTrue(SpringData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(spring), "The analysis survives saving");
        var buffer = Unpooled.buffer();
        SpringData.STREAM_CODEC.encode(buffer, spring);
        h.assertTrue(SpringData.STREAM_CODEC.decode(buffer).equals(spring), "The analysis survives the network");

        var first = springWater(HSFluids.HOT_SPRING_WATER, 250, SPRING_KELVIN);
        var second = springWater(HSFluids.HOT_SPRING_WATER, 750, SPRING_KELVIN);
        h.assertTrue(FluidStack.isSameFluidSameComponents(first, second), "Water from one spring at one temperature stacks");
        var registries = h.getLevel().registryAccess();
        var tag = first.save(registries);
        var loaded = FluidStack.parseOptional(registries, (net.minecraft.nbt.CompoundTag) tag);
        h.assertTrue(FluidStack.matches(first, loaded), "A saved stack keeps its spring and temperature");
        h.assertTrue(Math.abs(FluidStates.kelvin(loaded) - SPRING_KELVIN) < .01, "A saved stack keeps Kombinat's temperature: " + FluidStates.kelvin(loaded));
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void hotSpringWaterCoolsInAKombinatHeatExchangerAndKeepsItsSpring(GameTestHelper h) {
        var exchanger = ThermalControlGameTests.exchanger(h.getLevel(), h.absolutePos(new BlockPos(1, 2, 2)), Direction.EAST, 12, ExchangerStructure.Kind.SHELL);
        h.assertTrue(exchanger.formed(), "A twelve-long fluid heat exchanger forms");
        var hot = springWater(HSFluids.HOT_SPRING_WATER, THIN, SPRING_KELVIN);
        var cold = FluidStates.with(new FluidStack(Fluids.WATER, THIN), COLD_KELVIN, FluidStates.nominalPascal(Fluids.WATER));
        int acceptedHot = ThermalControlGameTests.tube(exchanger, 0).fill(hot, IFluidHandler.FluidAction.EXECUTE);
        int acceptedCold = ThermalControlGameTests.shell(exchanger, 1).fill(cold, IFluidHandler.FluidAction.EXECUTE);
        h.assertTrue(acceptedHot == THIN && acceptedCold == THIN, "The exchanger takes hot spring water and cooling water: " + acceptedHot + " " + acceptedCold);
        for (int tick = 0; tick < 200 && exchanger.thermal().tank(1).getFluid().isEmpty(); tick++) {
            exchanger.thermal().tick();
        }
        var outlet = exchanger.thermal().tank(1).getFluid();
        h.assertTrue(outlet.is(HSFluids.HOT_SPRING_WATER.source().get()), "Hot spring water leaves the tube side: " + outlet.getFluid());
        double outletKelvin = FluidStates.kelvin(outlet);
        h.assertTrue(outletKelvin < SPRING_KELVIN - 10 && outletKelvin > COLD_KELVIN, "It leaves cooler: " + outletKelvin + " K");
        h.assertTrue(sodiumChlorideSpring().equals(outlet.get(HSComponents.SPRING.get())), "It keeps its spring analysis: " + outlet.get(HSComponents.SPRING.get()));
        h.succeed();
    }

    /** Kombinat's radiators make their outlet stream with this transfer: the cooled water keeps the spring it came from. */
    @GameTest(template = "empty")
    public static void kombinatsRadiatorTransferKeepsTheSpring(GameTestHelper h) {
        var water = springWater(HSFluids.HOT_SPRING_WATER, 1000, SPRING_KELVIN);
        var cooled = PhaseChange.transfer(water, 313.15, FluidStates.pascal(water)).output(1);
        h.assertTrue(Math.abs(FluidStates.kelvin(cooled) - 313.15) < 0.01, "Cooled: " + FluidStates.kelvin(cooled));
        h.assertTrue(sodiumChlorideSpring().equals(cooled.get(HSComponents.SPRING.get())), "It keeps its spring analysis");
        h.succeed();
    }
}
