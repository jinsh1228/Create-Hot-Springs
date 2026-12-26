package net.createhotsprings.client;

import java.io.IOException;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

/** Continuous, wind-sheared banks of vapour. Evaluated per pixel on the GPU to avoid sprite edges, faceting and CPU mesh rebuilds. */
final class LakeSteam {
    private static final float EXTENT = 1.15f;
    private static ShaderInstance shader;
    private static final RenderType MIST = RenderType.create("hot_spring_mist", DefaultVertexFormat.PARTICLE,
        VertexFormat.Mode.QUADS, 65536, false, false, RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(() -> LakeSteam.shader))
            .setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY)
            .setCullState(RenderType.NO_CULL)
            .setWriteMaskState(RenderType.COLOR_WRITE)
            .createCompositeState(false));

    private static final MultiBufferSource.BufferSource VAPOUR = MultiBufferSource.immediate(new ByteBufferBuilder(262144));
    private static final Matrix4f CLIP = new Matrix4f();
    private static final FrustumIntersection FRUSTUM = new FrustumIntersection();

    private LakeSteam() {
    }

    static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CreateHotSprings.id("lake_mist"), DefaultVertexFormat.PARTICLE),
                made -> shader = made);
        } catch (IOException e) {
            throw new IllegalStateException("The shader of lake mist is missing", e);
        }
    }

    static void finish() {
        VAPOUR.endBatch(MIST);
    }

    private static int quantizeRoll(float radians) {
        return Mth.floor(Mth.positiveModulo(radians, Mth.TWO_PI) * (8192f / Mth.TWO_PI)) & 8191;
    }

    private static int quantizeBeat(float radians) {
        return Mth.floor(Mth.positiveModulo(radians, Mth.TWO_PI) * (16384f / Mth.TWO_PI)) & 16383;
    }

    // A drifting translucent layer close to the eye, independent of the world's fog planes.
    static void localCloud(RenderLevelStageEvent event) {
        var camera = event.getCamera();
        if (camera.getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) {
            return;
        }
        int water = PoolMist.underwater();
        float density = Math.max(IndoorSteam.opacity(), PoolMist.opacity()) * SteamLook.density();
        if (density < .015f && water == 0) {
            return;
        }
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.mulPose(camera.rotation());
        if (ShaderPacks.active()) {
            // Use the particle atlas for the near layer too when a pack replaces the colour shader.
            var buffer = SteamLayer.buffer();
            float alpha = water == 0 ? density : .6f + .4f * Haze.thickness(water >>> 24);
            if (Vapour.shows(alpha * .36f)) {
                var level = Minecraft.getInstance().level;
                var blockPos = camera.getBlockPosition();
                int light = WaterParticle.lightAt(level, blockPos.getX(), blockPos.getY(), blockPos.getZ());
                for (int i = 0; i < 3; i++) {
                    float offset = .08f * Mth.sin(i * 2 + level.getGameTime() * .015f);
                    for (int k = 0; k < 4; k++) {
                        float x = k == 0 || k == 3 ? -1 : 1;
                        float y = k < 2 ? -1 : 1;
                        buffer.addVertex(pose.last(), x * .72f + offset, y * .46f, -.17f)
                            .setUv(Vapour.u(i, .5f + x * .24f), Vapour.v(alpha * .36f, .5f + y * .24f))
                            .setColor(water == 0 ? 244 : 82, water == 0 ? 248 : 155, 252, 255)
                            .setLight(light);
                    }
                }
            }
            pose.popPose();
            return;
        }
        if (shader == null) {
            pose.popPose();
            return;
        }
        var out = VAPOUR.getBuffer(MIST);
        var level = Minecraft.getInstance().level;
        float clock = (level.getGameTime() % 120000 + event.getPartialTick().getGameTimeDeltaPartialTick(false)) * .028f;
        float day = Mth.clamp(Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI) * 2, 0, 1);
        int light = CavernSteam.opacity() > .02f ? 30 + (int) (200 * CavernSteam.brightness(level, camera.getBlockPosition())) : 105 + (int) (140 * day);
        int red = water == 0 ? light - 6 : (water >> 16 & 255) / 3;
        int green = water == 0 ? light - 2 : (water >> 8 & 255) / 2;
        int blue = water == 0 ? light : (int) ((water & 255) * .7);
        // Cloudy water lets less be seen from inside it as well.
        int murk = water == 0 ? 0 : Mth.clamp(Math.round(85 + 130 * Haze.thickness(water >>> 24)), 0, 255);
        float phase = (float) (camera.getPosition().x * .6 + camera.getPosition().z * .35) + clock;
        float uMax = 12 * .34f;
        float vMax = 6 * .34f;
        int v2 = water == 0 ? quantizeBeat(-clock) : 0;
        var last = pose.last();
        // Keep both layers close to the eye so they do not cut a hard line across the lake. The second one fills gaps between rising plumes.
        for (int layer = 0; layer < 2; layer++) {
            float z = layer == 0 ? .30f : .14f;
            int alpha = water == 0 ? Mth.clamp(Math.round(density * (layer == 0 ? 175 : 103)), 0, 255) : murk;
            if (alpha <= 0) {
                continue;
            }
            int u2 = water == 0 ? (quantizeRoll(phase + layer * 3) << 2) | 2 : 3;
            float xMax = uMax * z;
            float yMax = vMax * z;
            out.addVertex(last, -xMax, -yMax, -z).setUv(-uMax, -vMax).setColor(red, green, blue, alpha).setUv2(u2, v2);
            out.addVertex(last, xMax, -yMax, -z).setUv(uMax, -vMax).setColor(red, green, blue, alpha).setUv2(u2, v2);
            out.addVertex(last, xMax, yMax, -z).setUv(uMax, vMax).setColor(red, green, blue, alpha).setUv2(u2, v2);
            out.addVertex(last, -xMax, yMax, -z).setUv(-uMax, vMax).setColor(red, green, blue, alpha).setUv2(u2, v2);
        }
        pose.popPose();
    }

    static void draw(BathSpoutBlockEntity pool, double surface, float partial, PoseStack pose) {
        float steamDensity = SteamLook.density();
        if (steamDensity <= 0f) {
            return;
        }
        var level = pool.getLevel();
        var mc = Minecraft.getInstance();
        var shape = pool.shape();
        if (level == null || level != mc.level || shape.columns().size() <= 256 || pool.water().kelvin() < 285) {
            return;
        }
        boolean packs = ShaderPacks.active();
        if (!packs && shader == null) {
            return;
        }
        var viewCamera = mc.gameRenderer.getMainCamera();
        var camera = viewCamera.getPosition();
        double maxDist = 144.0 * SteamLook.range();
        double maxDistSqr = maxDist * maxDist;
        if (shape.bounds().distanceToSqr(camera) > maxDistSqr) {
            return;
        }
        var origin = pool.getBlockPos();
        var bathView = BathView.of(pool);
        bathView.begin(shape);
        float climate = bathView.climate(pool);
        float heat = (float) Mth.clamp((pool.water().kelvin() - BathHygiene.ambientKelvin(climate) - 7) / 58, 0, 1);
        if (heat <= 0) {
            return;
        }
        float time = (level.getGameTime() % 240000 + partial) * .016f;
        float angle = .6f + .28f * Mth.sin(time * .18f);
        float dx = Mth.cos(angle);
        float dz = Mth.sin(angle);
        int light = (int) (105 + 145 * Mth.clamp(Mth.cos(level.getTimeOfDay(partial) * Mth.TWO_PI) * 2, 0, 1));
        boolean cave = pool.underground();
        // No wind blows in a cave, its roof stops the plumes, and only the light in it shows them.
        float wind = cave ? .3f : 1;
        float roof = cave ? Math.max(3, CavernSteam.roof(origin) - 1) : 64;
        if (cave) {
            light = 40 + (int) (200 * CavernSteam.brightness(mc.level, origin.relative(pool.facing(), 3).above(2)));
        }
        // Shader packs replace the plain colour pipeline, so they get soft sprite billboards through the particle pipeline instead.
        var out = packs ? SteamLayer.buffer() : VAPOUR.getBuffer(MIST);
        var columns = shape.columns();
        var right = viewCamera.getLeftVector();
        var up = viewCamera.getUpVector();
        var look = viewCamera.getLookVector();
        boolean cull = canCull();
        if (cull) {
            CLIP.set(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix());
            FRUSTUM.set(CLIP, false);
        }
        var last = pose.last();
        var matrix = last.pose();
        boolean pureTranslation = WaterBuffer.fits(last);
        float tx = matrix.m30();
        float ty = matrix.m31();
        float tz = matrix.m32();
        int blockY = Mth.floor(surface);
        float y = (float) (surface - origin.getY());
        int red = light - 5;
        int green = light - 1;
        int blue = light;
        for (int i = 0; i < columns.size(); i += 24) {
            var cell = columns.get(i);
            if (surface <= shape.bottomY(cell)) {
                continue;
            }
            bathView.look(pool, i, cell, blockY);
            if (bathView.covered(i)) {
                continue;
            }
            float seed = (Mth.getSeed(cell) & 65535) * .00096f;
            boolean updraft = i % (24 * 16) == 0;
            int count = updraft ? 15 : 3;
            float plume = updraft ? 1 : .5f + .5f * Mth.cos(seed * 4);
            float x = cell.getX() - origin.getX() + .5f;
            float z = cell.getZ() - origin.getZ() + .5f;
            float cycle = time * (updraft ? .23f : .30f + .11f * plume) + seed;
            for (int age = 0; age < count; age++) {
                float t = Mth.frac(cycle + age / (float) count);
                float phase = seed + age * 2.4f;
                float roll = phase + 5 * t;
                float drift = t * (6 + 5 * plume) + .6f * Mth.sin(roll);
                float cross = (1 + 2 * t) * Mth.cos(roll);
                if (updraft) {
                    drift = 1.8f * t + 10 * t * t + .8f * Mth.sin(roll);
                    cross *= .67f;
                }
                drift *= wind;
                float cx = x + dx * drift - dz * cross;
                float cz = z + dz * drift + dx * cross;
                float room = Math.min(1, roof / (updraft ? 5 + 13 * heat : 2 + heat * (2 + 10 * plume * plume)));
                float cy;
                float span = (2.6f + 4.5f * t) * (.92f + .16f * Mth.cos(roll));
                float height;
                float opacity;
                if (updraft) {
                    cy = y + .15f + t * room * (5 + 13 * heat);
                    span *= .78f + t * .52f;
                    height = span * 1.19f;
                    opacity = 240 * heat * Math.min(1, t * 9) * (1 - t * t);
                } else {
                    cy = y + .2f + t * room * (2 + heat * (2 + 10 * plume * plume));
                    height = span * (.44f + .42f * plume);
                    opacity = (56 + 110 * heat) * heat * Mth.sin(t * Mth.PI) * (1 - .55f * t);
                }
                opacity *= steamDensity;
                if (opacity < 1f) {
                    continue;
                }
                double rx = cx + origin.getX() - camera.x;
                double ry = cy + origin.getY() - camera.y;
                double rz = cz + origin.getZ() - camera.z;
                double distSqr = rx * rx + ry * ry + rz * rz;
                if (distSqr > maxDistSqr) {
                    continue;
                }
                double forward = rx * look.x() + ry * look.y() + rz * look.z();
                if (forward <= 0) {
                    continue;
                }
                if (cull) {
                    float reach = EXTENT * Mth.sqrt(span * span + height * height) + .5f + .02f * Mth.sqrt((float) distSqr);
                    if (!FRUSTUM.testSphere((float) rx, (float) ry, (float) rz, reach)) {
                        continue;
                    }
                }
                if (packs) {
                    // Packs add light as the eye does, in which white covers more. Right before the eye a puff would fill the picture.
                    float near = Mth.clamp(((float) forward - 1) / (1.5f * span), 0, 1);
                    billboard(out, last, mc.level, origin, right, up, cx, cy, cz, span, height, opacity / 255f * .62f * near, i + age);
                    continue;
                }
                int peak = Mth.clamp(Math.round(opacity), 1, 255);
                int qRoll = quantizeRoll(roll) << 2;
                int qBeat = quantizeBeat(-phase + t * 3f);
                float rxSpan = right.x() * (span * EXTENT);
                float rySpan = right.y() * (span * EXTENT);
                float rzSpan = right.z() * (span * EXTENT);
                float uxHeight = up.x() * (height * EXTENT);
                float uyHeight = up.y() * (height * EXTENT);
                float uzHeight = up.z() * (height * EXTENT);
                float above = cy - y;
                float h0 = above - rySpan - uyHeight;
                float h1 = above - rySpan + uyHeight;
                float h2 = above + rySpan + uyHeight;
                float h3 = above + rySpan - uyHeight;
                if (pureTranslation) {
                    float bx = tx + cx;
                    float by = ty + cy;
                    float bz = tz + cz;
                    out.addVertex(bx - rxSpan - uxHeight, by - rySpan - uyHeight, bz - rzSpan - uzHeight)
                        .setUv(-EXTENT, h0).setColor(red, green, blue, peak).setUv2(qRoll, qBeat);
                    out.addVertex(bx - rxSpan + uxHeight, by - rySpan + uyHeight, bz - rzSpan + uzHeight)
                        .setUv(-EXTENT, h1).setColor(red, green, blue, peak).setUv2(qRoll | 1, qBeat);
                    out.addVertex(bx + rxSpan + uxHeight, by + rySpan + uyHeight, bz + rzSpan + uzHeight)
                        .setUv(EXTENT, h2).setColor(red, green, blue, peak).setUv2(qRoll | 1, qBeat);
                    out.addVertex(bx + rxSpan - uxHeight, by + rySpan - uyHeight, bz + rzSpan - uzHeight)
                        .setUv(EXTENT, h3).setColor(red, green, blue, peak).setUv2(qRoll, qBeat);
                } else {
                    out.addVertex(last, cx - rxSpan - uxHeight, cy - rySpan - uyHeight, cz - rzSpan - uzHeight)
                        .setUv(-EXTENT, h0).setColor(red, green, blue, peak).setUv2(qRoll, qBeat);
                    out.addVertex(last, cx - rxSpan + uxHeight, cy - rySpan + uyHeight, cz - rzSpan + uzHeight)
                        .setUv(-EXTENT, h1).setColor(red, green, blue, peak).setUv2(qRoll | 1, qBeat);
                    out.addVertex(last, cx + rxSpan + uxHeight, cy + rySpan + uyHeight, cz + rzSpan + uzHeight)
                        .setUv(EXTENT, h2).setColor(red, green, blue, peak).setUv2(qRoll | 1, qBeat);
                    out.addVertex(last, cx + rxSpan - uxHeight, cy + rySpan - uyHeight, cz + rzSpan - uzHeight)
                        .setUv(EXTENT, h3).setColor(red, green, blue, peak).setUv2(qRoll, qBeat);
                }
            }
        }
    }

    private static void billboard(VertexConsumer out, PoseStack.Pose last, net.minecraft.client.multiplayer.ClientLevel level,
            net.minecraft.core.BlockPos origin, org.joml.Vector3f right, org.joml.Vector3f up, float cx, float cy, float cz, float span, float height,
            float alpha, int variant) {
        if (!Vapour.shows(alpha)) {
            return;
        }
        int light = WaterParticle.lightAt(level, Mth.floor(origin.getX() + cx), Mth.floor(origin.getY() + cy), Mth.floor(origin.getZ() + cz));
        float rx = right.x() * span;
        float ry = right.y() * span;
        float rz = right.z() * span;
        float ux = up.x() * height;
        float uy = up.y() * height;
        float uz = up.z() * height;
        float u0 = Vapour.u(variant, 0);
        float u1 = Vapour.u(variant, 1);
        float v0 = Vapour.v(alpha, 0);
        float v1 = Vapour.v(alpha, 1);
        out.addVertex(last, cx - rx - ux, cy - ry - uy, cz - rz - uz).setUv(u0, v1).setColor(240, 244, 248, 255).setLight(light);
        out.addVertex(last, cx - rx + ux, cy - ry + uy, cz - rz + uz).setUv(u0, v0).setColor(240, 244, 248, 255).setLight(light);
        out.addVertex(last, cx + rx + ux, cy + ry + uy, cz + rz + uz).setUv(u1, v0).setColor(240, 244, 248, 255).setLight(light);
        out.addVertex(last, cx + rx - ux, cy + ry - uy, cz + rz - uz).setUv(u1, v1).setColor(240, 244, 248, 255).setLight(light);
    }

    /** Whether the game's frustum can be used without the picture being bent or thrown about beyond it. */
    static boolean canCull() {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.levelRenderer.getFrustum() == null) {
            return false;
        }
        return player.hurtTime <= 0 && player.spinningEffectIntensity <= 0 && !player.hasEffect(MobEffects.CONFUSION);
    }
}
