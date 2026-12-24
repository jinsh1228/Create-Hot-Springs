package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.spring.SpringClassification;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Water of a cold mineral spring, still ice-cold in its bottle. It remembers its spring as a sample does, so it can be analyzed too. */
public final class MineralWaterItem extends BottledDrinkItem {
    /** Ticks of 清涼. */
    public static final int COOL_TICKS = 2 * 60 * 20;

    public MineralWaterItem(Properties properties) {
        super(properties);
    }

    @Override
    protected void drink(ItemStack stack, Player player) {
        player.addEffect(new MobEffectInstance(HSMobEffects.REFRESHED, COOL_TICKS));
        HSAdvancements.grant(player, HSAdvancements.MINERAL_WATER);
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring != null) {
            HSAdvancements.grant(player, HSAdvancements.DRINK);
            for (var type : SpringClassification.of(spring).types()) {
                HSAdvancements.grant(player, HSAdvancements.ALL_DRUNK, "drink_" + type.id());
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring != null) {
            SpringTooltips.origin(spring, tooltip);
        }
        tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".mineral_water.tooltip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
