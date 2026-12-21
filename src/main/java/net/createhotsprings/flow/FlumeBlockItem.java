package net.createhotsprings.flow;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Extends a trough from its clicked outlet, accounting for the ramp's elevated inlet. */
public final class FlumeBlockItem extends BlockItem {
    public FlumeBlockItem(ChannelBlock block, Properties properties) {
        super(block, properties);
    }

    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        if (context.replacingClickedOnBlock()) {
            return context;
        }
        var side = context.getClickedFace();
        var sourcePos = context.getClickedPos().relative(side.getOpposite());
        var level = context.getLevel();
        var source = level.getBlockState(sourcePos);
        if (!(source.getBlock() instanceof ChannelBlock)) {
            return context;
        }

        var front = source.getValue(ChannelBlock.FACING);
        if (!side.getAxis().isHorizontal()
            || (ChannelBlock.isSlope(source) || source.getBlock() instanceof ChannelBlock.Gate) && side != front) {
            return null;
        }

        var state = getBlock().defaultBlockState().setValue(ChannelBlock.FACING, side);
        if (side == front.getOpposite()) {
            // A level trough may also be extended at its upstream end.
            if (ChannelBlock.isSlope(state)) {
                return null;
            }
            state = state.setValue(ChannelBlock.FACING, front);
        }
        int outlet = ChannelBlock.outletOffset(source);
        if (state.hasProperty(ChannelBlock.UPPER)) {
            state = state.setValue(ChannelBlock.UPPER, outlet == 0);
        }
        int difference = outlet - ChannelBlock.inletOffset(state);
        if (difference > 0 || difference % 2 != 0) {
            return null;
        }

        var target = sourcePos.relative(side).offset(0, difference / 2, 0);
        if (difference < 0 && !level.getBlockState(target.above()).isAir()) {
            return null;
        }
        var attachment = new Attachment(context, target, side, state);
        return attachment.replacingClickedOnBlock() && attachment.canPlace() ? attachment : null;
    }

    static final class Attachment extends BlockPlaceContext {
        private final BlockState state;

        Attachment(BlockPlaceContext context, BlockPos target, Direction side, BlockState state) {
            super(context.getLevel(), context.getPlayer(), context.getHand(), context.getItemInHand(),
                new BlockHitResult(Vec3.atCenterOf(target), side, target, false));
            this.state = state;
        }

        BlockState state() {
            return state;
        }
    }
}
