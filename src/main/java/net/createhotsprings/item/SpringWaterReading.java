package net.createhotsprings.item;

import java.util.Optional;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.ColdSpring;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.RiverPool;
import net.createhotsprings.river.RiverSprings;
import net.createhotsprings.river.StreamChunk;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.well.WellheadBlockEntity;
import net.createhotsprings.worldgen.AlpinePool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A read-only measurement of water. Virtual bath surfaces are tested before the first vanilla ray obstruction.
 *
 * @param source for a river pool, the spring that wells up into it; {@code spring} is that water as the river has thinned it
 */
public record SpringWaterReading(double kelvin, SpringData spring, Optional<SpringData> source) {
    public SpringWaterReading(double kelvin, SpringData spring) {
        this(kelvin, spring, Optional.empty());
    }

    public static Optional<SpringWaterReading> find(ServerLevel level, Player player) {
        var start = player.getEyePosition();
        var end = start.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        return find(level, start, hit.getLocation(), hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null);
    }

    /** The bath a player looks into, and where the look meets its water. */
    public record Surface(BathSpoutBlockEntity bath, Vec3 point) { }

    public static Optional<Surface> bath(ServerLevel level, Player player) {
        var start = player.getEyePosition();
        var end = start.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        return bath(level, start, hit.getLocation(), bath -> true);
    }

    /** The nearest water of a bath {@code wanted} allows between the two points. The endpoint must already be clipped against blocks and real fluids. */
    public static Optional<Surface> bath(ServerLevel level, Vec3 start, Vec3 end, java.util.function.Predicate<BathSpoutBlockEntity> wanted) {
        double nearest = start.distanceToSqr(end);
        Surface result = null;
        // A lake's inlet may be several chunks away from the water being pointed at.
        int radius = AlpinePool.MAX_WIDTH / 16 + 1;
        var origin = new ChunkPos(BlockPos.containing(start));
        var target = new ChunkPos(BlockPos.containing(end));
        int minX = (int) Math.floor(Math.min(start.x, end.x));
        int maxX = (int) Math.floor(Math.max(start.x, end.x));
        int minZ = (int) Math.floor(Math.min(start.z, end.z));
        int maxZ = (int) Math.floor(Math.max(start.z, end.z));
        for (int x = Math.min(origin.x, target.x) - radius; x <= Math.max(origin.x, target.x) + radius; x++) {
            for (int z = Math.min(origin.z, target.z) - radius; z <= Math.max(origin.z, target.z) + radius; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (!(entity instanceof BathSpoutBlockEntity bath) || !bath.shape().whole() || bath.water().isEmpty() || !wanted.test(bath)) {
                        continue;
                    }
                    var shape = bath.shape();
                    var water = bath.water();
                    if ((!shape.bounds().contains(start) && shape.bounds().clip(start, end).isEmpty()) || !shape.loaded(level)) {
                        continue;
                    }
                    // A river pool is real water: its surface is where the water blocks are, however full the account is.
                    double surface = bath.riverbed() ? shape.columns().getFirst().getY() + 1 : shape.surface(water.amount());
                    for (var column : shape.columns()) {
                        if (column.getX() < minX || column.getX() > maxX || column.getZ() < minZ || column.getZ() > maxZ) {
                            continue;
                        }
                        int bottom = shape.bottomY(column);
                        if (surface <= bottom || bath.covered(column)) {
                            continue;
                        }
                        var volume = new AABB(column.getX(), bottom, column.getZ(), column.getX() + 1, surface, column.getZ() + 1);
                        var point = volume.contains(start) ? Optional.of(start) : volume.clip(start, end);
                        if (point.isPresent() && start.distanceToSqr(point.get()) < nearest) {
                            nearest = start.distanceToSqr(point.get());
                            result = new Surface(bath, point.get());
                        }
                    }
                }
            }
        }
        return Optional.ofNullable(result);
    }

    /** The endpoint must already be clipped against blocks and real fluids. */
    public static Optional<SpringWaterReading> find(ServerLevel level, Vec3 start, Vec3 end, BlockPos hitBlock) {
        var seen = bath(level, start, end, bath -> bath.water().analysis().isPresent());
        if (seen.isPresent()) {
            var bath = seen.get().bath();
            if (bath.riverbed()) {
                return Optional.of(pool(level, bath));
            }
            var water = bath.water();
            return water.analysis().map(spring -> new SpringWaterReading(water.kelvin(), spring));
        }
        var falling = ColdSpring.pointed(level, start, end);
        if (falling.isPresent()) {
            var spring = ColdSpring.source(level, falling.get());
            return Optional.of(new SpringWaterReading(spring.sourceKelvin(), spring));
        }
        if (hitBlock != null && level.hasChunkAt(hitBlock)) {
            var river = level.getFluidState(hitBlock).is(Fluids.WATER) ? RiverPool.at(level, hitBlock) : Optional.<BathSpoutBlockEntity>empty();
            if (river.isPresent()) {
                return Optional.of(pool(level, river.get()));
            }
            if (level.getBlockState(hitBlock).is(HSBlocks.HOT_STREAM.get())) {
                return StreamChunk.at(level, hitBlock).flatMap(water -> water.reach(hitBlock))
                    .map(reach -> new SpringWaterReading(reach.kelvin(), reach.water()));
            }
            var entity = level.getBlockEntity(hitBlock);
            if (entity instanceof BathSpoutBlockEntity seep && seep.lead() != seep) {
                entity = seep.lead();
            }
            if (entity instanceof BathSpoutBlockEntity bath && bath.shape().whole() && bath.shape().loaded(level)) {
                if (bath.riverbed()) {
                    return Optional.of(pool(level, bath));
                }
                return bath.water().analysis().map(spring -> new SpringWaterReading(bath.water().kelvin(), spring));
            }
            if (entity instanceof ChannelEntity channel && !channel.covered()) {
                return channel.measuredSpring().map(spring -> new SpringWaterReading(channel.kelvin(), spring));
            }
            if (entity instanceof NozzleEntity nozzle && nozzle.kind() == NozzleBlock.Kind.SPRING) {
                return Optional.of(ColdSpring.source(level, hitBlock)).map(spring -> new SpringWaterReading(spring.sourceKelvin(), spring));
            }
            if (entity instanceof WellheadBlockEntity well) {
                return well.flowingSource().map(source -> new SpringWaterReading(
                    SpringSources.get(level).outletKelvin(new ChunkPos(hitBlock), source), source.data()));
            }
            return river(level, hitBlock);
        }
        return Optional.empty();
    }

    /** The water of a river pool. Just after it has been dammed it is still the river's, with the spring yet to rise into it. */
    private static SpringWaterReading pool(ServerLevel level, BathSpoutBlockEntity pool) {
        var source = RiverSprings.spring(level, pool.getBlockPos());
        var water = pool.water();
        return new SpringWaterReading(water.isEmpty() ? RiverSprings.riverKelvin(level, pool.getBlockPos()) : water.kelvin(),
            water.analysis().orElse(source), Optional.of(source));
    }

    /**
     * Water that no pool holds, over or beside hot gravel, or just outside the gap of a pool: warmer the nearer. Hot gravel that lies bare in a
     * hole with no pool to it, too large or too deep to be one, is read as the spring itself.
     */
    private static Optional<SpringWaterReading> river(ServerLevel level, BlockPos at) {
        boolean gravel = level.getBlockState(at).is(HSBlocks.HOT_SPRING_GRAVEL.get());
        if (!level.getFluidState(at).is(Fluids.WATER) && !gravel) {
            return Optional.empty();
        }
        int range = RiverPool.PLUME_RANGE;
        double river = RiverSprings.riverKelvin(level, at);
        SpringWaterReading warmest = null;
        for (var pos : BlockPos.betweenClosed(at.offset(-range, -range, -range), at.offset(range, 0, range))) {
            if (pos.distSqr(at) >= range * range || !level.hasChunkAt(pos) || !level.getBlockState(pos).is(HSBlocks.HOT_SPRING_GRAVEL.get())
                || !(level.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath) || !(bath.openToRiver() || pos.equals(at))) {
                continue;
            }
            var spring = RiverSprings.spring(level, pos);
            double kelvin = gravel && !bath.openToRiver() ? spring.sourceKelvin() : RiverPool.plume(spring.sourceKelvin(), river, Math.sqrt(pos.distSqr(at)));
            if (warmest == null || kelvin > warmest.kelvin()) {
                warmest = new SpringWaterReading(kelvin, spring);
            }
        }
        // What runs out of a pool through its gap warms the river outside it.
        for (var side : Direction.Plane.HORIZONTAL) {
            for (int distance = 1; distance < range; distance++) {
                var next = at.relative(side, distance);
                if (!level.hasChunkAt(next) || !level.getFluidState(next).is(Fluids.WATER)) {
                    break;
                }
                var pool = RiverPool.at(level, next).filter(found -> found.riverInlet() > 0 && !found.water().isEmpty());
                if (pool.isEmpty()) {
                    continue;
                }
                double kelvin = RiverPool.plume(pool.get().water().kelvin(), river, distance);
                if (kelvin > river && (warmest == null || kelvin > warmest.kelvin())) {
                    warmest = new SpringWaterReading(kelvin, pool.get().water().analysis()
                        .orElseGet(() -> RiverSprings.spring(level, pool.get().getBlockPos())));
                }
                break;
            }
        }
        return Optional.ofNullable(warmest);
    }
}
