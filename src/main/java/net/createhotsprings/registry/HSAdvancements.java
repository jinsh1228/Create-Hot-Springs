package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Advancements that code awards; the rest of the tree is given by the vanilla triggers in {@code data/create_hot_springs/advancement}. */
public final class HSAdvancements {
    public static final String SOAK = "soak";
    public static final String DRINK = "drink";
    public static final String BAD_WATER = "bad_water";

    private HSAdvancements() { }

    /** Awards the advancement {@code name}'s only criterion ({@code c}) to {@code player}, if it is a server player and has not got it. */
    public static void grant(Player player, String name) {
        if (!(player instanceof ServerPlayer server) || server.getServer() == null) {
            return;
        }
        var advancement = server.getServer().getAdvancements().get(CreateHotSprings.id(name));
        if (advancement != null) {
            server.getAdvancements().award(advancement, "c");
        }
    }
}
