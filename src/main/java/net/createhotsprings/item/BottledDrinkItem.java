package net.createhotsprings.item;

import net.minecraft.advancements.CriteriaTriggers;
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
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** A drink in a glass bottle, which is left when it is drunk. */
public abstract class BottledDrinkItem extends Item {
    protected BottledDrinkItem(Properties properties) {
        super(properties);
    }

    /** What the drink does to the one who has just drunk it. Only the server asks. */
    protected abstract void drink(ItemStack stack, Player player);

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 32;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return stack;
        }
        if (!level.isClientSide) {
            if (player instanceof ServerPlayer server) {
                CriteriaTriggers.CONSUME_ITEM.trigger(server, stack);
            }
            player.awardStat(Stats.ITEM_USED.get(this));
            drink(stack, player);
        }
        if (player.getAbilities().instabuild) {
            return stack;
        }
        return ItemUtils.createFilledResult(stack, player, new ItemStack(Items.GLASS_BOTTLE), false);
    }
}
