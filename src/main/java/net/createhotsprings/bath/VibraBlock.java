package net.createhotsprings.bath;

import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.BlockPos;
import net.createhotsprings.flow.ChannelEffects;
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
    public static java.util.Map<BlockPos, java.util.List<BlockPos>> bubblingColumns(Level level, BathSpoutBlockEntity spout, double surface) {
        var shape = spout.shape();
        var floor = new BlockPos.MutableBlockPos();
        java.util.Map<BlockPos, java.util.List<BlockPos>> area = null;
        for (var cell : shape.columns()) {
            int bottom = shape.bottomY(cell);
            floor.set(cell.getX(), bottom - 1, cell.getZ());
            if (!active(level.getBlockState(floor), surface - bottom)) {
                continue;
            }
            if (area == null) {
                area = new java.util.HashMap<>();
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    area.computeIfAbsent(cell.offset(dx, 0, dz), key -> new java.util.ArrayList<>()).add(cell);
                }
            }
        }
        if (area == null) {
            return java.util.Map.of();
        }
        area.keySet().retainAll(new java.util.HashSet<>(shape.columns()));
        area.keySet().removeIf(cell -> surface <= shape.bottomY(cell) + .002 || spout.covered(cell));
        return area;
    }

    /** Nearest active plate controls both the surface and the particle density. */
    public static float density(java.util.List<BlockPos> jets, BlockPos cell, float u, float v) {
        float nearest = 6.25f;
        for (var jet : jets) {
            float dx = (cell.getX() - jet.getX()) + u - .5f;
            float dz = (cell.getZ() - jet.getZ()) + v - .5f;
            nearest = Math.min(nearest, dx * dx + dz * dz);
        }
        float f = Math.min(1, (6.25f - nearest) / 4);
        return f * f * (3 - 2 * f);
    }

    static void bubble(Level level, BathSpoutBlockEntity spout, double surface) {
        var player = level.getNearestPlayer(spout.getBlockPos().getX(), surface, spout.getBlockPos().getZ(), 48, entity -> true);
        if (player == null) {
            spout.foamCells = java.util.Map.of();
            spout.foamJets = java.util.List.of();
            return;
        }
        var cells = bubblingColumns(level, spout, surface);
        spout.foamCells = cells;
        spout.foamJets = spout.fittings().jets().stream().filter(jet -> net.createhotsprings.spa.JetNozzleBlock.blows(level, jet, surface)).toList();
        if (!spout.foamJets.isEmpty()) {
            // Cells only the jets reach have no plate of their own.
            var foam = new java.util.HashMap<>(cells);
            for (var cell : net.createhotsprings.spa.JetNozzleBlock.foamCells(level, spout.foamJets, spout, surface)) {
                foam.putIfAbsent(cell, java.util.List.of());
            }
            spout.foamCells = foam;
        }

        for (var cell : cells.keySet()) {
            double distance = player.distanceToSqr(cell.getX() + .5, surface, cell.getZ() + .5);
            if (distance > 576) {
                continue;
            }
            if (distance < 256 && cells.get(cell).contains(cell)) {
                ChannelEffects.audio.emit(level, new net.minecraft.world.phys.Vec3(cell.getX() + .5, surface + .04, cell.getZ() + .5),
                    ChannelEffects.WaterSound.BUBBLES, 1, 0, cell.asLong());
            }
            int bottom = spout.shape().bottomY(cell);
            int rate = distance < 100 ? Math.min(17, 240 / cells.size() + 1) : 3;
            rate = level.random.nextInt(rate + 1) + rate / 2;
            for (int i = 0; i < rate; i++) {
                float u = level.random.nextFloat(), v = level.random.nextFloat();
                if (level.random.nextFloat() >= density(cells.get(cell), cell, u, v)) {
                    continue;
                }
                level.addParticle(net.createhotsprings.flow.ChannelEffects.VIBRA.get(),
                    cell.getX() + u, bottom + .001,
                    cell.getZ() + v, 0, surface, 0);
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            var next = state.cycle(ENABLED);
            level.setBlock(pos, next, UPDATE_ALL);
            level.playSound(null, pos, next.getValue(ENABLED) ? HSSounds.BUTTON_ON.get() : HSSounds.BUTTON_OFF.get(), SoundSource.BLOCKS, .45f, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
