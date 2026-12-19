package net.createhotsprings.spring;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.network.chat.Component;

/** The ten therapeutic spring types of the Mineral Spring Analysis Guidelines (2014 revision). */
public enum SpringType {
    SIMPLE("simple"),
    CHLORIDE("chloride"),
    HYDROGEN_CARBONATE("hydrogen_carbonate"),
    SULFATE("sulfate"),
    CARBON_DIOXIDE("carbon_dioxide"),
    IRON("iron"),
    ACIDIC("acidic"),
    IODINE("iodine"),
    SULFUR("sulfur"),
    RADIOACTIVE("radioactive");

    private final String id;

    SpringType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public Component displayName() {
        return Component.translatable("spring." + CreateHotSprings.MOD_ID + ".type." + id);
    }
}
