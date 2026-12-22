package net.createhotsprings.pipe;

import java.util.List;

import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pipes.GlassFluidPipeBlock;
import net.createhotsprings.CreateHotSprings;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** The frame that goes over a Create pipe (配管の埋め込み枠). Used on a copper or glass pipe it turns it into an {@link EmbeddedPipeBlock}. */
public class PipeFrameItem extends Item {
    public PipeFrameItem(Properties properties) {
        super(properties);
    }

    /** The framed pipe that joins the same sides as a bare one, or null for anything else. */
    @Nullable
    static BlockState framed(BlockState pipe) {
        var frame = EmbeddedPipes.BLOCK.get().defaultBlockState();
        if (pipe.getBlock() instanceof FluidPipeBlock) {
            return EncasedPipeBlock.transferSixWayProperties(pipe, frame);
        }
        if (pipe.getBlock() instanceof GlassFluidPipeBlock) {
            for (var side : Direction.values()) {
                frame = frame.setValue(EncasedPipeBlock.FACING_TO_PROPERTY_MAP.get(side), side.getAxis() == pipe.getValue(GlassFluidPipeBlock.AXIS));
            }
            return frame;
        }
        return null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var frame = framed(level.getBlockState(pos));
        if (frame == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            EmbeddedPipeBlock.frame(level, pos, frame);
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
