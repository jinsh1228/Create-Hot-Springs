package net.createhotsprings.client;

import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.client.renderer.culling.Frustum;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.createhotsprings.bath.BathHygiene;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/** Continuous, wind-sheared banks of vapour. Interpolated alpha avoids sprite edges and texture magnification. */
final class LakeSteam {
    private static final RenderType MIST = RenderType.create("hot_spring_mist", DefaultVertexFormat.POSITION_COLOR,
        VertexFormat.Mode.QUADS, 262144, false, false, RenderType.CompositeState.builder()
            .setShaderState(RenderType.POSITION_COLOR_SHADER).setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY)
            .setCullState(RenderType.NO_CULL).setWriteMaskState(RenderType.COLOR_WRITE).createCompositeState(false));

    private static final MultiBufferSource.BufferSource VAPOUR = MultiBufferSource.immediate(new ByteBufferBuilder(1048576));

    private LakeSteam() { }

    static void finish() {
        VAPOUR.endBatch(MIST);
    }

    // A drifting translucent layer close to the eye, independent of the world's fog planes.
    static void localCloud(RenderLevelStageEvent event) {
        var camera = event.getCamera();
        if (camera.getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) {
            return;
        }
        int water = PoolMist.underwater();
        float density = Math.max(IndoorSteam.opacity(), PoolMist.opacity());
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
            for (int i = 0; i < 3; i++) {
                float offset = .08f * Mth.sin(i * 2 + Minecraft.getInstance().level.getGameTime() * .015f);
                for (int k = 0; k < 4; k++) {
                    float x = k == 0 || k == 3 ? -1 : 1;
                    float y = k < 2 ? -1 : 1;
                    buffer.addVertex(pose.last(), x * .72f + offset, y * .46f, -.17f)
                        .setUv(Vapour.u(i, .5f + x * .24f), Vapour.v(alpha * .36f, .5f + y * .24f))
                        .setColor(water == 0 ? 244 : 82, water == 0 ? 248 : 155, 252, 255)
                        .setLight(net.minecraft.client.renderer.LevelRenderer.getLightColor(Minecraft.getInstance().level, camera.getBlockPosition()));
                }
            }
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
        float murk = water == 0 ? 0 : 85 + 130 * Haze.thickness(water >>> 24);
        float phase = (float) (camera.getPosition().x * .6 + camera.getPosition().z * .35) + clock;
        // Keep both layers close to the eye so they do not cut a hard line across the lake. The second one fills gaps between rising plumes.
        for (int layer = 0; layer < 2; layer++) {
            float z = layer == 0 ? .30f : .14f;
            for (int y = 0; y <= 12; y++) {
                for (int x = 0; x <= 24; x++) {
                    float u = (x - 12) * .34f;
                    float v = (y - 6) * .34f;
                    float curl = Mth.sin(phase + 3 * u + Mth.cos(v * 4 - clock) + layer * 3);
                    float billow = Mth.cos(2 * v - clock + 1.3f * curl);
                    float alpha = water == 0 ? density * (layer == 0 ? 175 : 103) * (.83f + .18f * curl + .16f * billow) : murk;
                    int index = (y % 2) * 25 + x;
                    opacity[index] = (int) alpha;
                    if (x > 0 && y > 0) {
                        int prev = index + (y % 2 == 0 ? 25 : -25);
                        out.addVertex(pose.last(), (u - .34f) * z, (v - .34f) * z, -z).setColor(red, green, blue, opacity[prev - 1]);
                        out.addVertex(pose.last(), u * z, (v - .34f) * z, -z).setColor(red, green, blue, opacity[prev]);
                        out.addVertex(pose.last(), u * z, v * z, -z).setColor(red, green, blue, opacity[index]);
                        out.addVertex(pose.last(), (u - .34f) * z, v * z, -z).setColor(red, green, blue, opacity[index - 1]);
                    }
                }
            }
        }
        pose.popPose();
    }

    private static final int[] opacity = new int[50];

    static void draw(BathSpoutBlockEntity pool, double surface, float partial, PoseStack pose) {
        var level = pool.getLevel();
        var shape = pool.shape();
        if (level == null || level != Minecraft.getInstance().level || shape.columns().size() <= 256 || pool.water().kelvin() < 285) {
            return;
        }
        var origin = pool.getBlockPos();
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        // The vapour keeps the same amount whether the eye is above or below the surface.
        float filter = 1;
        float climate = level.getBiome(origin).value().getBaseTemperature();
        float heat = (float) Mth.clamp((pool.water().kelvin() - BathHygiene.ambientKelvin(climate) - 7) / 58, 0, 1);
        if (heat <= 0) {
            return;
        }
        float time = (level.getGameTime() % 240000 + partial) * .016f;
        float angle = .6f + .28f * Mth.sin(time * .18f);
        float dx = Mth.cos(angle), dz = Mth.sin(angle);
        int light = (int) (105 + 145 * Mth.clamp(Mth.cos(level.getTimeOfDay(partial) * Mth.TWO_PI) * 2, 0, 1));
        boolean cave = pool.underground();
        // No wind blows in a cave, its roof stops the plumes, and only the light in it shows them.
        float wind = cave ? .3f : 1;
        float roof = cave ? Math.max(3, CavernSteam.roof(origin) - 1) : 64;
        if (cave) {
            light = 40 + (int) (200 * CavernSteam.brightness(Minecraft.getInstance().level, origin.relative(pool.facing(), 3).above(2)));
        }
        // Shader packs replace the plain colour pipeline, so the interpolated-alpha mesh breaks up into triangles.
        // They get soft sprite billboards through the particle pipeline instead.
        boolean packs = ShaderPacks.active();
        var out = packs ? SteamLayer.buffer() : VAPOUR.getBuffer(MIST);
        var columns = shape.columns();
        // Dense convection over a few fixed cells interrupts the low drifting banks. Each lobe expands, curls and loses density as it drifts.
        var view = Minecraft.getInstance().gameRenderer.getMainCamera();
        var right = view.getLeftVector();
        var up = view.getUpVector();
        var frustum = frustum();
        var matrix = pose.last().pose();
        for (int i = 0; i < columns.size(); i += 24) {
            var cell = columns.get(i);
            if (surface <= shape.bottomY(cell) || pool.covered(cell)) {
                continue;
            }
            float seed = (Mth.getSeed(cell) & 65535) * .00096f;
            boolean updraft = i % (24 * 16) == 0;
            int count = updraft ? 15 : 3;
            float plume = updraft ? 1 : .5f + .5f * Mth.cos(seed * 4);
            float x = cell.getX() - origin.getX() + .5f;
            float z = cell.getZ() - origin.getZ() + .5f;
            float y = (float) (surface - origin.getY());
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
                float cy = y + .2f + t * room * (2 + heat * (2 + 10 * plume * plume));
                float span = (2.6f + 4.5f * t) * (.92f + .16f * Mth.cos(roll));
                float height = span * (.44f + .42f * plume);
                float opacity = (56 + 110 * heat) * heat * Mth.sin(t * Mth.PI) * (1 - .55f * t);
                if (updraft) {
                    cy = y + .15f + t * room * (5 + 13 * heat);
                    span *= .78f + t * .52f;
                    height = span * 1.19f;
                    opacity = 240 * heat * Math.min(1, t * 9) * (1 - t * t);
                }
                double forward = (cx + origin.getX() - camera.x) * view.getLookVector().x()
                    + (cy + origin.getY() - camera.y) * view.getLookVector().y()
                    + (cz + origin.getZ() - camera.z) * view.getLookVector().z();
                if (forward <= 0 || opacity < 1) {
                    continue;
                }
                opacity *= filter;
                if (frustum != null && hidden(frustum, cx + origin.getX(), cy + origin.getY(), cz + origin.getZ(), span, height, camera)) {
                    continue;
                }
                if (packs) {
                    // Packs add light as the eye does, in which white covers more. Right before the eye a puff would fill the picture.
                    float near = Mth.clamp(((float) forward - 1) / (1.5f * span), 0, 1);
                    billboard(out, pose, level, origin, right, up, cx, cy, cz, span, height, opacity / 255 * .62f * near, i + age);
                    continue;
                }
                for (int col = 0; col <= 10; col++) {
                    float u = col * .2f - 1;
                    bend[col] = 1.4f * Mth.cos(6 * u - roll);
                    lifts[col] = .14f * Mth.cos(5 * u - roll);
                }
                for (int row = 0; row <= 10; row++) {
                    float v = row * .2f - 1;
                    float sway = .13f * Mth.sin(roll + 3 * v);
                    float beat = Mth.sin(7 * v - phase + t * 3);
                    for (int col = 0; col <= 10; col++) {
                        float u = col * .2f - 1;
                        float a = Math.max(0, 1 - u*u - v*v);
                        float density = 0;
                        // Nothing is seen of the corners and the faintest rims, whatever swirls there.
                        if (opacity * a * a >= 1) {
                            float swirl = roll + v * 5 + u * 3;
                            float fold = Mth.sin(swirl + bend[col]);
                            float eddy = Mth.cos(8 * u + 3 * v + roll) * beat;
                            density = Mth.clamp(.62f + .27f * fold + .36f * eddy, .05f, 1);
                        }
                        float side = span * (u + sway);
                        float lift = height * (v + lifts[col]);
                        int index = (row % 2 * 11 + col) * 4;
                        float high = cy + right.y() * side + up.y() * lift;
                        matrix.transformPosition(cx + right.x() * side + up.x() * lift, high, cz + right.z() * side + up.z() * lift, AT);
                        vertices[index] = AT.x();
                        vertices[index + 1] = AT.y();
                        vertices[index + 2] = AT.z();
                        vertices[index + 3] = opacity * a * a * density * Mth.clamp((high - y) * 2, 0, 1);
                        if (row > 0 && col > 0) {
                            int prev = index + (row % 2 == 0 ? 44 : -44);
                            if (vertices[prev - 1] < 1 && vertices[prev + 3] < 1
                                    && vertices[index + 3] < 1 && vertices[index - 1] < 1) {
                                continue;
                            }
                            vertex(out, prev - 4, light);
                            vertex(out, prev, light);
                            vertex(out, index, light);
                            vertex(out, index - 4, light);
                        }
                    }
                }
            }
        }
    }

    private static void billboard(VertexConsumer out, PoseStack pose, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos origin,
            org.joml.Vector3f right, org.joml.Vector3f up, float cx, float cy, float cz, float span, float height, float alpha, int variant) {
        if (!Vapour.shows(alpha)) {
            return;
        }
        int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, net.minecraft.core.BlockPos.containing(origin.getX() + cx, origin.getY() + cy, origin.getZ() + cz));
        float rx = right.x() * span, ry = right.y() * span, rz = right.z() * span;
        float ux = up.x() * height, uy = up.y() * height, uz = up.z() * height;
        float[][] corner = {{-1, -1, 0, 1}, {-1, 1, 0, 0}, {1, 1, 1, 0}, {1, -1, 1, 1}};
        for (var c : corner) {
            out.addVertex(pose.last(), cx + rx * c[0] + ux * c[1], cy + ry * c[0] + uy * c[1], cz + rz * c[0] + uz * c[1])
                .setUv(Vapour.u(variant, c[2]), Vapour.v(alpha, c[3]))
                .setColor(240, 244, 248, 255).setLight(light);
        }
    }

    /** Whether a lobe lies wholly outside the view, with a margin for the sway of the walking eye. */
    private static boolean hidden(Frustum frustum, double x, double y, double z, float span, float height, Vec3 camera) {
        double reach = 1.15 * Math.sqrt(span * span + height * height);
        double margin = reach + .5 + .02 * Math.sqrt(camera.distanceToSqr(x, y, z));
        return !frustum.isVisible(new AABB(x - margin, y - margin, z - margin, x + margin, y + margin, z + margin));
    }

    /** What the game culls by, or null while the picture is bent or thrown about beyond it. */
    private static Frustum frustum() {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        return player == null || player.hurtTime > 0 || player.spinningEffectIntensity > 0 || player.hasEffect(MobEffects.CONFUSION) ? null
            : mc.levelRenderer.getFrustum();
    }

    private static final org.joml.Vector3f AT = new org.joml.Vector3f();
    private static final float[] bend = new float[11];
    private static final float[] lifts = new float[11];

    // Two rows, reused on the render thread.
    private static final float[] vertices = new float[88];

    private static void vertex(VertexConsumer out, int i, int light) {
        out.addVertex(vertices[i], vertices[i + 1], vertices[i + 2])
            .setColor(light - 5, light - 1, light, Math.max(0, (int) vertices[i + 3]));
    }
}
