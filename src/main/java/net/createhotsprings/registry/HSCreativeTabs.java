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
        .displayItems((parameters, output) -> {
            HSItems.registry().getEntries().forEach(item -> {
                if (material(item)) {
                    return;
                }
                boolean needsCreate = item == HSItems.BATH_FILTER
                    || HSItems.BATH_OUTLETS.containsValue(item) && item != HSItems.BATH_OUTLETS.get("rock_bath_outlet");
                if (!needsCreate || CreateHotSprings.hasCreate()) {
                    output.accept(item.get());
                }
            });
            if (CreateHotSprings.hasCreate()) {
                output.accept(net.createhotsprings.pipe.EmbeddedPipes.FRAME.get());
            }
        })
        .build());

    /** The furnishings and the Japanese materials have a tab of their own. */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MATERIALS = TABS.register("materials", () -> CreativeModeTab.builder()
        .title(Component.translatable("itemGroup." + CreateHotSprings.MOD_ID + ".materials"))
        .icon(() -> new net.minecraft.world.item.ItemStack(HSDecor.get("red_chochin")))
        .withTabsBefore(MAIN.getId())
        .displayItems((parameters, output) -> {
            HSDecor.all().values().forEach(output::accept);
            HSBlocks.NOREN.values().forEach(output::accept);
            HSBlocks.FURNISHINGS.values().forEach(output::accept);
        })
        .build());

    private static boolean material(DeferredHolder<net.minecraft.world.item.Item, ? extends net.minecraft.world.item.Item> item) {
        return item.get() instanceof net.minecraft.world.item.BlockItem block
            && (block.getBlock() instanceof net.createhotsprings.town.BathFurniture || block.getBlock() instanceof net.createhotsprings.town.NorenBlock
                || HSDecor.all().containsKey(item.getId().getPath()));
    }

    private HSCreativeTabs() { }

    public static void register(IEventBus bus) {
        TABS.register(bus);
    }
}
