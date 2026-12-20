package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Treatment;
import net.createhotsprings.spring.SpringData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Data components on hot spring water stacks. Kombinat's temperature and pressure sit next to these. */
public final class HSComponents {
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CreateHotSprings.MOD_ID);

    public static final Supplier<DataComponentType<SpringData>> SPRING = COMPONENTS.registerComponentType("spring",
        builder -> builder.persistent(SpringData.CODEC).networkSynchronized(SpringData.STREAM_CODEC));

    /** On water drained from a bath: what was done to it and how clean it is. */
    public static final Supplier<DataComponentType<Treatment>> TREATMENT = COMPONENTS.registerComponentType("treatment",
        builder -> builder.persistent(Treatment.CODEC).networkSynchronized(Treatment.STREAM_CODEC));

    private HSComponents() { }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
