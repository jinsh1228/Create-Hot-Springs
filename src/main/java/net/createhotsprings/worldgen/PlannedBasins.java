package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.Optional;

import net.createhotsprings.bath.BasinPlan;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.river.HotRiverPlan;
import net.createhotsprings.river.HotRivers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The basins that follow from the seed alone: the lakes, the heads of the hot rivers and the ponds of a hell valley. Their vents need not store
 * how they were dug, and those of older worlds can still look it up.
 */
public final class PlannedBasins {
    /** The basin at the head of a river reaches at most this many chunks from the chunk of its vent. */
    private static final int HEAD_REACH = 1;

    private PlannedBasins() { }

    /** The basin whose vent stands at a place, if one was planned there. */
    public static Optional<BasinPlan> at(ServerLevel level, BlockPos vent) {
        var chunk = new ChunkPos(vent);
        var lake = AlpinePool.covering(level, chunk).filter(site -> site.vent().equals(vent));
        if (lake.isPresent()) {
            return Optional.of(lake(lake.get()));
        }
        var rivers = HotRivers.plan(level, chunk);
        if (rivers.basin(chunk).filter(vent::equals).isPresent()) {
            return head(rivers, chunk, vent);
        }
        return HellValleys.at(level, vent.getX(), vent.getZ()).flatMap(valley -> valley.ponds().stream()
            .filter(pond -> pond.vent().equals(vent)).findFirst()).map(PlannedBasins::pond);
    }

    public static BasinPlan lake(AlpinePool.Site site) {
        var centre = site.centre();
        int reachX = (int) Math.ceil(site.radiusX() * 1.19) + 1;
        int reachZ = (int) Math.ceil(site.radiusZ() * 1.19) + 1;
        return plan(centre.getX(), centre.getZ(), Math.max(reachX, reachZ), centre.getY(), site::depth, SpringPool.Materials.of(site.region()).floor());
    }

    private static BasinPlan pond(HellValley.Pond pond) {
        return plan(pond.x(), pond.z(), (int) Math.ceil(pond.radius() * 1.3) + 1, pond.vent().getY(),
            (x, z) -> pond.water(x, z) ? pond.depth(pond.shore(x, z)) : 0,
            (pond.iron() ? HSBlocks.RUSTY_ROCK : HSBlocks.SILICA_ROCK).get());
    }

    @FunctionalInterface
    private interface Depth {
        int at(int x, int z);
    }

    private static BasinPlan plan(int x, int z, int reach, int y, Depth depth, Block lining) {
        var columns = new ArrayList<BlockPos>();
        var depths = new ArrayList<Integer>();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int deep = depth.at(x + dx, z + dz);
                if (deep > 0) {
                    columns.add(new BlockPos(x + dx, y, z + dz));
                    depths.add(deep);
                }
            }
        }
        return new BasinPlan(columns, depths.stream().mapToInt(Integer::intValue).toArray(), lining.defaultBlockState());
    }

    private static Optional<BasinPlan> head(HotRiverPlan rivers, ChunkPos chunk, BlockPos vent) {
        var columns = new ArrayList<BlockPos>();
        var depths = new ArrayList<Integer>();
        for (int cx = -HEAD_REACH; cx <= HEAD_REACH; cx++) {
            for (int cz = -HEAD_REACH; cz <= HEAD_REACH; cz++) {
                for (var column : rivers.columns(new ChunkPos(chunk.x + cx, chunk.z + cz))) {
                    // The next spring's basin may lie in the chunk beside this one.
                    if (column.kind() == HotRiverPlan.Kind.BASIN && column.surface() == vent.getY()
                            && Math.hypot(column.x() - vent.getX(), column.z() - vent.getZ()) < 8) {
                        columns.add(new BlockPos(column.x(), column.surface(), column.z()));
                        depths.add(column.surface() - column.floor());
                    }
                }
            }
        }
        return columns.isEmpty() ? Optional.empty()
            : Optional.of(new BasinPlan(columns, depths.stream().mapToInt(Integer::intValue).toArray(), Blocks.CALCITE.defaultBlockState()));
    }
}
