package net.createhotsprings.pipe;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Frames the space above a flat flume, or around a Create pipe when Create is present. */
public class PipeFrameItem extends Item {
    public PipeFrameItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static BlockState lining(ItemStack stack, UseOnContext context) {
        if (!(stack.getItem() instanceof BlockItem item) || item.getBlock() instanceof EntityBlock) {
            return null;
        }
        var state = item.getBlock().getStateForPlacement(new BlockPlaceContext(context));
        var level = context.getLevel();
        var pos = context.getClickedPos();
        return state != null && !state.hasBlockEntity() && state.getFluidState().isEmpty() && state.canOcclude()
            && Block.isShapeFullBlock(state.getShape(level, pos)) && Block.isShapeFullBlock(state.getCollisionShape(level, pos)) ? state : null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        if (state.hasProperty(ChannelBlock.FRAMED) && level.getBlockEntity(pos) instanceof ChannelEntity channel) {
            if (state.getValue(ChannelBlock.FRAMED) || channel.covered() || channel.underFall()) {
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide) {
                level.setBlockAndUpdate(pos, state.setValue(ChannelBlock.FRAMED, true));
            }
        } else if (CreateHotSprings.hasCreate()) {
            var frame = EmbeddedPipes.framed(state);
            if (frame == null) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                EmbeddedPipeBlock.frame(level, pos, frame);
            }
        } else {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            context.getItemInHand().consume(1, context.getPlayer());
            level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item." + CreateHotSprings.MOD_ID + ".pipe_frame.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
