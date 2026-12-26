package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The water of baths, flumes and spouts in the world while no shader pack is in use. It waits here until every body and its shadow is drawn,
 * and is then laid over them. In the buffers of the game the order is not certain: Iris keeps skins and shadows back and would draw
 * them over the water in which they stand.
 */
final class WorldWater {
    /**
     * The surface and the cloudiness of standing water. It is a block entity, not chunk terrain. Keep the depth test against opaque
     * geometry, but never occlude a swimmer whose skin or armour is submitted in a later batch.
     */
    private static final RenderType SURFACE = standing("hot_spring_surface");
    /** What hangs in the water, drawn before the surface: sorted together, the small pieces of a surface could end up below it. */
    private static final RenderType CLOUDS = standing("hot_spring_clouds");
    private static final RenderType CURRENT = standing("hot_spring_current");
    /** Like the translucent blocks of the game. Those have a target of their own with "Fabulous!" graphics, which is emptied after this is drawn. */
    private static final RenderType RUNNING = RenderType.create("hot_spring_running", DefaultVertexFormat.BLOCK,
        VertexFormat.Mode.QUADS, 262144, false, true, RenderType.CompositeState.builder()
            .setShaderState(RenderStateShard.RENDERTYPE_TRANSLUCENT_SHADER)
            .setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setOutputState(RenderStateShard.ITEM_ENTITY_TARGET)
            .createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFERS = buffers();
    private static boolean waiting;
    private static int frame;
    private static long ended;
    private static long lasted;
    /** What stays on the graphics card and is to be drawn in this frame. */
    private static final List<WaterBuffer.Seen> KEPT_CRUSTS = new ArrayList<>();
    private static final List<WaterBuffer.Seen> KEPT_CLOUDS = new ArrayList<>();
    private static final List<WaterBuffer.Seen> KEPT_SURFACES = new ArrayList<>();
    private static final List<WaterBuffer.Seen> KEPT_RUNNING = new ArrayList<>();

    private WorldWater() { }

    private static RenderType standing(String name) {
        return RenderType.create(name, DefaultVertexFormat.BLOCK,
            VertexFormat.Mode.QUADS, 262144, false, true, RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.RENDERTYPE_TRANSLUCENT_MOVING_BLOCK_SHADER)
                .setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED)
                .setLightmapState(RenderStateShard.LIGHTMAP)
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                .setOutputState(RenderStateShard.ITEM_ENTITY_TARGET)
                .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .createCompositeState(false));
    }

    private static MultiBufferSource.BufferSource buffers() {
        var fixed = new Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder>();
        fixed.put(CLOUDS, new ByteBufferBuilder(CLOUDS.bufferSize()));
        fixed.put(SURFACE, new ByteBufferBuilder(SURFACE.bufferSize()));
        fixed.put(RUNNING, new ByteBufferBuilder(RUNNING.bufferSize()));
        fixed.put(CURRENT, new ByteBufferBuilder(CURRENT.bufferSize()));
        return MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(256));
    }

    static VertexConsumer surface() {
        waiting = true;
        return BUFFERS.getBuffer(SURFACE);
    }

    static VertexConsumer clouds() {
        waiting = true;
        return BUFFERS.getBuffer(CLOUDS);
    }

    static VertexConsumer running() {
        waiting = true;
        return BUFFERS.getBuffer(RUNNING);
    }

    static VertexConsumer current() {
        waiting = true;
        return BUFFERS.getBuffer(CURRENT);
    }

    /** Another number in every frame. */
    static int frame() {
        return frame;
    }

    /** How long the last frame took, in nanoseconds. */
    static long lasted() {
        return lasted;
    }

    static void crust(WaterBuffer water, PoseStack.Pose pose) {
        keep(KEPT_CRUSTS, water, pose);
    }

    static void clouds(WaterBuffer water, PoseStack.Pose pose) {
        keep(KEPT_CLOUDS, water, pose);
    }

    static void surface(WaterBuffer water, PoseStack.Pose pose) {
        keep(KEPT_SURFACES, water, pose);
    }

    static void running(WaterBuffer water, PoseStack.Pose pose) {
        keep(KEPT_RUNNING, water, pose);
    }

    private static void keep(List<WaterBuffer.Seen> all, WaterBuffer water, PoseStack.Pose pose) {
        var seen = water.seen(pose);
        if (seen != null) {
            waiting = true;
            all.add(seen);
        }
    }

    static void render(RenderLevelStageEvent event) {
        if (waiting && event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            // Bodies and their shadows first.
            Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
            draw();
            WaterBuffer.sweep();
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            frame++;
            long now = System.nanoTime();
            lasted = now - ended;
            ended = now;
        }
    }

    static void draw() {
        waiting = false;
        draw(MineralFilm.BATH, KEPT_CRUSTS);
        draw(CLOUDS, KEPT_CLOUDS);
        BUFFERS.endBatch(CLOUDS);
        draw(SURFACE, KEPT_SURFACES);
        BUFFERS.endBatch(SURFACE);
        // It hides what is drawn behind it later: the farthest first, and before the falls, which stand in front of the walls it runs down.
        draw(RUNNING, KEPT_RUNNING);
        BUFFERS.endBatch(RUNNING);
        BUFFERS.endBatch(CURRENT);
    }

    private static void draw(RenderType type, List<WaterBuffer.Seen> all) {
        if (!all.isEmpty()) {
            all.sort(Comparator.comparingDouble(WaterBuffer.Seen::squared).reversed());
            WaterBuffer.draw(type, all);
            all.clear();
        }
    }
}
