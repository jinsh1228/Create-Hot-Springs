package net.createhotsprings.item;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class NoticeBoardItem extends BlockItem {
    public NoticeBoardItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        if (stack.has(HSComponents.SPRING.get()) && stack.has(HSComponents.TEMPERATURE_K.get())) {
            return Component.translatable(CreateHotSprings.MOD_ID + (stack.getOrDefault(HSComponents.LARGE_REPORT.get(), false)
                ? ".notice_board.large_report" : ".notice_board.report"));
        }
        return super.getName(stack);
    }
}
