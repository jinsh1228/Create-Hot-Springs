package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.town.BantoTrades;
import net.createhotsprings.town.BathFurniture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class MilkGameTests {
    @GameTest(template = "empty")
    public static void milkIsNotCraftable(GameTestHelper h) {
        var level = h.getLevel();
        var input = CraftingInput.of(2, 1,
            java.util.List.of(new ItemStack(Items.GLASS_BOTTLE), new ItemStack(Items.MILK_BUCKET)));
        h.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).isEmpty(),
            "Milk must be purchased from a banto");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void bantoMilkTrade(GameTestHelper h) {
        var counter = HSBlocks.FURNISHINGS.get(BathFurniture.Kind.BATH_COUNTER).get();
        for (var state : counter.getStateDefinition().getPossibleStates()) {
            var poi = PoiTypes.forState(state).orElseThrow();
            h.assertTrue(poi.is(BantoTrades.BATH_COUNTER), "Counter is a registered job site");
            h.assertTrue(BantoTrades.BANTO.get().acquirableJobSite().test(poi), "Banto can acquire the counter");
        }
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(3, 1, 2));
        villager.setVillagerData(villager.getVillagerData().setProfession(BantoTrades.BANTO.get()).setLevel(1));
        var offer = villager.getOffers().stream()
            .filter(trade -> trade.getResult().is(HSItems.BOTTLED_MILK.get()))
            .findFirst().orElseThrow();
        h.assertTrue(offer.getCostA().is(Items.EMERALD) && offer.getCostA().getCount() == 1
            && offer.getCostB().isEmpty(), "One emerald per bottle");
        var payment = new ItemStack(Items.EMERALD);
        h.assertTrue(offer.take(payment, ItemStack.EMPTY) && payment.isEmpty(), "Trade consumes the emerald");
        var result = offer.assemble();
        h.assertTrue(result.is(HSItems.BOTTLED_MILK.get()) && result.getCount() == 1,
            "Trade yields one bottle of milk");
        villager.setTradingPlayer(h.makeMockPlayer(GameType.SURVIVAL));
        villager.notifyTrade(offer);
        villager.setTradingPlayer(null);
        h.assertTrue(offer.getUses() == 1 && villager.getVillagerXp() == offer.getXp(),
            "Successful trade grants experience and uses one stock");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void bantoHigherLevelTrades(GameTestHelper h) {
        for (int level = 2; level <= 5; level++) {
            var villager = h.spawn(EntityType.VILLAGER, new BlockPos(level * 2, 1, 2));
            villager.setVillagerData(villager.getVillagerData().setProfession(BantoTrades.BANTO.get()).setLevel(level));
            h.assertTrue(villager.getOffers().size() == 2, "Banto has two offers at level " + level);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void milkAfterBath(GameTestHelper h) {
        afterBath(h, HSItems.BOTTLED_MILK.get());
    }

    @GameTest(template = "empty")
    public static void fruitAfterBath(GameTestHelper h) {
        afterBath(h, HSItems.MAIJI_FRUIT.get());
    }

    @GameTest(template = "empty")
    public static void coffeeAfterBath(GameTestHelper h) {
        afterBath(h, HSItems.MAIJI_COFFEE.get());
    }

    @GameTest(template = "empty")
    public static void onlyABantoSuppliesMaijiDrinks(GameTestHelper h) {
        var level = h.getLevel();
        for (var drink : java.util.List.of(HSItems.MAIJI_FRUIT.get(), HSItems.MAIJI_COFFEE.get())) {
            h.assertTrue(level.getRecipeManager().getRecipes().stream()
                .noneMatch(recipe -> recipe.value().getResultItem(level.registryAccess()).is(drink)), "No recipe makes " + drink);
            for (int grade = 1; grade <= 5; grade++) {
                var shopkeeper = h.spawn(EntityType.VILLAGER, new BlockPos(grade * 2, 2, 2));
                shopkeeper.setVillagerData(shopkeeper.getVillagerData().setProfession(BantoTrades.SHOPKEEPER.get()).setLevel(grade));
                BantoTrades.stockDrinks(shopkeeper);
                h.assertTrue(shopkeeper.getOffers().stream().noneMatch(offer -> offer.getResult().is(drink)), "Shopkeepers do not sell " + drink);
                var banto = h.spawn(EntityType.VILLAGER, new BlockPos(grade * 2, 2, 3));
                banto.setVillagerData(banto.getVillagerData().setProfession(BantoTrades.BANTO.get()).setLevel(grade));
                BantoTrades.stockDrinks(banto);
                BantoTrades.stockDrinks(banto);
                h.assertTrue(banto.getOffers().stream().filter(offer -> offer.getResult().is(drink)).count() == 1, "Every banto sells " + drink);
                shopkeeper.discard();
                banto.discard();
            }
        }
        h.succeed();
    }

    private static void afterBath(GameTestHelper h, net.minecraft.world.item.Item drink) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var milk = new ItemStack(drink, 2);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100));
        var left = milk.finishUsingItem(h.getLevel(), player);
        h.assertTrue(left.getCount() == 1 && player.getInventory().countItem(Items.GLASS_BOTTLE) == 1, "One bottle per drink");
        h.assertTrue(!player.hasEffect(HSMobEffects.HAPPINESS) && !player.hasEffect(MobEffects.REGENERATION), "Requires Afterglow");
        h.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "No cleansing");
        player.addEffect(new MobEffectInstance(HSMobEffects.AFTERGLOW, 10));
        var empty = left.finishUsingItem(h.getLevel(), player);
        h.assertTrue(empty.is(Items.GLASS_BOTTLE) && player.hasEffect(HSMobEffects.AFTERGLOW), "Keep Afterglow and bottle");
        h.assertTrue(player.getEffect(HSMobEffects.HAPPINESS).getDuration() == 6000, "Five minutes of Happiness");
        for (var effect : java.util.List.of(MobEffects.REGENERATION, MobEffects.DAMAGE_RESISTANCE,
                MobEffects.FIRE_RESISTANCE, MobEffects.ABSORPTION)) {
            var instance = player.getEffect(effect);
            int expected = effect == MobEffects.ABSORPTION ? 3 : effect == MobEffects.REGENERATION ? 1 : 0;
            h.assertTrue(instance != null && instance.getDuration() == 6000 && instance.getAmplifier() == expected,
                "Wrong enchanted apple bonus: " + effect);
        }
        h.succeed();
    }
}
