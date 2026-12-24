package net.createhotsprings.mixin;

import java.util.Map;

import net.createhotsprings.client.SectionedMenu;
import net.createhotsprings.registry.HSTabSections;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps where the section banners stand in the creative grid's list, and how far it is scrolled. */
@Mixin(CreativeModeInventoryScreen.ItemPickerMenu.class)
public abstract class ItemPickerMenuMixin implements SectionedMenu {
    @Unique
    private Map<Integer, HSTabSections.Section> hotSprings$banners;
    @Unique
    private int hotSprings$firstRow;

    @Shadow
    protected abstract int getRowIndexForScroll(float scroll);

    @Inject(method = "scrollTo", at = @At("HEAD"))
    private void hotSprings$rememberRow(float scroll, CallbackInfo callback) {
        hotSprings$firstRow = getRowIndexForScroll(scroll);
    }

    @Override
    public Map<Integer, HSTabSections.Section> hotSprings$banners() {
        return hotSprings$banners == null ? Map.of() : hotSprings$banners;
    }

    @Override
    public void hotSprings$setBanners(Map<Integer, HSTabSections.Section> banners) {
        hotSprings$banners = banners;
    }

    @Override
    public int hotSprings$firstRow() {
        return hotSprings$firstRow;
    }
}
