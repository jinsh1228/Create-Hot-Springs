package net.createhotsprings.network;

import io.netty.buffer.ByteBuf;
import net.createhotsprings.CreateHotSprings;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells a client that steam rises over a chunk it has just been sent, because a spring of 60 °C or more lies under it. */
public record SteamPayload(int chunkX, int chunkZ) implements CustomPacketPayload {
    public static final Type<SteamPayload> TYPE = new Type<>(CreateHotSprings.id("steam"));
    public static final StreamCodec<ByteBuf, SteamPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, SteamPayload::chunkX,
        ByteBufCodecs.VAR_INT, SteamPayload::chunkZ,
        SteamPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
