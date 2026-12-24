package net.createhotsprings.river;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.createhotsprings.bath.Bathing;
import net.createhotsprings.registry.HSAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;

/**
 * Where the water of a hot river has run out of its bed since the chunk was generated, and of which stretch it is. One entry for each column of
 * blocks, set when water first gets there: it changes only when other water comes, however the water rises and falls in it.
 */
public final class SpillChunk {
    private static final int MOST_REACHES = 255;

    public static final Codec<SpillChunk> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        StreamChunk.Reach.CODEC.listOf().fieldOf("reaches").forGetter(spill -> spill.reaches),
        Codec.BYTE_BUFFER.fieldOf("columns").forGetter(spill -> ByteBuffer.wrap(spill.columns.clone()))
    ).apply(instance, SpillChunk::new));

    /** Set by the client. The water of a chunk that has just been sent arrives after its blocks, which then need their colour. */
    public static Received received = (chunk, water, late) -> { };

    @FunctionalInterface
    public interface Received {
        void accept(LevelChunk chunk, SpillChunk water, boolean late);
    }

    /** After the first time only the columns that have changed are sent. */
    public static final AttachmentSyncHandler<SpillChunk> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public void write(RegistryFriendlyByteBuf buffer, SpillChunk spill, boolean initial) {
            int from = initial ? 0 : spill.sent;
            buffer.writeVarInt(from);
            buffer.writeVarInt(spill.reaches.size() - from);
            for (int i = from; i < spill.reaches.size(); i++) {
                StreamChunk.Reach.write(buffer, spill.reaches.get(i));
            }
            var columns = spill.changed;
            if (initial) {
                columns = new BitSet(256);
                for (int i = 0; i < 256; i++) {
                    columns.set(i, spill.columns[i] != 0);
                }
            }
            buffer.writeVarInt(columns.cardinality());
            for (int i = columns.nextSetBit(0); i >= 0; i = columns.nextSetBit(i + 1)) {
                buffer.writeByte(i);
                buffer.writeByte(spill.columns[i]);
            }
            if (!initial) {
                spill.changed.clear();
                spill.sent = spill.reaches.size();
            }
        }

        @Override
        public SpillChunk read(IAttachmentHolder holder, RegistryFriendlyByteBuf buffer, SpillChunk previous) {
            var spill = previous == null ? new SpillChunk() : previous;
            int from = buffer.readVarInt();
            int reaches = buffer.readVarInt();
            for (int i = from; i < from + reaches; i++) {
                var reach = StreamChunk.Reach.read(buffer);
                if (i < spill.reaches.size()) {
                    spill.reaches.set(i, reach);
                } else {
                    spill.reaches.add(reach);
                }
            }
            int columns = buffer.readVarInt();
            for (int i = 0; i < columns; i++) {
                spill.columns[buffer.readUnsignedByte()] = buffer.readByte();
            }
            if (holder instanceof LevelChunk chunk) {
                received.accept(chunk, spill, previous == null);
            }
            return spill;
        }
    };

    private final List<StreamChunk.Reach> reaches;
    /** One more than the place in the list, or 0 where no water has been, by x and then z. Read by the threads that build chunk meshes. */
    private final byte[] columns;
    private final List<Bathing.Conditions> conditions = new ArrayList<>();
    private final BitSet changed = new BitSet(256);
    private int sent;

    public SpillChunk() {
        this(List.of(), ByteBuffer.allocate(0));
    }

    private SpillChunk(List<StreamChunk.Reach> reaches, ByteBuffer columns) {
        this.reaches = new CopyOnWriteArrayList<>(reaches);
        this.columns = new byte[256];
        columns.duplicate().get(this.columns, 0, Math.min(256, columns.remaining()));
        sent = reaches.size();
    }

    private static int index(BlockPos pos) {
        return pos.getX() & 15 | (pos.getZ() & 15) << 4;
    }

    public List<StreamChunk.Reach> reaches() {
        return reaches;
    }

    /** The place in {@link #reaches} of the water in a column, or -1. */
    public int index(int x, int z) {
        return (columns[x & 15 | (z & 15) << 4] & 255) - 1;
    }

    /** The water in a column, by its number: x and 16 times z within the chunk. Null where none has been. */
    public StreamChunk.Reach at(int column) {
        int reach = (columns[column] & 255) - 1;
        return reach < 0 || reach >= reaches.size() ? null : reaches.get(reach);
    }

    public Optional<StreamChunk.Reach> reach(BlockPos pos) {
        return Optional.ofNullable(at(index(pos)));
    }

    public Optional<Bathing.Conditions> conditions(BlockPos pos) {
        int reach = (columns[index(pos)] & 255) - 1;
        if (reach < 0 || reach >= reaches.size()) {
            return Optional.empty();
        }
        while (conditions.size() <= reach) {
            conditions.add(StreamChunk.conditions(reaches.get(conditions.size())));
        }
        return Optional.of(conditions.get(reach));
    }

    /** Notes the water of a column. Whether that was news. */
    public boolean set(BlockPos pos, StreamChunk.Reach water) {
        int column = index(pos);
        if (water.equals(at(column))) {
            return false;
        }
        int reach = reaches.indexOf(water);
        if (reach < 0 && reaches.size() < MOST_REACHES) {
            reach = reaches.size();
            reaches.add(water);
        }
        columns[column] = (byte) ((reach < 0 ? MOST_REACHES - 1 : reach) + 1);
        changed.set(column);
        return true;
    }

    /** The record of a loaded chunk; never loads one. */
    public static Optional<SpillChunk> at(Level level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? Optional.empty() : Optional.ofNullable(chunk.getExistingDataOrNull(HSAttachments.SPILL.get()));
    }

    /** Notes which water runs into a column of a loaded chunk. */
    static void mark(Level level, BlockPos pos, StreamChunk.Reach water) {
        var chunk = level.getChunkAt(pos);
        if (chunk.getData(HSAttachments.SPILL.get()).set(pos, water)) {
            chunk.setUnsaved(true);
            chunk.syncData(HSAttachments.SPILL.get());
        }
    }
}
