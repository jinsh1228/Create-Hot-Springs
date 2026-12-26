package net.createhotsprings.bath;

import net.createhotsprings.StateShapes;
import com.mojang.serialization.MapCodec;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.item.AnalysisSheetItem;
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
import net.minecraft.world.item.DyeItem;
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
 * posts them by law (DESIGN.md 12). A report board, of more than one block, shows the whole table of the sheet used on it.
 */
public class NoticeBoardBlock extends BaseEntityBlock {
    public static final MapCodec<NoticeBoardBlock> CODEC = simpleCodec(NoticeBoardBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public enum Part implements StringRepresentable {
        SINGLE(0, 0, 1, 1),
        LEFT(0, 0, 2, 1), RIGHT(1, 0, 2, 1),
        BIG_0(0, 0, 4, 2), BIG_1(1, 0, 4, 2), BIG_2(2, 0, 4, 2), BIG_3(3, 0, 4, 2),
        BIG_4(0, 1, 4, 2), BIG_5(1, 1, 4, 2), BIG_6(2, 1, 4, 2), BIG_7(3, 1, 4, 2),
        PORTRAIT_0(0, 0, 2, 3), PORTRAIT_1(1, 0, 2, 3),
        PORTRAIT_2(0, 1, 2, 3), PORTRAIT_3(1, 1, 2, 3),
        PORTRAIT_4(0, 2, 2, 3), PORTRAIT_5(1, 2, 2, 3),
        TALL_0(0, 0, 3, 4), TALL_1(1, 0, 3, 4), TALL_2(2, 0, 3, 4),
        TALL_3(0, 1, 3, 4), TALL_4(1, 1, 3, 4), TALL_5(2, 1, 3, 4),
        TALL_6(0, 2, 3, 4), TALL_7(1, 2, 3, 4), TALL_8(2, 2, 3, 4),
        TALL_9(0, 3, 3, 4), TALL_10(1, 3, 3, 4), TALL_11(2, 3, 3, 4);

        private final int column;
        private final int row;
        private final int width;
        private final int height;

        Part(int column, int row, int width, int height) {
            this.column = column;
            this.row = row;
            this.width = width;
            this.height = height;
        }

        public boolean isAnchor() {
            return column == 0 && row == 0;
        }

        public boolean isLarge() {
            return width == 4 || height == 4;
        }

        public boolean isPortrait() {
            return height > width;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        public Part at(int column, int row) {
            return values()[ordinal() - this.row * width - this.column + row * width + column];
        }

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
        // A report board takes its item's size whether or not it holds a reading yet.
        if (stack.getItem() instanceof net.createhotsprings.item.NoticeBoardItem board && board.sized()
            || stack.has(HSComponents.SPRING.get()) && stack.has(HSComponents.TEMPERATURE_K.get())) {
            var level = context.getLevel();
            var pos = context.getClickedPos();
            boolean large = stack.getOrDefault(HSComponents.LARGE_REPORT.get(), false);
            boolean portrait = stack.getOrDefault(HSComponents.PORTRAIT_REPORT.get(), false);
            var part = portrait ? (large ? Part.TALL_0 : Part.PORTRAIT_0) : (large ? Part.BIG_0 : Part.LEFT);
            for (int row = 0; row < part.height; row++) {
                for (int column = 0; column < part.width; column++) {
                    var target = pos.relative(facing.getCounterClockWise(), column).above(row);
                    var segment = state.setValue(PART, part.at(column, row));
                    if (level.isOutsideBuildHeight(target) || !level.getWorldBorder().isWithinBounds(target)
                        || !level.getBlockState(target).isAir() || !canSurvive(segment, level, target)
                        || !level.isUnobstructed(segment, target, CollisionContext.empty())) {
                        return null;
                    }
                }
            }
            state = state.setValue(PART, part);
        }
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        var part = state.getValue(PART);
        if (!part.isAnchor()) {
            return;
        }
        for (int row = 0; row < part.height; row++) {
            for (int column = 0; column < part.width; column++) {
                if (column == 0 && row == 0) {
                    continue;
                }
                var target = pos.relative(state.getValue(FACING).getCounterClockWise(), column).above(row);
                level.setBlock(target, state.setValue(PART, part.at(column, row)), UPDATE_ALL);
            }
        }
    }

    /** The item that hangs the board this part belongs to: a report board of its size, or the plain notice board. */
    public static net.minecraft.world.item.Item itemFor(Part part) {
        if (part == Part.SINGLE) {
            return HSItems.NOTICE_BOARD.get();
        }
        if (part.isPortrait()) {
            return (part.isLarge() ? HSItems.LARGE_PORTRAIT_REPORT_BOARD : HSItems.PORTRAIT_REPORT_BOARD).get();
        }
        return (part.isLarge() ? HSItems.LARGE_REPORT_BOARD : HSItems.REPORT_BOARD).get();
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(itemFor(state.getValue(PART)));
    }

    public static BlockPos anchor(BlockState state, BlockPos pos) {
        var part = state.getValue(PART);
        return pos.relative(state.getValue(FACING).getClockWise(), part.column).below(part.row);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        var part = state.getValue(PART);
        if (!level.isClientSide && player.isCreative() && !part.isAnchor()) {
            var anchorPos = anchor(state, pos);
            if (level.getBlockState(anchorPos) == state.setValue(PART, part.at(0, 0))) {
                level.setBlock(anchorPos, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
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
        if (!(level instanceof Level)) {
            // In a world being made, the wall and the other parts may lie in a chunk that is yet to come.
            return state;
        }
        var part = state.getValue(PART);
        var facing = state.getValue(FACING);
        int column = part.column;
        int row = part.row;
        if (direction == facing.getCounterClockWise()) {
            column++;
        } else if (direction == facing.getClockWise()) {
            column--;
        } else if (direction == Direction.UP) {
            row++;
        } else if (direction == Direction.DOWN) {
            row--;
        }
        if ((column != part.column || row != part.row)
            && column >= 0 && column < part.width && row >= 0 && row < part.height
            && neighbor != state.setValue(PART, part.at(column, row))) {
            return Blocks.AIR.defaultBlockState();
        }
        return direction == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)
            ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : state;
    }

    private final StateShapes shapes = new StateShapes(this::outline);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.of(state);
    }

    private VoxelShape outline(BlockState state) {
        var part = state.getValue(PART);
        if (part != Part.SINGLE) {
            int left = part.column == 0 ? 1 : 0;
            int right = part.column == part.width - 1 ? 15 : 16;
            int bottom = part.row == 0 ? 1 : 0;
            int top = part.row == part.height - 1 ? 15 : 16;
            return switch (state.getValue(FACING)) {
                case SOUTH -> box(left, bottom, 0, right, top, 2);
                case NORTH -> box(16 - right, bottom, 14, 16 - left, top, 16);
                case EAST -> box(0, bottom, 16 - right, 2, top, 16 - left);
                default -> box(14, bottom, left, 16, top, right);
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
        var part = state.getValue(PART);
        return rotated.setValue(PART, part.at(part.width - 1 - part.column, part.row));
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
        return level.isClientSide || !state.getValue(PART).isAnchor() ? null : createTickerHelper(type, HSBlockEntities.NOTICE_BOARD.get(), (tickLevel, pos, tickState, board) -> board.serverTick());
    }

    /** An analysis sheet is put up. On a plain board the bath it belongs to counts as analysed; a report board shows the sheet's table. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        if (!(level.getBlockEntity(anchor(state, pos)) instanceof NoticeBoardBlockEntity board)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (board.report().isPresent() && stack.getItem() instanceof DyeItem dye) {
            var color = dye.getDyeColor();
            if (!level.isClientSide && board.ink() != color) {
                board.setInk(color);
                if (!player.isCreative()) {
                    stack.shrink(1);
                }
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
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
        var reading = AnalysisSheetItem.reading(stack);
        if (reading.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            if (state.getValue(PART) == Part.SINGLE) {
                board.post(reading.get().spring());
            } else {
                board.setReport(reading.get());
            }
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
            if (!player.getMainHandItem().isEmpty() || !player.isShiftKeyDown()) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                board.setBackground(Blocks.AIR.defaultBlockState());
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
