package net.createhotsprings.decor;

import net.createhotsprings.bath.BathWater;
import net.createhotsprings.block.YuokeBlock;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.item.YuokeItem;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;

/** The fixed faucet of a washing place (カラン). Pushed, it runs for five seconds and stops by itself. The water is only for show, but fills a bath pail. */
public class FaucetBlock extends DecorBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final int RUN_TICKS = 100;

    public FaucetBlock(Properties properties) {
        super(properties, box(2, 7, 7, 14, 12, 16));
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            boolean running = !state.getValue(OPEN);
            level.setBlock(pos, state.setValue(OPEN, running), UPDATE_ALL);
            if (running) {
                if (server.getBlockTicks().hasScheduledTick(pos, this)) {
                    server.getBlockTicks().clearArea(new BoundingBox(pos));
                }
                level.scheduleTick(pos, this, RUN_TICKS);
                level.blockEvent(pos, this, 1, 0);
                YuokeBlock.fillFromAbove(level, pos.below());
            }
            level.playSound(null, pos, running ? HSSounds.TAP_OPEN.get() : HSSounds.TAP_CLOSE.get(), SoundSource.BLOCKS, .4f, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A pail held to the faucet fills, and the faucet runs. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (!held.is(HSItems.YUOKE.get()) || YuokeItem.water(held) != YuokeBlock.Water.NONE) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            if (!state.getValue(OPEN)) {
                useWithoutItem(state, level, pos, player, hit);
            }
            YuokeItem.fillFrom(level, player, held, BathWater.PLAIN_WATER_SOURCE_KELVIN);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int event, int data) {
        if (event != 1) {
            return false;
        }
        if (level.isClientSide) {
            ChannelEffects.fixtureAudio.play(level, pos, HSSounds.TAP_RUN.get(), .3f);
        }
        return true;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(OPEN)) {
            level.setBlock(pos, state.setValue(OPEN, false), UPDATE_ALL);
            level.playSound(null, pos, HSSounds.TAP_CLOSE.get(), SoundSource.BLOCKS, .3f, 1);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(OPEN)) {
            var front = state.getValue(FACING);
            double x = pos.getX() + .5 - front.getStepX() * .06;
            double z = pos.getZ() + .5 - front.getStepZ() * .06;
            for (int i = 0; i < 4; i++) {
                level.addParticle(ParticleTypes.SPLASH, x + random.nextGaussian() * .06, pos.getY() + .05, z + random.nextGaussian() * .06, 0, .02, 0);
            }
        }
    }
}
