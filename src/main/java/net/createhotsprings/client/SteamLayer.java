package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.createhotsprings.CreateHotSprings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Vapour is drawn after the clouds. The vanilla order is terrain, particles, clouds, weather, so clouds drawn later would
 * overpaint vapour that does not write depth, or be cut out by the transparent corners of vapour that does.
 * Drawn here the vapour is blended over the finished sky and still hidden by terrain.
 */
final class SteamLayer {
    /** The vanilla particle shader, so shader packs treat these quads like any other translucent particle. */
    private static final RenderType QUADS = RenderType.create("hot_spring_steam", DefaultVertexFormat.PARTICLE,
        VertexFormat.Mode.QUADS, 262144, false, false, RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getParticleShader))
            .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_PARTICLES, false, false))
            .setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY).setLightmapState(RenderType.LIGHTMAP)
            .setCullState(RenderType.NO_CULL).setWriteMaskState(RenderType.COLOR_WRITE).createCompositeState(false));

    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(1048576));
    private static final List<SteamParticle> PARTICLES = new ArrayList<>();
    private static ClientLevel world;

    private SteamLayer() { }

    static void add(SteamParticle particle) {
        var level = Minecraft.getInstance().level;
        if (level != world) {
            PARTICLES.clear();
            world = level;
        } else if (PARTICLES.size() > 4096) {
            PARTICLES.removeIf(p -> !p.isAlive());
        }
        PARTICLES.add(particle);
    }

    static TextureAtlasSprite sprite(int index) {
        // The particle atlas belongs to the particle engine, not the model manager, so it is looked up as a texture.
        return ((TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES))
            .getSprite(ResourceLocation.fromNamespaceAndPath(CreateHotSprings.MOD_ID, "steam_" + (index & 3)));
    }

    static com.mojang.blaze3d.vertex.VertexConsumer buffer() {
        return BUFFER.getBuffer(QUADS);
    }

    static void finish(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        var mc = Minecraft.getInstance();
        if (mc.level != world) {
            PARTICLES.clear();
            world = mc.level;
        }
        if (!PARTICLES.isEmpty()) {
            var camera = mc.gameRenderer.getMainCamera();
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            var out = BUFFER.getBuffer(QUADS);
            var it = PARTICLES.iterator();
            while (it.hasNext()) {
                var particle = it.next();
                if (!particle.isAlive()) {
                    it.remove();
                } else {
                    particle.render(out, camera, partial);
                }
            }
        }
        LakeSteam.localCloud(event);
        BUFFER.endBatch(QUADS);
        LakeSteam.finish();
    }
}
