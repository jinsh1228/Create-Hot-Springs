package net.createhotsprings.river;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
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
 * blocks, set when water first gets there: it changes only when other water comes, however the water rises and falls in it. Water poured from a
 * bucket has an entry for each block of it, because it is taken up again as the water it was.
 */
public final class SpillChunk {
    private static final int MOST_REACHES = 255;
    /** From this many waters on, those that are nowhere any more are dropped before another is added. */
    private static final int MANY_REACHES = 64;

    private record Poured(int place, int reach) {
        private static final Codec<Poured> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("place").forGetter(Poured::place),
            Codec.INT.fieldOf("reach").forGetter(Poured::reach)
        ).apply(instance, Poured::new));
    }

    public static final Codec<SpillChunk> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        StreamChunk.Reach.CODEC.listOf().fieldOf("reaches").forGetter(spill -> spill.reaches),
        Codec.BYTE_BUFFER.fieldOf("columns").forGetter(spill -> ByteBuffer.wrap(spill.columns.clone())),
        Poured.CODEC.listOf().optionalFieldOf("poured", List.of()).forGetter(spill -> spill.poured.entrySet().stream()
            .map(water -> new Poured(water.getKey(), water.getValue())).toList())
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
            boolean whole = initial || spill.renumbered;
            int from = whole ? 0 : spill.sent;
            buffer.writeVarInt(from);
            buffer.writeVarInt(spill.reaches.size() - from);
            for (int i = from; i < spill.reaches.size(); i++) {
                StreamChunk.Reach.write(buffer, spill.reaches.get(i));
            }
            var columns = spill.changed;
            if (whole) {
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
            var poured = whole ? spill.poured.keySet() : spill.changedPoured;
            buffer.writeVarInt(poured.size());
            for (int place : poured) {
                buffer.writeVarInt(place);
                buffer.writeVarInt(spill.poured.getOrDefault(place, -1) + 1);
            }
            if (!initial) {
                spill.changed.clear();
                spill.changedPoured.clear();
                spill.renumbered = false;
                spill.sent = spill.reaches.size();
            }
        }

        @Override
        public SpillChunk read(IAttachmentHolder holder, RegistryFriendlyByteBuf buffer, SpillChunk previous) {
            int from = buffer.readVarInt();
            // All of it comes anew when the waters were numbered anew. What draws the old one keeps it until then.
            var spill = previous == null || from == 0 ? new SpillChunk() : previous;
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
            int poured = buffer.readVarInt();
            for (int i = 0; i < poured; i++) {
                int place = buffer.readVarInt();
                int reach = buffer.readVarInt() - 1;
                if (reach < 0) {
                    spill.poured.remove(place);
                } else {
                    spill.poured.put(place, reach);
                }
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
    /** The place in the list of the water poured at a block, by {@link #place}. Read by the threads that build chunk meshes. */
    private final Map<Integer, Integer> poured = new ConcurrentHashMap<>();
    private final Set<Integer> changedPoured = new HashSet<>();
    private int sent;
    /** Whether the list has been cut down since it was last sent. */
    private boolean renumbered;

    public SpillChunk() {
        this(List.of(), ByteBuffer.allocate(0), List.of());
    }

    private SpillChunk(List<StreamChunk.Reach> reaches, ByteBuffer columns, List<Poured> poured) {
        this.reaches = new CopyOnWriteArrayList<>(reaches);
        this.columns = new byte[256];
        columns.duplicate().get(this.columns, 0, Math.min(256, columns.remaining()));
        for (var water : poured) {
            if (water.reach() >= 0 && water.reach() < reaches.size()) {
                this.poured.put(water.place(), water.reach());
            }
        }
        sent = reaches.size();
    }

    private static int place(int x, int y, int z) {
        return x & 15 | (z & 15) << 4 | y + 2048 << 8;
    }

    private static int place(BlockPos pos) {
        return place(pos.getX(), pos.getY(), pos.getZ());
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

    /** The place in {@link #reaches} of the water that was poured at a block, or -1. */
    public int poured(int x, int y, int z) {
        return poured.isEmpty() ? -1 : poured.getOrDefault(place(x, y, z), -1);
    }

    /** Marks the columns in which water was poured, by x and 16 times z. */
    public BitSet pouredColumns() {
        var columns = new BitSet(256);
        for (int place : poured.keySet()) {
            columns.set(place & 255);
        }
        return columns;
    }

    /** The place in {@link #reaches} of the water at a block, or -1. */
    private int number(BlockPos pos) {
        int reach = poured(pos.getX(), pos.getY(), pos.getZ());
        reach = reach < 0 ? (columns[index(pos)] & 255) - 1 : reach;
        return reach < reaches.size() ? reach : -1;
    }

    /** The water in a column, by its number: x and 16 times z within the chunk. Null where none has been. */
    public StreamChunk.Reach at(int column) {
        int reach = (columns[column] & 255) - 1;
        return reach < 0 || reach >= reaches.size() ? null : reaches.get(reach);
    }

    public Optional<StreamChunk.Reach> reach(BlockPos pos) {
        int reach = number(pos);
        return reach < 0 ? Optional.empty() : Optional.of(reaches.get(reach));
    }

    public Optional<Bathing.Conditions> conditions(BlockPos pos) {
        int reach = number(pos);
        if (reach < 0) {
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
        columns[column] = (byte) (Math.min(add(water), MOST_REACHES - 1) + 1);
        changed.set(column);
        return true;
    }

    /** Notes water poured at a block. */
    public void pour(BlockPos pos, StreamChunk.Reach water) {
        poured.put(place(pos), add(water));
        changedPoured.add(place(pos));
    }

    /** Forgets the water poured at a block. Whether there was any. */
    public boolean forget(BlockPos pos) {
        if (poured.remove(place(pos)) == null) {
            return false;
        }
        changedPoured.add(place(pos));
        return true;
    }

    private int add(StreamChunk.Reach water) {
        int reach = reaches.indexOf(water);
        if (reach < 0) {
            if (reaches.size() >= MANY_REACHES) {
                tidy();
            }
            reach = reaches.size();
            reaches.add(water);
        }
        return reach;
    }

    /** Drops the waters that are nowhere any more: every bucket can hold another one. */
    private void tidy() {
        var used = new TreeSet<>(poured.values());
        for (byte column : columns) {
            if (column != 0) {
                used.add((column & 255) - 1);
            }
        }
        if (used.size() >= reaches.size()) {
            return;
        }
        var kept = new ArrayList<StreamChunk.Reach>();
        var numbers = new HashMap<Integer, Integer>();
        for (int old : used) {
            if (old < reaches.size()) {
                numbers.put(old, kept.size());
                kept.add(reaches.get(old));
            }
        }
        reaches.clear();
        reaches.addAll(kept);
        for (int i = 0; i < columns.length; i++) {
            columns[i] = (byte) (columns[i] == 0 ? 0 : numbers.getOrDefault((columns[i] & 255) - 1, -1) + 1);
        }
        poured.replaceAll((place, old) -> numbers.get(old));
        conditions.clear();
        renumbered = true;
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

    static void pour(Level level, BlockPos pos, StreamChunk.Reach water) {
        var chunk = level.getChunkAt(pos);
        chunk.getData(HSAttachments.SPILL.get()).pour(pos, water);
        chunk.setUnsaved(true);
        chunk.syncData(HSAttachments.SPILL.get());
    }

    static void forget(Level level, BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        var spill = chunk.getExistingDataOrNull(HSAttachments.SPILL.get());
        if (spill != null && spill.forget(pos)) {
            chunk.setUnsaved(true);
            chunk.syncData(HSAttachments.SPILL.get());
        }
    }
}
