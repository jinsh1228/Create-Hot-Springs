package net.createhotsprings.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Vector3f;

/** Ray shades the text pass as translucent. Paper and ink share one opaque face pointing out of the wall. */
public final class BoardLighting implements MultiBufferSource {
    private static final Map<RenderType, RenderType> SOLID = new ConcurrentHashMap<>();

    private final MultiBufferSource buffers;
    private final Vector3f normal;
    private VertexConsumer last;
    private VertexConsumer face;

    private BoardLighting(MultiBufferSource buffers, PoseStack.Pose pose) {
        this.buffers = buffers;
        normal = pose.transformNormal(0, 0, 1, new Vector3f());
    }

    static MultiBufferSource sheet(NoticeBoardBlockEntity board, MultiBufferSource buffers, PoseStack.Pose pose) {
        return board.getLevel() == Minecraft.getInstance().level && ShaderPacks.rayOverlay() ? new BoardLighting(buffers, pose) : buffers;
    }

    static RenderType paper(ResourceLocation texture) {
        var type = RenderType.text(texture);
        register(type, texture);
        return type;
    }

    public static void register(RenderType type, ResourceLocation texture) {
        SOLID.put(type, RenderType.entityCutoutNoCull(texture, false));
    }

    static RenderType resolve(MultiBufferSource buffers, RenderType type) {
        if (buffers instanceof BoardLighting) {
            return SOLID.getOrDefault(type, type);
        }
        return type;
    }

    static MultiBufferSource unwrap(MultiBufferSource buffers) {
        if (buffers instanceof BoardLighting lighting) {
            return lighting.buffers;
        }
        return buffers;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        var solid = SOLID.get(type);
        if (solid == null) {
            return buffers.getBuffer(type);
        }
        var out = buffers.getBuffer(solid);
        if (last != out) {
            last = out;
            face = new VertexConsumerWrapper(out) {
                @Override
                public VertexConsumer addVertex(float x, float y, float z) {
                    return parent.addVertex(x, y, z).setOverlay(OverlayTexture.NO_OVERLAY).setNormal(normal.x, normal.y, normal.z);
                }
            };
        }
        return face;
    }
}
