package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.recipe.AnalysisSheetRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSRecipes {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, CreateHotSprings.MOD_ID);

    public static final Supplier<RecipeSerializer<AnalysisSheetRecipe>> ANALYSIS_SHEET = SERIALIZERS.register("analysis_sheet",
        () -> new SimpleCraftingRecipeSerializer<>(AnalysisSheetRecipe::new));

    private HSRecipes() { }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }
}
