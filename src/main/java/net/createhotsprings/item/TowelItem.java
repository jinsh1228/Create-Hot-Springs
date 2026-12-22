package net.createhotsprings.item;

import net.createhotsprings.bath.Chill;
import net.createhotsprings.registry.HSItems;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The towel: wipes a wet body dry, and is wet itself afterwards until it has dried in the sun or by a fire. */
public class TowelItem extends Item {
    private final boolean wet;

    public TowelItem(Properties properties, boolean wet) {
        super(properties);
        this.wet = wet;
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
        level.playSound(null, player.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1, 1.1f);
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
