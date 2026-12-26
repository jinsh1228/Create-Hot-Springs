package net.createhotsprings.client;

import java.io.IOException;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.lwjgl.opengl.GL11;

/**
 * Lets the falls be seen through other water. The water of the chunks writes depth and so hides all that is drawn after it, and what is drawn before it
 * is covered by the water behind it as well. So the falls are drawn before the water, and once more after it, but only where there is any: what
 * lies before the water ends up on it, and what lies behind the water is seen through it.
 */
final class BehindWater {
    private static ShaderInstance shader;
    private static RenderTarget ground;
    private static RenderTarget whole;
    private static boolean taken;
    /** The texture of the pack in use that holds the falls while water is drawn, and a framebuffer to write to it. */
    private static int lent;
    private static int way;

    private BehindWater() { }

    static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CreateHotSprings.id("water_only"), DefaultVertexFormat.POSITION),
                made -> shader = made);
        } catch (IOException e) {
            throw new IllegalStateException("The shader for what lies behind water is missing", e);
        }
    }

    static boolean ready() {
        return shader != null;
    }

    /** Before the water is drawn: keeps how far away everything else is. */
    static void before() {
        taken = true;
        if (separate() == null) {
            var main = Minecraft.getInstance().getMainRenderTarget();
            ground = LateVapour.copy(ground, main, ShaderPacks.active() ? null : main);
        }
    }

    /**
     * Packs make water the denser the farther away what lies behind it is, and would hide a fall before a far cliff in it. So while they draw the
     * water, they find the falls where they read how far that is.
     */
    static void lend(Runnable falls) {
        lent = ShaderPacks.behindWater();
        if (lent == 0) {
            return;
        }
        if (way == 0) {
            way = GlStateManager.glGenFramebuffers();
        }
        var main = Minecraft.getInstance().getMainRenderTarget();
        falls.run();
        LateVapour.depth(main, lent, way);
        LateVapour.depth(ground, main);
    }


    /** With "Fabulous!" graphics water has a target of its own, and the depth of the main one stays as it was. */
    private static RenderTarget separate() {
        return ShaderPacks.active() ? null : Minecraft.getInstance().levelRenderer.getTranslucentTarget();
    }

    /** After the water: until {@link #end}, nothing shows but where there is water. Returns false if {@link #before} was not called in this picture. */
    static boolean begin() {
        if (!taken) {
            return false;
        }
        taken = false;
        if (lent != 0) {
            LateVapour.depth(ground, lent, way);
            lent = 0;
        }
        var main = Minecraft.getInstance().getMainRenderTarget();
        var separate = separate();
        var water = separate == null ? main : separate;
        boolean packs = ShaderPacks.active();
        int bound = packs ? GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING) : -1;
        whole = LateVapour.copy(whole, water, packs ? null : water);
        water.bindWrite(false);
        RenderSystem.setShaderTexture(0, (separate == null ? ground : main).getDepthTextureId());
        RenderSystem.setShaderTexture(1, whole.getDepthTextureId());
        RenderSystem.setShader(() -> shader);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        var corners = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        corners.addVertex(-1, -1, 0);
        corners.addVertex(1, -1, 0);
        corners.addVertex(1, 1, 0);
        corners.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(corners.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.colorMask(true, true, true, true);
        if (packs) {
            GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, bound);
        } else {
            main.bindWrite(false);
        }
        return true;
    }

    /** Everything is as far away as before. */
    static void end() {
        var main = Minecraft.getInstance().getMainRenderTarget();
        var separate = separate();
        var target = separate == null ? main : separate;
        LateVapour.depth(whole, target, ShaderPacks.active() ? null : main);
    }
}
