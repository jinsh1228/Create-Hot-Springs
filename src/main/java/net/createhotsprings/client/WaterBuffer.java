package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;

/**
 * Something of a bath in the world that stays on the graphics card from frame to frame, in the space of the block of its bath. It is worked out
 * again only when it may have changed, and sent again only when it has. {@link WorldWater} draws it at its time.
 */
final class WaterBuffer {
    /** One that was not drawn for so long gives its memory back. */
    private static final long FORGET = 5000;
    private static final List<WaterBuffer> HELD = new ArrayList<>();
    private static final ByteBufferBuilder[] VERTICES = { new ByteBufferBuilder(65536), new ByteBufferBuilder(65536) };
    private static final ByteBufferBuilder INDICES = new ByteBufferBuilder(16384);
    private static final CRC32 SUM = new CRC32();
    private static long swept;

    private final int slot;
    private VertexBuffer buffer;
    private BufferBuilder filling;
    private boolean empty = true;
    private long sum;
    private long drawn;

    /** Buffers that are filled at the same time need slots of their own, 0 or 1. */
    WaterBuffer(int slot) {
        this.slot = slot;
    }

    /** Whether it has given its memory back and has to be filled again. */
    boolean lost() {
        return buffer == null && !empty;
    }

    /** Where to put its vertices, in the space of the bath's block; then comes {@link #filled}. */
    VertexConsumer fill() {
        filling = new BufferBuilder(VERTICES[slot], VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        return filling;
    }

    /** For vertices that are never twice the same, in the order in which they are to be drawn. */
    void filled() {
        filled(null, 0, true);
    }

    /** @param order what to draw first: may change only with the vertices or with {@code turn} */
    void filled(VertexSorting order, int turn) {
        filled(order, turn, false);
    }

    private void filled(VertexSorting order, int turn, boolean other) {
        var mesh = filling.build();
        filling = null;
        if (mesh == null) {
            empty = true;
            return;
        }
        if (!other) {
            SUM.reset();
            SUM.update(mesh.vertexBuffer().duplicate());
            long now = SUM.getValue() << 24 ^ (long) mesh.drawState().vertexCount() << 1 ^ turn;
            if (buffer != null && !empty && now == sum) {
                mesh.close();
                return;
            }
            sum = now;
        }
        empty = false;
        if (order != null) {
            mesh.sortQuads(INDICES, order);
        }
        if (buffer == null) {
            buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            HELD.add(this);
        }
        drawn = Util.getMillis();
        buffer.bind();
        buffer.upload(mesh);
        VertexBuffer.unbind();
    }

    /** One that is to be drawn in this frame, and where its block stands as seen from the eye. */
    record Seen(WaterBuffer water, float x, float y, float z) {
        float squared() {
            return x * x + y * y + z * z;
        }
    }

    /** Null if there is nothing to draw. */
    Seen seen(PoseStack.Pose pose) {
        if (empty || buffer == null) {
            return null;
        }
        drawn = Util.getMillis();
        var matrix = pose.pose();
        return new Seen(this, matrix.m30(), matrix.m31(), matrix.m32());
    }

    /** Whether a pose only moves, as that of every block entity of the level does. */
    static boolean fits(PoseStack.Pose pose) {
        return (pose.pose().properties() & org.joml.Matrix4fc.PROPERTY_TRANSLATION) != 0;
    }

    static void draw(RenderType type, List<Seen> all) {
        if (all.isEmpty()) {
            return;
        }
        type.setupRenderState();
        var shader = RenderSystem.getShader();
        var view = RenderSystem.getModelViewMatrix();
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, view, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        shader.apply();
        var moved = new Matrix4f();
        for (var seen : all) {
            // Only the place differs from one to the next. Not every program of the game takes it by itself.
            if (shader.CHUNK_OFFSET != null) {
                shader.CHUNK_OFFSET.set(seen.x, seen.y, seen.z);
                shader.CHUNK_OFFSET.upload();
            } else if (shader.MODEL_VIEW_MATRIX != null) {
                shader.MODEL_VIEW_MATRIX.set(view.translate(seen.x, seen.y, seen.z, moved));
                shader.MODEL_VIEW_MATRIX.upload();
            }
            seen.water.buffer.bind();
            seen.water.buffer.draw();
        }
        if (shader.CHUNK_OFFSET != null) {
            shader.CHUNK_OFFSET.set(0f, 0f, 0f);
        }
        shader.clear();
        VertexBuffer.unbind();
        type.clearRenderState();
    }

    /** Gives back the memory of what has not been drawn for a while: it is out of sight, or its bath is gone. */
    static void sweep() {
        long now = Util.getMillis();
        if (now - swept < 1000) {
            return;
        }
        swept = now;
        HELD.removeIf(water -> {
            if (now - water.drawn < FORGET) {
                return false;
            }
            water.buffer.close();
            water.buffer = null;
            return true;
        });
    }
}
