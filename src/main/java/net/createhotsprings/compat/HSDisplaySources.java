package net.createhotsprings.compat;

import java.util.function.Supplier;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Create's Display Link reads the bath spout and the wellhead (DESIGN.md 12). */
public final class HSDisplaySources {
    private static final DeferredRegister<DisplaySource> SOURCES = DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, CreateHotSprings.MOD_ID);

    public static final Supplier<DisplaySource> BATH = SOURCES.register("bath", () -> new HotSpringsDisplaySource(HotSpringsDisplaySource.Target.BATH));
    public static final Supplier<DisplaySource> WELLHEAD = SOURCES.register("wellhead",
        () -> new HotSpringsDisplaySource(HotSpringsDisplaySource.Target.WELLHEAD));

    private HSDisplaySources() { }

    public static void register(IEventBus bus) {
        SOURCES.register(bus);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            DisplaySource.BY_BLOCK.add(HSBlocks.BATH_SPOUT.get(), BATH.get());
            DisplaySource.BY_BLOCK.add(HSBlocks.SPRING_VENT.get(), BATH.get());
            DisplaySource.BY_BLOCK.add(HSBlocks.UPWARD_SPRING_VENT.get(), BATH.get());
            DisplaySource.BY_BLOCK.add(HSBlocks.HOT_SPRING_GRAVEL.get(), BATH.get());
            DisplaySource.BY_BLOCK.add(HSBlocks.WELLHEAD.get(), WELLHEAD.get());
        }));
    }
}
