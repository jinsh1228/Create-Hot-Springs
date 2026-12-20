package net.createhotsprings;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.registry.HSItems;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Shared readout for the handheld meter and optional Create goggles. */
public interface Inspectable {
    boolean addToGoggleTooltip(List<Component> lines, boolean sneaking);

    static void inspect(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(HSItems.GEOTHERMAL_METER.get())
            || !(event.getLevel().getBlockEntity(event.getPos()) instanceof Inspectable subject)) {
            return;
        }
        var player = event.getEntity();
        if (event.getLevel().isClientSide) {
            var lines = new ArrayList<Component>();
            subject.addToGoggleTooltip(lines, player.isShiftKeyDown());
            for (var line : lines) {
                player.displayClientMessage(line, false);
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }
}
