package net.createhotsprings.flow;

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

    // Boxes in pixels for a spout running north: an open-topped channel (floor and two walls) cut off square at the front.
    private static final int[][] BOXES = {
        {3, 0, 0, 13, 2, 16},
        {3, 2, 0, 5, 9, 16},
        {11, 2, 0, 13, 9, 16},
    };

    private final FlumeWood wood;

    public NozzleBlock(Properties properties, FlumeWood wood) {
        super(properties);
        this.wood = wood;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private NozzleBlock(Properties properties) {
        this(properties, FlumeWood.SPRUCE);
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

    /** Placed against what was clicked: the back of the spout faces the flume or pipe, so it runs on in the direction of the click. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face = context.getClickedFace();
        var facing = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection();
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape(state.getValue(FACING));
    }

    public static VoxelShape shape(Direction facing) {
        VoxelShape result = Shapes.empty();
        for (var box : BOXES) {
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
