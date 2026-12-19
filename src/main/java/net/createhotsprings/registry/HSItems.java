package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateHotSprings.MOD_ID);

    public static final DeferredItem<BlockItem> WELLHEAD = ITEMS.registerSimpleBlockItem(HSBlocks.WELLHEAD);

    private HSItems() { }

    static DeferredRegister.Items registry() {
        return ITEMS;
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
