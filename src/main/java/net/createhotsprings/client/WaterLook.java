package net.createhotsprings.client;

import com.mojang.brigadier.context.CommandContext;

import net.createhotsprings.config.HSClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Whether ordinary water has the look of {@link OrdinaryFalls} and {@link StoppedWater}: a setting of the player's own, off at first. */
final class WaterLook {
    /** Read by the threads that build meshes for every block of water. */
    private static volatile boolean natural;

    private WaterLook() { }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((ModConfigEvent.Loading event) -> read(event));
        modEventBus.addListener((ModConfigEvent.Reloading event) -> read(event));
        NeoForge.EVENT_BUS.addListener(WaterLook::commands);
    }

    static boolean natural() {
        return natural;
    }

    /** The file is watched from a thread of its own. */
    private static void read(ModConfigEvent event) {
        if (event.getConfig().getSpec() == HSClientConfig.SPEC) {
            boolean now = HSClientConfig.NATURAL_WATER.get();
            Minecraft.getInstance().execute(() -> set(now));
        }
    }

    /** Changes the look at once, for this run of the game. */
    static void set(boolean now) {
        if (natural == now) {
            return;
        }
        natural = now;
        var mc = Minecraft.getInstance();
        if (mc.level != null) {
            OrdinaryFalls.lookAgain();
            WaterfallSounds.lookAgain();
            // The falls are found as the meshes are built, and the blocks of water are left out of them.
            mc.levelRenderer.allChanged();
        }
    }

    private static void commands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hotsprings").then(Commands.literal("water")
            .executes(WaterLook::tell)
            .then(Commands.literal("on").executes(context -> choose(context, true)))
            .then(Commands.literal("off").executes(context -> choose(context, false)))));
    }

    private static int choose(CommandContext<CommandSourceStack> context, boolean now) {
        HSClientConfig.NATURAL_WATER.set(now);
        HSClientConfig.SPEC.save();
        set(now);
        return tell(context);
    }

    private static int tell(CommandContext<CommandSourceStack> context) {
        context.getSource().sendSystemMessage(Component.translatable("commands.japanese_hot_springs.water." + (natural ? "on" : "off")));
        return natural ? 1 : 0;
    }
}
