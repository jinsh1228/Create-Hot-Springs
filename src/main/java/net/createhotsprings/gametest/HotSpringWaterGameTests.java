package net.createhotsprings.gametest;

import java.util.Map;

import io.netty.buffer.Unpooled;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class HotSpringWaterGameTests {
    private static final double SPRING_KELVIN = 358.15;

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
        return WaterTemperature.with(stack, kelvin);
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
        h.assertTrue(Math.abs(WaterTemperature.kelvin(loaded) - SPRING_KELVIN) < .01, "A saved stack keeps its temperature: " + WaterTemperature.kelvin(loaded));
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void mixedWaterKeepsSourceAnalysis(GameTestHelper h) {
        var bath = new net.createhotsprings.bath.BathWater();
        var spring = springWater(HSFluids.ACIDIC_HOT_SPRING_WATER, 250, 338.15);
        var plain = new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 750);
        for (var stack : java.util.List.of(spring, plain)) {
            bath.add(net.createhotsprings.bath.BathWater.Incoming.of(stack).orElseThrow(), stack.getAmount(), 1000);
        }
        h.assertTrue(Math.abs(bath.kelvin() - 308.15) < 0.01, "One part 65 C plus three parts 25 C yields 35 C");
        h.assertTrue(spring.get(HSComponents.SPRING.get()).equals(sodiumChlorideSpring()), "Source analysis is unchanged");
        h.succeed();
    }
}
