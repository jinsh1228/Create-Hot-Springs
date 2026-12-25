package net.createhotsprings.bath;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * What water drained from a bath carries back with it (the {@code japanese_hot_springs:treatment} component): the shares of it that were
 * plain water added to a bath and water warmed above its spring, its dirt, bacteria and residual chlorine, the temperature it left the
 * bath at, the share of it that held a bath additive (yunohana), and what clouds it. Poured into a bath again it counts as circulated water (DESIGN.md 12), and as heated if it comes back warmer than it left.
 * Values are rounded so that water drained a moment apart stacks in a tank.
 */
public record Treatment(float addedWater, float heated, float dirt, float bacteria, float chlorine, float kelvin, float additive,
    Cloud cloud) {
    public static final Codec<Treatment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.FLOAT.fieldOf("added_water").forGetter(Treatment::addedWater),
        Codec.FLOAT.fieldOf("heated").forGetter(Treatment::heated),
        Codec.FLOAT.fieldOf("dirt").forGetter(Treatment::dirt),
        Codec.FLOAT.fieldOf("bacteria").forGetter(Treatment::bacteria),
        Codec.FLOAT.fieldOf("chlorine").forGetter(Treatment::chlorine),
        Codec.FLOAT.fieldOf("kelvin").forGetter(Treatment::kelvin),
        Codec.FLOAT.optionalFieldOf("additive", 0f).forGetter(Treatment::additive),
        Cloud.CODEC.optionalFieldOf("cloud", Cloud.NONE).forGetter(Treatment::cloud)
    ).apply(instance, Treatment::new));

    public static final StreamCodec<ByteBuf, Treatment> STREAM_CODEC = StreamCodec.of((buffer, treatment) -> {
        buffer.writeFloat(treatment.addedWater);
        buffer.writeFloat(treatment.heated);
        buffer.writeFloat(treatment.dirt);
        buffer.writeFloat(treatment.bacteria);
        buffer.writeFloat(treatment.chlorine);
        buffer.writeFloat(treatment.kelvin);
        buffer.writeFloat(treatment.additive);
        buffer.writeFloat(treatment.cloud.strength());
        buffer.writeInt(treatment.cloud.color());
    }, buffer -> new Treatment(buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
        buffer.readFloat(), buffer.readFloat(), new Cloud(buffer.readFloat(), buffer.readInt())));

    /** Shares to the percent, dirt, bacteria and the temperature to a tenth, chlorine to a hundredth of a mg/L. */
    public static Treatment rounded(double addedWater, double heated, double dirt, double bacteria, double chlorine, double kelvin,
        double additive) {
        return new Treatment(round(addedWater, 100), round(heated, 100), round(dirt, 10), round(bacteria, 10), round(chlorine, 100),
            round(kelvin, 10), round(additive, 100), Cloud.NONE);
    }

    /** The same water with other dirt and bacteria (a filter took some out, or its clogged bed put some in). */
    public Treatment withDirt(double dirt, double bacteria) {
        return new Treatment(addedWater, heated, round(dirt, 10), round(bacteria, 10), chlorine, kelvin, additive, cloud);
    }

    /** The same water with minerals stirred in. */
    public Treatment withCloud(Cloud cloud) {
        return new Treatment(addedWater, heated, dirt, bacteria, chlorine, kelvin, additive, cloud);
    }

    private static float round(double value, double steps) {
        return (float) (Math.round(Math.max(0, value) * steps) / steps);
    }
}
