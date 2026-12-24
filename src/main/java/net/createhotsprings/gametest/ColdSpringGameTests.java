package net.createhotsprings.gametest;

import java.util.List;
import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.compat.ColdSweat;
import net.createhotsprings.flow.ColdSpring;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.item.SpringWaterReading;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringGenerator;
import net.createhotsprings.spring.SpringType;
import net.createhotsprings.town.BantoTrades;
import net.createhotsprings.worldgen.ColdSpringFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Cold mineral springs in mountainsides, the water bottled there, and the cider made of it. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ColdSpringGameTests {
    private static final BlockPos VENT = new BlockPos(4, 4, 2);

    private ColdSpringGameTests() { }

    @GameTest(template = "empty")
    public static void theWaterIsColdAndTheSameEveryTime(GameTestHelper h) {
        for (int i = 0; i < 1000; i++) {
            var chunk = new ChunkPos(i * 3 - 900, 200 - i);
            var spring = SpringGenerator.mountainColdSpring(9L, Level.OVERWORLD, chunk);
            h.assertTrue(spring.equals(SpringGenerator.mountainColdSpring(9L, Level.OVERWORLD, chunk)), "Same world, same spring");
            double celsius = spring.sourceKelvin() - 273.15;
            h.assertTrue(celsius > 3.9 && celsius <= 10.001, "At most 10 °C: " + celsius);
            h.assertTrue(SpringClassification.of(spring).types().contains(SpringType.CARBON_DIOXIDE), "Sparkling water");
        }
        int found = 0;
        for (int x = 0; x < 100; x++) {
            for (int z = 0; z < 100; z++) {
                if (!SpringGenerator.mountainColdCandidate(3L, new ChunkPos(x, z), 1)) {
                    continue;
                }
                found++;
                for (int dx = 0; dx <= SpringGenerator.MOUNTAIN_COLD_SPACING; dx++) {
                    for (int dz = 1; dz <= SpringGenerator.MOUNTAIN_COLD_SPACING; dz++) {
                        h.assertTrue(!SpringGenerator.mountainColdCandidate(3L, new ChunkPos(x + dx, z + dz), 1), "Two beside each other at " + x + ", " + z);
                    }
                }
                h.assertTrue(!SpringGenerator.mountainColdCandidate(3L, new ChunkPos(x, z), 0), "None when they are turned off");
            }
        }
        h.assertTrue(found > 120 && found < 300, "About one chunk in 49: " + found);
        h.succeed();
    }

    /** A step of four blocks across a chunk, grass below and stone above, and the cleft the generator opens in it. */
    @GameTest(template = "river", batch = "cold_spring_site", skyAccess = true)
    public static void theCleftOpensInARockFaceAndNoPoolIsDug(GameTestHelper h) {
        var level = h.getLevel();
        var corner = h.absolutePos(new BlockPos(0, 1, 0));
        var chunk = new ChunkPos(corner.offset(15, 0, 15));
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                for (int y = 0; y <= 5; y++) {
                    boolean hill = x - chunk.getMinBlockX() < 7;
                    level.setBlockAndUpdate(new BlockPos(x, corner.getY() + y, z), y == 0 || hill && y < 5 ? Blocks.STONE.defaultBlockState()
                        : y == 1 || hill ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        h.assertTrue(ColdSpringFeature.find(level, chunk, pos -> false, RandomSource.create(1)).isEmpty(), "Nowhere outside the mountains");
        var site = ColdSpringFeature.find(level, chunk, pos -> true, RandomSource.create(1)).orElseThrow();
        h.assertTrue(site.facing() == Direction.EAST && site.vent().getX() == chunk.getMinBlockX() + 6
            && site.vent().getY() == site.ground().getY() + 3 && site.ground().getY() == corner.getY() + 1, "In the face, with rock over it: " + site);
        ColdSpringFeature.build(level, site, RandomSource.create(1));
        h.assertTrue(level.getBlockState(site.vent()).is(HSBlocks.COLD_SPRING.get()), "The cleft stands");
        for (int y = 1; y <= 4; y++) {
            h.assertTrue(level.getBlockState(site.ground().above(y)).isAir(), "Nothing stands in its water");
        }
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                boolean hill = x - chunk.getMinBlockX() < 7;
                h.assertTrue(level.getBlockState(new BlockPos(x, corner.getY() + (hill ? 5 : 1), z)).isSolid(), "The ground keeps its shape");
            }
        }
        h.succeed();
    }

    /** A wall of rock with a cold spring in it, facing east over the floor. */
    private static void wall(GameTestHelper h) {
        for (int y = 2; y <= 5; y++) {
            for (int z = 1; z <= 3; z++) {
                h.setBlock(new BlockPos(4, y, z), Blocks.STONE);
            }
        }
        h.setBlock(VENT, HSBlocks.COLD_SPRING.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
    }

    @GameTest(template = "empty", batch = "cold_spring", timeoutTicks = 100)
    public static void itOnlyPoursAndFillsBottles(GameTestHelper h) {
        wall(h);
        var level = h.getLevel();
        var at = h.absolutePos(VENT);
        var spring = ColdSpring.source(level, at);
        h.runAfterDelay(30, () -> {
            NozzleEntity nozzle = h.getBlockEntity(VENT);
            h.assertTrue(nozzle.flow() == 8 * NozzleEntity.INTERVAL && nozzle.amount() == 0, "It pours by itself and keeps nothing: " + nozzle.flow());
            h.assertTrue(nozzle.kelvin() < 285, "Cold water: " + nozzle.kelvin());
            h.assertTrue(Math.abs(nozzle.bottom() - (at.getY() - 2)) < .1, "It lands on the ground: " + nozzle.bottom());
            for (var pos : BlockPos.betweenClosed(at.offset(1, -2, -1), at.offset(5, 1, 1))) {
                h.assertTrue(level.getBlockState(pos).isAir() && !(level.getBlockEntity(pos) instanceof BathSpoutBlockEntity), "No pool gathers at " + pos);
            }
            h.assertTrue(level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, at, Direction.WEST) == null,
                "Nothing can feed it");

            var player = h.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE, 2));
            var hit = new BlockHitResult(at.getCenter(), Direction.EAST, at, false);
            h.getBlockState(VENT).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(player.getMainHandItem().getCount() == 1 && player.getInventory().countItem(HSItems.MINERAL_WATER.get()) == 1, "One bottle at the cleft");

            // Seen from the side, through the falling water, with nothing behind it.
            player.moveTo(at.getX() + 1.25, at.getY() - 2, at.getZ() + 2.5, 180, 25);
            player.setYHeadRot(180);
            net.neoforged.neoforge.common.CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND);
            h.assertTrue(player.getMainHandItem().is(HSItems.MINERAL_WATER.get()), "One in the falling water: " + player.getMainHandItem());
            h.assertTrue(spring.equals(player.getMainHandItem().get(HSComponents.SPRING.get())), "Of this spring");
            var reading = SpringWaterReading.find(level, player);
            h.assertTrue(reading.isPresent() && reading.get().spring().equals(spring) && reading.get().kelvin() <= 283.16, "The meters read it: " + reading);
            player.setXRot(-60);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
            net.neoforged.neoforge.common.CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND);
            h.assertTrue(player.getMainHandItem().is(Items.GLASS_BOTTLE), "but not beside it");
            h.succeed();
        });
    }

    private static Optional<ItemStack> craft(GameTestHelper h, ItemStack... stacks) {
        var input = CraftingInput.of(stacks.length, 1, List.of(stacks));
        return h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel())
            .map(recipe -> recipe.value().assemble(input, h.getLevel().registryAccess()));
    }

    @GameTest(template = "empty")
    public static void sugarMakesItCiderAndPaperAnalyzesIt(GameTestHelper h) {
        var water = new ItemStack(HSItems.MINERAL_WATER.get());
        water.set(HSComponents.SPRING.get(), ColdSpring.source(h.getLevel(), h.absolutePos(VENT)));
        var cider = craft(h, water, new ItemStack(Items.SUGAR));
        h.assertTrue(cider.isPresent() && cider.get().is(HSItems.YOTSUYA_CIDER.get()) && cider.get().getCount() == 1, "Mineral water and sugar: " + cider);
        h.assertTrue(!cider.get().has(HSComponents.SPRING.get()), "Every cider stacks");
        var input = CraftingInput.of(2, 1, List.of(water, new ItemStack(Items.SUGAR)));
        var recipe = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel()).orElseThrow();
        h.assertTrue(recipe.value().getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), "The bottle goes with the cider");
        h.assertTrue(craft(h, new ItemStack(HSItems.HOT_SPRING_SAMPLE.get()), new ItemStack(Items.SUGAR)).isEmpty(), "Hot spring water does not do");

        var paper = CraftingInput.of(2, 1, List.of(water, new ItemStack(Items.PAPER)));
        var sheet = craft(h, water, new ItemStack(Items.PAPER));
        h.assertTrue(sheet.isPresent() && water.get(HSComponents.SPRING.get()).equals(sheet.get().get(HSComponents.SPRING.get())), "An analysis sheet");
        var analysis = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, paper, h.getLevel()).orElseThrow();
        h.assertTrue(analysis.value().getRemainingItems(paper).stream().filter(stack -> stack.is(Items.GLASS_BOTTLE)).count() == 1, "and the bottle back");
        h.succeed();
    }

    private static boolean done(ServerPlayer player, String advancement) {
        return player.getAdvancements().getOrStartProgress(player.server.getAdvancements().get(CreateHotSprings.id(advancement))).isDone();
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", batch = "cold_drinks")
    public static void drinksAndWhatTheyDo(GameTestHelper h) {
        if (CreateHotSprings.hasCreate() || ColdSweat.isLoaded()) {
            // Their packets cannot be sent to a mock player, so -Pstandalone covers this; ColdSweatGameTests looks at the drinks with Cold Sweat.
            h.succeed();
            return;
        }
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        try {
            player.getAdvancements().getOrStartProgress(level.getServer().getAdvancements().get(CreateHotSprings.id(HSAdvancements.CIDER)));
            var left = new ItemStack(HSItems.MINERAL_WATER.get()).finishUsingItem(level, player);
            h.assertTrue(left.is(Items.GLASS_BOTTLE) && done(player, HSAdvancements.MINERAL_WATER), "Ice-cold, and the bottle is left");
            h.assertTrue(player.hasEffect(HSMobEffects.REFRESHED), "It refreshes with or without Cold Sweat");
            player.removeAllEffects();

            new ItemStack(HSItems.YOTSUYA_CIDER.get()).finishUsingItem(level, player);
            h.assertTrue(!player.hasEffect(HSMobEffects.INVIGORATED) && !done(player, HSAdvancements.CIDER), "Only after a bath");
            player.addEffect(new MobEffectInstance(HSMobEffects.AFTERGLOW, 100));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100));
            player.addEffect(new MobEffectInstance(MobEffects.POISON, 100));
            left = new ItemStack(HSItems.YOTSUYA_CIDER.get()).finishUsingItem(level, player);
            h.assertTrue(left.is(Items.GLASS_BOTTLE) && done(player, HSAdvancements.CIDER), "Devilishly good after a bath");
            h.assertTrue(player.getEffect(HSMobEffects.INVIGORATED).getDuration() == 6000, "Five minutes");
            h.assertTrue(!player.hasEffect(MobEffects.CONFUSION) && player.hasEffect(MobEffects.POISON), "The head clears, but it is no medicine");
            for (var dull : List.of(MobEffects.CONFUSION, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.DIG_SLOWDOWN)) {
                h.assertTrue(!player.addEffect(new MobEffectInstance(dull, 100)) && !player.hasEffect(dull), "Kept off: " + dull);
            }
            player.removeEffect(HSMobEffects.INVIGORATED);
            h.assertTrue(player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100)), "and back once it ends");
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", batch = "cider_trade")
    public static void everyBantoSellsFruitCoffeeAndCider(GameTestHelper h) {
        if (CreateHotSprings.hasCreate() || ColdSweat.isLoaded()) {
            // Their packets cannot be sent to a mock player, so -Pstandalone covers this; ColdSweatGameTests looks at the drinks with Cold Sweat.
            h.succeed();
            return;
        }
        var player = h.makeMockServerPlayerInLevel();
        try {
            for (int level = 1; level <= 5; level += 4) {
                var villager = h.spawn(EntityType.VILLAGER, new BlockPos(3, 1, 2));
                villager.setVillagerData(villager.getVillagerData().setProfession(BantoTrades.BANTO.get()).setLevel(level));
                int before = villager.getOffers().size();
                player.moveTo(villager.position().add(1, 0, 0));
                for (int visit = 0; visit < 2; visit++) {
                    villager.setTradingPlayer(player);
                    villager.openTradingScreen(player, Component.literal("banto"), level);
                    h.assertTrue(player.containerMenu instanceof MerchantMenu, "The shop opens");
                    var offers = ((MerchantMenu) player.containerMenu).getOffers();
                    var cider = offers.stream().filter(offer -> offer.getResult().is(HSItems.YOTSUYA_CIDER.get())).toList();
                    var fruit = offers.stream().filter(offer -> offer.getResult().is(HSItems.MAIJI_FRUIT.get())).toList();
                    var coffee = offers.stream().filter(offer -> offer.getResult().is(HSItems.MAIJI_COFFEE.get())).toList();
                    h.assertTrue(offers.size() == before + 3 && cider.size() == 1 && fruit.size() == 1 && coffee.size() == 1, "One offer of each, however often it opens: " + offers.size());
                    h.assertTrue(cider.getFirst().getCostA().is(Items.EMERALD) && cider.getFirst().getCostA().getCount() == 1
                        && fruit.getFirst().getCostA().is(Items.EMERALD) && fruit.getFirst().getCostA().getCount() == 1
                        && coffee.getFirst().getCostA().is(Items.EMERALD) && coffee.getFirst().getCostA().getCount() == 1, "For one emerald");
                    if (level == 1) {
                        int milk = offers.indexOf(offers.stream().filter(offer -> offer.getResult().is(HSItems.BOTTLED_MILK.get())).findFirst().orElseThrow());
                        h.assertTrue(offers.indexOf(fruit.getFirst()) == milk + 1 && offers.indexOf(coffee.getFirst()) == milk + 2
                            && offers.indexOf(cider.getFirst()) == milk + 3, "Beside the milk");
                    }
                    player.closeContainer();
                }
                villager.discard();
            }
        } finally {
            h.getLevel().getServer().getPlayerList().remove(player);
        }
        h.succeed();
    }

    /** Ponder formats its texts, so a lone percent sign would show "Format error" in place of what it says. */
    @GameTest(template = "empty")
    public static void ponderTextsHaveNoLonePercentSign(GameTestHelper h) {
        for (var language : List.of("ja_jp", "en_us")) {
            try (var in = CreateHotSprings.class.getResourceAsStream("/assets/" + CreateHotSprings.MOD_ID + "/lang/" + language + ".json")) {
                var texts = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for (var text : texts.entrySet()) {
                    if (text.getKey().startsWith(CreateHotSprings.MOD_ID + ".ponder.")) {
                        h.assertTrue(!text.getValue().getAsString().replace("%%", "").contains("%"), language + ": " + text.getKey());
                    }
                }
            } catch (java.io.IOException e) {
                h.fail("No " + language + ": " + e);
            }
        }
        h.succeed();
    }
}
