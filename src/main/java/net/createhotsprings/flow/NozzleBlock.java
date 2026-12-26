package net.createhotsprings.flow;

import net.createhotsprings.StateShapes;
import com.mojang.serialization.MapCodec;
import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The shower spout of a waterfall bath (打たせ湯): a slim wooden pipe, of the same wood as the flumes, that runs straight on from a flume's
 * end or a Create pipe and is open at its front, so that a thin stream arcs out of it and falls into the bath below. {@code FACING} is the
 * way the pipe runs from its back to its open front.
 */
public class NozzleBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<NozzleBlock> CODEC = simpleCodec(NozzleBlock::new);

    /**
     * The spouts. The shower spout is a thin wooden channel; the bath outlets (吐水口) are stone blocks that pour a broad sheet of water
     * into a bath, and work only where Create's pipes can feed them; the rock and wooden outlets also take a flume.
     */
    public enum Kind {
        /** Boxes in pixels for a spout running north: an open-topped channel (floor and two walls) cut off square at the front. */
        SHOWER(new int[][] {{3, 0, 0, 13, 2, 16}, {3, 2, 0, 5, 9, 16}, {11, 2, 0, 13, 9, 16}}, 200, 3, .22f, .14f, .1875f, false),
        MASU(new int[][] {
            {1, 0, 2, 15, 2, 16}, {0, 2, 2, 16, 4, 16}, {0, 4, 2, 2, 10, 14}, {14, 4, 2, 16, 10, 14},
            {2, 4, 2, 4, 10, 4}, {12, 4, 2, 14, 10, 4}, {0, 4, 14, 3, 10, 16}, {13, 4, 14, 16, 10, 16},
            {0, 10, 14, 16, 16, 16}, {3, 2, 0, 13, 4, 2}, {4, 4, 0, 12, 5, 4}, {3, 4, 0, 4, 7, 2}, {12, 4, 0, 13, 7, 2}},
            500, 16, .375f, .23f, .25f, false),
        LOG(new int[][] {
            {4, 0, 0, 12, 1, 16}, {2, 1, 0, 14, 3, 16}, {1, 3, 0, 15, 4, 16}, {0, 4, 0, 4, 10, 16},
            {12, 4, 0, 16, 10, 16}, {1, 10, 0, 4, 12, 16}, {12, 10, 0, 15, 12, 16}, {2, 12, 0, 4, 13, 14},
            {12, 12, 0, 14, 13, 14}, {4, 4, 0, 5, 7, 16}, {11, 4, 0, 12, 7, 16}, {0, 12, 14, 16, 16, 16}},
            500, 16, .34f, .18f, .1875f, false),
        /**
         * A granite outlet: a roof slab and a back wall, two cheeks that step down toward the front, and a stepped floor that the water pours over.
         * Keep in step with art/bath_outlet/generate.py.
         */
        OUTLET(new int[][] {
            {0, 0, 12, 16, 11, 16}, {0, 11, 5, 16, 16, 16},
            {0, 0, 6, 3, 11, 12}, {0, 0, 2, 3, 7, 6}, {0, 0, 0, 3, 3, 2},
            {13, 0, 6, 16, 11, 12}, {13, 0, 2, 16, 7, 6}, {13, 0, 0, 16, 3, 2},
            {3, 0, 0, 13, 2, 12}, {3, 2, 6, 13, 3, 12}},
            500, 16, .2f, .25f, .3f, false),
        /**
         * An outlet for the corner of a bath (湯口B): a block with its front corner cut off, and an arched mouth in the cut. The water leaves along
         * the diagonal, between {@code FACING} and the direction to its clockwise side, so the block's two back faces are the opposite two.
         */
        CORNER(new int[][] {{0, 0, 0, 10, 16, 16}, {10, 0, 6, 16, 16, 16}, {10, 0, 3, 13, 16, 6}}, 500, 16, .2f, .15f, 0f, true),
        /**
         * A heap of natural rock for an open-air bath: the water wells out of a cleft between the stones and runs over a flat lip. A flume feeds
         * it from behind with or without Create. Keep in step with art/bath_outlet/generate.py.
         */
        ROCK(new int[][] {
            {0, 0, 3, 5, 10, 16}, {11, 0, 1, 16, 12, 16}, {5, 0, 9, 11, 14, 16}, {2, 8, 5, 14, 13, 16}, {4, 13, 8, 12, 16, 15},
            {4, 0, 0, 12, 4, 9}},
            500, 16, .32f, .19f, .1875f, false),
        /**
         * The seat of a sitting bath (座り湯): the water wells out along the top of the back, runs down it and over the seat, and falls off the front
         * edge. {@code FACING} is the way the sitter looks. Keep in step with art/bath_attractions/generate.py.
         */
        SEAT(new int[][] {{0, 0, 11, 16, 16, 16}, {0, 0, 0, 16, 7, 11}}, 200, 2, .455f, .4f, .42f, false),
        /**
         * A cold mineral spring in a mountainside (冷鉱泉の湧き水): a cleft in the rock that the spring itself keeps pouring out of; nothing feeds it.
         * Keep in step with art/cold_spring/generate.py.
         */
        SPRING(new int[][] {{0, 0, 0, 5, 16, 16}, {11, 0, 0, 16, 16, 16}, {5, 0, 0, 11, 4, 16}, {5, 4, 7, 11, 16, 16}, {5, 10, 0, 11, 16, 7}},
            40, 8, .32f, .17f, .1875f, false);

        final int[][] boxes;
        /** Millibuckets held, and let out a tick. */
        final int capacity;
        final int rate;
        /** The height of the water in the channel, half the width of the stream, and half the width of the water inside. */
        final float waterY;
        final float streamHalf;
        final float channelHalf;
        /** Whether the water leaves along a diagonal rather than straight out of a face. */
        final boolean diagonal;

        Kind(int[][] boxes, int capacity, int rate, float waterY, float streamHalf, float channelHalf, boolean diagonal) {
            this.diagonal = diagonal;
            this.boxes = boxes;
            this.capacity = capacity;
            this.rate = rate;
            this.waterY = waterY;
            this.streamHalf = streamHalf;
            this.channelHalf = channelHalf;
        }

        public boolean diagonal() {
            return diagonal;
        }

        /** Whether only a Create pipe can feed it. */
        public boolean needsCreate() {
            return this == OUTLET || this == CORNER;
        }

        public int capacity() {
            return capacity;
        }

        public int rate() {
            return rate;
        }

        public float waterY() {
            return waterY;
        }

        public float streamHalf() {
            return streamHalf;
        }

        public float channelHalf() {
            return channelHalf;
        }
    }

    private final FlumeWood wood;
    private final Kind kind;

    public NozzleBlock(Properties properties, FlumeWood wood) {
        this(properties, wood, Kind.SHOWER);
    }

    public NozzleBlock(Properties properties, FlumeWood wood, Kind kind) {
        super(properties);
        this.wood = wood;
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private NozzleBlock(Properties properties) {
        this(properties, FlumeWood.SPRUCE);
    }

    public Kind kind() {
        return kind;
    }

    public FlumeWood wood() {
        return wood;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /**
     * Placed against what was clicked: the back of the spout faces the flume or pipe, so it runs on in the direction of the click. On a floor or
     * a ceiling its mouth faces whoever sets it down.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (kind == Kind.SEAT) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
        if (kind.diagonal) {
            // The mouth looks back along the player's diagonal: FACING is the side just anticlockwise of the way the water leaves.
            return defaultBlockState().setValue(FACING, Direction.fromYRot(context.getRotation() + 135));
        }
        var face = context.getClickedFace();
        var facing = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, facing);
    }

    private final StateShapes shapes = new StateShapes(this::outline);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.of(state);
    }

    private VoxelShape outline(BlockState state) {
        return shape(kind, state.getValue(FACING));
    }

    public static VoxelShape shape(Direction facing) {
        return shape(Kind.SHOWER, facing);
    }

    public static VoxelShape shape(Kind kind, Direction facing) {
        VoxelShape result = Shapes.empty();
        for (var box : kind.boxes) {
            int x0 = box[0], z0 = box[2], x1 = box[3], z1 = box[5];
            int[] turned = switch (facing) {
                case EAST -> new int[] {16 - z1, x0, 16 - z0, x1};
                case SOUTH -> new int[] {16 - x1, 16 - z1, 16 - x0, 16 - z0};
                case WEST -> new int[] {z0, 16 - x1, z1, 16 - x0};
                default -> new int[] {x0, z0, x1, z1};
            };
            result = Shapes.or(result, Block.box(turned[0], box[1], turned[1], turned[2], box[4], turned[3]));
        }
        return result;
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.phys.BlockHitResult hit) {
        if (kind != Kind.SEAT || player.isPassenger() || player.isShiftKeyDown() || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
            return super.useWithoutItem(state, level, pos, player, hit);
        }
        if (!level.isClientSide) {
            net.createhotsprings.sauna.SeatEntity.sit(level, pos, player, .36);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (kind == Kind.SPRING && stack.is(net.minecraft.world.item.Items.BUCKET)) {
            net.createhotsprings.item.HotSpringBucketItem.fillFromColdSpring(level, pos, player, hand);
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind != Kind.SPRING || !stack.is(net.minecraft.world.item.Items.GLASS_BOTTLE)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        ColdSpring.fillBottle(level, pos, player, hand);
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return HSBlockEntities.NOZZLE.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != HSBlockEntities.NOZZLE.get()) {
            return null;
        }
        return level.isClientSide
            ? (world, pos, block, entity) -> ChannelEffects.nozzle((NozzleEntity) entity, world)
            : (world, pos, block, entity) -> ((NozzleEntity) entity).serverTick(world);
    }
}
