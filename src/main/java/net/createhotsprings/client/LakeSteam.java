package net.createhotsprings.client;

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

    // Finished by SteamLayer after the weather: later than translucent terrain, so the semi-opaque mineral water cannot paint
    // over the mist, and later than the clouds, which would otherwise show through it.
    static void finish() {
        VAPOUR.endBatch(MIST);
    }

    static void draw(BathSpoutBlockEntity pool, double surface, float partial, PoseStack pose) {
        var level = pool.getLevel();
        var shape = pool.shape();
        if (level == null || level != Minecraft.getInstance().level || shape.columns().size() <= 256 || pool.water().kelvin() < 285) {
            return;
        }
        var origin = pool.getBlockPos();
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (camera.y < surface - .2) {
            return;
        }
        float climate = level.getBiome(origin).value().getBaseTemperature();
        float heat = (float) Mth.clamp((pool.water().kelvin() - BathHygiene.ambientKelvin(climate) - 7) / 58, 0, 1);
        if (heat <= 0) {
            return;
        }
        float time = (level.getGameTime() % 240000 + partial) * .016f;
        float angle = .6f + .28f * Mth.sin(time * .18f);
        float dx = Mth.cos(angle), dz = Mth.sin(angle);
        int light = (int) (105 + 145 * Mth.clamp(Mth.cos(level.getTimeOfDay(partial) * Mth.TWO_PI) * 2, 0, 1));
        // Shader packs replace the plain colour pipeline, so the interpolated-alpha mesh breaks up into triangles.
        // They get soft sprite billboards through the particle pipeline instead.
        boolean packs = ShaderPacks.active();
        var out = packs ? SteamLayer.buffer() : VAPOUR.getBuffer(MIST);
        var columns = shape.columns();
        // Dense convection over a few fixed cells interrupts the low drifting banks. Each lobe expands, curls and loses density as it drifts.
        var view = Minecraft.getInstance().gameRenderer.getMainCamera();
        var right = view.getLeftVector();
        var up = view.getUpVector();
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
                float cx = x + dx * drift - dz * cross;
                float cz = z + dz * drift + dx * cross;
                float cy = y + .2f + t * (2 + heat * (2 + 10 * plume * plume));
                float span = (2.6f + 4.5f * t) * (.92f + .16f * Mth.cos(roll));
                float height = span * (.44f + .42f * plume);
                float opacity = (56 + 110 * heat) * heat * Mth.sin(t * Mth.PI) * (1 - .55f * t);
                if (updraft) {
                    cy = y + .15f + t * (5 + 13 * heat);
                    span *= .78f + t * .52f;
                    height = span * 1.19f;
                    opacity = 240 * heat * Math.min(1, t * 9) * (1 - t * t);
                }
                if (packs) {
                    billboard(out, pose, level, origin, right, up, cx, cy, cz, span, height, opacity / 255 * .85f, i + age);
                    continue;
                }
                for (int row = 0; row <= 10; row++) {
                    float v = row * .2f - 1;
                    for (int col = 0; col <= 10; col++) {
                        float u = col * .2f - 1;
                        float swirl = roll + v * 5 + u * 3;
                        float fold = Mth.sin(swirl + 1.4f * Mth.cos(6 * u - roll));
                        float eddy = Mth.cos(8 * u + 3 * v + roll) * Mth.sin(7 * v - phase + t * 3);
                        float a = Math.max(0, 1 - u*u - v*v);
                        float density = Mth.clamp(.62f + .27f * fold + .36f * eddy, .05f, 1);
                        float side = span * (u + .13f * Mth.sin(roll + 3 * v));
                        float lift = height * (v + .14f * Mth.cos(5 * u - roll));
                        int index = (row % 2 * 11 + col) * 4;
                        vertices[index] = cx + right.x() * side + up.x() * lift;
                        vertices[index + 1] = cy + right.y() * side + up.y() * lift;
                        vertices[index + 2] = cz + right.z() * side + up.z() * lift;
                        vertices[index + 3] = opacity * a * a * density * Mth.clamp((vertices[index + 1] - y) * 2, 0, 1);
                        if (row > 0 && col > 0) {
                            int prev = index + (row % 2 == 0 ? 44 : -44);
                            vertex(out, pose, prev - 4, light);
                            vertex(out, pose, prev, light);
                            vertex(out, pose, index, light);
                            vertex(out, pose, index - 4, light);
                        }
                    }
                }
            }
        }
    }

    private static void billboard(VertexConsumer out, PoseStack pose, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos origin,
            org.joml.Vector3f right, org.joml.Vector3f up, float cx, float cy, float cz, float span, float height, float alpha, int variant) {
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        if (a < 28) {
            return;
        }
        var sprite = SteamLayer.sprite(variant);
        int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, net.minecraft.core.BlockPos.containing(origin.getX() + cx, origin.getY() + cy, origin.getZ() + cz));
        float rx = right.x() * span, ry = right.y() * span, rz = right.z() * span;
        float ux = up.x() * height, uy = up.y() * height, uz = up.z() * height;
        float[][] corner = {{-1, -1, 0, 1}, {-1, 1, 0, 0}, {1, 1, 1, 0}, {1, -1, 1, 1}};
        for (var c : corner) {
            out.addVertex(pose.last(), cx + rx * c[0] + ux * c[1], cy + ry * c[0] + uy * c[1], cz + rz * c[0] + uz * c[1])
                .setUv(c[2] == 0 ? sprite.getU0() : sprite.getU1(), c[3] == 0 ? sprite.getV0() : sprite.getV1())
                .setColor(240, 244, 248, a).setLight(light);
        }
    }

    // Two rows, reused on the render thread.
    private static final float[] vertices = new float[88];

    private static void vertex(VertexConsumer out, PoseStack pose, int i, int light) {
        out.addVertex(pose.last(), vertices[i], vertices[i + 1], vertices[i + 2])
            .setColor(light - 5, light - 1, light, Math.max(0, (int) vertices[i + 3]));
    }
}
