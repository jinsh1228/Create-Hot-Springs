package net.createhotsprings.sauna;

import java.util.List;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.HitResult;

/** The ladle for löyly (ひしゃく). It is filled from any water or from a cauldron and wets the stones of a sauna stove a little at a time. */
public class SaunaLadleItem extends ItemNameBlockItem {
    /** Pours in a full ladle. */
    public static final int CAPACITY = 4;

    public SaunaLadleItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** A ladle holding {@code ladles} pours. */
    public static ItemStack holding(int ladles) {
        var stack = new ItemStack(HSItems.SAUNA_LADLE.get());
        set(stack, ladles);
        return stack;
    }

    public static int ladles(ItemStack stack) {
        return stack.getOrDefault(HSComponents.LADLES.get(), 0);
    }

    /** One pour less, or none when it is already empty. */
    public static void pour(ItemStack stack) {
        set(stack, Math.max(0, ladles(stack) - 1));
    }

    private static void set(ItemStack stack, int ladles) {
        if (ladles == 0) {
            stack.remove(HSComponents.LADLES.get());
        } else {
            stack.set(HSComponents.LADLES.get(), ladles);
        }
    }

    private static void fill(Level level, Player player, ItemStack stack) {
        set(stack, CAPACITY);
        level.playSound(null, player.blockPosition(), HSSounds.LADLE_SCOOP.get(), SoundSource.PLAYERS, 1, 1);
    }

    /** A cauldron gives one of its three levels. Held at water the ladle is dipped into it; anywhere else it is set down. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        var player = context.getPlayer();
        if (player == null || !state.is(Blocks.WATER_CAULDRON) || ladles(context.getItemInHand()) == CAPACITY) {
            var look = player == null ? null : getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
            return look != null && look.getType() == HitResult.Type.BLOCK && level.getFluidState(look.getBlockPos()).is(FluidTags.WATER)
                ? InteractionResult.PASS : super.useOn(context);
        }
        if (!level.isClientSide) {
            LayeredCauldronBlock.lowerFillLevel(state, level, pos);
            fill(level, context.getPlayer(), context.getItemInHand());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (ladles(stack) == CAPACITY || hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)
            || !level.mayInteract(player, hit.getBlockPos())) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            fill(level, player, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return ladles(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * ladles(stack) / CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x5AA6E0;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("japanese_hot_springs.sauna.ladle", ladles(stack), CAPACITY).withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
