package net.createhotsprings.town;

import com.google.common.collect.ImmutableSet;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BantoTrades {
    private static final DeferredRegister<PoiType> POIS =
        DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, CreateHotSprings.MOD_ID);
    private static final DeferredRegister<VillagerProfession> PROFESSIONS =
        DeferredRegister.create(Registries.VILLAGER_PROFESSION, CreateHotSprings.MOD_ID);

    public static final ResourceKey<PoiType> BATH_COUNTER = ResourceKey.create(
        Registries.POINT_OF_INTEREST_TYPE, ResourceLocation.fromNamespaceAndPath(CreateHotSprings.MOD_ID, "bath_counter"));

    static {
        POIS.register("bath_counter", () -> new PoiType(
            ImmutableSet.copyOf(HSBlocks.FURNISHINGS.get(BathFurniture.Kind.BATH_COUNTER).get()
                .getStateDefinition().getPossibleStates()), 1, 1));
    }

    public static final DeferredHolder<VillagerProfession, VillagerProfession> BANTO =
        PROFESSIONS.register("banto", () -> new VillagerProfession("banto",
            poi -> poi.is(BATH_COUNTER), poi -> poi.is(BATH_COUNTER),
            ImmutableSet.of(), ImmutableSet.of(), SoundEvents.VILLAGER_WORK_BUTCHER));

    public static final ResourceKey<PoiType> YUMORI_BASKET = ResourceKey.create(
        Registries.POINT_OF_INTEREST_TYPE, ResourceLocation.fromNamespaceAndPath(CreateHotSprings.MOD_ID, "yumori_basket"));

    static {
        POIS.register("yumori_basket", () -> new PoiType(
            ImmutableSet.copyOf(HSBlocks.FURNISHINGS.get(BathFurniture.Kind.YUMORI_BASKET).get()
                .getStateDefinition().getPossibleStates()), 1, 1));
    }

    public static final DeferredHolder<VillagerProfession, VillagerProfession> YUMORI =
        PROFESSIONS.register("yumori", () -> new VillagerProfession("yumori",
            poi -> poi.is(YUMORI_BASKET), poi -> poi.is(YUMORI_BASKET),
            ImmutableSet.of(), ImmutableSet.of(), SoundEvents.VILLAGER_WORK_FISHERMAN));

    public static final ResourceKey<PoiType> SHOP_COUNTER = ResourceKey.create(
        Registries.POINT_OF_INTEREST_TYPE, ResourceLocation.fromNamespaceAndPath(CreateHotSprings.MOD_ID, "shop_counter"));

    static {
        POIS.register("shop_counter", () -> new PoiType(
            ImmutableSet.copyOf(HSBlocks.FURNISHINGS.get(BathFurniture.Kind.SHOP_COUNTER).get()
                .getStateDefinition().getPossibleStates()), 1, 1));
    }

    public static final DeferredHolder<VillagerProfession, VillagerProfession> SHOPKEEPER =
        PROFESSIONS.register("shopkeeper", () -> new VillagerProfession("shopkeeper",
            poi -> poi.is(SHOP_COUNTER), poi -> poi.is(SHOP_COUNTER),
            ImmutableSet.of(), ImmutableSet.of(), SoundEvents.VILLAGER_WORK_FARMER));

    private BantoTrades() {
    }

    public static void register(IEventBus bus) {
        POIS.register(bus);
        NeoForge.EVENT_BUS.addListener(Yumori::work);
        PROFESSIONS.register(bus);
        NeoForge.EVENT_BUS.addListener(BantoTrades::addTrades);
    }

    /**
     * Every banto sells Maiji フルーツ, Maiji コーヒー and cider from the start, those who have traded before too. A level takes two offers of its list at random, so
     * more in the first level's would leave some without milk; they are put on the shelf beside the milk when the shop is opened instead.
     */
    public static void stockDrinks(net.minecraft.world.entity.npc.Villager villager) {
        if (villager.getVillagerData().getProfession() != BANTO.get()) {
            return;
        }
        var offers = villager.getOffers();
        int beside = 0;
        for (var drink : java.util.List.of(HSItems.BOTTLED_MILK.get(), HSItems.MAIJI_FRUIT.get(), HSItems.MAIJI_COFFEE.get(),
                HSItems.YOTSUYA_CIDER.get())) {
            int shelf = -1;
            for (int index = 0; index < offers.size() && shelf < 0; index++) {
                if (offers.get(index).getResult().is(drink)) {
                    shelf = index;
                }
            }
            if (shelf < 0 && drink != HSItems.BOTTLED_MILK.get()) {
                shelf = beside;
                offers.add(shelf, new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD),
                    new ItemStack(drink), 16, 2, .05f));
            }
            beside = shelf + 1;
        }
    }

    private static void addTrades(VillagerTradesEvent event) {
        if (event.getType() == SHOPKEEPER.get()) {
            // The shopkeepers of the towns start with the offers of the first three levels, which tools/generate_town.py writes into the templates.
            var offers = event.getTrades();
            offers.get(1).add(new BasicItemListing(1, new ItemStack(HSItems.BOTTLED_MILK.get()), 16, 2, .05f));
            offers.get(1).add(new BasicItemListing(1, new ItemStack(HSItems.ONSEN_MANJU.get(), 3), 16, 2, .05f));
            offers.get(2).add(new BasicItemListing(1, new ItemStack(HSItems.STEAMED_EGG.get(), 3), 12, 5, .05f));
            offers.get(2).add(new BasicItemListing(new ItemStack(Items.WHEAT, 20), new ItemStack(Items.EMERALD), 16, 10, .05f));
            offers.get(3).add(new BasicItemListing(1, new ItemStack(HSItems.STEAMED_VEGETABLES.get(), 3), 12, 10, .05f));
            offers.get(3).add(new BasicItemListing(1, new ItemStack(HSItems.STEAMED_PUDDING.get()), 12, 10, .05f));
            offers.get(4).add(new BasicItemListing(new ItemStack(Items.EGG, 16), new ItemStack(Items.EMERALD), 16, 15, .05f));
            offers.get(4).add(new BasicItemListing(1, new ItemStack(HSItems.TOWEL.get(), 2), 12, 15, .05f));
            offers.get(5).add(new BasicItemListing(4, new ItemStack(HSItems.FOOD_STEAMER.get()), 6, 30, .05f));
            offers.get(5).add(new BasicItemListing(5, new ItemStack(HSItems.HERB_BAG.get(), 2), 6, 30, .05f));
            return;
        }
        if (event.getType() == YUMORI.get()) {
            var offers = event.getTrades();
            offers.get(1).add(new BasicItemListing(1, new ItemStack(HSItems.YUNOHANA_RAKE.get()), 8, 3, .05f));
            offers.get(1).add(new BasicItemListing(new ItemStack(HSItems.YUNOHANA.get(), 4),
                new ItemStack(Items.EMERALD), 12, 4, .05f));
            offers.get(2).add(new BasicItemListing(2, new ItemStack(HSItems.YUNOHANA_PASTE.get()), 8, 8, .05f));
            offers.get(3).add(new BasicItemListing(4, new ItemStack(HSItems.THERMOMETER.get()), 6, 15, .05f));
            offers.get(4).add(new BasicItemListing(6, new ItemStack(HSItems.GEOTHERMAL_METER.get()), 4, 20, .05f));
            offers.get(5).add(new BasicItemListing(10, new ItemStack(HSItems.SPRING_ANALYZER.get()), 3, 30, .05f));
            return;
        }
        if (event.getType() != BANTO.get()) {
            return;
        }

        var trades = event.getTrades();
        trades.get(1).add(new BasicItemListing(1, new ItemStack(HSItems.BOTTLED_MILK.get()), 16, 2, 0.05F));
        trades.get(1).add(new BasicItemListing(new ItemStack(Items.GLASS_BOTTLE, 12),
            new ItemStack(Items.EMERALD), 16, 2, 0.05F));
        trades.get(2).add(new BasicItemListing(1, new ItemStack(HSItems.ONSEN_EGG.get(), 3), 12, 5, 0.05F));
        trades.get(2).add(new BasicItemListing(new ItemStack(Items.PAPER, 24),
            new ItemStack(Items.EMERALD), 16, 10, 0.05F));
        trades.get(3).add(new BasicItemListing(3, new ItemStack(HSItems.HERB_BAG.get()), 12, 10, 0.05F));
        trades.get(3).add(new BasicItemListing(4, new ItemStack(HSItems.YUNOHANA.get(), 2), 12, 10, 0.05F));
        trades.get(4).add(new BasicItemListing(5, new ItemStack(HSItems.THERMOMETER.get()), 12, 15, 0.05F));
        trades.get(4).add(new BasicItemListing(5, new ItemStack(HSItems.NOTICE_BOARD.get()), 12, 15, 0.05F));
        trades.get(5).add(new BasicItemListing(12, new ItemStack(HSItems.SPRING_ANALYZER.get()), 3, 30, 0.05F));
        trades.get(5).add(new BasicItemListing(8, new ItemStack(HSItems.GEOTHERMAL_METER.get()), 3, 30, 0.05F));
    }
}
