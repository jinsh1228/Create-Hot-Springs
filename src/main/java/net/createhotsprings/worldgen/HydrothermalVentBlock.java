package net.createhotsprings.worldgen;

import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class HydrothermalVentBlock extends Block {
    public static final IntegerProperty HEAT = IntegerProperty.create("heat", 1, 6);

    public HydrothermalVentBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HEAT, 4));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HEAT);
    }

    public static int celsius(BlockState state) {
        return 50 + 50 * state.getValue(HEAT);
    }

    public static boolean open(LevelAccessor level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER)
            && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide && open(level, pos.above())) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos adjacent) {
        if (direction == Direction.UP && !level.isClientSide() && open(level, adjacent)) {
            level.scheduleTick(pos, this, 1);
        }
        return state;
    }

    /** Approximate mixing with cold seawater. The rising plume carries heat farther upward. */
    public static double temperature(int source, double dx, double dy, double dz) {
        double vertical = dy > 0 ? dy * .155 : dy * 1.6;
        double distance = Math.sqrt(dx * dx + vertical * vertical + dz * dz);
        return 10 + (source - 10) * Math.max(0, 1 - distance / 5.5);
    }

    private static boolean connected(ServerLevel level, Vec3 from, Vec3 to) {
        int steps = (int) Math.ceil(from.distanceTo(to) * 4);
        var cell = new BlockPos.MutableBlockPos();
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            cell.set(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t, from.z + (to.z - from.z) * t);
            if (!level.hasChunkAt(cell) || !open(level, cell)) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!open(level, pos.above())) {
            return;
        }
        level.scheduleTick(pos, this, 20);
        Vec3 start = Vec3.atBottomCenterOf(pos.above()).add(0, .1, 0);
        // A zero-count packet passes the heat level as the Y parameter to one client emitter.
        level.sendParticles(ChannelEffects.JET.get(), start.x, start.y, start.z, 0, 0, state.getValue(HEAT), 0, 1);
        AABB range = new AABB(start, start).inflate(5.5, 3.5, 5.5).expandTowards(0, 32, 0);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, range, e -> e.isAlive() && !e.isSpectator())) {
            Vec3 point = entity.getBoundingBox().getCenter();
            double heat = temperature(celsius(state), point.x - start.x, point.y - start.y, point.z - start.z);
            if (heat >= 44 && connected(level, start, point)) {
                var scald = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(HSMobEffects.SCALD);
                if (entity.hurt(new DamageSource(scald), (float) (1 + (heat - 44) / 25))
                        && entity instanceof net.minecraft.world.entity.player.Player player) {
                    net.createhotsprings.registry.HSAdvancements.grant(player, "hydrothermal_vent");
                }
            }
        }
    }
}
