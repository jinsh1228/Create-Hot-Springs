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

    private HSAttachments() { }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
