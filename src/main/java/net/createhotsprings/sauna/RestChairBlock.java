package net.createhotsprings.sauna;

import net.createhotsprings.StateShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.mojang.serialization.MapCodec;

/**
 * The rest chair (外気浴の椅子): a reclining wooden chair, its {@code FACING} the way the sitter looks. Using it sits the player down; only a
 * player seated on one counts as resting after a cold bath (see {@link Totonou}).
 */
public class RestChairBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<RestChairBlock> CODEC = simpleCodec(RestChairBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(
        net.minecraft.world.level.block.Block.box(1, 0, 1, 15, 8, 15),
        net.minecraft.world.level.block.Block.box(1, 8, 12, 15, 16, 15));

    public RestChairBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    private final StateShapes shapes = new StateShapes(this::outline);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.of(state);
    }

    private VoxelShape outline(BlockState state) {
        return rotate(state.getValue(FACING));
    }

    /** The chair's back stands on the side behind the sitter: the shape is built for north and turned. */
    private static VoxelShape rotate(Direction facing) {
        return switch (facing) {
            case SOUTH -> Shapes.or(net.minecraft.world.level.block.Block.box(1, 0, 1, 15, 8, 15), net.minecraft.world.level.block.Block.box(1, 8, 1, 15, 16, 4));
            case EAST -> Shapes.or(net.minecraft.world.level.block.Block.box(1, 0, 1, 15, 8, 15), net.minecraft.world.level.block.Block.box(1, 8, 1, 4, 16, 15));
            case WEST -> Shapes.or(net.minecraft.world.level.block.Block.box(1, 0, 1, 15, 8, 15), net.minecraft.world.level.block.Block.box(12, 8, 1, 15, 16, 15));
            default -> SHAPE;
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player.isPassenger() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        SeatEntity.sit(level, pos, player);
        return InteractionResult.CONSUME;
    }
}
