package net.createhotsprings.flow;

import net.createhotsprings.StateShapes;
import com.mojang.serialization.MapCodec;
import net.createhotsprings.item.HotSpringBucketItem;
import net.createhotsprings.pipe.PipeFrameItem;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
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
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public class ChannelBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty BRANCH = IntegerProperty.create("branch", 0, 7);
    public static final IntegerProperty OPENING = IntegerProperty.create("opening", 0, 4);
    public static final BooleanProperty INCOMING_LEFT = BooleanProperty.create("incoming_left");
    public static final BooleanProperty INCOMING_RIGHT = BooleanProperty.create("incoming_right");
    public static final BooleanProperty FRAMED = BooleanProperty.create("framed");
    public static final BooleanProperty UPPER = BooleanProperty.create("upper");
    private static final MapCodec<ChannelBlock> CODEC = simpleCodec(ChannelBlock::new);

    private final FlumeWood wood;

    public ChannelBlock(Properties properties) {
        this(properties, FlumeWood.SPRUCE);
    }

    public ChannelBlock(Properties properties, FlumeWood wood) {
        super(properties);
        this.wood = wood;
        var state = stateDefinition.any().setValue(FACING, Direction.NORTH);
        if (this instanceof HalfSlope) {
            state = state.setValue(UPPER, true);
        } else if (!(this instanceof Slope)) {
            state = state.setValue(control(), this instanceof Gate ? 0 : 1);
        }
        if (state.hasProperty(INCOMING_LEFT)) {
            state = state.setValue(INCOMING_LEFT, false).setValue(INCOMING_RIGHT, false).setValue(FRAMED, false);
        }
        if (state.hasProperty(FlumePorts.FRONT)) {
            state = state.setValue(FlumePorts.FRONT, false).setValue(FlumePorts.BACK, false);
        }
        registerDefaultState(state);
    }

    /** The wood this flume is built of; it decides the textures of the flume and of its lid. */
    public FlumeWood wood() {
        return wood;
    }

    public static final class Gate extends ChannelBlock {
        public Gate(Properties properties) {
            super(properties);
        }

        /** The water before and behind the board is drawn on into the gate, so there is no edge of water to see there. */
        @Override
        public boolean shouldHideAdjacentFluidFace(BlockState state, Direction selfFace, FluidState adjacentFluid) {
            return selfFace.getAxis() == state.getValue(FACING).getAxis() || super.shouldHideAdjacentFluidFace(state, selfFace, adjacentFluid);
        }
    }

    public static class Slope extends ChannelBlock {
        private static final MapCodec<Slope> CODEC = simpleCodec(Slope::new);

        public Slope(Properties properties) {
            super(properties);
        }

        public Slope(Properties properties, FlumeWood wood) {
            super(properties, wood);
        }

        @Override
        protected MapCodec<? extends BaseEntityBlock> codec() {
            return CODEC;
        }
    }

    public static final class HalfSlope extends Slope {
        private static final MapCodec<HalfSlope> CODEC = simpleCodec(HalfSlope::new);

        public HalfSlope(Properties properties) {
            super(properties);
        }

        public HalfSlope(Properties properties, FlumeWood wood) {
            super(properties, wood);
        }

        @Override
        protected MapCodec<? extends BaseEntityBlock> codec() {
            return CODEC;
        }
    }

    public static boolean isSlope(BlockState state) {
        return state.getBlock() instanceof Slope;
    }

    /** Heights above the ordinary trough, in half-block units. */
    public static int inletOffset(BlockState state) {
        if (state.getBlock() instanceof HalfSlope) {
            return state.getValue(UPPER) ? 2 : 1;
        }
        return isSlope(state) ? 2 : 0;
    }

    public static int outletOffset(BlockState state) {
        return state.getBlock() instanceof HalfSlope && state.getValue(UPPER) ? 1 : 0;
    }

    private IntegerProperty control() {
        return this instanceof Gate ? OPENING : BRANCH;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** The state of a trough whose neighbours are known beforehand: the side water comes from, and the sides it leaves by as bits of FlumePorts. */
    public static BlockState laid(BlockState state, Direction facing, Direction from, int outputs) {
        state = state.setValue(FACING, facing).setValue(FlumePorts.FRONT, (outputs & 1) != 0).setValue(FlumePorts.BACK, true);
        if (state.hasProperty(BRANCH)) {
            int open = outputs | FlumePorts.bit(facing, from);
            state = state.setValue(BRANCH, outputs & 7).setValue(FlumePorts.BACK, (open & 8) != 0)
                .setValue(INCOMING_LEFT, (open & 2) != 0).setValue(INCOMING_RIGHT, (open & 4) != 0);
        }
        return state;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
        if (!(this instanceof Gate)) {
            builder.add(FlumePorts.FRONT, FlumePorts.BACK);
        }
        if (this instanceof HalfSlope) {
            builder.add(UPPER);
        } else if (!(this instanceof Slope)) {
            builder.add(control());
            if (!(this instanceof Gate)) {
                builder.add(INCOMING_LEFT, INCOMING_RIGHT, FRAMED);
            }
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (context instanceof FlumeBlockItem.Attachment attachment) {
            return connected(attachment.state(), context.getLevel(), context.getClickedPos());
        }
        // The water runs toward whoever sets the flume down, so a ramp goes down to them.
        Direction facing = context.getHorizontalDirection().getOpposite();
        var state = defaultBlockState().setValue(FACING, facing);
        if (this instanceof HalfSlope) {
            // Half ramps take turns whether they are laid from the top down or from the bottom up.
            var level = context.getLevel();
            var pos = context.getClickedPos();
            var downhill = pos.relative(facing);
            if (upperHalf(level.getBlockState(pos.relative(facing.getOpposite())), facing)
                || level.getBlockState(downhill).isAir() && upperHalf(level.getBlockState(downhill.below()), facing)) {
                state = state.setValue(UPPER, false);
            }
        }
        return connected(state, context.getLevel(), context.getClickedPos());
    }

    private static boolean upperHalf(BlockState state, Direction facing) {
        return state.getBlock() instanceof HalfSlope && state.getValue(FACING) == facing && state.getValue(UPPER);
    }

    /** The sides water leaves by, in the port bits of {@link FlumePorts}: 1 front, 2 left, 4 right. A flat flume derives them from its neighbours. */
    public static int outputs(BlockState state) {
        return state.hasProperty(BRANCH) ? state.getValue(BRANCH) : 1;
    }

    static BlockState connected(BlockState state, BlockGetter level, BlockPos pos) {
        int manual = level.getBlockEntity(pos) instanceof ChannelEntity channel ? channel.manualPorts() : 0;
        return FlumePorts.connected(FlumePorts.orient(state, level, pos), level, pos, manual);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
        net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return connected(state, level, pos);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        var result = state.rotate(mirror.getRotation(state.getValue(FACING)));
        if (!(this instanceof Gate) && !(this instanceof Slope) && mirror != Mirror.NONE) {
            if (state.hasProperty(INCOMING_LEFT)) {
                result = result.setValue(INCOMING_LEFT, state.getValue(INCOMING_RIGHT))
                    .setValue(INCOMING_RIGHT, state.getValue(INCOMING_LEFT));
            }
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

    // The same sixteen passages serve every wood. Only the lintel above the trough takes up the space from 9 to 16.
    private static final VoxelShape[] PASSAGES = passages();

    private static VoxelShape[] passages() {
        var shapes = new VoxelShape[16];
        var walls = new VoxelShape[] {box(0, 2, 13, 16, 9, 16), box(0, 2, 0, 3, 9, 16),
            box(0, 2, 0, 16, 9, 3), box(13, 2, 0, 16, 9, 16)};
        var base = Shapes.or(box(0, 0, 0, 16, 2, 16), box(0, 9, 0, 16, 16, 16), box(0, 2, 0, 3, 9, 3),
            box(13, 2, 0, 16, 9, 3), box(0, 2, 13, 3, 9, 16), box(13, 2, 13, 16, 9, 16));
        for (int mask = 0; mask < shapes.length; mask++) {
            var shape = base;
            for (int i = 0; i < walls.length; i++) {
                if ((mask & (1 << i)) == 0) {
                    shape = Shapes.or(shape, walls[i]);
                }
            }
            shapes[mask] = shape;
        }
        return shapes;
    }

    private static final java.util.concurrent.ConcurrentMap<Integer, VoxelShape> RAMPS =
        new java.util.concurrent.ConcurrentHashMap<>();

    private final StateShapes shapes = new StateShapes(this::outline);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.of(state);
    }

    private VoxelShape outline(BlockState state) {
        if (this instanceof Gate) {
            int top = 16 + 2 * state.getValue(OPENING);
            var board = switch (state.getValue(FACING)) {
                case NORTH -> box(0, 0, 9, 16, top, 11);
                case SOUTH -> box(0, 0, 5, 16, top, 7);
                case EAST -> box(5, 0, 0, 7, top, 16);
                default -> box(9, 0, 0, 11, top, 16);
            };
            return Shapes.or(board, box(0, 0, 0, 16, 8, 16));
        }
        if (this instanceof Slope) {
            return ramp(state);
        }
        if (state.getValue(FRAMED)) {
            int mask = 0;
            for (var side : Direction.Plane.HORIZONTAL) {
                if (FlumePorts.open(state, FlumePorts.bit(state.getValue(FACING), side))) {
                    mask |= 1 << side.get2DDataValue();
                }
            }
            return PASSAGES[mask];
        }
        return box(0, 0, 0, 16, 9, 16);
    }

    private static VoxelShape ramp(BlockState state) {
        int high = inletOffset(state) * 8;
        int low = outletOffset(state) * 8;
        var direction = state.getValue(FACING);
        int key = (high << 8) | (low << 3) | direction.ordinal();
        var cached = RAMPS.get(key);
        if (cached != null) {
            return cached;
        }
        return RAMPS.computeIfAbsent(key, ignored -> {
            VoxelShape shape = Shapes.empty();
            for (int step = 0; step < 16; step++) {
                double offset = high + (low - high) * (step + .5) / 16;
                var slice = switch (direction) {
                    case NORTH -> box(0, offset, 15 - step, 16, offset + 9, 16 - step);
                    case SOUTH -> box(0, offset, step, 16, offset + 9, step + 1);
                    case EAST -> box(step, offset, 0, step + 1, offset + 9, 16);
                    default -> box(15 - step, offset, 0, 16 - step, offset + 9, 16);
                };
                shape = Shapes.or(shape, slice);
            }
            return shape;
        });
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
            if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && entity.framed()) {
                var back = entity.removeFramePart();
                if (!player.getInventory().add(back)) {
                    player.drop(back, false);
                }
                level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, .65f, 1);
                return InteractionResult.SUCCESS;
            }
            if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && entity.setCovered(false)) {
                var lid = new ItemStack(HSItems.FLUME_LID.get());
                if (!player.getInventory().add(lid)) {
                    player.drop(lid, false);
                }
                level.playSound(null, pos, HSSounds.FLUME_LID_OFF.get(), SoundSource.BLOCKS, .65f, 1);
                return InteractionResult.SUCCESS;
            }
            if (this instanceof HalfSlope) {
                level.setBlockAndUpdate(pos, connected(state.cycle(UPPER), level, pos));
                level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, .6f, 1);
                return InteractionResult.SUCCESS;
            }
            if (this instanceof Slope) {
                return InteractionResult.SUCCESS;
            }
            if (this instanceof Gate) {
                int next = Math.floorMod(state.getValue(OPENING) + (player.isShiftKeyDown() ? -1 : 1), 5);
                level.setBlockAndUpdate(pos, state.setValue(OPENING, next));
                level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, .6f, .75f + next * .1f);
                player.displayClientMessage(entity.setting(), true);
                return InteractionResult.SUCCESS;
            }
            // A flume connects itself to its neighbours; the yunohana on its boards are gathered with the rake.
            if (entity.yunohana() > 0) {
                player.displayClientMessage(Component.translatable("japanese_hot_springs.flow.need_rake"), true);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!level.isClientSide && !state.is(newState.getBlock()) && !moving
            && level.getBlockEntity(pos) instanceof ChannelEntity entity) {
            if (entity.setCovered(false)) {
                popResource(level, pos, new ItemStack(HSItems.FLUME_LID.get()));
            }
            if (entity.framed()) {
                entity.dropFrame();
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
        InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof FlumeBlockItem) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (!(level.getBlockEntity(pos) instanceof ChannelEntity entity)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.is(HSItems.PIPE_FRAME.get())) {
            return stack.getItem().useOn(new UseOnContext(player, hand, hit)).consumesAction()
                ? ItemInteractionResult.sidedSuccess(level.isClientSide) : ItemInteractionResult.FAIL;
        }
        if (entity.framed() && entity.lining() == null) {
            var material = PipeFrameItem.lining(stack, new UseOnContext(player, hand, hit));
            if (material != null) {
                if (!level.isClientSide) {
                    entity.line(material, stack.copyWithCount(1));
                    stack.consume(1, player);
                    level.playSound(null, pos, material.getSoundType(level, pos, player).getPlaceSound(), SoundSource.BLOCKS, 1, .8f);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        if (state.hasProperty(FlumePorts.FRONT) && (stack.getItem() instanceof FlumeWrenchItem || stack.getItem() instanceof FlumeLidItem)) {
            stack.getItem().useOn(new UseOnContext(player, hand, hit));
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(HSItems.YUNOHANA_RAKE.get()) && !(this instanceof Gate) && !(this instanceof Slope)) {
            if (!level.isClientSide) {
                var yunohana = entity.takeYunohana();
                if (yunohana.isEmpty()) {
                    player.displayClientMessage(Component.translatable("japanese_hot_springs.flow.no_yunohana"), true);
                } else {
                    for (var kind : yunohana) {
                        if (!player.getInventory().add(kind)) {
                            player.drop(kind, false);
                        }
                    }
                    stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                        : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
                    level.playSound(null, pos, HSSounds.SCRAPE.get(), SoundSource.BLOCKS, .8f, 1);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (state.hasProperty(FlumePorts.FRONT) && stack.is(HSItems.FLUME_PADDLE.get())) {
            if (!level.isClientSide) {
                var side = FlumePorts.selected(hit, state);
                String result = entity.togglePort(side);
                player.displayClientMessage(Component.translatable("japanese_hot_springs.flow.port." + result), true);
                if (result.equals("opened") || result.equals("closed")) {
                    level.playSound(null, pos, result.equals("opened") ? SoundEvents.WOODEN_TRAPDOOR_OPEN
                        : SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, .65f, .86f);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(Items.BUCKET) && !(this instanceof Gate)) {
            if (!level.isClientSide) {
                HotSpringBucketItem.fillFromFlume(level, pos, entity, player, hand);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        var bucket = HotSpringBucketItem.contents(stack);
        if (!bucket.isEmpty() && !(this instanceof Gate)) {
            if (!level.isClientSide && entity.fill(bucket, 0, true) == bucket.getAmount()) {
                entity.fill(bucket, 0, false);
                HotSpringBucketItem.emptied(level, pos, player, hand);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
