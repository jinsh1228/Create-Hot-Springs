package net.createhotsprings.gametest;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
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
    public static void bottleMilk(GameTestHelper h) {
        var level = h.getLevel();
        var input = net.minecraft.world.item.crafting.CraftingInput.of(2, 1,
            java.util.List.of(new ItemStack(Items.GLASS_BOTTLE), new ItemStack(Items.MILK_BUCKET)));
        var recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
            input, level).orElseThrow().value();
        var milk = recipe.assemble(input, level.registryAccess());
        h.assertTrue(milk.is(HSItems.BOTTLED_MILK.get()) && milk.getCount() == 1, "One bottle of milk");
        h.assertTrue(recipe.getRemainingItems(input).get(1).is(Items.BUCKET), "Return the empty bucket");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void milkAfterBath(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var milk = new ItemStack(HSItems.BOTTLED_MILK.get(), 2);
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
