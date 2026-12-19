package net.createhotsprings.registry;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.item.AnalysisSheetItem;
import net.createhotsprings.item.GeothermalMeterItem;
import net.createhotsprings.item.HotSpringSampleItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateHotSprings.MOD_ID);

    public static final DeferredItem<BlockItem> WELLHEAD = ITEMS.registerSimpleBlockItem(HSBlocks.WELLHEAD);
    public static final DeferredItem<BlockItem> BATH_SPOUT = ITEMS.registerSimpleBlockItem(HSBlocks.BATH_SPOUT);
    public static final DeferredItem<BlockItem> BATH_DRAIN = ITEMS.registerSimpleBlockItem(HSBlocks.BATH_DRAIN);
    public static final DeferredItem<GeothermalMeterItem> GEOTHERMAL_METER = ITEMS.registerItem("geothermal_meter", GeothermalMeterItem::new,
        new Item.Properties().stacksTo(1));
    public static final DeferredItem<HotSpringSampleItem> HOT_SPRING_SAMPLE = ITEMS.registerItem("hot_spring_sample", HotSpringSampleItem::new,
        new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE));
    public static final DeferredItem<AnalysisSheetItem> ANALYSIS_SHEET = ITEMS.registerItem("analysis_sheet", AnalysisSheetItem::new,
        new Item.Properties().stacksTo(16));

    private HSItems() { }

    static DeferredRegister.Items registry() {
        return ITEMS;
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
