package net.createhotsprings.mixin;

import net.createhotsprings.client.SectionBanners;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves the rows of the section banners whenever the creative screen fills its grid with a tab's items. */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {
    @Shadow
    private static CreativeModeTab selectedTab;

    @Inject(method = "selectTab", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$ItemPickerMenu;scrollTo(F)V"))
    private void hotSprings$arrangeSelected(CreativeModeTab tab, CallbackInfo callback) {
        SectionBanners.arrange(((CreativeModeInventoryScreen) (Object) this).getMenu(), selectedTab);
    }

    /** The tabs were rebuilt. Before the scroll position is worked out from the length of the list. */
    @Inject(method = "refreshCurrentTabContents", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$ItemPickerMenu;getScrollForRowIndex(I)F"))
    private void hotSprings$arrangeRefreshed(CallbackInfo callback) {
        SectionBanners.arrange(((CreativeModeInventoryScreen) (Object) this).getMenu(), selectedTab);
    }
}
