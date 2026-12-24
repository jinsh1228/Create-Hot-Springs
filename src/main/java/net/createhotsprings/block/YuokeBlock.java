package net.createhotsprings.block;

import net.createhotsprings.item.YuokeItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A bath pail set down (湯桶). With water in it, an empty hand pours it over oneself (かけ湯); empty, it is picked up. A water bucket fills it
 * where it stands.
 */
public class YuokeBlock extends TowelBlock {
    /** What a pail holds. */
    public enum Water implements StringRepresentable {
        NONE("none"),
        COLD("cold"),
        HOT("hot");

        private final String id;

        Water(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final EnumProperty<Water> WATER = EnumProperty.create("water", Water.class);
    private static final VoxelShape SHAPE = box(3, 0, 3, 13, 6, 13);

    public YuokeBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WATER, Water.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WATER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(WATER, YuokeItem.water(context.getItemInHand()));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected ItemStack stack(BlockState state) {
        return YuokeItem.holding(state.getValue(WATER));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        boolean full = state.getValue(WATER) != Water.NONE;
        if (!full && !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            if (full) {
                server.setBlock(pos, state.setValue(WATER, Water.NONE), UPDATE_ALL);
                YuokeItem.pour(server, player);
            } else {
                player.setItemInHand(InteractionHand.MAIN_HAND, stack(state));
                server.removeBlock(pos, false);
                server.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, .8f, 1.3f);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (!held.is(Items.WATER_BUCKET) || state.getValue(WATER) != Water.NONE) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(WATER, Water.COLD), UPDATE_ALL);
            if (!player.hasInfiniteMaterials()) {
                player.setItemInHand(hand, new ItemStack(Items.BUCKET));
            }
            level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1, 1);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A pail set under a running faucet fills. */
    public static void fillFromAbove(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof YuokeBlock && state.getValue(WATER) == Water.NONE) {
            level.setBlock(pos, state.setValue(WATER, Water.COLD), UPDATE_ALL);
        }
    }
}
