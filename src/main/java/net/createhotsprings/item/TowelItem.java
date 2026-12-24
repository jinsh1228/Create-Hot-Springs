package net.createhotsprings.item;

import net.createhotsprings.bath.Chill;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** The towel: wipes a wet body dry, and is wet itself afterwards until it has dried in the sun or by a fire. Either can be set down on a block. In a sauna a dry
 * one fans the steam.
 * Either is worn on top of the head, out of the water. */
public class TowelItem extends ItemNameBlockItem implements Equipable {
    private final boolean wet;

    public TowelItem(Block block, Properties properties, boolean wet) {
        super(block, properties);
        this.wet = wet;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_LEATHER;
    }

    /** A wet body wipes before the towel is set down; sneaking sets it down all the same. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (!wet && player != null && !player.isShiftKeyDown() && net.createhotsprings.sauna.Sauna.inside(player)) {
            return InteractionResult.PASS;
        }
        if (!wet && player != null && !player.isShiftKeyDown() && player.hasEffect(net.createhotsprings.registry.HSMobEffects.WET)) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (wet) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("japanese_hot_springs.towel.damp", 100 * Chill.damp(stack) / Chill.DRY_TICKS), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!player.hasEffect(net.createhotsprings.registry.HSMobEffects.WET)) {
            if (net.createhotsprings.sauna.Sauna.inside(player)) {
                if (!level.isClientSide) {
                    net.createhotsprings.sauna.Sauna.fan(player, hand);
                }
                return InteractionResultHolder.consume(stack);
            }
            if (player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
                player.setItemSlot(EquipmentSlot.HEAD, stack.copyWithCount(1));
                stack.consume(1, player);
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("japanese_hot_springs.towel.not_wet"), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        Chill.wipe(player);
        net.createhotsprings.registry.HSAdvancements.grant(player, "towel");
        level.playSound(null, player.blockPosition(), HSSounds.TOWEL_WIPE.get(), SoundSource.PLAYERS, 1, 1);
        player.displayClientMessage(Component.translatable("japanese_hot_springs.towel.wiped"), true);
        var used = Chill.wetTowel();
        stack.shrink(1);
        if (stack.isEmpty()) {
            return InteractionResultHolder.consume(used);
        }
        if (!player.getInventory().add(used)) {
            player.drop(used, false);
        }
        return InteractionResultHolder.consume(stack);
    }
}
