package net.createhotsprings.network;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.PaneSketch;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Squares of a fogged pane that a finger has just wiped. From the one who draws to the server, and from there to the others. */
public record PaneSketchPayload(BlockPos pane, Direction side, List<Integer> squares) implements CustomPacketPayload {
    /** All the squares of a pane. */
    public static final int MOST = PaneSketch.SQUARES * PaneSketch.SQUARES;
    public static final Type<PaneSketchPayload> TYPE = new Type<>(CreateHotSprings.id("pane_sketch"));
    public static final StreamCodec<ByteBuf, PaneSketchPayload> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, PaneSketchPayload::pane,
        Direction.STREAM_CODEC, PaneSketchPayload::side,
        ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MOST)), PaneSketchPayload::squares,
        PaneSketchPayload::new);

    /** Whether all the squares lie on the pane. */
    public boolean valid() {
        return squares.stream().allMatch(square -> square >= 0 && square < MOST);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
