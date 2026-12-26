package net.createhotsprings.river;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.stream.LongStream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathWater;
import net.createhotsprings.bath.BathWaterColor;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.bath.Cloud;
import net.createhotsprings.bath.Treatment;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.spring.SpringData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;

/**
 * The hot stream water a chunk was generated with: which columns it stands in, how it runs there and what it is. The blocks only show that
 * there is water; its temperature and analysis are kept here once per stretch, saved with the chunk and sent to the players who see it.
 */
public final class StreamChunk {
    /**
     * A stretch of water with one temperature and one analysis.
     *
     * @param flow      what runs through it, or 0 for water that was poured from a bucket and stands
     * @param treatment what was done to poured water before
     */
    public record Reach(double kelvin, int flow, SpringData water, Optional<Treatment> treatment) {
        static final Codec<Reach> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("kelvin").forGetter(Reach::kelvin),
            Codec.INT.fieldOf("flow").forGetter(Reach::flow),
            SpringData.CODEC.fieldOf("water").forGetter(Reach::water),
            Treatment.CODEC.optionalFieldOf("treatment").forGetter(Reach::treatment)
        ).apply(instance, Reach::new));

        public Reach(double kelvin, int flow, SpringData water) {
            this(kelvin, flow, water, Optional.empty());
        }

        public boolean poured() {
            return flow == 0;
        }

        /** The colour of the water where it stands. */
        public int color() {
            return BathWaterColor.of(water, treatment.map(state -> BathHygiene.Quality.of(state.dirt(), state.bacteria())).orElse(BathHygiene.Quality.FRESH),
                treatment.map(Treatment::cloud).orElse(Cloud.NONE));
        }

        private static final StreamCodec<ByteBuf, Optional<Treatment>> TREATMENT = ByteBufCodecs.optional(Treatment.STREAM_CODEC);

        static void write(RegistryFriendlyByteBuf buffer, Reach reach) {
            buffer.writeDouble(reach.kelvin());
            buffer.writeVarInt(reach.flow());
            SpringData.STREAM_CODEC.encode(buffer, reach.water());
            TREATMENT.encode(buffer, reach.treatment());
        }

        static Reach read(RegistryFriendlyByteBuf buffer) {
            return new Reach(buffer.readDouble(), buffer.readVarInt(), SpringData.STREAM_CODEC.decode(buffer), TREATMENT.decode(buffer));
        }
    }

    /** One column of water: the rock under it, the surface of its pool and the top of the water falling into it. */
    public record Water(int x, int z, int floor, int surface, int top, int direction, int amount, int reach, int feeds) {
        public Water(int x, int z, int floor, int surface, int top, int direction, int amount, int reach) {
            this(x, z, floor, surface, top, direction, amount, reach, 0);
        }

        public boolean falls() {
            return top > surface;
        }

        /** The block that belongs at a height, or nothing outside the water. */
        public Optional<BlockState> state(int y) {
            return y > floor && y <= top ? Optional.of(HotStreamBlock.water(y, surface, top, direction, amount)) : Optional.empty();
        }

        /** The column in one number, as it is saved and sent. */
        public long packed() {
            return x & 15L | (z & 15L) << 4 | (floor + 2048L) << 8 | (surface + 2048L) << 20 | (top + 2048L) << 32 | (long) direction << 44
                | (long) amount << 48 | (long) reach << 52 | (long) feeds << 60;
        }

        static Water of(long packed) {
            return new Water((int) (packed & 15), (int) (packed >> 4 & 15), (int) (packed >> 8 & 4095) - 2048, (int) (packed >> 20 & 4095) - 2048,
                (int) (packed >> 32 & 4095) - 2048, (int) (packed >> 44 & 15), (int) (packed >> 48 & 15), (int) (packed >> 52 & 255), (int) (packed >>> 60));
        }
    }

    public static final Codec<StreamChunk> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Reach.CODEC.listOf().fieldOf("reaches").forGetter(StreamChunk::reaches),
        Codec.LONG_STREAM.fieldOf("columns").forGetter(chunk -> LongStream.of(chunk.packed()))
    ).apply(instance, (reaches, columns) -> new StreamChunk(reaches, columns.toArray())));

    /** Set by the client: the water of a chunk arrives after its blocks, which then need their colour. */
    public static BiConsumer<LevelChunk, StreamChunk> received = (chunk, water) -> { };

    /** Whole chunks only: nothing changes a record once the chunk is generated. */
    public static final AttachmentSyncHandler<StreamChunk> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public void write(RegistryFriendlyByteBuf buffer, StreamChunk water, boolean initial) {
            buffer.writeVarInt(water.reaches.size());
            for (var reach : water.reaches) {
                Reach.write(buffer, reach);
            }
            buffer.writeLongArray(water.packed());
        }

        @Override
        public StreamChunk read(IAttachmentHolder holder, RegistryFriendlyByteBuf buffer, StreamChunk previous) {
            int count = buffer.readVarInt();
            var reaches = new ArrayList<Reach>();
            for (int i = 0; i < count; i++) {
                reaches.add(Reach.read(buffer));
            }
            var water = new StreamChunk(reaches, buffer.readLongArray());
            if (holder instanceof LevelChunk chunk) {
                received.accept(chunk, water);
            }
            return water;
        }
    };

    private final List<Reach> reaches;
    private final List<Water> columns;
    private final Water[] byPlace = new Water[256];
    private final Bathing.Conditions[] conditions;

    public StreamChunk(List<Reach> reaches, long[] packed) {
        this.reaches = List.copyOf(reaches);
        conditions = new Bathing.Conditions[reaches.size()];
        var list = new ArrayList<Water>();
        for (long column : packed) {
            var water = Water.of(column);
            if (water.reach() < this.reaches.size()) {
                list.add(water);
                byPlace[water.x() | water.z() << 4] = water;
            }
        }
        columns = List.copyOf(list);
    }

    public List<Reach> reaches() {
        return reaches;
    }

    public List<Water> columns() {
        return columns;
    }

    private long[] packed() {
        return columns.stream().mapToLong(Water::packed).toArray();
    }

    /** The water in a column of the level, or null. */
    public Water at(int x, int z) {
        return byPlace[x & 15 | (z & 15) << 4];
    }

    public Optional<Water> column(int x, int z) {
        return Optional.ofNullable(byPlace[x & 15 | (z & 15) << 4]);
    }

    public Optional<Reach> reach(BlockPos pos) {
        return column(pos.getX(), pos.getZ()).filter(water -> pos.getY() > water.floor() && pos.getY() <= water.top())
            .map(water -> reaches.get(water.reach()));
    }

    /** What the water does to a bather. That of a river is untreated spring water that keeps running. */
    private Bathing.Conditions conditions(int reach) {
        if (conditions[reach] == null) {
            conditions[reach] = conditions(reaches.get(reach));
        }
        return conditions[reach];
    }

    static Bathing.Conditions conditions(Reach stretch) {
        var water = new BathWater();
        var state = stretch.treatment();
        water.add(new BathWater.Incoming(Optional.of(stretch.water()), stretch.kelvin(), 0, 0, false, state.map(Treatment::dirt).orElse(0f),
            state.map(Treatment::bacteria).orElse(0f), state.map(Treatment::chlorine).orElse(0f), false, 0), 1000, 1000);
        return Bathing.Conditions.of(water, !stretch.poured());
    }

    public Optional<Bathing.Conditions> conditions(BlockPos pos) {
        return column(pos.getX(), pos.getZ()).filter(water -> pos.getY() > water.floor() && pos.getY() <= water.top())
            .map(water -> conditions(water.reach()));
    }

    /** The record of a loaded chunk; never loads one. */
    public static Optional<StreamChunk> at(Level level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? Optional.empty() : Optional.ofNullable(chunk.getExistingDataOrNull(HSAttachments.STREAM.get()));
    }

    /** Collects a chunk's columns from a plan, keeping only the stretches that pass through it. */
    static final class Builder {
        private final HotRiverPlan plan;
        private final Map<Integer, Integer> indices = new HashMap<>();
        private final List<Reach> reaches = new ArrayList<>();
        private final List<Long> columns = new ArrayList<>();

        Builder(HotRiverPlan plan) {
            this.plan = plan;
        }

        void add(HotRiverPlan.Column column) {
            add(column, column.floor(), column.surface());
        }

        void add(HotRiverPlan.Column column, int floor, int surface) {
            int reach = indices.computeIfAbsent(column.reach(), index -> {
                var source = plan.reaches().get(index);
                reaches.add(new Reach(source.kelvin(), source.flow(), source.water()));
                return reaches.size() - 1;
            });
            columns.add(new Water(column.x(), column.z(), floor, surface, column.top(), column.direction(), column.amount(),
                reach, column.feeds()).packed());
        }

        Optional<StreamChunk> build() {
            return columns.isEmpty() ? Optional.empty()
                : Optional.of(new StreamChunk(reaches, columns.stream().mapToLong(Long::longValue).toArray()));
        }
    }
}
