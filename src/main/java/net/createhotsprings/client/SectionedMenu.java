package net.createhotsprings.client;

import java.util.Map;

import net.createhotsprings.registry.HSTabSections;

/** What {@code ItemPickerMenuMixin} adds to the creative screen's menu, for {@link SectionBanners}. */
public interface SectionedMenu {
    /** The section whose banner stands in each row of the whole list that has one. */
    Map<Integer, HSTabSections.Section> hotSprings$banners();

    void hotSprings$setBanners(Map<Integer, HSTabSections.Section> banners);

    /** The row of the whole list that is at the top of the grid. */
    int hotSprings$firstRow();
}
