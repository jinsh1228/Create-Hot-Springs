package net.createhotsprings.spring;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * The spring a stack of hot spring water came from, as its analysis gives it: where it rises, its temperature at the wellhead, its pH and
 * what is dissolved in each kilogram. The water’s current temperature is a separate component on the stack.
 * Values are rounded to the analysis precision so that water from one spring always stacks.
 */
public record SpringData(ResourceKey<Level> dimension, int chunkX, int chunkZ, float sourceKelvin, float ph, Map<Constituent, Float> constituents) {
    /** Analyses give amounts to two decimals. */
    public static final float PRECISION = 0.01f;

    private static final Codec<Map<Constituent, Float>> CONSTITUENTS_CODEC = Codec.unboundedMap(Constituent.CODEC, Codec.FLOAT);

    public static final Codec<SpringData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(SpringData::dimension),
        Codec.INT.fieldOf("chunk_x").forGetter(SpringData::chunkX),
        Codec.INT.fieldOf("chunk_z").forGetter(SpringData::chunkZ),
        Codec.FLOAT.fieldOf("source_kelvin").forGetter(SpringData::sourceKelvin),
        Codec.FLOAT.fieldOf("ph").forGetter(SpringData::ph),
        CONSTITUENTS_CODEC.fieldOf("constituents").forGetter(SpringData::constituents)
    ).apply(instance, SpringData::new));

    public static final StreamCodec<ByteBuf, SpringData> STREAM_CODEC = StreamCodec.composite(
        ResourceKey.streamCodec(Registries.DIMENSION), SpringData::dimension,
        ByteBufCodecs.VAR_INT, SpringData::chunkX,
        ByteBufCodecs.VAR_INT, SpringData::chunkZ,
        ByteBufCodecs.FLOAT, SpringData::sourceKelvin,
        ByteBufCodecs.FLOAT, SpringData::ph,
        ByteBufCodecs.map(size -> new EnumMap<>(Constituent.class), Constituent.STREAM_CODEC, ByteBufCodecs.FLOAT), SpringData::constituents,
        SpringData::new
    );

    public SpringData {
        if (!Float.isFinite(sourceKelvin) || sourceKelvin <= 0) {
            throw new IllegalArgumentException("Invalid spring temperature: " + sourceKelvin);
        }
        if (!Float.isFinite(ph) || ph < 0 || ph > 14) {
            throw new IllegalArgumentException("Invalid spring pH: " + ph);
        }
        var rounded = new EnumMap<Constituent, Float>(Constituent.class);
        for (var entry : constituents.entrySet()) {
            float amount = round(entry.getValue());
            if (amount > 0) {
                rounded.put(entry.getKey(), amount);
            }
        }
        sourceKelvin = round(sourceKelvin);
        ph = round(ph);
        constituents = Collections.unmodifiableMap(rounded);
    }

    public ChunkPos chunk() {
        return new ChunkPos(chunkX, chunkZ);
    }

    /** mg (Bq for radon) per kilogram; 0 when the analysis does not list it. */
    public float amount(Constituent constituent) {
        return constituents.getOrDefault(constituent, 0f);
    }

    private static float round(float value) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Invalid spring value: " + value);
        }
        return Math.round(value / PRECISION) * PRECISION;
    }
}
