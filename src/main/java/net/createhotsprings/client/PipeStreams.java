package net.createhotsprings.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.PipeStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The hot spring water that falls from the open ends of Create's pipes. The ends report themselves every tick, so the falls are drawn with the
 * world and need no renderer on Create's many kinds of pipe.
 */
final class PipeStreams {
    /** An end that has not reported for this long is gone. A network that is laid out anew loses sight of its ends for less. */
    private static final int PATIENCE = 10;
    private static final double FAR = 96;
    private static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");
    private static final ResourceLocation CASCADE = CreateHotSprings.id("block/thermal_cascade");
    private static final ResourceLocation FOAM = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final float HALF_WIDTH = .2f;

    private record End(BlockPos pipe, Direction side) { }

    private static final class Seen {
        private PipeStream stream;
        private int age;
    }

    private static final Map<End, Seen> ENDS = new HashMap<>();
    private static Level world;

    private PipeStreams() { }

    static void see(Level level, PipeStream stream) {
        if (level != Minecraft.getInstance().level) {
            return;
        }
        var end = new End(stream.pipe(), stream.side());
        if (stream.known() && stream.flow() <= 0) {
            ENDS.remove(end);
            return;
        }
        // An end the client worked out for itself says nothing of the water: what the server last told still holds.
        var seen = stream.known() ? ENDS.computeIfAbsent(end, key -> new Seen()) : ENDS.get(end);
        if (seen != null) {
            seen.stream = stream.known() ? stream : seen.stream;
            seen.age = 0;
        }
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level != world) {
            world = mc.level;
            ENDS.clear();
        }
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        ENDS.values().removeIf(seen -> ++seen.age > PATIENCE);
        ENDS.values().forEach(seen -> ChannelEffects.pipe(seen.stream, mc.level));
    }

    static void render(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || mc.level == null || ENDS.isEmpty()) {
            return;
        }
        var eye = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var out = buffers.getBuffer(RenderType.translucent());
        float time = (mc.level.getGameTime() % 2000 + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;
        for (var seen : ENDS.values()) {
            var stream = seen.stream;
            var pos = stream.pipe();
            var box = new AABB(pos.getX() - 1.5, Math.min(pos.getY(), stream.bottom()) - .5, pos.getZ() - 1.5,
                pos.getX() + 2.5, pos.getY() + 1.5, pos.getZ() + 2.5);
            if (box.distanceToSqr(eye) > FAR * FAR || !event.getFrustum().isVisible(box)) {
                continue;
            }
            pose.pushPose();
            pose.translate(pos.getX() - eye.x, pos.getY() - eye.y, pos.getZ() - eye.z);
            draw(stream, pose, out, LevelRenderer.getLightColor(mc.level, pos.relative(stream.side())), time);
            pose.popPose();
        }
        buffers.endBatch(RenderType.translucent());
    }

    /** Draws a stream with the corner of the pipe's block at the origin. */
    static void draw(PipeStream stream, PoseStack pose, VertexConsumer out, int light, float time) {
        if (stream.flow() <= 0) {
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var water = atlas.apply(CASCADE);
        var foam = atlas.apply(FOAM);
        int color = stream.waterColor();
        int strength = Math.max(2, Math.min(PipeStream.BROADEST, stream.flow()) / 3);
        float lip = stream.lip() - stream.pipe().getY();
        float bottom = stream.bottom() - stream.pipe().getY();
        pose.pushPose();
        pose.translate(.5, 0, .5);
        if (stream.side() == Direction.UP && stream.drowned()) {
            // Water pushed up through the floor of a bath heaves the surface over the mouth.
            if (bottom - lip < 2) {
                ChannelRenderer.impact(pose.last(), out, foam, light, ChannelRenderer.aerated(color, 9, 9), bottom + .01f, 0, time, strength / 2, .1f);
            }
        } else if (stream.side() == Direction.DOWN) {
            if (!stream.drowned()) {
                float height = Math.max(.05f, lip - bottom);
                ChannelRenderer.impact(pose.last(), out, foam, light, ChannelRenderer.aerated(color, 9, 9), bottom, 0, time, strength, height);
                // Two crossed sheets make a round column.
                for (int turn = 0; turn < 2; turn++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(45 + 90 * turn));
                    pose.translate(0, 0, .5 + .06);
                    ChannelRenderer.ribbon(pose.last(), out, water, light, color, lip, height, .02f, 0, HALF_WIDTH, time);
                    pose.popPose();
                }
            }
        } else if (!stream.drowned()) {
            pose.mulPose(Axis.YP.rotationDegrees(180 - stream.runs().toYRot()));
            if (stream.side() == Direction.UP) {
                well(pose.last(), out, atlas.apply(FLOW), light, color, lip, time);
            }
            ChannelRenderer.cascade(pose.last(), out, water, foam, light, color, lip, bottom, 0, HALF_WIDTH, time, strength);
        }
        pose.popPose();
    }

    /** The water standing over the mouth of an upright pipe and running to the edge it spills over, toward local -Z. */
    private static void well(PoseStack.Pose p, VertexConsumer out, net.minecraft.client.renderer.texture.TextureAtlasSprite water, int light, int color,
        float y, float time) {
        float scroll = -time * .5f % 1;
        float back = .25f;
        float w = HALF_WIDTH + .03f;
        float base = 1.001f;
        float swell = y + .05f;
        quad(p, out, water, light, color, scroll, new float[] {-w, swell, back, w, swell, back, w, y, -.5f, -w, y, -.5f}, 0, 1, 0);
        quad(p, out, water, light, color, scroll, new float[] {-w, base, back, w, base, back, w, swell, back, -w, swell, back}, 0, 0, 1);
        quad(p, out, water, light, color, scroll, new float[] {-w, base, -.5f, -w, base, back, -w, swell, back, -w, y, -.5f}, -1, 0, 0);
        quad(p, out, water, light, color, scroll, new float[] {w, base, back, w, base, -.5f, w, y, -.5f, w, swell, back}, 1, 0, 0);
    }

    private static void quad(PoseStack.Pose p, VertexConsumer out, net.minecraft.client.renderer.texture.TextureAtlasSprite water, int light, int color,
        float scroll, float[] at, float nx, float ny, float nz) {
        float[] u = {0, .5f, .5f, 0};
        float[] v = {.5f, .5f, 0, 0};
        for (int i = 0; i < 4; i++) {
            out.addVertex(p, at[i * 3], at[i * 3 + 1], at[i * 3 + 2]).setColor(color).setUv(water.getU(u[i]), water.getV(v[i] - scroll * .5f))
                .setLight(light).setNormal(p, nx, ny, nz);
        }
    }
}
