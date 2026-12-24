package net.createhotsprings.sauna;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The sauna stove (サウナストーブ): an iron firebox under a pile of stones. Fuel in the firebox heats the stones and, through them, the
 * enclosed room around it ({@link SaunaRoom}); water thrown on hot stones (löyly) makes steam.
 */
public class SaunaStoveBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<SaunaStoveBlock> CODEC = simpleCodec(SaunaStoveBlock::new);
    public static final BooleanProperty LIT = BooleanProperty.create("lit");
    /** The stones: 0 cold, 1 hot enough for steam, 2 glowing. */
    public static final IntegerProperty HEAT = IntegerProperty.create("heat", 0, 2);
    private static final VoxelShape SHAPE = Shapes.or(box(1.5, 0, 1.5, 14.5, 13, 14.5), box(3, 13, 3, 13, 16, 13));
    private static final String KEY = CreateHotSprings.MOD_ID + ".sauna.";

    public SaunaStoveBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(LIT, false).setValue(HEAT, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, HEAT);
    }

    /** The firebox door faces the player. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Hot stones burn the feet, like magma. */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (state.getValue(HEAT) > 0 && !entity.isSteppingCarefully() && entity instanceof LivingEntity) {
            entity.hurt(level.damageSources().hotFloor(), 1);
        }
        super.stepOn(level, pos, state, entity);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SaunaStoveBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != HSBlockEntities.SAUNA_STOVE.get()) {
            return null;
        }
        return (world, pos, blockState, entity) -> ((SaunaStoveBlockEntity) entity).serverTick((ServerLevel) world);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof SaunaStoveBlockEntity stove)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        boolean bottle = stack.is(Items.POTION) && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
        boolean bucket = stack.is(Items.WATER_BUCKET);
        if (stack.getItem() instanceof SaunaLadleItem) {
            if (!level.isClientSide) {
                if (SaunaLadleItem.ladles(stack) == 0) {
                    player.displayClientMessage(Component.translatable(KEY + "ladle_empty"), true);
                } else if (!stove.loyly(1, (ServerLevel) level)) {
                    player.displayClientMessage(Component.translatable(KEY + "stones_cold"), true);
                } else {
                    SaunaLadleItem.pour(stack);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (bottle || bucket) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            if (!stove.loyly(bucket ? SaunaStoveBlockEntity.BUCKET_LADLES : SaunaStoveBlockEntity.BOTTLE_LADLES, (ServerLevel) level)) {
                player.displayClientMessage(Component.translatable(KEY + "stones_cold"), true);
                return ItemInteractionResult.CONSUME;
            }
            if (!player.getAbilities().instabuild) {
                player.setItemInHand(hand, net.minecraft.world.item.ItemUtils.createFilledResult(stack, player,
                    new ItemStack(bucket ? Items.BUCKET : Items.GLASS_BOTTLE)));
            }
            return ItemInteractionResult.CONSUME;
        }
        int burn = SaunaStoveBlockEntity.burnTime(stack);
        if (burn > 0) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            if (!stove.addFuel(burn)) {
                player.displayClientMessage(Component.translatable(KEY + "full"), true);
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.6f, 1.2f);
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof SaunaStoveBlockEntity stove) {
            player.displayClientMessage(stove.status((ServerLevel) level), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) && random.nextInt(8) == 0) {
            level.playLocalSound(pos.getX() + .5, pos.getY() + .4, pos.getZ() + .5, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, .7f, .9f + .2f * random.nextFloat(), false);
        }
    }
}
