package net.createhotsprings.bath;

import java.util.Optional;

import com.mojang.serialization.MapCodec;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.block.YuokeBlock;
import net.createhotsprings.item.CloudyMineralItem;
import net.createhotsprings.item.HotSpringBucketItem;
import net.createhotsprings.item.YuokeItem;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The bath's spout: one block of the rim, level with the water, facing into the bath. Pipes on its back, sides and top pour into the bath.
 */
public class BathSpoutBlock extends BaseEntityBlock {
    public static final MapCodec<BathSpoutBlock> CODEC = simpleCodec(BathSpoutBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final String KEY = CreateHotSprings.MOD_ID + ".bath.";

    public BathSpoutBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** The side its water comes out of. */
    public Direction mouth(BlockState state) {
        return state.getValue(FACING);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** It faces whoever places it, so it is placed from inside the bath to face into it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return HSBlockEntities.BATH_SPOUT.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, HSBlockEntities.BATH_SPOUT.get(), (world, pos, tickState, spout) -> {
            if (spout.shape().whole() && !spout.water().isEmpty()
                    && (!world.isClientSide || net.createhotsprings.flow.ChannelEffects.boundsDistanceSquared.applyAsDouble(spout.shape().bounds()) <= 64 * 64)) {
                SpringDrag.apply(world, spout.shape(), spout.water().amount());
                net.createhotsprings.spa.JetNozzleBlock.push(world, spout);
            }
            // The time of the world stands still while a Ponder scene is open.
            int beat = world.isClientSide ? spout.beat(world) : 0;
            if (world.isClientSide && beat % 2 == 0 && spout.spillRate() > 0) {
                net.createhotsprings.flow.ChannelEffects.bathSpill(world, spout);
            }
            if (!world.isClientSide) {
                spout.serverTick();
            } else if (beat % 4 == 0 && spout.shape().whole() && !spout.water().isEmpty()) {
                if (net.createhotsprings.flow.ChannelEffects.boundsDistanceSquared.applyAsDouble(spout.shape().bounds()) > 36 * 36) {
                    return;
                }
                var columns = spout.shape().columns();
                double surface = spout.shape().surface(spout.water().amount());
                net.createhotsprings.flow.ChannelEffects.localMist.accept(spout, surface);
                if (!spout.vent()) {
                    VibraBlock.bubble(world, spout, surface);
                    net.createhotsprings.spa.JetNozzleBlock.bubble(world, spout, surface);
                    net.createhotsprings.spa.ElectricBath.sparkle(world, spout, surface);
                }
                if (spout.vent() || !spout.shape().mouths().isEmpty()) {
                    net.createhotsprings.flow.VentEffects.tick(world, spout, surface);
                }
                int samples = Math.min(columns.size() > 256 ? 0 : 20, (columns.size() + 4) / 5);
                for (int i = 0; i < samples; i++) {
                    var cell = columns.get(world.random.nextInt(columns.size()));
                    if (surface > spout.shape().bottomY(cell) && !spout.covered(cell)) {
                        net.createhotsprings.flow.ChannelEffects.mist(world, cell, surface, spout.water().kelvin(),
                            .68 * Math.min(1, columns.size() / 5.0), world.random, spout.vent());
                    }
                }
            }
        });
    }

    /** Sneaking with an empty hand sets the bath as a foot bath, or back; only a one-deep bath can be one. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || !(level.getBlockEntity(pos) instanceof BathSpoutBlockEntity spout)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (spout.shape().whole() && spout.shape().depth() != 1) {
            player.displayClientMessage(Component.translatable(KEY + "foot_bath.too_deep"), true);
            return InteractionResult.CONSUME;
        }
        boolean next = !spout.footBath();
        spout.setFootBath(next);
        player.displayClientMessage(Component.translatable(KEY + (next ? "foot_bath.on" : "foot_bath.off")), true);
        level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8f, 1.2f);
        return InteractionResult.CONSUME;
    }

    /**
     * A bucket is emptied into the bath or filled from it; a glass bottle takes a sample of the bath water; an analysis sheet of the bath's main spring is posted; a yunohana of any kind is stirred into the
     * water.
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        var bucket = HotSpringBucketItem.contents(stack);
        if (!bucket.isEmpty() && level.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            if (bath.pour(bucket, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) > 0) {
                HotSpringBucketItem.emptied(level, pos, player, hand);
            }
            return ItemInteractionResult.CONSUME;
        }
        if (stack.is(Items.BUCKET) && level.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath && HotSpringBucketItem.fills(bath)) {
            if (!level.isClientSide) {
                HotSpringBucketItem.fillFrom(level, bath, player, hand);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.getItem() instanceof CloudyMineralItem mineral && level.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath) {
            if (level instanceof ServerLevel server) {
                mineral.stir(server, player, stack, bath, hit.getLocation());
                return ItemInteractionResult.CONSUME;
            }
            return ItemInteractionResult.SUCCESS;
        }
        if (stack.is(HSItems.YUOKE.get()) && YuokeItem.water(stack) == YuokeBlock.Water.NONE
                && level.getBlockEntity(pos) instanceof BathSpoutBlockEntity tub && tub.shape().whole() && !tub.water().isEmpty()) {
            YuokeItem.fillFrom(level, player, stack, tub.water().kelvin());
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        boolean bottle = stack.is(Items.GLASS_BOTTLE);
        boolean sheet = stack.is(HSItems.ANALYSIS_SHEET.get());
        if (!bottle && !sheet || !(level.getBlockEntity(pos) instanceof BathSpoutBlockEntity spout)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        var analysis = spout.shape().whole() ? spout.water().analysis() : Optional.<SpringData>empty();
        if (analysis.isEmpty()) {
            player.displayClientMessage(Component.translatable(KEY + "no_spring_water"), true);
            return ItemInteractionResult.CONSUME;
        }
        if (bottle) {
            var sample = new ItemStack(HSItems.HOT_SPRING_SAMPLE.get());
            sample.set(HSComponents.SPRING.get(), analysis.get());
            // The sample carries what the bath water was like, so drinking it tells murky or rotten water from fresh.
            var treatment = spout.water().stack(1).get(HSComponents.TREATMENT.get());
            if (treatment != null) {
                sample.set(HSComponents.TREATMENT.get(), treatment);
            }
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, sample));
            level.playSound(null, pos, HSSounds.SAMPLE_BOTTLE.get(), SoundSource.BLOCKS, 1.0f, 1.0f);
            return ItemInteractionResult.CONSUME;
        }
        var posted = stack.get(HSComponents.SPRING.get());
        var main = analysis.get();
        if (posted == null || !posted.dimension().equals(main.dimension()) || posted.chunkX() != main.chunkX() || posted.chunkZ() != main.chunkZ()) {
            player.displayClientMessage(Component.translatable(KEY + "other_spring"), true);
            return ItemInteractionResult.CONSUME;
        }
        spout.post(posted);
        player.displayClientMessage(Component.translatable(KEY + "posted"), true);
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 1.0f);
        return ItemInteractionResult.CONSUME;
    }

    /** Steam over warm water, more the hotter it is; bubbles over carbon dioxide water, flakes of sulfur over sulfur water, a smell over rotten water. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof BathSpoutBlockEntity spout) || !spout.shape().whole() || spout.water().isEmpty()) {
            return;
        }
        var columns = spout.shape().columns();
        double surface = spout.shape().surface(spout.water().amount());
        var conditions = spout.conditions();
        if (conditions.has(SpringType.CARBON_DIOXIDE) || conditions.has(SpringType.SULFUR)) {
            var column = columns.get(random.nextInt(columns.size()));
            if (surface <= spout.shape().bottomY(column)) return;
            var particle = conditions.has(SpringType.SULFUR) ? ParticleTypes.WHITE_ASH : ParticleTypes.BUBBLE_POP;
            level.addParticle(particle, column.getX() + random.nextDouble(), surface + 0.02, column.getZ() + random.nextDouble(), 0, 0.01, 0);
        }
        // A foul smell rises from rotten water.
        if (conditions.rotten() && random.nextInt(3) == 0) {
            var column = columns.get(random.nextInt(columns.size()));
            if (surface <= spout.shape().bottomY(column)) return;
            level.addParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, ROTTEN_SMELL), column.getX() + random.nextDouble(),
                surface + 0.1, column.getZ() + random.nextDouble(), 0, 0.03, 0);
        }
    }

    /** The colour of the smell over rotten water. */
    private static final int ROTTEN_SMELL = 0xFF6B7A2E;

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos, boolean moving) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, moving);
        if (level.getBlockEntity(pos) instanceof BathSpoutBlockEntity spout) {
            spout.requestCheck();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof BathSpoutBlockEntity spout) {
            spout.broken();
        }
        super.onRemove(state, level, pos, newState, moving);
    }
}
