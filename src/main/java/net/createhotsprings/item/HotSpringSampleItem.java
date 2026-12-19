package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A bottle of water taken at a wellhead. Crafted with paper it becomes the spring's analysis sheet, and the bottle comes back. */
public class HotSpringSampleItem extends Item {
    public HotSpringSampleItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring != null) {
            SpringTooltips.origin(spring, tooltip);
        }
        tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".sample.tooltip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
