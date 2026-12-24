package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's one creative tab. Its groups, and the banners over them, are {@link HSTabSections}. */
public final class HSCreativeTabs {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateHotSprings.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
        .title(Component.translatable("itemGroup." + CreateHotSprings.MOD_ID))
        .icon(() -> HSItems.WELLHEAD.get().getDefaultInstance())
        .displayItems((parameters, output) -> HSTabSections.ALL.forEach(section -> section.items().forEach(output::accept)))
        .build());

    private HSCreativeTabs() { }

    public static void register(IEventBus bus) {
        TABS.register(bus);
    }
}
