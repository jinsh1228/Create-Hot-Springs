package net.createhotsprings.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.createhotsprings.spring.SpringGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * The shape and the rock of a hell valley, worked out for a square of {@link #TILE} blocks from the noise terrain and the outline of the
 * biome alone. A valley between mountains is worn down by rain and gas: turf up to its edge, walls cut by gullies, a pale floor with low
 * ridges between its basins. What the rock looks like follows from the same shape, so colours lie along the strata, down the gullies and
 * round the ponds and vents. Neighbouring squares agree without looking at each other, and nothing here touches the world.
 */
public final class HellValley {
    /** Blocks across a square that is worked out at once. */
    public static final int TILE = 64;
    /** Distance between the points the terrain is read at. */
    public static final int STEP = 4;
    /** Points across a square. */
    public static final int POINTS = TILE / STEP;
    /** Squares on every side that a square depends on. */
    public static final int HALO = 2;
    /** Distances to the edge are not told apart beyond this. */
    private static final double DEEP = 48;
    /** How far the floor is dug below the old valley. */
    private static final double DUG = 6;
    private static final int POND_CELL = 32;
    private static final int VENT_CELL = 11;
    /** Blocks between two gullies. */
    private static final double GULLY = 8.5;
    private static final int GULLY_CELL = 11;

    /** What a surface is made of. */
    public enum Ground {
        /** Grass and soil as they grow outside. */
        TURF,
        /** Bare soil where the plants give out. */
        SOIL,
        /** Grey ground of the floor, bleached and crushed by gas. */
        ASH,
        /** White silicified rock. */
        SILICA,
        /** Ochre clay the rock decays to. */
        CLAY,
        /** Rock stained by iron. */
        RUST,
        /** Sulfur round a vent. */
        SULFUR
    }

    /** The outline of the biome and the noise terrain at the points of a square, row by row from north to south. */
    public interface Source {
        boolean[] valley(int tileX, int tileZ);

        /** Asked for only where a valley is near. */
        short[] heights(int tileX, int tileZ);
    }

    /** A pond: an outline round a centre at one height, fed by a vent in its northern rim. */
    public record Pond(int x, int z, int level, double radius, double phase, boolean iron, BlockPos vent) {
        /** Blocks from the shore, negative over the water. */
        public double shore(int px, int pz) {
            double dx = px - x;
            double dz = pz - z;
            double angle = Math.atan2(dz, dx);
            double edge = radius * (1 + .16 * Math.sin(2 * angle + phase) + .1 * Math.sin(3 * angle - 2 * phase) + .04 * Math.sin(7 * angle + phase));
            return Math.hypot(dx, dz) - edge;
        }

        public boolean water(int px, int pz) {
            return shore(px, pz) < 0;
        }

        public int depth(double shore) {
            return shore > -1.6 ? 1 : shore > -3.4 ? 2 : 3;
        }
    }

    /** A place where gas or water comes up: a geyser, or a group of fumaroles. */
    public record Mouth(int x, int z, boolean geyser, double reach) { }

    private final long seed;
    private final int minX;
    private final int minZ;
    private final int sea;
    private final int originX;
    private final int originZ;
    /** Points across the window the squares around make up. */
    private final int span = POINTS * (2 * HALO + 1);
    private final float[] terrain = new float[span * span];
    private final float[] inside = new float[span * span];
    private final float[] macro = new float[span * span];
    private final float[] carved = new float[span * span];
    private final Noises noises;
    private final List<Pond> ponds = new ArrayList<>();
    private final List<Mouth> mouths = new ArrayList<>();

    /** The random fields of a world. */
    private record Noises(SimplexNoise warp, SimplexNoise ridge, SimplexNoise mound, SimplexNoise rock, SimplexNoise stain, SimplexNoise fine) {
        static Noises of(long seed) {
            var random = new XoroshiroRandomSource(seed ^ 0x3C6E_F372_FE94_F82BL);
            return new Noises(new SimplexNoise(random), new SimplexNoise(random), new SimplexNoise(random), new SimplexNoise(random),
                new SimplexNoise(random), new SimplexNoise(random));
        }
    }

    private HellValley(long seed, int tileX, int tileZ, int sea, Source source) {
        this.seed = seed;
        this.sea = sea;
        minX = tileX * TILE;
        minZ = tileZ * TILE;
        originX = minX - HALO * TILE;
        originZ = minZ - HALO * TILE;
        noises = Noises.of(seed);
        read(tileX, tileZ, source);
        shape();
        openings();
    }

    /** The valley over a square, or nothing when its ground is left alone. */
    public static Optional<HellValley> of(long seed, int tileX, int tileZ, int sea, Source source) {
        boolean near = false;
        for (int x = -HALO; x <= HALO && !near; x++) {
            for (int z = -HALO; z <= HALO && !near; z++) {
                for (boolean valley : source.valley(tileX + x, tileZ + z)) {
                    near |= valley;
                }
            }
        }
        if (!near) {
            return Optional.empty();
        }
        var valley = new HellValley(seed, tileX, tileZ, sea, source);
        for (int i = 0; i <= POINTS; i++) {
            for (int k = 0; k <= POINTS; k++) {
                if (valley.inside[valley.point(HALO * POINTS + i, HALO * POINTS + k)] > 0) {
                    return Optional.of(valley);
                }
            }
        }
        return Optional.empty();
    }

    private int point(int i, int k) {
        return Math.clamp(k, 0, span - 1) * span + Math.clamp(i, 0, span - 1);
    }

    // ---- The shape ----

    private void read(int tileX, int tileZ, Source source) {
        float[] mask = new float[span * span];
        for (int tx = 0; tx <= 2 * HALO; tx++) {
            for (int tz = 0; tz <= 2 * HALO; tz++) {
                var outline = source.valley(tileX - HALO + tx, tileZ - HALO + tz);
                var heights = source.heights(tileX - HALO + tx, tileZ - HALO + tz);
                for (int i = 0; i < POINTS; i++) {
                    for (int k = 0; k < POINTS; k++) {
                        int at = point(tx * POINTS + i, tz * POINTS + k);
                        int height = heights[k * POINTS + i];
                        terrain[at] = height;
                        mask[at] = outline[k * POINTS + i] && height >= sea ? 1 : 0;
                    }
                }
            }
        }
        // Slits of water and scraps of other biomes inside a valley are part of it; thin tongues of the valley are not.
        var smooth = blur(blur(mask, 2), 2);
        double[] distance = new double[span * span];
        for (int at = 0; at < distance.length; at++) {
            distance[at] = smooth[at] > .5 ? DEEP : 0;
        }
        for (int k = 0; k < span; k++) {
            for (int i = 0; i < span; i++) {
                near(distance, i, k, -1);
            }
        }
        for (int k = span - 1; k >= 0; k--) {
            for (int i = span - 1; i >= 0; i--) {
                near(distance, i, k, 1);
            }
        }
        for (int at = 0; at < distance.length; at++) {
            inside[at] = (float) distance[at];
        }
    }

    private void near(double[] distance, int i, int k, int way) {
        int at = k * span + i;
        double best = distance[at];
        best = Math.min(best, distance[point(i + way, k)] + STEP);
        best = Math.min(best, distance[point(i, k + way)] + STEP);
        best = Math.min(best, distance[point(i + way, k + way)] + STEP * Mth.SQRT_OF_TWO);
        best = Math.min(best, distance[point(i - way, k + way)] + STEP * Mth.SQRT_OF_TWO);
        distance[at] = best;
    }

    private float[] blur(float[] values, int radius) {
        float[] once = new float[values.length];
        float[] twice = new float[values.length];
        for (int k = 0; k < span; k++) {
            for (int i = 0; i < span; i++) {
                float sum = 0;
                for (int n = -radius; n <= radius; n++) {
                    sum += values[point(i + n, k)];
                }
                once[k * span + i] = sum / (2 * radius + 1);
            }
        }
        for (int k = 0; k < span; k++) {
            for (int i = 0; i < span; i++) {
                float sum = 0;
                for (int n = -radius; n <= radius; n++) {
                    sum += once[point(i, k + n)];
                }
                twice[k * span + i] = sum / (2 * radius + 1);
            }
        }
        return twice;
    }

    private static double smooth(double from, double to, double value) {
        double t = Mth.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** The great forms: walls cut back into the mountainsides, the floor between them and the ridges across it. Gullies come later. */
    private void shape() {
        var low = blur(blur(terrain, 5), 4);
        var bed = blur(lowest(low, 8), 5);
        for (int k = 0; k < span; k++) {
            for (int i = 0; i < span; i++) {
                int at = k * span + i;
                int x = originX + i * STEP;
                int z = originZ + k * STEP;
                double d = inside[at];
                double ground = terrain[at];
                if (d <= 0) {
                    macro[at] = (float) ground;
                    continue;
                }
                // The floor keeps a little of the fall of the old valley, so that it drains.
                double floor = Math.max(Math.min(bed[at] + .35 * (low[at] - bed[at]), low[at]) - DUG, sea + 3);
                double wall = smooth(2, 15 + .45 * Mth.clamp(ground - floor, 0, 40), d);
                double n = noises.ridge.getValue(x / 95.0, z / 95.0) + .38 * noises.ridge.getValue(x / 40.0 + 40, z / 40.0);
                double ridge = smooth(.5, 1.04, 1 - Math.abs(n)) * smooth(24, 40, d) * (.72 + .28 * noises.mound.getValue(x / 70.0 - 9, z / 70.0));
                double mounds = 1.6 * noises.mound.getValue(x / 34.0, z / 34.0) + .8;
                macro[at] = (float) Mth.lerp(wall, ground, floor + 13 * ridge + mounds);
                carved[at] = (float) wall;
            }
        }
    }

    private float[] lowest(float[] values, int radius) {
        float[] once = new float[values.length];
        float[] twice = new float[values.length];
        for (int k = 0; k < span; k++) {
            for (int i = 0; i < span; i++) {
                float low = values[k * span + i];
                for (int n = -radius; n <= radius; n++) {
                    low = Math.min(low, values[point(i + n, k)]);
                }
                once[k * span + i] = low;
            }
        }
        for (int k = 0; k < span; k++) {
            for (int i = 0; i < span; i++) {
                float low = once[k * span + i];
                for (int n = -radius; n <= radius; n++) {
                    low = Math.min(low, once[point(i, k + n)]);
                }
                twice[k * span + i] = low;
            }
        }
        return twice;
    }

    private double at(float[] field, double x, double z) {
        double u = (x - originX) / STEP;
        double v = (z - originZ) / STEP;
        int i = Mth.floor(u);
        int k = Mth.floor(v);
        return Mth.lerp2(u - i, v - k, field[point(i, k)], field[point(i + 1, k)], field[point(i, k + 1)], field[point(i + 1, k + 1)]);
    }

    private long hash(int x, int z, int salt) {
        long h = seed + x * 0x9E37_79B9_7F4A_7C15L + z * 0xC2B2_AE3D_27D4_EB4FL + salt * 0x1656_67B1_9E37_79F9L;
        h = (h ^ h >>> 30) * 0xBF58_476D_1CE4_E5B9L;
        h = (h ^ h >>> 27) * 0x94D0_49BB_1331_11EBL;
        return h ^ h >>> 31;
    }

    private double roll(int x, int z, int salt) {
        return (hash(x, z, salt) >>> 11) * 0x1.0p-53;
    }

    /** Where rain ran down the slope: from -1 in the bed of a gully to 1 on the rib between two. */
    private double gully(int x, int z) {
        int cx = Math.floorDiv(x, GULLY_CELL);
        int cz = Math.floorDiv(z, GULLY_CELL);
        double sum = 0;
        double weights = 0;
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int k = cz - 1; k <= cz + 1; k++) {
                double px = (i + roll(i, k, 1)) * GULLY_CELL;
                double pz = (k + roll(i, k, 2)) * GULLY_CELL;
                double gx = at(macro, px + 3, pz) - at(macro, px - 3, pz);
                double gz = at(macro, px, pz + 3) - at(macro, px, pz - 3);
                double length = Math.max(1e-3, Math.hypot(gx, gz));
                double across = ((x - px) * -gz + (z - pz) * gx) / length;
                double weight = Math.exp(-(Mth.square(x - px) + Mth.square(z - pz)) / (.45 * GULLY_CELL * GULLY_CELL));
                sum += weight * Math.cos(across * 2 * Math.PI / GULLY);
                weights += weight;
            }
        }
        return Mth.clamp(sum / weights * 1.25, -1, 1);
    }

    private double slope(double x, double z) {
        return Math.hypot(at(macro, x + 2, z) - at(macro, x - 2, z), at(macro, x, z + 2) - at(macro, x, z - 2)) / 4;
    }

    // ---- Ponds and vents ----

    private void openings() {
        for (int i = Math.floorDiv(minX - 24, POND_CELL); i <= Math.floorDiv(minX + TILE + 24, POND_CELL); i++) {
            for (int k = Math.floorDiv(minZ - 24, POND_CELL); k <= Math.floorDiv(minZ + TILE + 24, POND_CELL); k++) {
                pond(i, k).ifPresent(ponds::add);
            }
        }
        for (int i = Math.floorDiv(minX - 16, VENT_CELL); i <= Math.floorDiv(minX + TILE + 16, VENT_CELL); i++) {
            for (int k = Math.floorDiv(minZ - 16, VENT_CELL); k <= Math.floorDiv(minZ + TILE + 16, VENT_CELL); k++) {
                mouth(i, k).ifPresent(mouths::add);
            }
        }
    }

    private Optional<Pond> pond(int i, int k) {
        // Large ponds only on every other place, so that two never run into each other.
        boolean large = (i + k & 1) == 0 && roll(i, k, 3) < .45;
        double radius = large ? 6.5 + 2.5 * roll(i, k, 4) : 3 + 2.2 * roll(i, k, 4);
        int x = (int) ((i + .3 + .4 * roll(i, k, 5)) * POND_CELL);
        int z = (int) ((k + .3 + .4 * roll(i, k, 6)) * POND_CELL);
        if (roll(i, k, 7) > .94 || at(inside, x, z) < 14 + radius) {
            return Optional.empty();
        }
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        for (int turn = 0; turn < 8; turn++) {
            double px = x + (radius + 1) * Math.cos(turn * Math.PI / 4);
            double pz = z + (radius + 1) * Math.sin(turn * Math.PI / 4);
            double height = at(macro, px, pz);
            low = Math.min(low, height);
            high = Math.max(high, height);
            if (at(carved, px, pz) < .9) {
                return Optional.empty();
            }
        }
        if (high - low > 5.5) {
            return Optional.empty();
        }
        int level = (int) Math.round(Mth.lerp(.35, low, high));
        var outline = new Pond(x, z, level, radius, roll(i, k, 8) * Math.PI * 2, false, BlockPos.ZERO);
        int north = z;
        while (outline.water(x, north)) {
            north--;
        }
        return Optional.of(new Pond(x, z, level, radius, outline.phase(), SpringGenerator.ironValleyPool(new ChunkPos(x >> 4, north >> 4)),
            new BlockPos(x, level, north)));
    }

    private Optional<Mouth> mouth(int i, int k) {
        int x = (int) ((i + .1 + .8 * roll(i, k, 9)) * VENT_CELL);
        int z = (int) ((k + .1 + .8 * roll(i, k, 10)) * VENT_CELL);
        double wall = at(carved, x, z);
        double d = at(inside, x, z);
        if (d < 14 || wall < .35) {
            return Optional.empty();
        }
        // Gas finds its way up most easily along the foot of the walls and of the ridges.
        double slope = slope(x, z);
        double chance = .32 + .55 * smooth(.12, .4, slope) * (1 - smooth(.8, 1.3, slope));
        chance *= .5 + 1.2 * smooth(-.3, .5, noises.stain.getValue(x / 60.0 + 7, z / 60.0));
        if (roll(i, k, 11) > chance || nearPond(x, z) < 5) {
            return Optional.empty();
        }
        boolean geyser = slope < .35 && wall > .95 && roll(i, k, 12) < .42;
        return Optional.of(new Mouth(x, z, geyser, geyser ? 3.2 : 2.2 + 2.6 * roll(i, k, 13)));
    }

    /** Blocks from the shore of the nearest pond, negative over its water. */
    public double nearPond(int x, int z) {
        double nearest = Double.POSITIVE_INFINITY;
        for (var pond : ponds) {
            nearest = Math.min(nearest, pond.shore(x, z));
        }
        return nearest;
    }

    public long seed() {
        return seed;
    }

    public List<Pond> ponds() {
        return ponds;
    }

    public List<Mouth> mouths() {
        return mouths;
    }

    // ---- One column ----

    /**
     * What one column becomes. {@code height} is the highest solid block, or the level of the water in a pond; {@code share} is how far the
     * column has left the ground outside behind; {@code opening} tells the few holes a mouth has.
     */
    public record Column(int height, Ground ground, double share, double gully, double slope, Pond pond, double shore, Mouth mouth, double fromMouth) {
        public boolean water() {
            return pond != null && shore < 0;
        }

        public boolean rim() {
            return pond != null && shore >= 0 && shore < 1.5;
        }
    }

    /** The column at a place of this square, or null where the ground stays as it is. {@code top} is its highest block now. */
    public Column column(int x, int z, int top) {
        double warpX = x + 4 * noises.warp.getValue(x / 17.0, z / 17.0) + 8 * noises.warp.getValue(x / 55.0, z / 55.0 + 20);
        double warpZ = z + 4 * noises.warp.getValue(x / 17.0 + 50, z / 17.0) + 8 * noises.warp.getValue(x / 55.0 + 70, z / 55.0 + 20);
        double d = Math.min(at(inside, warpX, warpZ), at(inside, x, z) * 2);
        if (d <= 0) {
            return null;
        }
        double slope = slope(x, z);
        double gully = gully(x, z);
        double cut = Math.min(3.4, slope * 4.2) * smooth(3, 14, d);
        double form = at(macro, x, z) + cut * (.42 * gully - .3) + .5 * noises.fine.getValue(x / 5.5, z / 5.5) * smooth(4, 12, d) * smooth(.2, .7, slope);
        // Near the edge the difference to the plan is what counts, so that the old ground runs on without a step.
        double plain = at(terrain, x, z);
        double height = Mth.lerp(smooth(4, 16, d), top + form - plain, form);
        Pond pond = null;
        double shore = Double.POSITIVE_INFINITY;
        for (var candidate : ponds) {
            double distance = candidate.shore(x, z);
            if (distance < shore) {
                shore = distance;
                pond = candidate;
            }
        }
        if (shore < 7) {
            height = Mth.lerp(smooth(1.4, 7, shore), pond.level(), height);
        } else {
            pond = null;
        }
        Mouth mouth = null;
        double fromMouth = Double.POSITIVE_INFINITY;
        for (var candidate : mouths) {
            double distance = Math.hypot(x - candidate.x(), z - candidate.z());
            if (distance < fromMouth) {
                fromMouth = distance;
                mouth = candidate;
            }
        }
        if (fromMouth > 8) {
            mouth = null;
        }
        int y = (int) Math.round(height);
        double rough = noises.fine.getValue(x / 7.0 + 90, z / 7.0);
        double bare = smooth(4, 17, d) + .28 * rough + .25 * smooth(.7, 1.3, slope);
        Ground ground = bare < .36 ? Ground.TURF : bare < .5 ? Ground.SOIL : rock(x, y, z, slope, gully, at(carved, x, z));
        if (pond != null && shore >= 1.2 && shore < 3.4 + 2 * rough) {
            ground = pond.iron() ? Ground.RUST : shore < 2.4 ? Ground.SILICA : Ground.CLAY;
        }
        if (mouth != null && ground != Ground.TURF && fromMouth < mouth.reach() + 1.2 * rough) {
            ground = mouth.geyser() ? Ground.SILICA : fromMouth < mouth.reach() * .5 ? Ground.SULFUR : Ground.CLAY;
        }
        return new Column(y, ground, smooth(4, 17, d), gully, slope, pond, shore, mouth, fromMouth);
    }

    /** The rock at a height of a column: strata in the walls and ridges, stains down the gullies, bleached ground on the floor. */
    public Ground rock(int x, int y, int z, double slope, double gully, double carved) {
        double ragged = noises.fine.getValue(x / 6.0, z / 6.0 + y * .3);
        double broad = noises.rock.getValue(x / 62.0, z / 62.0);
        if (carved > .9 && slope < .42 + .1 * ragged) {
            double patch = noises.rock.getValue(x / 19.0 + 30, z / 19.0) + .22 * ragged;
            return patch > .56 ? Ground.SILICA : patch < -.7 ? Ground.CLAY : Ground.ASH;
        }
        if (gully < -.55 + .2 * ragged && noises.stain.getValue(x / 52.0, z / 52.0) > .15) {
            return Ground.RUST;
        }
        // Thick beds, tilted and folded a little, each keeping its colour along the whole wall.
        double band = y + 4 * broad + .5 * ragged + 2.4 * noises.rock.getValue(x / 38.0, z / 38.0 + 60);
        int layer = Math.floorMod(Mth.floor(band), 17);
        boolean ochre = noises.stain.getValue(x / 75.0 - 20, z / 75.0) > -.15;
        if (layer >= 12 || layer == 5) {
            return ochre ? Ground.CLAY : Ground.ASH;
        }
        return layer >= 6 && layer <= 8 && gully < .5 ? Ground.ASH : Ground.SILICA;
    }

    /** The height the terrain has here once the valley is made, for whatever is planned on top of it. Ponds stand out as too high to cross. */
    public int height(int x, int z, int terrainHeight) {
        var column = column(x, z, terrainHeight);
        return column == null ? terrainHeight : column.height() + (column.shore() < 3 ? 6 : 0);
    }

    /** The same height, with the ponds as they are. */
    public int floor(int x, int z, int terrainHeight) {
        var column = column(x, z, terrainHeight);
        return column == null ? terrainHeight : column.height();
    }

    /** Blocks from the edge of the valley, up to 48. */
    public double depthInside(int x, int z) {
        return at(inside, x, z);
    }
}
