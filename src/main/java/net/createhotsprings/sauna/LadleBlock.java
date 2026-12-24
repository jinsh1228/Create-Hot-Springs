package net.createhotsprings.sauna;

import java.util.Map;

import net.createhotsprings.block.TowelBlock;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A ladle laid down, its handle towards whoever put it there. It keeps the water it holds, and is picked up with an empty hand. */
public class LadleBlock extends TowelBlock {
    public static final IntegerProperty WATER = IntegerProperty.create("water", 0, SaunaLadleItem.CAPACITY);
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
        Direction.NORTH, box(5, 0, 1, 11, 4, 15), Direction.SOUTH, box(5, 0, 1, 11, 4, 15),
        Direction.EAST, box(1, 0, 5, 15, 4, 11), Direction.WEST, box(1, 0, 5, 15, 4, 11));

    public LadleBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WATER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(WATER, SaunaLadleItem.ladles(context.getItemInHand()));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected ItemStack stack(BlockState state) {
        return SaunaLadleItem.holding(state.getValue(WATER));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack(state));
            level.removeBlock(pos, false);
            level.playSound(null, pos, HSSounds.LADLE_SCOOP.get(), SoundSource.BLOCKS, .4f, 1.3f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
