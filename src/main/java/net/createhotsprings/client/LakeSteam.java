package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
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

    // Finish after translucent terrain. Otherwise the semi-opaque mineral water paints over the mist.
    static void finish(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            VAPOUR.endBatch(MIST);
        }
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
        var out = VAPOUR.getBuffer(MIST);
        var columns = shape.columns();
        // Elongated sheets fold and climb along the breeze. Anchor positions are stable as the camera moves.
        for (int i = 0; i < columns.size(); i += 32) {
            var cell = columns.get(i);
            if (surface <= shape.bottomY(cell) || pool.covered(cell)) {
                continue;
            }
            float phase = (Mth.getSeed(cell) & 65535) * .00096f;
            boolean plume = i == 0 || (i / 32) % 5 == 2;
            float strength = heat * (.74f + .26f * Mth.sin(phase + time * .58f));
            float length = plume ? 8 : 16 + 3 * Mth.cos(phase);
            float rise = plume ? 5 + 8 * strength : 1.6f + 2 * strength;
            float x = cell.getX() - origin.getX() + .5f, z = cell.getZ() - origin.getZ() + .5f;
            float y = (float) (surface - origin.getY()) + .04f;
            for (int row = 0; row <= 14; row++) {
                float t = row / 14f;
                float wave = phase + 7 * t - time;
                float along = length * (t - (plume ? 0 : .28f)) + .65f * Mth.sin(wave);
                float cross = 1.4f * Mth.sin(wave * .82f) + 1.1f * Mth.cos(phase + 4 * t);
                float height = y + t * rise * (.85f + .15f * Mth.sin(wave + phase));
                float width = (plume ? 1.4f + 4 * t : 4.7f) * (.86f + .14f * Mth.sin(wave + 2));
                float opacity = (plume ? 166 : 108) * strength * Mth.sin(Mth.PI * t);
                for (int col = 0; col <= 8; col++) {
                    float v = col * .25f - 1;
                    float side = cross + width * v;
                    float fold = Mth.cos(wave + v * 4);
                    float a = opacity * (1 - v*v) * (1 - v*v) * (.76f + .24f * fold);
                    int index = (row % 2 * 9 + col) * 4;
                    vertices[index] = x + dx * along - dz * side;
                    vertices[index + 1] = height + t * .65f * fold;
                    vertices[index + 2] = z + dz * along + dx * side;
                    vertices[index + 3] = a;
                    if (row > 0 && col > 0) {
                        int prev = index + (row % 2 == 0 ? 36 : -36);
                        vertex(out, pose, prev - 4, light);
                        vertex(out, pose, prev, light);
                        vertex(out, pose, index, light);
                        vertex(out, pose, index - 4, light);
                    }
                }
            }
        }
    }

    // Two rows, reused on the render thread.
    private static final float[] vertices = new float[72];

    private static void vertex(VertexConsumer out, PoseStack pose, int i, int light) {
        out.addVertex(pose.last(), vertices[i], vertices[i + 1], vertices[i + 2])
            .setColor(light - 5, light - 1, light, Math.max(0, (int) vertices[i + 3]));
    }
}
