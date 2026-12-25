package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Set;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathFilterBlock;
import net.createhotsprings.bath.BathFilterBlockEntity;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathHygiene.Quality;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity.Label;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.bath.Drinking;
import net.createhotsprings.bath.EggCooking;
import net.createhotsprings.bath.NoticeBoardBlock;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.bath.Treatment;
import net.createhotsprings.item.YunohanaItem;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringType;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.Settling;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The additions of P4 (DESIGN.md 14): the circulation filter, bath covers, the notice board, the yunohana of the flumes, drinking spring
 * water, onsen eggs, foot baths and animals in the bath.
 */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class BathExtrasGameTests {
    private static final int CAPACITY = 9000;
    private static final int COLUMNS = 9;
    private static final double AIR = 288.15;
    private static final double BATH = 314.15;
    static final BlockPos SPOUT = new BlockPos(1, 2, 2);

    private static void near(GameTestHelper h, double actual, double expected, double tolerance, String what) {
        h.assertTrue(Math.abs(actual - expected) <= tolerance, what + ": " + actual + " (expected " + expected + ")");
    }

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

    static IFluidHandler inlet(GameTestHelper h) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(SPOUT), Direction.WEST);
    }

    static SpringData sulfur(GameTestHelper h) {
        return new SpringData(h.getLevel().dimension(), 1, 0, 371.15f, 7.0f, Map.of(Constituent.SODIUM, 120f, Constituent.CALCIUM, 30f,
            Constituent.HYDROGEN_CARBONATE, 250f, Constituent.CHLORIDE, 60f, Constituent.HYDROGEN_SULFIDE, 30f, Constituent.HYDROSULFIDE, 10f));
    }

    static SpringData iron(GameTestHelper h) {
        return new SpringData(h.getLevel().dimension(), 2, 0, 288.15f, 6.2f, Map.of(Constituent.CALCIUM, 60f, Constituent.FERROUS, 40f,
            Constituent.HYDROGEN_CARBONATE, 300f, Constituent.CARBON_DIOXIDE, 400f));
    }

    static SpringData carbonDioxide(GameTestHelper h) {
        return new SpringData(h.getLevel().dimension(), 3, 0, 290.15f, 6.0f, Map.of(Constituent.CALCIUM, 80f, Constituent.MAGNESIUM, 30f,
            Constituent.HYDROGEN_CARBONATE, 400f, Constituent.CARBON_DIOXIDE, 1500f));
    }

    static SpringData acidic(GameTestHelper h) {
        return new SpringData(h.getLevel().dimension(), 4, 0, 353.15f, 2.0f, Map.of(Constituent.HYDROGEN, 10f, Constituent.SULFATE, 900f,
            Constituent.CHLORIDE, 300f, Constituent.ALUMINIUM, 60f));
    }

    static SpringData simple(GameTestHelper h) {
        return new SpringData(h.getLevel().dimension(), 5, 0, 313.15f, 8.6f, Map.of(Constituent.SODIUM, 80f, Constituent.HYDROGEN_CARBONATE,
            150f, Constituent.METASILICIC_ACID, 50f));
    }

    /** Water as a bath's drain gives it: dirt and bacteria with it. */
    private static FluidStack drained(int amount, double dirt, double bacteria) {
        var stack = BathGameTests.water(amount, BATH);
        stack.set(HSComponents.TREATMENT.get(), Treatment.rounded(1, 0, dirt, bacteria, 0, BATH, 0));
        return stack;
    }

    @GameTest(template = "empty", batch = "extras_filter", timeoutTicks = 100)
    public static void theFilterTakesOutDirtButNotBacteriaAndClogs(GameTestHelper h) {
        var pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, HSBlocks.BATH_FILTER.get().defaultBlockState().setValue(BathFilterBlock.FACING, Direction.EAST));
        var filter = (BathFilterBlockEntity) h.getBlockEntity(pos);
        var level = h.getLevel();
        var in = level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.WEST);
        var out = level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.EAST);
        boolean recipe = level.getRecipeManager().byKey(CreateHotSprings.id("bath_filter")).isPresent();
        h.assertTrue(recipe == CreateHotSprings.hasCreate(), "Only Create enables the filter recipe");
        if (!CreateHotSprings.hasCreate()) {
            h.assertTrue(in == null && out == null, "Legacy filters have no fluid ports without Create");
            h.succeed();
            return;
        }
        h.assertTrue(in != null && out != null, "Water goes in at the back and out at the front");
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.NORTH) == null, "not at the sides");

        h.assertTrue(in.fill(drained(1000, 40, 20), IFluidHandler.FluidAction.EXECUTE) == 1000, "The filter takes bath water");
        var filtered = out.drain(1000, IFluidHandler.FluidAction.EXECUTE);
        var treatment = filtered.get(HSComponents.TREATMENT.get());
        near(h, treatment.dirt(), 40 * (1 - BathFilterBlockEntity.FILTER_SHARE), 0.05, "Clean sand takes out 60% of the dirt");
        near(h, treatment.bacteria(), 20, 0.01, "but none of the bacteria");
        near(h, filter.clogging(), 24.0 / BathFilterBlockEntity.MAX_LOAD, 1e-6, "and holds what it took out");

        var fresh = BathGameTests.water(500, 288.15);
        in.fill(fresh, IFluidHandler.FluidAction.EXECUTE);
        h.assertTrue(FluidStack.isSameFluidSameComponents(out.drain(500, IFluidHandler.FluidAction.EXECUTE), fresh),
            "Water that never was in a bath passes as it is");
        var lava = new FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 10);
        h.assertTrue(in.fill(lava, IFluidHandler.FluidAction.EXECUTE) == 0, "The filter rejects lava");

        while (filter.clogging() < BathFilterBlockEntity.BREEDING_LOAD + 0.25) {
            in.fill(drained(1000, 80, 0), IFluidHandler.FluidAction.EXECUTE);
            out.drain(1000, IFluidHandler.FluidAction.EXECUTE);
        }
        double clogging = filter.clogging();
        in.fill(drained(1000, 40, 10), IFluidHandler.FluidAction.EXECUTE);
        treatment = out.drain(1000, IFluidHandler.FluidAction.EXECUTE).get(HSComponents.TREATMENT.get());
        near(h, treatment.dirt(), 40 * (1 - BathFilterBlockEntity.FILTER_SHARE * (1 - clogging)), 0.1, "Clogged sand takes out less");
        h.assertTrue(treatment.bacteria() > 10 + 5, "and breeds bacteria into the water: " + treatment.bacteria());
        filter.backwash();
        h.assertTrue(filter.clogging() == 0, "Backwashing cleans the sand");
        h.succeed();
    }

    /**
     * A filter on the circulation keeps dirt down, but bacteria still grow in warm water: with water returned at 60 °C or with chlorine the
     * bath keeps good (DESIGN.md 11.3).
     */
    @GameTest(template = "empty", batch = "extras_circulation", timeoutTicks = 100)
    public static void aFilterOnTheCirculationKeepsTheDirtDown(GameTestHelper h) {
        var pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, HSBlocks.BATH_FILTER.get().defaultBlockState().setValue(BathFilterBlock.FACING, Direction.EAST));
        var filter = (BathFilterBlockEntity) h.getBlockEntity(pos);
        if (!CreateHotSprings.hasCreate()) {
            var dirty = drained(1000, 40, 20);
            var result = filter.filter(dirty, true);
            h.assertTrue(FluidStack.matches(dirty, result) && filter.clogging() == 0, "Standalone cannot clean bath water");
            h.succeed();
            return;
        }
        var spring = BathGameTests.chloride(h, 68);
        var plain = new BathWater();
        var filtered = new BathWater();
        var sterilised = new BathWater();
        for (var water : new BathWater[] {plain, filtered, sterilised}) {
            water.add(BathWater.Incoming.of(BathGameTests.hotSpringWater(spring, CAPACITY, BATH)).orElseThrow(), CAPACITY, CAPACITY);
        }
        var around = new BathHygiene.Surroundings(AIR, 1, false, COLUMNS, 1);
        // 4 mB a tick round the filter: the whole bath every 2250 ticks, a little over two hours of the game's day.
        int circulated = 4 * BathHygiene.INTERVAL;
        double plainDirt = 0;
        for (int tick = 0; tick < 40000; tick += BathHygiene.INTERVAL) {
            for (var water : new BathWater[] {plain, filtered, sterilised}) {
                water.addHeat((BATH - water.kelvin()) * water.heatCapacity(), false);
                BathHygiene.step(water, around, BathHygiene.INTERVAL);
            }
            for (var water : new BathWater[] {filtered, sterilised}) {
                var out = water.stack(circulated);
                water.remove(circulated);
                var back = filter.filter(out, true);
                if (water == sterilised) {
                    back = WaterTemperature.with(back, 335.15);
                }
                water.add(BathWater.Incoming.of(back).orElseThrow(), circulated, CAPACITY);
                if (filter.clogging() > 0.4) {
                    filter.backwash();
                }
            }
            if (tick == 20000) {
                plainDirt = plain.dirt();
                h.assertTrue(filtered.dirt() < plainDirt * 0.6, "The filter keeps the dirt down: " + filtered.dirt() + " against " + plainDirt);
            }
        }
        h.assertTrue(plain.quality() == Quality.ROTTEN, "Left alone the bath rots: " + plain.bacteria());
        h.assertTrue(filtered.bacteria() > sterilised.bacteria() * 3 + 2,
            "Filtering alone does not stop bacteria: " + filtered.bacteria() + " against " + sterilised.bacteria());
        h.assertTrue(sterilised.quality() == Quality.GOOD || sterilised.quality() == Quality.FRESH,
            "Filtered and returned at 60 °C the bath keeps: " + sterilised.dirt() + " " + sterilised.bacteria());
        h.assertTrue(sterilised.circulatedShare() > 0.5, "and is posted as circulated: " + sterilised.circulatedShare());
        h.succeed();
    }

    @GameTest(template = "empty", batch = "extras_cover", timeoutTicks = 100)
    public static void aCoverKeepsTheBathWarmAndClean(GameTestHelper h) {
        var open = new BathWater();
        var covered = new BathWater();
        var spring = carbonDioxide(h);
        for (var water : new BathWater[] {open, covered}) {
            water.add(BathWater.Incoming.of(BathGameTests.hotSpringWater(spring, CAPACITY, 315.15)).orElseThrow(), CAPACITY, CAPACITY);
        }
        for (int tick = 0; tick < 12000; tick += BathHygiene.INTERVAL) {
            BathHygiene.step(open, new BathHygiene.Surroundings(AIR, 1, false, COLUMNS, 0), BathHygiene.INTERVAL);
            BathHygiene.step(covered, new BathHygiene.Surroundings(AIR, 0, 1, false, COLUMNS, 0), BathHygiene.INTERVAL);
        }
        double openDrop = 315.15 - open.kelvin();
        double coveredDrop = 315.15 - covered.kelvin();
        h.assertTrue(coveredDrop < openDrop * 0.25, "A covered bath keeps its heat: " + coveredDrop + " against " + openDrop);
        h.assertTrue(covered.dirt() == 0 && open.dirt() > 0, "and takes no dirt from the sky: " + covered.dirt());
        h.assertTrue(covered.amount(Constituent.CARBON_DIOXIDE) > open.amount(Constituent.CARBON_DIOXIDE) * 2,
            "and keeps its carbon dioxide: " + covered.amount(Constituent.CARBON_DIOXIDE) + " against " + open.amount(Constituent.CARBON_DIOXIDE));

        // In the world: covers on the block above the water.
        buildBath(h);
        h.runAfterDelay(4, () -> {
            var spout = (BathSpoutBlockEntity) h.getBlockEntity(SPOUT);
            for (int x = 2; x <= 4; x++) {
                for (int z = 1; z <= 2; z++) {
                    h.setBlock(new BlockPos(x, 3, z), HSBlocks.BATH_COVER.get());
                }
            }
            spout.refreshShape();
            h.assertTrue(spout.shape().whole(), "Covers do not break the bath: " + spout.shape().problem());
            near(h, spout.coveredShare(), 6.0 / 9, 1e-9, "Six of nine columns are covered");
            near(h, spout.surroundings().coveredShare(), 6.0 / 9, 1e-9, "and the water knows it");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "extras_board", timeoutTicks = 100)
    public static void aNoticeBoardShowsTheSpringAndTheBath(GameTestHelper h) {
        buildBath(h);
        var wall = new BlockPos(3, 2, 5);
        var boardPos = new BlockPos(3, 2, 6);
        h.setBlock(wall.below(), Blocks.STONE);
        h.setBlock(wall, Blocks.STONE);
        h.setBlock(boardPos, HSBlocks.NOTICE_BOARD.get().defaultBlockState().setValue(NoticeBoardBlock.FACING, Direction.SOUTH));
        var spring = BathGameTests.chloride(h, 68);
        h.runAfterDelay(4, () -> {
            var spout = (BathSpoutBlockEntity) h.getBlockEntity(SPOUT);
            var board = (NoticeBoardBlockEntity) h.getBlockEntity(boardPos);
            inlet(h).fill(BathGameTests.hotSpringWater(spring, CAPACITY + 100, BATH), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(!spout.analyzed(), "Not analysed yet");
            board.post(spring);
            h.assertTrue(spout.analyzed(), "An analysis sheet on a board near the bath names the bath water");
            h.assertTrue(board.bath().isPresent() && board.bath().get().equals(h.absolutePos(SPOUT)), "The board found the bath");
            h.assertTrue(board.labels().equals(spout.labels()) && board.labels().contains(Label.SOURCE_FLOWING),
                "and shows its notices: " + board.labels());
            near(h, board.bathKelvin(), spout.water().kelvin(), 1e-9, "and its temperature");
            h.assertTrue(board.lines().size() >= 4, "Name, source, notices and the bath: " + board.lines());
            h.setBlock(wall, Blocks.AIR);
            h.assertBlockNotPresent(HSBlocks.NOTICE_BOARD.get(), boardPos);
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "extras_yunohana_flume", timeoutTicks = 300)
    public static void aFlumeRowGathersYunohanaAndKeepsSourceWater(GameTestHelper h) {
        var spring = sulfur(h);
        // Eight flumes in a row (the most that level connections allow), running east.
        var first = new BlockPos(0, 2, 2);
        for (int x = 0; x < 8; x++) {
            h.setBlock(first.east(x), HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        }
        var hot = BathGameTests.hotSpringWater(spring, 500, 371.15);
        var head = (ChannelEntity) h.getBlockEntity(first);
        h.assertTrue(head.fill(hot, 0, false) == 500, "The first flume takes the water");

        h.runAfterDelay(160, () -> {
            var last = (ChannelEntity) h.getBlockEntity(first.east(7));
            h.assertTrue(last.amount() > 0, "The water ran down to the last flume: " + last.amount());
            var held = last.amount() > 0 ? last : (ChannelEntity) h.getBlockEntity(first.east(6));
            var water = held.heldWater();
            var cooled = water.get(HSComponents.SPRING.get());
            double before = SpringClassification.of(spring).totalSulfur();
            double after = SpringClassification.of(cooled).totalSulfur();
            h.assertTrue(after < before * 0.9 && after > before * 0.3, "Some of the sulfur settled: " + before + " → " + after);
            h.assertTrue(WaterTemperature.kelvin(water) < 371.15, "and the water gave up some heat: " + WaterTemperature.kelvin(water));
            // Run through flumes, the water is neither added water nor heated.
            var incoming = BathWater.Incoming.of(water).orElseThrow();
            h.assertTrue(incoming.addedWater() == 0 && incoming.heated() == 0, "Flume water is neither added water nor heated: " + incoming.addedWater() + " " + incoming.heated());

            var gatherer = (ChannelEntity) h.getBlockEntity(first);
            h.assertTrue(gatherer.yunohana() == 0, "A little water leaves less than one yunohana");
            double settled = 0;
            int buckets = 0;
            while (settled < Settling.SULFUR_PER_YUNOHANA && buckets < 1000) {
                settled += Settling.pass(BathGameTests.hotSpringWater(spring, 1000, 371.15)).settled();
                buckets++;
            }
            h.assertTrue(buckets > 10 && buckets < 1000, "Sulfur water leaves a yunohana on the boards after " + buckets + " buckets");
            gatherer.previewDeposit(settled);
            h.assertTrue(gatherer.depositFraction() > 0, "which shows on the boards");
            var yunohana = gatherer.takeYunohana();
            h.assertTrue(yunohana.size() == 1 && yunohana.get(0).is(HSItems.YUNOHANA.get()) && yunohana.get(0).getCount() == 1, "and can be taken: " + yunohana);
            h.assertTrue(gatherer.yunohana() == 0, "and is gone from the boards");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "extras_yunohana_rake", timeoutTicks = 40)
    public static void onlyTheRakeGathersYunohana(GameTestHelper h) {
        var pos = new BlockPos(1, 2, 2);
        h.setBlock(pos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        var flume = (ChannelEntity) h.getBlockEntity(pos);
        flume.previewDeposit(Settling.SULFUR_PER_YUNOHANA * 3.0);
        h.assertTrue(flume.yunohana() == 3, "Three yunohana grew: " + flume.yunohana());
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var abs = h.absolutePos(pos);
        var hit = new net.minecraft.world.phys.BlockHitResult(abs.getCenter(), Direction.UP, abs, false);
        var state = h.getBlockState(pos);
        var empty = state.useWithoutItem(h.getLevel(), player, hit);
        h.assertTrue(flume.yunohana() == 3, "An empty hand takes nothing: " + empty);
        var rake = new net.minecraft.world.item.ItemStack(HSItems.YUNOHANA_RAKE.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, rake);
        state.useItemOn(rake, h.getLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        h.assertTrue(flume.yunohana() == 0, "The rake takes all of it: " + flume.yunohana());
        h.assertTrue(player.getInventory().countItem(HSItems.YUNOHANA.get()) == 3, "and the player gets three yunohana");
        h.assertTrue(rake.getDamageValue() == 1, "and the rake wears by one: " + rake.getDamageValue());
        h.succeed();
    }

    @GameTest(template = "empty", batch = "extras_yunohana", timeoutTicks = 100)
    public static void yunohanaIsABathAdditive(GameTestHelper h) {
        buildBath(h);
        var spring = BathGameTests.chloride(h, 68);
        h.runAfterDelay(4, () -> {
            var spout = (BathSpoutBlockEntity) h.getBlockEntity(SPOUT);
            inlet(h).fill(BathGameTests.hotSpringWater(spring, CAPACITY + 100, BATH), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(spout.labels().contains(Label.SOURCE_FLOWING), "Source flowing before");
            h.assertTrue(spout.addYunohana(), "A yunohana goes into the water");
            var labels = spout.labels();
            h.assertTrue(labels.contains(Label.BATH_ADDITIVE) && labels.contains(Label.FLOWING) && !labels.contains(Label.SOURCE_FLOWING),
                "A bath additive is posted, and the water is no longer source water only: " + labels);
            var analysis = spout.water().analysis().orElseThrow();
            near(h, SpringClassification.of(analysis).totalSulfur(), YunohanaItem.SULFUR_PER_ITEM * 1000 / CAPACITY, 0.01,
                "20 mg of sulfur in 9 kg of water");
            h.assertTrue(SpringClassification.of(analysis).types().contains(SpringType.SULFUR), "makes it a sulfur bath");
            h.assertTrue(spout.ledger().poured() == spout.water().amount() + spout.ledger().drained() + spout.ledger().toDrains()
                + spout.ledger().spilled(), "and adds no water");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "extras_drinking")
    public static void advancementsLoadAndTheCodeAwardedOnesCanBeGiven(GameTestHelper h) {
        var manager = h.getLevel().getServer().getAdvancements();
        for (var name : java.util.List.of("root", "survey", "well", "hand_pump", "sample", "analysis", "drink", "bad_water", "lightness",
            "flume", "shower", "yunohana", "beauty", "bath", "soak", "afterglow", "hinoki", "onsen_egg", "steamed_food", "vibra", "warmth", "refreshed",
            "overheated", "body_odor", "fragrance", "happiness", "all_effects", "all_bathed", "all_drunk", "sauna", "cold_plunge", "totonou", "aufguss", "three_sets", "towel", "chill", "bad_manners", "towel_on_head",
            "river_spring", "river_bath",
            "onsen_town", "hillside_town", "river_town", "all_towns", "banto_trade", "shopkeeper_trade", "yumori_trade", "town_regular",
            "hell_valley", "ryokan", "steam_feast", "yunohana_block", "spring_analyzer", "notice_board", "geyser", "steam_vent",
            "hydrothermal_vent", "hinoki_bath", "source_flow", "strong_spring", "multi_spring", "snow_bath", "moon_bath", "animal_bath",
            "mud_bath", "scalding_bath", "rotten_bath", "toji", "totonou_master")) {
            var advancement = manager.get(net.createhotsprings.CreateHotSprings.id(name));
            h.assertTrue(advancement != null, "The advancement " + name + " loads");
            h.assertTrue(advancement.value().parent().isPresent() == !name.equals("root"), "and only the root has no parent: " + name);
        }
        // Code awards the single criterion "c" of these; a bare mock player is not a server player and is left alone.
        for (var name : java.util.List.of(net.createhotsprings.registry.HSAdvancements.SOAK, net.createhotsprings.registry.HSAdvancements.DRINK,
            net.createhotsprings.registry.HSAdvancements.BAD_WATER, net.createhotsprings.registry.HSAdvancements.RIVER_SPRING,
            net.createhotsprings.registry.HSAdvancements.RIVER_BATH)) {
            h.assertTrue(manager.get(net.createhotsprings.CreateHotSprings.id(name)).value().criteria().containsKey("c"), "Awardable: " + name);
        }
        for (var name : java.util.List.of(net.createhotsprings.registry.HSAdvancements.ALL_BATHED, net.createhotsprings.registry.HSAdvancements.ALL_DRUNK)) {
            var criteria = manager.get(net.createhotsprings.CreateHotSprings.id(name)).value().criteria();
            for (var type : net.createhotsprings.spring.SpringType.values()) {
                h.assertTrue(criteria.containsKey((name.equals("all_bathed") ? "soak_" : "drink_") + type.id()), name + " has a criterion for " + type.id());
            }
            h.assertTrue(criteria.size() == net.createhotsprings.spring.SpringType.values().length, name + " has one criterion per spring type");
        }
        for (var name : java.util.List.of("geyser", "steam_vent", "hydrothermal_vent", "hinoki_bath", "source_flow", "strong_spring", "multi_spring", "snow_bath",
            "moon_bath", "animal_bath", "mud_bath", "scalding_bath", "rotten_bath", "toji", "totonou_master")) {
            h.assertTrue(manager.get(net.createhotsprings.CreateHotSprings.id(name)).value().criteria().containsKey("c"), "Awardable: " + name);
        }
        net.createhotsprings.registry.HSAdvancements.grant(h.makeMockPlayer(GameType.SURVIVAL), net.createhotsprings.registry.HSAdvancements.SOAK);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "extras_drinking")
    public static void tojiAndSaunaRoundsAreCounted(GameTestHelper h) {
        var data = new net.minecraft.nbt.CompoundTag();
        h.assertTrue(net.createhotsprings.bath.BathAdvancements.countDay(data, 0) == 1, "The first day counts");
        h.assertTrue(net.createhotsprings.bath.BathAdvancements.countDay(data, 0) == 1, "and only once");
        for (int day = 1; day < net.createhotsprings.bath.BathAdvancements.TOJI_DAYS; day++) {
            net.createhotsprings.bath.BathAdvancements.countDay(data, day);
        }
        h.assertTrue(data.getInt("toji_days") == net.createhotsprings.bath.BathAdvancements.TOJI_DAYS, "Seven days make a cure");
        for (int round = 1; round <= net.createhotsprings.sauna.Totonou.MASTER_ROUNDS; round++) {
            h.assertTrue(net.createhotsprings.sauna.Totonou.countRound(data) == round, "Round " + round);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "extras_advancements")
    public static void aBathAwardsTheAdvancementsOfItsKind(GameTestHelper h) {
        // Only a server player earns advancements, and Create and Cold Sweat cannot sync to the test's stand-in connection: this runs with -Pstandalone
        // alone.
        if (net.createhotsprings.CreateHotSprings.hasCreate() || net.createhotsprings.compat.ColdSweat.isLoaded()) {
            h.succeed();
            return;
        }
        var player = h.makeMockServerPlayerInLevel();
        var water = new Bathing.Conditions(313.15, true, Set.of(net.createhotsprings.spring.SpringType.CHLORIDE),
            Map.of(net.createhotsprings.spring.SpringType.CHLORIDE, 8.0), false, false, BathHygiene.Quality.FRESH, 0, true);
        net.createhotsprings.bath.BathAdvancements.check(h.getLevel(), player, water, true, false, true);
        var manager = h.getLevel().getServer().getAdvancements();
        for (var name : java.util.List.of("hinoki_bath", "animal_bath", "source_flow", "strong_spring")) {
            h.assertTrue(player.getAdvancements().getOrStartProgress(manager.get(net.createhotsprings.CreateHotSprings.id(name))).isDone(),
                "Awarded: " + name);
        }
        for (var name : java.util.List.of("multi_spring", "mud_bath", "rotten_bath", "scalding_bath", "toji")) {
            h.assertTrue(!player.getAdvancements().getOrStartProgress(manager.get(net.createhotsprings.CreateHotSprings.id(name))).isDone(),
                "Not awarded: " + name);
        }
        h.getLevel().getServer().getPlayerList().remove(player);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "extras_drinking")
    public static void drinkingSpringWaterFollowsTheDrinkingIndications(GameTestHelper h) {
        Player iron = h.makeMockPlayer(GameType.SURVIVAL);
        Drinking.drink(iron, iron(h), null);
        h.assertTrue(iron.hasEffect(MobEffects.HEALTH_BOOST), "Iron water boosts health");

        Player stomach = h.makeMockPlayer(GameType.SURVIVAL);
        stomach.getFoodData().setFoodLevel(10);
        stomach.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.HUNGER, 600));
        Drinking.drink(stomach, carbonDioxide(h), null);
        h.assertTrue(stomach.getFoodData().getFoodLevel() == 10 + Drinking.STOMACH_FOOD, "Carbon dioxide water fills the stomach");
        h.assertTrue(!stomach.hasEffect(MobEffects.HUNGER), "and settles it");
        var comfortable = new Bathing.Conditions(313.15, false, Set.of(), Map.of(), false, false,
            BathHygiene.Quality.FRESH, 0, false);
        Bathing.soak(stomach, comfortable, 10800, h.getLevel().getGameTime());
        Bathing.getOut(stomach);
        Drinking.drink(stomach, carbonDioxide(h), null);
        h.assertTrue(stomach.hasEffect(MobEffects.CONFUSION), "Drinking cannot cleanse nausea from overheating II");

        Player light = h.makeMockPlayer(GameType.SURVIVAL);
        Drinking.drink(light, sulfur(h), null);
        h.assertTrue(light.hasEffect(HSMobEffects.LIGHTNESS), "Sulfur water gives lightness");

        Player sour = h.makeMockPlayer(GameType.SURVIVAL);
        Drinking.drink(sour, acidic(h), null);
        h.assertTrue(sour.hasEffect(MobEffects.CONFUSION) && sour.getActiveEffects().size() == 1, "Water below pH 3 only upsets the stomach");

        Player plain = h.makeMockPlayer(GameType.SURVIVAL);
        Drinking.drink(plain, simple(h), null);
        h.assertTrue(plain.getActiveEffects().isEmpty(), "A simple spring has no drinking indication");

        Player sick = h.makeMockPlayer(GameType.SURVIVAL);
        Drinking.drink(sick, iron(h), Treatment.rounded(0, 0, 50, 80, 0, BATH, 0));
        h.assertTrue(sick.hasEffect(MobEffects.POISON) && !sick.hasEffect(MobEffects.HEALTH_BOOST), "Rotten bath water poisons");

        // Bath water: clean water gives a short effect, slightly dirty water sometimes upsets the stomach, dirty water always does and poisons.
        Player clean = h.makeMockPlayer(GameType.SURVIVAL);
        Drinking.drink(clean, iron(h), Treatment.rounded(0, 0, 5, 0, 0, BATH, 0));
        int full = iron.getEffect(MobEffects.HEALTH_BOOST).getDuration();
        near(h, clean.getEffect(MobEffects.HEALTH_BOOST).getDuration(), full * Drinking.BATH_SHARE, 2, "Clean bath water gives a short effect");
        h.assertTrue(!clean.hasEffect(MobEffects.CONFUSION) && !clean.hasEffect(MobEffects.POISON), "and does no harm");

        int upset = 0;
        for (int i = 0; i < 200; i++) {
            Player slight = h.makeMockPlayer(GameType.SURVIVAL);
            Drinking.drink(slight, iron(h), Treatment.rounded(0, 0, 15, 0, 0, BATH, 0));
            h.assertTrue(!slight.hasEffect(MobEffects.POISON), "Slightly dirty water does not poison");
            upset += slight.hasEffect(MobEffects.CONFUSION) ? 1 : 0;
        }
        h.assertTrue(upset > 10 && upset < 80, "Slightly dirty water upsets the stomach now and then: " + upset + " of 200");

        Player murky = h.makeMockPlayer(GameType.SURVIVAL);
        Drinking.drink(murky, iron(h), Treatment.rounded(0, 0, 35, 0, 0, BATH, 0));
        h.assertTrue(murky.hasEffect(MobEffects.POISON) && murky.hasEffect(MobEffects.CONFUSION) && !murky.hasEffect(MobEffects.HEALTH_BOOST),
            "Dirty water always upsets the stomach and poisons");

        // Drunk from the bottle: the bottle comes back and the next waits a minute.
        Player drinker = h.makeMockPlayer(GameType.SURVIVAL);
        var sample = new ItemStack(HSItems.HOT_SPRING_SAMPLE.get());
        sample.set(HSComponents.SPRING.get(), iron(h));
        var left = sample.finishUsingItem(h.getLevel(), drinker);
        h.assertTrue(left.is(Items.GLASS_BOTTLE), "The bottle comes back: " + left);
        h.assertTrue(drinker.getCooldowns().isOnCooldown(HSItems.HOT_SPRING_SAMPLE.get()), "and the next bottle waits");
        h.assertTrue(Drinking.result(iron(h), null) == Drinking.Result.BLOOD && Drinking.result(acidic(h), null) == Drinking.Result.TOO_ACIDIC,
            "The tooltip tells what drinking does");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "extras_eggs", timeoutTicks = 100)
    public static void eggsCookInHotWater(GameTestHelper h) {
        buildBath(h);
        var spring = BathGameTests.chloride(h, 68);
        h.runAfterDelay(4, () -> {
            var spout = (BathSpoutBlockEntity) h.getBlockEntity(SPOUT);
            inlet(h).fill(BathGameTests.hotSpringWater(spring, CAPACITY, 340.15), IFluidHandler.FluidAction.EXECUTE);
            var onsen = h.spawnItem(Items.EGG, 3.5f, 2.2f, 2.5f);
            onsen.setNoGravity(true);
            var shape = spout.shape();
            double surface = shape.surface(spout.water().amount());
            h.assertTrue(EggCooking.inWater(onsen, shape, surface), "The egg lies in the water");
            EggCooking.cook(h.getLevel(), shape, surface, 340.15, EggCooking.COOK_TICKS - 20);
            h.assertTrue(onsen.getItem().is(Items.EGG), "Not yet");
            EggCooking.cook(h.getLevel(), shape, surface, 340.15, 20);
            h.assertTrue(onsen.getItem().is(HSItems.ONSEN_EGG.get()), "A minute at 67 °C makes an onsen egg: " + onsen.getItem());
            EggCooking.cook(h.getLevel(), shape, surface, 345.15, EggCooking.COOK_TICKS);
            h.assertTrue(onsen.getItem().is(HSItems.BOILED_EGG.get()), "Left in 72 °C water it boils hard: " + onsen.getItem());

            var cool = h.spawnItem(Items.EGG, 2.5f, 2.2f, 1.5f);
            cool.setNoGravity(true);
            EggCooking.cook(h.getLevel(), shape, surface, 330.15, EggCooking.COOK_TICKS * 3);
            h.assertTrue(cool.getItem().is(Items.EGG), "Below 65 °C an egg does not cook");
            EggCooking.cook(h.getLevel(), shape, surface, 353.15, EggCooking.COOK_TICKS);
            h.assertTrue(cool.getItem().is(HSItems.BOILED_EGG.get()), "At 80 °C it boils hard: " + cool.getItem());
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "extras_foot_bath", timeoutTicks = 100)
    public static void aFootBathIsShallowAndGentle(GameTestHelper h) {
        buildBath(h);
        var spring = BathGameTests.chloride(h, 68);
        h.runAfterDelay(4, () -> {
            var spout = (BathSpoutBlockEntity) h.getBlockEntity(SPOUT);
            spout.setFootBath(true);
            h.assertTrue(spout.footBath() && spout.capacity() == Math.round(CAPACITY * BathSpoutBlockEntity.FOOT_BATH_LEVEL),
                "A foot bath holds water 0.4 deep: " + spout.capacity());
            inlet(h).fill(BathGameTests.hotSpringWater(spring, CAPACITY, BATH), IFluidHandler.FluidAction.EXECUTE);
            h.assertTrue(spout.water().amount() == spout.capacity(), "and lets the rest overflow");
            var ledger = spout.ledger();
            h.assertTrue(ledger.poured() == spout.water().amount() + ledger.drained() + ledger.toDrains() + ledger.spilled(),
                "Every millibucket is accounted for: " + ledger);

            Player player = h.makeMockPlayer(GameType.SURVIVAL);
            var inside = h.absolutePos(new BlockPos(3, 2, 2));
            player.setPos(inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5);
            double depth = spout.depth(player, spout.shape().surface(spout.water().amount()));
            near(h, depth, BathSpoutBlockEntity.FOOT_BATH_LEVEL, 1e-6, "The water stands 0.4 over the feet");
            h.assertTrue(!spout.inWater(player, spout.shape().surface(spout.water().amount())), "which is not a full bath");

            var conditions = spout.conditions();
            long now = h.getLevel().getGameTime();
            Bathing.soak(player, conditions, BathSpoutBlockEntity.SOAK_INTERVAL, now, true);
            h.assertTrue(!player.hasEffect(MobEffects.REGENERATION), "A foot bath does not regenerate");
            float health = player.getHealth();
            Bathing.soak(player, conditions, 30000, now + BathSpoutBlockEntity.SOAK_INTERVAL, true);
            h.assertTrue(!player.hasEffect(HSMobEffects.OVERHEATED) && !player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                && !player.hasEffect(MobEffects.WEAKNESS) && !player.hasEffect(MobEffects.DIG_SLOWDOWN)
                && !player.hasEffect(MobEffects.CONFUSION) && player.getHealth() == health, "nor overheat, however long");
            Bathing.getOut(player);
            Player bather = h.makeMockPlayer(GameType.SURVIVAL);
            Bathing.soak(bather, conditions, Bathing.FULL_SOAK, now, false);
            Bathing.getOut(bather);
            var afterglow = player.getEffect(HSMobEffects.AFTERGLOW);
            int full = bather.getEffect(HSMobEffects.AFTERGLOW).getDuration();
            h.assertTrue(afterglow != null && Math.abs(afterglow.getDuration() - full * Bathing.FOOT_BATH) <= 1,
                "It leaves half the afterglow: " + (afterglow == null ? "none" : afterglow.getDuration()) + " against " + full);

            spout.setFootBath(false);
            h.assertTrue(spout.capacity() == CAPACITY, "Set back, the bath holds its full");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "extras_animals", timeoutTicks = 200)
    public static void animalsBatheToo(GameTestHelper h) {
        buildBath(h);
        var spring = BathGameTests.chloride(h, 68);
        h.runAfterDelay(4, () -> {
            inlet(h).fill(BathGameTests.hotSpringWater(spring, CAPACITY, BATH), IFluidHandler.FluidAction.EXECUTE);
            var cow = h.spawn(EntityType.COW, new BlockPos(3, 2, 2));
            cow.setNoAi(true);
            cow.setHealth(5);
            h.runAfterDelay(30, () -> {
                h.assertTrue(cow.hasEffect(MobEffects.REGENERATION) && cow.getHealth() > 5, "A cow in a comfortable therapeutic bath regains health");
                var spout = (BathSpoutBlockEntity) h.getBlockEntity(SPOUT);
                near(h, spout.surroundings().bathers(), 1, 1e-9, "and counts as a bather for the dirt");
                spout.drain(CAPACITY, IFluidHandler.FluidAction.EXECUTE);
                inlet(h).fill(BathGameTests.hotSpringWater(spring, CAPACITY, 316.15), IFluidHandler.FluidAction.EXECUTE);
                h.runAfterDelay(20, () -> {
                    h.assertTrue(!cow.hasEffect(MobEffects.REGENERATION), "Heating the bath ends the cow's regeneration");
                    spout.drain(CAPACITY, IFluidHandler.FluidAction.EXECUTE);
                    inlet(h).fill(BathGameTests.hotSpringWater(spring, CAPACITY, BATH), IFluidHandler.FluidAction.EXECUTE);
                    h.runAfterDelay(20, () -> {
                        h.assertTrue(cow.hasEffect(MobEffects.REGENERATION), "Comfortable water regenerates it again");
                        spout.soil(60, 90);
                        h.runAfterDelay(20, () -> {
                            h.assertTrue(cow.hasEffect(MobEffects.POISON) && !cow.hasEffect(MobEffects.REGENERATION), "Rotten water poisons it");
                            h.succeed();
                        });
                    });
                });
            });
        });
    }
}
