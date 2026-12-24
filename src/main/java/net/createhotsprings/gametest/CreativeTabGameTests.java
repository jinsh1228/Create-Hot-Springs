package net.createhotsprings.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSTabSections;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The groups of the creative tab and the rows left for their banners. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class CreativeTabGameTests {
    @GameTest(template = "empty")
    public static void everyItemStandsInExactlyOneSection(GameTestHelper h) {
        var found = new HashMap<Item, String>();
        for (var section : HSTabSections.ALL) {
            h.assertTrue(!section.items().isEmpty(), "Section " + section.name() + " is empty");
            for (var entry : section.items()) {
                var before = found.put(entry.asItem(), section.name());
                h.assertTrue(before == null, entry.asItem() + " is in both " + before + " and " + section.name());
                h.assertTrue(entry.asItem() != Items.AIR, "Section " + section.name() + " lists a block that has no item");
            }
        }
        boolean create = CreateHotSprings.hasCreate();
        for (var item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(CreateHotSprings.MOD_ID)) {
                continue;
            }
            // Without Create, what only its pipes feed is left out of the tab.
            boolean needsCreate = item == HSItems.BATH_FILTER.get()
                || id.getPath().endsWith("bath_outlet") && !id.getPath().equals("rock_bath_outlet");
            h.assertTrue(found.containsKey(item) == (create || !needsCreate), id + " is wrongly listed or missing from the creative tab");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void everySectionStartsBelowItsBanner(GameTestHelper h) {
        var items = new ArrayList<ItemStack>();
        for (var section : HSTabSections.ALL) {
            section.items().forEach(entry -> items.add(entry.asItem().getDefaultInstance()));
        }
        // Another mod's item, put in the middle of the first section, stays under the same banner.
        items.add(1, new ItemStack(Items.STICK));
        var layout = HSTabSections.arrange(items);
        h.assertTrue(List.copyOf(layout.banners().values()).equals(HSTabSections.ALL), "A banner for every section, in order");
        layout.banners().forEach((row, section) -> {
            for (int i = 0; i < 9; i++) {
                h.assertTrue(layout.items().get(row * 9 + i).isEmpty(), "The banner of " + section.name() + " has an item under it");
            }
            var first = layout.items().get((row + 1) * 9);
            h.assertTrue(HSTabSections.of(first.getItem()) == section, section.name() + " does not start below its banner");
        });
        var laidOut = layout.items().stream().filter(stack -> !stack.isEmpty()).toList();
        h.assertTrue(laidOut.equals(items), "The layout changes the items or their order");
        h.succeed();
    }
}
