package net.createhotsprings.item;

import java.util.List;

import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A hot spring analysis sheet: the spring type and the table of what the water holds. A Spring Analyzer writes one for the water it reads. Used on
 * the spring's wellhead or spout, or on a board, it is posted there.
 */
public class AnalysisSheetItem extends Item {
    public AnalysisSheetItem(Properties properties) {
        super(properties);
    }

    /** The sheet that records {@code reading}: the water's composition and how warm it was. */
    public static ItemStack of(SpringWaterReading reading) {
        var sheet = new ItemStack(HSItems.ANALYSIS_SHEET.get());
        sheet.set(HSComponents.SPRING.get(), reading.spring());
        sheet.set(HSComponents.TEMPERATURE_K.get(), reading.kelvin());
        return sheet;
    }

    /** What {@code stack} records, if it is a written sheet. A sheet crafted from a bottle names no water temperature, so the source's stands in. */
    public static Optional<SpringWaterReading> reading(ItemStack stack) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (!stack.is(HSItems.ANALYSIS_SHEET.get()) || spring == null) {
            return Optional.empty();
        }
        return Optional.of(new SpringWaterReading(stack.getOrDefault(HSComponents.TEMPERATURE_K.get(), (double) spring.sourceKelvin()), spring));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring == null) {
            tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".analysis.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        SpringTooltips.analysis(spring, tooltip);
        var kelvin = stack.get(HSComponents.TEMPERATURE_K.get());
        if (kelvin != null) {
            tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".analysis.measured", SpringTooltips.format(kelvin - 273.15)));
        }
        tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".analysis.post").withStyle(ChatFormatting.DARK_GRAY));
    }
}
