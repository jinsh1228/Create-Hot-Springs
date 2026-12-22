package net.createhotsprings.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** The fixed faucet of a washing place (カラン). Pushed, it runs for five seconds and stops by itself. The water is only for show. */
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
        if (!level.isClientSide) {
            boolean running = !state.getValue(OPEN);
            level.setBlock(pos, state.setValue(OPEN, running), UPDATE_ALL);
            if (running) {
                level.scheduleTick(pos, this, RUN_TICKS);
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, .3f, 1.5f);
            }
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .4f, running ? 1.1f : .8f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(OPEN)) {
            level.setBlock(pos, state.setValue(OPEN, false), UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .3f, .8f);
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
