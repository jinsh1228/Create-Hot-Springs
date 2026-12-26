package net.createhotsprings.client;

import java.io.IOException;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Vapour for the packs that have no place for it: Nostalgia shows one translucent thing before the ground and no more, SEUS paints the sky over
 * whatever has no ground behind it, and Noble cuts off what is faint and takes away the water behind the rest. For these alone the vapour is laid
 * over the picture once the pack has finished it, by a shader of this mod that thins it out where it meets the ground.
 */
final class LateVapour {
    private static final int GROUND = 1;
    private static final int WHOLE = 3;
    private static final RenderType PUFFS = RenderType.create("hot_spring_late_vapour", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS,
        262144, false, false, RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(() -> LateVapour.shader))
            .setTextureState(new RenderStateShard.EmptyTextureStateShard(Vapour::select, () -> { }))
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
            .setCullState(RenderStateShard.NO_CULL)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .createCompositeState(false));

    private static MultiBufferSource.BufferSource buffers;
    private static ShaderInstance shader;
    private static RenderTarget ground;
    private static RenderTarget whole;
    /** Whether there is vapour in this picture, and whether there was in the last one. */
    private static boolean filled;
    private static boolean before;
    private static boolean grounded;

    private LateVapour() { }

    static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CreateHotSprings.id("late_vapour"), DefaultVertexFormat.PARTICLE),
                made -> shader = made);
        } catch (IOException e) {
            throw new IllegalStateException("The shader of vapour is missing", e);
        }
    }

    static boolean ready() {
        return shader != null;
    }

    static VertexConsumer buffer() {
        if (buffers == null) {
            buffers = MultiBufferSource.immediate(new ByteBufferBuilder(262144));
        }
        filled = true;
        return buffers.getBuffer(PUFFS);
    }

    static void render(RenderLevelStageEvent event) {
        if (!ShaderPacks.spoilsVapour() && !before && !filled) {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            // Before water and glass are drawn, as vapour is to be seen through windows.
            if (before || filled) {
                ground = copy(ground);
                grounded = true;
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            if (filled) {
                draw(event);
            } else if (!before) {
                forget();
            }
            before = filled;
            filled = false;
            grounded = false;
        }
    }

    private static void draw(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        whole = copy(whole);
        RenderSystem.setShaderTexture(GROUND, (grounded ? ground : whole).getDepthTextureId());
        RenderSystem.setShaderTexture(WHOLE, whole.getDepthTextureId());
        shader.safeGetUniform("DepthScale").set(ShaderPacks.depthScale());
        shader.safeGetUniform("Far").set(mc.gameRenderer.getDepthFar());
        shader.safeGetUniform("Reach").set(mc.gameRenderer.getRenderDistance());
        daylight(mc.level, event.getPartialTick().getGameTimeDeltaPartialTick(false));

        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        mc.getMainRenderTarget().bindWrite(false);
        // The shader looks at the depth itself, which a pack may keep smaller than the screen.
        RenderSystem.disableDepthTest();
        buffers.endBatch();
        RenderSystem.enableDepthTest();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, sorting);
    }

    /** White by day, warm while the sun stands low, and a dim blue by night. How bright it is comes from the light of the game. */
    private static void daylight(ClientLevel level, float partial) {
        float low = 0;
        float night = 0;
        if (level.dimensionType().hasSkyLight()) {
            float height = Mth.cos(level.getTimeOfDay(partial) * Mth.TWO_PI);
            low = Mth.clamp(1 - Math.abs(height - .08f) / .34f, 0, 1) * (1 - level.getRainLevel(partial));
            night = Mth.clamp((-.1f - height) / .25f, 0, 1);
        }
        shader.safeGetUniform("Daylight").set(1 - .42f * night, (1 - .25f * low) * (1 - .32f * night),
            (1 - .38f * low) * (1 - .16f * night));
    }

    /** The depth of the picture so far, in a target that is made for it when needed. */
    static RenderTarget copy(RenderTarget to) {
        return copy(to, Minecraft.getInstance().getMainRenderTarget(), null);
    }

    static RenderTarget copy(RenderTarget to, RenderTarget from) {
        return copy(to, from, null);
    }

    static RenderTarget copy(RenderTarget to, RenderTarget from, RenderTarget restore) {
        if (to == null || to.width != from.width || to.height != from.height || to.isStencilEnabled() != from.isStencilEnabled()) {
            if (to != null) {
                to.destroyBuffers();
            }
            int bound = restore == null ? GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) : -1;
            to = new TextureTarget(from.width, from.height, true, Minecraft.ON_OSX);
            if (from.isStencilEnabled()) {
                to.enableStencil();
            }
            if (restore != null) {
                restore.bindWrite(false);
            } else {
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, bound);
            }
        }
        depth(from, to, restore);
        return to;
    }

    static void depth(RenderTarget from, RenderTarget to) {
        depth(from, to, null);
    }

    static void depth(RenderTarget from, RenderTarget to, RenderTarget restore) {
        if (restore != null) {
            to.copyDepthFrom(from);
            restore.bindWrite(false);
            return;
        }
        int drawn = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        to.copyDepthFrom(from);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawn);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
    }

    /** The same into a texture of the same kind, by way of a framebuffer. */
    static void depth(RenderTarget from, int texture, int way) {
        int drawn = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, way);
        GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, from.width, from.height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawn);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
    }

    private static void forget() {
        if (ground != null) {
            ground.destroyBuffers();
            ground = null;
        }
        if (whole != null) {
            whole.destroyBuffers();
            whole = null;
        }
    }
}
