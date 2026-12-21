package net.createhotsprings.sauna;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.phys.BlockHitResult;

/**
 * The sauna stove (サウナストーブ): an iron firebox under a pile of stones. Fuel in the firebox heats the stones and, through them, the
 * enclosed room around it ({@link SaunaRoom}); water thrown on hot stones (löyly) makes steam.
 */
public class SaunaStoveBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<SaunaStoveBlock> CODEC = simpleCodec(SaunaStoveBlock::new);
    public static final BooleanProperty LIT = BooleanProperty.create("lit");
    private static final String KEY = CreateHotSprings.MOD_ID + ".sauna.";

    public SaunaStoveBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    /** The firebox door faces the player. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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
        if (bottle || bucket) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            if (!stove.loyly(bucket ? SaunaStoveBlockEntity.BUCKET_HUMIDITY : SaunaStoveBlockEntity.BOTTLE_HUMIDITY, (ServerLevel) level)) {
                player.displayClientMessage(Component.translatable(KEY + "stones_cold"), true);
                return ItemInteractionResult.CONSUME;
            }
            if (!player.getAbilities().instabuild) {
                player.setItemInHand(hand, net.minecraft.world.item.ItemUtils.createFilledResult(stack, player,
                    new ItemStack(bucket ? Items.BUCKET : Items.GLASS_BOTTLE)));
            }
            return ItemInteractionResult.CONSUME;
        }
        int burn = stack.isEmpty() || stack.hasCraftingRemainingItem() ? 0 : stack.getBurnTime(RecipeType.SMELTING);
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
            player.displayClientMessage(stove.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) && random.nextInt(6) == 0) {
            level.addParticle(ParticleTypes.SMOKE, pos.getX() + .5 + (random.nextDouble() - .5) * .5, pos.getY() + 1.02,
                pos.getZ() + .5 + (random.nextDouble() - .5) * .5, 0, .03, 0);
        }
    }
}
