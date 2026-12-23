package net.createhotsprings.sauna;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.bath.RoomClimate;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The sauna thermometer (サウナ温度計): a wooden plaque with a glass tube that hangs on a wall of the sauna, its {@code FACING} the room it
 * reads. A stove in the same room moves its mercury ({@link #LEVEL}, 20 °C and below to 100 °C and above in eight steps); using it tells the
 * temperature and humidity exactly. Without a stove it tells those of the bathroom, or of the air where it hangs.
 */
public class SaunaThermometerBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<SaunaThermometerBlock> CODEC = simpleCodec(SaunaThermometerBlock::new);
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 8);
    private static final VoxelShape NORTH = box(3, 1, 13, 13, 15, 16);
    private static final VoxelShape SOUTH = box(3, 1, 0, 13, 15, 3);
    private static final VoxelShape WEST = box(13, 1, 3, 16, 15, 13);
    private static final VoxelShape EAST = box(0, 1, 3, 3, 15, 13);

    public SaunaThermometerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LEVEL, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LEVEL);
    }

    /** The mercury mark for air at {@code celsius}: 0 at 20 °C or less, 8 at 100 °C or more. */
    public static int mark(double celsius) {
        return Math.max(0, Math.min(8, (int) Math.round((celsius - 20) / 10)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    /** Hangs on the wall that was clicked, facing out of it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face = context.getClickedFace();
        if (face.getAxis().isVertical()) {
            return null;
        }
        var state = defaultBlockState().setValue(FACING, face);
        return canSurvive(state, context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var behind = pos.relative(state.getValue(FACING).getOpposite());
        return level.getBlockState(behind).isFaceSturdy(level, behind, state.getValue(FACING));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)
            ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        var front = pos.relative(state.getValue(FACING));
        var room = SaunaRoom.survey(level, front);
        SaunaStoveBlockEntity stove = null;
        for (var stovePos : room.stoves()) {
            if (level.getBlockEntity(stovePos) instanceof SaunaStoveBlockEntity found) {
                stove = found;
                break;
            }
        }
        if (stove != null) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("japanese_hot_springs.sauna.reading", Math.round(stove.celsius()),
                    Math.round(stove.humidity() * 100)), true);
            }
        } else if (level.isClientSide) {
            // The steam of a bathroom is known to the clients alone.
            player.displayClientMessage(airReading(level, front), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static Component airReading(Level level, BlockPos pos) {
        var bathroom = RoomClimate.sensed.apply(pos);
        var air = bathroom == null ? RoomClimate.open(level, pos) : bathroom;
        return Component.translatable("japanese_hot_springs.air." + (bathroom == null ? "open" : "bathroom"), Math.round(air.celsius()),
            Math.round(air.humidity() * 100));
    }

    /** For tests and the stove: whether {@code state} is a thermometer of this mod. */
    public static boolean is(BlockState state) {
        return state.is(HSBlocks.SAUNA_THERMOMETER.get());
    }
}
