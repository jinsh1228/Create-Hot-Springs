package net.createhotsprings.registry;

import java.util.EnumMap;
import java.util.Map;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.FlumeWood;
import net.createhotsprings.flow.FlumeBlockItem;
import net.createhotsprings.item.AnalysisSheetItem;
import net.createhotsprings.item.NoticeBoardItem;
import net.createhotsprings.item.GeothermalMeterItem;
import net.createhotsprings.item.HotSpringBucketItem;
import net.createhotsprings.item.HotSpringSampleItem;
import net.createhotsprings.bath.CloudyMineral;
import net.createhotsprings.item.CloudyMineralItem;
import net.createhotsprings.item.YunohanaItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateHotSprings.MOD_ID);
    static {
        HSBlocks.NOREN.values().forEach(block -> ITEMS.registerSimpleBlockItem(block));
        HSBlocks.FURNISHINGS.values().forEach(block -> ITEMS.registerSimpleBlockItem(block));
        HSDecor.all().forEach((name, block) -> {
            if (name.equals("futon")) {
                ITEMS.register(name, () -> new net.minecraft.world.item.BedItem(block.get(), new Item.Properties().stacksTo(1)));
            } else if (block.getId().getPath().endsWith("_door") || name.endsWith("fusuma")) {
                ITEMS.register(name, () -> new net.minecraft.world.item.DoubleHighBlockItem(block.get(), new Item.Properties()));
            } else {
                ITEMS.registerSimpleBlockItem(block);
            }
        });
    }

    public static final DeferredItem<BlockItem> WELLHEAD = ITEMS.registerSimpleBlockItem(HSBlocks.WELLHEAD);
    public static final DeferredItem<BlockItem> WELL_HANDLE = ITEMS.registerSimpleBlockItem(HSBlocks.WELL_HANDLE);
    public static final DeferredItem<BlockItem> BATH_SPOUT = ITEMS.registerSimpleBlockItem(HSBlocks.BATH_SPOUT);
    public static final DeferredItem<BlockItem> HOT_SPRING_GRAVEL = ITEMS.registerSimpleBlockItem(HSBlocks.HOT_SPRING_GRAVEL);
    public static final DeferredItem<BlockItem> SPRING_VENT = ITEMS.registerSimpleBlockItem(HSBlocks.SPRING_VENT);
    public static final DeferredItem<BlockItem> UPWARD_SPRING_VENT = ITEMS.registerSimpleBlockItem(HSBlocks.UPWARD_SPRING_VENT);
    public static final DeferredItem<BlockItem> SMALL_SPRING_VENT = ITEMS.registerSimpleBlockItem(HSBlocks.SMALL_SPRING_VENT);
    public static final DeferredItem<BlockItem> COLD_SPRING = ITEMS.registerSimpleBlockItem(HSBlocks.COLD_SPRING);
    public static final DeferredItem<BlockItem> SHOWER = ITEMS.registerSimpleBlockItem(HSBlocks.SHOWER);
    public static final DeferredItem<BlockItem> GEYSER = ITEMS.registerSimpleBlockItem(HSBlocks.GEYSER);
    public static final DeferredItem<BlockItem> SILICA_ROCK = ITEMS.registerSimpleBlockItem(HSBlocks.SILICA_ROCK);
    public static final DeferredItem<BlockItem> RUSTY_ROCK = ITEMS.registerSimpleBlockItem(HSBlocks.RUSTY_ROCK);
    public static final DeferredItem<BlockItem> ALTERED_CLAY = ITEMS.registerSimpleBlockItem(HSBlocks.ALTERED_CLAY);
    public static final DeferredItem<BlockItem> FUMAROLE_ASH = ITEMS.registerSimpleBlockItem(HSBlocks.FUMAROLE_ASH);
    public static final DeferredItem<BlockItem> HYDROTHERMAL_VENT = ITEMS.registerSimpleBlockItem(HSBlocks.HYDROTHERMAL_VENT);
    /** The crust blocks and the clusters of every kind of yunohana. */
    public static final java.util.Map<CloudyMineral, DeferredItem<BlockItem>> YUNOHANA_BLOCKS = new java.util.EnumMap<>(CloudyMineral.class);
    public static final java.util.Map<CloudyMineral, DeferredItem<BlockItem>> YUNOHANA_CLUSTERS = new java.util.EnumMap<>(CloudyMineral.class);
    static {
        HSBlocks.YUNOHANA_BLOCKS.forEach((mineral, block) -> YUNOHANA_BLOCKS.put(mineral, ITEMS.registerSimpleBlockItem(block)));
        HSBlocks.YUNOHANA_CLUSTERS.forEach((mineral, block) -> YUNOHANA_CLUSTERS.put(mineral, ITEMS.registerSimpleBlockItem(block)));
    }
    public static final DeferredItem<BlockItem> YUNOHANA_BLOCK = YUNOHANA_BLOCKS.get(CloudyMineral.SULFUR);
    public static final DeferredItem<BlockItem> YUNOHANA_CLUSTER = YUNOHANA_CLUSTERS.get(CloudyMineral.SULFUR);
    public static final DeferredItem<BlockItem> SULFUR_CRYSTAL = ITEMS.registerSimpleBlockItem(HSBlocks.SULFUR_CRYSTAL);
    public static final DeferredItem<BlockItem> DRIPPING_SINTER = ITEMS.registerSimpleBlockItem(HSBlocks.DRIPPING_SINTER);
    public static final DeferredItem<BlockItem> STEAM_VENT = ITEMS.registerSimpleBlockItem(HSBlocks.STEAM_VENT);
    public static final DeferredItem<BlockItem> REST_CHAIR = ITEMS.registerSimpleBlockItem(HSBlocks.REST_CHAIR);
    public static final DeferredItem<BlockItem> SAUNA_STOVE = ITEMS.registerSimpleBlockItem(HSBlocks.SAUNA_STOVE);
    public static final DeferredItem<BlockItem> SAUNA_BENCH = ITEMS.registerSimpleBlockItem(HSBlocks.SAUNA_BENCH);
    public static final DeferredItem<net.createhotsprings.sauna.SaunaLadleItem> SAUNA_LADLE =
        ITEMS.registerItem("sauna_ladle", properties -> new net.createhotsprings.sauna.SaunaLadleItem(HSBlocks.SAUNA_LADLE.get(), properties),
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<net.createhotsprings.item.YuokeItem> YUOKE = ITEMS.registerItem("yuoke",
        properties -> new net.createhotsprings.item.YuokeItem(HSBlocks.YUOKE.get(), properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> SAUNA_THERMOMETER = ITEMS.registerSimpleBlockItem(HSBlocks.SAUNA_THERMOMETER);
    public static final DeferredItem<BlockItem> VENTILATION_FAN = ITEMS.registerSimpleBlockItem(HSBlocks.VENTILATION_FAN);
    public static final DeferredItem<BlockItem> VIBRA = ITEMS.registerSimpleBlockItem(HSBlocks.VIBRA);
    public static final DeferredItem<BlockItem> JET_NOZZLE = ITEMS.registerSimpleBlockItem(HSBlocks.JET_NOZZLE);
    public static final DeferredItem<BlockItem> BATH_ELECTRODE = ITEMS.registerSimpleBlockItem(HSBlocks.BATH_ELECTRODE);
    static {
        HSBlocks.SITTING_BATHS.forEach((name, block) -> ITEMS.registerSimpleBlockItem(name, block));
    }
    public static final DeferredItem<BlockItem> STONE_BATH = ITEMS.registerSimpleBlockItem(HSBlocks.STONE_BATH);
    public static final DeferredItem<net.createhotsprings.spa.YumomiBoardItem> YUMOMI_BOARD =
        ITEMS.registerItem("yumomi_board", net.createhotsprings.spa.YumomiBoardItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> YUMOMI_RACK = ITEMS.registerSimpleBlockItem(HSBlocks.YUMOMI_RACK);
    public static final DeferredItem<BlockItem> BATH_DRAIN = ITEMS.registerSimpleBlockItem(HSBlocks.BATH_DRAIN);
    public static final Map<FlumeWood, DeferredItem<BlockItem>> SHOWER_SPOUTS = new EnumMap<>(FlumeWood.class);
    static {
        for (var wood : FlumeWood.values()) {
            SHOWER_SPOUTS.put(wood, ITEMS.registerSimpleBlockItem(wood.blockName("shower_spout"), HSBlocks.SHOWER_SPOUTS.get(wood)));
        }
    }
    /** Every bath outlet item, edge and corner, by registry name. */
    public static final Map<String, DeferredItem<BlockItem>> BATH_OUTLETS = new java.util.LinkedHashMap<>();
    static {
        HSBlocks.OUTLET_BLOCKS.forEach((name, block) -> BATH_OUTLETS.put(name, ITEMS.registerSimpleBlockItem(name, block)));
    }
    public static final DeferredItem<BlockItem> BATH_FILTER = ITEMS.registerSimpleBlockItem(HSBlocks.BATH_FILTER);
    public static final DeferredItem<BlockItem> BATH_COVER = ITEMS.registerSimpleBlockItem(HSBlocks.BATH_COVER);
    public static final DeferredItem<BlockItem> NOTICE_BOARD = ITEMS.register("notice_board",
        () -> new NoticeBoardItem(HSBlocks.NOTICE_BOARD.get(), new Item.Properties()));
    /** Report boards (温泉成分掲示表): the size is fixed by the item, from the recipe. They show the table of the analysis sheet used on them. */
    public static final DeferredItem<BlockItem> REPORT_BOARD = ITEMS.register("report_board",
        () -> new NoticeBoardItem(HSBlocks.NOTICE_BOARD.get(), new Item.Properties(), true));
    public static final DeferredItem<BlockItem> LARGE_REPORT_BOARD = ITEMS.register("large_report_board",
        () -> new NoticeBoardItem(HSBlocks.NOTICE_BOARD.get(), new Item.Properties()
            .component(net.createhotsprings.registry.HSComponents.LARGE_REPORT.get(), true), true));
    public static final DeferredItem<BlockItem> PORTRAIT_REPORT_BOARD = ITEMS.register("portrait_report_board",
        () -> new NoticeBoardItem(HSBlocks.NOTICE_BOARD.get(), new Item.Properties()
            .component(net.createhotsprings.registry.HSComponents.PORTRAIT_REPORT.get(), true), true));
    public static final DeferredItem<BlockItem> LARGE_PORTRAIT_REPORT_BOARD = ITEMS.register("large_portrait_report_board",
        () -> new NoticeBoardItem(HSBlocks.NOTICE_BOARD.get(), new Item.Properties()
            .component(net.createhotsprings.registry.HSComponents.LARGE_REPORT.get(), true)
            .component(net.createhotsprings.registry.HSComponents.PORTRAIT_REPORT.get(), true), true));
    public static final DeferredItem<GeothermalMeterItem> GEOTHERMAL_METER = ITEMS.registerItem("geothermal_meter", GeothermalMeterItem::new,
        new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> THERMOMETER = ITEMS.register("thermometer",
        () -> new net.createhotsprings.item.SpringMeterItem(new Item.Properties().stacksTo(1), false));
    public static final DeferredItem<Item> SPRING_ANALYZER = ITEMS.register("spring_analyzer",
        () -> new net.createhotsprings.item.SpringMeterItem(new Item.Properties().stacksTo(1), true));
    public static final DeferredItem<HotSpringSampleItem> HOT_SPRING_SAMPLE = ITEMS.registerItem("hot_spring_sample", HotSpringSampleItem::new,
        new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE));
    public static final DeferredItem<HotSpringBucketItem> HOT_SPRING_WATER_BUCKET = ITEMS.registerItem("hot_spring_water_bucket", HotSpringBucketItem::new,
        new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET));
    public static final DeferredItem<AnalysisSheetItem> ANALYSIS_SHEET = ITEMS.registerItem("analysis_sheet", AnalysisSheetItem::new,
        new Item.Properties().stacksTo(16));

    public static final DeferredItem<BlockItem> HERB_BAG = ITEMS.registerSimpleBlockItem(HSBlocks.HERB_BAG);
    public static final DeferredItem<net.createhotsprings.item.YunohanaPasteItem> YUNOHANA_PASTE =
        ITEMS.registerItem("yunohana_paste", net.createhotsprings.item.YunohanaPasteItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<net.createhotsprings.item.BottledMilkItem> BOTTLED_MILK =
        ITEMS.registerItem("bottled_milk", net.createhotsprings.item.BottledMilkItem::new, new Item.Properties().stacksTo(16));
    /** Water of a cold mineral spring in a bottle, and the cider made of it with sugar. */
    public static final DeferredItem<net.createhotsprings.item.BottledMilkItem> MAIJI_FRUIT =
        ITEMS.registerItem("maiji_fruit", net.createhotsprings.item.BottledMilkItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<net.createhotsprings.item.BottledMilkItem> MAIJI_COFFEE =
        ITEMS.registerItem("maiji_coffee", net.createhotsprings.item.BottledMilkItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<net.createhotsprings.item.MineralWaterItem> MINERAL_WATER =
        ITEMS.registerItem("mineral_water", net.createhotsprings.item.MineralWaterItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<net.createhotsprings.item.CiderItem> YOTSUYA_CIDER =
        ITEMS.registerItem("yotsuya_cider", net.createhotsprings.item.CiderItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<net.createhotsprings.item.TowelItem> TOWEL =
        ITEMS.registerItem("towel", properties -> new net.createhotsprings.item.TowelItem(HSBlocks.TOWEL.get(), properties, false), new Item.Properties().stacksTo(16));
    public static final DeferredItem<net.createhotsprings.item.TowelItem> WET_TOWEL =
        ITEMS.registerItem("wet_towel", properties -> new net.createhotsprings.item.TowelItem(HSBlocks.WET_TOWEL.get(), properties, true), new Item.Properties().stacksTo(1));
    /** The yukata of every pattern, by the name of the item. */
    public static final Map<String, DeferredItem<net.createhotsprings.item.ClothingItem>> YUKATA = new java.util.LinkedHashMap<>();
    static {
        for (var name : net.createhotsprings.item.ClothingItem.YUKATA) {
            YUKATA.put(name, ITEMS.registerItem(name, properties -> new net.createhotsprings.item.ClothingItem(name,
                net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, properties),
                new Item.Properties().stacksTo(1)));
        }
    }
    public static final DeferredItem<net.createhotsprings.item.ClothingItem> GETA = ITEMS.registerItem("geta",
        properties -> new net.createhotsprings.item.ClothingItem("geta", net.minecraft.world.item.ArmorItem.Type.BOOTS, properties),
        new Item.Properties().stacksTo(1));
    public static final DeferredItem<net.createhotsprings.item.YuzuItem> YUZU = ITEMS.registerItem("yuzu", net.createhotsprings.item.YuzuItem::new, new Item.Properties());
    public static final DeferredItem<YunohanaItem> YUNOHANA = ITEMS.registerItem("yunohana", YunohanaItem::new, new Item.Properties());
    /** The other kinds of yunohana, which cloud the springs they belong to and change nothing else. */
    public static final DeferredItem<CloudyMineralItem> IRON_YUNOHANA = cloudy("iron_yunohana", CloudyMineral.IRON);
    public static final DeferredItem<CloudyMineralItem> LIME_YUNOHANA = cloudy("lime_yunohana", CloudyMineral.LIME);
    public static final DeferredItem<CloudyMineralItem> ALUM_YUNOHANA = cloudy("alum_yunohana", CloudyMineral.ALUM);
    public static final DeferredItem<CloudyMineralItem> SILICA_YUNOHANA = cloudy("silica_yunohana", CloudyMineral.SILICA);

    public static CloudyMineralItem yunohana(CloudyMineral mineral) {
        return (switch (mineral) {
            case SULFUR -> YUNOHANA;
            case IRON -> IRON_YUNOHANA;
            case LIME -> LIME_YUNOHANA;
            case ALUM -> ALUM_YUNOHANA;
            case SILICA -> SILICA_YUNOHANA;
        }).get();
    }

    private static DeferredItem<CloudyMineralItem> cloudy(String name, CloudyMineral mineral) {
        return ITEMS.registerItem(name, properties -> new CloudyMineralItem(mineral, properties), new Item.Properties());
    }
    /** An egg whose yolk set in 65 to 70 °C water while the white stayed soft. */
    public static final DeferredItem<Item> ONSEN_EGG = ITEMS.registerSimpleItem("onsen_egg",
        new Item.Properties().food(new FoodProperties.Builder().nutrition(4).saturationModifier(0.6f).build()));
    public static final DeferredItem<Item> BOILED_EGG = ITEMS.registerSimpleItem("boiled_egg",
        new Item.Properties().food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.6f).build()));

    public static final DeferredItem<BlockItem> FOOD_STEAMER = ITEMS.registerSimpleBlockItem(HSBlocks.FOOD_STEAMER);
    /** Buns with a sweet filling, and what the steam makes of them and of other food (docs/steaming.md). */
    public static final DeferredItem<Item> MANJU_DOUGH = ITEMS.registerSimpleItem("manju_dough", new Item.Properties());
    public static final DeferredItem<Item> ONSEN_MANJU = ITEMS.registerSimpleItem("onsen_manju", food(5, .6f));
    public static final DeferredItem<Item> STEAMED_EGG = ITEMS.registerSimpleItem("steamed_egg", food(5, .7f));
    public static final DeferredItem<Item> STEAMED_VEGETABLES = ITEMS.registerSimpleItem("steamed_vegetables", food(6, .7f));
    /** Both custards stand in a glass bottle, which is left when the pudding is eaten. */
    public static final DeferredItem<Item> CUSTARD_MIX = ITEMS.registerSimpleItem("custard_mix",
        new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE));
    public static final DeferredItem<Item> STEAMED_PUDDING = ITEMS.registerSimpleItem("steamed_pudding", new Item.Properties().stacksTo(16)
        .food(new FoodProperties.Builder().nutrition(7).saturationModifier(.7f).usingConvertsTo(Items.GLASS_BOTTLE).build()));

    private static Item.Properties food(int nutrition, float saturation) {
        return new Item.Properties().food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build());
    }

    public static final DeferredItem<Item> FLUME_PADDLE = ITEMS.registerSimpleItem("flume_paddle", new Item.Properties().stacksTo(1));
    public static final DeferredItem<net.createhotsprings.flow.FlumeWrenchItem> FLUME_WRENCH = ITEMS.register("flume_wrench",
        () -> new net.createhotsprings.flow.FlumeWrenchItem(new Item.Properties().stacksTo(1)));
    /** The rake that gathers the yunohana off the boards of a flume (128 uses). */
    public static final DeferredItem<Item> YUNOHANA_RAKE = ITEMS.registerSimpleItem("yunohana_rake", new Item.Properties().durability(128));
    /** Scrapes the mineral crust off flumes, outlets and baths (256 uses, a stage each). */
    public static final DeferredItem<net.createhotsprings.item.MineralScraperItem> MINERAL_SCRAPER = ITEMS.registerItem("mineral_scraper",
        net.createhotsprings.item.MineralScraperItem::new, new Item.Properties().durability(256));
    public static final DeferredItem<net.createhotsprings.pipe.PipeFrameItem> PIPE_FRAME = ITEMS.registerItem("pipe_frame",
        net.createhotsprings.pipe.PipeFrameItem::new);
    public static final DeferredItem<net.createhotsprings.flow.FlumeLidItem> FLUME_LID = ITEMS.register("flume_lid",
        () -> new net.createhotsprings.flow.FlumeLidItem(new Item.Properties()));
    public static final DeferredItem<BlockItem> FLUME_SUPPORT = ITEMS.registerSimpleBlockItem(HSBlocks.FLUME_SUPPORT);
    /** The items of the flumes of every wood, by wood; the spruce ones are {@code flume}, {@code sloped_flume} and {@code half_sloped_flume}. */
    public static final Map<FlumeWood, DeferredItem<BlockItem>> FLUMES = new EnumMap<>(FlumeWood.class);
    public static final Map<FlumeWood, DeferredItem<BlockItem>> SLOPED_FLUMES = new EnumMap<>(FlumeWood.class);
    public static final Map<FlumeWood, DeferredItem<BlockItem>> HALF_SLOPED_FLUMES = new EnumMap<>(FlumeWood.class);

    static {
        for (var wood : FlumeWood.values()) {
            FLUMES.put(wood, ITEMS.register(wood.blockName("flume"),
                () -> new FlumeBlockItem(HSBlocks.FLUMES.get(wood).get(), new Item.Properties())));
            SLOPED_FLUMES.put(wood, ITEMS.register(wood.blockName("sloped_flume"),
                () -> new FlumeBlockItem(HSBlocks.SLOPED_FLUMES.get(wood).get(), new Item.Properties())));
            HALF_SLOPED_FLUMES.put(wood, ITEMS.register(wood.blockName("half_sloped_flume"),
                () -> new FlumeBlockItem(HSBlocks.HALF_SLOPED_FLUMES.get(wood).get(), new Item.Properties())));
        }
    }

    public static final DeferredItem<BlockItem> FLUME = FLUMES.get(FlumeWood.SPRUCE);
    public static final DeferredItem<BlockItem> SLOPED_FLUME = SLOPED_FLUMES.get(FlumeWood.SPRUCE);
    public static final DeferredItem<BlockItem> HALF_SLOPED_FLUME = HALF_SLOPED_FLUMES.get(FlumeWood.SPRUCE);
    public static final DeferredItem<BlockItem> SLUICE_GATE = ITEMS.registerSimpleBlockItem(HSBlocks.SLUICE_GATE);

    private HSItems() { }

    static DeferredRegister.Items registry() {
        return ITEMS;
    }

    public static void register(IEventBus bus) {
        // As the block: the heads of the artesian wells of worlds saved before 0.6.182.
        ITEMS.addAlias(CreateHotSprings.id("artesian_well"), ResourceLocation.withDefaultNamespace("mossy_cobblestone"));
        ITEMS.addAlias(CreateHotSprings.id("yumori_basket"), CreateHotSprings.id("dressing_basket"));
        ITEMS.register(bus);
    }
}
