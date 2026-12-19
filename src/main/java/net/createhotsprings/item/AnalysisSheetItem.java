package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A hot spring analysis sheet: the spring type and the table of what the water holds. Used on the spring's wellhead, it is posted there. */
public class AnalysisSheetItem extends Item {
    public AnalysisSheetItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring == null) {
            tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".analysis.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        SpringTooltips.analysis(spring, tooltip);
        tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".analysis.post").withStyle(ChatFormatting.DARK_GRAY));
    }
}
