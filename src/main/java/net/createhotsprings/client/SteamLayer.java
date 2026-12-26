package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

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
            .setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY)
            .setLightmapState(RenderType.LIGHTMAP)
            .setCullState(RenderType.NO_CULL)
            .setWriteMaskState(RenderType.COLOR_WRITE)
            .createCompositeState(false));

    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(1048576));
    private static final List<SteamParticle> PARTICLES = new ArrayList<>();
    private static final Matrix4f CLIP = new Matrix4f();
    private static final FrustumIntersection FRUSTUM = new FrustumIntersection();
    private static ClientLevel world;
    /** Counts client ticks in which {@link net.minecraft.client.particle.ParticleEngine#tick()} ran. */
    private static long clock;
    private static Class<?> ponderScreen;
    private static boolean lookedPonder;

    private SteamLayer() {
    }

    static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources -> clear());
    }

    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        world = null;
    }

    static void clear() {
        PARTICLES.clear();
    }

    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level != world) {
            PARTICLES.clear();
            world = mc.level;
        }
        if (mc.level == null || mc.isPaused() || !mc.level.tickRateManager().runsNormally()) {
            return;
        }
        clock++;
    }

    static void add(SteamParticle particle, ClientLevel level) {
        if (SteamLook.density() <= 0f) {
            return;
        }
        var mc = Minecraft.getInstance();
        if (mc.level == null || level != mc.level || inPonder(mc.screen)) {
            return;
        }
        if (level != world) {
            PARTICLES.clear();
            world = level;
        } else if (PARTICLES.size() > 4096) {
            PARTICLES.removeIf(SteamLayer::drop);
        }
        particle.seen = clock;
        PARTICLES.add(particle);
    }

    static void seen(SteamParticle particle) {
        particle.seen = clock;
        particle.ticked = true;
    }

    /**
     * A particle is live only while {@link net.minecraft.client.particle.ParticleEngine} keeps ticking it.
     * Eviction from {@code EvictingQueue}, resource or shader reloads, Ponder cleanup, and particle-limit mods
     * can discard a {@code NO_RENDER} particle without calling {@link SteamParticle#remove()}.
     */
    private static boolean drop(SteamParticle particle) {
        if (!particle.isAlive()) {
            return true;
        }
        if (clock < particle.seen || clock - particle.seen > (particle.ticked ? 1 : 2)) {
            particle.remove();
            return true;
        }
        return false;
    }

    static boolean inPonder(Screen screen) {
        if (screen == null) {
            return false;
        }
        if (!lookedPonder) {
            lookedPonder = true;
            try {
                ponderScreen = Class.forName("net.createmod.ponder.foundation.ui.AbstractPonderScreen");
            } catch (ClassNotFoundException | LinkageError e) {
                ponderScreen = null;
            }
        }
        return ponderScreen != null && ponderScreen.isInstance(screen);
    }

    /** Where to put vapour while a shader pack is in use, with a place in {@link Vapour} and full opacity. */
    static VertexConsumer buffer() {
        return Vapour.buffer(BUFFER);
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
        if (!PARTICLES.isEmpty() && SteamLook.density() > 0f) {
            var camera = mc.gameRenderer.getMainCamera();
            var eye = camera.getPosition();
            var look = camera.getLookVector();
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            boolean packs = ShaderPacks.active();
            boolean cull = LakeSteam.canCull();
            if (cull) {
                CLIP.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
                FRUSTUM.set(CLIP, false);
            }
            double maxDist = 96.0 * SteamLook.range();
            double maxDistSqr = maxDist * maxDist;
            VertexConsumer out = null;
            int size = PARTICLES.size();
            int write = 0;
            for (int i = 0; i < size; i++) {
                var particle = PARTICLES.get(i);
                if (drop(particle)) {
                    continue;
                }
                PARTICLES.set(write++, particle);
                if (!particle.visible(packs)) {
                    continue;
                }
                double rx = particle.renderX(partial) - eye.x;
                double ry = particle.renderY(partial) - eye.y;
                double rz = particle.renderZ(partial) - eye.z;
                double distSqr = rx * rx + ry * ry + rz * rz;
                if (distSqr > maxDistSqr) {
                    continue;
                }
                float reach = particle.cullRadius();
                if (rx * look.x() + ry * look.y() + rz * look.z() < -reach) {
                    continue;
                }
                if (cull && !FRUSTUM.testSphere((float) rx, (float) ry, (float) rz, reach)) {
                    continue;
                }
                if (out == null) {
                    out = packs ? buffer() : BUFFER.getBuffer(QUADS);
                }
                particle.soft = packs;
                particle.render(out, camera, partial);
            }
            if (write < size) {
                PARTICLES.subList(write, size).clear();
            }
        }
        LakeSteam.localCloud(event);
        BUFFER.endBatch(QUADS);
        Vapour.finish(BUFFER);
        LakeSteam.finish();
    }
}
