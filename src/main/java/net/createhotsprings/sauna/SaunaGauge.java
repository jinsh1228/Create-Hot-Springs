package net.createhotsprings.sauna;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** What the gauge on the screen of a bather shows: the step of the round, how far it is in percent, and the air of the sauna. Only the bather gets it. */
public record SaunaGauge(Phase phase, int percent, int celsius, int humidity, int set) {
    public enum Phase {
        NONE, SAUNA, COLD, REST
    }

    public static final SaunaGauge NONE = new SaunaGauge(Phase.NONE, 0, 0, 0, 0);
    public static final StreamCodec<ByteBuf, SaunaGauge> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT.map(i -> Phase.values()[Math.floorMod(i, Phase.values().length)], Phase::ordinal), SaunaGauge::phase,
        ByteBufCodecs.VAR_INT, SaunaGauge::percent,
        ByteBufCodecs.VAR_INT, SaunaGauge::celsius,
        ByteBufCodecs.VAR_INT, SaunaGauge::humidity,
        ByteBufCodecs.VAR_INT, SaunaGauge::set,
        SaunaGauge::new);

    /** Percent of the sauna gauge at which the bather is warm enough for the cold bath, and at which it is time to leave. */
    public static final int ENOUGH = (int) (100 * Sauna.ENOUGH_HEAT / Sauna.TOO_MUCH_HEAT);
    public static final int WARNING = (int) (100 * Sauna.WARNING_HEAT / Sauna.TOO_MUCH_HEAT);

    public static SaunaGauge of(Sauna.State state, long now) {
        int set = 1 + (now - state.setAt <= Totonou.SET_WINDOW ? Math.min(state.sets, Totonou.MAX_SETS - 1) : 0);
        if (state.inside(now)) {
            return new SaunaGauge(Phase.SAUNA, percent(state.heat, Sauna.TOO_MUCH_HEAT), (int) Math.round(state.celsius),
                (int) Math.round(state.humidity * 100), set);
        }
        if (state.cooledAt != Sauna.NEVER) {
            return new SaunaGauge(Phase.REST, percent(state.restTicks, Totonou.REST_TICKS), 0, 0, set);
        }
        if (state.heat >= Sauna.ENOUGH_HEAT && now - state.lastHeat <= Totonou.SAUNA_WINDOW) {
            return new SaunaGauge(Phase.COLD, percent(state.coolTicks, Totonou.PLUNGE_TICKS), 0, 0, set);
        }
        return NONE;
    }

    private static int percent(double part, double whole) {
        return (int) Math.min(100, 100 * part / whole);
    }
}
