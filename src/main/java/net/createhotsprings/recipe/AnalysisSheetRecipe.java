package net.createhotsprings.recipe;

import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** One hot spring sample and one paper make the sample's analysis sheet. The sample's bottle is left in the grid. */
public class AnalysisSheetRecipe extends CustomRecipe {
    public AnalysisSheetRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return sample(input) != null;
    }

    /** The one sample with a spring, when the grid holds exactly that and one paper. */
    private static ItemStack sample(CraftingInput input) {
        ItemStack sample = null;
        int papers = 0;
        for (int index = 0; index < input.size(); index++) {
            var stack = input.getItem(index);
            if (stack.isEmpty()) {
                continue;
            }
            if ((stack.is(HSItems.HOT_SPRING_SAMPLE.get()) || stack.is(HSItems.MINERAL_WATER.get())) && stack.has(HSComponents.SPRING.get()) && sample == null) {
                sample = stack;
            } else if (stack.is(Items.PAPER)) {
                papers++;
            } else {
                return null;
            }
        }
        return papers == 1 ? sample : null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        var sample = sample(input);
        if (sample == null) {
            return ItemStack.EMPTY;
        }
        var sheet = new ItemStack(HSItems.ANALYSIS_SHEET.get());
        sheet.set(HSComponents.SPRING.get(), sample.get(HSComponents.SPRING.get()));
        return sheet;
    }

    /** Mineral water names no remainder, since its bottle goes into the cider, so its bottle is given back here. */
    @Override
    public net.minecraft.core.NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var left = super.getRemainingItems(input);
        for (int index = 0; index < input.size(); index++) {
            if (input.getItem(index).is(HSItems.MINERAL_WATER.get())) {
                left.set(index, new ItemStack(Items.GLASS_BOTTLE));
            }
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return HSRecipes.ANALYSIS_SHEET.get();
    }
}
