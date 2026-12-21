package net.createhotsprings.bath;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** A sealed diffuser plate. The bath owns the water and determines the depth above each plate. */
public final class VibraBlock extends Block {
    public static final BooleanProperty ENABLED = BlockStateProperties.ENABLED;

    public VibraBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(ENABLED, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ENABLED);
    }

    public static boolean active(BlockState floor, double depth) {
        return depth > .002 && floor.getBlock() instanceof VibraBlock && floor.getValue(ENABLED);
    }

    /** Collect the horizontal union first, so two adjacent units never double the particle rate. */
    public static java.util.Set<BlockPos> bubblingColumns(Level level, BathSpoutBlockEntity spout, double surface) {
        var shape = spout.shape();
        var floor = new BlockPos.MutableBlockPos();
        java.util.Set<BlockPos> area = null;
        for (var cell : shape.columns()) {
            int bottom = shape.bottomY(cell);
            floor.set(cell.getX(), bottom - 1, cell.getZ());
            if (!active(level.getBlockState(floor), surface - bottom)) {
                continue;
            }
            if (area == null) {
                area = new java.util.HashSet<>();
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    area.add(cell.offset(dx, 0, dz));
                }
            }
        }
        if (area == null) {
            return java.util.Set.of();
        }
        area.retainAll(new java.util.HashSet<>(shape.columns()));
        area.removeIf(cell -> surface <= shape.bottomY(cell) + .002 || spout.covered(cell));
        return area;
    }

    static void bubble(Level level, BathSpoutBlockEntity spout, double surface) {
        var player = level.getNearestPlayer(spout.getBlockPos().getX(), surface, spout.getBlockPos().getZ(), 48, entity -> true);
        if (player == null) {
            spout.foamCells = java.util.Set.of();
            return;
        }
        var cells = bubblingColumns(level, spout, surface);
        spout.foamCells = cells;
        boolean sound = level.random.nextInt(5) == 0;
        for (var cell : cells) {
            double distance = player.distanceToSqr(cell.getX() + .5, surface, cell.getZ() + .5);
            if (distance > 576) {
                continue;
            }
            if (sound) {
                level.playLocalSound(cell.getX() + .5, surface, cell.getZ() + .5,
                    SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, .32f, .95f + level.random.nextFloat() * .25f, false);
                sound = false;
            }
            int bottom = spout.shape().bottomY(cell);
            int rate = distance < 100 ? Math.min(17, 240 / cells.size() + 1) : 3;
            for (int i = 0; i < rate; i++) {
                level.addParticle(net.createhotsprings.flow.ChannelEffects.VIBRA.get(),
                    cell.getX() + .1 + level.random.nextDouble() * .8, bottom + .001,
                    cell.getZ() + .1 + level.random.nextDouble() * .8, 0, surface, 0);
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            var next = state.cycle(ENABLED);
            level.setBlock(pos, next, UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .45f, next.getValue(ENABLED) ? .65f : .5f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
