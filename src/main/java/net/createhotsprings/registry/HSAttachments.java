package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.effect.OdorExposure;
import net.createhotsprings.river.SpillChunk;
import net.createhotsprings.river.StreamSpill;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** What bathers and chunks carry. A soak in progress is not saved: leaving the game ends it without its effects. */
public final class HSAttachments {
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, CreateHotSprings.MOD_ID);

    public static final Supplier<AttachmentType<Bathing.State>> BATHING = TYPES.register("bathing",
        () -> AttachmentType.builder(() -> new Bathing.State()).build());

    public static final Supplier<AttachmentType<net.createhotsprings.sauna.Sauna.State>> SAUNA = TYPES.register("sauna",
        () -> AttachmentType.builder(net.createhotsprings.sauna.Sauna.State::new).serialize(net.createhotsprings.sauna.Sauna.State.CODEC).build());
    /** The step of the sauna round a bather is at, for the gauge on their own screen. */
    public static final Supplier<AttachmentType<net.createhotsprings.sauna.SaunaGauge>> SAUNA_GAUGE = TYPES.register("sauna_gauge",
        () -> AttachmentType.builder(() -> net.createhotsprings.sauna.SaunaGauge.NONE)
            .sync((holder, viewer) -> holder == viewer, net.createhotsprings.sauna.SaunaGauge.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<net.createhotsprings.spa.SpaState>> SPA = TYPES.register("spa",
        () -> AttachmentType.builder(net.createhotsprings.spa.SpaState::new).build());

    public static final Supplier<AttachmentType<Integer>> UNWASHED = TYPES.register("unwashed",
        () -> AttachmentType.builder(() -> 0).serialize(com.mojang.serialization.Codec.INT).copyOnDeath().build());
    public static final Supplier<AttachmentType<net.createhotsprings.effect.Hygiene.Soak>> WASH = TYPES.register("wash",
        () -> AttachmentType.builder(net.createhotsprings.effect.Hygiene.Soak::new).build());

    public static final Supplier<AttachmentType<OdorExposure>> ODOR_EXPOSURE = TYPES.register("odor_exposure",
        () -> AttachmentType.builder(OdorExposure::new).build());

    public static final Supplier<AttachmentType<java.util.BitSet>> TOWN_AIR = TYPES.register("town_air",
        () -> AttachmentType.builder(() -> new java.util.BitSet())
            .serialize(com.mojang.serialization.Codec.LONG_STREAM.xmap(stream -> java.util.BitSet.valueOf(stream.toArray()),
                bits -> java.util.Arrays.stream(bits.toLongArray()))).build());

    /** The troughs a town laid in a chunk, until they have been looked at again after all of its generation. */
    public static final Supplier<AttachmentType<java.util.List<net.minecraft.nbt.CompoundTag>>> TOWN_TROUGHS = TYPES.register("town_troughs",
        () -> AttachmentType.<java.util.List<net.minecraft.nbt.CompoundTag>>builder(() -> new java.util.ArrayList<>())
            .serialize(net.minecraft.nbt.CompoundTag.CODEC.listOf()).build());

    /** The hot river water a chunk was generated with (temperature and analysis by stretch). Clients need it for the colour. */
    public static final Supplier<AttachmentType<net.createhotsprings.river.StreamChunk>> STREAM = TYPES.register("stream",
        () -> AttachmentType.builder(() -> new net.createhotsprings.river.StreamChunk(java.util.List.of(), new long[0]))
            .serialize(net.createhotsprings.river.StreamChunk.CODEC).sync(net.createhotsprings.river.StreamChunk.SYNC).build());

    /** Where the water of a hot river has run out of its bed ({@link StreamSpill}). */
    public static final Supplier<AttachmentType<SpillChunk>> SPILL = TYPES.register("spill",
        () -> AttachmentType.builder(SpillChunk::new)
            .serialize(SpillChunk.CODEC).sync(SpillChunk.SYNC).build());

    /** The time until which a player looks wet ({@link net.createhotsprings.bath.Wetness}), for all who see them. */
    public static final Supplier<AttachmentType<Long>> WET_UNTIL = TYPES.register("wet_until",
        () -> AttachmentType.builder(() -> 0L).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());

    private HSAttachments() { }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
