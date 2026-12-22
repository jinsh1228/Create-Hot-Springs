package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.client.StreamFall.Columns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;

/**
 * What a fall of a hot river does to the pool it lands in: white water heaped up against its foot, foam that spreads over the pool and thins
 * out, and rings that run outward. It moves, so it is drawn every frame after the water of the chunks, on water only. All of it grows with
 * the height of the fall and the flow.
 */
final class StreamFoot {
    private static final ResourceLocation FOAM = CreateHotSprings.id("block/stream_foam");
    /** Each block of the pool is cut into this many pieces each way. */
    private static final int PIECES = 4;
    private static final int ROUND = 4;
    private static final int OUTWARD = 4;
    private static final int WHITE = 0xF4FBFA;

    /** Where the water of one falling column strikes, on the side it comes from. */
    record Landing(BlockPos pool, Direction from, float drop, int flow, boolean leftEnd, boolean rightEnd) {
        /** How hard it strikes, 0 to 1. */
        float force() {
            return force(drop, flow);
        }

        static float force(float drop, int flow) {
            return Mth.clamp(.12f + .15f * Mth.sqrt(drop) + .03f * Mth.sqrt(flow), .15f, 1);
        }

        /** How far the foam spreads, in blocks. */
        float spread() {
            return .8f + 5.4f * force();
        }

        /** The middle of the line on which it strikes. */
        Vec3 strike() {
            double away = StreamFall.reach(drop) - .5;
            return new Vec3(pool.getX() + .5 - from.getStepX() * away, pool.getY() + 1, pool.getZ() + .5 - from.getStepZ() * away);
        }
    }

    /** One block of foaming water: how far each corner of its pieces is from the fall, how near that is for the fall, and its surface. */
    private record Foam(BlockPos pos, float[] distance, float[] near, float[] height) { }

    private final List<Landing> landings = new ArrayList<>();
    private final Map<BlockPos, Foam> foam = new HashMap<>();

    /** Looks at one falling column. */
    void add(Columns columns, int x, int z, int flow) {
        var fall = columns.at(x, z);
        if (fall == null || !fall.falls()) {
            return;
        }
        for (var side : Direction.Plane.HORIZONTAL) {
            var lip = StreamFall.lip(columns, x, z, fall, side);
            if (lip == null) {
                continue;
            }
            var along = side.getClockWise();
            var landing = new Landing(new BlockPos(x, fall.surface(), z), side, lip + StreamFall.LIP - fall.surface() - 1, flow,
                !joins(columns, x, z, fall.surface(), side, along), !joins(columns, x, z, fall.surface(), side, along.getOpposite()));
            landings.add(landing);
            spread(columns, landing);
        }
    }

    private static boolean joins(Columns columns, int x, int z, int surface, Direction side, Direction along) {
        var beside = columns.at(x + along.getStepX(), z + along.getStepZ());
        return beside != null && beside.surface() == surface && beside.falls()
            && StreamFall.lip(columns, x + along.getStepX(), z + along.getStepZ(), beside, side) != null;
    }

    private void spread(Columns columns, Landing landing) {
        var strike = landing.strike();
        float spread = landing.spread();
        int range = Mth.ceil(spread);
        double halfX = landing.from().getAxis() == Direction.Axis.Z ? .5 : 0;
        double halfZ = .5 - halfX;
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                var pos = landing.pool().offset(dx, 0, dz);
                var water = columns.at(pos.getX(), pos.getZ());
                if (water == null || water.surface() != pos.getY()) {
                    continue;
                }
                var cell = foam.get(pos);
                if (cell == null) {
                    int corners = (PIECES + 1) * (PIECES + 1);
                    cell = new Foam(pos, new float[corners], new float[corners], heights(columns, pos));
                    java.util.Arrays.fill(cell.distance(), Float.MAX_VALUE);
                    foam.put(pos, cell);
                }
                for (int i = 0; i <= PIECES; i++) {
                    for (int j = 0; j <= PIECES; j++) {
                        double ax = Math.max(0, Math.abs(pos.getX() + (double) i / PIECES - strike.x) - halfX);
                        double az = Math.max(0, Math.abs(pos.getZ() + (double) j / PIECES - strike.z) - halfZ);
                        float distance = (float) Math.sqrt(ax * ax + az * az);
                        int k = i * (PIECES + 1) + j;
                        cell.distance()[k] = Math.min(cell.distance()[k], distance);
                        cell.near()[k] = Math.max(cell.near()[k], 1 - distance / spread);
                    }
                }
            }
        }
    }

    /** The game lifts the surface of water at every corner that touches falling water. */
    private static float[] heights(Columns columns, BlockPos pos) {
        var heights = new float[4];
        for (int corner = 0; corner < 4; corner++) {
            heights[corner] = StreamFall.LIP + .014f;
            for (int touching = 0; touching < 4; touching++) {
                var water = columns.at(pos.getX() + (corner & 1) - (touching & 1), pos.getZ() + (corner >> 1) - (touching >> 1));
                if (water != null && water.surface() <= pos.getY() && water.top() > pos.getY()) {
                    heights[corner] = 1;
                }
            }
        }
        return heights;
    }

    List<Landing> landings() {
        return landings;
    }

    /** Draws everything within a distance of the eye. The pose stands at origin; time is in seconds. */
    void draw(BlockAndTintGetter level, PoseStack pose, VertexConsumer out, Vec3 origin, Vec3 eye, double range, float time) {
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(FOAM);
        for (var cell : foam.values()) {
            double away = eye.distanceToSqr(Vec3.atCenterOf(cell.pos()));
            if (away < range * range) {
                foam(level, pose.last(), out, sprite, origin, cell, time, away < 28 * 28 ? 1 : 2);
            }
        }
        for (var landing : landings) {
            if (eye.distanceToSqr(landing.strike()) < range * range) {
                heap(level, pose.last(), out, sprite, origin, landing, time);
            }
        }
    }

    private static void foam(BlockAndTintGetter level, PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, Vec3 origin, Foam cell,
            float time, int step) {
        var pos = cell.pos();
        int side = PIECES + 1;
        var alpha = new int[side * side];
        int most = 0;
        for (int i = 0; i <= PIECES; i += step) {
            for (int j = 0; j <= PIECES; j += step) {
                int k = i * side + j;
                float near = cell.near()[k];
                if (near <= 0) {
                    continue;
                }
                double x = pos.getX() + (double) i / PIECES;
                double z = pos.getZ() + (double) j / PIECES;
                double uneven = StreamFilm.noise(x * 1.15, time * .7, z * 1.15);
                double churned = Mth.clamp(Math.pow(near, 1.35) * (.75 + 1.7 * uneven), 0, 1);
                double ring = Math.max(0, Math.sin((cell.distance()[k] * .85 - time * .75 + .12 * uneven) * Mth.TWO_PI));
                double seen = Math.max(churned, .55 * ring * ring * Math.min(1, near * 1.8));
                alpha[k] = (int) (245 * seen);
                most = Math.max(most, alpha[k]);
            }
        }
        if (most < 5) {
            return;
        }
        int light = LevelRenderer.getLightColor(level, pos.above());
        float x0 = (float) (pos.getX() - origin.x);
        float y0 = (float) (pos.getY() - origin.y) + .022f;
        float z0 = (float) (pos.getZ() - origin.z);
        for (int i = 0; i < PIECES; i += step) {
            for (int j = 0; j < PIECES; j += step) {
                int[][] corners = { { i, j }, { i, j + step }, { i + step, j + step }, { i + step, j } };
                if (alpha[i * side + j] + alpha[i * side + j + step] + alpha[(i + step) * side + j + step] + alpha[(i + step) * side + j] < 8) {
                    continue;
                }
                for (int[] corner : corners) {
                    float u = (float) corner[0] / PIECES;
                    float v = (float) corner[1] / PIECES;
                    float y = (float) Mth.lerp2(u, v, cell.height()[0], cell.height()[1], cell.height()[2], cell.height()[3]);
                    out.addVertex(p, x0 + u, y0 + y, z0 + v).setColor(alpha[corner[0] * side + corner[1]] << 24 | WHITE)
                        .setUv(sprite.getU(((pos.getX() & 1) + u) / 2), sprite.getV(((pos.getZ() & 1) + v) / 2)).setLight(light)
                        .setNormal(p, 0, 1, 0);
                }
            }
        }
    }

    /** White water piled against the foot of the fall and falling away from it, carried round the ends of a broad fall. */
    private static void heap(BlockAndTintGetter level, PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, Vec3 origin,
            Landing landing, float time) {
        int light = LevelRenderer.getLightColor(level, landing.pool().above());
        var strike = landing.strike();
        // Seen from above, lateral runs to the right of someone who looks along outward.
        var outward = landing.from().getOpposite();
        var lateral = outward.getClockWise();
        for (int part = 0; part < ROUND; part++) {
            strip(p, out, sprite, light, origin, strike, outward, lateral, landing.force(), time, (float) part / ROUND - .5f,
                (part + 1f) / ROUND - .5f, 0, 0);
        }
        for (int part = 0; part < ROUND; part++) {
            float a = Mth.HALF_PI * part / ROUND;
            float b = Mth.HALF_PI * (part + 1) / ROUND;
            if (landing.rightEnd()) {
                strip(p, out, sprite, light, origin, strike, outward, lateral, landing.force(), time, .5f, .5f, a, b);
            }
            if (landing.leftEnd()) {
                strip(p, out, sprite, light, origin, strike, outward, lateral, landing.force(), time, -.5f, -.5f, -b, -a);
            }
        }
    }

    private static void strip(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, Vec3 origin, Vec3 strike,
            Direction outward, Direction lateral, float force, float time, float from, float to, float angleFrom, float angleTo) {
        var a = ray(origin, strike, outward, lateral, force, time, from, angleFrom);
        var b = ray(origin, strike, outward, lateral, force, time, to, angleTo);
        for (int i = 0; i < OUTWARD; i++) {
            corner(p, out, sprite, light, a, (float) i / OUTWARD);
            corner(p, out, sprite, light, b, (float) i / OUTWARD);
            corner(p, out, sprite, light, b, (i + 1f) / OUTWARD);
            corner(p, out, sprite, light, a, (i + 1f) / OUTWARD);
        }
    }

    /** One line down the heap: from its crest at the fall outward to the pool. */
    private record Ray(float x, float y, float z, float dx, float dz, float height, float length, float u) { }

    private static Ray ray(Vec3 origin, Vec3 strike, Direction outward, Direction lateral, float force, float time, float along, float angle) {
        double x = strike.x + lateral.getStepX() * along;
        double z = strike.z + lateral.getStepZ() * along;
        float dx = Mth.cos(angle) * outward.getStepX() + Mth.sin(angle) * lateral.getStepX();
        float dz = Mth.cos(angle) * outward.getStepZ() + Mth.sin(angle) * lateral.getStepZ();
        // By place, so that the heaps of neighbouring blocks join.
        double surge = StreamFilm.noise((x + .5 * dx) * 2.6, time * 2.6, (z + .5 * dz) * 2.6);
        double sway = StreamFilm.noise((x + .5 * dx) * 1.9 + 31, time * 1.7, (z + .5 * dz) * 1.9 + 7);
        float height = (float) ((.12 + .85 * force) * (.35 + 1.1 * surge));
        float length = (float) ((.3 + .95 * force) * (.65 + .7 * sway));
        return new Ray((float) (x - origin.x), (float) (strike.y - origin.y), (float) (z - origin.z), dx, dz, height, length,
            Mth.frac(along + .5f) * .5f + Math.abs(angle) / Mth.TWO_PI);
    }

    private static void corner(PoseStack.Pose p, VertexConsumer out, TextureAtlasSprite sprite, int light, Ray ray, float t) {
        // The crest reaches a little into the falling water, which hides where the two meet.
        float away = ray.length() * t - .12f;
        float y = ray.y() + .03f + ray.height() * (1 - t) * (1 - t);
        int alpha = (int) (250 * (1 - t * t));
        out.addVertex(p, ray.x() + ray.dx() * away, y, ray.z() + ray.dz() * away).setColor(alpha << 24 | WHITE)
            .setUv(sprite.getU(ray.u()), sprite.getV(t / 2)).setLight(light).setNormal(p, 0, 1, 0);
    }
}
