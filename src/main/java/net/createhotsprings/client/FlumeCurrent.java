package net.createhotsprings.client;

import javax.annotation.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.FlumePorts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Sliding highlights above the tinted surface. The grade counts level connections, including turns. */
final class FlumeCurrent {
    static final ResourceLocation SPRITE = CreateHotSprings.id("block/flume_current");
    private static final Section[][][] PATHS = paths();
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int light;
    private final int color;
    private final float left, right, middle, skew, scale;
    private int in, away;

    FlumeCurrent(ChannelEntity channel, float partial, PoseStack.Pose pose, MultiBufferSource buffers, TextureAtlasSprite sprite, int light) {
        this.pose = pose;
        out = ShaderWater.current(channel.getLevel(), buffers);
        this.light = light;
        color = Math.min(255, 160 + 4 * channel.flow()) << 24 | 0xF1FCFF;
        left = sprite.getU(.1875f);
        right = sprite.getU(.8125f);
        // Four blocks of water, with enough repeated at each end to slide a whole block without crossing the atlas edge.
        var level = channel.getLevel();
        float ticks = level != Minecraft.getInstance().level && CreateHotSprings.hasCreate()
            ? CreatePonder.ticks(level) : (level.getGameTime() & 63) + partial;
        float start = Mth.positiveModulo(channel.grade() - ticks / 16, 4);
        scale = (sprite.getV1() - sprite.getV0()) / 6;
        middle = sprite.getV0() + (start + 1) * scale;
        skew = .08f * Mth.sin(ticks * Mth.TWO_PI / 32) * scale;
    }

    static boolean feeds(@Nullable ChannelEntity other, Direction toward) {
        if (other == null || other.flow() == 0) {
            return false;
        }
        int bit = FlumePorts.bit(other.facing(), toward);
        return bit != 8 && FlumePorts.open(other.getBlockState(), bit) && other.fall(Integer.numberOfTrailingZeros(bit)) == 0;
    }

    void arm(Direction side, boolean leaving, float start, float width, float y, float rim, float edgeY, int edgeLight) {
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
    }

    void centre(float width, float y) {
        int routes = Math.max(1, Integer.bitCount(in)) * Integer.bitCount(away);
        int tint = routes <= 1 ? color : (color >>> 24) * 2 / (routes + 1) << 24 | color & 0xFFFFFF;
        for (int exits = away; exits != 0; exits &= exits - 1) {
            int to = Integer.numberOfTrailingZeros(exits);
            for (int entries = in == 0 ? 1 << to : in; entries != 0; entries &= entries - 1) {
                var path = PATHS[Integer.numberOfTrailingZeros(entries)][to];
                for (int i = 1; i < path.length; i++) {
                    var a = path[i - 1];
                    var b = path[i];
                    vertex(a.x0 * width, y, a.z0 * width, false, a.along * width, light, tint);
                    vertex(a.x1 * width, y, a.z1 * width, true, a.along * width, light, tint);
                    vertex(b.x1 * width, y, b.z1 * width, true, b.along * width, light, tint);
                    vertex(b.x0 * width, y, b.z0 * width, false, b.along * width, light, tint);
                }
            }
        }
    }

    private void vertex(float x, float y, float z, boolean onRight, float along, int light, int tint) {
        float v = middle + along * scale + (onRight ? skew : -skew);
        out.addVertex(pose, x, y + .006f, z).setColor(tint).setUv(onRight ? right : left, v).setLight(light).setNormal(pose, 0, 1, 0);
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
