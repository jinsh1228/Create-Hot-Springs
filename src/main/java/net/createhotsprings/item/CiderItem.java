package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.compat.ColdSweat;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 四ツ矢サイダー: sparkling spring water with sugar. After a bath it refreshes as nothing else. */
public final class CiderItem extends BottledDrinkItem {
    /** Ticks it keeps Cold Sweat's heat off, and ticks of 爽快 after a bath. */
    public static final int COOL_TICKS = 5 * 60 * 20;
    public static final int INVIGORATED_TICKS = 5 * 60 * 20;

    public CiderItem(Properties properties) {
        super(properties);
    }

    @Override
    protected void drink(ItemStack stack, Player player) {
        ColdSweat.drinkCold(player, COOL_TICKS);
        if (player.hasEffect(HSMobEffects.AFTERGLOW)) {
            player.addEffect(new MobEffectInstance(HSMobEffects.INVIGORATED, INVIGORATED_TICKS));
            HSAdvancements.grant(player, HSAdvancements.CIDER);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".yotsuya_cider.tooltip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
