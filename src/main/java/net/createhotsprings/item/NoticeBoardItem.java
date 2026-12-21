package net.createhotsprings.item;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class NoticeBoardItem extends BlockItem {
    public NoticeBoardItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        if (stack.has(HSComponents.SPRING.get()) && stack.has(HSComponents.TEMPERATURE_K.get())) {
            boolean large = stack.getOrDefault(HSComponents.LARGE_REPORT.get(), false);
            boolean portrait = stack.getOrDefault(HSComponents.PORTRAIT_REPORT.get(), false);
            String name = portrait ? (large ? "large_portrait" : "portrait") : (large ? "large_report" : "report");
            return Component.translatable(CreateHotSprings.MOD_ID + ".notice_board." + name);
        }
        return super.getName(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !stack.has(HSComponents.SPRING.get()) || !stack.has(HSComponents.TEMPERATURE_K.get())) {
            return super.use(level, player, hand);
        }
        if (!level.isClientSide) {
            if (stack.getOrDefault(HSComponents.PORTRAIT_REPORT.get(), false)) {
                stack.remove(HSComponents.PORTRAIT_REPORT.get());
            } else {
                stack.set(HSComponents.PORTRAIT_REPORT.get(), true);
            }
            player.displayClientMessage(stack.getHoverName(), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
