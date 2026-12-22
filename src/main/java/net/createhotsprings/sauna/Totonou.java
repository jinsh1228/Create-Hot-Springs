package net.createhotsprings.sauna;

import net.createhotsprings.bath.Bathing;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * ととのい, the calm after a round of sauna, a cold bath and a rest: warm up to {@link Sauna#ENOUGH_HEAT}, cool down in water of
 * {@link #COLD_KELVIN} or less for {@link #PLUNGE_TICKS}, then sit on a rest chair under the open sky for {@link #REST_TICKS} within
 * {@link #REST_WINDOW} of the plunge. Going back into the sauna starts the round again.
 */
public final class Totonou {
    /** 25 °C: the plain water of a bath (15 °C) and the cold springs (8 to 24 °C) are cold enough; warmer water is not. */
    public static final double COLD_KELVIN = 298.15;
    public static final int PLUNGE_TICKS = 200;
    /** How long after the sauna a plunge still counts, and how long after the plunge the rest must be taken. */
    public static final long SAUNA_WINDOW = 6000;
    public static final long REST_WINDOW = 4800;
    public static final int REST_TICKS = 300;
    public static final int EFFECT_TICKS = 6000;
    /** Rounds of sauna, cold bath and rest that make a サウナー. */
    public static final int MASTER_ROUNDS = 10;
    private static final long NEVER = Long.MIN_VALUE / 2;

    private Totonou() { }

    /** {@code player} soaked for {@code ticks} in water of {@code conditions}; cold water after a sauna is a cold plunge. */
    public static void plunge(Player player, Bathing.Conditions conditions, int ticks, long now, boolean foot) {
        if (foot || conditions.kelvin() > COLD_KELVIN || conditions.rotten()) {
            return;
        }
        var state = player.getData(HSAttachments.SAUNA);
        if (state.heat < Sauna.ENOUGH_HEAT || now - state.lastHeat > SAUNA_WINDOW) {
            return;
        }
        state.coolTicks += ticks;
        if (state.cooledAt == NEVER && state.coolTicks >= PLUNGE_TICKS) {
            state.cooledAt = now;
            state.restTicks = 0;
            player.displayClientMessage(Component.translatable("japanese_hot_springs.totonou.cooled"), true);
            HSAdvancements.grant(player, "cold_plunge");
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide || player.tickCount % 20 != 0 || !player.hasData(HSAttachments.SAUNA)) {
            return;
        }
        var state = player.getData(HSAttachments.SAUNA);
        long now = player.level().getGameTime();
        if (state.cooledAt == NEVER) {
            return;
        }
        if (now - state.cooledAt > REST_WINDOW) {
            state.reset();
            return;
        }
        if (resting(player)) {
            state.restTicks += 20;
            if (state.restTicks >= REST_TICKS) {
                state.reset();
                state.lastHeat = NEVER;
                player.addEffect(new MobEffectInstance(HSMobEffects.TOTONOU, EFFECT_TICKS, 0));
                player.displayClientMessage(Component.translatable("japanese_hot_springs.totonou.done"), true);
                if (countRound(HSAdvancements.saved(player)) >= MASTER_ROUNDS) {
                    HSAdvancements.grant(player, "totonou_master");
                }
            }
        }
    }

    /** Counts one more finished round and returns how many there are. */
    public static int countRound(net.minecraft.nbt.CompoundTag data) {
        int rounds = data.getInt("totonou_rounds") + 1;
        data.putInt("totonou_rounds", rounds);
        return rounds;
    }

    /** Seated on a rest chair with nothing overhead but the sky. */
    public static boolean resting(Player player) {
        return player.getVehicle() instanceof SeatEntity seat && seat.onRestChair() && player.level().canSeeSky(player.blockPosition().above());
    }
}
