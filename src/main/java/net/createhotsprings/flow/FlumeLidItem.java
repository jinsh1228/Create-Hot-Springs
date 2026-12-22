package net.createhotsprings.flow;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

public final class FlumeLidItem extends Item {
    public FlumeLidItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof ChannelEntity channel)
            || !channel.getBlockState().hasProperty(FlumePorts.FRONT)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && channel.underFall()) {
            if (context.getPlayer() != null) {
                context.getPlayer().displayClientMessage(Component.translatable("japanese_hot_springs.flume_lid.under_fall"), true);
            }
        } else if (!level.isClientSide && channel.setCovered(true)) {
            context.getItemInHand().consume(1, context.getPlayer());
            level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, .65f, .86f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
