package net.createhotsprings.item;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class NoticeBoardItem extends BlockItem {
    private final boolean sized;

    public NoticeBoardItem(Block block, Properties properties) {
        this(block, properties, false);
    }

    /** {@code sized}: a report board, whose size the item fixes; it cannot be hung before it has a reading. */
    public NoticeBoardItem(Block block, Properties properties, boolean sized) {
        super(block, properties);
        this.sized = sized;
    }

    public boolean sized() {
        return sized;
    }

    @Override
    public String getDescriptionId() {
        return sized ? net.minecraft.Util.makeDescriptionId("item", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(this))
            : super.getDescriptionId();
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
}
