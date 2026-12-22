package net.createhotsprings.spa;

import net.createhotsprings.StateShapes;
import com.mojang.serialization.MapCodec;
import net.createhotsprings.registry.HSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A stand by the wall that up to three yumomi boards lean in. {@code FACING} is the way it looks into the room. */
public class YumomiRackBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<YumomiRackBlock> CODEC = simpleCodec(YumomiRackBlock::new);
    public static final int MAX = 3;
    public static final IntegerProperty BOARDS = IntegerProperty.create("boards", 0, MAX);

    public YumomiRackBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BOARDS, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BOARDS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    private final StateShapes shapes = new StateShapes(YumomiRackBlock::outline);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.of(state);
    }

    private static VoxelShape outline(BlockState state) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> box(0, 0, 0, 16, 16, 5);
            case EAST -> box(0, 0, 0, 5, 16, 16);
            case WEST -> box(11, 0, 0, 16, 16, 16);
            default -> box(0, 0, 11, 16, 16, 16);
        };
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(HSItems.YUMOMI_BOARD.get()) || state.getValue(BOARDS) == MAX) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (!level.isClientSide) {
            stack.consume(1, player);
            level.setBlock(pos, state.setValue(BOARDS, state.getValue(BOARDS) + 1), UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, .7f, 1.1f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        int boards = state.getValue(BOARDS);
        if (boards == 0 || !player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(BOARDS, boards - 1), UPDATE_ALL);
            var board = new ItemStack(HSItems.YUMOMI_BOARD.get());
            if (!player.getInventory().add(board)) {
                player.drop(board, false);
            }
            level.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, .7f, 1.1f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
