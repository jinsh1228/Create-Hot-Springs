package net.createhotsprings.spa;

import com.mojang.serialization.MapCodec;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSAdvancements;
import net.createhotsprings.registry.HSSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The nozzles of a jet bath (ジェットバス), set into the wall of a bath. A pump inside sends the bath's own water out through two nozzles at the height of
 * the hips, and the stream draws air in with it. The amount of water in the bath does not change.
 */
public class JetNozzleBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<JetNozzleBlock> CODEC = simpleCodec(JetNozzleBlock::new);
    public static final BooleanProperty ENABLED = BlockStateProperties.ENABLED;
    /** The height of the nozzles in the block, and how far each stands from its middle. Keep in step with art/bath_attractions/generate.py. */
    public static final double NOZZLE_Y = 5.0 / 16;
    public static final double NOZZLE_X = 4.0 / 16;
    /** How far the stream of bubbles goes, and how far from the wall it still massages. */
    public static final double REACH = 2.5;
    public static final double MASSAGE = 2;
    /** The push at the nozzle in blocks per tick each tick. It is gone at {@link #REACH}. */
    private static final double PUSH = .006;

    public JetNozzleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ENABLED, true));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ENABLED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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

    /** Whether the jet blows: switched on, with its nozzles under water. */
    public static boolean blows(Level level, BathFittings.Jet jet, double surface) {
        var state = level.getBlockState(jet.pos());
        return state.getBlock() instanceof JetNozzleBlock && state.getValue(ENABLED) && surface > jet.pos().getY() + NOZZLE_Y + .1;
    }

    /** How far {@code point} lies out from the wall in front of the jet. */
    private static double out(BathFittings.Jet jet, double x, double z) {
        return (x - jet.pos().getX() - .5) * jet.facing().getStepX() + (z - jet.pos().getZ() - .5) * jet.facing().getStepZ() - .5;
    }

    private static AABB stream(BathFittings.Jet jet) {
        var mouth = new AABB(jet.pos().relative(jet.facing()));
        double more = REACH - 1;
        return mouth.expandTowards(jet.facing().getStepX() * more, 0, jet.facing().getStepZ() * more);
    }

    /** The stream pushes bathers gently away from the wall; one who sits or holds still against it stays. Runs every tick on both sides. */
    public static void push(Level level, BathSpoutBlockEntity bath) {
        var jets = bath.fittings().jets();
        if (jets.isEmpty()) {
            return;
        }
        double surface = bath.shape().surface(bath.water().amount());
        for (var jet : jets) {
            if (!blows(level, jet, surface)) {
                continue;
            }
            for (var body : level.getEntitiesOfClass(LivingEntity.class, stream(jet))) {
                if (body.isSpectator() || body.isPassenger() || body.isShiftKeyDown() || level.isClientSide && !body.isControlledByLocalInstance()
                    || body instanceof Player player && player.getAbilities().flying || bath.depth(body, surface) <= .1) {
                    continue;
                }
                double push = PUSH * Mth.clamp(1 - out(jet, body.getX(), body.getZ()) / REACH, 0, 1);
                body.setDeltaMovement(body.getDeltaMovement().add(jet.facing().getStepX() * push, 0, jet.facing().getStepZ() * push));
            }
        }
    }

    /** The massage for whoever is in the stream, for the last {@code ticks}. */
    public static void massage(ServerLevel level, BathSpoutBlockEntity bath, int ticks) {
        double surface = bath.shape().surface(bath.water().amount());
        for (var jet : bath.fittings().jets()) {
            if (!blows(level, jet, surface)) {
                continue;
            }
            for (var player : level.getEntitiesOfClass(Player.class, stream(jet))) {
                if (!player.isSpectator() && out(jet, player.getX(), player.getZ()) <= MASSAGE && bath.depth(player, surface) >= BathSpoutBlockEntity.FOOT_DEPTH) {
                    SpaState.knead(player, 0, ticks);
                    HSAdvancements.grant(player, HSAdvancements.JET_BATH);
                }
            }
        }
    }

    /** How white the water is at a point: a plume from the wall that widens, breaks at the surface a block out and thins away. */
    public static float foam(BathFittings.Jet jet, double x, double z) {
        double along = out(jet, x, z);
        double across = Math.abs((x - jet.pos().getX() - .5) * jet.facing().getStepZ() - (z - jet.pos().getZ() - .5) * jet.facing().getStepX());
        double half = .42 + .2 * along;
        if (along < 0 || along > REACH + .3 || across > half) {
            return 0;
        }
        double edge = 1 - across / half;
        double length = Math.min(1, .25 + along * 1.4) * Math.min(1, (REACH + .3 - along) / 1.3);
        return (float) (Math.min(1, edge * 1.7) * length);
    }

    /** Cells that may show foam in front of the jets that blow. */
    public static java.util.Set<BlockPos> foamCells(Level level, Iterable<BathFittings.Jet> jets, BathSpoutBlockEntity bath, double surface) {
        var cells = new java.util.HashSet<BlockPos>();
        int top = bath.shape().columns().getFirst().getY();
        for (var jet : jets) {
            if (!blows(level, jet, surface)) {
                continue;
            }
            for (int step = 1; step <= 3; step++) {
                for (int side = -1; side <= 1; side++) {
                    var cell = jet.pos().relative(jet.facing(), step).relative(jet.facing().getClockWise(), side).atY(top);
                    if (bath.shape().contains(cell.getX(), cell.getZ()) && surface > bath.shape().bottomY(cell) + .002 && !bath.covered(cell)) {
                        cells.add(cell);
                    }
                }
            }
        }
        return cells;
    }

    /** The bubbles that shoot out of both nozzles, and the sound. Called every four ticks on clients. */
    public static void bubble(Level level, BathSpoutBlockEntity bath, double surface) {
        for (var jet : bath.fittings().jets()) {
            double distance = ChannelEffects.distanceSquared.applyAsDouble(jet.pos());
            if (distance > 576 || !blows(level, jet, surface)) {
                continue;
            }
            var facing = jet.facing();
            var along = facing.getClockWise();
            double y = jet.pos().getY() + NOZZLE_Y;
            if (distance < 256) {
                ChannelEffects.audio.emit(level, new Vec3(jet.pos().getX() + .5 + facing.getStepX(), surface, jet.pos().getZ() + .5 + facing.getStepZ()),
                    ChannelEffects.WaterSound.BUBBLES, 1, 0, jet.pos().asLong());
            }
            var random = level.random;
            for (int side = -1; side <= 1; side += 2) {
                double x = jet.pos().getX() + .5 + facing.getStepX() * .56 + along.getStepX() * NOZZLE_X * side;
                double z = jet.pos().getZ() + .5 + facing.getStepZ() * .56 + along.getStepZ() * NOZZLE_X * side;
                int count = distance < 100 ? 18 : 5;
                for (int i = 0; i < count; i++) {
                    double speed = .1 + random.nextDouble() * .12;
                    double spread = (random.nextDouble() - .5) * .05;
                    level.addParticle(ChannelEffects.JET_BUBBLE.get(), x, y + (random.nextDouble() - .5) * .08, z,
                        facing.getStepX() * speed + along.getStepX() * spread, surface, facing.getStepZ() * speed + along.getStepZ() * spread);
                }
            }
        }
    }
}
