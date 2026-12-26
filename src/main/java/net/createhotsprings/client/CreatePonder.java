package net.createhotsprings.client;

import com.google.gson.JsonObject;
import net.createhotsprings.ponder.HotSpringsPonderPlugin;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

final class CreatePonder {
    private CreatePonder() { }

    static void register() {
        PonderIndex.addPlugin(new HotSpringsPonderPlugin());
    }

    static float ticks(Level level) {
        return AnimationTickHolder.getRenderTime(level);
    }

    static void open(Minecraft mc, JsonObject p) {
        var ui = net.createmod.ponder.foundation.ui.PonderUI.of(ResourceLocation.parse(p.get("id").getAsString()));
        mc.setScreen(ui);
        for (int i = 0; i < (p.has("scene") ? p.get("scene").getAsInt() : 0); i++) {
            ui.mouseScrolled(0, 0, 0, 1);
        }
        if (p.has("time")) {
            ui.seekToTime(p.get("time").getAsInt());
        }
    }
}
