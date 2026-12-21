package net.createhotsprings.gametest;

import java.util.HashSet;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class WaterColorGameTests {
    @GameTest(template = "empty")
    public static void sourceVariationIsStableAndBounded(GameTestHelper h) {
        var hues = new HashSet<Integer>();
        int minAlpha = 255;
        int maxAlpha = 0;
        for (int x = -32; x <= 32; x++) {
            var spring = new SpringData(Level.OVERWORLD, x, -2, 343, 7,
                Map.of(Constituent.HYDROGEN_SULFIDE, 4f));
            int tint = BathWaterColor.of(spring, BathHygiene.Quality.FRESH);
            var recreated = new SpringData(spring.dimension(), spring.chunkX(), spring.chunkZ(), 343, 7, spring.constituents());
            h.assertTrue(tint == BathWaterColor.of(recreated, BathHygiene.Quality.GOOD), "Same source and clean chemistry retain colour");
            int alpha = tint >>> 24;
            h.assertTrue(alpha >= 112 && alpha <= 255, "Sulfur opacity is bounded");
            minAlpha = Math.min(alpha, minAlpha);
            maxAlpha = Math.max(alpha, maxAlpha);
            hues.add(tint & 0xffffff);
        }
        h.assertTrue(minAlpha < 135 && maxAlpha > 235 && hues.size() > 10, "Same spring type ranges from translucent to milky with varied hues");

        var clear = new SpringData(Level.OVERWORLD, 0, 0, 343, 7, Map.of());
        var rusty = new SpringData(Level.OVERWORLD, 1, 0, 343, 7, Map.of(Constituent.FERRIC, 45f));
        int transparent = BathWaterColor.of(clear, BathHygiene.Quality.FRESH);
        int rust = BathWaterColor.of(rusty, BathHygiene.Quality.FRESH);
        h.assertTrue((transparent >>> 24) >= 48 && (transparent >>> 24) <= 112, "Clear source remains transparent");
        h.assertTrue((rust >>> 24) > 235 && (rust >> 16 & 255) > (rust >> 8 & 255)
            && (rust >> 8 & 255) > (rust & 255), "Oxidised iron can be opaque rusty brown");
        h.assertTrue(BathWaterColor.of(null, BathHygiene.Quality.FRESH) == BathWaterColor.CLEAR, "Water without analysis has a clear fallback");
        h.assertTrue(BathWaterColor.of(rusty, BathHygiene.Quality.MURKY) == BathWaterColor.MURKY
            && BathWaterColor.of(rusty, BathHygiene.Quality.ROTTEN) == BathWaterColor.ROTTEN, "Hygiene colours take precedence");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void visualColorLeavesBathAndFluidDataUnchanged(GameTestHelper h) {
        var spring = new SpringData(Level.OVERWORLD, -4, -2, 343, 7, Map.of(Constituent.HYDROGEN_SULFIDE, 4f));
        var stack = BathGameTests.hotSpringWater(spring, 500, 343);
        var before = stack.copy();
        var water = new BathWater();
        water.add(BathWater.Incoming.of(stack).orElseThrow(), stack.getAmount(), 1000);
        var saved = water.save();
        var classification = SpringClassification.of(water.analysis().orElseThrow());
        int tint = BathWaterColor.of(water);
        h.assertTrue(tint == BathWaterColor.of(stack) && tint == new BathWaterColor.Sample().of(stack), "Bath and transport use the same colour");
        h.assertTrue(stack.getAmount() == before.getAmount() && spring.equals(stack.get(HSComponents.SPRING.get()))
            && FluidStack.matches(stack, before), "Colour does not change a carried packet");
        h.assertTrue(saved.equals(water.save()) && classification.equals(SpringClassification.of(water.analysis().orElseThrow())),
            "Colour does not alter saved water or its classification");
        var restored = new BathWater();
        restored.load(saved);
        h.assertTrue(BathWaterColor.of(restored) == tint && restored.save().equals(saved), "Save and reload keep the source shade and water data");
        h.succeed();
    }
}
