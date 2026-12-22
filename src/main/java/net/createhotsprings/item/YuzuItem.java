package net.createhotsprings.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class YuzuItem extends Item {
    public YuzuItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var fruit = player.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            var hit = SpringWaterReading.bath(server, player);
            if (hit.isEmpty()) {
                return InteractionResultHolder.pass(fruit);
            }
            var surface = hit.get();
            if (!surface.bath().floatYuzu(surface.point())) {
                player.displayClientMessage(Component.translatable("japanese_hot_springs.yuzu.temperature"), true);
                return InteractionResultHolder.fail(fruit);
            }
            fruit.consume(1, player);
            var p = surface.point();
            server.playSound(null, p.x, p.y, p.z, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.BLOCKS, .25f, 1.45f);
            player.displayClientMessage(Component.translatable("japanese_hot_springs.yuzu.count", surface.bath().yuzu().size()), true);
        }
        // Wait for release instead of placing another fruit every four ticks.
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(fruit);
    }
}
