package net.createhotsprings.flow;

import com.mojang.serialization.MapCodec;
import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.fluids.FluidStack;

public class ChannelBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty BRANCH = IntegerProperty.create("branch", 0, 4);
    public static final IntegerProperty OPENING = IntegerProperty.create("opening", 0, 4);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final MapCodec<ChannelBlock> CODEC = simpleCodec(ChannelBlock::new);

    public ChannelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(control(), 0));
    }

    public static final class Gate extends ChannelBlock {
        public Gate(Properties properties) {
            super(properties);
        }
    }

    public static final class Heater extends ChannelBlock {
        public Heater(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(LIT, false));
        }
    }

    private IntegerProperty control() {
        return this instanceof Gate ? OPENING : BRANCH;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, control());
        if (this instanceof Heater) {
            builder.add(LIT);
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        var result = state.rotate(mirror.getRotation(state.getValue(FACING)));
        if (!(this instanceof Gate) && mirror != Mirror.NONE) {
            int branch = state.getValue(BRANCH);
            if (branch == 1 || branch == 2) {
                return result.setValue(BRANCH, 3 - branch);
            }
        }
        return result;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (this instanceof Heater) {
            return Shapes.block();
        }
        if (this instanceof Gate) {
            return state.getValue(FACING).getAxis() == Direction.Axis.Z ? box(0, 0, 3, 16, 16, 13) : box(3, 0, 0, 13, 16, 16);
        }
        return box(0, 0, 0, 16, 9, 16);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return HSBlockEntities.CHANNEL.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, HSBlockEntities.CHANNEL.get(), (world, pos, block, channel) -> channel.tick());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ChannelEntity entity) {
            int next = Math.floorMod(state.getValue(control()) + (player.isShiftKeyDown() ? -1 : 1), 5);
            level.setBlockAndUpdate(pos, state.setValue(control(), next));
            level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, .6f, .75f + next * .1f);
            player.displayClientMessage(entity.setting(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
        InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof ChannelEntity entity)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.is(Items.WATER_BUCKET) && !(this instanceof Gate)) {
            if (!level.isClientSide && entity.fill(new FluidStack(Fluids.WATER, 1000), 0, true) == 1000) {
                entity.fill(new FluidStack(Fluids.WATER, 1000), 0, false);
                if (!player.hasInfiniteMaterials()) {
                    player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                }
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1, 1);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (this instanceof Heater && stack.is(net.minecraft.tags.ItemTags.COALS)) {
            if (!level.isClientSide) {
                if (entity.stoke()) {
                    stack.consume(1, player);
                }
                player.displayClientMessage(entity.setting(), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
