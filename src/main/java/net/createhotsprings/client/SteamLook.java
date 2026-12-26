package net.createhotsprings.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.createhotsprings.config.HSClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * How much hot spring steam is drawn and how far away, combined with the game's own particle setting. Defaults leave the full look unchanged.
 */
final class SteamLook {
    private static volatile int densityPercent = 100;
    private static volatile int rangePercent = 100;
    private static volatile float density = 1f;
    private static volatile float range = 1f;
    private static volatile float rangeSquared = 1f;

    private SteamLook() {
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener((ModConfigEvent.Loading event) -> read(event));
        modEventBus.addListener((ModConfigEvent.Reloading event) -> read(event));
        NeoForge.EVENT_BUS.addListener(SteamLook::commands);
    }

    static float density() {
        return density;
    }

    static float range() {
        return range;
    }

    static float rangeSquared() {
        return rangeSquared;
    }

    static float vanillaParticleShare() {
        var options = Minecraft.getInstance().options;
        if (options == null) {
            return 1f;
        }
        return switch (options.particles().get()) {
            case ALL -> 1f;
            case DECREASED -> .5f;
            case MINIMAL -> .2f;
        };
    }

    /** Share of steam particles to emit in {@code level}. Ponder scenes keep their full teaching visuals. */
    static float particleShare(Level level) {
        if (level != Minecraft.getInstance().level) {
            return 1f;
        }
        return density * vanillaParticleShare();
    }

    /** Distance multiplier squared for steam in {@code level}. */
    static float rangeSquared(Level level) {
        if (level != Minecraft.getInstance().level) {
            return 1f;
        }
        return rangeSquared;
    }

    /** Share of water spray particles to emit in {@code level}, following the vanilla particle setting. */
    static float sprayShare(Level level) {
        if (level != Minecraft.getInstance().level) {
            return 1f;
        }
        return vanillaParticleShare();
    }

    private static void read(ModConfigEvent event) {
        if (event.getConfig().getSpec() == HSClientConfig.SPEC) {
            int nextDensity = HSClientConfig.STEAM_DENSITY.get();
            int nextRange = HSClientConfig.STEAM_RANGE.get();
            Minecraft.getInstance().execute(() -> apply(nextDensity, nextRange));
        }
    }

    static void apply(int nextDensity, int nextRange) {
        densityPercent = Mth.clamp(nextDensity, 0, 100);
        rangePercent = Mth.clamp(nextRange, 10, 100);
        density = densityPercent / 100f;
        range = rangePercent / 100f;
        rangeSquared = range * range;
        if (densityPercent == 0) {
            SteamLayer.clear();
        }
    }

    private static void commands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hotsprings").then(Commands.literal("steam")
            .executes(SteamLook::tell)
            .then(Commands.literal("on").executes(context -> choose(context, 100, 100)))
            .then(Commands.literal("off").executes(context -> choose(context, 0, rangePercent)))
            .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                .executes(context -> choose(context, IntegerArgumentType.getInteger(context, "percent"), rangePercent)))
            .then(Commands.literal("range")
                .then(Commands.argument("percent", IntegerArgumentType.integer(10, 100))
                    .executes(context -> choose(context, densityPercent, IntegerArgumentType.getInteger(context, "percent")))))));
    }

    private static int choose(CommandContext<CommandSourceStack> context, int nextDensity, int nextRange) {
        HSClientConfig.STEAM_DENSITY.set(nextDensity);
        HSClientConfig.STEAM_RANGE.set(nextRange);
        HSClientConfig.SPEC.save();
        apply(nextDensity, nextRange);
        return tell(context);
    }

    private static int tell(CommandContext<CommandSourceStack> context) {
        context.getSource().sendSystemMessage(Component.translatable("commands.japanese_hot_springs.steam", densityPercent, rangePercent));
        return densityPercent;
    }
}
