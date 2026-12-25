package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.CloudyMineral;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Yunohana (湯の花): the sulfur that sulfur water leaves on the boards of a flume. Stirred into a bath it dissolves as a bath additive (入浴剤),
 * which the bath then posts (DESIGN.md 12, 14), and turns the water milky.
 */
public class YunohanaItem extends CloudyMineralItem {
    /** mg of sulfur one yunohana adds to the bath water: in a full 3×3 one-deep bath, about the 2 mg/kg of a sulfur spring. */
    public static final double SULFUR_PER_ITEM = 20;

    public YunohanaItem(Properties properties) {
        super(CloudyMineral.SULFUR, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".yunohana.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
