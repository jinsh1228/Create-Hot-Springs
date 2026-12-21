package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSCreativeTabs {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateHotSprings.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
        .title(Component.translatable("itemGroup." + CreateHotSprings.MOD_ID))
        .icon(() -> HSItems.WELLHEAD.get().getDefaultInstance())
        .displayItems((parameters, output) -> HSItems.registry().getEntries().forEach(item -> {
            if ((item != HSItems.BATH_FILTER && !HSItems.BATH_OUTLETS.containsValue(item)) || CreateHotSprings.hasCreate()) {
                output.accept(item.get());
            }
        }))
        .build());

    private HSCreativeTabs() { }

    public static void register(IEventBus bus) {
        TABS.register(bus);
    }
}
