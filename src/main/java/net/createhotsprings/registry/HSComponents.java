package net.createhotsprings.registry;

import java.util.function.Supplier;
import net.minecraft.world.item.DyeColor;

import com.mojang.serialization.Codec;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Treatment;
import net.createhotsprings.spring.SpringData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Data components on water stacks. */
public final class HSComponents {
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CreateHotSprings.MOD_ID);

    public static final Supplier<DataComponentType<SpringData>> SPRING = COMPONENTS.registerComponentType("spring",
        builder -> builder.persistent(SpringData.CODEC).networkSynchronized(SpringData.STREAM_CODEC));

    /** The current water temperature in kelvin. */
    public static final Supplier<DataComponentType<Double>> TEMPERATURE_K = COMPONENTS.registerComponentType("temperature_k",
        builder -> builder.persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE));

    /** On water drained from a bath: what was done to it and how clean it is. */
    public static final Supplier<DataComponentType<Treatment>> TREATMENT = COMPONENTS.registerComponentType("treatment",
        builder -> builder.persistent(Treatment.CODEC).networkSynchronized(Treatment.STREAM_CODEC));

    public static final Supplier<DataComponentType<String>> BACKGROUND = COMPONENTS.registerComponentType("board_background",
        builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    public static final Supplier<DataComponentType<Boolean>> LARGE_REPORT = COMPONENTS.registerComponentType("large_report",
        builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final Supplier<DataComponentType<Boolean>> PORTRAIT_REPORT = COMPONENTS.registerComponentType("portrait_report",
        builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final Supplier<DataComponentType<DyeColor>> REPORT_INK = COMPONENTS.registerComponentType("report_ink",
        builder -> builder.persistent(DyeColor.CODEC).networkSynchronized(DyeColor.STREAM_CODEC));

    /** Pours of water left in a sauna ladle. */
    public static final Supplier<DataComponentType<Integer>> LADLES = COMPONENTS.registerComponentType("ladles",
        builder -> builder.persistent(Codec.intRange(0, net.createhotsprings.sauna.SaunaLadleItem.CAPACITY)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** The water in a bath pail: hot (湯) or not; an empty pail has none. */
    public static final Supplier<DataComponentType<Boolean>> YUOKE_HOT = COMPONENTS.registerComponentType("yuoke_hot",
        builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    private HSComponents() { }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
