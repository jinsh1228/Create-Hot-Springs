package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Bathing;
import net.createhotsprings.effect.OdorExposure;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** A bather's soak in progress. It is not saved: leaving the game ends a soak without its effects. */
public final class HSAttachments {
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, CreateHotSprings.MOD_ID);

    public static final Supplier<AttachmentType<Bathing.State>> BATHING = TYPES.register("bathing",
        () -> AttachmentType.builder(() -> new Bathing.State()).build());

    public static final Supplier<AttachmentType<net.createhotsprings.sauna.Sauna.State>> SAUNA = TYPES.register("sauna",
        () -> AttachmentType.builder(net.createhotsprings.sauna.Sauna.State::new).build());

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

    /** The hot river water a chunk was generated with (temperature and analysis by stretch). Clients need it for the colour. */
    public static final Supplier<AttachmentType<net.createhotsprings.river.StreamChunk>> STREAM = TYPES.register("stream",
        () -> AttachmentType.builder(() -> new net.createhotsprings.river.StreamChunk(java.util.List.of(), new long[0]))
            .serialize(net.createhotsprings.river.StreamChunk.CODEC).sync(net.createhotsprings.river.StreamChunk.SYNC).build());

    /** The time until which a player looks wet ({@link net.createhotsprings.bath.Wetness}), for all who see them. */
    public static final Supplier<AttachmentType<Long>> WET_UNTIL = TYPES.register("wet_until",
        () -> AttachmentType.builder(() -> 0L).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG).build());

    private HSAttachments() { }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
