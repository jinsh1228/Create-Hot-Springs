package net.createhotsprings.gametest;

import java.util.List;
import java.util.Map;
import java.util.Set;


import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathDrainBlockEntity;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.bath.DrainMode;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringType;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A bath holds what is poured into it and accounts for every millibucket: what it holds, what its drains let out, what overflowed to them
 * and what ran over the rim always add up to what was poured, through overflow, draining, a smaller bath and a broken one. Bathers soak in
 * it and get the effects of its water and temperature.
 */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class BathGameTests {
    /** The spout in the west rim of a 3×3 bath one block deep: inside x 2..4, z 1..3 at y 2, floor at y 1. */
    static final BlockPos SPOUT = new BlockPos(1, 2, 2);
    static final BlockPos DRAIN = new BlockPos(3, 1, 2);

    static void buildBath(GameTestHelper h) {
        for (int x = 1; x <= 5; x++) {
            for (int z = 0; z <= 4; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.SMOOTH_STONE);
                boolean rim = x == 1 || x == 5 || z == 0 || z == 4;
                h.setBlock(new BlockPos(x, 2, z), rim ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
        }
        h.setBlock(SPOUT, HSBlocks.BATH_SPOUT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.EAST));
    }

    static SpringData chloride(GameTestHelper h, float celsius) {
        return new SpringData(h.getLevel().dimension(), 0, 0, celsius + 273.15f, 7.4f,
            Map.of(Constituent.SODIUM, 2400f, Constituent.CHLORIDE, 3600f, Constituent.METASILICIC_ACID, 90f));
    }

    static FluidStack hotSpringWater(SpringData spring, int amount, double kelvin) {
        var stack = new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), amount);
        stack.set(HSComponents.SPRING.get(), spring);
        return WaterTemperature.with(stack, kelvin);
    }

    static FluidStack water(int amount, double kelvin) {
        var stack = new FluidStack(Fluids.WATER, amount);
        return WaterTemperature.with(stack, kelvin);
    }

    static BathSpoutBlockEntity spout(GameTestHelper h) {
        return (BathSpoutBlockEntity) h.getBlockEntity(SPOUT);
    }

    static IFluidHandler inlet(GameTestHelper h, Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(SPOUT), side);
    }

    static void assertBalanced(GameTestHelper h, BathSpoutBlockEntity spout) {
        var ledger = spout.ledger();
        long accounted = spout.water().amount() + ledger.drained() + ledger.toDrains() + ledger.spilled();
        h.assertTrue(ledger.poured() == accounted, "Every millibucket is accounted for: " + ledger + " holding " + spout.water().amount());
    }

    static void near(GameTestHelper h, double actual, double expected, double tolerance, String what) {
        h.assertTrue(Math.abs(actual - expected) <= tolerance, what + ": " + actual + " (expected " + expected + ")");
    }

    @GameTest(template = "empty", batch = "bath_ledger", timeoutTicks = 200)
    public static void aBodyInAFullBathPushesWaterOverTheRim(GameTestHelper h) {
        buildBath(h);
        var spring = chloride(h, 41);
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(inlet(h, Direction.WEST).fill(hotSpringWater(spring, 9000, 314.15), IFluidHandler.FluidAction.EXECUTE) == 9000, "Fill the bath");
                h.assertTrue(spout.water().amount() == 9000 && spout.ledger().spilled() == 0, "Brimful and nothing spilled yet");
                h.spawn(EntityType.PIG, new BlockPos(3, 2, 2));
            })
            .thenIdle(25)
            .thenExecute(() -> {
                var spout = spout(h);
                int spilled = (int) spout.ledger().spilled();
                h.assertTrue(spilled > 300 && spilled < 1000, "A pig pushes about its own volume over the rim: " + spilled);
                h.assertTrue(spout.water().amount() == 9000 - spilled, "and the bath holds the rest: " + spout.water().amount());
                assertBalanced(h, spout);
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bath_ledger", timeoutTicks = 300)
    public static void aFlowThroughBathFillsUpAgainWhenTheBatherLeaves(GameTestHelper h) {
        buildBath(h);
        h.setBlock(DRAIN, HSBlocks.BATH_DRAIN.get());
        // Nothing below that the drain could run out onto: what it holds stays until it is taken.
        h.setBlock(DRAIN.below(), Blocks.STONE);
        var spring = chloride(h, 41);
        var pig = new Entity[1];
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                spout.requestCheck();
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                ((BathDrainBlockEntity) h.getBlockEntity(DRAIN)).setMode(net.createhotsprings.bath.DrainMode.OVERFLOW);
                h.assertTrue(inlet(h, Direction.WEST).fill(hotSpringWater(spring, 9000, 314.15), IFluidHandler.FluidAction.EXECUTE) == 9000, "Fill the bath");
                pig[0] = h.spawn(EntityType.PIG, new BlockPos(3, 2, 2));
            })
            .thenIdle(25)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.water().amount() < 9000, "The pig pushed water aside: " + spout.water().amount());
                h.assertTrue(spout.ledger().toDrains() > 300, "into the flow-through drain: " + spout.ledger());
                pig[0].discard();
            })
            .thenIdle(25)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.water().amount() == 9000, "Back to the level it had: " + spout.water().amount());
                assertBalanced(h, spout);
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bath_ledger", timeoutTicks = 200)
    public static void aBathAccountsForEveryMillibucket(GameTestHelper h) {
        buildBath(h);
        var spring = chloride(h, 68);
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().whole(), "The bath is whole: " + spout.shape().problem());
                h.assertTrue(spout.shape().columns().size() == 9 && spout.shape().depth() == 1, "3×3, one deep");
                h.assertTrue(spout.shape().capacity() == 9000, "Holds 9000 mB: " + spout.shape().capacity());
                h.assertTrue(inlet(h, Direction.EAST) == null, "Nothing is poured in through the front");
                var inlet = inlet(h, Direction.WEST);
                h.assertTrue(inlet.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE) == 0, "Only water goes into a bath");
                h.assertTrue(inlet.fill(hotSpringWater(spring, 6000, 341.15), IFluidHandler.FluidAction.EXECUTE) == 6000, "Takes hot spring water");
                h.assertTrue(inlet(h, Direction.UP).fill(water(3000, 293.15), IFluidHandler.FluidAction.EXECUTE) == 3000, "and plain water from above");
                var water = spout.water();
                h.assertTrue(water.amount() == 9000, "Full: " + water.amount());
                near(h, water.kelvin(), (6000 * 341.15 + 3000 * 293.15) / 9000, 1e-3, "Heat is kept");
                near(h, water.amount(Constituent.SODIUM), 1600, 1e-3, "Added water dilutes the spring");
                near(h, water.addedWaterShare(), 1 / 3.0, 1e-9, "A third is added water");
                var drained = water.stack(10);
                h.assertTrue(drained.getFluid() == HSFluids.HOT_SPRING_WATER.source().get(), "The bath water is hot spring water");
                near(h, drained.get(HSComponents.SPRING.get()).amount(Constituent.CHLORIDE), 2400, 0.01, "carrying the mixed analysis");

                // Full, with no drain: the overflow runs over the rim.
                h.assertTrue(inlet.fill(water(1000, 293.15), IFluidHandler.FluidAction.EXECUTE) == 1000, "A full bath still takes water");
                h.assertTrue(spout.ledger().spilled() == 1000, "and it runs over the rim: " + spout.ledger());
                assertBalanced(h, spout);
                h.assertTrue(spout.spillRate() == 1000, "The surplus is seen running over the rim: " + spout.spillRate());
                h.assertTrue(!spout.spillEdges().isEmpty() && spout.spillEdges().size() <= 24, "over the wall in a few places: " + spout.spillEdges());
                for (var edge : spout.spillEdges()) {
                    h.assertTrue(!spout.shape().contains(edge.wall().getX(), edge.wall().getZ()), "outside the bath: " + edge);
                }
                h.setBlock(DRAIN, HSBlocks.BATH_DRAIN.get());
                spout.requestCheck();
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().drains().equals(List.of(h.absolutePos(DRAIN))), "The drain is in the floor: " + spout.shape().drains());
                var drain = (BathDrainBlockEntity) h.getBlockEntity(DRAIN);
                h.assertTrue(drain.linked(), "The drain knows its bath");
                var below = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(DRAIN), Direction.DOWN);
                h.assertTrue((below != null) == CreateHotSprings.hasCreate(), "Only Create exposes a pump outlet");
                h.assertTrue(below == null || below.drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "A closed drain lets nothing out");
                drain.setMode(DrainMode.OVERFLOW);
                inlet(h, Direction.WEST).fill(hotSpringWater(spring, 1500, 341.15), IFluidHandler.FluidAction.EXECUTE);
                h.assertTrue(drain.held().getAmount() == 1000, "The overflow goes to the drain, as much as it holds: " + drain.held().getAmount());
                h.assertTrue(spout.ledger().toDrains() == 1000 && spout.ledger().spilled() == 1500, "and the rest over the rim: " + spout.ledger());
                h.assertTrue(spout.water().amount() == 9000, "The bath stays full");
                if (CreateHotSprings.hasCreate()) {
                    var out = below.drain(300, IFluidHandler.FluidAction.EXECUTE);
                    h.assertTrue(out.getAmount() == 300 && drain.held().getAmount() == 700, "A pump draws the overflow: " + out.getAmount());
                    h.assertTrue(spout.water().amount() == 9000, "but not the bath");
                    drain.setMode(DrainMode.DRAIN);
                    out = below.drain(2000, IFluidHandler.FluidAction.EXECUTE);
                    h.assertTrue(out.getAmount() == 2000 && spout.water().amount() == 7000, "Set to drain, the bath water itself: " + spout.water().amount());
                } else {
                    // Exercise the same internal withdrawal used for disposal without exposing a pipe.
                    drain.setMode(DrainMode.DRAIN);
                    spout.drainAt(h.absolutePos(DRAIN), 2000, IFluidHandler.FluidAction.EXECUTE);
                }
                h.assertTrue(spout.ledger().drained() == 2000, "counted as drained");
                drain.setMode(DrainMode.CLOSED); // Keep gravity drainage off during the resizing checks.
                assertBalanced(h, spout);
                // A block set into the bath makes it smaller: 8 cells hold 8000 mB.
                h.setBlock(new BlockPos(3, 2, 3), Blocks.STONE);
                spout.requestCheck();
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().capacity() == 8000, "Smaller: " + spout.shape().capacity());
                h.assertTrue(spout.water().amount() == 7000, "The water still fits");
                h.setBlock(new BlockPos(3, 2, 1), Blocks.STONE);
                h.setBlock(new BlockPos(4, 2, 1), Blocks.STONE);
                spout.requestCheck();
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().capacity() == 6000, "Smaller again: " + spout.shape().capacity());
                h.assertTrue(spout.water().amount() == 6000, "The water it cannot hold spills: " + spout.water().amount());
                h.assertTrue(spout.ledger().spilled() == 2500, "and is counted: " + spout.ledger());
                assertBalanced(h, spout);
                h.setBlock(new BlockPos(5, 2, 2), Blocks.AIR);
                spout.requestCheck();
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().problem() == BathShape.Problem.OPEN, "A gap in the rim breaks the bath: " + spout.shape().problem());
                h.assertTrue(spout.water().amount() == 6000, "A broken bath keeps its water");
                h.assertTrue(inlet(h, Direction.WEST).fill(water(100, 293.15), IFluidHandler.FluidAction.EXECUTE) == 0, "and takes no more");
                h.setBlock(new BlockPos(5, 2, 2), Blocks.STONE_BRICKS);
                spout.requestCheck();
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().whole() && spout.water().amount() == 6000, "Mended, with its water");
                assertBalanced(h, spout);
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bath_shape", timeoutTicks = 100)
    public static void aBathIsTwoBlocksDeepAtMostAndHasOneSpout(GameTestHelper h) {
        buildBath(h);
        // Two deep: a lower layer inside x 2..4, z 1..3 at y 1, floor at y 0 (the template's own stone).
        for (int x = 2; x <= 4; x++) {
            for (int z = 1; z <= 3; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
                h.setBlock(new BlockPos(x, 0, z), Blocks.SMOOTH_STONE);
            }
        }
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().whole() && spout.shape().depth() == 2, "Two deep: " + spout.shape().problem() + " " + spout.shape().depth());
                h.assertTrue(spout.shape().capacity() == 18000, "Holds 18000 mB: " + spout.shape().capacity());
                h.setBlock(new BlockPos(3, 2, 4), HSBlocks.BATH_SPOUT.get().defaultBlockState().setValue(BathSpoutBlock.FACING, Direction.NORTH));
                spout.requestCheck();
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().problem() == BathShape.Problem.SECOND_SPOUT, "One spout to a bath: " + spout.shape().problem());
                h.setBlock(new BlockPos(3, 2, 4), Blocks.STONE_BRICKS);
                h.setBlock(new BlockPos(3, 0, 2), Blocks.AIR);
                spout.requestCheck();
            })
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                h.assertTrue(spout.shape().problem() == BathShape.Problem.FLOOR, "A hole in the floor: " + spout.shape().problem());
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bath_soak", timeoutTicks = 200)
    public static void aBatherSoaksAndGetsOutWithTheEffectsOfTheWater(GameTestHelper h) {
        buildBath(h);
        var spring = chloride(h, 68);
        // A mock player stands outside the level (a real one would be sent other mods' packets), so the spout's own look for bathers is
        // checked through the test it applies to each player it finds.
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                inlet(h, Direction.WEST).fill(hotSpringWater(spring, 9000, 314.15), IFluidHandler.FluidAction.EXECUTE);
                var conditions = spout.conditions();
                h.assertTrue(conditions.therapeutic() && conditions.has(SpringType.CHLORIDE), "Chloride water: " + conditions.types());
                h.assertTrue(conditions.band() == Bathing.Band.COMFORTABLE, "at 41 °C: " + conditions.band());
                var inside = h.absolutePos(new BlockPos(3, 2, 2));
                double surface = spout.shape().surface(spout.water().amount());
                player.setPos(inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5);
                h.assertTrue(spout.inWater(player, surface), "A player on the bath floor is in the water");
                player.setPos(inside.getX() + 0.5, inside.getY() + 0.6, inside.getZ() + 0.5);
                h.assertTrue(!spout.inWater(player, surface), "but not with less than half a block of water over the feet");
                player.setPos(inside.getX() + 2.5, inside.getY(), inside.getZ() + 0.5);
                h.assertTrue(!spout.inWater(player, surface), "nor on the rim");
                spout.water().remove(6000);
                surface = spout.shape().surface(spout.water().amount());
                player.setPos(inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5);
                h.assertTrue(!spout.inWater(player, surface), "nor in a bath a third full");

                long now = h.getLevel().getGameTime();
                Bathing.soak(player, conditions, BathSpoutBlockEntity.SOAK_INTERVAL, now);
                h.assertTrue(player.hasEffect(MobEffects.REGENERATION), "Soaking in a therapeutic spring regenerates");
                Bathing.soak(player, conditions, Bathing.FULL_SOAK, now + BathSpoutBlockEntity.SOAK_INTERVAL);
                h.assertTrue(player.getData(HSAttachments.BATHING).soakTicks() == Bathing.FULL_SOAK + BathSpoutBlockEntity.SOAK_INTERVAL, "Soaked");
                Bathing.getOut(player);
                var afterglow = player.getEffect(HSMobEffects.AFTERGLOW);
                h.assertTrue(afterglow != null && afterglow.getDuration() == Math.round(Bathing.AFTERGLOW_TICKS * 1.5),
                    "Chloride water lengthens the afterglow by half: " + (afterglow == null ? "none" : afterglow.getDuration()));
                h.assertTrue(player.hasEffect(HSMobEffects.WARMTH), "and keeps the bather warm");
                h.assertTrue(player.getData(HSAttachments.BATHING).soakTicks() == 0, "The soak is over");

                // A short soak leaves nothing behind; time out of the water ends a soak.
                Player brief = h.makeMockPlayer(GameType.SURVIVAL);
                Bathing.soak(brief, conditions, Bathing.MIN_SOAK - BathSpoutBlockEntity.SOAK_INTERVAL, now);
                Bathing.soak(brief, conditions, BathSpoutBlockEntity.SOAK_INTERVAL, now + Bathing.MIN_SOAK + Bathing.LEAVE_TICKS);
                h.assertTrue(brief.getData(HSAttachments.BATHING).soakTicks() == BathSpoutBlockEntity.SOAK_INTERVAL, "Getting back in starts a new soak");
                h.assertTrue(!brief.hasEffect(HSMobEffects.AFTERGLOW), "and a short soak leaves no afterglow");
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bath_regeneration")
    public static void regenerationRequiresComfortableWater(GameTestHelper h) {
        double[] temperatures = {305.15, Math.nextDown(311.15), 311.15, 313.15, Math.nextDown(315.15), 315.15, 319.15, 323.15};
        boolean[] regenerates = {false, false, true, true, true, false, false, false};
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        var cow = h.spawn(EntityType.COW, new BlockPos(3, 2, 2));
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(4, 2, 2));
        long now = h.getLevel().getGameTime();
        for (int i = 0; i < temperatures.length; i++) {
            var conditions = regenerationConditions(temperatures[i]);
            Bathing.soak(player, conditions, 1, now);
            Bathing.soakAnimal(cow, conditions, 1, now);
            Bathing.soakAnimal(villager, conditions, 1, now);
            h.assertTrue(player.hasEffect(MobEffects.REGENERATION) == regenerates[i]
                && cow.hasEffect(MobEffects.REGENERATION) == regenerates[i]
                && villager.hasEffect(MobEffects.REGENERATION) == regenerates[i], "Regeneration eligibility at " + temperatures[i] + " K");
            if (regenerates[i]) {
                h.assertTrue(player.getEffect(MobEffects.REGENERATION).getAmplifier() == 1, "Sulfate still gives regeneration II");
            }
            now++;
        }

        var comfortable = regenerationConditions(313.15);
        Bathing.soak(player, comfortable, 1, now);
        Bathing.soak(player, regenerationConditions(310.15), 1, ++now);
        h.assertTrue(!player.hasEffect(MobEffects.REGENERATION), "Cooling below comfortable ends regeneration during a soak");
        Bathing.soak(player, comfortable, 1, ++now);
        Bathing.soak(player, comfortable, 1, ++now, true);
        h.assertTrue(!player.hasEffect(MobEffects.REGENERATION), "Moving to foot-depth water ends bath regeneration");

        Player hot = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(hot, regenerationConditions(315.15), Bathing.FULL_SOAK, now);
        Bathing.getOut(hot);
        h.assertTrue(hot.hasEffect(HSMobEffects.AFTERGLOW) && hot.hasEffect(MobEffects.ABSORPTION),
            "Hot sulfate water still grants its afterglow and absorption");
        cow.discard();
        villager.discard();
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bath_regeneration")
    public static void externalRegenerationSurvivesTemperatureChanges(GameTestHelper h) {
        var comfortable = regenerationConditions(313.15);
        var hot = regenerationConditions(315.15);
        long now = h.getLevel().getGameTime();
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        var cow = h.spawn(EntityType.COW, new BlockPos(3, 2, 2));
        // A preexisting potion, including a shorter/weaker effect, keeps its duration.
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 40, 0));
        Bathing.soak(player, comfortable, 1, now);
        Bathing.soak(player, hot, 1, now + 1);
        var potion = player.getEffect(MobEffects.REGENERATION);
        h.assertTrue(potion != null && potion.getDuration() == 40 && potion.getAmplifier() == 0, "Preexisting potion survives");
        player.removeEffect(MobEffects.REGENERATION);

        Bathing.soak(player, comfortable, 1, now + 2);
        Bathing.soakAnimal(cow, comfortable, 1, now + 2);
        // A beacon can apply a shorter ambient effect even while bath regeneration is active.
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 180, 0, true, true));
        cow.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 180, 0, true, true));
        Bathing.soak(player, hot, 1, now + 3);
        Bathing.soakAnimal(cow, hot, 1, now + 3);
        for (var entity : List.of(player, cow)) {
            var effect = entity.getEffect(MobEffects.REGENERATION);
            h.assertTrue(effect != null && effect.getDuration() == 180 && effect.getAmplifier() == 0 && effect.isAmbient(),
                "Beacon regeneration retains its own duration and level");
        }
        player.removeEffect(MobEffects.REGENERATION);
        Bathing.soak(player, comfortable, 1, now + 4);
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 1000, 2));
        Bathing.soak(player, hot, 1, now + 5);
        var stronger = player.getEffect(MobEffects.REGENERATION);
        h.assertTrue(stronger != null && stronger.getDuration() == 1000 && stronger.getAmplifier() == 2, "Stronger potion survives");
        cow.discard();
        h.succeed();
    }

    private static Bathing.Conditions regenerationConditions(double kelvin) {
        return new Bathing.Conditions(kelvin, true, Set.of(SpringType.SULFATE), Map.of(), false, false,
            BathHygiene.Quality.FRESH, 0, false);
    }

    @GameTest(template = "empty", batch = "bath_heat", timeoutTicks = 100)
    public static void waterTooHotScaldsAndALongSoakOverheats(GameTestHelper h) {
        buildBath(h);
        var mock = h.makeMockPlayer(GameType.SURVIVAL);
        h.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                var spout = spout(h);
                inlet(h, Direction.WEST).fill(water(9000, 323.15), IFluidHandler.FluidAction.EXECUTE);
                var conditions = spout.conditions();
                h.assertTrue(!conditions.therapeutic() && conditions.band() == Bathing.Band.SCALDING, "Plain water at 50 °C: " + conditions.band());
                float health = mock.getHealth();
                long now = h.getLevel().getGameTime();
                for (int tick = 0; tick < 40; tick += BathSpoutBlockEntity.SOAK_INTERVAL) {
                    Bathing.soak(mock, conditions, BathSpoutBlockEntity.SOAK_INTERVAL, now + tick);
                }
                h.assertTrue(mock.getHealth() < health, "Scalds: " + mock.getHealth() + " < " + health);
                h.assertTrue(!mock.hasEffect(MobEffects.REGENERATION), "Plain water does not regenerate");
                h.assertTrue(Bathing.scaldDamage(323.15) == 1 && Math.abs(Bathing.scaldDamage(363.15) - 10) < .001
                    && Bathing.scaldDamage(343.15) > 5 && Bathing.scaldDamage(343.15) < 6, "Half a heart at 50 °C, five hearts at 90 °C");
                Bathing.getOut(mock);
                h.assertTrue(!mock.hasEffect(HSMobEffects.AFTERGLOW), "and leaves no afterglow");

                var comfortable = new Bathing.Conditions(313.15, false, Set.of(), Map.of(), false, false, BathHygiene.Quality.FRESH, 0, false);
                Player bather = h.makeMockPlayer(GameType.SURVIVAL);
                Bathing.soak(bather, comfortable, Bathing.OVERHEAT_TICKS - 1, now);
                h.assertTrue(!bather.hasEffect(HSMobEffects.OVERHEATED), "Not yet overheated before six minutes");
                Bathing.soak(bather, comfortable, 1, now + 1);
                h.assertTrue(bather.hasEffect(HSMobEffects.OVERHEATED), "Overheated at six minutes at 40 °C");
                var cool = new Bathing.Conditions(305.15, false, Set.of(), Map.of(), false, false, BathHygiene.Quality.FRESH, 0, false);
                Player cold = h.makeMockPlayer(GameType.SURVIVAL);
                Bathing.soak(cold, cool, Bathing.OVERHEAT_TICKS * 4, now);
                h.assertTrue(!cold.hasEffect(HSMobEffects.OVERHEATED), "Cool water never overheats");
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "bath_overheat")
    public static void springTypesHaveTheirOwnEffects(GameTestHelper h) {
        long now = h.getLevel().getGameTime();
        var iron = new Bathing.Conditions(313.15, true, Set.of(SpringType.IRON), Map.of(), false, false, BathHygiene.Quality.FRESH, 0, false);
        Player first = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(first, iron, Bathing.FULL_SOAK, now);
        Bathing.getOut(first);
        h.assertTrue(first.hasEffect(MobEffects.HEALTH_BOOST) && !first.hasEffect(MobEffects.WATER_BREATHING), "Iron water boosts health");
        var iodine = new Bathing.Conditions(313.15, true, Set.of(SpringType.IODINE), Map.of(), false, false, BathHygiene.Quality.FRESH, 0, false);
        Player second = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(second, iodine, Bathing.FULL_SOAK, now);
        Bathing.getOut(second);
        h.assertTrue(second.hasEffect(MobEffects.WATER_BREATHING) && !second.hasEffect(MobEffects.HEALTH_BOOST), "Iodine water lets one breathe under water");
        var bicarbonate = bathed(h, SpringType.HYDROGEN_CARBONATE, false, Bathing.ROUGH_SKIN_TICKS + 10);
        h.assertTrue(bicarbonate.hasEffect(HSMobEffects.REFRESHED) && bicarbonate.getEffect(HSMobEffects.BEAUTY).getDuration() == Bathing.BEAUTY_TICKS,
            "Hydrogen carbonate water refreshes and is kind to the skin");
        for (var type : List.of(SpringType.ACIDIC, SpringType.SULFUR)) {
            var skin = bathed(h, type, false, Bathing.ROUGH_SKIN_TICKS);
            h.assertTrue(skin.getEffect(HSMobEffects.BEAUTY).getDuration() == Bathing.BEAUTY_TICKS && !skin.hasEffect(MobEffects.WEAKNESS), type + " is good for the skin");
            h.assertTrue(!skin.hasEffect(MobEffects.JUMP) && !skin.hasEffect(HSMobEffects.LIGHTNESS), type + " gives nothing else");
            var rough = bathed(h, type, false, Bathing.ROUGH_SKIN_TICKS + 10);
            h.assertTrue(!rough.hasEffect(HSMobEffects.BEAUTY) && rough.hasEffect(MobEffects.WEAKNESS), type + " roughens the skin of who stays too long");
        }
        h.assertTrue(bathed(h, SpringType.SULFUR, true, Bathing.FULL_SOAK).getEffect(HSMobEffects.LIGHTNESS).getAmplifier() == 0, "Hydrogen sulfide water lightens");
        var light = bathed(h, SpringType.CARBON_DIOXIDE, false, Bathing.FULL_SOAK);
        h.assertTrue(light.getEffect(HSMobEffects.LIGHTNESS).getAmplifier() == 1 && !light.hasEffect(MobEffects.MOVEMENT_SPEED) && !light.hasEffect(MobEffects.DIG_SPEED),
            "Carbon dioxide water lightens more, as one effect");
        h.succeed();
    }

    private static Player bathed(GameTestHelper h, SpringType type, boolean hydrogenSulfide, int ticks) {
        var conditions = new Bathing.Conditions(313.15, true, Set.of(type), Map.of(), false, hydrogenSulfide, BathHygiene.Quality.FRESH, 0, false);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Bathing.soak(player, conditions, ticks, h.getLevel().getGameTime());
        Bathing.getOut(player);
        return player;
    }

    /** Level II of 軽快 is Speed I and Haste I, and worlds saved with ほぐれ and ひんやり load them as the effects they were merged into. */
    @GameTest(template = "empty", batch = "bath_overheat")
    public static void mergedEffectsKeepWorking(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        var attributes = List.of(Attributes.MOVEMENT_SPEED, Attributes.BLOCK_BREAK_SPEED, Attributes.ATTACK_SPEED);
        var before = attributes.stream().map(player::getAttributeValue).toList();
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(HSMobEffects.LIGHTNESS, 200, 1));
        double[] faster = {1.2, 1.2, 1.1};
        for (int i = 0; i < faster.length; i++) {
            near(h, player.getAttributeValue(attributes.get(i)) / before.get(i), faster[i]);
        }
        player.removeEffect(HSMobEffects.LIGHTNESS);
        for (int i = 0; i < faster.length; i++) {
            near(h, player.getAttributeValue(attributes.get(i)) / before.get(i), 1);
        }
        for (var merged : Map.of("loosened", HSMobEffects.LIGHTNESS, "cooled", HSMobEffects.REFRESHED).entrySet()) {
            var saved = new net.minecraft.nbt.CompoundTag();
            saved.putString("id", net.createhotsprings.CreateHotSprings.MOD_ID + ":" + merged.getKey());
            saved.putInt("duration", 200);
            var loaded = net.minecraft.world.effect.MobEffectInstance.load(saved);
            h.assertTrue(loaded != null && loaded.is(merged.getValue()), merged.getKey() + " loads as " + loaded);
        }
        h.succeed();
    }

    private static void near(GameTestHelper h, double actual, double expected) {
        h.assertTrue(Math.abs(actual - expected) < 0.0001, "Expected " + expected + ", got " + actual);
    }

    @GameTest(template = "empty", batch = "bath_overheat")
    public static void overheatingStagesAtInclusiveBoundaries(GameTestHelper h) {
        var conditions = new Bathing.Conditions(313.15, true, Set.of(SpringType.SULFATE), Map.of(), false, false,
            BathHygiene.Quality.FRESH, 0, false);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        long now = h.getLevel().getGameTime();
        float health = player.getHealth();
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        h.assertTrue(conditions.overheatTicks() == 7200, "Comfortable water takes six minutes to overheat");
        Bathing.soak(player, conditions, 7199, now);
        h.assertTrue(!player.hasEffect(HSMobEffects.OVERHEATED) && !player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
            && !player.hasEffect(MobEffects.WEAKNESS) && !player.hasEffect(MobEffects.DIG_SLOWDOWN) && !player.hasEffect(MobEffects.CONFUSION),
            "No overheating effects one tick before I");
        Bathing.soak(player, conditions, 1, ++now);
        assertOverheatStage(h, player, 1);
        h.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed * 0.85) < 0.0001,
            "Only vanilla Slowness I reduces movement speed");
        Bathing.soak(player, conditions, 3599, ++now);
        assertOverheatStage(h, player, 1);
        Bathing.soak(player, conditions, 1, ++now);
        assertOverheatStage(h, player, 2);
        Bathing.soak(player, conditions, 3599, ++now);
        assertOverheatStage(h, player, 2);
        h.assertTrue(player.getHealth() == health && player.getEffect(MobEffects.REGENERATION).getAmplifier() == 1,
            "No overheating damage before III, and sulfate still regenerates at II");
        Bathing.soak(player, conditions, 1, ++now);
        assertOverheatStage(h, player, 3);
        h.assertTrue(player.getHealth() == health - 1 && !player.hasEffect(MobEffects.REGENERATION),
            "III starts with one damage and ends bath regeneration");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bath_overheat")
    public static void overheatingDamageCrossesElapsedSamplesAndStopsOnExit(GameTestHelper h) {
        var conditions = new Bathing.Conditions(313.15, true, Set.of(SpringType.ACIDIC, SpringType.SULFATE), Map.of(), false, false,
            BathHygiene.Quality.FRESH, 0, false);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        float health = player.getHealth();
        long now = h.getLevel().getGameTime();
        Bathing.soak(player, conditions, 14395, now);
        h.assertTrue(player.getHealth() == health, "No damage at the sample just before III");
        for (int tick = 10; tick <= 90; tick += 10) {
            // The mock is not world-ticked between these simulated samples.
            player.invulnerableTime = 0;
            Bathing.soak(player, conditions, 10, now + tick);
            h.assertTrue(player.getHealth() == health - (tick - 10) / 40 - 1,
                "III damage at elapsed samples crossing 14400, 14440 and 14480: " + tick);
            h.assertTrue(!player.hasEffect(MobEffects.REGENERATION), "No bath regeneration during III");
        }
        h.assertTrue(player.getPersistentData().getLong("chs_soak_debuff") == player.level().getGameTime() + 700,
            "Rough skin cannot shorten overheating protection");
        Bathing.getOut(player);
        assertOverheatStage(h, player, 3);
        float after = player.getHealth();
        player.invulnerableTime = 0;
        Bathing.soak(player, conditions, 10, now + 100);
        assertOverheatStage(h, player, 3);
        h.assertTrue(player.getHealth() == after, "A new soak cannot cleanse the debuffs or deal III damage from the previous soak");
        Bathing.getOut(player);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "bath_overheat")
    public static void overheatingKeepsTemperatureAndTonicityScales(GameTestHelper h) {
        double[] temperatures = { 305.15, 309.15, 313.15, 316.15, 319.15, 323.15 };
        double[] delays = { Double.POSITIVE_INFINITY, 14400, 7200, 3600, 1800, 1800 };
        for (int i = 0; i < temperatures.length; i++) {
            for (boolean hypertonic : new boolean[] { false, true }) {
                var conditions = new Bathing.Conditions(temperatures[i], false, Set.of(), Map.of(), hypertonic, false,
                    BathHygiene.Quality.FRESH, 0, false);
                h.assertTrue(conditions.overheatTicks() == delays[i] * (hypertonic ? 0.75 : 1), "Overheat delay for band " + i);
                if (i == 0) {
                    continue;
                }
                Player player = h.makeMockPlayer(GameType.SURVIVAL);
                long now = h.getLevel().getGameTime();
                int first = (int) Math.ceil(conditions.overheatTicks());
                int second = (int) Math.ceil(conditions.overheatTicks() * 1.5);
                int third = (int) Math.ceil(conditions.overheatTicks() * 2);
                Bathing.soak(player, conditions, first - 1, now);
                h.assertTrue(!player.hasEffect(HSMobEffects.OVERHEATED), "Just before I for band " + i);
                Bathing.soak(player, conditions, 1, ++now);
                assertOverheatStage(h, player, 1);
                Bathing.soak(player, conditions, second - first - 1, ++now);
                assertOverheatStage(h, player, 1);
                Bathing.soak(player, conditions, 1, ++now);
                assertOverheatStage(h, player, 2);
                Bathing.soak(player, conditions, third - second - 1, ++now);
                assertOverheatStage(h, player, 2);
                Bathing.soak(player, conditions, 1, ++now);
                assertOverheatStage(h, player, 3);
            }
        }
        var hypertonicHot = new Bathing.Conditions(319.15, false, Set.of(), Map.of(), true, false,
            BathHygiene.Quality.FRESH, 0, false);
        Player sampled = h.makeMockPlayer(GameType.SURVIVAL);
        long now = h.getLevel().getGameTime();
        Bathing.soak(sampled, hypertonicHot, 2020, now);
        assertOverheatStage(h, sampled, 1);
        Bathing.soak(sampled, hypertonicHot, 10, now + 10);
        assertOverheatStage(h, sampled, 2);
        h.succeed();
    }

    private static void assertOverheatStage(GameTestHelper h, Player player, int stage) {
        var marker = player.getEffect(HSMobEffects.OVERHEATED);
        h.assertTrue(marker != null && marker.getAmplifier() == stage - 1, "Overheating marker level " + stage);
        for (var effect : List.of(MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.DIG_SLOWDOWN)) {
            var active = player.getEffect(effect);
            h.assertTrue(active != null && active.getAmplifier() == 0, "Vanilla level I debuff " + effect + " at stage " + stage);
        }
        var nausea = player.getEffect(MobEffects.CONFUSION);
        h.assertTrue(stage == 1 ? nausea == null : nausea != null && nausea.getAmplifier() == 0, "Nausea from stage II onwards");
    }

    @GameTest(template = "empty", batch = "standalone_well", timeoutTicks = 120)
    public static void handStrokesFeedBathAndStop(GameTestHelper h) {
        buildBath(h);
        var well = SPOUT.west();
        var level = h.getLevel();
        var chunk = new net.minecraft.world.level.ChunkPos(h.absolutePos(well));
        var spring = SurveyGameTests.spring(level.dimension(), chunk, 41, false);
        net.createhotsprings.spring.SpringSources.get(level).place(chunk, java.util.Optional.of(spring));
        h.setBlock(well.below(2), Blocks.BEDROCK);
        h.setBlock(well.below(), Blocks.LIGHTNING_ROD);
        h.setBlock(well, HSBlocks.WELLHEAD.get());
        h.setBlock(well.above(), HSBlocks.WELL_HANDLE.get().defaultBlockState());
        h.runAfterDelay(5, () -> {
            h.assertTrue(spout(h).water().amount() == 0, "A well without strokes is idle");
            var wellhead = (net.createhotsprings.well.WellheadBlockEntity) h.getBlockEntity(well);
            int sent = wellhead.handPump(net.minecraft.core.Direction.UP);
            var bath = spout(h);
            h.assertTrue(sent > 0 && sent <= net.createhotsprings.well.WellheadBlockEntity.STROKE && bath.water().amount() == sent,
                "One stroke fills the bath by what it moved: " + sent + " / " + bath.water().amount());
            near(h, bath.water().kelvin(), 314.15, 0.25, "Water reaches the bath at spring temperature");
            h.runAfterDelay(15, () -> {
                h.assertTrue(bath.water().amount() == sent, "Without another stroke nothing more comes");
                assertBalanced(h, bath);
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "standalone_well", timeoutTicks = 80)
    public static void wellHandleStandsOnlyBesideAWellheadAndPumpsWhenUsed(GameTestHelper h) {
        var well = new net.minecraft.core.BlockPos(8, 2, 2);
        var level = h.getLevel();
        var chunk = new net.minecraft.world.level.ChunkPos(h.absolutePos(well));
        var spring = SurveyGameTests.spring(level.dimension(), chunk, 41, false);
        net.createhotsprings.spring.SpringSources.get(level).place(chunk, java.util.Optional.of(spring));
        h.setBlock(well.below(2), Blocks.BEDROCK);
        h.setBlock(well.below(), Blocks.LIGHTNING_ROD);
        h.setBlock(well, HSBlocks.WELLHEAD.get());
        var handle = HSBlocks.WELL_HANDLE.get().defaultBlockState();
        h.setBlock(well.above(), handle);
        var lonely = well.east(3);
        h.setBlock(lonely, handle);
        var tank = new net.minecraft.core.BlockPos(8, 2, 4);
        h.setBlock(tank, Blocks.STONE);
        h.runAfterDelay(3, () -> {
            h.assertTrue(h.getBlockState(well.above()).is(HSBlocks.WELL_HANDLE.get()), "A handle stays on top of a wellhead");
            h.assertTrue(!h.getBlockState(lonely).is(HSBlocks.WELL_HANDLE.get()) || h.getBlockState(lonely).canSurvive(level, h.absolutePos(lonely)) == false,
                "A handle with no wellhead behind it cannot stand");
            if (!net.createhotsprings.CreateHotSprings.hasCreate()) {
                h.assertTrue(level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, h.absolutePos(well), net.minecraft.core.Direction.NORTH) == null,
                    "Without Create the wellhead offers no fluid connection");
            }
            var wellhead = (net.createhotsprings.well.WellheadBlockEntity) h.getBlockEntity(well);
            h.assertTrue(wellhead.handPump(net.minecraft.core.Direction.UP) == 0, "Nothing stands beside to take water");
            Player player = h.makeMockPlayer(GameType.SURVIVAL);
            var hit = new net.minecraft.world.phys.BlockHitResult(h.absoluteVec(well.above().getCenter()), net.minecraft.core.Direction.UP, h.absolutePos(well.above()), false);
            h.getBlockState(well.above()).useWithoutItem(level, player, hit);
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "standalone_filter", timeoutTicks = 120)
    public static void filterUnderDrainNeedsPipes(GameTestHelper h) {
        buildBath(h);
        h.setBlock(DRAIN, HSBlocks.BATH_DRAIN.get());
        h.setBlock(DRAIN.below(), HSBlocks.BATH_FILTER.get());
        h.runAfterDelay(5, () -> {
            var bath = spout(h);
            bath.pour(hotSpringWater(chloride(h, 41), 2000, 314.15), IFluidHandler.FluidAction.EXECUTE);
            bath.soil(50, 0);
            var drain = (BathDrainBlockEntity) h.getBlockEntity(DRAIN);
            drain.setMode(DrainMode.DRAIN);
            h.runAfterDelay(25, () -> {
                h.assertTrue(bath.water().amount() == 2000 && bath.water().dirt() >= 49 && bath.water().circulatedShare() == 0, "No passive return beneath a drain");
                assertBalanced(h, bath);
                h.setBlock(DRAIN.below(), Blocks.AIR);
                h.runAfterDelay(12, () -> {
                    h.assertTrue(bath.water().amount() < 2000, "Open outlet drains by gravity");
                    assertBalanced(h, bath);
                    h.succeed();
                });
            });
        });
    }
}
