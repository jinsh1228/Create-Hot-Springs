package net.createhotsprings.client;

import java.util.Arrays;
import net.minecraft.Util;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * The surplus of a brimful bath where the floor lies close below its rim, drawn as a single sheet of water over the whole ring around the
 * bath instead of one piece per block. How far the water reaches is a smooth function of the distance to the bath and of the place and the
 * time, so it rounds the corners without a seam, runs thicker here and thinner there and comes in surges, with stretches where nothing runs
 * for a while.
 */
final class BathSpill {
    private static final int RING = 3;
    private static final int QUALITY = 4;
    private static final Map<BathSpoutBlockEntity, BathSpill> CACHE = new WeakHashMap<>();

    private final BathShape shape;
    private final double rim;
    private final int minX;
    private final int minZ;
    private final int width;
    private final int depth;
    /** Where the ground lies in each cell of the ring, NaN where water does not run (inside the bath, a high wall, no floor near the rim). */
    private final float[] tops;
    /** Distance from each vertex to the bath, and the height of the ground there. */
    private final float[] distance;
    private final float[] height;
    /** How strongly water shows at each vertex in the frame being drawn. */
    private final float[] alpha;
    private static final long LOOK_AGAIN = 1000;
    private long looked = Util.getMillis();

    private BathSpill(BathSpoutBlockEntity spout, Level level) {
        shape = spout.shape();
        rim = spout.rimY();
        var columns = new LongOpenHashSet();
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (var column : shape.columns()) {
            columns.add(key(column.getX(), column.getZ()));
            x0 = Math.min(x0, column.getX());
            z0 = Math.min(z0, column.getZ());
            x1 = Math.max(x1, column.getX());
            z1 = Math.max(z1, column.getZ());
        }
        minX = x0 - RING;
        minZ = z0 - RING;
        width = x1 - x0 + 1 + 2 * RING;
        depth = z1 - z0 + 1 + 2 * RING;
        tops = lookRound(level);
        int vw = width * QUALITY + 1;
        int vd = depth * QUALITY + 1;
        distance = new float[vw * vd];
        height = new float[vw * vd];
        alpha = new float[vw * vd];
        for (int i = 0; i < vw; i++) {
            for (int j = 0; j < vd; j++) {
                double px = minX + (double) i / QUALITY;
                double pz = minZ + (double) j / QUALITY;
                double best = RING + 1;
                int cx = Mth.floor(px);
                int cz = Mth.floor(pz);
                for (int dx = -RING - 1; dx <= RING; dx++) {
                    for (int dz = -RING - 1; dz <= RING; dz++) {
                        if (columns.contains(key(cx + dx, cz + dz))) {
                            double ex = Math.max(Math.max(cx + dx - px, 0), px - (cx + dx + 1));
                            double ez = Math.max(Math.max(cz + dz - pz, 0), pz - (cz + dz + 1));
                            best = Math.min(best, Math.sqrt(ex * ex + ez * ez));
                        }
                    }
                }
                distance[i * vd + j] = (float) best;
                // The height of the ground at this vertex: the mean of the cells that meet at it.
                float sum = 0;
                int count = 0;
                for (int a = 0; a < 2; a++) {
                    for (int b = 0; b < 2; b++) {
                        int ci = i / QUALITY - a;
                        int cj = j / QUALITY - b;
                        if (i % QUALITY != 0) {
                            ci = i / QUALITY;
                            if (a == 1) {
                                continue;
                            }
                        }
                        if (j % QUALITY != 0) {
                            cj = j / QUALITY;
                            if (b == 1) {
                                continue;
                            }
                        }
                        if (ci >= 0 && cj >= 0 && ci < width && cj < depth && !Float.isNaN(tops[ci * depth + cj])) {
                            sum += tops[ci * depth + cj];
                            count++;
                        }
                    }
                }
                height[i * vd + j] = count == 0 ? Float.NaN : sum / count;
            }
        }
    }

    private float[] lookRound(Level level) {
        var found = new float[width * depth];
        var cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < depth; j++) {
                found[i * depth + j] = shape.contains(minX + i, minZ + j) ? Float.NaN : ground(level, cursor, minX + i, minZ + j);
            }
        }
        return found;
    }

    private static long key(int x, int z) {
        return (long) x << 32 ^ z & 0xffffffffL;
    }

    private float ground(Level level, BlockPos.MutableBlockPos cursor, int x, int z) {
        for (int y = Mth.floor(rim); y >= Mth.floor(rim) - 2; y--) {
            cursor.set(x, y, z);
            if (!level.hasChunkAt(cursor)) {
                return Float.NaN;
            }
            var box = level.getBlockState(cursor).getCollisionShape(level, cursor);
            if (box.isEmpty()) {
                continue;
            }
            double top = y + box.max(Direction.Axis.Y);
            if (top > rim + 1e-3) {
                return Float.NaN;
            }
            return top >= rim - .9 ? (float) top : Float.NaN;
        }
        return Float.NaN;
    }

    /** A smooth, uneven surge in the place and the time: 0 where nothing runs, up to 1 where it runs hardest. */
    static float surge(float x, float z, float time) {
        float n = .5f + .5f * (.5f * Mth.sin(.8f * x + 1.1f * z - 1.2f * time) + .3f * Mth.sin(1.6f * x - 1.3f * z + .9f * time + 2)
            + .2f * Mth.sin(.4f * x + .5f * z + .5f * time + 4.1f));
        float t = Mth.clamp((n - .25f) / .5f, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static void draw(BathSpoutBlockEntity spout, Level level, PoseStack pose, VertexConsumer out, TextureAtlasSprite sprite,
        int color, int rate, int edges, float time) {
        BathSpill field = CACHE.get(spout);
        if (field == null || field.shape != spout.shape() || field.rim != spout.rimY()) {
            if (spout.shape().columns().size() > 400) {
                return;
            }
            field = new BathSpill(spout, level);
            CACHE.put(spout, field);
        } else if (Util.getMillis() - field.looked >= LOOK_AGAIN) {
            // The ground round the bath may have been built on.
            var again = field.lookRound(level);
            field.looked = Util.getMillis();
            if (!Arrays.equals(again, field.tops)) {
                field = new BathSpill(spout, level);
                CACHE.put(spout, field);
            }
        }
        field.render(spout, level, pose, out, sprite, color, rate, edges, time);
    }

    private void render(BathSpoutBlockEntity spout, Level level, PoseStack pose, VertexConsumer out, TextureAtlasSprite sprite,
        int color, int rate, int edges, float time) {
        var origin = spout.getBlockPos();
        float volume = Mth.sqrt(Math.min(1, Math.max(2, rate / Math.max(1, edges) * 3) / 50f));
        float reach = .9f + 1.7f * volume;
        int vd = depth * QUALITY + 1;
        int vw = width * QUALITY + 1;
        Arrays.fill(alpha, 0);
        for (int i = 0; i < vw; i++) {
            for (int j = 0; j < vd; j++) {
                float d = distance[i * vd + j];
                if (d > RING || Float.isNaN(height[i * vd + j])) {
                    continue;
                }
                float x = minX + (float) i / QUALITY;
                float z = minZ + (float) j / QUALITY;
                float surge = surge(x, z, time);
                // Over the top of the wall (the first block out of the bath) wherever it runs; beyond, as far as this surge carries it.
                float run = d <= 1 ? 1 : Mth.clamp(1 - (d - 1) / Math.max(.05f, reach * surge), 0, 1);
                float edge = Mth.clamp(surge / .3f, 0, 1);
                alpha[i * vd + j] = run * run * (3 - 2 * run) * edge;
            }
        }
        int base = Math.min(225, Math.max(color >>> 24, 150) + 40);
        var pose0 = pose.last();
        var cursor = new BlockPos.MutableBlockPos();
        float lift = .03f;
        for (int ci = 0; ci < width; ci++) {
            for (int cj = 0; cj < depth; cj++) {
                float top = tops[ci * depth + cj];
                if (Float.isNaN(top)) {
                    continue;
                }
                int light = 0;
                boolean lit = false;
                for (int a = 0; a < QUALITY; a++) {
                    for (int b = 0; b < QUALITY; b++) {
                        int i0 = ci * QUALITY + a;
                        int j0 = cj * QUALITY + b;
                        float a00 = alpha[i0 * vd + j0];
                        float a10 = alpha[(i0 + 1) * vd + j0];
                        float a11 = alpha[(i0 + 1) * vd + j0 + 1];
                        float a01 = alpha[i0 * vd + j0 + 1];
                        if (a00 + a10 + a11 + a01 < .02f) {
                            continue;
                        }
                        if (!lit) {
                            light = LevelRenderer.getLightColor(level, cursor.set(minX + ci, Mth.floor(rim), minZ + cj));
                            lit = true;
                        }
                        vertex(pose0, out, sprite, light, color, base, origin, i0, j0, a00, time, top, lift, a, b, 0, 0);
                        vertex(pose0, out, sprite, light, color, base, origin, i0, j0 + 1, a01, time, top, lift, a, b, 0, 1);
                        vertex(pose0, out, sprite, light, color, base, origin, i0 + 1, j0 + 1, a11, time, top, lift, a, b, 1, 1);
                        vertex(pose0, out, sprite, light, color, base, origin, i0 + 1, j0, a10, time, top, lift, a, b, 1, 0);
                    }
                }
            }
        }
    }

    private void vertex(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, int light, int color, int base, BlockPos origin,
        int i, int j, float alpha, float time, float cellTop, float lift, int a, int b, int du, int dv) {
        int vd = depth * QUALITY + 1;
        float x = minX + (float) i / QUALITY;
        float z = minZ + (float) j / QUALITY;
        float h = height[i * vd + j];
        if (Float.isNaN(h)) {
            h = cellTop;
        }
        // Ripples that run across it, low enough never to dip below the ground.
        float y = h + lift + .007f * alpha * Mth.sin(x * 6.5f + z * 4.2f - time * 3.1f) + .005f * alpha * Mth.sin(x * 3.1f - z * 5.3f + time * 2.3f);
        out.addVertex(pose, x - origin.getX(), y - origin.getY(), z - origin.getZ())
            .setColor((color & 0xffffff) | (int) (base * alpha) << 24)
            .setUv(sprite.getU((a + du) / (float) QUALITY), sprite.getV((b + dv) / (float) QUALITY))
            .setLight(light).setNormal(pose, 0, 1, 0);
    }
}
