package net.createhotsprings.gametest;

import java.util.List;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathDrainBlockEntity;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathHygiene.Quality;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity.Label;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.bath.DrainMode;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringType;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Bath water left alone cools, gets dirty and rots; changing it, letting spring water flow through, chlorine and heat each keep it
 * (DESIGN.md 11, the completion test of P3). The standing water is stepped directly, as a spout steps it every second, so that days of it
 * take one test.
 */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class BathCareGameTests {
    private static final int CAPACITY = 9000;
    private static final int COLUMNS = 9;
    /** 15 °C air, as over plains. */
    private static final double AIR = 288.15;
    private static final double BATH = 314.15;
    private static final BlockPos SPOUT = new BlockPos(1, 2, 2);
    private static final BlockPos DRAIN = new BlockPos(3, 1, 2);

    private static BathWater fresh(GameTestHelper h, int amount, double kelvin) {
        var water = new BathWater();
        pour(water, BathGameTests.hotSpringWater(BathGameTests.chloride(h, 68), amount, kelvin));
        return water;
    }

    /** Pours into a full 3×3 bath, returning the overflow. */
    private static int pour(BathWater water, FluidStack stack) {
        return water.add(BathWater.Incoming.of(stack).orElseThrow(), stack.getAmount(), CAPACITY);
    }

    private static void dose(BathWater water, int amount) {
        var solution = new BathWater.Incoming(java.util.Optional.empty(), 298.15, 1, 0, false, 0, 0,
            BathWater.CHLORINE_PER_DISINFECTANT, true, 0);
        water.add(solution, amount, CAPACITY);
    }

    /** Keeps the water at {@code kelvin}, as a heater would. */
    private static void hold(BathWater water, double kelvin) {
        water.addHeat((kelvin - water.kelvin()) * water.heatCapacity(), false);
    }

    private static BathHygiene.Surroundings outdoors(int bathers) {
        return new BathHygiene.Surroundings(AIR, 1, false, COLUMNS, bathers);
    }

    private static void near(GameTestHelper h, double actual, double expected, double tolerance, String what) {
        h.assertTrue(Math.abs(actual - expected) <= tolerance, what + ": " + actual + " (expected " + expected + ")");
    }

    @GameTest(template = "empty", batch = "bath_care_standing")
    public static void standingWaterCoolsGetsDirtyAndRots(GameTestHelper h) {
        var open = fresh(h, CAPACITY, 315.15);
        var roofed = fresh(h, CAPACITY, 315.15);
        var shallow = fresh(h, CAPACITY / 2, 315.15);
        for (int tick = 0; tick < 12000; tick += BathHygiene.INTERVAL) {
            BathHygiene.step(open, outdoors(0), BathHygiene.INTERVAL);
            BathHygiene.step(roofed, new BathHygiene.Surroundings(AIR, 0, false, COLUMNS, 0), BathHygiene.INTERVAL);
            BathHygiene.step(shallow, outdoors(0), BathHygiene.INTERVAL);
        }
        near(h, open.kelvin() - 273.15, 37, 0.05, "A 3×3 bath at 42 °C is about 37 °C after half a day in 15 °C air");
        h.assertTrue(roofed.kelvin() > open.kelvin() + 2, "A roof keeps it warmer: " + roofed.kelvin());
        h.assertTrue(shallow.kelvin() < open.kelvin() - 2, "Shallow water cools faster: " + shallow.kelvin());
        near(h, open.dirt(), 6, 0.01, "Leaves and dust under the open sky");
        h.assertTrue(roofed.dirt() == 0, "but none under a roof");
        h.assertTrue(open.quality() == Quality.FRESH, "Still fresh: " + open.dirt() + " " + open.bacteria());

        var used = fresh(h, CAPACITY, BATH);
        double murkyAt = -1;
        double rottenAt = -1;
        for (int tick = 0; tick < 48000 && rottenAt < 0; tick += BathHygiene.INTERVAL) {
            hold(used, BATH);
            BathHygiene.step(used, outdoors(1), BathHygiene.INTERVAL);
            if (murkyAt < 0 && used.quality() == Quality.MURKY) {
                murkyAt = tick;
            }
            if (used.quality() == Quality.ROTTEN) {
                rottenAt = tick;
            }
        }
        h.assertTrue(murkyAt > 6000 && murkyAt < 12000, "With one bather in it all the time it turns murky within half a day: " + murkyAt);
        h.assertTrue(rottenAt > 24000 && rottenAt < 42000, "and rots in one to two days: " + rottenAt);

        // Held just over 45 °C: the water cools a little within each step.
        var cold = fresh(h, CAPACITY, 291.15);
        var hot = fresh(h, CAPACITY, 318.65);
        for (int tick = 0; tick < 24000; tick += BathHygiene.INTERVAL) {
            hold(cold, 291.15);
            hold(hot, 318.65);
            BathHygiene.step(cold, outdoors(1), BathHygiene.INTERVAL);
            BathHygiene.step(hot, outdoors(1), BathHygiene.INTERVAL);
        }
        h.assertTrue(cold.bacteria() == 0 && hot.bacteria() == 0, "No bacteria grow below 20 °C or from 45 °C: " + cold.bacteria() + " " + hot.bacteria());
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bath_care_ways")
    public static void eachWayOfCareKeepsTheBathFromRotting(GameTestHelper h) {
        var spring = BathGameTests.chloride(h, 68);
        var neglected = fresh(h, CAPACITY, BATH);
        var changed = fresh(h, CAPACITY, BATH);
        var flowing = fresh(h, CAPACITY, BATH);
        var chlorinated = fresh(h, CAPACITY, BATH);
        int disinfectant = 0;
        for (int tick = 0; tick < 40000; tick += BathHygiene.INTERVAL) {
            for (var water : new BathWater[] { neglected, changed, flowing, chlorinated }) {
                hold(water, BATH);
                BathHygiene.step(water, outdoors(1), BathHygiene.INTERVAL);
            }
            // Changing the water every five minutes: drain it all and fill again.
            if (tick % 6000 == 6000 - BathHygiene.INTERVAL) {
                changed.remove(changed.amount());
                h.assertTrue(changed.isEmpty() && changed.dirt() == 0 && changed.bacteria() == 0, "An emptied bath keeps nothing");
                pour(changed, BathGameTests.hotSpringWater(spring, CAPACITY, BATH));
            }
            // Spring water flowing through at 2 mB a tick.
            int over = pour(flowing, BathGameTests.hotSpringWater(spring, 2 * BathHygiene.INTERVAL, BATH));
            h.assertTrue(over == 2 * BathHygiene.INTERVAL, "A full bath overflows what flows in");
            // A millibucket of sodium hypochlorite solution whenever the residual chlorine falls below 0.5 mg/L.
            if (chlorinated.chlorine() < 0.5) {
                dose(chlorinated, 1);
                disinfectant++;
            }
            if (tick > 0 && tick % 1000 == 0) {
                h.assertTrue(changed.quality().compareTo(Quality.GOOD) <= 0, "Changed water stays good: " + changed.dirt() + " " + changed.bacteria());
                h.assertTrue(flowing.quality().compareTo(Quality.GOOD) <= 0, "Flowing water stays good: " + flowing.dirt() + " " + flowing.bacteria());
                h.assertTrue(chlorinated.quality().compareTo(Quality.GOOD) <= 0,
                    "Chlorinated water stays good: " + chlorinated.dirt() + " " + chlorinated.bacteria() + " " + chlorinated.chlorine());
                h.assertTrue(chlorinated.chlorine() < Bathing.CHLORINE_SMELL, "without smelling of chlorine: " + chlorinated.chlorine());
            }
        }
        h.assertTrue(neglected.quality() == Quality.ROTTEN, "Left alone, the same bath rots: " + neglected.dirt() + " " + neglected.bacteria());
        h.assertTrue(disinfectant > 0 && disinfectant < 200, "Chlorine took a little solution: " + disinfectant + " mB");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bath_care_heat")
    public static void hotWaterKillsTheBacteria(GameTestHelper h) {
        var spring = BathGameTests.chloride(h, 68);
        var water = fresh(h, CAPACITY, BATH);
        for (int tick = 0; tick < 30000; tick += BathHygiene.INTERVAL) {
            hold(water, BATH);
            BathHygiene.step(water, outdoors(1), BathHygiene.INTERVAL);
        }
        h.assertTrue(water.bacteria() > 30, "Bacteria have grown: " + water.bacteria());
        // Drawn out of the bath, it carries its bacteria; heated to 60 °C or more and poured back, it carries none.
        var drawn = water.stack(1000);
        var treatment = drawn.get(HSComponents.TREATMENT.get());
        h.assertTrue(treatment != null && treatment.bacteria() > 30, "Drained water carries the bath's bacteria");
        var cooled = WaterTemperature.with(drawn.copy(), 314.15);
        h.assertTrue(BathWater.Incoming.of(cooled).orElseThrow().bacteria() > 30, "Warm drained water still does");
        var heated = WaterTemperature.with(drawn.copy(), 335.15);
        var back = BathWater.Incoming.of(heated).orElseThrow();
        h.assertTrue(back.bacteria() == 0 && back.circulated() && back.heated() == 1, "Water heated to 62 °C carries none, and counts as heated and circulated");

        // Circulating it through a heater until the whole bath is at 60 °C sterilises it in a minute.
        for (int tick = 0; water.kelvin() < BathHygiene.STERILISING_KELVIN + 1 && tick < 24000; tick += BathHygiene.INTERVAL) {
            water.remove(400);
            pour(water, WaterTemperature.with(water.stack(400).copy(), 363.15));
            BathHygiene.step(water, outdoors(0), BathHygiene.INTERVAL);
        }
        h.assertTrue(water.kelvin() >= BathHygiene.STERILISING_KELVIN, "The bath reached 60 °C: " + water.kelvin());
        for (int tick = 0; tick < 1200; tick += BathHygiene.INTERVAL) {
            hold(water, BathHygiene.STERILISING_KELVIN + 1);
            BathHygiene.step(water, outdoors(0), BathHygiene.INTERVAL);
        }
        h.assertTrue(water.bacteria() < 0.1, "A minute at 60 °C kills the bacteria: " + water.bacteria());
        h.assertTrue(water.heatedShare() > 0.3 && water.circulatedShare() > 0.3, "Posted as heated and circulated: " + water.heatedShare());
        var changed = new BathWater();
        pour(changed, BathGameTests.hotSpringWater(spring, CAPACITY, BATH));
        h.assertTrue(changed.heatedShare() == 0 && changed.circulatedShare() == 0, "Fresh spring water is neither");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bath_care_aging")
    public static void chlorineAndTimeChangeWhatIsInTheWater(GameTestHelper h) {
        var dimension = h.getLevel().dimension();
        var sulfur = new SpringData(dimension, 3, 3, 318.15f, 7.8f, Map.of(Constituent.SODIUM, 300f, Constituent.HYDROGEN_CARBONATE, 500f,
            Constituent.HYDROGEN_SULFIDE, 12f, Constituent.IODIDE, 15f, Constituent.FERROUS, 25f, Constituent.CARBON_DIOXIDE, 1200f,
            Constituent.RADON, 200f));
        var water = new BathWater();
        pour(water, BathGameTests.hotSpringWater(sulfur, CAPACITY, BATH));
        var before = Bathing.Conditions.of(water);
        h.assertTrue(before.has(SpringType.SULFUR) && before.has(SpringType.IODINE), "A sulfur and iodine spring: " + before.types());
        var untreated = new BathWater();
        pour(untreated, BathGameTests.hotSpringWater(sulfur, CAPACITY, BATH));
        pour(untreated, BathGameTests.water(20, 298.15));
        dose(water, 20);
        double chlorine = water.chlorine();
        BathHygiene.step(water, outdoors(0), 1200);
        BathHygiene.step(untreated, outdoors(0), 1200);
        h.assertTrue(water.amount(Constituent.HYDROGEN_SULFIDE) < untreated.amount(Constituent.HYDROGEN_SULFIDE) * 0.97,
            "Chlorine takes sulfur: " + water.amount(Constituent.HYDROGEN_SULFIDE) + " against " + untreated.amount(Constituent.HYDROGEN_SULFIDE));
        h.assertTrue(water.amount(Constituent.IODIDE) < untreated.amount(Constituent.IODIDE) * 0.97, "and iodide: " + water.amount(Constituent.IODIDE));
        h.assertTrue(water.chlorine() < chlorine * 0.1, "and is used up doing it: " + water.chlorine() + " of " + chlorine);

        var aging = new BathWater();
        pour(aging, BathGameTests.hotSpringWater(sulfur, CAPACITY, 307.15));
        var hot = new BathWater();
        pour(hot, BathGameTests.hotSpringWater(sulfur, CAPACITY, 315.15));
        for (int tick = 0; tick < 12000; tick += BathHygiene.INTERVAL) {
            hold(aging, 307.15);
            hold(hot, 315.15);
            BathHygiene.step(aging, outdoors(0), BathHygiene.INTERVAL);
            BathHygiene.step(hot, outdoors(0), BathHygiene.INTERVAL);
        }
        near(h, aging.amount(Constituent.FERROUS), 12.5, 0.1, "Half the iron(II) oxidises in half a day");
        near(h, aging.amount(Constituent.FERRIC), 12.5, 0.1, "to iron(III)");
        near(h, aging.amount(Constituent.HYDROGEN_SULFIDE), 6, 0.05, "Half the hydrogen sulfide leaves a full one-deep bath");
        near(h, aging.amount(Constituent.CARBON_DIOXIDE), 600, 1, "and half the carbon dioxide at 34 °C");
        near(h, hot.amount(Constituent.CARBON_DIOXIDE), 1200 / 8.0, 1, "but at 42 °C it leaves three times as fast");
        double radon = 200 * Math.pow(0.5, 12000 / (3.82 * 24000)) * Math.pow(0.5, 12000 / 24000.0);
        near(h, aging.amount(Constituent.RADON), radon, 0.5, "Radon decays and leaves");
        h.assertTrue(!Bathing.Conditions.of(hot).has(SpringType.CARBON_DIOXIDE), "The carbon dioxide spring is gone from the hot bath");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bath_care_effects")
    public static void rottenWaterSickensAndMurkyWaterWeakens(GameTestHelper h) {
        var spring = BathGameTests.chloride(h, 68);
        var good = fresh(h, CAPACITY, BATH);
        var murky = fresh(h, CAPACITY, BATH);
        var rotten = fresh(h, CAPACITY, BATH);
        for (int tick = 0; tick < 42000; tick += BathHygiene.INTERVAL) {
            hold(rotten, BATH);
            BathHygiene.step(rotten, outdoors(1), BathHygiene.INTERVAL);
            if (murky.quality() != Quality.MURKY) {
                hold(murky, BATH);
                BathHygiene.step(murky, outdoors(1), BathHygiene.INTERVAL);
            }
        }
        h.assertTrue(murky.quality() == Quality.MURKY && rotten.quality() == Quality.ROTTEN, "Murky and rotten water: " + murky.quality() + " " + rotten.quality());
        long now = h.getLevel().getGameTime();

        Player clean = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(clean, Bathing.Conditions.of(good), Bathing.FULL_SOAK, now);
        Bathing.getOut(clean);
        Player cloudy = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(cloudy, Bathing.Conditions.of(murky), Bathing.FULL_SOAK, now);
        Bathing.getOut(cloudy);
        Player flowing = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(flowing, Bathing.Conditions.of(good, true), Bathing.FULL_SOAK, now);
        Bathing.getOut(flowing);
        int afterglow = clean.getEffect(HSMobEffects.AFTERGLOW).getDuration();
        near(h, cloudy.getEffect(HSMobEffects.AFTERGLOW).getDuration(), afterglow * 0.5, 2, "Murky water halves the afterglow");
        near(h, flowing.getEffect(HSMobEffects.AFTERGLOW).getDuration(), afterglow * 1.25, 2, "Spring water flowing through lengthens it by a quarter");

        Player sick = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(sick, Bathing.Conditions.of(rotten), Bathing.FULL_SOAK, now);
        h.assertTrue(sick.hasEffect(MobEffects.POISON) && sick.hasEffect(MobEffects.CONFUSION), "Rotten water poisons and sickens");
        h.assertTrue(!sick.hasEffect(MobEffects.REGENERATION), "and does not heal");
        Bathing.getOut(sick);
        h.assertTrue(!sick.hasEffect(HSMobEffects.AFTERGLOW), "nor leave an afterglow");

        Player washed = h.makeMockPlayer(GameType.SURVIVAL);
        washed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 2000));
        washed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.WEAKNESS, 2000));
        washed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.CONFUSION, 2000));
        washed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2000));
        washed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.DIG_SLOWDOWN, 2000));
        washed.addEffect(new net.minecraft.world.effect.MobEffectInstance(HSMobEffects.OVERHEATED, 2000));
        Bathing.soak(washed, Bathing.Conditions.of(good), 20, now);
        h.assertTrue(!washed.hasEffect(MobEffects.POISON) && !washed.hasEffect(MobEffects.WEAKNESS) && !washed.hasEffect(MobEffects.CONFUSION)
            && !washed.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !washed.hasEffect(MobEffects.DIG_SLOWDOWN),
            "Getting into a clean bath washes the harmful effects away");
        h.assertTrue(washed.hasEffect(HSMobEffects.OVERHEATED), "but not the overheating");
        Player flushed = h.makeMockPlayer(GameType.SURVIVAL);
        flushed.getPersistentData().putLong("chs_soak_debuff", now + 700);
        flushed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 2000));
        flushed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.WEAKNESS, 2000));
        flushed.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.CONFUSION, 2000));
        Bathing.soak(flushed, Bathing.Conditions.of(good), 20, now);
        h.assertTrue(!flushed.hasEffect(MobEffects.POISON) && flushed.hasEffect(MobEffects.WEAKNESS) && flushed.hasEffect(MobEffects.CONFUSION),
            "The nausea and weakness of soaking too long stay");

        var smelly = fresh(h, CAPACITY, BATH);
        dose(smelly, 40);
        h.assertTrue(smelly.chlorine() > Bathing.STRONG_CHLORINE_SMELL, "Too much chlorine: " + smelly.chlorine());
        Player stung = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(stung, Bathing.Conditions.of(smelly), Bathing.FULL_SOAK, now);
        Bathing.getOut(stung);
        near(h, stung.getEffect(HSMobEffects.AFTERGLOW).getDuration(), afterglow * 0.5, 2, "The smell of chlorine halves the afterglow");
        h.assertTrue(clean.getData(HSAttachments.BATHING).soakTicks() == 0, "Every soak ended");
        h.succeed();
    }

    private static void buildBath(GameTestHelper h) {
        for (int x = 1; x <= 5; x++) {
            for (int z = 0; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.SMOOTH_STONE);
                boolean rim = x == 1 || x == 5 || z == 0 || z == 4;
                h.setBlock(new BlockPos(x, 2, z), rim ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
        }
        h.setBlock(DRAIN, HSBlocks.BATH_DRAIN.get());
        h.setBlock(SPOUT, HSBlocks.BATH_SPOUT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST));
    }

    @GameTest(template = "empty", batch = "bath_care_notices", timeoutTicks = 200)
    public static void theSpoutPostsWhatWasDoneToTheWater(GameTestHelper h) {
        buildBath(h);
        var spring = BathGameTests.chloride(h, 68);
        h.runAfterDelay(4, () -> {
            var spout = (BathSpoutBlockEntity) h.getBlockEntity(SPOUT);
            var drain = (BathDrainBlockEntity) h.getBlockEntity(DRAIN);
            h.assertTrue(spout.shape().whole(), "The bath is whole: " + spout.shape().problem());
            var inlet = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(SPOUT), Direction.WEST);
            inlet.fill(BathGameTests.hotSpringWater(spring, CAPACITY, BATH), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(spout.labels().isEmpty(), "Just filled, nothing to post: " + spout.labels());
            inlet.fill(BathGameTests.hotSpringWater(spring, 100, BATH), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(spout.labels().equals(List.of(Label.SOURCE_FLOWING)), "Spring water flowing through: " + spout.labels());
            h.assertTrue(spout.conditions().sourceFlowing(), "which the bathers get");

            inlet.fill(BathGameTests.water(500, 298.15), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(spout.labels().equals(List.of(Label.FLOWING, Label.ADDED_WATER)), "Water added: " + spout.labels());

            drain.setMode(DrainMode.DRAIN);
            var outlet = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(DRAIN), Direction.DOWN);
            if (CreateHotSprings.hasCreate()) {
                var drained = outlet.drain(1000, IFluidHandler.FluidAction.EXECUTE);
                var treatment = drained.get(HSComponents.TREATMENT.get());
                h.assertTrue(treatment != null && Math.abs(treatment.addedWater() - spout.water().addedWaterShare()) < 0.01,
                    "Drained water carries its added water: " + treatment);
                var warmed = WaterTemperature.with(drained.copy(), 320.15);
                inlet.fill(warmed, IFluidHandler.FluidAction.EXECUTE);
                var labels = spout.labels();
                h.assertTrue(labels.contains(Label.HEATED) && labels.contains(Label.CIRCULATED) && labels.contains(Label.ADDED_WATER),
                    "Warmed and circulated: " + labels);
                near(h, spout.water().addedWaterShare(), 500.0 / 9500, 0.01, "Circulating keeps the added water's share");
            } else {
                h.assertTrue(outlet == null && spout.water().circulatedShare() == 0, "Standalone cannot pump bath water back");
            }
            var ledger = spout.ledger();
            h.assertTrue(ledger.poured() == spout.water().amount() + ledger.drained() + ledger.toDrains() + ledger.spilled(),
                "Every millibucket is accounted for: " + ledger);

            double before = spout.water().kelvin();
            near(h, spout.water().heatCapacity(), spout.water().amount() * 4.18, 0.01, "Water heat capacity");
            h.setBlock(SPOUT.below(2), net.minecraft.world.level.block.Blocks.CAMPFIRE);
            spout.age(20);
            h.assertTrue(spout.water().kelvin() > before, "A lit campfire heats the bath");
            h.succeed();
        });
    }
}
