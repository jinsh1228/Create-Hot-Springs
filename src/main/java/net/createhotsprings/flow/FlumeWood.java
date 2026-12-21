package net.createhotsprings.flow;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.resources.ResourceLocation;

/**
 * The woods a flume can be built from. The wood fixes the look of the flume and of the lid laid over it, and the planks and slab of its recipe.
 * Spruce is the original flume, so its blocks keep the plain ids {@code flume}, {@code sloped_flume} and {@code half_sloped_flume}.
 * The block models, states, recipes and loot tables are written by {@code tools/generate_flumes.py} from a table that has to list the same woods
 * (the language entries are written by hand).
 */
public enum FlumeWood {
    SPRUCE("spruce", "spruce_planks", "spruce_log"),
    OAK("oak", "oak_planks", "oak_log"),
    BIRCH("birch", "birch_planks", "birch_log"),
    JUNGLE("jungle", "jungle_planks", "jungle_log"),
    // The bark of acacia is grey and would read as metal; its end grain is brown.
    ACACIA("acacia", "acacia_planks", "acacia_log_top"),
    DARK_OAK("dark_oak", "dark_oak_planks", "dark_oak_log"),
    MANGROVE("mangrove", "mangrove_planks", "mangrove_log"),
    CHERRY("cherry", "cherry_planks", "cherry_log"),
    BAMBOO("bamboo", "bamboo_planks", "bamboo_block"),
    CRIMSON("crimson", "crimson_planks", "crimson_stem"),
    WARPED("warped", "warped_planks", "warped_stem");

    private final String woodName;
    private final String planks;
    private final String bark;

    FlumeWood(String woodName, String planks, String bark) {
        this.woodName = woodName;
        this.planks = planks;
        this.bark = bark;
    }

    /** The block id of a flume of this wood: {@code flume} for spruce, {@code oak_flume} and so on for the rest. */
    public String blockName(String device) {
        return this == SPRUCE ? device : woodName + "_" + device;
    }

    public String woodName() {
        return woodName;
    }

    /** The boards of the lid. */
    public ResourceLocation planksTexture() {
        return ResourceLocation.withDefaultNamespace("block/" + planks);
    }

    /** The unstripped log (the end grain, for acacia), the battens of the lid; the flow arrows and the straps round a slope are inlaid in it. */
    public ResourceLocation barkTexture() {
        return ResourceLocation.withDefaultNamespace("block/" + bark);
    }

    public static ResourceLocation id(FlumeWood wood, String device) {
        return CreateHotSprings.id(wood.blockName(device));
    }
}
