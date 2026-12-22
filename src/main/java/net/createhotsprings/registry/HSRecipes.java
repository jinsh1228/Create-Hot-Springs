package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.food.SteamingRecipe;
import net.createhotsprings.recipe.AnalysisSheetRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SimpleCookingSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSRecipes {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, CreateHotSprings.MOD_ID);

    public static final Supplier<RecipeSerializer<AnalysisSheetRecipe>> ANALYSIS_SHEET = SERIALIZERS.register("analysis_sheet",
        () -> new SimpleCraftingRecipeSerializer<>(AnalysisSheetRecipe::new));

    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, CreateHotSprings.MOD_ID);
    /** Cooking over the steam of a hot spring, in a food steamer. */
    public static final Supplier<RecipeType<SteamingRecipe>> STEAMING = RECIPE_TYPES.register("steaming",
        () -> RecipeType.simple(CreateHotSprings.id("steaming")));
    public static final Supplier<RecipeSerializer<SteamingRecipe>> STEAMING_SERIALIZER = SERIALIZERS.register("steaming",
        () -> new SimpleCookingSerializer<>(SteamingRecipe::new, 200));

    private HSRecipes() { }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
        RECIPE_TYPES.register(bus);
    }
}
