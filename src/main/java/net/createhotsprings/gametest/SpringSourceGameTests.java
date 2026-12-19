package net.createhotsprings.gametest;

import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Springs come from the seed alone, at the rates and in the ranges of the region table, and over-pumping lowers and recovers them. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpringSourceGameTests {
    private static final long SEED = 20261219L;
    private static final SpringGenerator.Settings DEFAULTS = SpringGenerator.Settings.DEFAULT;

    @GameTest(template = "empty")
    public static void theSameSeedAlwaysGivesTheSameSprings(GameTestHelper h) {
        int springs = 0;
        int differ = 0;
        for (int x = -40; x < 40; x++) {
            for (int z = -40; z < 40; z++) {
                var chunk = new ChunkPos(x, z);
                double geothermal = SpringGenerator.geothermal(SEED, chunk);
                var first = SpringGenerator.generate(SEED, Level.OVERWORLD, chunk, SpringRegion.PEAKS, geothermal, DEFAULTS);
                var again = SpringGenerator.generate(SEED, Level.OVERWORLD, chunk, SpringRegion.PEAKS, SpringGenerator.geothermal(SEED, chunk), DEFAULTS);
                h.assertTrue(first.equals(again), "Chunk " + chunk + " gives the same spring");
                var other = SpringGenerator.generate(SEED + 1, Level.OVERWORLD, chunk, SpringRegion.PEAKS, geothermal, DEFAULTS);
                if (first.isPresent()) {
                    springs++;
                }
                if (!first.equals(other)) {
                    differ++;
                }
            }
        }
        h.assertTrue(springs > 300, "Peaks have springs: " + springs);
        h.assertTrue(differ > springs / 2, "Another seed gives other springs: " + differ);

        // The level's springs are the seed's, and stay so when worked out again.
        var level = h.getLevel();
        var sources = SpringSources.get(level);
        for (int x = 0; x < 6; x++) {
            var chunk = new ChunkPos(9000 + x, -9000);
            var expected = SpringGenerator.generate(level.getSeed(), level.dimension(), chunk, sources.region(chunk), sources.geothermal(chunk), DEFAULTS);
            var cached = sources.source(chunk);
            h.assertTrue(cached.equals(expected), "The level's spring at " + chunk + " is the seed's");
            sources.clearCache();
            h.assertTrue(sources.source(chunk).equals(cached), "Worked out again at " + chunk);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void eachRegionGivesSpringsAtItsRateAndInItsRanges(GameTestHelper h) {
        for (var region : SpringRegion.values()) {
            var settings = DEFAULTS.region(region);
            int samples = 20000;
            int found = 0;
            for (int index = 0; index < samples; index++) {
                var chunk = new ChunkPos(index % 200 - 100, index / 200 - 50);
                var source = SpringGenerator.generate(SEED, Level.OVERWORLD, chunk, region, 0.5, DEFAULTS);
                if (source.isEmpty()) {
                    continue;
                }
                found++;
                var spring = source.get();
                double celsius = spring.data().sourceKelvin() - 273.15;
                h.assertTrue(celsius >= settings.minCelsius() - 0.01 && celsius <= settings.maxCelsius() + 0.01,
                    region.id() + " rises at " + celsius + " °C");
                h.assertTrue(spring.yield() >= SpringGenerator.MIN_YIELD && spring.yield() <= SpringGenerator.MAX_YIELD, "Yield " + spring.yield());
                h.assertTrue(region.weights().containsKey(spring.archetype()), region.id() + " gives " + spring.archetype());
                var classification = SpringClassification.of(spring.data());
                h.assertTrue(classification.therapeutic(), "Every spring is therapeutic: " + spring.data());
                h.assertTrue(classification.types().contains(spring.archetype().type()),
                    spring.archetype() + " is a " + spring.archetype().type() + " spring: " + classification.types() + " " + spring.data());
                h.assertTrue((spring.fluid() == HSFluids.ACIDIC_HOT_SPRING_WATER) == (spring.data().ph() < SpringSource.ACIDIC_PH),
                    "Acidic water below pH 3: " + spring.data().ph());
            }
            double rate = found / (double) samples;
            h.assertTrue(Math.abs(rate - settings.chance()) <= settings.chance() * 0.15 + 0.001,
                region.id() + " has springs in " + rate + " of chunks, not " + settings.chance());
        }
        // A strong geothermal field doubles the chance, a weak one quarters it.
        h.assertTrue(Math.abs(SpringGenerator.geothermalFactor(0) - 0.25) < 1e-9 && Math.abs(SpringGenerator.geothermalFactor(1) - 2) < 1e-9,
            "Geothermal factors");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void everyKindOfWaterReachesItsSpringType(GameTestHelper h) {
        var random = new XoroshiroRandomSource(SEED);
        for (var archetype : SpringArchetype.values()) {
            for (int index = 0; index < 2000; index++) {
                var composition = archetype.compose(random);
                var data = new SpringData(Level.OVERWORLD, index, 0, 313.15f, (float) composition.ph(), composition.constituents());
                var types = SpringClassification.of(data).types();
                h.assertTrue(types.contains(archetype.type()), archetype + " gave " + types + " " + data);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void theGeothermalFieldIsSmooth(GameTestHelper h) {
        double lowest = 1;
        double highest = 0;
        for (int x = -200; x < 200; x++) {
            double here = SpringGenerator.geothermal(SEED, new ChunkPos(x, 7));
            double next = SpringGenerator.geothermal(SEED, new ChunkPos(x + 1, 7));
            h.assertTrue(here >= 0 && here <= 1, "Within 0 to 1: " + here);
            h.assertTrue(Math.abs(next - here) < 0.15, "Neighbouring chunks are alike: " + here + " " + next);
            lowest = Math.min(lowest, here);
            highest = Math.max(highest, here);
        }
        h.assertTrue(highest - lowest > 0.4, "Strong and weak areas: " + lowest + " to " + highest);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void overPumpingLowersASpringWhichRecoversOverADay(GameTestHelper h) {
        var level = h.getLevel();
        var sources = SpringSources.get(level);
        var chunk = new ChunkPos(-31000, 27000);
        var spring = new SpringSource(new SpringData(level.dimension(), chunk.x, chunk.z, 333.15f, 7.0f, Map.of(Constituent.SODIUM, 50f)), 4,
            false, SpringRegion.LOWLAND, SpringArchetype.SIMPLE);
        h.assertTrue(sources.drawdown(chunk) == 0, "Starts full");
        h.assertTrue(sources.available(chunk, spring) == 8, "Twice the yield: " + sources.available(chunk, spring));
        sources.pump(chunk, spring, 3);
        sources.pump(chunk, spring, 1);
        h.assertTrue(sources.drawdown(chunk) == 0, "Up to the yield does not lower it");
        h.assertTrue(sources.available(chunk, spring) == 4, "Wells share the tick's rate: " + sources.available(chunk, spring));
        sources.pump(chunk, spring, 4);
        double drawdown = sources.drawdown(chunk);
        h.assertTrue(Math.abs(drawdown - 4.0 / (4 * SpringSources.DRAWDOWN_TICKS)) < 1e-9, "Over the yield lowers it: " + drawdown);
        h.assertTrue(sources.available(chunk, spring) == 0, "Nothing more this tick");

        // Push it halfway down to see the temperature and the rate fall.
        for (int index = 0; index < SpringSources.DRAWDOWN_TICKS / 2; index++) {
            sources.pump(chunk, spring, 4);
        }
        double half = sources.drawdown(chunk);
        h.assertTrue(half > 0.49 && half < 0.51, "Half drawn down: " + half);
        double kelvin = sources.outletKelvin(chunk, spring);
        h.assertTrue(Math.abs(kelvin - (333.15 - 5)) < 0.2, "Five degrees cooler: " + kelvin);

        var saved = sources.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        h.assertTrue(saved.getList("levels", 10).size() >= 1, "The level is saved: " + saved);
        long start = level.getGameTime();
        h.runAfterDelay(40, () -> {
            double later = sources.drawdown(chunk);
            // The tick of the last over-pumping does not count.
            double expected = half - (level.getGameTime() - start - 1) / (double) SpringSources.RECOVERY_TICKS;
            h.assertTrue(Math.abs(later - expected) < 1e-6, "Recovers a day's share per tick: " + later + " not " + expected);
            h.assertTrue(sources.available(chunk, spring) == (int) Math.floor(8 * (1 - 0.3 * later)), "Less rate while drawn down");
            h.succeed();
        });
    }
}
