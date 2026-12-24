package net.createhotsprings.client;

import java.util.Map;

import net.createhotsprings.registry.HSCreativeTabs;
import net.createhotsprings.registry.HSTabSections;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;

/**
 * The banners of the creative tab: {@link #arrange} leaves an empty row for each in the list of the grid (the creative screen mixins call it
 * whenever the list is filled anew), and {@link #render} draws them over those rows.
 */
public final class SectionBanners {
    /** The grid, in the screen's picture. */
    private static final int LEFT = 8;
    private static final int TOP = 17;
    private static final int WIDTH = 162;
    private static final int HEIGHT = 18;
    private static final int ROWS = 5;
    private static final int TEXT = 0xFFF8EFD8;

    private SectionBanners() {
    }

    public static void arrange(CreativeModeInventoryScreen.ItemPickerMenu menu, CreativeModeTab tab) {
        var sectioned = (SectionedMenu) menu;
        if (tab != HSCreativeTabs.MAIN.get()) {
            sectioned.hotSprings$setBanners(Map.of());
            return;
        }
        var layout = HSTabSections.arrange(menu.items);
        menu.items.clear();
        menu.items.addAll(layout.items());
        sectioned.hotSprings$setBanners(layout.banners());
    }

    /** After the slots, so that no highlight shows on a banner, and before the item on the cursor. */
    public static void render(ContainerScreenEvent.Render.Foreground event) {
        if (!(event.getContainerScreen() instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        var menu = (SectionedMenu) screen.getMenu();
        var graphics = event.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        for (var banner : menu.hotSprings$banners().entrySet()) {
            int row = banner.getKey() - menu.hotSprings$firstRow();
            if (row >= 0 && row < ROWS) {
                HSTabSections.Section section = banner.getValue();
                int y = TOP + HEIGHT * row;
                graphics.blitSprite(section.banner(), LEFT, y, WIDTH, HEIGHT);
                graphics.drawCenteredString(font, section.title(), LEFT + WIDTH / 2, y + 6, TEXT);
            }
        }
    }
}
