package net.createhotsprings.gametest;

import java.util.Map;
import java.util.Optional;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.bath.MineralDeposit;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.flow.Settling;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class MineralDepositGameTests {
    @GameTest(template = "empty")
    public static void mineralFilmIsVisualOnly(GameTestHelper h) {
        var source = new SpringData(h.getLevel().dimension(), 0, 0, 315.15f, 7f,
            Map.of(Constituent.FERROUS, 12f, Constituent.FERRIC, 8f));
        var water = new BathWater();
        water.add(new BathWater.Incoming(Optional.of(source), 315.15, 0, 0, false, 0, 0, 0, false, 0), 1000, 1000);
        var before = water.save();
        var film = new MineralDeposit();
        film.expose(water, 2300);
        h.assertTrue(film.stage() == 0, "No premature stain");
        var tag = new CompoundTag();
        tag.putDouble("Deposit", 160);
        film.save(tag);
        film = new MineralDeposit();
        film.load(tag);
        h.assertTrue(film.expose(water, 100) && film.color() == 0xBE6034, "Saved iron exposure");
        h.assertTrue(film.expose(water, 9600) && film.stage() == 2, "Second stage");
        h.assertTrue(film.expose(water, 24000) && film.stage() == 3, "Final stage");
        h.assertTrue(before.equals(water.save()), "Volume, chemistry and temperature unchanged");
        film.save(tag);
        h.assertTrue(tag.getDouble("Deposit") == 160, "Harvestable yunohana unchanged");
        var legacy = new CompoundTag();
        legacy.putDouble("Deposit", 160);
        film.load(legacy);
        h.assertTrue(film.stage() == 0, "Old channels start clean");
        film.expose(new SpringData(h.getLevel().dimension(), 0, 0, 315.15f, 7f,
            Map.of(Constituent.HYDROGEN_SULFIDE, 8f)), 1200);
        h.assertTrue(film.color() == 0xF1CD55, "Sulfur tint");
        film.load(legacy);
        film.expose(new SpringData(h.getLevel().dimension(), 0, 0, 315.15f, 7f,
            Map.of(Constituent.CALCIUM, 40f, Constituent.HYDROGEN_CARBONATE, 122f)), 2400);
        h.assertTrue(film.color() == 0xF8F2DD, "Carbonate tint");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void ancientScaleIsHeaviestAndNeverChanges(GameTestHelper h) {
        var dimension = h.getLevel().dimension();
        var thin = new SpringData(dimension, 0, 0, 315.15f, 7f, Map.of(Constituent.SODIUM, 40f));
        var sulfur = new SpringData(dimension, 0, 0, 315.15f, 7f, Map.of(Constituent.HYDROGEN_SULFIDE, 30f, Constituent.FERROUS, 60f));
        var film = new MineralDeposit();
        h.assertTrue(film.settle(thin) && film.color() == 0xF8F2DD, "Even thin water leaves white scale");
        film = new MineralDeposit();
        h.assertTrue(!film.settle(null) && film.settle(sulfur), "Only a spring leaves scale");
        h.assertTrue(film.stage() == 3 && film.strength() == 1 && film.color() == 0xF1CD55, "The strongest mineral gives the colour, beyond the cap");
        var tag = new CompoundTag();
        film.save(tag);
        film = new MineralDeposit();
        film.load(tag);
        h.assertTrue(film.ancient() && film.stage() == 3 && film.strength() == 1, "Saved");
        h.assertTrue(!film.settle(thin) && !film.expose(thin, 100000) && film.strength() == 1 && film.color() == 0xF1CD55, "It no longer changes");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void mineralStrengthFollowsWaterAfterMaturity(GameTestHelper h) {
        var dimension = h.getLevel().dimension();
        var minerals = Map.of(Constituent.FERROUS, 20f);
        SpringData clear = new SpringData(dimension, 0, 0, 315.15f, 7f, minerals);
        SpringData cloudy = clear;
        for (int x = 1; x < 256; x++) {
            var candidate = new SpringData(dimension, x, 0, 315.15f, 7f, minerals);
            float strength = BathWaterColor.turbidity(candidate);
            if (strength < BathWaterColor.turbidity(clear)) {
                clear = candidate;
            }
            if (strength > BathWaterColor.turbidity(cloudy)) {
                cloudy = candidate;
            }
        }
        var film = new MineralDeposit();
        h.assertTrue(BathWaterColor.turbidity(clear) < 0.1f && BathWaterColor.turbidity(cloudy) > 0.9f,
            "Sources span the existing turbidity range");
        film.expose(clear, 2400);
        film.expose(clear, 9600);
        film.expose(clear, 24000);
        h.assertTrue(film.stage() == 3 && film.strength() == BathWaterColor.turbidity(clear), "Clear mature film");
        h.assertTrue(!film.expose(clear, 100), "Same mature source needs no update");

        var water = new BathWater();
        water.add(new BathWater.Incoming(Optional.of(cloudy), 315.15, 0, 0, false, 0, 0, 0, false, 0), 1000, 1000);
        var before = water.save();
        h.assertTrue(film.expose(water, 100) && film.strength() == BathWaterColor.turbidity(cloudy), "Cloudy water darkens mature film");
        h.assertTrue(film.stage() == 3 && film.color() == 0xBE6034, "Final stage and material colour stay fixed");
        h.assertTrue(!film.expose(water, 100) && before.equals(water.save()), "Same bath does not update or change water");
        h.assertTrue(!film.expose(new BathWater(), 100) && !film.expose((SpringData) null, 100), "Dry film needs no update");
        h.assertTrue(film.strength() == BathWaterColor.turbidity(cloudy), "Dry film keeps its opacity");

        var registries = h.getLevel().registryAccess();
        var channel = new ChannelEntity(BlockPos.ZERO, HSBlocks.FLUME.get().defaultBlockState());
        var nozzle = new NozzleEntity(BlockPos.ZERO, HSBlocks.SHOWER_SPOUT.get().defaultBlockState());
        var bath = new BathSpoutBlockEntity(BlockPos.ZERO, HSBlocks.BATH_SPOUT.get().defaultBlockState());
        var tag = new CompoundTag();
        film.save(tag);
        channel.deposit().load(tag);
        nozzle.deposit().load(tag);
        bath.deposit().load(tag);
        for (var state : java.util.List.of(channel, nozzle, bath)) {
            for (var saved : java.util.List.of(state.saveWithoutMetadata(registries), state.getUpdateTag(registries))) {
                var restored = new MineralDeposit();
                restored.load(saved);
                h.assertTrue(restored.stage() == 3 && restored.strength() == film.strength(),
                    "Block entity save and update tags keep mature film opacity");
            }
        }

        var old = tag.getCompound("MineralDeposit");
        old.remove("Strength");
        film.load(tag);
        h.assertTrue(film.strength() == 0.4f && film.stage() == 3, "Legacy film keeps a medium opacity");
        h.assertTrue(film.exposeFlow(null, 100) && film.strength() == 0, "Plain flowing water is clear");
        h.assertTrue(!film.exposeFlow(null, 100), "Repeated clear water needs no update");
        h.assertTrue(film.expose(cloudy, 100) && film.expose(clear, 100), "Mature film follows spring changes in both directions");
        h.succeed();
    }

    private static final int MATURE = 2400 + 9600 + 24000;

    private static SpringData iron(GameTestHelper h) {
        return new SpringData(h.getLevel().dimension(), 0, 0, 315.15f, 7f, Map.of(Constituent.FERROUS, 20f));
    }

    private static void mature(GameTestHelper h, MineralDeposit deposit) {
        for (int i = 0; i < MATURE / 1200; i++) {
            deposit.expose(iron(h), 1200);
        }
        h.assertTrue(deposit.stage() == 3, "The heaviest crust: " + deposit.stage());
    }

    private static InteractionResult scrape(GameTestHelper h, Player player, BlockPos pos) {
        var abs = h.absolutePos(pos);
        var hit = new BlockHitResult(abs.getCenter(), Direction.UP, abs, false);
        return player.getMainHandItem().onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    private static Player scraper(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.MINERAL_SCRAPER.get()));
        return player;
    }

    @GameTest(template = "empty")
    public static void scrapedCrustTakesAsLongToComeBack(GameTestHelper h) {
        var film = new MineralDeposit();
        h.assertTrue(!film.scrape(), "Nothing to take off a clean board");
        mature(h, film);
        h.assertTrue(film.scrape() && film.stage() == 2, "One stage at a time");
        var tag = new CompoundTag();
        film.save(tag);
        film = new MineralDeposit();
        film.load(tag);
        film.expose(iron(h), 23900);
        h.assertTrue(film.stage() == 2, "The last stage takes its 24000 ticks again");
        h.assertTrue(film.expose(iron(h), 100) && film.stage() == 3, "and then it is back");
        h.assertTrue(film.scrape() && film.scrape() && film.scrape() && film.stage() == 0 && !film.scrape(), "Clean after three strokes");
        var clean = new CompoundTag();
        film.save(clean);
        h.assertTrue(clean.isEmpty(), "and as good as new: " + clean);
        film.expose(iron(h), 2300);
        h.assertTrue(film.stage() == 0 && film.expose(iron(h), 100) && film.stage() == 1, "It starts from nothing");
        // A crust set by a command or an older version, with no exposure kept.
        var bare = new CompoundTag();
        var data = new CompoundTag();
        data.putInt("Stage", 3);
        data.putInt("Color", 0xF1CD55);
        bare.put("MineralDeposit", data);
        film.load(bare);
        h.assertTrue(film.scrape() && film.stage() == 2 && film.color() == 0xF1CD55, "It keeps its colour");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void scraperCleansFlumesAndOutlets(GameTestHelper h) {
        var player = scraper(h);
        var tool = player.getMainHandItem();
        var flumePos = new BlockPos(1, 2, 2);
        var spoutPos = new BlockPos(4, 3, 2);
        h.setBlock(flumePos, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        h.setBlock(spoutPos, HSBlocks.SHOWER_SPOUT.get().defaultBlockState());
        var flume = (ChannelEntity) h.getBlockEntity(flumePos);
        var spout = (NozzleEntity) h.getBlockEntity(spoutPos);
        h.assertTrue(scrape(h, player, flumePos).consumesAction() && tool.getDamageValue() == 0, "A clean flume does not wear the scraper");
        mature(h, flume.deposit());
        mature(h, spout.deposit());
        flume.previewDeposit(Settling.SULFUR_PER_YUNOHANA * 3.0);
        flume.setCovered(true);
        scrape(h, player, flumePos);
        h.assertTrue(flume.deposit().stage() == 3 && tool.getDamageValue() == 0, "The lid is in the way");
        flume.setCovered(false);
        for (int stage = 2; stage >= 0; stage--) {
            scrape(h, player, flumePos);
            h.assertTrue(flume.deposit().stage() == stage && tool.getDamageValue() == 3 - stage, "A stage and a use: " + flume.deposit().stage());
        }
        h.assertTrue(flume.yunohana() == 3, "The yunohana stay for the rake");
        h.assertTrue(spout.deposit().stage() == 3, "Only what is scraped comes clean");
        scrape(h, player, spoutPos);
        h.assertTrue(spout.deposit().stage() == 2 && tool.getDamageValue() == 4, "An outlet too");
        var restored = new MineralDeposit();
        restored.load(spout.getUpdateTag(h.getLevel().registryAccess()));
        h.assertTrue(restored.stage() == 2, "Clients are told");
        h.assertTrue(tool.getItem().isValidRepairItem(tool, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT)), "Mended with iron");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "mineral_scraper_bath", timeoutTicks = 60)
    public static void scraperCleansAWholeBathButNotAnAncientOne(GameTestHelper h) {
        var player = scraper(h);
        var tool = player.getMainHandItem();
        BathExtrasGameTests.buildBath(h);
        h.setBlock(new BlockPos(8, 2, 2), net.minecraft.world.level.block.Blocks.STONE_BRICKS);
        h.runAfterDelay(4, () -> {
            var bath = (BathSpoutBlockEntity) h.getBlockEntity(BathExtrasGameTests.SPOUT);
            h.assertTrue(bath.shape().whole(), "A bath");
            BathExtrasGameTests.inlet(h).fill(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 68), 5000, 314.15),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            var before = bath.water().save();
            var wall = new BlockPos(3, 2, 0);
            h.assertTrue(scrape(h, player, wall) == InteractionResult.PASS, "A clean wall is an ordinary block");
            mature(h, bath.deposit());
            h.assertTrue(scrape(h, player, new BlockPos(8, 2, 2)) == InteractionResult.PASS && bath.deposit().stage() == 3, "Nor is a block apart from it");
            h.assertTrue(scrape(h, player, wall).consumesAction() && bath.deposit().stage() == 2, "Its wall is scraped");
            h.assertTrue(scrape(h, player, new BlockPos(3, 1, 1)).consumesAction() && bath.deposit().stage() == 1, "its floor");
            h.assertTrue(scrape(h, player, BathExtrasGameTests.SPOUT).consumesAction() && bath.deposit().stage() == 0, "and its spout");
            h.assertTrue(tool.getDamageValue() == 3, "Three uses: " + tool.getDamageValue());
            h.assertTrue(before.equals(bath.water().save()), "The water is as it was");
            bath.deposit().settle(iron(h));
            h.assertTrue(scrape(h, player, wall).consumesAction() && bath.deposit().stage() == 3 && tool.getDamageValue() == 3,
                "The crust of ages does not come off, nor wear the scraper");
            h.succeed();
        });
    }
}
