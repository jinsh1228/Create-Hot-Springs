package net.createhotsprings.spa;

import com.mojang.serialization.MapCodec;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.sauna.SeatEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A heated slab of stone to lie on (岩盤浴), two blocks long. {@code FACING} points from the feet to the head. The warmth comes up through the floor; the
 * foot half keeps the temperature.
 */
public class StoneBathBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<StoneBathBlock> CODEC = simpleCodec(StoneBathBlock::new);
    public static final EnumProperty<BedPart> PART = BlockStateProperties.BED_PART;
    /** Whether the stone is warm enough to lie on. */
    public static final BooleanProperty WARM = BooleanProperty.create("warm");
    /** The height of the stone's face. */
    public static final double TOP = 7 / 16.0;
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 7, 16);

    public StoneBathBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, BedPart.FOOT).setValue(WARM, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, WARM);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    public static Direction toOther(BlockState state) {
        return state.getValue(PART) == BedPart.FOOT ? state.getValue(FACING) : state.getValue(FACING).getOpposite();
    }

    public static BlockPos foot(BlockPos pos, BlockState state) {
        return state.getValue(PART) == BedPart.FOOT ? pos : pos.relative(state.getValue(FACING).getOpposite());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var facing = context.getHorizontalDirection();
        var head = context.getClickedPos().relative(facing);
        var level = context.getLevel();
        return level.getBlockState(head).canBeReplaced(context) && level.getWorldBorder().isWithinBounds(head) ? defaultBlockState().setValue(FACING, facing) : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            level.setBlock(pos.relative(state.getValue(FACING)), state.setValue(PART, BedPart.HEAD), UPDATE_ALL);
            level.blockUpdated(pos, Blocks.AIR);
            state.updateNeighbourShapes(level, pos, UPDATE_ALL);
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        if (side != toOther(state)) {
            return super.updateShape(state, side, next, level, pos, nextPos);
        }
        return next.is(this) && next.getValue(PART) != state.getValue(PART) ? state : Blocks.AIR.defaultBlockState();
    }

    /** In creative mode the head, which holds the drop, goes without one. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(PART) == BedPart.FOOT) {
            var head = pos.relative(toOther(state));
            var other = level.getBlockState(head);
            if (other.is(this) && other.getValue(PART) == BedPart.HEAD) {
                level.setBlock(head, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, 2001, head, Block.getId(other));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        var foot = foot(pos, state);
        if (!(level.getBlockEntity(foot) instanceof StoneBathEntity stone)) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            player.displayClientMessage(stone.status(), true);
            return InteractionResult.CONSUME;
        }
        var facing = state.getValue(FACING);
        var head = foot.relative(facing);
        if (player.isPassenger() || !level.getBlockState(foot.above()).getCollisionShape(level, foot.above()).isEmpty()
            || !level.getBlockState(head.above()).getCollisionShape(level, head.above()).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (SeatEntity.lie(level, foot, facing, player, TOP + .125)) {
            player.displayClientMessage(stone.celsius() >= StoneBathEntity.WARM_CELSIUS ? stone.status()
                : Component.translatable("japanese_hot_springs.stone_bath.cold", Math.round(stone.celsius())), true);
        } else {
            player.displayClientMessage(Component.translatable("japanese_hot_springs.stone_bath.taken"), true);
        }
        return InteractionResult.CONSUME;
    }

    /** A breath of warm, moist air off the stone. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(WARM) && random.nextInt(9) == 0) {
            level.addParticle(net.createhotsprings.flow.ChannelEffects.STEAM.get(), pos.getX() + random.nextDouble(), pos.getY() + TOP + .05,
                pos.getZ() + random.nextDouble(), 0, .008, 0);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == BedPart.FOOT ? HSBlockEntities.STONE_BATH.get().create(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || type != HSBlockEntities.STONE_BATH.get() ? null
            : (world, pos, block, entity) -> ((StoneBathEntity) entity).serverTick((ServerLevel) world);
    }
}
