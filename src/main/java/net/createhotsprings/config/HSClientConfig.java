package net.createhotsprings.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings of what one player sees and hears. They change nothing in the world. */
public final class HSClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue NATURAL_WATER = BUILDER
        .comment("Whether ordinary water is drawn as natural falls, with their foam and spray, and seen to run on where the game stops it in the air.",
            "Off, it looks as in the game without this mod. The water of hot springs always has its own look. Waterfalls are heard either way.",
            "Can be changed in the game as well: /hotsprings water on|off")
        .define("water.naturalLook", false);

    public static final ModConfigSpec.BooleanValue ACOUSTICS = BUILDER
        .comment("Muffle hot spring sounds behind obstacles and add room reflections. Automatically yields to Sound Physics Remastered.")
        .define("audio.acoustics", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private HSClientConfig() { }
}
