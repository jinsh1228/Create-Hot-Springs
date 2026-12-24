package net.createhotsprings.sauna;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/**
 * Sitting in a hot sauna (サウナ, ROADMAP.md 1). A bather in the room of a hot stove takes in heat while the air around them is at least
 * {@link #MIN_CELSIUS}; hotter and more humid air, a seat and a hot wind from a towel give more of it. Too long in it overheats. The heat is what a cold
 * bath and a rest outdoors then cool ({@link Totonou}).
 */
public final class Sauna {
    /** The air must be at least this hot for the room to count as a sauna. */
    public static final double MIN_CELSIUS = 60;
    /** Ticks between two checks of the bathers in a room. */
    public static final int INTERVAL = 20;
    /** Heat a bather needs from the sauna before a cold bath and a rest can bring the balance: one minute in dry air of 80 °C. */
    public static final double ENOUGH_HEAT = 1200;
    /** Heat from which more does no more good, and from which a bather is told to leave. */
    public static final double IDEAL_HEAT = 4800;
    public static final double WARNING_HEAT = 6000;
    /** Heat at which a bather overheats: six minutes in dry air of 80 °C, less when it is humid. */
    public static final double TOO_MUCH_HEAT = 7200;
    /** Löyly raises the heat a bather takes in by up to this share while the air is at full humidity. */
    public static final double HUMIDITY_HEAT = 1.5;
    /** Who sits still sweats more. */
    public static final double SEATED_HEAT = 1.2;
    /** Heat a drink takes from a bather, but never so much that they need to warm up again. */
    public static final double DRINK = 1200;
    /** Ticks of the overheated mark when a bather has had too much, and the heat after which it comes again. */
    public static final int OVERHEAT_TICKS = 600;
    public static final double OVERHEAT_AGAIN = 1200;
    /** Ticks for which a bather who leaves the hot air still counts as in the sauna. */
    private static final int INSIDE = 2 * INTERVAL;
    static final long NEVER = Long.MIN_VALUE / 2;

    private Sauna() { }

    /** How far a bather is in a round of sauna, cold bath and rest. */
    public static final class State {
        public static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("heat").forGetter(state -> state.heat),
            Codec.LONG.fieldOf("last_heat").forGetter(state -> state.lastHeat),
            Codec.LONG.fieldOf("cooled_at").forGetter(state -> state.cooledAt),
            Codec.INT.fieldOf("cool_ticks").forGetter(state -> state.coolTicks),
            Codec.INT.fieldOf("rest_ticks").forGetter(state -> state.restTicks),
            Codec.BOOL.fieldOf("icy").forGetter(state -> state.icy),
            Codec.INT.fieldOf("sets").forGetter(state -> state.sets),
            Codec.LONG.fieldOf("set_at").forGetter(state -> state.setAt)
        ).apply(instance, State::new));

        public double heat;
        /** The game time of the last heat taken in. */
        public long lastHeat = NEVER;
        /** The game time the bather last cooled down after a sauna, and how long they have cooled and rested for so far. */
        public long cooledAt = NEVER;
        public int coolTicks;
        public int restTicks;
        /** The cold bath was colder than {@link Totonou#ICY_KELVIN}. */
        public boolean icy;
        /** Rounds finished one after the other, and the game time of the last. */
        public int sets;
        public long setAt = NEVER;
        /** The stove and the air of the sauna the bather is in; not saved. */
        BlockPos stove = BlockPos.ZERO;
        double celsius;
        double humidity;

        public State() { }

        private State(double heat, long lastHeat, long cooledAt, int coolTicks, int restTicks, boolean icy, int sets, long setAt) {
            this.heat = heat;
            this.lastHeat = lastHeat;
            this.cooledAt = cooledAt;
            this.coolTicks = coolTicks;
            this.restTicks = restTicks;
            this.icy = icy;
            this.sets = sets;
            this.setAt = setAt;
        }

        /** Ends the round, finished or not. The sets before it stay. */
        public void reset() {
            heat = 0;
            lastHeat = NEVER;
            cooledAt = NEVER;
            coolTicks = 0;
            restTicks = 0;
            icy = false;
        }

        boolean inside(long now) {
            return now - lastHeat <= INSIDE;
        }
    }

    /** What {@code ticks} in air of {@code celsius} and {@code humidity} (0 to 1) give a bather. */
    public static double gain(double celsius, double humidity, boolean seated, boolean fanned, int ticks) {
        if (celsius < MIN_CELSIUS) {
            return 0;
        }
        return ticks * (1 + (celsius - 80) * .015) * (1 + HUMIDITY_HEAT * humidity) * (seated ? SEATED_HEAT : 1)
            * (fanned ? SaunaStoveBlockEntity.FAN_HEAT : 1);
    }

    /** {@code player} was in sauna air of {@code celsius} and {@code humidity} (0 to 1) from the stove at {@code stove} for {@code ticks}. */
    public static void heat(Player player, double celsius, double humidity, boolean fanned, int ticks, long now, BlockPos stove) {
        double gain = gain(celsius, humidity, player.getVehicle() instanceof SeatEntity, fanned, ticks);
        if (gain <= 0 || player.isSpectator()) {
            return;
        }
        Sweat.breakOut(player);
        var state = player.getData(HSAttachments.SAUNA);
        if (state.cooledAt != NEVER) {
            // A fresh round begins when the bather goes back in after having cooled.
            state.reset();
        } else if (!state.inside(now)) {
            // Time outside cools a bather who comes back without a cold bath.
            state.heat = Math.max(0, state.heat - (now - state.lastHeat));
            state.coolTicks = 0;
        }
        double before = state.heat;
        state.heat += gain;
        state.lastHeat = now;
        state.stove = stove;
        state.celsius = celsius;
        state.humidity = humidity;
        if (before < ENOUGH_HEAT && state.heat >= ENOUGH_HEAT) {
            HSAdvancements.grant(player, "sauna");
            tell(player, "enough");
        } else if (before < WARNING_HEAT && state.heat >= WARNING_HEAT) {
            tell(player, "leave");
        }
        if (state.heat >= TOO_MUCH_HEAT
            && Math.floor((state.heat - TOO_MUCH_HEAT) / OVERHEAT_AGAIN) > Math.floor((before - TOO_MUCH_HEAT) / OVERHEAT_AGAIN)) {
            player.addEffect(new MobEffectInstance(HSMobEffects.OVERHEATED, OVERHEAT_TICKS, 0));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, OVERHEAT_TICKS / 2, 0));
            tell(player, "too_hot");
        }
        if (state.heat >= ENOUGH_HEAT && player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.FALLING_WATER, player.getX(), player.getEyeY() - .1, player.getZ(), 1, .2, .15, .2, 0);
        }
    }

    private static void tell(Player player, String message) {
        player.displayClientMessage(Component.translatable("japanese_hot_springs.sauna." + message), true);
    }

    /** Whether {@code player} is in the hot air of a sauna, on the server as on their own client. */
    public static boolean inside(Player player) {
        return player.getExistingData(HSAttachments.SAUNA_GAUGE).map(gauge -> gauge.phase() == SaunaGauge.Phase.SAUNA).orElse(false);
    }

    /** {@code player} swings a towel in the sauna (アウフグース). Server only. */
    public static void fan(Player player, InteractionHand hand) {
        var state = player.getData(HSAttachments.SAUNA);
        if (!(player.level() instanceof ServerLevel level) || !(level.getBlockEntity(state.stove) instanceof SaunaStoveBlockEntity stove)) {
            return;
        }
        player.swing(hand, true);
        player.getCooldowns().addCooldown(player.getItemInHand(hand).getItem(), INTERVAL);
        if (!stove.fan()) {
            tell(player, "no_steam");
            return;
        }
        var look = player.getLookAngle();
        var at = player.getEyePosition().add(look.scale(1.1));
        level.sendParticles(net.createhotsprings.flow.ChannelEffects.STEAM.get(), at.x, at.y, at.z, 0, look.x, look.y * .5, look.z, .12);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y - .2, at.z, 0, look.x, look.y * .5, look.z, .25);
        level.playSound(null, player.blockPosition(), HSSounds.AUFGUSS.get(), net.minecraft.sounds.SoundSource.PLAYERS, .5f, 1);
        tell(player, "fanned");
        HSAdvancements.grant(player, "aufguss");
    }

    /** Water, milk or any other drink lets a bather stay longer. */
    public static void onDrink(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide && event.getItem().getUseAnimation() == UseAnim.DRINK
            && player.hasData(HSAttachments.SAUNA)) {
            var state = player.getData(HSAttachments.SAUNA);
            state.heat = Math.max(Math.min(state.heat, ENOUGH_HEAT), state.heat - DRINK);
        }
    }
}
