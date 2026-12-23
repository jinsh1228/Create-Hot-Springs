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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A read-only measurement of water. Virtual bath surfaces are tested before the first vanilla ray obstruction. */
public record SpringWaterReading(double kelvin, SpringData spring) {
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
                    double surface = shape.surface(water.amount());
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
            var water = seen.get().bath().water();
            return water.analysis().map(spring -> new SpringWaterReading(water.kelvin(), spring));
        }
        var falling = ColdSpring.pointed(level, start, end);
        if (falling.isPresent()) {
            var spring = ColdSpring.source(level, falling.get());
            return Optional.of(new SpringWaterReading(spring.sourceKelvin(), spring));
        }
        if (hitBlock != null && level.hasChunkAt(hitBlock)) {
            if (level.getBlockState(hitBlock).is(HSBlocks.HOT_STREAM.get())) {
                return StreamChunk.at(level, hitBlock).flatMap(water -> water.reach(hitBlock))
                    .map(reach -> new SpringWaterReading(reach.kelvin(), reach.water()));
            }
            var entity = level.getBlockEntity(hitBlock);
            if (entity instanceof BathSpoutBlockEntity seep && seep.lead() != seep) {
                entity = seep.lead();
            }
            if (entity instanceof BathSpoutBlockEntity bath && bath.shape().whole() && bath.shape().loaded(level)) {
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

    /** River water over or beside hot gravel that nothing holds back: warmer the nearer the gravel. */
    private static Optional<SpringWaterReading> river(ServerLevel level, BlockPos at) {
        if (!level.getFluidState(at).is(Fluids.WATER) && !level.getBlockState(at).is(HSBlocks.HOT_SPRING_GRAVEL.get())) {
            return Optional.empty();
        }
        double nearest = Double.MAX_VALUE;
        BlockPos seep = null;
        int range = RiverPool.PLUME_RANGE;
        for (var pos : BlockPos.betweenClosed(at.offset(-range, -range, -range), at.offset(range, 0, range))) {
            if (pos.distSqr(at) < nearest && level.hasChunkAt(pos) && level.getBlockState(pos).is(HSBlocks.HOT_SPRING_GRAVEL.get())
                && level.getBlockEntity(pos) instanceof BathSpoutBlockEntity bath && bath.openToRiver()) {
                nearest = pos.distSqr(at);
                seep = pos.immutable();
            }
        }
        if (seep == null || nearest >= range * range) {
            return Optional.empty();
        }
        var spring = RiverSprings.spring(level, seep);
        return Optional.of(new SpringWaterReading(RiverPool.plume(spring.sourceKelvin(), RiverSprings.riverKelvin(level, seep), Math.sqrt(nearest)), spring));
    }
}
