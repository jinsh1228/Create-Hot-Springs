package net.createhotsprings.registry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * The groups of the creative tab. Each is shown under a banner of its own, a row of the grid wide. Every item of the mod belongs to exactly
 * one of them ({@code CreativeTabGameTests}). The banners' pictures come from {@code art/creative_banners/generate.py}.
 */
public final class HSTabSections {
    /** The columns of the creative grid. */
    private static final int COLUMNS = 9;

    public record Section(String name, Consumer<List<ItemLike>> contents) {
        public Component title() {
            return Component.translatable("creativeSection." + CreateHotSprings.MOD_ID + "." + name);
        }

        /** A GUI sprite of 162 by 18 pixels. */
        public ResourceLocation banner() {
            return CreateHotSprings.id("creative_section/" + name);
        }

        public List<ItemLike> items() {
            var items = new ArrayList<ItemLike>();
            contents.accept(items);
            return items;
        }
    }

    /** The items of a tab laid out in the grid, and the section whose banner stands in each row that has one. */
    public record Layout(List<ItemStack> items, Map<Integer, Section> banners) { }

    public static final List<Section> ALL = List.of(
        new Section("springs", HSTabSections::springs),
        new Section("flumes", HSTabSections::flumes),
        new Section("baths", HSTabSections::baths),
        new Section("sauna", HSTabSections::sauna),
        new Section("treats", HSTabSections::treats),
        new Section("landscape", HSTabSections::landscape),
        new Section("timber", out -> out.addAll(Timber.all())),
        new Section("materials", HSTabSections::materials),
        new Section("furnishings", HSTabSections::furnishings));

    private static Map<Item, Section> byItem;

    private static void springs(List<ItemLike> out) {
        out.addAll(List.of(HSItems.WELLHEAD, HSItems.WELL_HANDLE, HSItems.GEOTHERMAL_METER, HSItems.THERMOMETER,
            HSItems.SPRING_ANALYZER, HSItems.HOT_SPRING_SAMPLE, HSItems.HOT_SPRING_WATER_BUCKET, HSItems.ANALYSIS_SHEET, HSItems.NOTICE_BOARD, HSItems.REPORT_BOARD,
            HSItems.LARGE_REPORT_BOARD, HSItems.PORTRAIT_REPORT_BOARD, HSItems.LARGE_PORTRAIT_REPORT_BOARD));
    }

    private static void flumes(List<ItemLike> out) {
        out.addAll(HSItems.FLUMES.values());
        out.addAll(HSItems.SLOPED_FLUMES.values());
        out.addAll(HSItems.HALF_SLOPED_FLUMES.values());
        out.addAll(HSItems.SHOWER_SPOUTS.values());
        out.addAll(List.of(HSItems.FLUME_SUPPORT, HSItems.FLUME_LID, HSItems.SLUICE_GATE, HSItems.FLUME_PADDLE, HSItems.FLUME_WRENCH,
            HSItems.YUNOHANA_RAKE, HSItems.MINERAL_SCRAPER));
        if (CreateHotSprings.hasCreate()) {
            out.add(net.createhotsprings.pipe.EmbeddedPipes.FRAME);
        }
    }

    /** The outlets that only a Create pipe feeds, and the filter, are left out without Create. */
    private static void baths(List<ItemLike> out) {
        boolean create = CreateHotSprings.hasCreate();
        out.add(HSItems.BATH_SPOUT);
        HSItems.BATH_OUTLETS.forEach((name, item) -> {
            if (create || !HSBlocks.OUTLET_BLOCKS.get(name).get().kind().needsCreate()) {
                out.add(item);
            }
        });
        out.add(HSItems.BATH_DRAIN);
        if (create) {
            out.add(HSItems.BATH_FILTER);
        }
        out.addAll(List.of(HSItems.BATH_COVER, HSItems.SHOWER, HSItems.YUOKE, HSItems.TOWEL, HSItems.WET_TOWEL));
        out.addAll(HSItems.YUKATA.values());
        out.addAll(List.of(HSItems.GETA, HSItems.VENTILATION_FAN, HSItems.VIBRA, HSItems.JET_NOZZLE, HSItems.BATH_ELECTRODE));
        HSBlocks.SITTING_BATHS.values().forEach(out::add);
        out.addAll(List.of(HSItems.STONE_BATH, HSItems.YUMOMI_BOARD, HSItems.YUMOMI_RACK));
    }

    private static void sauna(List<ItemLike> out) {
        out.addAll(List.of(HSItems.SAUNA_STOVE, HSItems.SAUNA_BENCH, HSItems.SAUNA_LADLE, HSItems.SAUNA_THERMOMETER, HSItems.REST_CHAIR));
    }

    private static void treats(List<ItemLike> out) {
        out.addAll(List.of(HSItems.YUNOHANA, HSItems.IRON_YUNOHANA, HSItems.LIME_YUNOHANA, HSItems.ALUM_YUNOHANA,
            HSItems.SILICA_YUNOHANA, HSItems.YUNOHANA_PASTE, HSItems.HERB_BAG, HSItems.YUZU, HSItems.FOOD_STEAMER,
            HSItems.MANJU_DOUGH, HSItems.ONSEN_MANJU, HSItems.ONSEN_EGG, HSItems.BOILED_EGG, HSItems.STEAMED_EGG,
            HSItems.STEAMED_VEGETABLES, HSItems.CUSTARD_MIX, HSItems.STEAMED_PUDDING, HSItems.BOTTLED_MILK, HSItems.MAIJI_FRUIT,
            HSItems.MAIJI_COFFEE, HSItems.MINERAL_WATER, HSItems.YOTSUYA_CIDER));
    }

    private static void landscape(List<ItemLike> out) {
        out.addAll(List.of(HSItems.SPRING_VENT, HSItems.UPWARD_SPRING_VENT, HSItems.SMALL_SPRING_VENT, HSItems.COLD_SPRING,
            HSItems.HOT_SPRING_GRAVEL, HSItems.GEYSER, HSItems.STEAM_VENT, HSItems.HYDROTHERMAL_VENT, HSItems.SILICA_ROCK, HSItems.RUSTY_ROCK, HSItems.ALTERED_CLAY, HSItems.FUMAROLE_ASH,
            HSItems.SULFUR_CRYSTAL, HSItems.DRIPPING_SINTER));
        out.addAll(HSItems.YUNOHANA_BLOCKS.values());
        out.addAll(HSItems.YUNOHANA_CLUSTERS.values());
    }

    private static void materials(List<ItemLike> out) {
        decor(out, HSDecor.Group.DOORS, HSDecor.Group.TATAMI, HSDecor.Group.ROOF, HSDecor.Group.WALLS, HSDecor.Group.TILES,
            HSDecor.Group.STONE);
    }

    private static void furnishings(List<ItemLike> out) {
        decor(out, HSDecor.Group.LAMPS, HSDecor.Group.ROOM, HSDecor.Group.WASHROOM, HSDecor.Group.SIGNS);
        HSBlocks.FURNISHINGS.values().forEach(out::add);
        HSBlocks.NOREN.values().forEach(out::add);
    }

    private static void decor(List<ItemLike> out, HSDecor.Group... groups) {
        for (var group : groups) {
            HSDecor.of(group).forEach(name -> out.add(HSDecor.get(name)));
        }
    }

    /** The section of an item, or null for one that is not the mod's. Only to be asked once the items are registered. */
    public static Section of(Item item) {
        if (byItem == null) {
            var map = new HashMap<Item, Section>();
            for (var section : ALL) {
                section.items().forEach(entry -> map.put(entry.asItem(), section));
            }
            byItem = map;
        }
        return byItem.get(item);
    }

    /**
     * Lays the items out under their banners: a section starts on a row of its own, below an empty one for its banner. Items that another mod
     * has put in the tab stay where they are, under the banner before them.
     */
    public static Layout arrange(List<ItemStack> items) {
        var laidOut = new ArrayList<ItemStack>();
        var banners = new LinkedHashMap<Integer, Section>();
        for (var stack : items) {
            var section = of(stack.getItem());
            if (section != null && !banners.containsValue(section)) {
                while (laidOut.size() % COLUMNS != 0) {
                    laidOut.add(ItemStack.EMPTY);
                }
                banners.put(laidOut.size() / COLUMNS, section);
                for (int i = 0; i < COLUMNS; i++) {
                    laidOut.add(ItemStack.EMPTY);
                }
            }
            laidOut.add(stack);
        }
        return new Layout(laidOut, banners);
    }

    private HSTabSections() { }
}
