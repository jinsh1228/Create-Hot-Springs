package net.createhotsprings.flow;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.flow.AcousticTrace.Path;
import net.createhotsprings.flow.FallAcoustics.Column;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Samples share one encounter with the ear. They never start extra copies of the recording. */
public final class WaterSurface {
    public record Point(Vec3 at, double weight) { }
    public record Sound(float gain, float high, Vec3 centre, float radius, float indirect) { }

    private final List<Point> points;
    private final Path[] paths;
    private final boolean waterfall;
    private Vec3 listener;
    private Sound sound;

    private WaterSurface(List<Point> points, boolean waterfall) {
        this.points = points;
        this.paths = new Path[points.size()];
        this.waterfall = waterfall;
    }

    public static WaterSurface fall(Column near, List<Column> columns) {
        Column edge = null;
        int width = 0;
        for (var column : columns) {
            int dx = column.x() - near.x();
            int dz = column.z() - near.z();
            int squared = dx * dx + dz * dz;
            if (squared > 0 && squared <= 64 && (edge == null || squared > width || squared == width && column.key() < edge.key())) {
                edge = column;
                width = squared;
            }
        }
        var points = new ArrayList<Point>(5);
        sample(points, near, 3);
        if (edge != null) {
            sample(points, edge, 2);
        }
        return new WaterSurface(points, true);
    }

    private static void sample(List<Point> points, Column column, int limit) {
        int count = Math.min(limit, column.height());
        double weight = column.body() * column.height() / count;
        for (int i = 0; i < count; i++) {
            double t = count == 1 ? .5 : i / (count - 1.0);
            if (limit == 2) {
                t = .22 + .56 * t;
            }
            double y = column.bottom() + .5 + t * (column.height() - 1);
            points.add(new Point(new Vec3(column.x() + .5, y, column.z() + .5), weight));
        }
    }

    public static WaterSurface jet(Vec3 at, Vec3 end) {
        if (at.distanceToSqr(end) < 1) {
            return null;
        }
        return new WaterSurface(List.of(new Point(at, .55), new Point(at.lerp(end, .45), .3),
            new Point(at.lerp(end, .85), .15)), false);
    }

    public List<Point> points() {
        return points;
    }

    public void receive(int index, Path path) {
        if (paths[index] != path) {
            paths[index] = path;
            listener = null;
        }
    }

    public Sound heard(Vec3 ear) {
        if (listener != null && listener.distanceToSqr(ear) < .04) {
            return sound;
        }
        listener = ear;
        double total = 0;
        double power = 0;
        double treble = 0;
        double indirect = 0;
        double x = 0;
        double y = 0;
        double z = 0;
        double spread = 0;
        Vec3 origin = points.getFirst().at();
        for (int i = 0; i < points.size(); i++) {
            var path = paths[i];
            if (path == null) {
                continue;
            }
            var point = points.get(i);
            var at = point.at();
            double weight = point.weight() / (16 + ear.distanceToSqr(at));
            double energy = weight * path.gain() * path.gain();
            total += weight;
            power += energy;
            treble += energy * path.high() * path.high();
            if (path.turn() != null) {
                indirect += energy;
                at = at.lerp(path.turn(), .6);
            }
            double dx = at.x - origin.x;
            double dy = at.y - origin.y;
            double dz = at.z - origin.z;
            x += energy * dx;
            y += energy * dy;
            z += energy * dz;
            spread += energy * (dx * dx + dy * dy + dz * dz);
        }
        if (power > 0) {
            Vec3 centre = origin.add(x / power, y / power, z / power);
            double variance = Math.max(0, spread / power - centre.distanceToSqr(origin));
            float radius = Mth.clamp((float) Math.sqrt(variance), waterfall ? 1.6f : .65f, waterfall ? 6 : 2);
            // Normalize distance weights: the loop already applies distance falloff once.
            sound = new Sound((float) Math.sqrt(power / total), (float) Math.sqrt(treble / power), centre, radius, (float) (indirect / power));
        } else {
            sound = null;
        }
        return sound;
    }
}
