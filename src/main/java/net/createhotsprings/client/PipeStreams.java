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
import net.minecraft.client.renderer.MultiBufferSource;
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
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || mc.level == null || ENDS.isEmpty() || ShaderPacks.shadows()) {
            return;
        }
        var eye = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var out = ShaderWater.falling(mc.level, buffers);
        float time = (mc.level.getGameTime() % 2000 + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;
        for (var entry : ENDS.entrySet()) {
            var stream = entry.getValue().stream;
            var pos = stream.pipe();
            var box = new AABB(pos.getX() - 1.5, Math.min(pos.getY() - stream.beside(), stream.bottom()) - .5, pos.getZ() - 1.5,
                pos.getX() + 2.5, pos.getY() + 1.5, pos.getZ() + 2.5);
            if (box.distanceToSqr(eye) > FAR * FAR || !event.getFrustum().isVisible(box)) {
                continue;
            }
            pose.pushPose();
            pose.translate(pos.getX() - eye.x, pos.getY() - eye.y, pos.getZ() - eye.z);
            draw(stream, mc.level, entry.getKey(), pose, buffers, out, LevelRenderer.getLightColor(mc.level, pos.relative(stream.side())), time);
            pose.popPose();
        }
        ShaderWater.finishFalling();
    }

    /** Draws a stream with the corner of the pipe's block at the origin. */
    static void draw(PipeStream stream, Level level, Object key, PoseStack pose, MultiBufferSource buffers, VertexConsumer out, int light, float time) {
        if (stream.flow() <= 0 || stream.drowned() && !stream.heaves()) {
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var water = atlas.apply(CASCADE);
        int color = stream.waterColor();
        float lip = stream.lip() - stream.pipe().getY();
        float bottom = stream.bottom() - stream.pipe().getY();
        var flume = stream.drowned() || stream.side() == Direction.DOWN ? null : stream.caught(level);
        if (!stream.drowned()) {
            pose.pushPose();
            pose.translate(.5, 0, .5);
            if (stream.side() == Direction.DOWN) {
                // Two crossed sheets make a round column.
                for (int turn = 0; turn < 2; turn++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(45 + 90 * turn));
                    pose.translate(0, 0, .5 + .06);
                    ChannelRenderer.ribbon(pose.last(), out, water, light, color, lip, Math.max(.05f, lip - bottom), .02f, 0, PipeStream.HALF_WIDTH, null, null, null);
                    pose.popPose();
                }
            } else {
                pose.mulPose(Axis.YP.rotationDegrees(180 - stream.runs().toYRot()));
                FallLip over = null;
                if (stream.side() == Direction.UP) {
                    well(pose.last(), out, atlas.apply(FLOW), light, color, lip);
                    over = new FallLip(atlas.apply(FLOW), new FallLip.Skin(.25f, .5f, .25f / PipeStream.HALF_WIDTH, 0, 0, .5f), color, light);
                }
                ChannelRenderer.cascade(pose.last(), out, water, light, color, lip, bottom, 0, PipeStream.HALF_WIDTH,
                    Math.max(2, Math.min(PipeStream.BROADEST, stream.flow()) / 3), over, flume, FallTear.out(level, buffers, flume));
            }
            pose.popPose();
        }
        JetFoot.land(level, stream.pipe(), key, 0, stream.strike(), stream.runs().getStepX(), stream.runs().getStepZ(), PipeStream.HALF_WIDTH,
            stream.force(), pose, buffers);
        if (flume != null) {
            float reach = net.createhotsprings.flow.ChannelEntity.fallReach(Math.max(2, Math.min(PipeStream.BROADEST, stream.flow()) / 3), lip - bottom, 0);
            ChannelRenderer.spills(level, stream.pipe(), key, 0, flume, stream.runs(), lip, bottom, reach, PipeStream.HALF_WIDTH,
                Math.min(PipeStream.BROADEST, stream.flow()), pose, buffers);
        }
    }

    /** The water standing over the mouth of an upright pipe and running to the edge it spills over, toward local -Z. */
    private static void well(PoseStack.Pose p, VertexConsumer out, net.minecraft.client.renderer.texture.TextureAtlasSprite water, int light, int color,
        float y) {
        float back = .25f;
        float w = PipeStream.HALF_WIDTH + .03f;
        float base = 1.001f;
        float swell = y + .05f;
        quad(p, out, water, light, color, new float[] {-w, swell, back, w, swell, back, w, y, -.5f, -w, y, -.5f}, 0, 1, 0);
        quad(p, out, water, light, color, new float[] {-w, base, back, w, base, back, w, swell, back, -w, swell, back}, 0, 0, 1);
        quad(p, out, water, light, color, new float[] {-w, base, -.5f, -w, base, back, -w, swell, back, -w, y, -.5f}, -1, 0, 0);
        quad(p, out, water, light, color, new float[] {w, base, back, w, base, -.5f, w, y, -.5f, w, swell, back}, 1, 0, 0);
    }

    private static void quad(PoseStack.Pose p, VertexConsumer out, net.minecraft.client.renderer.texture.TextureAtlasSprite water, int light, int color,
        float[] at, float nx, float ny, float nz) {
        float[] u = {0, .5f, .5f, 0};
        float[] v = {0, 0, .5f, .5f};
        for (int i = 0; i < 4; i++) {
            out.addVertex(p, at[i * 3], at[i * 3 + 1], at[i * 3 + 2]).setColor(color).setUv(water.getU(u[i]), water.getV(v[i]))
                .setLight(light).setNormal(p, nx, ny, nz);
        }
    }
}
