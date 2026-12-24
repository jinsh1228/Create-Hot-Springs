package net.createhotsprings.sauna;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * ととのい, the calm after a round of sauna, a cold bath and a rest: warm up to {@link Sauna#ENOUGH_HEAT}, cool down in water of
 * {@link #COLD_KELVIN} or less for {@link #PLUNGE_TICKS}, then sit on a rest chair under the open sky for {@link #REST_TICKS} within
 * {@link #REST_WINDOW} of the plunge. Going back into the sauna starts the round again. Rounds that follow one another within {@link #SET_WINDOW} are
 * sets, and each one up to the third deepens the calm.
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
    /** Water below 10 °C makes the calm last longer. */
    public static final double ICY_KELVIN = 283.15;
    public static final int ICY_TICKS = 1200;
    /** What a bather who took in {@link Sauna#IDEAL_HEAT} and did not overheat gets on top. */
    public static final int WARM_TICKS = 2400;
    /** Ticks after a round within which the next one must be finished to count as the next set, and the sets that make a difference. */
    public static final long SET_WINDOW = 24000;
    public static final int MAX_SETS = 3;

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
        state.icy |= conditions.kelvin() < ICY_KELVIN;
        if (state.cooledAt == Sauna.NEVER && state.coolTicks >= PLUNGE_TICKS) {
            state.cooledAt = now;
            state.restTicks = 0;
            player.displayClientMessage(Component.translatable("japanese_hot_springs.totonou.cooled"), true);
            HSAdvancements.grant(player, "cold_plunge");
        }
    }

    /**
     * The game's own water, wherever it is, is a cold bath too: a pool that was only filled with buckets, a river or the sea. It counts as the
     * plain water of a bath (15 °C). Where the mod's water has the bather ({@link Bathing}), that water's temperature decides instead.
     */
    public static void wade(Player player, int ticks, long now) {
        if (player.isSpectator() || player.getFluidTypeHeight(NeoForgeMod.WATER_TYPE.value()) < BathSpoutBlockEntity.SOAK_DEPTH
                || player.hasData(HSAttachments.BATHING) && player.getData(HSAttachments.BATHING).soaking(now)) {
            return;
        }
        Sweat.plunged(player);
        plunge(player, Bathing.Conditions.NONE, ticks, now, false);
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide || player.tickCount % 20 != 0 || !player.hasData(HSAttachments.SAUNA)) {
            return;
        }
        var state = player.getData(HSAttachments.SAUNA);
        long now = player.level().getGameTime();
        wade(player, 20, now);
        round(player, state, now);
        var gauge = SaunaGauge.of(state, now);
        if (!gauge.equals(player.getExistingData(HSAttachments.SAUNA_GAUGE).orElse(SaunaGauge.NONE))) {
            player.setData(HSAttachments.SAUNA_GAUGE, gauge);
        }
    }

    private static void round(Player player, Sauna.State state, long now) {
        if (state.cooledAt == Sauna.NEVER) {
            return;
        }
        if (now - state.cooledAt > REST_WINDOW) {
            state.reset();
            return;
        }
        if (resting(player)) {
            state.restTicks += 20;
            if (state.restTicks >= REST_TICKS) {
                finish(player, state, now);
            }
        }
    }

    /** The rest is over: the calm comes, deeper with every set. */
    public static void finish(Player player, Sauna.State state, long now) {
        int ticks = effectTicks(state);
        state.sets = now - state.setAt <= SET_WINDOW ? Math.min(MAX_SETS, state.sets + 1) : 1;
        state.setAt = now;
        state.reset();
        player.addEffect(new MobEffectInstance(HSMobEffects.TOTONOU, ticks, state.sets - 1));
        player.displayClientMessage(Component.translatable("japanese_hot_springs.totonou.done", state.sets), true);
        if (state.sets == MAX_SETS) {
            HSAdvancements.grant(player, "three_sets");
        }
        if (countRound(HSAdvancements.saved(player)) >= MASTER_ROUNDS) {
            HSAdvancements.grant(player, "totonou_master");
        }
    }

    /** How long the calm of this round lasts: a thorough sauna and icy water make it longer, overheating takes the first away. */
    public static int effectTicks(Sauna.State state) {
        double warm = state.heat >= Sauna.TOO_MUCH_HEAT ? 0 : Math.clamp((state.heat - Sauna.ENOUGH_HEAT) / (Sauna.IDEAL_HEAT - Sauna.ENOUGH_HEAT), 0, 1);
        return EFFECT_TICKS + (int) (warm * WARM_TICKS) + (state.icy ? ICY_TICKS : 0);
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
