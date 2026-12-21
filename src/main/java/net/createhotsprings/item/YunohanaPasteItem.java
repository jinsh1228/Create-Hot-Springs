package net.createhotsprings.item;

import net.createhotsprings.effect.Hygiene;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class YunohanaPasteItem extends Item {
    public YunohanaPasteItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            player.addEffect(new MobEffectInstance(HSMobEffects.BEAUTY, Hygiene.DURATION));
            stack.consume(1, player);
            player.getCooldowns().addCooldown(this, 20);
            level.playSound(null, player.blockPosition(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, .6f, 1.25f);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
