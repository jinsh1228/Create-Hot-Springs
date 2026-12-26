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
    static final float LIFT = .006f;
    private static final ResourceLocation BUBBLES = CreateHotSprings.id("block/flume_current");
    private static final int[] DRIFT = { 0, 2, 3, 1, -1, 1, 0, -2, -3, -1, 1, -1, -2, 0, 2, 1 };
    private static final Corner[][][] PATHS = paths();
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int light;
    private final int color, alpha;
    private final float left, span, middle, scale, du, dv;
    private final Function<ResourceLocation, TextureAtlasSprite> atlas;
    private int in, away;

    FlumeCurrent(ChannelEntity channel, PoseStack.Pose pose, MultiBufferSource buffers, Function<ResourceLocation, TextureAtlasSprite> atlas, int light, int tint) {
        this(channel, pose, ShaderWater.current(channel.getLevel(), buffers), atlas, light, tint);
    }

    FlumeCurrent(ChannelEntity channel, PoseStack.Pose pose, VertexConsumer out, Function<ResourceLocation, TextureAtlasSprite> atlas, int light, int tint) {
        this.pose = pose;
        this.atlas = atlas;
        this.out = out;
        this.light = light;
        alpha = Math.min(192, 128 + Math.round(4 * channel.currentFlow()));
        color = moving(tint);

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
        span = 10 * pixel;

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

    private int moving(int tint) {
        return alpha << 24 | FastColor.ARGB32.lerp(.3f, tint, 0xFFE2EFF2) & 0xFFFFFF;
    }

    void slope(Direction side, float width, float from, float top, int tintAbove, float to, float bottom, int tintBelow) {
        int dx = side.getStepX();
        int dz = side.getStepZ();
        int a = moving(tintAbove);
        int b = moving(tintBelow);
        vertex(from * dx + width * dz, top, from * dz - width * dx, 0, from, light, a);
        vertex(from * dx - width * dz, top, from * dz + width * dx, 1, from, light, a);
        vertex(to * dx - width * dz, bottom, to * dz + width * dx, 1, to, light, b);
        vertex(to * dx + width * dz, bottom, to * dz - width * dx, 0, to, light, b);
    }

    void arm(Direction side, boolean leaving, float start, float width, float y, float rim, float edgeY, int edgeLight, int edgeTint, boolean foam) {
        if (leaving) {
            away |= 1 << side.get2DDataValue();
        } else {
            in |= 1 << side.getOpposite().get2DDataValue();
        }
        int dx = side.getStepX();
        int dz = side.getStepZ();
        float near = leaving ? start : -start;
        float far = leaving ? .5f : -.5f;
        int edge = moving(edgeTint);
        vertex(start * dx + width * dz, y, start * dz - width * dx, leaving ? 0 : 1, near, light, color);
        vertex(start * dx - width * dz, y, start * dz + width * dx, leaving ? 1 : 0, near, light, color);
        vertex(.5f * dx - rim * dz, edgeY, .5f * dz + rim * dx, leaving ? 1 : 0, far, edgeLight, edge);
        vertex(.5f * dx + rim * dz, edgeY, .5f * dz - rim * dx, leaving ? 0 : 1, far, edgeLight, edge);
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
                for (var corner : PATHS[from][to]) {
                    vertex(corner.x * width, y, corner.z * width, corner.across, corner.along * width, light, tint);
                }
                if (routes == 1 && from != to) {
                    var exit = Direction.from2DDataValue(to);
                    float across = Direction.from2DDataValue(from).getClockWise() == exit ? -1 : 1;
                    bubbles(exit, across * width * .55f, -.06f, .12f, .15f, y, 0);
                }
            }
        }
    }

    private void vertex(float x, float y, float z, float across, float along, int light, int tint) {
        float u = left + across * span + x * du + z * dv;
        out.addVertex(pose, x, y + LIFT, z).setColor(tint).setUv(u, middle + along * scale).setLight(light).setNormal(pose, 0, 1, 0);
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

    private record Corner(float x, float z, float across, float along) { }

    private static Corner[] straight(Direction flow) {
        int dx = flow.getStepX();
        int dz = flow.getStepZ();
        return new Corner[] {
            new Corner(-dx + dz, -dz - dx, 0, -1), new Corner(-dx - dz, -dz + dx, 1, -1),
            new Corner(dx - dz, dz + dx, 1, 1), new Corner(dx + dz, dz - dx, 0, 1)
        };
    }

    private static Corner[] bend(Direction from, Direction to) {
        boolean clockwise = from.getClockWise() == to;
        float[] steps = { 0, .0625f, .5f, 1 };
        int n = steps.length;
        var grid = new Corner[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                float a = steps[i];
                float b = steps[j];
                float x = (2 * a - 1) * from.getStepX() + (1 - 2 * b) * to.getStepX();
                float z = (2 * a - 1) * from.getStepZ() + (1 - 2 * b) * to.getStepZ();
                // Distance from the inside corner, stretched to reach 1 along both outer walls.
                float radius = (float) Math.sqrt(a * a + b * b - a * a * b * b);
                float along = radius == 0 ? 0 : (a - b) / radius;
                grid[i][j] = new Corner(x, z, clockwise ? 1 - radius : radius, along);
            }
        }
        var path = new Corner[4 * (n - 1) * (n - 1)];
        int k = 0;
        for (int i = 1; i < n; i++) {
            for (int j = 1; j < n; j++) {
                path[k++] = grid[i - 1][j - 1];
                path[k++] = clockwise ? grid[i][j - 1] : grid[i - 1][j];
                path[k++] = grid[i][j];
                path[k++] = clockwise ? grid[i - 1][j] : grid[i][j - 1];
            }
        }
        return path;
    }

    private static Corner[][][] paths() {
        var paths = new Corner[4][4][];
        for (var from : Direction.Plane.HORIZONTAL) {
            for (var to : Direction.Plane.HORIZONTAL) {
                if (from != to.getOpposite()) {
                    paths[from.get2DDataValue()][to.get2DDataValue()] = from == to ? straight(from) : bend(from, to);
                }
            }
        }
        return paths;
    }
}
