package net.createhotsprings.bath;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Routes floating fruit through uncovered water to the open, straight sections of the rim. */
public final class YuzuFlow {
    private record Route(BlockPos next, BathSpoutBlockEntity.SpillEdge edge, int distance) {}

    private final Map<BlockPos, Route> routes = new HashMap<>();
    private final Map<BlockPos, List<BathSpoutBlockEntity.SpillEdge>> exits = new HashMap<>();
    private final int y;

    public static List<BathSpoutBlockEntity.SpillEdge> openEdges(BathSpoutBlockEntity bath) {
        var edges = new ArrayList<BathSpoutBlockEntity.SpillEdge>();
        var level = bath.getLevel();
        if (level == null || bath.spillEdges().isEmpty()) {
            return edges;
        }
        int y = (int) Math.floor(bath.rimY() + .001);
        for (var edge : bath.rim()) {
            var wall = edge.wall().atY(y);
            var inside = wall.relative(edge.side().getOpposite());
            var outside = wall.relative(edge.side());
            if (clear(bath, inside) && clear(bath, wall) && clear(bath, outside)) {
                edges.add(edge);
            }
        }
        return edges;
    }

    private static boolean clear(BathSpoutBlockEntity bath, BlockPos pos) {
        var level = bath.getLevel();
        return level.hasChunkAt(pos) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    public YuzuFlow(BathSpoutBlockEntity bath, List<BathSpoutBlockEntity.SpillEdge> edges) {
        y = (int) Math.floor(bath.rimY() + .001);
        var queue = new ArrayDeque<BlockPos>();
        for (var edge : edges) {
            var inside = edge.wall().atY(y).relative(edge.side().getOpposite());
            exits.computeIfAbsent(inside, k -> new ArrayList<>()).add(edge);
            if (routes.putIfAbsent(inside, new Route(null, edge, 0)) == null) {
                queue.add(inside);
            }
        }
        while (!queue.isEmpty()) {
            var cell = queue.remove();
            var route = routes.get(cell);
            for (var direction : Direction.Plane.HORIZONTAL) {
                var neighbor = cell.relative(direction);
                if (!routes.containsKey(neighbor) && bath.shape().contains(neighbor.getX(), neighbor.getZ())
                        && clear(bath, neighbor)) {
                    routes.put(neighbor, new Route(cell, route.edge(), route.distance() + 1));
                    queue.add(neighbor);
                }
            }
        }
    }

    private BlockPos cell(double x, double z) {
        return BlockPos.containing(x, y, z);
    }

    private BathSpoutBlockEntity.SpillEdge closestExit(BlockPos cell, double x, double z) {
        BathSpoutBlockEntity.SpillEdge closest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (var edge : exits.get(cell)) {
            double d = edgeDistance(edge, x, z);
            if (d < distance) {
                closest = edge;
                distance = d;
            }
        }
        return closest;
    }

    private static double edgeDistance(BathSpoutBlockEntity.SpillEdge edge, double x, double z) {
        var side = edge.side();
        double boundaryX = edge.wall().getX() + .5 - side.getStepX() * .5;
        double boundaryZ = edge.wall().getZ() + .5 - side.getStepZ() * .5;
        return Math.abs((x - boundaryX) * side.getStepX() + (z - boundaryZ) * side.getStepZ());
    }

    public double distance(Vec3 point) {
        var cell = cell(point.x, point.z);
        var route = routes.get(cell);
        if (route == null) {
            return Double.POSITIVE_INFINITY;
        }
        if (route.next() == null) {
            return edgeDistance(closestExit(cell, point.x, point.z), point.x, point.z);
        }
        return route.distance() + Math.hypot(point.x - route.next().getX() - .5, point.z - route.next().getZ() - .5);
    }

    /** Water-cell centers followed by the rim and its outer lip. */
    public List<Vec3> path(double x, double z) {
        var cell = cell(x, z);
        var route = routes.get(cell);
        if (route == null) {
            return List.of();
        }
        var path = new ArrayList<Vec3>();
        if (route.next() != null) {
            path.add(Vec3.atCenterOf(cell));
        }
        while (route.next() != null) {
            cell = route.next();
            path.add(Vec3.atCenterOf(cell));
            route = routes.get(cell);
        }
        var edge = path.isEmpty() ? closestExit(cell, x, z) : route.edge();
        var wall = Vec3.atCenterOf(edge.wall());
        if (path.isEmpty()) {
            double offsetX = edge.side().getStepX() == 0 ? Math.clamp(x - wall.x, -.34, .34) : 0;
            double offsetZ = edge.side().getStepZ() == 0 ? Math.clamp(z - wall.z, -.34, .34) : 0;
            wall = wall.add(offsetX, 0, offsetZ);
        }
        path.add(wall);
        path.add(wall.add(edge.side().getStepX() * .65, 0, edge.side().getStepZ() * .65));
        return path;
    }
}
