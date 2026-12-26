package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createhotsprings.bath.VibraBlock;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Shared wave samples simulate the scattering of many sub-pixel bubbles without spawning each one. */
final class VibraFoam {
    private final net.minecraft.world.level.levelgen.synth.SimplexNoise turbulence =
        new net.minecraft.world.level.levelgen.synth.SimplexNoise(net.minecraft.util.RandomSource.create(89347L));
    private final float[] height = new float[17 * 17];
    private final int[] tint = new int[17 * 17];

    void draw(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite sprite, int light,
              BlockPos cell, java.util.Map<BlockPos, java.util.List<BlockPos>> area, java.util.List<net.createhotsprings.spa.BathFittings.Jet> streams, float x, float y, float z, float time, int n) {
        boolean west = !area.containsKey(cell.west()), east = !area.containsKey(cell.east());
        boolean north = !area.containsKey(cell.north()), south = !area.containsKey(cell.south());
        var jets = area.get(cell);
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                float u = (float)i / n, v = (float)j / n;
                float edge = Math.min(west ? u : 1, east ? 1-u : 1);
                edge = Math.min(edge, Math.min(north ? v : 1, south ? 1-v : 1));
                float a = x + u, b = z + v;
                // Use local coordinates to keep adjacent cells continuous even far from spawn.
                double phase = time * .041 + (cell.getX() - x) % 211 + (cell.getZ() - z) % 137;
                float swell = (float)turbulence.getValue(a * 1.4, b * 1.4, phase);
                float ripple = (float)turbulence.getValue(a * 4 + swell, b * 4, phase * 2.3);
                float fleck = (float)turbulence.getValue(a * 11, b * 11 + ripple, phase * 3.7);
                float density = Mth.clamp(.64f + .35f*swell + .38f*ripple + .34f*fleck, .15f, 1);
                float fade = Mth.clamp(edge * 3, 0, 1);
                float radial = VibraBlock.density(jets, cell, u, v);
                for (var stream : streams) {
                    radial = Math.max(radial, net.createhotsprings.spa.JetNozzleBlock.foam(stream, cell.getX() + u, cell.getZ() + v));
                }
                fade *= Mth.clamp(radial * (1 + .65f*swell*(1-radial)), 0, 1);
                int k = i*17+j;
                height[k] = y + .003f + fade * (.012f + .072f*density*density);
                int alpha = (int)(fade*(154 + 100*density));
                int shade = (int)(110 + density*139);
                tint[k] = alpha << 24 | shade << 16 | Math.min(255, shade+22) << 8 | Math.min(255, shade+22);
            }
        }
        var matrix = pose.pose();
        pose.transformNormal(0, 1, 0, normal);
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                for (int c = 0; c < 4; c++) {
                    int p = i + (c >= 2 ? 1 : 0), q = j + (c == 1 || c == 2 ? 1 : 0);
                    int k = p*17+q;
                    float u = (float)p / n, v = (float)q / n;
                    Mesh.vertex(matrix, out, x + u, height[k], z + v, tint[k], sprite.getU(u), sprite.getV(v), light, normal);
                }
            }
        }
    }

    private final org.joml.Vector3f normal = new org.joml.Vector3f();
}
