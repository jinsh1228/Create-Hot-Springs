package net.createhotsprings.item;
import net.createhotsprings.worldgen.HydrothermalVentBlock;

import java.util.ArrayList;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.spring.SpringClassification;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Handheld thermometer or chemical analyzer. Both use the same server-side water picking. */
public final class SpringMeterItem extends Item {
    private static final String KEY = CreateHotSprings.MOD_ID + ".meter.";
    private final boolean analyze;

    public SpringMeterItem(Properties properties, boolean analyze) {
        super(properties);
        this.analyze = analyze;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        read(level, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Handle block clicks before the clicked device can change state. */
    public static void inspect(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getItemStack().getItem() instanceof SpringMeterItem meter)) {
            return;
        }
        var state = event.getLevel().getBlockState(event.getPos());
        if (!meter.analyze && state.getBlock() instanceof HydrothermalVentBlock) {
            if (!event.getLevel().isClientSide) {
                var message = HydrothermalVentBlock.open(event.getLevel(), event.getPos().above())
                    ? Component.translatable("japanese_hot_springs.vent.temperature", HydrothermalVentBlock.celsius(state))
                    : Component.translatable("japanese_hot_springs.vent.inactive");
                event.getEntity().displayClientMessage(message, true);
            }
        } else {
            meter.read(event.getLevel(), event.getEntity());
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    private void read(Level level, Player player) {
        if (!(level instanceof ServerLevel server) || player.getCooldowns().isOnCooldown(this)) {
            return;
        }
        player.getCooldowns().addCooldown(this, 20);
        var reading = SpringWaterReading.find(server, player);
        if (reading.isEmpty()) {
            player.displayClientMessage(Component.translatable(KEY + "no_water"), true);
            return;
        }
        var water = reading.get();
        var temperature = Component.translatable(KEY + "temperature", SpringTooltips.format(water.kelvin() - 273.15));
        if (!analyze) {
            player.displayClientMessage(temperature, true);
            return;
        }
        var board = player.getOffhandItem();
        if ((board.is(HSItems.NOTICE_BOARD.get()) || board.getItem() instanceof NoticeBoardItem sized && sized.sized()) && !board.has(HSComponents.SPRING.get()) && !board.has(HSComponents.TEMPERATURE_K.get())) {
            var report = board.copyWithCount(1);
            report.set(HSComponents.SPRING.get(), water.spring());
            report.set(HSComponents.TEMPERATURE_K.get(), water.kelvin());
            player.setItemInHand(InteractionHand.OFF_HAND, ItemUtils.createFilledResult(board, player, report));
            player.displayClientMessage(Component.translatable(KEY + "report_printed"), true);
            return;
        }
        var lines = new ArrayList<Component>();
        // Keep the summary visible even when the composition exceeds the chat height.
        SpringTooltips.components(water.spring(), lines);
        SpringTooltips.summary(water.spring(), lines, true);
        lines.add(temperature);
        // The river thins a pool's water, often past the standards a spring is named by: what rises into it is told as well.
        water.source().ifPresent(source -> lines.add(Component.translatable(KEY + "source", SpringClassification.of(source).fullName(),
            SpringTooltips.format(source.sourceKelvin() - 273.15)).withStyle(ChatFormatting.AQUA)));
        for (var line : lines) {
            player.displayClientMessage(line, false);
        }
    }
}
