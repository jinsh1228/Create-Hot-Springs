package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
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

    static void render(RenderLevelStageEvent event) {
        if (waiting && event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            // Bodies and their shadows first.
            Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
            draw();
        }
    }

    static void draw() {
        waiting = false;
        BUFFERS.endBatch(CLOUDS);
        BUFFERS.endBatch(SURFACE);
        BUFFERS.endBatch(RUNNING);
    }
}
