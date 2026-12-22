package net.createhotsprings.food;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSRecipes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

/** What becomes of an item in the steam of a hot spring: the recipe type japanese_hot_springs:steaming, written like one for the smoker. */
public final class SteamingRecipe extends AbstractCookingRecipe {
    public SteamingRecipe(String group, CookingBookCategory category, Ingredient ingredient, ItemStack result, float experience, int time) {
        super(HSRecipes.STEAMING.get(), group, category, ingredient, result, experience, time);
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(HSBlocks.FOOD_STEAMER.get());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return HSRecipes.STEAMING_SERIALIZER.get();
    }
}
