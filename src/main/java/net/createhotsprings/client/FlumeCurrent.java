package net.createhotsprings.client;

import java.util.function.Function;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumePorts;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

final class FlumeCurrent {
    private static final ResourceLocation BUBBLES = CreateHotSprings.id("block/flume_current");
    private static final int[] DRIFT = { 0, 2, 3, 1, -1, 1, 0, -2, -3, -1, 1, -1, -2, 0, 2, 1 };
    private static final Section[][][] PATHS = paths();
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int light;
    private final int color;
    private final float left, right, middle, scale, du, dv;
    private final Function<ResourceLocation, TextureAtlasSprite> atlas;
    private int in, away;

    FlumeCurrent(ChannelEntity channel, PoseStack.Pose pose, MultiBufferSource buffers, Function<ResourceLocation, TextureAtlasSprite> atlas, int light) {
        this.pose = pose;
        this.atlas = atlas;
        out = ShaderWater.current(channel.getLevel(), buffers);
        this.light = light;
        int tint = FastColor.ARGB32.lerp(.3f, channel.waterColor(), 0xFFE2EFF2);
        color = Math.min(192, 128 + 4 * channel.flow()) << 24 | tint & 0xFFFFFF;

        var water = atlas.apply(ChannelRenderer.FLOW);
        var pos = channel.getBlockPos();
        int x = pos.getX();
        int z = pos.getZ();
        // Shift the sample across the stream, using the same offsets on both sides of each joint.
        int west = DRIFT[x & 15];
        int east = DRIFT[(x + 1) & 15];
        int north = DRIFT[(z + 5) & 15];
        int south = DRIFT[(z + 6) & 15];
        float centre = 16 + (west + east + north + south) * .5f;
        float pixel = (water.getU1() - water.getU0()) / 32;
        du = (east - west) * pixel;
        dv = (south - north) * pixel;
        left = water.getU((centre - 5) / 32);
        right = water.getU((centre + 5) / 32);

        // The flow repeats every 16 texels. Crossing a block advances eight, less the drop in height.
        float inlet = channel.inletOffset();
        float start = 4 + ((8 * (x + z) + pos.getY()) & 15) + inlet;
        float length = 8 + channel.outletOffset() - inlet;
        scale = (water.getV1() - water.getV0()) * length / 32;
        middle = water.getV((start + length * .5f) / 32);
    }

    static boolean feeds(@Nullable ChannelEntity other, Direction toward) {
        if (other == null || other.flow() == 0) {
            return false;
        }
        int bit = FlumePorts.bit(other.facing(), toward);
        return bit != 8 && FlumePorts.open(other.getBlockState(), bit) && other.fall(Integer.numberOfTrailingZeros(bit)) == 0;
    }

    void arm(Direction side, boolean leaving, float start, float width, float y, float rim, float edgeY, int edgeLight, boolean foam) {
        if (leaving) {
            away |= 1 << side.get2DDataValue();
        } else {
            in |= 1 << side.getOpposite().get2DDataValue();
        }
        int dx = side.getStepX();
        int dz = side.getStepZ();
        float near = leaving ? start : -start;
        float far = leaving ? .5f : -.5f;
        vertex(start * dx + width * dz, y, start * dz - width * dx, !leaving, near, light, color);
        vertex(start * dx - width * dz, y, start * dz + width * dx, leaving, near, light, color);
        vertex(.5f * dx - rim * dz, edgeY, .5f * dz + rim * dx, leaving, far, edgeLight, color);
        vertex(.5f * dx + rim * dz, edgeY, .5f * dz - rim * dx, !leaving, far, edgeLight, color);
        if (foam) {
            float middle = (start + .5f) * .5f;
            float h = leaving ? .14f : .085f;
            float rise = (edgeY - y) * h / (.5f - start);
            bubbles(leaving ? side : side.getOpposite(), 0, leaving ? middle : -middle, .22f, h,
                (y + edgeY) * .5f, leaving ? rise : -rise);
        }
    }

    void centre(float width, float y) {
        int routes = Math.max(1, Integer.bitCount(in)) * Integer.bitCount(away);
        int tint = routes <= 1 ? color : (color >>> 24) * 2 / (routes + 1) << 24 | color & 0xFFFFFF;
        for (int exits = away; exits != 0; exits &= exits - 1) {
            int to = Integer.numberOfTrailingZeros(exits);
            for (int entries = in == 0 ? 1 << to : in; entries != 0; entries &= entries - 1) {
                int from = Integer.numberOfTrailingZeros(entries);
                var path = PATHS[from][to];
                for (int i = 1; i < path.length; i++) {
                    var a = path[i - 1];
                    var b = path[i];
                    vertex(a.x0 * width, y, a.z0 * width, false, a.along * width, light, tint);
                    vertex(a.x1 * width, y, a.z1 * width, true, a.along * width, light, tint);
                    vertex(b.x1 * width, y, b.z1 * width, true, b.along * width, light, tint);
                    vertex(b.x0 * width, y, b.z0 * width, false, b.along * width, light, tint);
                }
                if (routes == 1 && from != to) {
                    var exit = Direction.from2DDataValue(to);
                    float across = Direction.from2DDataValue(from).getClockWise() == exit ? -1 : 1;
                    bubbles(exit, across * width * .55f, -.06f, .12f, .15f, y, 0);
                }
            }
        }
    }

    private void vertex(float x, float y, float z, boolean onRight, float along, int light, int tint) {
        float u = (onRight ? right : left) + x * du + z * dv;
        out.addVertex(pose, x, y + .006f, z).setColor(tint).setUv(u, middle + along * scale).setLight(light).setNormal(pose, 0, 1, 0);
    }

    private void bubbles(Direction side, float across, float along, float w, float h, float y, float rise) {
        var sprite = atlas.apply(BUBBLES);
        bubble(side, across - w, along - h, y - rise, sprite.getU0(), sprite.getV0());
        bubble(side, across + w, along - h, y - rise, sprite.getU1(), sprite.getV0());
        bubble(side, across + w, along + h, y + rise, sprite.getU1(), sprite.getV1());
        bubble(side, across - w, along + h, y + rise, sprite.getU0(), sprite.getV1());
    }

    private void bubble(Direction side, float across, float along, float y, float u, float v) {
        float x = side.getStepX() * along - side.getStepZ() * across;
        float z = side.getStepZ() * along + side.getStepX() * across;
        out.addVertex(pose, x, y + .012f, z).setColor(-1).setUv(u, v).setLight(light).setNormal(pose, 0, 1, 0);
    }

    private record Section(float x0, float z0, float x1, float z1, float along) { }

    /** A straight strip or a quadratic bend between the two arms, in units of the half-width. */
    private static Section[][][] paths() {
        var paths = new Section[4][4][];
        for (var from : Direction.Plane.HORIZONTAL) {
            for (var to : Direction.Plane.HORIZONTAL) {
                int pieces = from == to ? 1 : 6;
                var path = new Section[pieces + 1];
                for (int i = 0; i <= pieces; i++) {
                    float t = (float) i / pieces;
                    float x = t * t * to.getStepX() - (1 - t) * (1 - t) * from.getStepX();
                    float z = t * t * to.getStepZ() - (1 - t) * (1 - t) * from.getStepZ();
                    float dx = (1 - t * t) * from.getStepX() + t * (2 - t) * to.getStepX();
                    float dz = (1 - t * t) * from.getStepZ() + t * (2 - t) * to.getStepZ();
                    path[i] = new Section(x + dz, z - dx, x - dz, z + dx, 2 * t - 1);
                }
                paths[from.get2DDataValue()][to.get2DDataValue()] = path;
            }
        }
        return paths;
    }
}
