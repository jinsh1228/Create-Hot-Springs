package net.createhotsprings.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings of what one player sees and hears. They change nothing in the world. */
public final class HSClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue NATURAL_WATER = BUILDER
        .comment("Whether ordinary water is drawn and heard as natural falls, with their foam and spray, and seen to run on where the game stops it in the air.",
            "Off, it looks and sounds as in the game without this mod. The water of hot springs always has its own look and sound.",
            "Can be changed in the game as well: /hotsprings water on|off")
        .define("water.naturalLook", false);

    public static final ModConfigSpec.BooleanValue ACOUSTICS = BUILDER
        .comment("Muffle hot spring sounds behind obstacles and add room reflections. Automatically yields to Sound Physics Remastered.")
        .define("audio.acoustics", true);

    public static final ModConfigSpec.IntValue STEAM_DENSITY = BUILDER
        .comment("Amount of hot spring steam and lake mist to draw, in percent. 100 keeps the full look; 0 hides steam.",
            "Steam particles also scale down when Minecraft's Particles option is set to Decreased or Minimal.",
            "Can be changed in the game as well: /hotsprings steam <0-100>|on|off")
        .defineInRange("steam.density", 100, 0, 100);

    public static final ModConfigSpec.IntValue STEAM_RANGE = BUILDER
        .comment("Distance within which hot spring steam and lake mist are drawn, in percent of the normal distance.",
            "Can be changed in the game as well: /hotsprings steam range <10-100>")
        .defineInRange("steam.range", 100, 10, 100);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private HSClientConfig() { }
}
