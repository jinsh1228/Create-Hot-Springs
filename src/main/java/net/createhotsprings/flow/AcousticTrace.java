package net.createhotsprings.flow;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.createhotsprings.town.NorenBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One listener's budget for both paths to sources and probes of the surrounding room. */
public final class AcousticTrace {
    public static final int RAYS = 24;
    public static final int CELLS = 1024;
    public static final int BENDS = 8;
    private final Level level;
    private final Map<VoxelShape, List<AABB>> boxes = new IdentityHashMap<>();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private LongSet sections;
    private int rays;
    private int cells;

    private enum Material {
        STONE(4, 10, 18, .91f), WOOD(3, 5, 11, .48f), GLASS(4, 3, 10, .86f),
        WOOL(2, 6, 24, .12f), CLOTH(1, 1, 5, .22f), WATER(0, .6, 2, .55f), EARTH(3, 8, 15, .35f);

        final double surface;
        final double loss;
        final double treble;
        final float reflection;

        Material(double surface, double loss, double treble, float reflection) {
            this.surface = surface;
            this.loss = loss;
            this.treble = treble;
            this.reflection = reflection;
        }
    }

    public record Path(float gain, float high, double middle, float reflection, Vec3 turn) {
        public Path(float gain, float high, double middle, float reflection) {
            this(gain, high, middle, reflection, null);
        }

        public static final Path CLEAR = new Path(1, 1, 0, 0);
    }

    /** A roofline above the direct ray, bounded by the steepest climb at either end. */
    public static final class Ridge {
        private static final int MAX_RISE = 12;
        private double lift;
        private double climb;
        private double descent;

        private void clear() {
            lift = climb = descent = 0;
        }

        private void sample(LevelChunk chunk, int x, int z, double y, double dy, double start, double end, LongSet sections) {
            if (lift > MAX_RISE) {
                return;
            }
            int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1;
            if (top - y > Math.min(start * dy, end * dy)) {
                if (sections != null) {
                    sections.add(SectionPos.asLong(x >> 4, (top - 1) >> 4, z >> 4));
                }
                // Allow for the part of a fence that stands above its block.
                include(start, top + .55 - y - start * dy);
                include(end, top + .55 - y - end * dy);
            }
        }

        private void include(double t, double rise) {
            if (rise > 0) {
                lift = Math.max(lift, rise);
                climb = Math.max(climb, rise / t);
                descent = Math.max(descent, rise / (1 - t));
            }
        }
    }

    public AcousticTrace(Level level) {
        this.level = level;
        reset();
    }

    public void watch(LongSet sections) {
        this.sections = sections;
    }

    public void reset() {
        rays = RAYS;
        cells = CELLS;
    }

    public int raysLeft() {
        return rays;
    }

    public int cellsLeft() {
        return cells;
    }

    private Material material(BlockState state) {
        if (state.getBlock() instanceof NorenBlock) {
            return Material.CLOTH;
        }
        var sound = state.getSoundType(level, pos, null);
        if (sound == SoundType.GLASS) {
            return Material.GLASS;
        }
        if (sound == SoundType.WOOL || state.is(BlockTags.WOOL)) {
            return Material.WOOL;
        }
        if (sound == SoundType.WOOD || sound == SoundType.BAMBOO_WOOD || sound == SoundType.CHERRY_WOOD
                || sound == SoundType.NETHER_WOOD || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_DOORS)) {
            return Material.WOOD;
        }
        if (sound == SoundType.GRASS || sound == SoundType.GRAVEL || sound == SoundType.SAND || sound == SoundType.SNOW) {
            return Material.EARTH;
        }
        return Material.STONE;
    }

    /** Null means unknown (missing chunk or exhausted budget), never a solid wall. For probes middle is the distance to the first surface. */
    public Path trace(Vec3 from, Vec3 to, boolean probe) {
        return trace(from, to, probe, null);
    }

    public Path trace(Vec3 from, Vec3 to, boolean probe, Ridge ridge) {
        if (ridge != null) {
            ridge.clear();
        }
        Vec3 d = to.subtract(from);
        double length = d.length();
        if (length < 1e-6) {
            return Path.CLEAR;
        }
        if (rays == 0 || cells == 0) {
            return null;
        }
        rays--;
        int x = Mth.floor(from.x);
        int y = Mth.floor(from.y);
        int z = Mth.floor(from.z);
        int sx = Mth.sign(d.x);
        int sy = Mth.sign(d.y);
        int sz = Mth.sign(d.z);
        double dx = Math.abs(1 / d.x);
        double dy = Math.abs(1 / d.y);
        double dz = Math.abs(1 / d.z);
        double tx = boundary(from.x - x, sx, dx);
        double ty = boundary(from.y - y, sy, dy);
        double tz = boundary(from.z - z, sz, dz);
        double loss = 0;
        double treble = 0;
        double surfaceLeft = 0;
        double first = 1;
        double last = 0;
        Material previous = null;
        LevelChunk chunk = null;
        long section = Long.MIN_VALUE;
        for (double start = 0; start < 1; ) {
            if (cells == 0) {
                return null;
            }
            cells--;
            double end = Math.min(1, Math.min(tx, Math.min(ty, tz)));
            if (end > start + 1e-9) {
                if (sections != null && section != SectionPos.asLong(x >> 4, y >> 4, z >> 4)) {
                    section = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
                    sections.add(section);
                }
                if (chunk == null || chunk.getPos().x != x >> 4 || chunk.getPos().z != z >> 4) {
                    chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                    if (chunk == null) {
                        return null;
                    }
                }
                pos.set(x, y, z);
                BlockState state = chunk.getBlockState(pos);
                if (ridge != null && (start > 0 || state.getFluidState().isEmpty())) {
                    ridge.sample(chunk, x, z, from.y, d.y, start, end, sections);
                }
                if (!state.isAir()) {
                    VoxelShape shape = state.getBlock() instanceof NorenBlock ? state.getShape(level, pos) : state.getCollisionShape(level, pos);
                    double inside = 0;
                    double enter = end;
                    double exit = start;
                    if (shape == Shapes.block()) {
                        inside = end - start;
                        enter = start;
                        exit = end;
                    } else if (!shape.isEmpty()) {
                        if (boxes.size() >= 512) {
                            boxes.clear();
                        }
                        for (var box : boxes.computeIfAbsent(shape, VoxelShape::toAabbs)) {
                            double lo = Math.max(start, Math.max(near(from.x - x, d.x, box.minX, box.maxX),
                                Math.max(near(from.y - y, d.y, box.minY, box.maxY), near(from.z - z, d.z, box.minZ, box.maxZ))));
                            double hi = Math.min(end, Math.min(far(from.x - x, d.x, box.minX, box.maxX),
                                Math.min(far(from.y - y, d.y, box.minY, box.maxY), far(from.z - z, d.z, box.minZ, box.maxZ))));
                            if (hi > lo) {
                                inside += hi - lo;
                                enter = Math.min(enter, lo);
                                exit = Math.max(exit, hi);
                            }
                        }
                    }
                    Material medium = null;
                    if (inside > 1e-8) {
                        medium = material(state);
                    } else if (state.getFluidState().is(FluidTags.WATER)) {
                        double height = state.getFluidState().getHeight(level, pos);
                        enter = Math.max(start, near(from.y - y, d.y, 0, height));
                        inside = Math.min(end, far(from.y - y, d.y, 0, height)) - enter;
                        medium = Material.WATER;
                    }
                    if (medium != null && inside > 1e-8) {
                        if (probe) {
                            return new Path(1, 1, enter * length, medium.reflection);
                        }
                        double thickness = inside * length;
                        double surface = 0;
                        if (medium != Material.WATER) {
                            if (medium != previous || enter > last + 1e-9) {
                                surfaceLeft = 1;
                            }
                            // A grazing ray enters the surface gradually, even across a block seam.
                            surface = Math.min(surfaceLeft, thickness / .35);
                            surfaceLeft -= surface;
                            first = Math.min(first, enter);
                            last = exit;
                        }
                        previous = medium;
                        loss += surface * medium.surface + medium.loss * thickness;
                        treble += medium.treble * (.35 * surface + thickness);
                    }
                }
            }
            if (tx <= end) {
                x += sx;
                tx += dx;
            }
            if (ty <= end) {
                y += sy;
                ty += dy;
            }
            if (tz <= end) {
                z += sz;
                tz += dz;
            }
            start = end;
        }
        return loss == 0 ? Path.CLEAR : new Path(amplitude(loss), amplitude(treble), last > 0 ? (first + last) / 2 : 0, 0);
    }

    private static double boundary(double offset, int step, double stride) {
        if (step == 0) {
            return Double.POSITIVE_INFINITY;
        }
        return (step > 0 ? 1 - offset : offset) * stride;
    }

    private static double near(double origin, double delta, double min, double max) {
        if (delta == 0) {
            return origin >= min && origin < max ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
        }
        return ((delta > 0 ? min : max) - origin) / delta;
    }

    private static double far(double origin, double delta, double min, double max) {
        return delta == 0 ? Double.POSITIVE_INFINITY : ((delta > 0 ? max : min) - origin) / delta;
    }

    private static float amplitude(double db) {
        return (float) Math.pow(10, -Math.min(72, db) / 20);
    }

    /** Check every leg against actual shapes. A height map alone would let sound escape through a roof. */
    public Path over(Vec3 from, Vec3 to, Path direct, Ridge ridge) {
        if (ridge.lift <= 0 || ridge.lift > Ridge.MAX_RISE || direct.middle == 0) {
            return direct;
        }
        Vec3 first = from.lerp(to, ridge.lift / ridge.climb).add(0, ridge.lift, 0);
        Vec3 last = from.lerp(to, 1 - ridge.lift / ridge.descent).add(0, ridge.lift, 0);
        Path a = trace(from, first, false);
        if (a == null || a.middle > 0) {
            return a == null ? null : direct;
        }
        Path b = trace(last, to, false);
        if (b == null || b.middle > 0) {
            return b == null ? null : direct;
        }
        Path crest = trace(first, last, false);
        if (crest == null || crest.middle > 0) {
            return crest == null ? null : direct;
        }
        Vec3 line = to.subtract(from);
        Vec3 direction = line.normalize();
        double distance = line.length();
        double extra = Math.max(0, from.distanceTo(first) + first.distanceTo(last) + last.distanceTo(to) - distance);
        double bend = 2 - first.subtract(from).normalize().dot(direction) - to.subtract(last).normalize().dot(direction);
        double height = Math.max(0, ridge.lift - 6);
        double loss = 1.5 + 4.5 * extra / (1 + extra) + 1.2 * extra + 2.5 * bend + 2 * height * height;
        float gain = amplitude(loss) * a.gain * crest.gain * b.gain;
        float high = amplitude(.75 * loss + 1.5 * extra + 4 * bend) * a.high * crest.high * b.high;
        return gain > direct.gain ? new Path(gain, Math.max(direct.high, high), direct.middle, 0, last) : direct;
    }

    /** Try a single opening. Both legs must pass through it without crossing any solid shape. */
    public Path around(Vec3 from, Vec3 to, Path direct, int attempt) {
        Vec3 line = to.subtract(from);
        Vec3 side = new Vec3(-line.z, 0, line.x).normalize();
        if (side.lengthSqr() == 0) {
            side = new Vec3(1, 0, 0);
        }
        double shift = switch (attempt / 2) {
            case 0 -> 1.25;
            case 1 -> 2.75;
            case 2 -> 5;
            default -> 2.25;
        };
        if (attempt >= 6) {
            side = side.cross(line.normalize());
        }
        Vec3 turn = from.lerp(to, direct.middle).add(side.scale(attempt % 2 == 0 ? shift : -shift));
        Path a = trace(from, turn, false);
        if (a == null || a.middle > 0) {
            return a == null ? null : direct;
        }
        Path b = trace(turn, to, false);
        if (b == null || b.middle > 0) {
            return b == null ? null : direct;
        }
        double distance = from.distanceTo(turn) + turn.distanceTo(to);
        double bend = 1 - turn.subtract(from).normalize().dot(to.subtract(turn).normalize());
        double extra = Math.max(0, distance - line.length());
        double cost = 1.5 + 2.5 * extra / (1 + extra) + 1.3 * extra + 3 * bend;
        float gain = amplitude(cost) * a.gain * b.gain;
        float high = amplitude(cost + 4 * bend) * a.high * b.high;
        return gain > direct.gain ? new Path(gain, Math.max(direct.high, high), direct.middle, 0, turn) : direct;
    }
}
