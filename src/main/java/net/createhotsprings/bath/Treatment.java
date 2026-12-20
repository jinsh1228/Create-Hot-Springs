package net.createhotsprings.bath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What water drained from a bath carries back with it (the {@code create_hot_springs:treatment} component): the shares of it that were
 * plain water added to a bath and water warmed above its spring, its dirt, bacteria and residual chlorine, and the temperature it left the
 * bath at. Poured into a bath again it counts as circulated water (DESIGN.md 12), and as heated if it comes back warmer than it left.
 * Values are rounded so that water drained a moment apart stacks in a tank.
 */
public record Treatment(float addedWater, float heated, float dirt, float bacteria, float chlorine, float kelvin) {
    public static final Codec<Treatment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.FLOAT.fieldOf("added_water").forGetter(Treatment::addedWater),
        Codec.FLOAT.fieldOf("heated").forGetter(Treatment::heated),
        Codec.FLOAT.fieldOf("dirt").forGetter(Treatment::dirt),
        Codec.FLOAT.fieldOf("bacteria").forGetter(Treatment::bacteria),
        Codec.FLOAT.fieldOf("chlorine").forGetter(Treatment::chlorine),
        Codec.FLOAT.fieldOf("kelvin").forGetter(Treatment::kelvin)
    ).apply(instance, Treatment::new));

    public static final StreamCodec<ByteBuf, Treatment> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.FLOAT, Treatment::addedWater,
        ByteBufCodecs.FLOAT, Treatment::heated,
        ByteBufCodecs.FLOAT, Treatment::dirt,
        ByteBufCodecs.FLOAT, Treatment::bacteria,
        ByteBufCodecs.FLOAT, Treatment::chlorine,
        ByteBufCodecs.FLOAT, Treatment::kelvin,
        Treatment::new);

    /** Shares to the percent, dirt, bacteria and the temperature to a tenth, chlorine to a hundredth of a mg/L. */
    public static Treatment rounded(double addedWater, double heated, double dirt, double bacteria, double chlorine, double kelvin) {
        return new Treatment(round(addedWater, 100), round(heated, 100), round(dirt, 10), round(bacteria, 10), round(chlorine, 100),
            round(kelvin, 10));
    }

    private static float round(double value, double steps) {
        return (float) (Math.round(Math.max(0, value) * steps) / steps);
    }
}
