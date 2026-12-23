package net.createhotsprings.client;

import java.io.IOException;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL30;

/**
 * The puffs of vapour for shader packs, each in many strengths. Many packs read the opacity of a vertex as the shade in a corner between blocks,
 * so that vapour thinned out that way turns brown and black. Here the texture is thinned out instead. The puffs are finer than the pixels of
 * the game, as banks of vapour are many blocks broad and lie in a soft light.
 */
public final class Vapour extends AbstractTexture {
    static final int LOOKS = 6;
    private static final int STRENGTHS = 24;
    private static final ResourceLocation PUFFS = CreateHotSprings.id("textures/effect/vapour.png");
    private static final ResourceLocation SHEET = CreateHotSprings.id("vapour_sheet");

    /** The vanilla particle shader, for which every pack has a program. */
    private static final RenderType PARTICLES = layer("hot_spring_vapour", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS,
        new RenderStateShard.ShaderStateShard(GameRenderer::getParticleShader), RenderStateShard.COLOR_WRITE);
    /** The shader of ice and coloured glass, for the packs whose particles are solid. Triangles keep the light they are given. */
    private static final RenderType GLASS = layer("hot_spring_vapour_glass", DefaultVertexFormat.BLOCK, VertexFormat.Mode.TRIANGLES,
        RenderStateShard.RENDERTYPE_TRANSLUCENT_SHADER, RenderStateShard.COLOR_WRITE);
    /** Tells such a pack, once all vapour is drawn, that something thin lies before the ground there. It leaves the vapour out otherwise. */
    private static final RenderType DEPTH = layer("hot_spring_vapour_depth", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS,
        new RenderStateShard.ShaderStateShard(GameRenderer::getParticleShader), RenderStateShard.DEPTH_WRITE);
    private static final MultiBufferSource.BufferSource MARKS = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
    private static boolean made;
    private static boolean drawn;
    private static boolean colorOnly;
    private static boolean thinned;

    private Vapour() { }

    /** Where to put vapour. Every vertex has to end with its light. */
    static VertexConsumer buffer(MultiBufferSource buffers) {
        thinned = ShaderPacks.thinsParticles();
        return ShaderPacks.solidParticles() ? ShaderWater.lit(buffers.getBuffer(GLASS), MARKS.getBuffer(DEPTH)) : buffers.getBuffer(PARTICLES);
    }

    static void finish(MultiBufferSource.BufferSource buffers) {
        buffers.endBatch(PARTICLES);
        buffers.endBatch(GLASS);
        MARKS.endBatch(DEPTH);
    }

    /** Lets a pack write to all it keeps of the picture besides the colour, or not. */
    private static void others(boolean write) {
        for (int i = 1; i < 8; i++) {
            GL30.glColorMaski(i, write, write, write, write);
        }
    }

    private static RenderType layer(String name, VertexFormat format, VertexFormat.Mode mode, RenderStateShard.ShaderStateShard shader,
            RenderStateShard.WriteMaskStateShard writes) {
        return RenderType.create(name, format, mode, 262144, false, false, RenderType.CompositeState.builder()
            .setShaderState(shader)
            .setTextureState(new RenderStateShard.TextureStateShard(SHEET, true, false) {
                @Override
                public void setupRenderState() {
                    var textures = Minecraft.getInstance().getTextureManager();
                    if (!made) {
                        made = true;
                        textures.register(SHEET, new Vapour());
                    }
                    super.setupRenderState();
                    drawn = true;
                    colorOnly = ShaderPacks.flattensUnderParticles();
                    if (colorOnly) {
                        others(false);
                    }
                }

                @Override
                public void clearRenderState() {
                    drawn = false;
                    if (colorOnly) {
                        others(true);
                    }
                    super.clearRenderState();
                }
            })
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setCullState(RenderStateShard.NO_CULL)
            .setWriteMaskState(writes)
            .createCompositeState(false));
    }

    /** Whether vapour is being drawn, all of which is to be seen. The game leaves out of a particle what is less than a tenth opaque. */
    public static boolean drawn() {
        return drawn;
    }

    /** @param across from 0 to 1 */
    static float u(int look, float across) {
        return (Math.floorMod(look, LOOKS) + across) / LOOKS;
    }

    /** @param down from 0 to 1 */
    static float v(float opacity, float down) {
        float strength = thinned ? Mth.sqrt(opacity) : opacity;
        return (Mth.clamp(Math.round(strength * STRENGTHS) - 1, 0, STRENGTHS - 1) + down) / STRENGTHS;
    }

    /** How much lower on the sheet the same puff stands at full strength. */
    static float toFull(float v) {
        return (STRENGTHS - 1 - Mth.floor(v * STRENGTHS)) / (float) STRENGTHS;
    }

    /** Whether anything at all would show. */
    static boolean shows(float opacity) {
        return opacity > .02f;
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        try (var in = resources.open(PUFFS); var puffs = NativeImage.read(in)) {
            int height = puffs.getHeight();
            try (var sheet = new NativeImage(puffs.getWidth(), height * STRENGTHS, false)) {
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < puffs.getWidth(); x++) {
                        int color = puffs.getPixelRGBA(x, y);
                        for (int i = 0; i < STRENGTHS; i++) {
                            sheet.setPixelRGBA(x, y + i * height, (color >>> 24) * (i + 1) / STRENGTHS << 24 | color & 0xFFFFFF);
                        }
                    }
                }
                TextureUtil.prepareImage(getId(), sheet.getWidth(), sheet.getHeight());
                sheet.upload(0, 0, 0, 0, 0, sheet.getWidth(), sheet.getHeight(), true, true, false, false);
            }
        }
    }
}
