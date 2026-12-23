package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Advancements that code awards; the rest of the tree is given by the vanilla triggers in {@code data/japanese_hot_springs/advancement}. */
public final class HSAdvancements {
    public static final String SOAK = "soak";
    public static final String DRINK = "drink";
    public static final String BAD_WATER = "bad_water";
    public static final String ALL_BATHED = "all_bathed";
    public static final String ALL_DRUNK = "all_drunk";
    public static final String RIVER_SPRING = "river_spring";
    public static final String RIVER_BATH = "river_bath";

    public static final String MINERAL_WATER = "mineral_water";
    public static final String CIDER = "cider";

    public static final String YUMOMI = "yumomi";
    public static final String SITTING_BATH = "sitting_bath";
    public static final String ELECTRIC_BATH = "electric_bath";
    public static final String ELECTRIC_SHOCK = "electric_shock";
    public static final String JET_BATH = "jet_bath";
    public static final String STONE_BATH = "stone_bath";
    private static final String SAVED = CreateHotSprings.MOD_ID + ":advancements";

    private HSAdvancements() { }

    /** The player's counters toward advancements that take several goes; kept through death. */
    public static CompoundTag saved(Player player) {
        var data = player.getPersistentData();
        var persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
        var saved = persisted.getCompound(SAVED);
        persisted.put(SAVED, saved);
        return saved;
    }

    /** Awards the advancement {@code name}'s only criterion ({@code c}) to {@code player}, if it is a server player and has not got it. */
    public static void grant(Player player, String name) {
        grant(player, name, "c");
    }

    /** Awards one criterion of the advancement {@code name}: a spring type of the "all spring types" advancements, for instance. */
    public static void grant(Player player, String name, String criterion) {
        if (!(player instanceof ServerPlayer server) || server.getServer() == null) {
            return;
        }
        var advancement = server.getServer().getAdvancements().get(CreateHotSprings.id(name));
        if (advancement != null) {
            server.getAdvancements().award(advancement, criterion);
        }
    }
}
