package net.createhotsprings.flow;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

public final class FlumeWrenchItem extends Item {
    public FlumeWrenchItem(Properties properties) {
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
        if (!level.isClientSide) {
            var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());
            String result = channel.toggleConnection(FlumePorts.selected(hit, channel.getBlockState()));
            if (context.getPlayer() != null) {
                context.getPlayer().displayClientMessage(Component.translatable("japanese_hot_springs.flow.port." + result), true);
            }
            if (!result.equals("end_only")) {
                level.playSound(null, pos, result.equals("reconnected") ? SoundEvents.WOODEN_TRAPDOOR_OPEN
                    : SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, .65f, .86f);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
