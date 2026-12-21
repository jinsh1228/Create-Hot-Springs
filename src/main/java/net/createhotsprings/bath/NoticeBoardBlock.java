package net.createhotsprings.bath;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.client.SpringReportScreen;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A notice board (掲示板) hung on a wall near a bath. An analysis sheet put on it shows the spring's name, temperature and pH; the board also
 * shows the notices (源泉かけ流し, 加水, …) and the water of the nearest bath within {@link NoticeBoardBlockEntity#RANGE} blocks, as an onsen
 * posts them by law (DESIGN.md 12).
 */
public class NoticeBoardBlock extends BaseEntityBlock {
    public static final MapCodec<NoticeBoardBlock> CODEC = simpleCodec(NoticeBoardBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public enum Part implements StringRepresentable {
        SINGLE, LEFT, RIGHT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final VoxelShape NORTH = box(1, 1, 14, 15, 15, 16);
    private static final VoxelShape SOUTH = box(1, 1, 0, 15, 15, 2);
    private static final VoxelShape WEST = box(14, 1, 1, 16, 15, 15);
    private static final VoxelShape EAST = box(0, 1, 1, 2, 15, 15);
    private static final String KEY = CreateHotSprings.MOD_ID + ".notice_board.";

    public NoticeBoardBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, Part.SINGLE));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    /** Hung on the face of the wall that was clicked, facing the player. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face = context.getClickedFace();
        var facing = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
        var state = defaultBlockState().setValue(FACING, facing);
        var stack = context.getItemInHand();
        if (stack.has(HSComponents.SPRING.get()) && stack.has(HSComponents.TEMPERATURE_K.get())) {
            var level = context.getLevel();
            var right = context.getClickedPos().relative(facing.getCounterClockWise());
            var half = state.setValue(PART, Part.RIGHT);
            if (!level.getWorldBorder().isWithinBounds(right) || !level.getBlockState(right).isAir()
                || !canSurvive(half, level, right) || !level.isUnobstructed(half, right, CollisionContext.empty())) {
                return null;
            }
            state = state.setValue(PART, Part.LEFT);
        }
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (state.getValue(PART) == Part.LEFT) {
            level.setBlock(pos.relative(state.getValue(FACING).getCounterClockWise()), state.setValue(PART, Part.RIGHT), UPDATE_ALL);
        }
    }

    private static BlockPos anchor(BlockState state, BlockPos pos) {
        return state.getValue(PART) == Part.RIGHT ? pos.relative(state.getValue(FACING).getClockWise()) : pos;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(PART) == Part.RIGHT) {
            var left = anchor(state, pos);
            if (level.getBlockState(left) == state.setValue(PART, Part.LEFT)) {
                level.setBlock(left, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var behind = pos.relative(state.getValue(FACING).getOpposite());
        return level.getBlockState(behind).isFaceSturdy(level, behind, state.getValue(FACING));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, net.minecraft.world.level.LevelAccessor level,
        BlockPos pos, BlockPos neighborPos) {
        var part = state.getValue(PART);
        var facing = state.getValue(FACING);
        if (part != Part.SINGLE && direction == (part == Part.LEFT ? facing.getCounterClockWise() : facing.getClockWise())
            && neighbor != state.setValue(PART, part == Part.LEFT ? Part.RIGHT : Part.LEFT)) {
            return Blocks.AIR.defaultBlockState();
        }
        return direction == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)
            ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var part = state.getValue(PART);
        if (part != Part.SINGLE) {
            boolean left = part == Part.LEFT;
            return switch (state.getValue(FACING)) {
                case SOUTH -> box(left ? 1 : 0, 1, 0, left ? 16 : 15, 15, 2);
                case NORTH -> box(left ? 0 : 1, 1, 14, left ? 15 : 16, 15, 16);
                case EAST -> box(0, 1, left ? 0 : 1, 2, 15, left ? 15 : 16);
                default -> box(14, 1, left ? 1 : 0, 16, 15, left ? 16 : 15);
            };
        }
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        var rotated = state.rotate(mirror.getRotation(state.getValue(FACING)));
        if (mirror == Mirror.NONE || state.getValue(PART) == Part.SINGLE) {
            return rotated;
        }
        return rotated.setValue(PART, state.getValue(PART) == Part.LEFT ? Part.RIGHT : Part.LEFT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return HSBlockEntities.NOTICE_BOARD.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || state.getValue(PART) == Part.RIGHT ? null : createTickerHelper(type, HSBlockEntities.NOTICE_BOARD.get(), (tickLevel, pos, tickState, board) -> board.serverTick());
    }

    /** An analysis sheet is put up; the bath it belongs to counts as analysed. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        if (!(level.getBlockEntity(anchor(state, pos)) instanceof NoticeBoardBlockEntity board)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (board.report().isPresent() && stack.getItem() instanceof BlockItem item) {
            var pattern = item.getBlock().defaultBlockState();
            if (pattern.getRenderShape() == RenderShape.MODEL && pattern.isCollisionShapeFullBlock(level, pos)) {
                if (!level.isClientSide) {
                    board.setBackground(pattern);
                    level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1, 1);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        if (board.report().isPresent() || !stack.is(HSItems.ANALYSIS_SHEET.get())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            board.post(spring);
            player.displayClientMessage(Component.translatable(KEY + "posted"), true);
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 1.0f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Sneaking with an empty hand takes the sheet down. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(anchor(state, pos)) instanceof NoticeBoardBlockEntity board)) {
            return InteractionResult.PASS;
        }
        if (board.report().isPresent()) {
            if (!player.getMainHandItem().isEmpty()) {
                return InteractionResult.PASS;
            }
            if (player.isShiftKeyDown()) {
                if (!level.isClientSide) {
                    board.setBackground(Blocks.AIR.defaultBlockState());
                }
            } else if (level.isClientSide) {
                SpringReportScreen.open(board.report().get(), board.background());
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!player.isShiftKeyDown() || board.posted().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            board.takeDown();
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 0.8f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
