package net.createhotsprings.well;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The wellhead: stands on top of the column of Create pipes that reaches bedrock, and lets the spring's water out of its sides to a pump.
 */
public class WellheadBlock extends BaseEntityBlock {
    private static final String KEY = CreateHotSprings.MOD_ID + ".wellhead.";
    public static final MapCodec<WellheadBlock> CODEC = simpleCodec(WellheadBlock::new);
    /** A round casing between two flanges, with a flanged port on each side where a pump's pipe meets it. */
    private static final VoxelShape SHAPE = Shapes.or(box(1, 0, 1, 15, 2, 15), box(4, 2, 4, 12, 16, 12), box(2, 12, 2, 14, 14, 14),
        box(4, 3, 0, 12, 11, 16), box(0, 3, 4, 16, 11, 12));

    public WellheadBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return HSBlockEntities.WELLHEAD.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, HSBlockEntities.WELLHEAD.get(), (tickLevel, pos, tickState, wellhead) -> wellhead.serverTick());
    }

    /** A glass bottle takes a sample of the spring; the spring's analysis sheet is posted, so the goggles name the spring type. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        boolean bottle = stack.is(Items.GLASS_BOTTLE);
        boolean sheet = stack.is(HSItems.ANALYSIS_SHEET.get());
        if (!bottle && !sheet || !(level.getBlockEntity(pos) instanceof WellheadBlockEntity wellhead)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        var source = wellhead.flowingSource();
        if (source.isEmpty()) {
            player.displayClientMessage(Component.translatable(KEY + "no_water"), true);
            return ItemInteractionResult.CONSUME;
        }
        var spring = source.get().data();
        if (bottle) {
            var sample = new ItemStack(HSItems.HOT_SPRING_SAMPLE.get());
            sample.set(HSComponents.SPRING.get(), spring);
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, sample));
            level.playSound(null, pos, HSSounds.SAMPLE_BOTTLE.get(), SoundSource.BLOCKS, 1.0f, 1.0f);
            return ItemInteractionResult.CONSUME;
        }
        if (!spring.equals(stack.get(HSComponents.SPRING.get()))) {
            player.displayClientMessage(Component.translatable(KEY + "other_spring"), true);
            return ItemInteractionResult.CONSUME;
        }
        wellhead.setAnalyzed(true);
        player.displayClientMessage(Component.translatable(KEY + "posted"), true);
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 1.0f);
        return ItemInteractionResult.CONSUME;
    }

    /** A pipe below changing its connections reaches the wellhead as a shape update, not a neighbour update. */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.DOWN && level.getBlockEntity(pos) instanceof WellheadBlockEntity wellhead) {
            wellhead.requestCheck();
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos, boolean moving) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, moving);
        if (neighborPos.equals(pos.below()) && level.getBlockEntity(pos) instanceof WellheadBlockEntity wellhead) {
            wellhead.requestCheck();
        }
    }
}
