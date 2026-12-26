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
import net.minecraft.util.FastColor;

/** One frame per tick. A row of the sprite holds four combinations of the two end patterns. */
final class FlumeCurrent {
    static final ResourceLocation SPRITE = CreateHotSprings.id("block/flume_current");
    private static final Section[][][] PATHS = paths();
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int light;
    private final int color;
    private final float left, right, middle, scale;
    private final TextureAtlasSprite sprite;
    private final int tick;
    private int in, away;

    FlumeCurrent(ChannelEntity channel, @Nullable ChannelEntity above, PoseStack.Pose pose, MultiBufferSource buffers, TextureAtlasSprite sprite, int light) {
        this.pose = pose;
        this.sprite = sprite;
        var level = channel.getLevel();
        out = ShaderWater.current(level, buffers);
        this.light = light;
        int tint = FastColor.ARGB32.lerp(.42f, channel.waterColor(), 0xFFDDEEF2);
        color = Math.min(255, 176 + 4 * channel.flow()) << 24 | tint & 0xFFFFFF;
        tick = (level != Minecraft.getInstance().level && CreateHotSprings.hasCreate()
            ? (int) CreatePonder.ticks(level) : (int) level.getGameTime()) & 31;
        int height = 2 * channel.getBlockPos().getY();
        int start = height + channel.grade();
        int end = start + 1;
        boolean slope = channel.slope();
        if (slope) {
            // Level connections count up from the last descent. A slope resets that count at its lower end.
            start = height + (int) (2 * channel.inletOffset());
            if (above != null && !above.slope()) {
                start += above.grade() + 1;
            }
            end = height + (int) (2 * channel.outletOffset());
        }
        int variant = (start & 2) | (end >> 1 & 1);
        left = sprite.getU((variant * 12 + 1) / 64f);
        right = sprite.getU((variant * 12 + 11) / 64f);
        // A tick advances one pixel. Fourteen pixels down a slope take less time than sixteen on the level.
        scale = (sprite.getV1() - sprite.getV0()) * (slope ? 14 : 16) / 1024;
        middle = sprite.getV((tick * 32 + (slope ? 23 : 8)) / 1024f);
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
        out.addVertex(pose, x, y + .006f, z).setColor(tint).setUv(onRight ? right : left, middle + along * scale).setLight(light).setNormal(pose, 0, 1, 0);
    }

    private void bubbles(Direction side, float across, float along, float w, float h, float y, float rise) {
        float u = sprite.getU(.75f);
        float v = sprite.getV((tick & 15) / 64f);
        float end = sprite.getV(((tick & 15) + 1) / 64f);
        bubble(side, across - w, along - h, y - rise, u, v);
        bubble(side, across + w, along - h, y - rise, sprite.getU1(), v);
        bubble(side, across + w, along + h, y + rise, sprite.getU1(), end);
        bubble(side, across - w, along + h, y + rise, u, end);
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
