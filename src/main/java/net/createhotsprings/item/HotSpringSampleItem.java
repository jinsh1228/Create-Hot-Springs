package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.Drinking;
import net.createhotsprings.registry.HSComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * A bottle of hot spring water (温泉入りの瓶) taken at a wellhead or a bath. It can be drunk (飲泉): see {@link Drinking}. Crafted with paper it
 * also becomes the spring's analysis sheet, and the bottle comes back.
 */
public class HotSpringSampleItem extends Item {
    public static final int DRINK_TICKS = 32;

    public HotSpringSampleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player.getItemInHand(hand).get(HSComponents.SPRING.get()) == null) {
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        }
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (!(entity instanceof Player player) || spring == null) {
            return stack;
        }
        if (!level.isClientSide) {
            Drinking.drink(player, spring, stack.get(HSComponents.TREATMENT.get()));
            player.getCooldowns().addCooldown(this, Drinking.COOLDOWN);
        }
        if (player instanceof ServerPlayer server) {
            server.awardStat(Stats.ITEM_USED.get(this));
        }
        return ItemUtils.createFilledResult(stack, player, new ItemStack(Items.GLASS_BOTTLE), false);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return DRINK_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring != null) {
            SpringTooltips.origin(spring, tooltip);
            var result = Drinking.result(spring, stack.get(HSComponents.TREATMENT.get()));
            tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".sample.drink", result.displayName()).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".sample.tooltip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
