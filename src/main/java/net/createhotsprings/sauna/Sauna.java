package net.createhotsprings.sauna;

import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

/**
 * Sitting in a hot sauna (サウナ, ROADMAP.md 1). A bather in the room of a lit stove takes in heat while the air is at least
 * {@link #MIN_CELSIUS}; löyly (water thrown on the stones) makes it feel hotter. Too long in it overheats. The heat is what a cold bath
 * and a rest outdoors then cool.
 */
public final class Sauna {
    /** The air must be at least this hot for the room to count as a sauna. */
    public static final double MIN_CELSIUS = 60;
    /** Ticks between two checks of the bathers in a room. */
    public static final int INTERVAL = 20;
    /** Heat a bather needs from the sauna before a cold bath and a rest can bring the balance: one minute in dry air. */
    public static final double ENOUGH_HEAT = 1200;
    /** Heat at which a bather overheats: six minutes in dry air, less when it is humid. */
    public static final double TOO_MUCH_HEAT = 7200;
    /** Löyly raises the heat a bather takes in by up to this share while the air is at full humidity. */
    public static final double HUMIDITY_HEAT = 1.5;
    /** Ticks of nausea and the overheated mark when a bather has had too much. */
    public static final int OVERHEAT_TICKS = 600;

    private Sauna() { }

    /** What a bather has taken from saunas; it is not saved. {@code lastHeat} is the game time of the last of it. */
    public static final class State {
        public double heat;
        public long lastHeat = Long.MIN_VALUE / 2;
        /** The game time the bather last cooled down after a sauna, and how long they have cooled for so far. */
        public long cooledAt = Long.MIN_VALUE / 2;
        public int coolTicks;
        public int restTicks;

        public void reset() {
            heat = 0;
            coolTicks = 0;
            restTicks = 0;
            cooledAt = Long.MIN_VALUE / 2;
        }
    }

    /** {@code player} stood in sauna air at {@code celsius} and {@code humidity} (0 to 1) for {@code ticks}. */
    public static void heat(Player player, double celsius, double humidity, int ticks, long now) {
        if (celsius < MIN_CELSIUS) {
            return;
        }
        var state = player.getData(HSAttachments.SAUNA);
        double before = state.heat;
        state.heat += ticks * (1 + HUMIDITY_HEAT * humidity) * (celsius >= 90 ? 1.2 : 1);
        state.lastHeat = now;
        if (before < ENOUGH_HEAT && state.heat >= ENOUGH_HEAT) {
            net.createhotsprings.registry.HSAdvancements.grant(player, "sauna");
        }
        // A fresh round begins when the bather goes back in after having cooled.
        if (state.cooledAt > Long.MIN_VALUE / 2) {
            state.cooledAt = Long.MIN_VALUE / 2;
            state.coolTicks = 0;
            state.restTicks = 0;
        }
        if (before < TOO_MUCH_HEAT && state.heat >= TOO_MUCH_HEAT) {
            player.addEffect(new MobEffectInstance(HSMobEffects.OVERHEATED, OVERHEAT_TICKS, 0));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, OVERHEAT_TICKS / 2, 0));
            player.displayClientMessage(Component.translatable("japanese_hot_springs.sauna.too_hot"), true);
        }
    }
}
